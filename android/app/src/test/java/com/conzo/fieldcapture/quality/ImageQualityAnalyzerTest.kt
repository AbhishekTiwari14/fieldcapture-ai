package com.conzo.fieldcapture.quality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageQualityAnalyzerTest {
    private val analyzer = ImageQualityAnalyzer()
    private val sharp = fixture { x, _ -> if (x / 4 % 2 == 0) 70 else 190 }
    private val centered = listOf(TextBox(.25, .31, .75, .37), TextBox(.24, .42, .72, .48))

    @Test
    fun sharpDamagePassesWithoutTextAndBlurredDamageFails() {
        val sharpResult = analyzer.photometry(sharp, CaptureKind.DAMAGE)
        assertTrue(sharpResult.accepted)
        assertEquals(4, sharpResult.checks.size)
        val blurred = fixture { x, y ->
            (-8..8).sumOf { offset -> sharp.pixels[y * sharp.width + (x + offset).coerceIn(0, sharp.width - 1)] } / 17
        }
        assertEquals(QualityIssue.BLUR, analyzer.photometry(blurred, CaptureKind.DAMAGE).issues.first())
    }

    @Test
    fun rejectsDarkAndClippedBrightPixels() {
        val dark = analyzer.photometry(fixture { x, _ -> if (x % 2 == 0) 10 else 25 }, CaptureKind.DAMAGE)
        assertEquals(1.0, dark.checks.single { it.metric == "dark_pixel_ratio" }.value)
        assertEquals(QualityIssue.LOW_LIGHT, dark.issues.first())

        val bright = analyzer.photometry(fixture { x, _ -> if (x % 4 == 0) 125 else 254 }, CaptureKind.DAMAGE)
        assertEquals(.75, bright.checks.single { it.metric == "bright_pixel_ratio" }.value ?: 0.0, 0.01)
        assertEquals(QualityIssue.OVEREXPOSED, bright.issues.first())
    }

    @Test
    fun nameplateUsesSizeCoverageAndEdgeChecks() {
        val base = analyzer.photometry(sharp, CaptureKind.NAMEPLATE)
        assertTrue(analyzer.nameplateFraming(base, centered).accepted)
        assertEquals(listOf(QualityIssue.NO_TEXT), analyzer.nameplateFraming(base, emptyList()).issues)
        val small = listOf(TextBox(.45, .30, .52, .31), TextBox(.45, .32, .53, .33))
        assertEquals(listOf(QualityIssue.TEXT_TOO_SMALL), analyzer.nameplateFraming(base, small).issues)
        val clipped = centered + TextBox(.005, .55, .36, .62)
        assertEquals(listOf(QualityIssue.TEXT_NEAR_EDGE), analyzer.nameplateFraming(base, clipped).issues)
        assertFalse(analyzer.nameplateFraming(base, null, ocrFailed = true).accepted)
    }

    @Test
    fun evaluatesWithTheInjectedThresholdForTheCaptureType() {
        val profiles = ImageQualityAnalyzer(damage = QualityThresholds.damage.copy(minMeanLuminance = 150.0))
        val result = profiles.photometry(sharp, CaptureKind.DAMAGE)
        assertEquals(QualityIssue.LOW_LIGHT, result.issues.first())
        assertEquals(150.0, result.checks.single { it.metric == "mean_luminance" }.threshold, 0.0)
        assertTrue(profiles.photometry(sharp, CaptureKind.NAMEPLATE).accepted)
    }

    private fun fixture(pixel: (Int, Int) -> Int) =
        LumaImage(320, 180, IntArray(320 * 180) { pixel(it % 320, it / 320) })
}
