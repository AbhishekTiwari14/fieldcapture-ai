package com.conzo.fieldcapture

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.conzo.fieldcapture.jobs.CaptureRecord
import com.conzo.fieldcapture.jobs.CommandOutcome
import com.conzo.fieldcapture.jobs.DatImageCapture
import com.conzo.fieldcapture.jobs.EvaluationArchive
import com.conzo.fieldcapture.jobs.EvaluationSplit
import com.conzo.fieldcapture.jobs.ImageSource
import com.conzo.fieldcapture.jobs.JobCommand
import com.conzo.fieldcapture.jobs.JobCommandExecutor
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.JobSummary
import com.conzo.fieldcapture.jobs.Observation
import com.conzo.fieldcapture.jobs.ProcessingStatus
import com.conzo.fieldcapture.jobs.SyncStatus
import com.conzo.fieldcapture.voice.VoiceWalkthrough
import com.conzo.fieldcapture.wearable.DatCamera
import com.conzo.fieldcapture.wearable.MockControls
import java.io.IOException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class JobUiState(
    val jobs: List<JobSummary> = emptyList(),
    val active: JobRecord? = null,
    val busy: Boolean = false,
    val message: String = "",
    val evaluationSplit: EvaluationSplit? = null,
)

internal class JobViewModel(
    application: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val app = application as FieldCaptureApplication
    private val store = app.jobs
    private val resolver = application.contentResolver
    val syncConfigured get() = app.sync.isConfigured
    val dat = DatCamera(app.datInitialization)
    val mock = if (BuildConfig.DEBUG) MockControls(application, dat) else null

    private val _state = MutableStateFlow(JobUiState())
    val state = _state.asStateFlow()
    private val imageCapture = DatImageCapture(dat, store,
        File(application.filesDir, "quality-rejections").takeIf { BuildConfig.DEBUG },
        EvaluationArchive(File(application.filesDir, "evaluation")).takeIf { BuildConfig.DEBUG })
    private val commands = JobCommandExecutor(
        captureImage = { id, observation ->
            val source = if (mock?.state?.value?.enabled == true) ImageSource.MOCK else ImageSource.DAT
            imageCapture.capture(id, observation, source, _state.value.evaluationSplit)
        },
        saveNote = { id, note -> store.saveNote(id, note) },
        reportFailure = { Log.w("FieldCaptureJobs", "Command save failed (${it.javaClass.simpleName})") },
    )
    val voice = VoiceWalkthrough(application, viewModelScope) { jobId, command ->
        submitCommand(jobId, command).await()
    }

    init {
        refresh()
        viewModelScope.launch {
            store.observeJobs().catch { Log.w("FieldCaptureJobs", "Could not observe job summaries", it) }
                .collect { summaries -> _state.update { it.copy(jobs = summaries) } }
        }
        viewModelScope.launch {
            state.map { it.active?.id }.distinctUntilChanged().collectLatest { id ->
                if (id == null) return@collectLatest
                store.observeCaptureChanges(id).collect {
                    try {
                        val updated = store.load(id) ?: return@collect
                        _state.update { if (it.active?.id == id) it.copy(active = updated) else it }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Log.w("FieldCaptureJobs", "Could not refresh synchronized captures", failure)
                    }
                }
            }
        }
    }

    fun refresh() = runAction("Could not load jobs.") { reload() }

    fun create(title: String) = runAction("Could not create the job.") {
        saved["activeJob"] = store.create(title).id
        reload("Job created.")
    }

    fun open(id: String) = runAction("Could not open the job.") {
        saved["activeJob"] = id
        reload()
    }

    fun goToList() = runAction("Could not load jobs.") {
        voice.stop()
        voice.clearDiagnostics()
        dat.stop()
        saved.remove<String>("activeJob")
        _state.update { it.copy(active = null, evaluationSplit = null) }
        reload()
    }

    fun rename(title: String) = withActiveJob("Could not rename the job.") { id ->
        store.rename(id, title)
        reload("Job renamed.")
    }

    fun delete() = withActiveJob("Could not delete the job.") { id ->
        store.delete(id)
        voice.stop()
        voice.clearDiagnostics()
        dat.stop()
        saved.remove<String>("activeJob")
        _state.update { it.copy(active = null, evaluationSplit = null) }
        reload("Job deleted.")
    }

    fun startVoice() {
        _state.value.active?.id?.let(voice::start)
    }

    fun setEvaluationSplit(split: EvaluationSplit?) {
        if (BuildConfig.DEBUG) _state.update { if (it.busy) it else it.copy(evaluationSplit = split, message = "") }
    }

    fun submit(command: JobCommand) {
        _state.value.active?.id?.let { id ->
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                val outcome = submitCommand(id, command).await()
                if (outcome.isRetake) voice.announceRetake(outcome.message)
            }
        }
    }

    // The save belongs to the job, so backgrounding or stopping voice only cancels its feedback.
    // Claim the same busy flag as touch actions before issuing any work that can suspend.
    private fun submitCommand(jobId: String, command: JobCommand) =
        viewModelScope.async(start = CoroutineStart.UNDISPATCHED) {
            if (_state.value.active?.id != jobId) return@async CommandOutcome.NO_JOB
            if (_state.value.busy) return@async CommandOutcome.BUSY
            if (_state.value.evaluationSplit != null && command is JobCommand.AddNote) {
                showMessage(CommandOutcome.EVALUATION_IMAGES_ONLY.message)
                return@async CommandOutcome.EVALUATION_IMAGES_ONLY
            }
            _state.update { it.copy(busy = true, message = "") }
            try {
                val outcome = commands.execute(jobId, command)
                if (outcome == CommandOutcome.IMAGE_SAVED || outcome == CommandOutcome.NOTE_SAVED) {
                    try {
                        reload(outcome.message)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Log.w("FieldCaptureJobs", "Could not refresh saved record (${failure.javaClass.simpleName})")
                        showMessage("${outcome.message} Reopen the job to refresh Review.")
                    }
                } else {
                    showMessage(outcome.message)
                }
                outcome
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }

    suspend fun preview(capture: CaptureRecord, thumbnail: Boolean = false): Bitmap? = try {
        capture.evidence?.let { store.preview(it, thumbnail) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    fun retrySync(captureId: String) = withActiveJob("Could not retry synchronization.") { jobId ->
        val entry = store.syncEntry(captureId)
        if (entry?.jobId != jobId) return@withActiveJob
        if (store.resetFailedUpload(captureId)) app.sync.enqueue(captureId, manual = true)
    }

    fun retryExtraction(captureId: String) = withActiveJob("Could not retry extraction.") { jobId ->
        val entry = store.syncEntry(captureId)
        if (entry?.jobId != jobId || entry.outbox.status != SyncStatus.RECEIVED ||
            entry.capture.processing != ProcessingStatus.FAILED
        ) return@withActiveJob
        store.updateExtraction(jobId, captureId) {
            it.copy(processing = ProcessingStatus.PENDING, extractionError = null, extractionAttempts = 0)
        }
        app.sync.enqueue(captureId, manual = true)
    }

    fun prepareExport(id: String) {
        saved["exportJob"] = id
    }

    fun finishExport(uri: Uri?) {
        val id = saved.remove<String>("exportJob") ?: return
        if (uri == null) return
        runAction("Could not write the JSON export.") {
            val json = store.export(id)
            withContext(Dispatchers.IO) {
                val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("No export stream.")
                output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
            }
            showMessage("Job JSON exported.")
        }
    }

    private suspend fun reload(message: String = "") {
        val active = saved.get<String>("activeJob")?.let { store.load(it) }
        val jobs = store.list()
        _state.update { it.copy(jobs = jobs, active = active, message = message) }
    }

    private fun withActiveJob(error: String, action: suspend (String) -> Unit) {
        val id = _state.value.active?.id ?: return
        runAction(error) { action(id) }
    }

    private fun runAction(error: String, action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = "") }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("FieldCaptureJobs", "$error (${failure.javaClass.simpleName})")
                showMessage(error)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun showMessage(message: String) {
        _state.update { it.copy(message = message) }
    }

    override fun onCleared() {
        voice.close()
        imageCapture.close()
        try {
            dat.close()
        } finally {
            mock?.close()
        }
    }
}
