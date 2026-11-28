package com.conzo.fieldcapture.jobs

import android.graphics.BitmapFactory
import android.util.Base64
import com.conzo.fieldcapture.quality.AndroidTextRecognition
import com.conzo.fieldcapture.quality.reduce
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

internal const val MAX_EXTRACTION_IMAGE_BYTES = 4 * 1024 * 1024

@Serializable
internal data class ExtractionDetails(
    val fields: JsonObject,
    @SerialName("draft_line_items") val draftLineItems: List<DraftLineItem>,
    val provider: String,
    val model: String,
    @SerialName("prompt_version") val promptVersion: String,
    @SerialName("catalog_version") val catalogVersion: String,
    val usage: JsonObject,
)

@Serializable
internal data class ExtractionResult(
    @SerialName("capture_id") val captureId: String,
    val processing: ProcessingStatus,
    val extraction: ExtractionDetails? = null,
    val error: String? = null,
    val retryable: Boolean = false,
) {
    fun applyTo(capture: CaptureRecord): CaptureRecord {
        require(captureId == capture.id)
        val completed = processing == ProcessingStatus.COMPLETE || processing == ProcessingStatus.NEEDS_REVIEW
        require(completed == (extraction != null))
        val fields = extraction?.fields
        val original = capture.observation
        val observation = if (fields == null) original else when (original) {
            is Observation.Nameplate -> original.copy(fields = jobJson.decodeFromJsonElement(fields))
            is Observation.Damage -> original.copy(fields = jobJson.decodeFromJsonElement<DamageFields>(fields).let {
                require(it.room?.value == original.room && it.surface?.value == original.surface && it.areaSqFt?.value == null)
                it
            })
            is Observation.Note -> original.copy(fields = jobJson.decodeFromJsonElement<NoteFields>(fields).also {
                require(it.observation?.value == original.text)
            })
        }
        require(extraction?.draftLineItems.orEmpty().all {
            it.captureIds == listOf(capture.id) && it.quantity == null && it.requiresReview
        })
        return capture.copy(observation = observation, processing = processing,
            extraction = extraction ?: capture.extraction, extractionError = error)
    }
}

internal class ExtractionClient(private val backendUrl: String) {
    private val ocr = AndroidTextRecognition()

    suspend fun readOcr(png: ByteArray): List<String> = try {
        withTimeoutOrNull(3_000) {
            val bitmap = withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(png, 0, png.size)?.reduce(960)
            } ?: throw IOException("Could not decode saved image.")
            ocr.read(bitmap).map { it.text.trim().take(300) }.filter(String::isNotBlank).take(64)
        }.orEmpty()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun upload(jobId: String, capture: CaptureRecord, png: ByteArray?): ExtractionResult =
        withContext(Dispatchers.IO) {
            val url = captureUrl(jobId, capture.id)
            val request = buildJsonObject {
                put("schema_version", JOB_SCHEMA_VERSION)
                put("captured_at", capture.capturedAt)
                val observation = jobJson.encodeToJsonElement<Observation>(capture.observation) as JsonObject
                put("observation", JsonObject(observation.filterKeys { it != "fields" }))
                put("ocr_lines", buildJsonArray { capture.ocrLines.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                capture.quality?.let { put("quality_status", it.status.name) }
                if (png != null) {
                    val evidence = checkNotNull(capture.evidence)
                    put("image", buildJsonObject {
                        put("source", jobJson.encodeToJsonElement(evidence.source))
                        put("sha256", evidence.sha256)
                        put("size_bytes", evidence.sizeBytes)
                        put("width", evidence.width)
                        put("height", evidence.height)
                        put("presentation_time_us", evidence.presentationTimeUs)
                        put("png_base64", Base64.encodeToString(png, Base64.NO_WRAP))
                    })
                }
            }
            val accepted = send(url, "PUT", request.toString())
            require(accepted.captureId == capture.id)
            accepted
        }

    suspend fun requestExtraction(jobId: String, captureId: String): ExtractionResult =
        withContext(Dispatchers.IO) { send("${captureUrl(jobId, captureId)}/extract", "POST") }

    private fun captureUrl(jobId: String, captureId: String) =
        "${backendUrl.trimEnd('/')}/v1/jobs/$jobId/captures/$captureId"

    private fun send(url: String, method: String, body: String? = null): ExtractionResult {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.connectTimeout = 4_000
            connection.readTimeout = 35_000
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw ExtractionHttpException(status)
            val bytes = connection.inputStream.use { it.readNBytes(256 * 1024 + 1) }
            if (bytes.size > 256 * 1024) throw IOException("Extraction response is too large.")
            return jobJson.decodeFromString(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    fun close() = ocr.close()
}

internal class ExtractionHttpException(val status: Int) : IOException("Extraction HTTP error $status")

internal fun combineDraftItems(items: List<DraftLineItem>): List<DraftLineItem> =
    items.groupBy(DraftLineItem::code).toSortedMap().map { (code, group) ->
        if (group.size == 1) group.single() else group.first().copy(
            id = code, quantity = null, captureIds = group.flatMap { it.captureIds }.distinct().sorted(),
            requiresReview = true, rationale = "Verify the scope and quantity across the linked observations.",
        )
    }
