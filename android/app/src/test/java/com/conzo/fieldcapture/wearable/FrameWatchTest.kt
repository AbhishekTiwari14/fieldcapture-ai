package com.conzo.fieldcapture.wearable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWatchTest {
    private val watch = FrameWatch(staleAfterMs = 3_000)

    @Test
    fun streamingWithoutAnyFramesBecomesStale() {
        watch.start(10_000)
        assertEquals(FrameFreshness.WAITING, watch.status(12_999))
        assertEquals(FrameFreshness.STALE, watch.status(13_000))
        assertFalse(watch.canCapture(10_000, 13_000))
    }

    @Test
    fun consecutiveArrivalsKeepStationaryFeedFreshButDoNotRenewAnOldDecodedFrame() {
        watch.start(10_000)
        watch.arrived(10_100)
        watch.arrived(12_900)
        assertEquals(FrameFreshness.FRESH, watch.status(13_101))
        assertTrue(watch.canCapture(12_900, 13_101))
        assertFalse(watch.canCapture(10_100, 13_101))
        assertEquals(FrameFreshness.STALE, watch.status(15_900))
    }

    @Test
    fun pauseSuspendsWatchAndResumeRejectsFramesFromBeforePause() {
        watch.start(100)
        watch.arrived(200)
        assertTrue(watch.canCapture(200, 201))
        watch.stop()
        watch.arrived(500)
        assertEquals(FrameFreshness.INACTIVE, watch.status(10_000))
        assertFalse(watch.canCapture(200, 300))
        watch.start(10_000)
        assertEquals(FrameFreshness.WAITING, watch.status(10_000))
        watch.arrived(10_100)
        assertFalse(watch.canCapture(9_999, 10_100))
        assertTrue(watch.canCapture(10_100, 10_100))
    }

    @Test
    fun freshArrivalAfterAnInterruptionRestartsAgeWindow() {
        watch.start(1_000)
        watch.arrived(2_000)
        assertEquals(FrameFreshness.STALE, watch.status(5_000))
        watch.arrived(5_001)
        assertEquals(FrameFreshness.FRESH, watch.status(5_001))
        assertFalse(watch.canCapture(5_002, 5_001))
    }
}
