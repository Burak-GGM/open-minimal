package org.openminimal.launcher.data

import kotlin.math.roundToInt

/**
 * Pure luminance-to-alpha monochrome icon synthesizer for apps that do not ship an Android 13+
 * `<monochrome>` adaptive icon layer.
 *
 * Adapted from AOSP Launcher3 `iconloaderlib/MonochromeIconFactory.java` and Lawnchair's
 * `MonochromeIconFactory.kt` (Apache-2.0, see NOTICE). Kept free of Android framework types so the
 * pixel transform is unit-tested directly on small JVM arrays.
 */
object MonochromeIconSynthesizer {
    // Rec. 709 luminance coefficients, matching Android's ColorMatrix.setSaturation(0f).
    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f

    private const val OPAQUE_THRESHOLD = 128
    private const val TRANSPARENT_GLYPH_RATIO = 0.15f
    private const val CONTRAST_RANGE_THRESHOLD = 0.20f
    private const val FULL_BLEED_MIN_RANGE = 0.05f

    /** True when [pixels] contains at least one visibly non-transparent pixel. */
    fun hasVisiblePixels(pixels: IntArray): Boolean {
        for (argb in pixels) {
            if (((argb ushr 24) and 0xFF) >= OPAQUE_THRESHOLD) return true
        }
        return false
    }

    /**
     * Converts an ARGB_8888 [pixels] grid of size [width] × [height] into a single-color alpha mask
     * tinted with [foregroundArgb]:
     *
     * - Isolated single-color glyphs on transparent foregrounds (whether light, dark, or colored) keep
     *   their alpha silhouette directly so dark logos never vanish.
     * - Multi-tone graphics and full-bleed opaque icons map contrast-stretched luminance into alpha,
     *   automatically choosing polarity from the border (full-bleed) or dominant tone (isolated) so
     *   the icon's own backdrop dissolves into the launcher's themed background color.
     */
    fun toMonochromePixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        foregroundArgb: Int,
    ): IntArray {
        val count = width * height
        if (width <= 0 || height <= 0 || pixels.size < count) return IntArray(0)

        var transparentCount = 0
        var opaqueCount = 0
        var minLum = 1f
        var maxLum = 0f
        var sumLum = 0.0
        var borderSumLum = 0.0
        var borderCount = 0

        for (y in 0 until height) {
            val rowOffset = y * width
            val yEdge = y == 0 || y == height - 1
            for (x in 0 until width) {
                val argb = pixels[rowOffset + x]
                val alpha = (argb ushr 24) and 0xFF
                if (alpha < OPAQUE_THRESHOLD) {
                    transparentCount++
                    continue
                }
                val lum = luminance(argb)
                opaqueCount++
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                sumLum += lum
                if (yEdge || x == 0 || x == width - 1) {
                    borderSumLum += lum
                    borderCount++
                }
            }
        }

        val out = IntArray(count)
        if (opaqueCount == 0) return out

        val rgb = foregroundArgb and 0x00FFFFFF
        val transparentRatio = transparentCount.toFloat() / count.toFloat()
        val isolatedGlyph = transparentRatio >= TRANSPARENT_GLYPH_RATIO
        val range = maxLum - minLum

        // Flat / single-color foreground glyph on transparency: preserve its alpha silhouette directly.
        if (isolatedGlyph && range < CONTRAST_RANGE_THRESHOLD) {
            for (i in 0 until count) {
                val alpha = (pixels[i] ushr 24) and 0xFF
                if (alpha > 0) out[i] = (alpha shl 24) or rgb
            }
            return out
        }

        // Completely uniform full-bleed input has no contrast to extract; leave the themed backdrop clean.
        if (!isolatedGlyph && range < FULL_BLEED_MIN_RANGE) {
            return out
        }

        val referenceLum = if (!isolatedGlyph && borderCount > 0) {
            (borderSumLum / borderCount).toFloat()
        } else {
            (sumLum / opaqueCount).toFloat()
        }
        val midpoint = (minLum + maxLum) * 0.5f
        val invert = referenceLum > midpoint

        for (i in 0 until count) {
            val argb = pixels[i]
            val srcAlpha = (argb ushr 24) and 0xFF
            if (srcAlpha == 0) continue
            val lum = luminance(argb)
            val normalized = if (invert) (maxLum - lum) / range else (lum - minLum) / range
            val outAlpha = (srcAlpha * normalized.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
            if (outAlpha > 0) out[i] = (outAlpha shl 24) or rgb
        }
        return out
    }

    internal fun luminance(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (LUMA_R * r + LUMA_G * g + LUMA_B * b) / 255f
    }
}
