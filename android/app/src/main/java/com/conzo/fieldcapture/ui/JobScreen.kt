package com.conzo.fieldcapture.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.conzo.fieldcapture.BuildConfig
import com.conzo.fieldcapture.JobUiState
import com.conzo.fieldcapture.JobViewModel
import com.conzo.fieldcapture.jobs.EvaluationSplit
import com.conzo.fieldcapture.jobs.JobCommand
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.JobSummary
import com.conzo.fieldcapture.voice.ParsedCommand
import com.conzo.fieldcapture.voice.SpeechModel
import com.conzo.fieldcapture.voice.VoiceStatus
import com.conzo.fieldcapture.voice.VoiceUiState
import kotlinx.coroutines.launch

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
    val job = state.active
    var creating by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = job != null) { model.goToList() }

    FieldTheme {
        Scaffold(topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("FieldCapture", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge)
                        Text(job?.title ?: "Jobs", style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    }
                    if (job != null) TextButton(model::goToList, enabled = !state.busy) { Text("All jobs") }
                }
            }
        }) { padding ->
            val content = Modifier.padding(padding).fillMaxSize()
            key(job?.id) {
                if (job == null) {
                    JobList(state, content, { creating = true }, model::open, model::refresh)
                } else {
                    Workspace(job, state, model, content, startVoice, openSettings, export) { status, mock ->
                        CameraSetup(model, status, mock, requestNearby, requestCamera, requestDat, registerDat, openSettings)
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
private fun JobList(
    state: JobUiState, modifier: Modifier, create: () -> Unit, open: (String) -> Unit, retry: () -> Unit,
) {
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item {
            Button(create, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !state.busy) { Text("New job") }
        }
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.message.isNotBlank()) item {
            Feedback(state.message)
            if (state.message == "Could not load jobs.") TextButton(retry) { Text("Retry loading jobs") }
        }
        if (state.jobs.isEmpty() && !state.busy && state.message.isEmpty()) item {
            EmptyPanel("No jobs yet", "Create a job to start an inspection.")
        }
        items(state.jobs, key = JobSummary::id) { job ->
            OutlinedCard({ open(job.id) }, Modifier.fillMaxWidth(), enabled = !state.busy) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${job.observationCount} ${if (job.observationCount == 1) "observation" else "observations"} · ${displayDate(job.updatedAt)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        job.failedCount > 0 -> StatusTag("${job.failedCount} upload ${if (job.failedCount == 1) "needs" else "need"} retry", Tone.ERROR)
                        job.uploadingCount > 0 -> StatusTag("Uploading", Tone.ACTIVE)
                        job.pendingCount > 0 -> StatusTag("${job.pendingCount} awaiting upload", Tone.WARNING)
                        job.observationCount > 0 -> StatusTag("Up to date", Tone.ACTIVE)
                        else -> StatusTag("Nothing to upload")
                    }
                }
            }
        }
    }
}

