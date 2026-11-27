package com.conzo.fieldcapture.wearable

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.Closeable

internal data class HevcFrame(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val presentationTimeUs: Long,
    val arrivedAtMs: Long,
    val codecConfig: Boolean,
)

/** Owns one decoder on the frame worker. Output timestamps preserve the SDK arrival time. */
internal class HevcFrames(width: Int, height: Int) : Closeable {
    private companion object {
        const val BITMAP_INTERVAL_MS = 100L
    }

    private val mime = MediaFormat.MIMETYPE_VIDEO_HEVC
    private val info = MediaCodec.BufferInfo()
    private val arrivals = linkedMapOf<Long, Long>()
    private val colors = IntArray(width * height)
    private val planes = Array(3) { Plane() }
    private val codec: MediaCodec
    private var lastBitmapAt: Long? = null

    init {
        // Follow CameraAccess's software-decoder preference for the DAT HEVC stream.
        val software = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull {
            !it.isEncoder && it.isSoftwareOnly && it.supportedTypes.contains(mime)
        }
        codec = software?.let { MediaCodec.createByCodecName(it.name) }
            ?: MediaCodec.createDecoderByType(mime)
        try {
            val format = MediaFormat.createVideoFormat(mime, width, height)
            format.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
            )
            codec.configure(format, null, null, 0)
            codec.start()
        } catch (error: Exception) {
            codec.release()
            throw error
        }
    }

    suspend fun enqueue(frame: HevcFrame, emit: suspend (CameraFrame) -> Unit) {
        repeat(10) {
            currentCoroutineContext().ensureActive()
            val index = codec.dequeueInputBuffer(5_000)
            if (index >= 0) {
                val flags = if (frame.codecConfig) MediaCodec.BUFFER_FLAG_CODEC_CONFIG else 0
                requireNotNull(codec.getInputBuffer(index)).apply {
                    clear()
                    put(frame.bytes)
                }
                if (!frame.codecConfig) {
                    arrivals[frame.presentationTimeUs] = frame.arrivedAtMs
                    if (arrivals.size > 40) arrivals.remove(arrivals.keys.first())
                }
                codec.queueInputBuffer(index, 0, frame.bytes.size, frame.presentationTimeUs, flags)
                return
            }
            drain(emit)
        }
        error("HEVC decoder input timed out")
    }

    suspend fun drain(emit: suspend (CameraFrame) -> Unit) {
        while (true) {
            currentCoroutineContext().ensureActive()
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue
            if (index < 0) return
            val timeUs = info.presentationTimeUs
            val arrivedAt = arrivals.remove(timeUs)
            val bitmap = try {
                val last = lastBitmapAt
                // Decode every access unit. Converting fewer output images keeps pixel work from
                // holding the decoder buffers on the handset.
                if (info.size > 0 && arrivedAt != null &&
                    (last == null || arrivedAt - last >= BITMAP_INTERVAL_MS)
                ) {
                    codec.getOutputImage(index)?.use(::toBitmap)
                } else {
                    null
                }
            } finally {
                codec.releaseOutputBuffer(index, false)
            }
            if (bitmap != null && arrivedAt != null) {
                lastBitmapAt = arrivedAt
                emit(CameraFrame(bitmap, timeUs, arrivedAt))
            }
        }
    }

    private fun toBitmap(image: Image): Bitmap {
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val pixels = if (colors.size >= width * height) colors else IntArray(width * height)
        val source = image.planes
        planes.forEachIndexed { index, plane -> plane.copyFrom(source[index]) }
        val (y, u, v) = planes
        for (row in 0 until height) {
            val sy = row + crop.top
            for (column in 0 until width) {
                val sx = column + crop.left
                val luma = (y.at(sx, sy) - 16).coerceAtLeast(0) * 298
                val cb = u.at(sx / 2, sy / 2) - 128
                val cr = v.at(sx / 2, sy / 2) - 128
                val red = channel(luma + 409 * cr)
                val green = channel(luma - 100 * cb - 208 * cr)
                val blue = channel(luma + 516 * cb)
                pixels[row * width + column] = (0xff shl 24) or (red shl 16) or (green shl 8) or blue
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun channel(value: Int) = ((value + 128) shr 8).coerceIn(0, 255)

    private class Plane {
        private var bytes = ByteArray(0)
        private var rowStride = 0
        private var pixelStride = 0

        fun copyFrom(plane: Image.Plane) {
            val buffer = plane.buffer
            val size = buffer.remaining()
            if (bytes.size < size) bytes = ByteArray(size)
            buffer.get(bytes, 0, size)
            rowStride = plane.rowStride
            pixelStride = plane.pixelStride
        }

        fun at(x: Int, y: Int) = bytes[y * rowStride + x * pixelStride].toInt() and 0xff
    }

    override fun close() {
        try {
            codec.stop()
        } finally {
            codec.release()
        }
    }
}
