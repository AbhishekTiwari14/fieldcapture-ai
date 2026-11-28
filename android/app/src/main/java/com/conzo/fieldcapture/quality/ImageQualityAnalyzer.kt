package com.conzo.fieldcapture.quality

import kotlin.math.min

internal enum class CaptureKind { NAMEPLATE, DAMAGE }

internal enum class QualityIssue(val guidance: String) {
    LOW_LIGHT("Too dark. Add light to the subject."),
    OVEREXPOSED("Too bright. Tilt away from glare or reduce the light."),
    BLUR("Image lacks sharp detail. Hold still and let the camera focus."),
    NO_TEXT("Nameplate text unreadable. Center the label and move closer."),
    TEXT_TOO_SMALL("Nameplate text is too small. Move closer."),
    TEXT_NEAR_EDGE("Text is at the edge. Center the whole nameplate."),
    OCR_UNAVAILABLE("Could not check nameplate text. Try the capture again."),
}

internal enum class CheckStatus { PASS, FAIL, SKIPPED }
internal enum class Limit { MINIMUM, MAXIMUM }

internal data class QualityCheck(
    val metric: String,
    val value: Double?,
    val limit: Limit,
    val threshold: Double,
    val status: CheckStatus,
    val issue: QualityIssue,
)

internal data class QualityAssessment(
    val checks: List<QualityCheck>,
    val framingScore: Double? = null,
    val analysisIssue: QualityIssue? = null,
) {
    val issues get() = listOfNotNull(analysisIssue) + checks.filter { it.status == CheckStatus.FAIL }.map { it.issue }.distinct()
    val accepted get() = issues.isEmpty()
}

/** Thresholds use 8-bit luma and an aspect-preserving 320 px long edge for photometry. */
internal data class QualityThresholds(
    val minSharpness: Double,
    val minMeanLuminance: Double,
    val maxDarkRatio: Double,
    val maxBrightRatio: Double,
    val minTextLines: Double = 2.0,
    val minMedianTextHeightRatio: Double = 0.025,
    val minTextCoverage: Double = 0.030,
    val maxEdgeTextRatio: Double = 0.0,
) {
    companion object {
        val nameplate = QualityThresholds(100.0, 45.0, 0.70, 0.35)
        val damage = QualityThresholds(45.0, 40.0, 0.75, 0.50)
    }
}

internal data class LumaImage(val width: Int, val height: Int, val pixels: IntArray) {
    init { require(width >= 3 && height >= 3 && pixels.size == width * height) }
}

/** OCR supplies normalized line boxes. The analyzer uses only geometry. */
internal data class TextBox(val left: Double, val top: Double, val right: Double, val bottom: Double)

