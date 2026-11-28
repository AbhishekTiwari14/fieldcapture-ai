package com.conzo.fieldcapture.jobs

import kotlinx.coroutines.CancellationException

internal class CommandOutcome private constructor(val message: String, val isRetake: Boolean = false) {
    companion object {
        val IMAGE_SAVED = CommandOutcome("Image saved.")
        val EVALUATION_SAVED = CommandOutcome("Evaluation frame saved.")
        val EVALUATION_IMAGES_ONLY = CommandOutcome("Turn off evaluation mode to save a note.")
        val NOTE_SAVED = CommandOutcome("Note saved.")
        val CAMERA_UNAVAILABLE = CommandOutcome("Camera unavailable. Wait for a fresh view and try again.")
        val IMAGE_FAILED = CommandOutcome("Could not save the image. Check available storage and try again.")
        val NOTE_FAILED = CommandOutcome("Could not save the note.")
        val MISSING_LOCATION = CommandOutcome("Enter both room and surface.")
        val MISSING_NOTE = CommandOutcome("Enter a note first.")
        val BUSY = CommandOutcome("A job operation is in progress. Please repeat.")
        val NO_JOB = CommandOutcome("Open a job to save an observation.")
        fun retake(guidance: String) = CommandOutcome("Retake. $guidance", isRetake = true)
    }
}

internal class JobCommandExecutor(
    private val captureImage: suspend (String, Observation) -> CommandOutcome,
    private val saveNote: suspend (String, Observation.Note) -> Unit,
    private val reportFailure: (Exception) -> Unit,
) {
    suspend fun execute(jobId: String, command: JobCommand): CommandOutcome = try {
        when (command) {
            JobCommand.CaptureNameplate -> captureImage(jobId, Observation.Nameplate())
            is JobCommand.CaptureDamage -> {
                if (command.room.isBlank() || command.surface.isBlank()) CommandOutcome.MISSING_LOCATION
                else captureImage(jobId, Observation.Damage(command.room.trim(), command.surface.trim()))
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
}
