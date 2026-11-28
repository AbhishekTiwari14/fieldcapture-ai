package com.conzo.fieldcapture.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.conzo.fieldcapture.JobViewModel
import com.conzo.fieldcapture.jobs.CaptureRecord
import com.conzo.fieldcapture.jobs.EvidenceAvailability
import com.conzo.fieldcapture.jobs.ExtractedField
import com.conzo.fieldcapture.jobs.ProcessingStatus
import com.conzo.fieldcapture.jobs.SyncStatus
import com.conzo.fieldcapture.jobs.JobCommand
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.Observation
import com.conzo.fieldcapture.voice.ParsedCommand
import com.conzo.fieldcapture.voice.SpeechModel
import com.conzo.fieldcapture.voice.VoiceUiState
import com.conzo.fieldcapture.voice.VoiceStatus

@Composable
internal fun JobScreen(
    model: JobViewModel,
    requestNearby: () -> Unit,
    requestCamera: () -> Unit,
    startVoice: () -> Unit,
    requestDat: () -> Unit,
    registerDat: () -> Unit,
    openSettings: () -> Unit,
    export: (String) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val voice by model.voice.state.collectAsStateWithLifecycle()
    val job = state.active
    var creating by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = job != null) { model.goToList() }
    MaterialTheme {
        Scaffold { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
                if (job != null) TextButton(model::goToList, enabled = !state.busy) { Text("All jobs") }
                Text(job?.title ?: "FieldCapture jobs", style = MaterialTheme.typography.headlineSmall)
                if (state.busy) Text("Working…")
                if (state.message.isNotEmpty()) Text(state.message)

                key(job?.id) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (job == null) {
                            Button({ creating = true }, enabled = !state.busy) { Text("Create job") }
                            if (state.jobs.isEmpty() && !state.busy && state.message.isEmpty()) Text("No jobs yet.")
                            if (state.message == "Could not load jobs.") TextButton(model::refresh) { Text("Retry load") }
                            state.jobs.forEach { row ->
                                OutlinedButton({ model.open(row.id) }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                                    Text(row.title)
                                }
                            }
                        } else {
                            Text(voice.message, modifier = Modifier.fillMaxWidth())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                when {
                                    !voice.requested -> OutlinedButton(startVoice) { Text("Start voice") }
                                    voice.status == VoiceStatus.ERROR -> OutlinedButton(startVoice) {
                                        Text(if (voice.micGranted) "Retry voice" else "Allow microphone")
                                    }
                                }
                                if (voice.requested) TextButton(model.voice::stop) { Text("Stop voice") }
                                if (voice.requested && !voice.micGranted) {
                                    TextButton(openSettings) { Text("App settings") }
                                }
                            }
                            VoiceDiagnostics(voice, model.voice.models, model.voice::selectModel)
                            Workspace(job, model, state.busy, state.message, export) { actions ->
                                CameraPanel(
                                    model, requestNearby, requestCamera, requestDat, registerDat, openSettings, actions,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (creating) {
            TitleDialog("Create job", "", { creating = false }) { title ->
                creating = false
                model.create(title)
            }
        }
    }
}

@Composable
private fun VoiceDiagnostics(voice: VoiceUiState, models: List<SpeechModel>, selectModel: (SpeechModel) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton({ expanded = !expanded }) {
        Text(if (expanded) "Hide voice diagnostics" else "Voice diagnostics")
    }
    if (!expanded) return
    if (models.size > 1) {
        Text("Recognition selection: ${voice.selectedModel.label}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            models.forEach { model ->
                OutlinedButton({ selectModel(model) }, enabled = !voice.requested && voice.selectedModel != model) {
                    Text(model.label)
                }
            }
        }
    }
    voice.activeModel?.let { Text("Recognition model: ${it.label}") }
    if (voice.selectionMessage.isNotBlank()) Text(voice.selectionMessage)
    Text("Microphone turn ${voice.listeningTurn}")
    if (voice.audio.isNotBlank()) Text(voice.audio)
    if (voice.partial.isNotBlank()) Text("Partial: ${voice.partial}")
    if (voice.attempts.isEmpty()) Text("No final transcript yet.")
    voice.attempts.forEach { attempt ->
        val result = when (val parsed = attempt.parsed) {
            ParsedCommand.Unrecognized -> "Unrecognized"
            is ParsedCommand.Clarify -> "Clarification · ${parsed.prompt}"
            is ParsedCommand.Ready -> when (val command = parsed.command) {
                JobCommand.CaptureNameplate -> "Capture nameplate"
                is JobCommand.CaptureDamage -> "Capture damage · ${command.room} · ${command.surface}"
                is JobCommand.AddNote -> "Add note · ${command.text}"
            }
        }
        HorizontalDivider()
        Text("Turn ${attempt.turn} · ${attempt.model.label} · Final: ${attempt.transcript}")
        attempt.listeningMs?.let { Text("Listening to final: $it ms") }
        attempt.constrained?.let { Text("Grammar suggestion: $it") }
        Text("Parser: $result")
        attempt.playbackCompleted?.let { played ->
            Text("Feedback ${if (played) "completed" else "failed"}: ${attempt.feedback}")
        }
    }
}

@Composable
private fun Workspace(
    job: JobRecord,
    model: JobViewModel,
    busy: Boolean,
    message: String,
    export: (String) -> Unit,
    camera: @Composable (@Composable (Boolean) -> Unit) -> Unit,
) {
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var damage by rememberSaveable { mutableStateOf(false) }
    var addingNote by rememberSaveable { mutableStateOf(false) }
    var room by rememberSaveable { mutableStateOf("") }
    var surface by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(message) {
        if (message == "Note saved.") note = ""
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (reviewing) OutlinedButton({ reviewing = false }) { Text("Live camera") }
        else OutlinedButton({ reviewing = true }) { Text("Review (${job.captures.size})") }
        TextButton({ addingNote = true }, enabled = !busy) { Text("Add note") }
        TextButton({ export(job.id) }, enabled = !busy) { Text("Export JSON") }
    }
    if (!model.syncConfigured) Text("Synchronization backend is not configured.")
    if (job.captures.isNotEmpty()) {
        val counts = job.captures.groupingBy { it.sync }.eachCount()
        Text("Sync · ${counts[SyncStatus.PENDING] ?: 0} pending · ${counts[SyncStatus.UPLOADING] ?: 0} syncing · " +
            "${counts[SyncStatus.RECEIVED] ?: 0} synchronized · ${counts[SyncStatus.FAILED] ?: 0} failed",
            style = MaterialTheme.typography.bodySmall)
    }

    if (reviewing) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton({ editing = true }, enabled = !busy) { Text("Rename job") }
            TextButton({ deleting = true }, enabled = !busy) { Text("Delete job") }
        }
        if (job.captures.isEmpty()) Text("No saved captures or notes.")
        if (job.draftLineItems.isNotEmpty()) {
            Text("Draft estimate", style = MaterialTheme.typography.titleMedium)
            job.draftLineItems.forEach { item ->
                Text("${item.code} · ${item.description ?: item.rationale}")
                Text("Quantity unknown · ${item.unit} · ${item.captureIds.size} linked observation(s) · Review required",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        job.captures.asReversed().forEach { capture ->
            key(capture.id) { SavedCapture(capture, model, busy) }
        }
    } else {
        camera { fresh ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button({ model.submit(JobCommand.CaptureNameplate) }, enabled = fresh && !busy) {
                    Text("Capture nameplate")
                }
                Button({ damage = true }, enabled = fresh && !busy) { Text("Capture damage") }
            }
        }
    }

    if (damage) {
        AlertDialog(
            onDismissRequest = { damage = false },
            title = { Text("Capture damage") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(room, { room = it }, label = { Text("Room") }, singleLine = true)
                    OutlinedTextField(surface, { surface = it }, label = { Text("Surface") }, singleLine = true)
                }
            },
            dismissButton = { TextButton({ damage = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    {
                        damage = false
                        model.submit(JobCommand.CaptureDamage(room, surface))
                    },
                    enabled = room.isNotBlank() && surface.isNotBlank() && !busy,
                ) { Text("Save damage") }
            },
        )
    }
    if (addingNote) {
        AlertDialog(
            onDismissRequest = { addingNote = false },
            title = { Text("Add note") },
            text = { OutlinedTextField(note, { note = it }, label = { Text("Note") }, minLines = 3) },
            dismissButton = { TextButton({ addingNote = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    {
                        addingNote = false
                        model.submit(JobCommand.AddNote(note))
                    },
                    enabled = note.isNotBlank() && !busy,
                ) { Text("Save note") }
            },
        )
    }
    if (editing) {
        TitleDialog("Rename job", job.title, { editing = false }) { title ->
            editing = false
            model.rename(title)
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete job?") },
            text = { Text("This removes the job and its locally saved evidence.") },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
            confirmButton = {
                Button({
                    deleting = false
                    model.delete()
                }, enabled = !busy) { Text("Delete job") }
            },
        )
    }
}

@Composable
private fun TitleDialog(title: String, initial: String, dismiss: () -> Unit, save: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value, { value = it }, label = { Text("Job name") }, singleLine = true) },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } },
        confirmButton = { Button({ save(value) }, enabled = value.isNotBlank()) { Text("Save job") } },
    )
}

