package com.conzo.fieldcapture.jobs

import android.graphics.Bitmap
import android.util.AtomicFile
import com.conzo.fieldcapture.wearable.CameraFrame
import java.io.File
import java.io.FileOutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal enum class EvaluationSplit(val directory: String, val label: String) {
    DEVELOPMENT("development", "Development"),
    HELD_OUT("held-out", "Held-out"),
}

@Serializable
internal data class EvaluationFrame(
    @SerialName("frame_id") val id: String,
    val split: String,
    @SerialName("captured_at") val capturedAt: String,
    val image: ImageEvidence,
    val observation: Observation,
    val quality: CaptureQuality,
    @SerialName("gate_ms") val gateMs: Long,
    @SerialName("ocr_lines") val ocrLines: List<String>,
    val extraction: ExtractionDetails? = null,
)

internal class EvaluationArchive(private val root: File) {
    suspend fun save(
        split: EvaluationSplit, frame: CameraFrame, source: ImageSource, capturedAt: String,
        observation: Observation, quality: CaptureQuality, gateMs: Long, ocrLines: List<String>,
    ): String = withContext(Dispatchers.IO) {
        val directory = File(root, split.directory)
        check(directory.isDirectory || directory.mkdirs())
        val id = UUID.randomUUID().toString()
        val png = File(directory, "$id.png")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            write(AtomicFile(png)) { output ->
                val stream = DigestOutputStream(output, digest)
                check(frame.bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                stream.flush()
            }
            val image = ImageEvidence(png.name, digest.digest().joinToString("") { "%02x".format(it) },
                png.length(), frame.bitmap.width, frame.bitmap.height, source, frame.presentationTimeUs)
            val record = EvaluationFrame(id, split.directory, capturedAt, image, observation, quality, gateMs, ocrLines)
            write(AtomicFile(File(directory, "$id.json"))) { it.write(jobJson.encodeToString(record).toByteArray()) }
        } catch (failure: Exception) {
            AtomicFile(png).delete()
            throw failure
        }
        id
    }

    private fun write(file: AtomicFile, block: (FileOutputStream) -> Unit) {
        val output = file.startWrite()
        try {
            block(output)
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
    }
}
