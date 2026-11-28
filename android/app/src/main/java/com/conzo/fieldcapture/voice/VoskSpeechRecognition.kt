package com.conzo.fieldcapture.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

internal class VoskSpeechRecognition(private val context: Context) : SpeechRecognition {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val END_SILENCE_SECONDS = 1.25f
        private const val GRAMMAR_AUDIO_SECONDS = 12
        private val modelInstall = Mutex()

        fun availableModels(context: Context): List<SpeechModel> {
            val assets = context.assets.list("").orEmpty()
            return SpeechModel.entries.filter { it.directory != null && "${it.directory}.zip" in assets }
        }
    }

    override suspend fun useSession(model: SpeechModel, block: suspend (SpeechSession) -> Unit) {
        var loaded: Model? = null
        try {
            withContext(Dispatchers.IO) {
                val directory = modelInstall.withLock { installModel(requireNotNull(model.directory)) }
                loaded = Model(directory.absolutePath)
            }
            val sessionModel = checkNotNull(loaded)
            block(SpeechSession(model) { phrases -> listen(sessionModel, phrases) })
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { loaded?.close() }
        }
    }

    @SuppressLint("MissingPermission") // The Activity grants RECORD_AUDIO before opening a session.
    private fun listen(model: Model, phrases: List<String>): Flow<SpeechEvent> = flow {
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) throw IOException("Unsupported microphone format.")
        val pcm = ShortArray(SAMPLE_RATE / 10)
        // Keep a bounded PCM copy when a second pass was requested. Open speech defines the endpoint.
        val slotAudio = if (phrases.isEmpty()) null else ShortArray(SAMPLE_RATE * GRAMMAR_AUDIO_SECONDS)
        var slotSamples = 0
        val text = Recognizer(model, SAMPLE_RATE.toFloat()).use { recognizer ->
            // The model's quickest LONG endpoint allows only 0.75 seconds of silence.
            recognizer.setEndpointerDelays(5f, END_SILENCE_SECONDS, 60f)
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, pcm.size * 4),
            )
            try {
                if (recorder.state != AudioRecord.STATE_INITIALIZED) throw IOException("Microphone unavailable.")
                if (recorder.sampleRate != SAMPLE_RATE || recorder.channelCount != 1 ||
                    recorder.audioFormat != AudioFormat.ENCODING_PCM_16BIT
                ) throw IOException("Unexpected microphone PCM format.")
                context.getSystemService(AudioManager::class.java)
                    ?.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
                    ?.let(recorder::setPreferredDevice)
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IOException("Microphone did not start.")
                }
                var ready = false
                var lastPartial = ""
                var reads = 0
                var finalText = ""
                while (finalText.isBlank()) {
                    currentCoroutineContext().ensureActive()
                    val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    if (count <= 0) throw IOException("Microphone read failed ($count).")
                    if (!ready) {
                        val route = recorder.routedDevice?.type
                        val mic = if (route == AudioDeviceInfo.TYPE_BUILTIN_MIC) "built-in mic" else "route ${route ?: "unknown"}"
                        val muted = if (recorder.activeRecordingConfiguration?.isClientSilenced == true) " · silenced" else ""
                        emit(SpeechEvent.Listening("${recorder.sampleRate} Hz mono PCM16 · $mic · " +
                            "${recorder.bufferSizeInFrames} buffer frames · ${pcm.size} samples per read$muted"))
                        ready = true
                    }
                    if (slotAudio != null && slotSamples <= slotAudio.size) {
                        if (count <= slotAudio.size - slotSamples) pcm.copyInto(slotAudio, slotSamples, endIndex = count)
                        slotSamples += count
                    }
                    if (recognizer.acceptWaveForm(pcm, count)) {
                        finalText = JSONObject(recognizer.result).optString("text")
                        if (finalText.isBlank()) slotSamples = 0
                    } else if (++reads % 3 == 0) {
                        val partial = JSONObject(recognizer.partialResult).optString("partial")
                        if (partial != lastPartial) {
                            lastPartial = partial
                            emit(SpeechEvent.Transcript(partial, isFinal = false))
                        }
                    }
                }
                finalText
            } finally {
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                } finally {
                    recorder.release()
                }
            }
        }
        val candidate = if (slotAudio != null && slotSamples in 1..slotAudio.size) {
            decodeWithGrammar(model, phrases, slotAudio, slotSamples)
        } else null
        emit(SpeechEvent.Transcript(text, isFinal = true, constrained = candidate))
    }.flowOn(Dispatchers.IO)

    private fun decodeWithGrammar(model: Model, phrases: List<String>, audio: ShortArray, count: Int): String? {
        val grammar = JSONArray(phrases + "[unk]").toString()
        return Recognizer(model, SAMPLE_RATE.toFloat(), grammar).use { recognizer ->
            val result = if (recognizer.acceptWaveForm(audio, count)) recognizer.result else recognizer.finalResult
            JSONObject(result).optString("text").takeIf { it.isNotBlank() }
        }
    }

    private suspend fun installModel(modelName: String): File {
        val directory = File(context.filesDir, modelName)
        if (directory.isDirectory) return directory
        val staging = File(context.filesDir, "$modelName-installing")
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("Could not prepare speech model storage.")
        try {
            ZipInputStream(context.assets.open("$modelName.zip").buffered()).use { zip ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zip.nextEntry ?: break
                    if (!entry.name.startsWith("$modelName/")) throw IOException("Unexpected model path.")
                    val target = File(staging, entry.name.removePrefix("$modelName/")).canonicalFile
                    if (target == staging.canonicalFile && entry.isDirectory) continue
                    if (!target.path.startsWith(staging.canonicalPath + File.separator)) {
                        throw IOException("Invalid model path.")
                    }
                    if (entry.isDirectory) target.mkdirs()
                    else {
                        target.parentFile?.mkdirs()
                        target.outputStream().buffered().use { zip.copyTo(it) }
                    }
                }
            }
            if (!staging.renameTo(directory)) throw IOException("Could not install the speech model.")
            return directory
        } finally {
            staging.deleteRecursively()
        }
    }
}
