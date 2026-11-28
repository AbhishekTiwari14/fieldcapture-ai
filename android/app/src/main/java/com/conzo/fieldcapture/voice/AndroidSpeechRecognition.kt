package com.conzo.fieldcapture.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal class NativeSpeechFailure(val code: Int, language: String? = null) : IOException("Android recognition error $code") {
    val detail = "error $code" + (language?.let { ", $it" } ?: "")
    val modelMissing = code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
        code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
}

internal class AndroidSpeechRecognition(private val context: Context) : SpeechRecognition {
    companion object {
        fun available(context: Context) = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        fun request(language: String = "en-US") = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) {
        var language: String? = null
        block(SpeechSession(model) { listen { recognizer ->
            language ?: installedEnglish(recognizer).also { language = it }
        } })
    }

    private suspend fun installedEnglish(recognizer: SpeechRecognizer): String {
        if (Build.VERSION.SDK_INT < 33) return "en-US"
        val installed = withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine<List<String>> { pending ->
                recognizer.checkRecognitionSupport(request(), context.mainExecutor, object : RecognitionSupportCallback {
                    override fun onSupportResult(result: RecognitionSupport) {
                        if (pending.isActive) pending.resume(result.installedOnDeviceLanguages)
                    }

                    override fun onError(error: Int) {
                        if (pending.isActive) pending.resumeWith(Result.failure(NativeSpeechFailure(error)))
                    }
                })
            }
        }
        if (installed == null) throw NativeSpeechFailure(SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT)
        return listOf("en-IN", "en-US", "en-GB").firstOrNull { it in installed }
            ?: installed.firstOrNull { it == "en" || it.startsWith("en-") }
            ?: throw NativeSpeechFailure(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
    }

    private fun listen(chooseLanguage: suspend (SpeechRecognizer) -> String): Flow<SpeechEvent> = flow {
        while (true) {
            var final: SpeechEvent.Transcript? = null
            attempt(chooseLanguage).collect { event ->
                if (event is SpeechEvent.Transcript && event.isFinal) final = event
                else emit(event)
            }
            // The service has been cancelled and destroyed before the command or TTS starts.
            val transcript = final
            if (transcript != null) {
                emit(transcript)
                break
            }
            delay(350)
        }
    }.flowOn(Dispatchers.Main.immediate)

    private fun attempt(chooseLanguage: suspend (SpeechRecognizer) -> String): Flow<SpeechEvent> = callbackFlow {
        val recognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } catch (_: UnsupportedOperationException) {
            throw NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)
        }
        try {
            val language = chooseLanguage(recognizer)
            var ready = false
            val startupTimeout = launch {
                delay(8_000)
                if (!ready) close(NativeSpeechFailure(SpeechRecognizer.ERROR_SERVER_DISCONNECTED, language))
            }
            val listener = object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    ready = true
                    startupTimeout.cancel()
                    trySend(SpeechEvent.Listening("Android on-device recognition · $language"))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    bestText(partialResults)?.let { trySend(SpeechEvent.Transcript(it, isFinal = false)) }
                }

                override fun onResults(results: Bundle?) {
                    val final = bestText(results)
                    if (final != null) trySend(SpeechEvent.Transcript(final, isFinal = true))
                    if (ready || final != null) close()
                    else close(NativeSpeechFailure(SpeechRecognizer.ERROR_NO_MATCH, language))
                }

                override fun onError(error: Int) {
                    if (ready && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) close()
                    else close(NativeSpeechFailure(error, language))
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
            recognizer.setRecognitionListener(listener)
            recognizer.startListening(request(language))
            awaitClose { startupTimeout.cancel() }
        } finally {
            try {
                recognizer.cancel()
            } finally {
                recognizer.destroy()
            }
        }
    }

    private fun bestText(results: Bundle?): String? = results
        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf(String::isNotBlank)
}
