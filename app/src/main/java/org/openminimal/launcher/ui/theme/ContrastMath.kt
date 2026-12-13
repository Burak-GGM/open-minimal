package org.openminimal.launcher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** WCAG 2.1 AAA normal-text contrast ratio target. */
const val WCAG_AAA_CONTRAST = 7.0f

/** WCAG 2.1 AA normal-text contrast ratio target. */
const val WCAG_AA_CONTRAST = 4.5f

/** WCAG 2.1 non-text UI component / border contrast ratio target. */
const val WCAG_UI_CONTRAST = 3.0f

/**
 * WCAG 2.1 relative luminance in `[0f, 1f]` for an sRGB [color] (ignoring alpha).
 * Uses the IEC 61966-2-1 linearization threshold (`0.04045`).
 */
fun relativeLuminance(color: Color): Float {
    val r = linearizeSrgbChannel(color.red)
    val g = linearizeSrgbChannel(color.green)
    val b = linearizeSrgbChannel(color.blue)
    return (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
}

private fun linearizeSrgbChannel(channel: Float): Double {
    val c = channel.coerceIn(0f, 1f).toDouble()
    return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

/** Composites translucent [foreground] over opaque [background] using standard Porter-Duff source-over. */
internal fun compositeOver(foreground: Color, background: Color): Color {
    val alpha = foreground.alpha.coerceIn(0f, 1f)
    if (alpha >= 1f) return foreground.copy(alpha = 1f)
    val inv = 1f - alpha
    return Color(
        red = foreground.red * alpha + background.red * inv,
        green = foreground.green * alpha + background.green * inv,
        blue = foreground.blue * alpha + background.blue * inv,
        alpha = 1f,
    )
}

/**
 * WCAG 2.1 contrast ratio in `[1f, 21f]` between [foreground] and [background].
 * Translucent foregrounds are composited over opaque [background] first.
 */
fun contrastRatio(foreground: Color, background: Color): Float {
    val bg = background.copy(alpha = 1f)
    val fg = compositeOver(foreground, bg)
    val l1 = relativeLuminance(fg)
    val l2 = relativeLuminance(bg)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** Quantizes a color to 8-bit sRGB channels so contrast guarantees survive ARGB rendering. */
private fun quantize8Bit(color: Color): Color = Color(
    red = (color.red.coerceIn(0f, 1f) * 255f).roundToInt() / 255f,
    green = (color.green.coerceIn(0f, 1f) * 255f).roundToInt() / 255f,
    blue = (color.blue.coerceIn(0f, 1f) * 255f).roundToInt() / 255f,
    alpha = 1f,
)

/**
 * Pushes [foreground] minimally toward pure white or pure black until its WCAG contrast ratio
 * against [background] is at least [minRatio]. Preserves the original color when it already
 * qualifies, and falls back to the higher-contrast extreme when [background] is too mid-tone for
 * either extreme to reach [minRatio].
 */
fun boostContrast(
    foreground: Color,
    background: Color,
    minRatio: Float = WCAG_AAA_CONTRAST,
): Color = boostContrastAgainstAll(foreground, listOf(background), minRatio)

/**
 * Pushes [foreground] minimally toward pure white or pure black until its WCAG contrast ratio
 * against every color in [backgrounds] is at least [minRatio].
 */
fun boostContrastAgainstAll(
    foreground: Color,
    backgrounds: List<Color>,
    minRatio: Float = WCAG_AAA_CONTRAST,
): Color {
    val fg = foreground.copy(alpha = 1f)
    if (backgrounds.isEmpty()) return fg
    val opaqueBgs = backgrounds.map { it.copy(alpha = 1f) }
    if (opaqueBgs.all { contrastRatio(fg, it) >= minRatio }) return fg

    val minWhite = opaqueBgs.minOf { contrastRatio(Color.White, it) }
    val minBlack = opaqueBgs.minOf { contrastRatio(Color.Black, it) }
    val avgBgLum = opaqueBgs.map { relativeLuminance(it) }.average().toFloat()
    val preferWhite = relativeLuminance(fg) >= avgBgLum

    val target = when {
        preferWhite && minWhite >= minRatio -> Color.White
        !preferWhite && minBlack >= minRatio -> Color.Black
        minWhite >= minBlack -> Color.White
        else -> Color.Black
    }

    val targetMin = if (target == Color.White) minWhite else minBlack
    if (targetMin < minRatio) return target

    return pushToward(fg, target) { candidate ->
        val candLum = relativeLuminance(candidate)
        opaqueBgs.all { bg ->
            val bgLum = relativeLuminance(bg)
            val rightSide = if (target == Color.White) candLum > bgLum else candLum < bgLum
            rightSide && contrastRatio(candidate, bg) >= minRatio
        }
    }
}

/**
 * Guarantees a `(foreground, background)` pair reaches [minRatio]. Tries pushing only [foreground]
 * first; if [background] is too mid-tone for even pure white or pure black to reach [minRatio],
 * pushes [background] toward black (when [preferDarkBackground]) or white just enough for the
 * contrasting extreme foreground to reach [minRatio].
 */
fun boostSurfacePair(
    foreground: Color,
    background: Color,
    preferDarkBackground: Boolean,
    minRatio: Float = WCAG_AAA_CONTRAST,
): Pair<Color, Color> {
    val bg = background.copy(alpha = 1f)
    val boostedFg = boostContrast(foreground, bg, minRatio)
    if (contrastRatio(boostedFg, bg) >= minRatio) return boostedFg to bg

    val extremeFg = if (preferDarkBackground) Color.White else Color.Black
    val bgTarget = if (preferDarkBackground) Color.Black else Color.White
    val adjustedBg = pushToward(bg, bgTarget) { candidate ->
        contrastRatio(extremeFg, candidate) >= minRatio
    }
    return extremeFg to adjustedBg
}

/** Binary search along `[start -> target]` for the smallest quantized step satisfying [predicate]. */
private fun pushToward(start: Color, target: Color, predicate: (Color) -> Boolean): Color {
    var lo = 0f
    var hi = 1f
    repeat(24) {
        val mid = (lo + hi) * 0.5f
        val candidate = quantize8Bit(lerp(start, target, mid))
        if (predicate(candidate)) hi = mid else lo = mid
    }
    val result = quantize8Bit(lerp(start, target, hi))
    return if (predicate(result)) result else target
}
