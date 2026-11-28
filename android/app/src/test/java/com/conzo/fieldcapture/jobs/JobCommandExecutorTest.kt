package com.conzo.fieldcapture.jobs

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class JobCommandExecutorTest {
    @Test fun routesDamageMetadataAndNoteToTheActiveJob() = runBlocking {
        val writes = mutableListOf<Pair<String, Observation>>()
        val commands = JobCommandExecutor(
            captureImage = { id, image ->
                writes += id to image
                CommandOutcome.IMAGE_SAVED
            },
            saveNote = { id, note -> writes += id to note },
            reportFailure = { throw AssertionError(it) },
        )
        assertEquals(CommandOutcome.IMAGE_SAVED, commands.execute("job", JobCommand.CaptureDamage("Kitchen", "North wall")))
        assertEquals(CommandOutcome.NOTE_SAVED, commands.execute("job", JobCommand.AddNote("Cabinet soft.")))
        assertEquals(
            listOf("job" to Observation.Damage("Kitchen", "North wall"), "job" to Observation.Note("Cabinet soft.")), writes,
        )
    }

    @Test fun successWaitsForTheSaveToReturn() = runBlocking {
        val durable = CompletableDeferred<Unit>()
        val commands = JobCommandExecutor(
            captureImage = { _, _ ->
                durable.await()
                CommandOutcome.IMAGE_SAVED
            },
            saveNote = { _, _ -> throw AssertionError("Unexpected note") },
            reportFailure = { throw AssertionError(it) },
        )
        val result = async(start = CoroutineStart.UNDISPATCHED) { commands.execute("job", JobCommand.CaptureNameplate) }
        assertFalse(result.isCompleted)
        durable.complete(Unit)
        assertEquals(CommandOutcome.IMAGE_SAVED, result.await())
    }

    @Test fun rejectsMissingDataAndUnavailableFramesAndReportsWriteFailure() = runBlocking {
        var imageAttempts = 0
        val failures = mutableListOf<Exception>()
        val commands = JobCommandExecutor(
            captureImage = { _, _ ->
                imageAttempts++
                CommandOutcome.CAMERA_UNAVAILABLE
            },
            saveNote = { _, _ -> throw IOException("Test storage failure") },
            reportFailure = failures::add,
        )
        assertEquals(CommandOutcome.MISSING_LOCATION, commands.execute("job", JobCommand.CaptureDamage("Kitchen", "")))
        assertEquals(0, imageAttempts)
        assertEquals(CommandOutcome.CAMERA_UNAVAILABLE, commands.execute("job", JobCommand.CaptureNameplate))
        assertEquals(CommandOutcome.NOTE_FAILED, commands.execute("job", JobCommand.AddNote("Cabinet soft.")))
        assertEquals(1, failures.size)
    }
}
