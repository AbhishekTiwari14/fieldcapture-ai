package com.conzo.fieldcapture.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.conzo.fieldcapture.JobViewModel
import com.conzo.fieldcapture.jobs.CaptureRecord
import com.conzo.fieldcapture.jobs.EvidenceAvailability
import com.conzo.fieldcapture.jobs.ExtractedField
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.Observation
import com.conzo.fieldcapture.jobs.ProcessingStatus
import com.conzo.fieldcapture.jobs.SyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal fun displayDate(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(value))
}.getOrDefault(value)

@Composable
internal fun EmptyPanel(title: String, detail: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun CaptureReview(
    job: JobRecord, model: JobViewModel, busy: Boolean, message: String,
    export: () -> Unit, rename: () -> Unit, delete: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Evidence review", style = MaterialTheme.typography.titleMedium)
                            Text("${job.captures.size} saved", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(export, enabled = !busy) { Text("Export JSON") }
                    }
                    val counts = job.captures.groupingBy { it.sync }.eachCount()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        counts[SyncStatus.RECEIVED]?.let { StatusTag("$it uploaded", Tone.ACTIVE) }
                        counts[SyncStatus.PENDING]?.let { StatusTag("$it waiting", Tone.WARNING) }
                        counts[SyncStatus.UPLOADING]?.let { StatusTag("$it uploading", Tone.ACTIVE) }
                        counts[SyncStatus.FAILED]?.let { StatusTag("$it need upload retry", Tone.ERROR) }
                    }
                    if (!model.syncConfigured) Text("Connect a backend to upload observations.",
                        style = MaterialTheme.typography.bodySmall)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (message.isNotBlank()) Feedback(message)
                }
            }
        }
        if (job.draftLineItems.isNotEmpty()) item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Draft estimate", style = MaterialTheme.typography.titleMedium)
                    job.draftLineItems.forEach { item ->
                        Text(item.description ?: item.rationale, style = MaterialTheme.typography.bodyMedium)
                        Text("${item.code} · ${item.captureIds.size} linked · Review required", style = MaterialTheme.typography.bodySmall)
                        Text("Quantity ${item.quantity?.toString() ?: "unknown"} · ${item.unit.replace('_', ' ')}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (job.captures.isEmpty()) item {
            EmptyPanel("No observations yet", "Use Live camera to capture a photo or add a note.")
        }
        items(job.captures.asReversed(), key = CaptureRecord::id) { capture ->
            SavedCapture(capture, model, busy)
        }
        item {
            Disclosure("Job actions") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(rename, enabled = !busy) { Text("Rename job") }
                    TextButton(delete, enabled = !busy) { Text("Delete job", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun SavedCapture(capture: CaptureRecord, model: JobViewModel, busy: Boolean) {
    var showing by rememberSaveable { mutableStateOf(false) }
    val label = when (capture.observation) {
        is Observation.Nameplate -> "Nameplate"
        is Observation.Damage -> "Damage"
        is Observation.Note -> "Note"
    }
    val damage = capture.observation as? Observation.Damage
    val evidence = capture.evidence
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (evidence?.availability == EvidenceAvailability.AVAILABLE) Thumbnail(capture, model) { showing = true }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    if (damage != null) Text("${damage.room} · ${damage.surface}", style = MaterialTheme.typography.bodyMedium)
                    Text(displayDate(capture.capturedAt), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (evidence?.availability == EvidenceAvailability.MISSING) {
                        Text("Saved photo is unavailable.", color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            (capture.observation as? Observation.Note)?.let { Text(it.text) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val (upload, uploadTone) = when (capture.sync) {
                    SyncStatus.PENDING -> "Upload waiting" to Tone.WARNING
                    SyncStatus.UPLOADING -> "Uploading" to Tone.ACTIVE
                    SyncStatus.RECEIVED -> "Uploaded" to Tone.ACTIVE
                    SyncStatus.FAILED -> "Upload failed" to Tone.ERROR
                }
                StatusTag(upload, uploadTone)
                val (processing, processingTone) = when (capture.processing) {
                    ProcessingStatus.PENDING -> "Extraction waiting" to Tone.NEUTRAL
                    ProcessingStatus.PROCESSING -> "Extracting fields" to Tone.ACTIVE
                    ProcessingStatus.COMPLETE -> "Fields ready" to Tone.ACTIVE
                    ProcessingStatus.NEEDS_REVIEW -> "Fields need review" to Tone.WARNING
                    ProcessingStatus.FAILED -> "Extraction failed" to Tone.ERROR
                }
                StatusTag(processing, processingTone)
            }
            capture.syncError?.let { Text(recoveryMessage(it), style = MaterialTheme.typography.bodySmall) }
            capture.extractionError?.let { Text(recoveryMessage(it), style = MaterialTheme.typography.bodySmall) }
            if (capture.sync == SyncStatus.FAILED && model.syncConfigured) {
                TextButton({ model.retrySync(capture.id) }, enabled = !busy) { Text("Retry synchronization") }
            }
            if (capture.sync == SyncStatus.RECEIVED && capture.processing == ProcessingStatus.FAILED && model.syncConfigured) {
                TextButton({ model.retryExtraction(capture.id) }, enabled = !busy) { Text("Retry extraction") }
            }
            if (capture.extraction != null) {
                Disclosure("Extracted fields") {
                    Text("Confidence scores are uncalibrated.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    fieldsFor(capture.observation).forEach { (name, field) -> ReviewField(name, field) }
                }
            }
        }
    }
    if (showing) SavedImageDialog(capture, label, model) { showing = false }
}

private fun fieldsFor(observation: Observation): List<Pair<String, ExtractedField<*>?>> = when (observation) {
    is Observation.Nameplate -> with(observation.fields) {
        listOf("Make" to make, "Model" to model, "Serial number" to serialNumber, "Manufacture date" to manufactureDate)
    }
    is Observation.Damage -> with(observation.fields) {
        listOf("Room" to room, "Surface" to surface, "Visible damage" to damageType, "Rough extent" to roughSize,
            "Measured area" to areaSqFt)
    }
    is Observation.Note -> with(observation.fields) {
        listOf("Observation" to this.observation, "Location" to location, "Category" to category, "Follow-up" to followUp)
    }
}

@Composable
private fun ReviewField(name: String, field: ExtractedField<*>?) {
    val value = field?.value?.toString()?.let { text ->
        if (name == "Visible damage" || name == "Rough extent" || name == "Category") {
            text.replace('_', ' ').lowercase().replaceFirstChar(Char::titlecase)
        } else text
    } ?: "Unavailable"
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
        if (field != null) {
            val source = when (field.source) {
                "reported" -> "Technician reported"
                "observed" -> "Observed"
                "inferred" -> "Inferred"
                else -> null
            }
            val confidence = field.confidence?.let { "${(it * 100).roundToInt()}% confidence" }
            Text(listOfNotNull(source, confidence, "Review required".takeIf { field.requiresReview }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            field.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun recoveryMessage(code: String): String = when (code) {
    "backend_unreachable" -> "Could not reach the backend. Check the connection."
    "local_evidence_unavailable" -> "The original photo could not be opened."
    "provider_not_configured" -> "Extraction is disabled on the backend."
    "provider_quota" -> "The extraction service reached its request limit."
    "provider_authorization" -> "Check the extraction service credentials on the backend."
    "provider_timeout", "provider_unreachable" -> "The extraction service did not respond."
    "extraction_waiting" -> "The backend is still processing this observation."
    "http_409" -> "The server already has a different record with this ID."
    "http_413" -> "The evidence exceeds the server’s upload limit."
    else -> "The request did not finish. Check the backend and try again."
}

@Composable
private fun Thumbnail(capture: CaptureRecord, model: JobViewModel, open: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, capture.evidence) { value = model.preview(capture, thumbnail = true) }
    Box(
        Modifier.size(64.dp, 72.dp).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = "View image", role = Role.Button, onClick = open),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), "View saved DAT image", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("Photo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SavedImageDialog(capture: CaptureRecord, label: String, model: JobViewModel, close: () -> Unit) {
    val bitmap by produceState<Pair<Boolean, Bitmap?>>(false to null, capture.evidence) {
        value = true to model.preview(capture)
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text("Close") } },
        title = { Text(label) },
        text = {
            val image = bitmap.second
            if (image != null) Image(image.asImageBitmap(), "Saved DAT image",
                Modifier.fillMaxWidth().height(330.dp), contentScale = ContentScale.Fit)
            else Text(if (bitmap.first) "Saved image is unavailable." else "Loading image…")
        },
    )
}

