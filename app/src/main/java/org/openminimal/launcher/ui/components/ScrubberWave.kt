package org.openminimal.launcher.ui.components

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Shape and feel of the scrubber's wave, as plain numbers so the curve can be unit-tested and tuned in one place.
 * Distances are in letters (cells) from the finger; the result is scaled by the spring-driven wave amount at draw time.
 */
@Immutable
data class ScrubberWaveSpec(
    /** How far the letter under the finger moves inward, clear of the thumb. Niagara pushes roughly 44–56dp. */
    val pushDp: Float = 48f,
    /** Magnification of the letter under the finger. */
    val peakScale: Float = 2.25f,
    /** Upper bound on the magnified glyph, so a strip with few, already large letters does not balloon. */
    val maxPeakGlyphDp: Float = 26f,
    /** Gaussian width, in letters, of the inward push: wide, so the strip bends in a smooth arc. */
    val pushSpread: Float = 2.0f,
    /** Gaussian width, in letters, of the magnification: narrow, so the touched letter clearly stands out. */
    val scaleSpread: Float = 0.9f,
    /**
     * How much the letters around the finger part vertically to make room for the magnified ones, as a share of
     * the space their growth would need. Without it the enlarged neighbours overlap.
     */
    val fisheye: Float = 0.28f,
    /** Below this the curves are exactly 0, so letters a handful of cells away never move. */
    val cutoff: Float = 0.03f,
    /** Spring stiffness for the wave coming in and settling back. */
    val stiffness: Float = 600f,
    /** Under 1, the wave overshoots a little as it springs out under the thumb. */
    val enterDamping: Float = 0.6f,
    /** Closer to critical, so the strip settles back without wobbling past flat. */
    val exitDamping: Float = 0.85f,
) {
    /** Inward push, 1 at the finger, falling continuously to exactly 0 a few letters away. */
    fun push(distance: Float): Float = falloff(distance, pushSpread, cutoff)

    /** Magnification used for a strip whose letters are [letterDp] tall: [peakScale], capped by [maxPeakGlyphDp]. */
    fun peakScaleFor(letterDp: Float): Float =
        if (letterDp <= 0f) peakScale else minOf(peakScale, maxPeakGlyphDp / letterDp).coerceAtLeast(1f)

    /** Scale of a letter [distance] letters from the finger, between 1 and [peak]. */
    fun scale(distance: Float, peak: Float = peakScale): Float =
        1f + (peak - 1f) * falloff(distance, scaleSpread, cutoff)

    /**
     * Vertical shift, in letters, of a letter [distance] letters from the finger: away from it, growing with how much
     * the letters in between were magnified (the integral of the scale curve), then constant beyond the wave.
     */
    fun shift(distance: Float, peak: Float = peakScale): Float {
        if (distance == 0f || fisheye <= 0f) return 0f
        val area = scaleSpread * SQRT_HALF_PI * erf(abs(distance) / (scaleSpread * SQRT_2))
        return sign(distance) * fisheye * (peak - 1f) * area
    }

    companion object {
        val Default = ScrubberWaveSpec()
        private val SQRT_2 = sqrt(2f)
        private val SQRT_HALF_PI = sqrt(Math.PI.toFloat() / 2f)

        /** A gaussian rescaled so it reaches exactly 0 at [cutoff] instead of jumping there. */
        fun falloff(distance: Float, spread: Float, cutoff: Float): Float {
            if (spread <= 0f) return if (distance == 0f) 1f else 0f
            val value = exp(-(distance * distance) / (2f * spread * spread))
            return ((value - cutoff) / (1f - cutoff)).coerceIn(0f, 1f)
        }

        /** Abramowitz & Stegun 7.1.26, accurate to 1.5e-7: plenty for a few pixels of layout. */
        internal fun erf(x: Float): Float {
            val t = 1f / (1f + 0.3275911f * abs(x))
            val poly = t * (0.254829592f + t * (-0.284496736f + t * (1.421413741f + t * (-1.453152027f + t * 1.061405429f))))
            return sign(x) * (1f - poly * exp(-x * x))
        }
    }
}

/** One cell of the scrubber: a section letter, or one of Niagara's anchors bookending the alphabet. */
@Immutable
sealed interface ScrubberEntry {
    /** ★ at the top: back to the favorites. */
    data object Favorites : ScrubberEntry

    data class Letter(val letter: String) : ScrubberEntry

    /** 🔍 at the bottom: opens search when released on. */
    data object Search : ScrubberEntry

    companion object {
        /** The cells top to bottom: the anchors only when asked for, and nothing at all without letters. */
        fun build(letters: List<String>, favorites: Boolean, search: Boolean): List<ScrubberEntry> {
            if (letters.isEmpty()) return emptyList()
            return buildList {
                if (favorites) add(Favorites)
                letters.forEach { add(Letter(it)) }
                if (search) add(Search)
            }
        }

        /** Cell of [letter] among [entries], or -1 when that section is not on the strip. */
        fun indexOf(entries: List<ScrubberEntry>, letter: String?): Int =
            if (letter == null) -1 else entries.indexOfFirst { it is Letter && it.letter == letter }
    }
}

/**
 * At most one haptic tick per [minIntervalMs]: a fast fling across the strip then reads as a few distinct ticks
 * rather than a continuous buzz. Times come from the pointer events, so this stays pure and testable.
 */
class TickLimiter(private val minIntervalMs: Long = 40L) {
    private var last = Long.MIN_VALUE

    fun tryTick(nowMs: Long): Boolean {
        if (last != Long.MIN_VALUE && nowMs - last in 0 until minIntervalMs) return false
        last = nowMs
        return true
    }

    fun reset() {
        last = Long.MIN_VALUE
    }
}
