package com.conzo.fieldcapture.voice

import android.os.Build
import android.os.Bundle
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test

class NativeSpeechProbeTest {
    @Test fun reportAvailabilityAndInstalledEnglishModels() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val available = AndroidSpeechRecognition.available(context)
        val report = mutableListOf("on-device available=$available")
        if (available && Build.VERSION.SDK_INT >= 33) {
            for (language in listOf("en-US", "en-IN")) {
                val support = withContext(Dispatchers.Main) {
                    val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    try {
                        withTimeoutOrNull(8_000) {
                            suspendCancellableCoroutine<String> { pending ->
                                recognizer.checkRecognitionSupport(AndroidSpeechRecognition.request(language),
                                    context.mainExecutor, object : RecognitionSupportCallback {
                                        override fun onSupportResult(result: RecognitionSupport) {
                                            if (pending.isActive) pending.resume(
                                                "installed=${result.installedOnDeviceLanguages}, " +
                                                    "pending=${result.pendingOnDeviceLanguages}, " +
                                                    "supported=${result.supportedOnDeviceLanguages}",
                                            )
                                        }

                                        override fun onError(error: Int) {
                                            if (pending.isActive) pending.resume("support error=$error")
                                        }
                                    })
                            }
                        }
                    } finally {
                        recognizer.destroy()
                    }
                }
                report += "$language ${support ?: "support timed out"}"
            }
        }
        instrumentation.sendStatus(0, Bundle().apply { putString("native_speech_probe", report.joinToString("\n")) })
    }
}
