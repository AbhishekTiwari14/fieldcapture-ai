package com.conzo.fieldcapture.wearable

internal enum class FrameFreshness { INACTIVE, WAITING, FRESH, STALE }

/** All times are from the same monotonic clock, in milliseconds. */
internal class FrameWatch(private val staleAfterMs: Long) {
    init {
        require(staleAfterMs > 0)
    }

    private var startedAt: Long? = null
    private var lastArrival: Long? = null

    fun start(now: Long) {
        startedAt = now
        lastArrival = null
    }

    fun stop() {
        startedAt = null
        lastArrival = null
    }

    fun arrived(now: Long) {
        if (startedAt != null) lastArrival = now
    }

    fun status(now: Long): FrameFreshness {
        val start = startedAt ?: return FrameFreshness.INACTIVE
        val arrival = lastArrival ?: return if (now - start >= staleAfterMs) {
            FrameFreshness.STALE
        } else {
            FrameFreshness.WAITING
        }
        return if (isRecent(arrival, now)) FrameFreshness.FRESH else FrameFreshness.STALE
    }

    fun canCapture(arrivedAt: Long, now: Long): Boolean {
        val start = startedAt ?: return false
        return arrivedAt >= start && status(now) == FrameFreshness.FRESH && isRecent(arrivedAt, now)
    }

    private fun isRecent(at: Long, now: Long) = now - at in 0 until staleAfterMs
}