internal class ImageQualityAnalyzer(
    private val nameplate: QualityThresholds = QualityThresholds.nameplate,
    private val damage: QualityThresholds = QualityThresholds.damage,
) {
    companion object {
        const val VERSION = "1.0-provisional"
        const val ANALYSIS_LONG_EDGE = 320
        const val DARK_LUMA = 35
        const val BRIGHT_LUMA = 245
        const val TEXT_EDGE_MARGIN = 0.02
    }

    fun photometry(image: LumaImage, kind: CaptureKind): QualityAssessment {
        val thresholds = if (kind == CaptureKind.NAMEPLATE) nameplate else damage
        val pixels = image.pixels
        var sum = 0L
        var dark = 0
        var bright = 0
        for (luma in pixels) {
            sum += luma
            if (luma <= DARK_LUMA) dark++
            if (luma >= BRIGHT_LUMA) bright++
        }
        var laplaceSum = 0L
        var laplaceSquares = 0L
        for (y in 1 until image.height - 1) {
            for (x in 1 until image.width - 1) {
                val i = y * image.width + x
                val laplace = pixels[i - 1] + pixels[i + 1] +
                    pixels[i - image.width] + pixels[i + image.width] - 4 * pixels[i]
                laplaceSum += laplace
                laplaceSquares += laplace.toLong() * laplace
            }
        }
        val interior = ((image.width - 2) * (image.height - 2)).toDouble()
        val mean = laplaceSum / interior
        return QualityAssessment(listOf(
            check("mean_luminance", sum.toDouble() / pixels.size, Limit.MINIMUM, thresholds.minMeanLuminance, QualityIssue.LOW_LIGHT),
            check("dark_pixel_ratio", dark.toDouble() / pixels.size, Limit.MAXIMUM, thresholds.maxDarkRatio, QualityIssue.LOW_LIGHT),
            check("bright_pixel_ratio", bright.toDouble() / pixels.size, Limit.MAXIMUM, thresholds.maxBrightRatio, QualityIssue.OVEREXPOSED),
            check("laplacian_variance", (laplaceSquares / interior - mean * mean).coerceAtLeast(0.0),
                Limit.MINIMUM, thresholds.minSharpness, QualityIssue.BLUR),
        ))
    }

    // null boxes mean OCR was skipped. An empty result means OCR ran and found no lines.
    fun nameplateFraming(base: QualityAssessment, boxes: List<TextBox>?, ocrFailed: Boolean = false): QualityAssessment {
        val lines = boxes?.filter { it.right > it.left && it.bottom > it.top }
        val heights = lines?.map { (it.bottom - it.top).coerceAtMost(1.0) }?.sorted()
        val median = heights?.takeIf { it.isNotEmpty() }?.let {
            (it[(it.size - 1) / 2] + it[it.size / 2]) / 2
        }
        val coverage = lines?.sumOf {
            (it.right.coerceIn(0.0, 1.0) - it.left.coerceIn(0.0, 1.0)) *
                (it.bottom.coerceIn(0.0, 1.0) - it.top.coerceIn(0.0, 1.0))
        }?.coerceAtMost(1.0)
        val edgeRatio = lines?.takeIf { it.isNotEmpty() }?.let {
            it.count { box ->
                box.left <= TEXT_EDGE_MARGIN || box.top <= TEXT_EDGE_MARGIN ||
                    box.right >= 1.0 - TEXT_EDGE_MARGIN || box.bottom >= 1.0 - TEXT_EDGE_MARGIN
            }.toDouble() / it.size
        }
        val score = if (median != null && coverage != null && edgeRatio != null) {
            min(median / (2 * nameplate.minMedianTextHeightRatio), coverage / (2 * nameplate.minTextCoverage))
                .coerceIn(0.0, 1.0) * (1 - edgeRatio)
        } else if (lines != null) 0.0 else null
        return base.copy(
            checks = base.checks + listOf(
                check("text_line_count", lines?.size?.toDouble(), Limit.MINIMUM, nameplate.minTextLines, QualityIssue.NO_TEXT),
                check("median_text_height_ratio", median, Limit.MINIMUM, nameplate.minMedianTextHeightRatio, QualityIssue.TEXT_TOO_SMALL),
                check("text_coverage", coverage?.takeIf { !lines.isNullOrEmpty() }, Limit.MINIMUM, nameplate.minTextCoverage, QualityIssue.TEXT_TOO_SMALL),
                check("edge_text_ratio", edgeRatio, Limit.MAXIMUM, nameplate.maxEdgeTextRatio, QualityIssue.TEXT_NEAR_EDGE),
            ),
            framingScore = score,
            analysisIssue = QualityIssue.OCR_UNAVAILABLE.takeIf { ocrFailed },
        )
    }

    private fun check(metric: String, value: Double?, limit: Limit, threshold: Double, issue: QualityIssue): QualityCheck {
        val status = when {
            value == null -> CheckStatus.SKIPPED
            limit == Limit.MINIMUM && value < threshold -> CheckStatus.FAIL
            limit == Limit.MAXIMUM && value > threshold -> CheckStatus.FAIL
            else -> CheckStatus.PASS
        }
        return QualityCheck(metric, value, limit, threshold, status, issue)
    }
}
