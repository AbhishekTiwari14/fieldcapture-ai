package com.conzo.fieldcapture.voice

import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticSpeechRecognitionTest {
    @Test
    fun automaticUsesNativeWhenReady() = runBlocking {
        val routing = Routing()
        assertEquals(listOf(SpeechModel.ANDROID), routing.listen(SpeechModel.AUTO).map { it.model })
        assertEquals(listOf(SpeechModel.ANDROID), routing.starts)
    }

    @Test
    fun automaticUsesBundledModelWhenNativeIsUnavailable() = runBlocking {
        val routing = Routing(canCheck = false)
        val session = routing.listen(SpeechModel.AUTO).single()
        assertEquals(SpeechModel.US, session.model)
        assertTrue(session.selectionMessage.contains("bundled Vosk"))
        assertEquals(listOf(SpeechModel.US), routing.starts)
    }

    @Test
    fun automaticSkipsRetryWhenInstalledEnglishModelIsMissing() = runBlocking {
        val routing = Routing { throw NativeSpeechFailure(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) }
        assertEquals(SpeechModel.US, routing.listen(SpeechModel.AUTO).last().model)
        assertEquals(listOf(SpeechModel.ANDROID, SpeechModel.US), routing.starts)
    }

    @Test
    fun automaticRetriesStartupThenUsesBundledVoskForPersistentFailure() = runBlocking {
        val routing = Routing { throw NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED, "en-GB") }
        val sessions = routing.listen(SpeechModel.AUTO)
        assertEquals(listOf(SpeechModel.ANDROID, SpeechModel.ANDROID, SpeechModel.US), routing.starts)
        assertTrue(sessions.last().selectionMessage.contains("error 11, en-GB"))
    }

    @Test
    fun automaticKeepsNativeIfStartupRetrySucceeds() = runBlocking {
        val routing = Routing { attempt ->
            if (attempt == 1) throw NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)
        }
        assertEquals(SpeechModel.ANDROID, routing.listen(SpeechModel.AUTO).last().model)
        assertEquals(listOf(SpeechModel.ANDROID, SpeechModel.ANDROID), routing.starts)
    }

    @Test
    fun automaticDoesNotSwitchDuringAnActiveWalkthrough() = runBlocking {
        val routing = Routing(failAfterReady = true)
        val failure = runCatching { routing.listen(SpeechModel.AUTO) }.exceptionOrNull()
        assertTrue(failure is NativeSpeechFailure)
        assertEquals(listOf(SpeechModel.ANDROID), routing.starts)
    }

    @Test
    fun manualSelectionsUseOnlyTheRequestedProvider() = runBlocking {
        val routing = Routing { throw NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED) }
        assertEquals(SpeechModel.INDIA, routing.listen(SpeechModel.INDIA).single().model)
        assertTrue(runCatching { routing.listen(SpeechModel.ANDROID) }.exceptionOrNull() is NativeSpeechFailure)
        assertEquals(listOf(SpeechModel.INDIA, SpeechModel.ANDROID), routing.starts)
    }

    private class Routing(
        canCheck: Boolean = true,
        failAfterReady: Boolean = false,
        beforeNativeReady: (Int) -> Unit = {},
    ) {
        val starts = mutableListOf<SpeechModel>()
        private val native = object : SpeechRecognition {
            override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) {
                starts += model
                block(SpeechSession(model) {
                    flow {
                        beforeNativeReady(starts.count { it == SpeechModel.ANDROID })
                        emit(SpeechEvent.Listening())
                        if (failAfterReady) throw NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)
                    }
                })
            }
        }
        private val vosk = object : SpeechRecognition {
            override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) {
                starts += model
                block(SpeechSession(model) { flow { emit(SpeechEvent.Listening()) } })
            }
        }
        private val recognition = AutomaticSpeechRecognition(native, vosk) { canCheck }

        suspend fun listen(model: SpeechModel): List<SpeechSession> {
            val sessions = mutableListOf<SpeechSession>()
            recognition.useSession(model) { session ->
                sessions += session
                session.listen(emptyList()).collect()
            }
            return sessions
        }
    }
}
