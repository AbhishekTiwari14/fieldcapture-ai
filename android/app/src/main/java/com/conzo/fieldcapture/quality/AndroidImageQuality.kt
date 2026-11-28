package com.conzo.fieldcapture.quality

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class AndroidImageQuality(private val analyzer: ImageQualityAnalyzer = ImageQualityAnalyzer()) {
    private val recognizer = AndroidTextRecognition()

    fun close() {
        recognizer.close()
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
                recognizer.read(input).mapNotNull(RecognizedLine::box)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return analyzer.nameplateFraming(base, boxes, ocrFailed = boxes == null)
    }

    suspend fun readOcrLines(bitmap: Bitmap): List<String> = try {
        withTimeoutOrNull(1_800) {
            val input = withContext(Dispatchers.Default) { bitmap.reduce(960) }
            recognizer.read(input).map { it.text.trim().take(300) }.filter(String::isNotBlank).take(64)
        }.orEmpty()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }
}
