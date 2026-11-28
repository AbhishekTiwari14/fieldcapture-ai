package com.conzo.fieldcapture.voice

import android.content.Context
import android.os.Build
import android.util.Log
import com.conzo.fieldcapture.jobs.CommandOutcome
import com.conzo.fieldcapture.jobs.JobCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class VoiceStatus { PAUSED, STARTING, LISTENING, PROCESSING, SPEAKING, ERROR }

internal data class VoiceAttempt(
    val turn: Int,
    val transcript: String,
    val parsed: ParsedCommand,
    val model: SpeechModel,
    val constrained: String? = null,
    val feedback: String = "",
    val playbackCompleted: Boolean? = null,
    val listeningMs: Long? = null,
)

internal data class VoiceUiState(
    val status: VoiceStatus = VoiceStatus.PAUSED,
    val message: String = "Voice paused",
    val requested: Boolean = false,
    val micGranted: Boolean = false,
    val selectedModel: SpeechModel = SpeechModel.AUTO,
    val activeModel: SpeechModel? = null,
    val selectionMessage: String = "",
    val listeningTurn: Int = 0,
    val partial: String = "",
    val audio: String = "",
    val attempts: List<VoiceAttempt> = emptyList(),
)

internal class VoiceWalkthrough(
    scope: CoroutineScope,
    private val recognition: SpeechRecognition,
    private val feedback: VoiceFeedback,
    val models: List<SpeechModel> = listOf(SpeechModel.AUTO, SpeechModel.US),
    private val execute: suspend (String, JobCommand) -> CommandOutcome,
) {
    constructor(
        context: Context,
        scope: CoroutineScope,
        execute: suspend (String, JobCommand) -> CommandOutcome,
    ) : this(scope,
        AutomaticSpeechRecognition(AndroidSpeechRecognition(context), VoskSpeechRecognition(context)) {
            Build.VERSION.SDK_INT >= 33 && AndroidSpeechRecognition.available(context)
        },
        SpokenFeedback(context),
        listOf(SpeechModel.AUTO) + VoskSpeechRecognition.availableModels(context) +
            listOfNotNull(SpeechModel.ANDROID.takeIf { AndroidSpeechRecognition.available(context) }), execute)

    private data class Inputs(
        val jobId: String? = null,
        val foreground: Boolean = false,
        val micGranted: Boolean = false,
        val retry: Int = 0,
        val model: SpeechModel = SpeechModel.AUTO,
        val announcement: String? = null,
    )

    private val inputs = MutableStateFlow(Inputs())
    private val _state = MutableStateFlow(VoiceUiState())
    val state = _state.asStateFlow()

    private val worker = scope.launch { inputs.collectLatest { run(it) } }

    fun start(jobId: String) = inputs.update { it.copy(jobId = jobId, retry = it.retry + 1) }
    fun stop() = inputs.update { it.copy(jobId = null, announcement = null) }
    fun announceRetake(message: String) = inputs.update {
        if (it.foreground) it.copy(announcement = message, retry = it.retry + 1) else it
    }

    fun selectModel(model: SpeechModel) = inputs.update {
        if (it.jobId == null && model in models) it.copy(model = model) else it
    }

    fun clearDiagnostics() = _state.update { it.copy(listeningTurn = 0, partial = "", audio = "", attempts = emptyList()) }
    fun setForeground(foreground: Boolean) = inputs.update {
        it.copy(foreground = foreground, announcement = it.announcement.takeIf { foreground })
    }
    fun setMicPermission(granted: Boolean) = inputs.update { it.copy(micGranted = granted) }

    private suspend fun run(input: Inputs) {
        _state.update { it.copy(activeModel = null, selectionMessage = "", audio = "") }
        val announcement = input.announcement
        if (input.foreground && announcement != null) {
            try {
                publish(input, VoiceStatus.SPEAKING, announcement)
                if (feedback.prepare() && feedback.speak(announcement)) delay(300)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("FieldCaptureVoice", "Retake feedback failed (${failure.javaClass.simpleName})")
            } finally {
                feedback.close()
                inputs.compareAndSet(input, input.copy(announcement = null))
            }
            return
        }
        val jobId = input.jobId
        if (jobId == null || !input.foreground) {
            publish(input, VoiceStatus.PAUSED, "Voice paused")
            return
        }
        if (!input.micGranted) {
            publish(input, VoiceStatus.ERROR, "Microphone permission is required. Allow access and retry.")
            return
        }
        try {
            publish(input, VoiceStatus.STARTING, "Starting offline voice…")
            if (!feedback.prepare()) {
                publish(input, VoiceStatus.ERROR, "Install an offline English voice in Android text-to-speech settings, then retry.")
                return
            }
            recognition.useSession(input.model) { session ->
                val dialogue = VoiceDialogue()
                if (inputs.value == input) _state.update {
                    it.copy(activeModel = session.model, selectionMessage = session.selectionMessage, audio = "")
                }
                while (inputs.value == input) {
                    var listeningAt: Long? = null
                    val transcript = session.listen(dialogue.phrases()).awaitFinalTranscript(
                        onListening = { ready ->
                            listeningAt = System.nanoTime()
                            dialogue.onListening()
                            if (inputs.value == input) _state.update {
                                it.copy(listeningTurn = it.listeningTurn + 1, partial = "", audio = ready.audio)
                            }
                            publish(input, VoiceStatus.LISTENING, "Listening for a command")
                        },
                        onPartial = { partial ->
                            if (inputs.value == input) _state.update { it.copy(partial = partial) }
                        },
                    )
                    currentCoroutineContext().ensureActive()
                    if (inputs.value != input) break
                    publish(input, VoiceStatus.PROCESSING, "Processing command…")
                    val result = dialogue.resolve(transcript)
                    val listeningMs = listeningAt?.let { (System.nanoTime() - it) / 1_000_000L }
                    _state.update {
                        val attempt = VoiceAttempt(it.listeningTurn, transcript.text, result, session.model,
                            transcript.constrained, listeningMs = listeningMs)
                        it.copy(partial = "", attempts = (listOf(attempt) + it.attempts).take(5))
                    }
                    val message = when (result) {
                        is ParsedCommand.Ready -> when (val outcome = execute(jobId, result.command)) {
                            CommandOutcome.NOTE_SAVED -> "Observation saved."
                            else -> if (outcome.isRetake) {
                                dialogue.awaitRetake(result.command)
                                "${outcome.message} Say retake when ready, or cancel."
                            } else outcome.message
                        }
                        is ParsedCommand.Clarify -> result.prompt
                        ParsedCommand.Unrecognized -> "Command not recognized."
                    }
                    if (inputs.value != input) break
                    publish(input, VoiceStatus.SPEAKING, message)
                    val played = feedback.speak(message)
                    if (inputs.value != input) break
                    _state.update {
                        val latest = it.attempts.first().copy(feedback = message, playbackCompleted = played)
                        it.copy(attempts = listOf(latest) + it.attempts.drop(1))
                    }
                    if (!played) {
                        publish(input, VoiceStatus.ERROR, "$message Offline speech feedback failed. Retry voice.")
                        break
                    }
                    delay(300) // Let speaker output decay before opening the microphone again.
                    publish(input, VoiceStatus.STARTING, "Reopening microphone…")
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: NativeSpeechFailure) {
            val detail = failure.detail
            Log.w("FieldCaptureVoice", "Android on-device recognition stopped ($detail)")
            publish(input, VoiceStatus.ERROR, "Android on-device recognition stopped ($detail). Stop voice to select Vosk.")
        } catch (failure: Exception) {
            Log.w("FieldCaptureVoice", "Offline voice failed (${failure.javaClass.simpleName})")
            publish(input, VoiceStatus.ERROR, "Offline voice stopped. Check microphone access, then retry voice.")
        } catch (failure: LinkageError) {
            Log.w("FieldCaptureVoice", "Voice library failed (${failure.javaClass.simpleName})")
            publish(input, VoiceStatus.ERROR, "This device could not load the offline voice library.")
        } finally {
            feedback.close()
        }
    }

    private fun publish(input: Inputs, status: VoiceStatus, message: String) {
        if (inputs.value == input) _state.update {
            it.copy(status = status, message = message, requested = input.jobId != null,
                micGranted = input.micGranted, selectedModel = input.model,
                partial = if (status == VoiceStatus.LISTENING) it.partial else "")
        }
    }

    fun close() {
        worker.cancel()
        feedback.close()
    }
}
