package com.conzo.fieldcapture.jobs

import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import com.conzo.fieldcapture.quality.AndroidImageQuality
import com.conzo.fieldcapture.quality.CaptureKind
import com.conzo.fieldcapture.quality.CheckStatus
import com.conzo.fieldcapture.quality.ImageQualityAnalyzer
import com.conzo.fieldcapture.quality.QualityAssessment
import com.conzo.fieldcapture.wearable.CameraFrame
import com.conzo.fieldcapture.wearable.DatCamera
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal class DatImageCapture(
    private val dat: DatCamera,
    private val store: JobStore,
    private val rejectionDir: File?,
    private val evaluationArchive: EvaluationArchive? = null,
    private val analyzer: AndroidImageQuality = AndroidImageQuality(),
) {
    private data class Candidate(val frame: CameraFrame, val assessment: QualityAssessment)

    fun close() = analyzer.close()

    suspend fun capture(
        jobId: String, observation: Observation, source: ImageSource, split: EvaluationSplit? = null,
    ): CommandOutcome {
        val started = SystemClock.elapsedRealtime()
        val kind = when (observation) {
            is Observation.Nameplate -> CaptureKind.NAMEPLATE
            is Observation.Damage -> CaptureKind.DAMAGE
            is Observation.Note -> error("A note has no DAT frame")
        }
        val frames = collectFreshFrames()
        if (frames.isEmpty()) return CommandOutcome.CAMERA_UNAVAILABLE
        val candidates = frames.map { Candidate(it, analyzer.photometry(it.bitmap, kind)) }
            .sortedWith(compareBy<Candidate> { it.assessment.issues.size }
                .thenByDescending { it.assessment.value("laplacian_variance") })
        var selected = candidates.first()
        if (kind == CaptureKind.NAMEPLATE) {
            selected = selected.copy(assessment = analyzer.nameplateFraming(selected.frame.bitmap, selected.assessment))
            if (!selected.assessment.accepted) {
                val alternate = candidates.getOrNull(1)?.takeIf { it.assessment.accepted && dat.isCaptureFrameValid(it.frame) }
                if (alternate != null && candidates.first().assessment.accepted &&
                    selected.assessment.analysisIssue == null
                ) {
                    withTimeoutOrNull(400) {
                        val assessed = analyzer.nameplateFraming(alternate.frame.bitmap, alternate.assessment)
                        if (assessed.accepted) selected = alternate.copy(assessment = assessed)
                    }
                }
            }
        }
        if (!dat.isCaptureFrameValid(selected.frame)) return CommandOutcome.CAMERA_UNAVAILABLE

        val age = (SystemClock.elapsedRealtime() - selected.frame.arrivedAtMs).coerceAtLeast(0)
        val capturedAt = timestamp(Instant.now().minusMillis(age))
        val report = selected.assessment.toCaptureQuality(kind)
        if (split != null) {
            val gateMs = SystemClock.elapsedRealtime() - started
            val lines = if (kind == CaptureKind.NAMEPLATE && selected.assessment.accepted) {
                analyzer.readOcrLines(selected.frame.bitmap)
            } else emptyList()
            val id = checkNotNull(evaluationArchive).save(split, selected.frame, source, capturedAt,
                observation, report, gateMs, lines)
            return if (selected.assessment.accepted) CommandOutcome.EVALUATION_SAVED
            else CommandOutcome.retake("${selected.assessment.issues.first().guidance} Evaluation frame retained (${id.take(8)}).")
        }
        if (!selected.assessment.accepted) {
            recordRejection(jobId, capturedAt, kind, source, selected.frame, report)
            return CommandOutcome.retake(selected.assessment.issues.first().guidance)
        }
        store.saveImage(jobId, observation, selected.frame, capturedAt, source, report)
        return CommandOutcome.IMAGE_SAVED
    }

    private suspend fun collectFreshFrames(): List<CameraFrame> {
        val prior = dat.latestValidFrame() ?: return emptyList()
        val commandAt = SystemClock.elapsedRealtime()
        val frames = mutableListOf<CameraFrame>()
        var previous = prior
        withTimeoutOrNull(450) {
            repeat(3) {
                val fresh = dat.preview.first {
                    it == null || it.generation != prior.generation ||
                        (it.presentationTimeUs > previous.presentationTimeUs && it.arrivedAtMs >= commandAt)
                }
                if (fresh == null || !dat.isCaptureFrameValid(fresh) || fresh.generation != prior.generation) {
                    frames.clear()
                    return@withTimeoutOrNull
                }
                frames += fresh
                previous = fresh
            }
        }
        return frames
    }

    private suspend fun recordRejection(
        jobId: String,
        capturedAt: String,
        kind: CaptureKind,
        source: ImageSource,
        frame: CameraFrame,
        quality: CaptureQuality,
    ) {
        val directory = rejectionDir ?: return
        val id = UUID.randomUUID().toString()
        val record = RejectedAttempt(id, jobId, capturedAt, kind.name, source, frame.presentationTimeUs, quality)
        try {
            withContext(Dispatchers.IO) {
                if (!directory.isDirectory) check(directory.mkdirs())
                val file = AtomicFile(File(directory, "$capturedAt-$id.json".replace(':', '_')))
                val output = file.startWrite()
                try {
                    output.write(jobJson.encodeToString(record).toByteArray(Charsets.UTF_8))
                    file.finishWrite(output)
                } catch (failure: Exception) {
                    file.failWrite(output)
                    throw failure
                }
                directory.listFiles { image -> image.extension == "json" }.orEmpty()
                    .sortedByDescending(File::getName).drop(100).forEach { it.delete() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("FieldCaptureQuality", "Could not keep rejected metrics (${failure.javaClass.simpleName})")
        }
    }
}

@Serializable
private data class RejectedAttempt(
    @SerialName("attempt_id") val id: String,
    @SerialName("job_id") val jobId: String,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("capture_kind") val kind: String,
    val source: ImageSource,
    @SerialName("presentation_time_us") val presentationTimeUs: Long,
    val quality: CaptureQuality,
)

private fun QualityAssessment.value(metric: String) = checks.first { it.metric == metric }.value

internal fun QualityAssessment.toCaptureQuality(kind: CaptureKind) = CaptureQuality(
    status = if (accepted) QualityStatus.PASSED else QualityStatus.RETAKE,
    assessmentVersion = ImageQualityAnalyzer.VERSION,
    metrics = QualityMetrics(value("laplacian_variance"), value("mean_luminance"), framingScore),
    retakeReason = issues.firstOrNull()?.name,
    checks = checks.map {
        CaptureQualityCheck(it.metric, it.value, it.limit.name, it.threshold, it.status.name,
            it.issue.name.takeIf { _ -> it.status == CheckStatus.FAIL })
    },
    rejectionReasons = issues.map { it.name },
    analysisLongEdgePx = ImageQualityAnalyzer.ANALYSIS_LONG_EDGE,
    darkLuminanceCutoff = ImageQualityAnalyzer.DARK_LUMA,
    brightLuminanceCutoff = ImageQualityAnalyzer.BRIGHT_LUMA,
    textEdgeMargin = ImageQualityAnalyzer.TEXT_EDGE_MARGIN.takeIf { kind == CaptureKind.NAMEPLATE },
)
