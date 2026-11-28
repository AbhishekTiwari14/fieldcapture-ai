package com.conzo.fieldcapture.quality

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledRecognitionTest {
    @Test
    fun bundledRecognizerFindsCenteredLatinTextInAnIsolatedBitmapFixture() = runBlocking {
        val fixture = Bitmap.createBitmap(720, 480, Bitmap.Config.ARGB_8888)
        Canvas(fixture).apply {
            drawColor(Color.LTGRAY)
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 54f
                typeface = Typeface.MONOSPACE
            }
            drawText("ACME APPLIANCE", 115f, 180f, ink)
            drawText("MODEL  XYZ123", 115f, 260f, ink)
            drawText("SERIAL  02468", 115f, 340f, ink)
        }
        val adapter = AndroidImageQuality()
        val baseline = adapter.photometry(fixture, CaptureKind.NAMEPLATE)
        assertTrue(baseline.issues.toString(), baseline.accepted)
        val report = adapter.nameplateFraming(fixture, baseline)
        assertTrue(report.toString(), report.accepted)
        assertEquals(3.0, report.checks.single { it.metric == "text_line_count" }.value)
    }
}
