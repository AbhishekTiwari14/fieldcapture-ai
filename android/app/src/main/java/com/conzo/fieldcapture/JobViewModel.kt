package com.conzo.fieldcapture

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.conzo.fieldcapture.jobs.CaptureRecord
import com.conzo.fieldcapture.jobs.ImageSource
import com.conzo.fieldcapture.jobs.JobCommand
import com.conzo.fieldcapture.jobs.JobRecord
import com.conzo.fieldcapture.jobs.JobSummary
import com.conzo.fieldcapture.jobs.Observation
import com.conzo.fieldcapture.jobs.timestamp
import com.conzo.fieldcapture.wearable.DatCamera
import com.conzo.fieldcapture.wearable.MockControls
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
)

internal class JobViewModel(
    application: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val store = (application as FieldCaptureApplication).jobs
    private val resolver = application.contentResolver
    val dat = DatCamera(application)
    val mock = if (BuildConfig.DEBUG) MockControls(application, dat) else null

    private val _state = MutableStateFlow(JobUiState())
    val state = _state.asStateFlow()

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
        dat.stop()
        saved.remove<String>("activeJob")
        _state.update { it.copy(active = null) }
        reload("Job deleted.")
    }

    fun submit(command: JobCommand) {
        if (command is JobCommand.AddNote) {
            if (command.text.isBlank()) return showMessage("Enter a note first.")
            withActiveJob("Could not save the note.") { id ->
                store.saveNote(id, Observation.Note(command.text))
                reload("Note saved.")
            }
            return
        }
        if (_state.value.busy) return
        val observation = when (command) {
            JobCommand.CaptureNameplate -> Observation.Nameplate()
            is JobCommand.CaptureDamage -> {
                if (command.room.isBlank() || command.surface.isBlank()) {
                    return showMessage("Enter both room and surface.")
                }
                Observation.Damage(command.room.trim(), command.surface.trim())
            }
            is JobCommand.AddNote -> return
        }
        val frame = dat.latestValidFrame() ?: return showMessage("Wait for a fresh DAT frame.")
        val frameAge = (SystemClock.elapsedRealtime() - frame.arrivedAtMs).coerceAtLeast(0)
        val capturedAt = timestamp(Instant.now().minusMillis(frameAge))
        val source = if (mock?.state?.value?.enabled == true) ImageSource.MOCK else ImageSource.DAT
        withActiveJob("Could not save the image. Check available storage and try again.") { id ->
            store.saveImage(id, observation, frame, capturedAt, source)
            reload("Image saved.")
        }
    }

    suspend fun preview(capture: CaptureRecord): Bitmap? = try {
        capture.evidence?.let { store.preview(it) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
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
        try {
            dat.close()
        } finally {
            mock?.close()
        }
    }
}
