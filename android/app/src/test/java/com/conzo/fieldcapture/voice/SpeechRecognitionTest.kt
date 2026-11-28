package com.conzo.fieldcapture.voice

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechRecognitionTest {
    @Test fun takesOneFinalPerUtteranceAndAllowsIntentionalRepeats() = runBlocking {
        var listening = 0
        var released = 0
        var duplicateCallbacks = 0
        val partials = mutableListOf<String>()
        val events = callbackFlow {
            trySend(SpeechEvent.Listening())
            trySend(SpeechEvent.Transcript("capture nameplate", isFinal = false))
            trySend(SpeechEvent.Transcript("", isFinal = true))
            val result = SpeechEvent.Transcript("note replace the seal", isFinal = true)
            check(trySend(result).isSuccess)
            check(trySend(result).isSuccess)
            duplicateCallbacks++
            awaitClose { released++ }
        }

        repeat(2) {
            assertEquals("note replace the seal", events.awaitFinalTranscript({ listening++ }, partials::add).text)
        }
        assertEquals(2, listening)
        assertEquals(2, released)
        assertEquals(2, duplicateCallbacks)
        assertEquals(listOf("capture nameplate", "capture nameplate"), partials)
    }
}
