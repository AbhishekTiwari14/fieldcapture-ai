package com.conzo.fieldcapture.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal interface VoiceFeedback {
    suspend fun prepare(): Boolean
    suspend fun speak(message: String): Boolean
    fun close()
}

internal class SpokenFeedback(private val context: Context) : VoiceFeedback {
    private var engine: TextToSpeech? = null

    override suspend fun prepare(): Boolean {
        if (engine != null) return true
        val initialized = CompletableDeferred<Int>()
        val candidate = TextToSpeech(context) { initialized.complete(it) }
        try {
            if (withTimeoutOrNull(8_000) { initialized.await() } != TextToSpeech.SUCCESS) return false
            val defaultVoice = candidate.defaultVoice
            val voice = candidate.voices.orEmpty()
                .filter {
                    it.locale.language == Locale.ENGLISH.language && !it.isNetworkConnectionRequired &&
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it == defaultVoice }
                    .thenByDescending { it.locale == Locale.US }.thenByDescending { it.quality })
                .firstOrNull() ?: return false
            if (candidate.setVoice(voice) != TextToSpeech.SUCCESS) return false
            engine = candidate
            return true
        } finally {
            if (engine !== candidate) candidate.shutdown()
        }
    }

    override suspend fun speak(message: String): Boolean {
        val speaker = engine ?: return false
        val id = UUID.randomUUID().toString()
        val spoken = CompletableDeferred<Boolean>()
        val listener = object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { if (utteranceId == id) spoken.complete(true) }
            @Deprecated("Deprecated by Android")
            override fun onError(utteranceId: String?) { if (utteranceId == id) spoken.complete(false) }
            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == id) spoken.complete(false)
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == id) spoken.complete(false)
            }
        }
        try {
            if (speaker.setOnUtteranceProgressListener(listener) != TextToSpeech.SUCCESS) return false
            if (speaker.speak(message, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return false
            val timeout = (10_000L + message.length * 100L).coerceAtMost(90_000L)
            return withTimeoutOrNull(timeout) { spoken.await() } == true
        } finally {
            speaker.stop()
        }
    }

    override fun close() {
        engine?.shutdown()
        engine = null
    }
}
