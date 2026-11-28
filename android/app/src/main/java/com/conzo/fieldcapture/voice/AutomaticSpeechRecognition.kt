package com.conzo.fieldcapture.voice

import kotlinx.coroutines.flow.onEach

internal class AutomaticSpeechRecognition(
    private val native: SpeechRecognition,
    private val vosk: SpeechRecognition,
    private val canCheckNativeModel: () -> Boolean,
) : SpeechRecognition {
    override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) {
        when (model) {
            SpeechModel.ANDROID -> native.useSession(model, block)
            SpeechModel.AUTO -> {
                val reason = tryNative(block) ?: return
                vosk.useSession(SpeechModel.US) { session -> block(session.copy(selectionMessage = reason)) }
            }
            else -> vosk.useSession(model, block)
        }
    }

    // A switch is safe until the first ready or final event. After that, leave errors
    // with the active provider so a command or a pending confirmation is never replayed.
    private suspend fun tryNative(block: suspend (SpeechSession) -> Unit): String? {
        if (!canCheckNativeModel()) return "Android could not verify an offline model. Using bundled Vosk."
        var started = false
        repeat(2) { attempt ->
            try {
                native.useSession(SpeechModel.ANDROID) { session ->
                    block(session.copy(listen = { phrases ->
                        session.listen(phrases).onEach { event ->
                            if (event is SpeechEvent.Listening || event is SpeechEvent.Transcript && event.isFinal) {
                                started = true
                            }
                        }
                    }))
                }
                return null
            } catch (failure: NativeSpeechFailure) {
                if (started) throw failure
                if (failure.modelMissing) return "No installed Android offline English model. Using bundled Vosk."
                if (attempt == 1) return "Android recognition could not start (${failure.detail}). Using bundled Vosk."
            }
        }
        return null
    }
}
