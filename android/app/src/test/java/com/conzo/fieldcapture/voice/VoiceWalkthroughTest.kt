package com.conzo.fieldcapture.voice

import com.conzo.fieldcapture.jobs.CommandOutcome
import com.conzo.fieldcapture.jobs.JobCommand
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWalkthroughTest {
    @Test fun closesInputDuringFeedbackAndOpensNewTurnAfterPlayback() = runBlocking {
        var microphoneOpen = false
        var turns = 0
        val recognition = object : SpeechRecognition {
            override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) = block(SpeechSession(model) {
                assertEquals(SpeechModel.INDIA, model)
                flow {
                    microphoneOpen = true
                    try {
                        turns++
                        emit(SpeechEvent.Listening())
                        if (turns == 1) {
                            emit(SpeechEvent.Transcript("capture nameplate", isFinal = true))
                        }
                        awaitCancellation()
                    } finally {
                        microphoneOpen = false
                    }
                }
            })
        }
        val started = CompletableDeferred<String>()
        val playback = CompletableDeferred<Boolean>()
        val feedback = object : VoiceFeedback {
            override suspend fun prepare() = true
            override suspend fun speak(message: String): Boolean {
                started.complete(message)
                return playback.await()
            }
            override fun close() = Unit
        }
        val executed = mutableListOf<JobCommand>()
        val walkthrough = VoiceWalkthrough(this, recognition, feedback, SpeechModel.entries) { _, command ->
            executed += command
            CommandOutcome.IMAGE_SAVED
        }
        try {
            walkthrough.setForeground(true)
            walkthrough.setMicPermission(true)
            walkthrough.selectModel(SpeechModel.INDIA)
            walkthrough.start("test-job")
            walkthrough.selectModel(SpeechModel.US)
            assertEquals("Image saved.", withTimeout(5_000) { started.await() })
            assertFalse(microphoneOpen)
            assertEquals(1, walkthrough.state.value.listeningTurn)
            assertEquals(listOf(JobCommand.CaptureNameplate), executed)
            playback.complete(true)
            val listening = withTimeout(5_000) {
                walkthrough.state.first { it.listeningTurn == 2 && it.status == VoiceStatus.LISTENING }
            }
            assertTrue(microphoneOpen)
            assertEquals(true, listening.attempts.single().playbackCompleted)
        } finally {
            walkthrough.close()
        }
    }
}
