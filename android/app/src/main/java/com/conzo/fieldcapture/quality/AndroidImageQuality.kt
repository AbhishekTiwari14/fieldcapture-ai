package com.conzo.fieldcapture.quality

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class AndroidImageQuality(private val analyzer: ImageQualityAnalyzer = ImageQualityAnalyzer()) {
    private val recognizer = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun close() {
        if (recognizer.isInitialized()) recognizer.value.close()
    }

    suspend fun photometry(bitmap: Bitmap, kind: CaptureKind): QualityAssessment = withContext(Dispatchers.Default) {
        val small = bitmap.reduce(ImageQualityAnalyzer.ANALYSIS_LONG_EDGE)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        for (position in pixels.indices) {
            val argb = pixels[position]
            val red = argb ushr 16 and 255
            val green = argb ushr 8 and 255
            val blue = argb and 255
            pixels[position] = (77 * red + 150 * green + 29 * blue + 128) shr 8
        }
        analyzer.photometry(LumaImage(small.width, small.height, pixels), kind)
    }

    suspend fun nameplateFraming(bitmap: Bitmap, base: QualityAssessment): QualityAssessment {
        if (!base.accepted) return analyzer.nameplateFraming(base, null)
        val boxes = try {
            withTimeoutOrNull(1_800) {
                val input = withContext(Dispatchers.Default) { bitmap.reduce(960) }
                suspendCancellableCoroutine<List<TextBox>> { pending ->
                    recognizer.value.process(InputImage.fromBitmap(input, 0)).addOnCompleteListener { task ->
                        if (!pending.isActive) return@addOnCompleteListener
                        if (!task.isSuccessful) {
                            pending.resumeWithException(task.exception ?: IllegalStateException("Text recognition stopped"))
                            return@addOnCompleteListener
                        }
                        val lines = task.result.textBlocks.flatMap { block ->
                            block.lines.mapNotNull { line ->
                                line.boundingBox?.let {
                                    TextBox(
                                        it.left.toDouble() / input.width, it.top.toDouble() / input.height,
                                        it.right.toDouble() / input.width, it.bottom.toDouble() / input.height,
                                    )
                                }
                            }
                        }
                        pending.resume(lines)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return analyzer.nameplateFraming(base, boxes, ocrFailed = boxes == null)
    }

    private fun Bitmap.reduce(longEdge: Int): Bitmap {
        val factor = minOf(1.0, longEdge.toDouble() / maxOf(width, height))
        if (factor == 1.0) return this
        return Bitmap.createScaledBitmap(this, (width * factor).roundToInt().coerceAtLeast(3),
            (height * factor).roundToInt().coerceAtLeast(3), true)
    }
}