@Composable
private fun Workspace(
    job: JobRecord,
    state: JobUiState,
    model: JobViewModel,
    modifier: Modifier,
    startVoice: () -> Unit,
    openSettings: () -> Unit,
    export: (String) -> Unit,
    cameraSetup: @Composable (com.conzo.fieldcapture.wearable.DatStatus, com.conzo.fieldcapture.wearable.MockStatus?) -> Unit,
) {
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var damage by rememberSaveable { mutableStateOf(false) }
    var addingNote by rememberSaveable { mutableStateOf(false) }
    var room by rememberSaveable { mutableStateOf("") }
    var surface by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val busy = state.busy
    val message = state.message
    BackHandler(enabled = reviewing) { reviewing = false }

    LaunchedEffect(message) {
        if (message == "Note saved.") note = ""
    }

    Column(modifier) {
        SecondaryTabRow(if (reviewing) 1 else 0) {
            val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
            Tab(!reviewing, { reviewing = false }, text = { Text("Live camera") }, unselectedContentColor = inactiveColor)
            Tab(reviewing, { reviewing = true }, text = { Text("Review (${job.captures.size})") }, unselectedContentColor = inactiveColor)
        }
        if (reviewing) {
            CaptureReview(job, model, busy, message, { export(job.id) }, { editing = true }, { deleting = true })
        } else {
            LiveInspection(model, state, startVoice, openSettings, { damage = true }, { addingNote = true }, cameraSetup)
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
private fun LiveInspection(
    model: JobViewModel,
    state: JobUiState,
    startVoice: () -> Unit,
    openSettings: () -> Unit,
    damage: () -> Unit,
    addNote: () -> Unit,
    cameraSetup: @Composable (com.conzo.fieldcapture.wearable.DatStatus, com.conzo.fieldcapture.wearable.MockStatus?) -> Unit,
) {
    val dat by model.dat.status.collectAsStateWithLifecycle()
    val mock = model.mock?.state?.collectAsStateWithLifecycle()?.value
    val voice by model.voice.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val previewHeight = (maxHeight * .39f).coerceIn(170.dp, 320.dp)
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                CameraPreview(model, dat, mock, previewHeight) {
                    toolsOpen = true
                    setupOpen = true
                    scope.launch { list.scrollToItem(3) }
                }
            }
            item { VoicePanel(voice, state.busy, state.message, startVoice, model.voice::stop, openSettings) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Manual capture", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton({ model.submit(JobCommand.CaptureNameplate) }, Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = dat.canCapture && !state.busy, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text("Nameplate")
                        }
                        OutlinedButton(damage, Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = dat.canCapture && !state.busy, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text("Damage")
                        }
                        OutlinedButton(addNote, Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = !state.busy && state.evaluationSplit == null, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text("Add note")
                        }
                    }
                }
            }
            item {
                val split = state.evaluationSplit
                Disclosure("Inspection tools", toolsOpen, { toolsOpen = !toolsOpen },
                    if (split == null) "Camera setup and diagnostics" else "Evaluation capture · ${split.label}") {
                    Disclosure("Camera setup", setupOpen, { setupOpen = !setupOpen }) { cameraSetup(dat, mock) }
                    Disclosure("Voice diagnostics") { VoiceDiagnostics(voice, model.voice.models, model.voice::selectModel) }
                    if (BuildConfig.DEBUG) Disclosure("Evaluation capture", split?.label ?: "Off") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            (listOf(null) + EvaluationSplit.entries).forEach { option ->
                                TextButton({ model.setEvaluationSplit(option) }, enabled = !state.busy && split != option) {
                                    Text(option?.label ?: "Off")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePanel(
    voice: VoiceUiState, busy: Boolean, captureMessage: String, start: () -> Unit, stop: () -> Unit,
    openSettings: () -> Unit,
) {
    val (label, tone) = when (voice.status) {
        VoiceStatus.PAUSED -> "Microphone off" to Tone.NEUTRAL
        VoiceStatus.STARTING -> "Starting microphone" to Tone.NEUTRAL
        VoiceStatus.LISTENING -> "Listening" to Tone.ACTIVE
        VoiceStatus.PROCESSING -> "Working" to Tone.WARNING
        VoiceStatus.SPEAKING -> "Voice feedback" to Tone.ACTIVE
        VoiceStatus.ERROR -> "Voice unavailable" to Tone.ERROR
    }
    val feedback = when {
        voice.status == VoiceStatus.ERROR && voice.message.startsWith("Android on-device recognition stopped") ->
            "Android speech stopped. Retry voice or choose the Vosk fallback in Voice diagnostics."
        voice.status == VoiceStatus.ERROR || voice.status == VoiceStatus.SPEAKING -> voice.message
        busy -> "Saving observation…"
        else -> captureMessage.takeUnless { it == "Job created." }.orEmpty()
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(3.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Voice control", style = MaterialTheme.typography.titleMedium)
                    StatusTag(label, tone)
                }
                when {
                    !voice.requested -> Button(start, Modifier.heightIn(min = 48.dp)) { Text("Start voice") }
                    voice.status == VoiceStatus.ERROR -> {
                        Button(start, Modifier.heightIn(min = 48.dp)) { Text(if (voice.micGranted) "Retry voice" else "Allow microphone") }
                        TextButton(stop) { Text("Stop voice") }
                    }
                    else -> OutlinedButton(stop, Modifier.heightIn(min = 48.dp)) { Text("Stop voice") }
                }
            }
            if (feedback.isNotBlank()) Feedback(feedback)
            else Text("Say “capture nameplate”, “capture damage” with a location, or “note” with an observation.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (voice.requested && !voice.micGranted) TextButton(openSettings) { Text("App settings") }
        }
    }
}

@Composable
internal fun Feedback(message: String) {
    val colors = MaterialTheme.colorScheme
    val tone = when {
        message.startsWith("Retake", ignoreCase = true) -> colors.tertiaryContainer to colors.onTertiaryContainer
        message.startsWith("Could not", ignoreCase = true) || message.contains("unavailable", ignoreCase = true) ->
            colors.errorContainer to colors.onErrorContainer
        message.contains("saved", ignoreCase = true) -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Surface(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, shape = MaterialTheme.shapes.medium,
        color = tone.first, contentColor = tone.second) {
        Text(message, Modifier.padding(horizontal = 10.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun VoiceDiagnostics(voice: VoiceUiState, models: List<SpeechModel>, selectModel: (SpeechModel) -> Unit) {
    if (voice.status == VoiceStatus.ERROR) Text(voice.message)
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
