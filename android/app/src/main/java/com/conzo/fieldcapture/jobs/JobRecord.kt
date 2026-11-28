package com.conzo.fieldcapture.jobs

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val JOB_SCHEMA_VERSION = "1.0"

internal val jobJson = Json {
    encodeDefaults = true
    classDiscriminator = "type"
    ignoreUnknownKeys = true
}

internal data class JobSummary(
    val id: String,
    val title: String,
    val createdAt: String,
    val updatedAt: String,
    val observationCount: Int = 0,
    val pendingCount: Int = 0,
    val uploadingCount: Int = 0,
    val failedCount: Int = 0,
)

@Serializable
internal data class JobRecord(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("job_id") val id: String,
    val title: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val captures: List<CaptureRecord>,
    val sync: JobSync,
    @SerialName("draft_line_items") val draftLineItems: List<DraftLineItem> = emptyList(),
    val status: JobStatus = JobStatus.ACTIVE,
)

@Serializable
internal enum class JobStatus { ACTIVE, FINISHED_LOCAL }

@Serializable
internal data class JobSync(
    @SerialName("expected_captures") val expectedCaptures: Int,
    @SerialName("pending_captures") val pendingCaptures: Int,
)

@Serializable
internal data class CaptureRecord(
    @SerialName("capture_id") val id: String,
    @SerialName("captured_at") val capturedAt: String,
    val observation: Observation,
    val evidence: ImageEvidence?,
    val quality: CaptureQuality?,
    val processing: ProcessingStatus = ProcessingStatus.PENDING,
    val sync: SyncStatus = SyncStatus.PENDING,
    val extraction: ExtractionDetails? = null,
    @SerialName("extraction_error") val extractionError: String? = null,
    @SerialName("ocr_lines") val ocrLines: List<String> = emptyList(),
    @SerialName("sync_error") val syncError: String? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    @SerialName("extraction_attempts") val extractionAttempts: Int = 0,
)

@Serializable
internal sealed interface Observation {
    @Serializable
    @SerialName("nameplate")
    data class Nameplate(val fields: NameplateFields = NameplateFields()) : Observation

    @Serializable
    @SerialName("damage")
    data class Damage(
        val room: String,
        val surface: String,
        val fields: DamageFields = DamageFields(),
    ) : Observation

    @Serializable
    @SerialName("note")
    @OptIn(ExperimentalSerializationApi::class)
    data class Note(
        val text: String,
        val fields: NoteFields = NoteFields(),
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        @SerialName("original_transcript") val originalTranscript: String? = null,
    ) : Observation
}

@Serializable
internal data class NameplateFields(
    val make: ExtractedField<String>? = null,
    val model: ExtractedField<String>? = null,
    @SerialName("serial_number") val serialNumber: ExtractedField<String>? = null,
    @SerialName("manufacture_date") val manufactureDate: ExtractedField<String>? = null,
)

@Serializable
internal data class DamageFields(
    val room: ExtractedField<String>? = null,
    val surface: ExtractedField<String>? = null,
    @SerialName("damage_type") val damageType: ExtractedField<String>? = null,
    @SerialName("rough_size") val roughSize: ExtractedField<RoughSize>? = null,
    @SerialName("area_sq_ft") val areaSqFt: ExtractedField<Double>? = null,
)

@Serializable
internal enum class RoughSize { SMALL, MEDIUM, LARGE }

@Serializable
internal data class NoteFields(
    val observation: ExtractedField<String>? = null,
    val location: ExtractedField<String>? = null,
    val category: ExtractedField<String>? = null,
    @SerialName("follow_up") val followUp: ExtractedField<String>? = null,
)

@Serializable
internal data class ExtractedField<T>(
    val value: T?,
    val confidence: Double?,
    val source: String,
    val evidence: List<FieldEvidence>,
    @SerialName("requires_review") val requiresReview: Boolean,
    val reason: String? = null,
) {
    init {
        require(confidence == null || confidence in 0.0..1.0)
    }
}

@Serializable
internal data class FieldEvidence(
    @SerialName("capture_id") val captureId: String,
    val excerpt: String? = null,
)

@Serializable
internal data class ImageEvidence(
    val path: String,
    val sha256: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val source: ImageSource,
    @SerialName("presentation_time_us") val presentationTimeUs: Long,
    val availability: EvidenceAvailability = EvidenceAvailability.AVAILABLE,
)

@Serializable
internal enum class ImageSource {
    @SerialName("meta_dat_mock") MOCK,
    @SerialName("meta_dat") DAT,
}

@Serializable
internal enum class EvidenceAvailability { AVAILABLE, MISSING }

@Serializable
internal data class CaptureQuality(
    val status: QualityStatus = QualityStatus.NOT_ASSESSED,
    @SerialName("assessment_version") val assessmentVersion: String? = null,
    val metrics: QualityMetrics? = null,
    @SerialName("retake_reason") val retakeReason: String? = null,
    val checks: List<CaptureQualityCheck> = emptyList(),
    @SerialName("rejection_reasons") val rejectionReasons: List<String> = emptyList(),
    @SerialName("analysis_long_edge_px") val analysisLongEdgePx: Int? = null,
    @SerialName("dark_luminance_cutoff") val darkLuminanceCutoff: Int? = null,
    @SerialName("bright_luminance_cutoff") val brightLuminanceCutoff: Int? = null,
    @SerialName("text_edge_margin") val textEdgeMargin: Double? = null,
)

@Serializable
internal data class CaptureQualityCheck(
    val metric: String,
    val value: Double?,
    val limit: String,
    val threshold: Double,
    val status: String,
    @SerialName("failure_reason") val failureReason: String? = null,
)

@Serializable
internal data class QualityMetrics(
    val sharpness: Double?,
    @SerialName("mean_luminance") val meanLuminance: Double?,
    @SerialName("framing_score") val framingScore: Double?,
)

@Serializable
internal enum class QualityStatus { NOT_ASSESSED, PASSED, RETAKE }

@Serializable
internal enum class ProcessingStatus { PENDING, PROCESSING, COMPLETE, NEEDS_REVIEW, FAILED }

@Serializable
internal enum class SyncStatus { PENDING, UPLOADING, RECEIVED, FAILED }

@Serializable
internal data class DraftLineItem(
    @SerialName("item_id") val id: String,
    val code: String,
    val quantity: Double?,
    val unit: String,
    val rationale: String,
    @SerialName("capture_ids") val captureIds: List<String>,
    @SerialName("requires_review") val requiresReview: Boolean,
    val description: String? = null,
)

// Touch controls and voice submit the same commands.
internal sealed interface JobCommand {
    data object CaptureNameplate : JobCommand
    data class CaptureDamage(val room: String, val surface: String) : JobCommand
    data class AddNote(val text: String, val originalTranscript: String? = null) : JobCommand
}
