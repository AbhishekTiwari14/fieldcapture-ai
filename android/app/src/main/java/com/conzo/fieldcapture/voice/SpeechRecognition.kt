package com.conzo.fieldcapture.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

internal enum class SpeechModel(val directory: String?, val label: String) {
    AUTO(null, "Automatic"),
    US("vosk-model-small-en-us-0.15", "US English"),
    INDIA("vosk-model-small-en-in-0.4", "Indian English"),
    ANDROID(null, "Android on-device"),
}

internal sealed interface SpeechEvent {
    data class Listening(val audio: String = "") : SpeechEvent
    data class Transcript(val text: String, val isFinal: Boolean, val constrained: String? = null) : SpeechEvent
}

internal data class SpeechSession(
    val model: SpeechModel,
    val selectionMessage: String = "",
    val listen: (List<String>) -> Flow<SpeechEvent>,
)

internal interface SpeechRecognition {
    suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit)
}

// Each subscription owns one utterance. Returning the first final closes its upstream,
// so partial, duplicate and late events cannot be carried into the next utterance.
internal suspend fun Flow<SpeechEvent>.awaitFinalTranscript(
    onListening: (SpeechEvent.Listening) -> Unit,
    onPartial: (String) -> Unit = {},
): SpeechEvent.Transcript {
    val event = first {
        when (it) {
            is SpeechEvent.Listening -> onListening(it)
            is SpeechEvent.Transcript -> if (!it.isFinal) onPartial(it.text)
        }
        it is SpeechEvent.Transcript && it.isFinal && it.text.isNotBlank()
    }
    return event as SpeechEvent.Transcript
}
