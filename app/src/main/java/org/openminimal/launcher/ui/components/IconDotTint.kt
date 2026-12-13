/*
 * Portions adapted from AOSP Launcher3 / iconloaderlib, Copyright The Android Open Source Project, licensed under
 * the Apache License 2.0 (icons/ColorExtractor.java findDominantColorByHue). See the NOTICE file at the
 * repository root.
 */
package org.openminimal.launcher.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.sqrt

/** The colour of an app's notification dot when dots follow the icon, as on Launcher3. */
internal object IconDotTint {
    /** Launcher3 samples 20 pixels: enough for the dominant hue, cheap enough for any icon. */
    const val SAMPLES = 20

    /** Below this total hue score the icon is grey (a monochrome theme, a black logo) and keeps the style's dot. */
    private const val MIN_HUE_SCORE = 0.25f

    /**
     * Launcher3's `ColorExtractor.findDominantColorByHue` on ARGB [pixels] of a [width] x [height] image: a
     * histogram of the 360 hues weighted by saturation x value picks the hue, then the most weighted colour of
     * that hue wins. Null when the icon has no real hue, so a grey icon never gets a grey dot.
     */
    fun dominantColor(pixels: IntArray, width: Int, height: Int, samples: Int = SAMPLES): Int? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val stride = sqrt((width * height / samples).toDouble()).toInt().coerceAtLeast(1)
        val hueScores = FloatArray(360)
        val sampled = IntArray(samples)
        var count = 0
        var bestHue = -1
        var highScore = -1f
        val hsv = FloatArray(3)
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val argb = pixels[y * width + x]
                x += stride
                if ((argb ushr 24) < 0x80) continue
                val rgb = argb or 0xFF000000.toInt()
                rgbToHsv(rgb, hsv)
                val hue = hsv[0].toInt()
                if (hue !in 0 until 360) continue
                if (count < samples) sampled[count++] = rgb
                hueScores[hue] += hsv[1] * hsv[2]
                if (hueScores[hue] > highScore) {
                    highScore = hueScores[hue]
                    bestHue = hue
                }
            }
            y += stride
        }
        if (bestHue < 0 || highScore < MIN_HUE_SCORE) return null
        val colorScores = HashMap<Int, Float>()
        var best: Int? = null
        var bestScore = -1f
        for (i in 0 until count) {
            val rgb = sampled[i]
            rgbToHsv(rgb, hsv)
            if (hsv[0].toInt() != bestHue) continue
            val bucket = (hsv[1] * 100).toInt() + (hsv[2] * 10000).toInt()
            val total = (colorScores[bucket] ?: 0f) + hsv[1] * hsv[2]
            colorScores[bucket] = total
            if (total > bestScore) {
                bestScore = total
                best = rgb
            }
        }
        return best
    }

    /** Black or white, whichever reads on [argb], for the count inside a tinted dot. */
    fun contentColorFor(argb: Int): Int {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val luminance = 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        return if (luminance > 0.4) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }

    /** [android.graphics.Color.colorToHSV] without the platform, so the extractor is unit-testable. */
    internal fun rgbToHsv(rgb: Int, out: FloatArray) {
        val r = ((rgb shr 16) and 0xFF) / 255f
        val g = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val hue = when {
            delta == 0f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        out[0] = if (hue < 0f) hue + 360f else hue
        out[1] = if (max == 0f) 0f else delta / max
        out[2] = max
    }

    /** Per rendered icon; weak so an icon the cache drops takes its colour with it. */
    private val cache: MutableMap<ImageBitmap, Int?> = Collections.synchronizedMap(WeakHashMap())

    fun cached(icon: ImageBitmap): Int? = cache[icon]

    fun isCached(icon: ImageBitmap): Boolean = cache.containsKey(icon)

    /** Reads the icon's pixels; call off the main thread. */
    fun compute(icon: ImageBitmap): Int? {
        val color = runCatching {
            val original = icon.asAndroidBitmap()
            val bitmap = if (original.config == Bitmap.Config.HARDWARE) original.copy(Bitmap.Config.ARGB_8888, false) else original
            try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                dominantColor(pixels, bitmap.width, bitmap.height)
            } finally {
                if (bitmap !== original) bitmap.recycle()
            }
        }.getOrNull()
        cache[icon] = color
        return color
    }
}

/** The dot colour for [icon], worked out off the main thread once per rendered icon; null keeps the style's. */
@Composable
internal fun rememberDotTint(icon: State<ImageBitmap?>): Color? {
    val image = icon.value
    val argb by produceState(image?.let(IconDotTint::cached), image) {
        if (image != null && !IconDotTint.isCached(image)) value = withContext(Dispatchers.Default) { IconDotTint.compute(image) }
    }
    return argb?.let(::Color)
}
