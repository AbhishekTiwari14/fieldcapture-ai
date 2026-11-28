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
import com.conzo.fieldcapture.jobs.ExtractionClient
import com.conzo.fieldcapture.jobs.ExtractionHttpException
import com.conzo.fieldcapture.jobs.ImageSource
import com.conzo.fieldcapture.jobs.JobCommand
import com.conzo.fieldcapture.jobs.JobCommandExecutor
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.JobSummary
import com.conzo.fieldcapture.jobs.Observation
import com.conzo.fieldcapture.jobs.ProcessingStatus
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class JobUiState(
    val jobs: List<JobSummary> = emptyList(),
    val active: JobRecord? = null,
    val busy: Boolean = false,
    val message: String = "",
    val extracting: String? = null,
)

internal class JobViewModel(
    application: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val app = application as FieldCaptureApplication
    private val store = app.jobs
    private val resolver = application.contentResolver
    private val extraction = ExtractionClient(BuildConfig.EXTRACTION_URL)
    val dat = DatCamera(app.datInitialization)
    val mock = if (BuildConfig.DEBUG) MockControls(application, dat) else null

    private val _state = MutableStateFlow(JobUiState())
    val state = _state.asStateFlow()
    private val imageCapture = DatImageCapture(dat, store,
        File(application.filesDir, "quality-rejections").takeIf { BuildConfig.DEBUG })
    private val commands = JobCommandExecutor(
        captureImage = { id, observation ->
            val source = if (mock?.state?.value?.enabled == true) ImageSource.MOCK else ImageSource.DAT
            imageCapture.capture(id, observation, source)
        },
        saveNote = { id, note -> store.saveNote(id, note) },
        reportFailure = { Log.w("FieldCaptureJobs", "Command save failed (${it.javaClass.simpleName})") },
    )
    val voice = VoiceWalkthrough(application, viewModelScope) { jobId, command ->
        submitCommand(jobId, command).await()
    }

    init { refresh() }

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
        _state.update { it.copy(active = null) }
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
        _state.update { it.copy(active = null) }
        reload("Job deleted.")
    }

    fun startVoice() {
        _state.value.active?.id?.let(voice::start)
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

    suspend fun preview(capture: CaptureRecord): Bitmap? = try {
        capture.evidence?.let { store.preview(it) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    fun extract(captureId: String) {
        val job = _state.value.active ?: return
        if (_state.value.extracting != null || job.captures.none { it.id == captureId }) return
        _state.update { it.copy(extracting = captureId) }
        viewModelScope.launch {
            var lines: List<String>? = null
            try {
                val capture = store.updateExtraction(job.id, captureId) {
                    it.copy(processing = ProcessingStatus.PROCESSING, extractionError = null)
                } ?: return@launch
                refreshExtractionJob(job.id)
                val png = capture.evidence?.let { store.imageForExtraction(it) }
                val ocrLines = if (capture.observation is Observation.Nameplate && png != null && capture.ocrLines.isEmpty()) {
                    extraction.readOcr(png)
                } else capture.ocrLines
                lines = ocrLines
                val result = extraction.process(job.id, capture.copy(ocrLines = ocrLines), png)
                store.updateExtraction(job.id, captureId) { result.applyTo(it).copy(ocrLines = ocrLines) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val code = when (failure) {
                    is ExtractionHttpException -> "http_${failure.status}"
                    is IOException -> "backend_or_evidence_unavailable"
                    else -> "invalid_extraction_result"
                }
                Log.w("FieldCaptureJobs", "Extraction failed ($code)")
                try {
                    store.updateExtraction(job.id, captureId) {
                        it.copy(processing = ProcessingStatus.FAILED, extractionError = code, ocrLines = lines ?: it.ocrLines)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (_state.value.active?.id == job.id) showMessage("Could not update extraction status. Try again.")
                }
            } finally {
                try {
                    refreshExtractionJob(job.id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (_state.value.active?.id == job.id) showMessage("Could not refresh extraction status. Reopen the job.")
                } finally {
                    _state.update { it.copy(extracting = null) }
                }
            }
        }
    }

    private suspend fun refreshExtractionJob(jobId: String) {
        val updated = store.load(jobId) ?: return
        _state.update { if (it.active?.id == jobId) it.copy(active = updated) else it }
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
        extraction.close()
        voice.close()
        imageCapture.close()
        try {
            dat.close()
        } finally {
            mock?.close()
        }
    }
}
