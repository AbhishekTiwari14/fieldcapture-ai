package com.conzo.fieldcapture.quality

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

internal data class RecognizedLine(val text: String, val box: TextBox?)

internal class AndroidTextRecognition {
    private val recognizer = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(input: Bitmap): List<RecognizedLine> = suspendCancellableCoroutine { pending ->
        recognizer.value.process(InputImage.fromBitmap(input, 0)).addOnCompleteListener { task ->
            if (!pending.isActive) return@addOnCompleteListener
            if (!task.isSuccessful) {
                pending.resumeWithException(task.exception ?: IllegalStateException("Text recognition stopped"))
                return@addOnCompleteListener
            }
            pending.resume(task.result.textBlocks.flatMap { block ->
                block.lines.map { line ->
                    RecognizedLine(line.text, line.boundingBox?.let {
                        TextBox(it.left.toDouble() / input.width, it.top.toDouble() / input.height,
                            it.right.toDouble() / input.width, it.bottom.toDouble() / input.height)
                    })
                }
            })
        }
    }

    fun close() {
        if (recognizer.isInitialized()) recognizer.value.close()
    }
}

internal fun Bitmap.reduce(longEdge: Int): Bitmap {
    val factor = minOf(1.0, longEdge.toDouble() / maxOf(width, height))
    if (factor == 1.0) return this
    return Bitmap.createScaledBitmap(this, (width * factor).roundToInt().coerceAtLeast(3),
        (height * factor).roundToInt().coerceAtLeast(3), true)
}
