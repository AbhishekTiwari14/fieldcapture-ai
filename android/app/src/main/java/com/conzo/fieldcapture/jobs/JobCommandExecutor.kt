package com.conzo.fieldcapture.jobs

import kotlinx.coroutines.CancellationException

internal enum class CommandOutcome(val message: String) {
    IMAGE_SAVED("Image saved."),
    NOTE_SAVED("Note saved."),
    CAMERA_UNAVAILABLE("Camera unavailable. Wait for a fresh view and try again."),
    IMAGE_FAILED("Could not save the image. Check available storage and try again."),
    NOTE_FAILED("Could not save the note."),
    MISSING_LOCATION("Enter both room and surface."),
    MISSING_NOTE("Enter a note first."),
    BUSY("A job operation is in progress. Please repeat."),
    NO_JOB("Open a job to save an observation."),
}

internal class JobCommandExecutor(
    private val saveImage: suspend (String, Observation) -> Boolean,
    private val saveNote: suspend (String, Observation.Note) -> Unit,
    private val reportFailure: (Exception) -> Unit,
) {
    suspend fun execute(jobId: String, command: JobCommand): CommandOutcome = try {
        when (command) {
            JobCommand.CaptureNameplate -> capture(jobId, Observation.Nameplate())
            is JobCommand.CaptureDamage -> {
                if (command.room.isBlank() || command.surface.isBlank()) CommandOutcome.MISSING_LOCATION
                else capture(jobId, Observation.Damage(command.room.trim(), command.surface.trim()))
            }
            is JobCommand.AddNote -> {
                if (command.text.isBlank()) CommandOutcome.MISSING_NOTE
                else {
                    saveNote(jobId, Observation.Note(command.text, originalTranscript = command.originalTranscript))
                    CommandOutcome.NOTE_SAVED
                }
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        reportFailure(failure)
        if (command is JobCommand.AddNote) CommandOutcome.NOTE_FAILED else CommandOutcome.IMAGE_FAILED
    }

    private suspend fun capture(jobId: String, observation: Observation): CommandOutcome =
        if (saveImage(jobId, observation)) CommandOutcome.IMAGE_SAVED else CommandOutcome.CAMERA_UNAVAILABLE
}