@Composable
private fun SavedCapture(capture: CaptureRecord, model: JobViewModel, busy: Boolean) {
    var showing by rememberSaveable { mutableStateOf(false) }
    val label = when (val observation = capture.observation) {
        is Observation.Nameplate -> "Nameplate"
        is Observation.Damage -> "Damage · ${observation.room} · ${observation.surface}"
        is Observation.Note -> "Note"
    }
    HorizontalDivider()
    Text(label, style = MaterialTheme.typography.titleMedium)
    Text(capture.capturedAt, style = MaterialTheme.typography.bodySmall)
    val note = capture.observation as? Observation.Note
    if (note != null) Text(note.text)
    Text(when (capture.sync) {
        SyncStatus.PENDING -> "Upload pending"
        SyncStatus.UPLOADING -> "Syncing upload"
        SyncStatus.RECEIVED -> "Upload synchronized"
        SyncStatus.FAILED -> "Upload failed"
    })
    capture.syncError?.let { Text(it.replace('_', ' '), style = MaterialTheme.typography.bodySmall) }
    if (capture.sync == SyncStatus.FAILED && model.syncConfigured) {
        TextButton({ model.retrySync(capture.id) }, enabled = !busy) { Text("Retry synchronization") }
    }
    val status = when (capture.processing) {
        ProcessingStatus.PENDING -> "Extraction pending"
        ProcessingStatus.PROCESSING -> "Extraction processing"
        ProcessingStatus.COMPLETE -> "Extraction completed"
        ProcessingStatus.NEEDS_REVIEW -> "Extraction completed · Review required"
        ProcessingStatus.FAILED -> "Extraction failed"
    }
    Text(status)
    capture.extractionError?.let { Text(it.replace('_', ' '), style = MaterialTheme.typography.bodySmall) }
    if (capture.extraction != null) {
        val fields: List<Pair<String, ExtractedField<*>?>> = when (val observation = capture.observation) {
            is Observation.Nameplate -> with(observation.fields) {
                listOf("Make" to make, "Model" to this.model, "Serial number" to serialNumber, "Manufacture date" to manufactureDate)
            }
            is Observation.Damage -> with(observation.fields) {
                listOf("Room" to room, "Surface" to surface, "Visible damage" to damageType,
                    "Rough extent" to roughSize, "Measured area" to areaSqFt)
            }
            is Observation.Note -> with(observation.fields) {
                listOf("Observation" to this.observation, "Location" to location, "Category" to category, "Follow-up" to followUp)
            }
        }
        Text("Confidence scores are uncalibrated.", style = MaterialTheme.typography.bodySmall)
        fields.forEach { (name, field) -> ReviewField(name, field) }
    }
    if (capture.sync == SyncStatus.RECEIVED && capture.processing == ProcessingStatus.FAILED && model.syncConfigured) {
        TextButton({ model.retryExtraction(capture.id) }, enabled = !busy) { Text("Retry extraction") }
    }
    capture.evidence?.let { evidence ->
        if (evidence.availability == EvidenceAvailability.MISSING) Text("Saved image is missing.")
        else TextButton({ showing = true }) { Text("View image") }
    }
    if (showing) SavedImageDialog(capture, label, model) { showing = false }
}

@Composable
private fun ReviewField(name: String, field: ExtractedField<*>?) {
    val value = field?.value?.toString() ?: "Unavailable"
    val details = field?.let {
        val score = it.confidence?.let { confidence -> "${(confidence * 100).toInt()}%" } ?: "unscored"
        " · ${it.source} · $score" + if (it.requiresReview) " · review" else ""
    }.orEmpty()
    Text("$name: $value$details")
    field?.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun SavedImageDialog(capture: CaptureRecord, label: String, model: JobViewModel, close: () -> Unit) {
    val bitmap by produceState<Pair<Boolean, Bitmap?>>(false to null, capture) {
        value = true to model.preview(capture)
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text("Close") } },
        title = { Text(label) },
        text = {
            val image = bitmap.second
            if (image != null) {
                Image(
                    image.asImageBitmap(), "Saved DAT image",
                    Modifier.fillMaxWidth().height(280.dp), contentScale = ContentScale.Fit,
                )
            } else {
                Text(if (bitmap.first) "Saved image is unavailable." else "Loading image…")
            }
        },
    )
}
