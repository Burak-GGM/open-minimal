package org.openminimal.launcher.data

import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconNormalizerTest {
    private val size = 200

    private fun mask(visible: (x: Float, y: Float) -> Boolean): ByteArray =
        ByteArray(size * size) { i ->
            val x = (i % size) + 0.5f
            val y = (i / size) + 0.5f
            if (visible(x, y)) 0xFF.toByte() else 0
        }

    @Test
    fun anEmptyOrSmallIconIsNeverScaledUp() {
        assertEquals(1f, IconNormalizer.scale(ByteArray(size * size), size, size), 0f)
        val small = mask { x, y -> x in 50f..150f && y in 50f..150f }
        assertEquals(1f, IconNormalizer.scale(small, size, size), 0f)
    }

    @Test
    fun aFullSquareShrinksToTheSquareTargetArea() {
        val square = mask { _, _ -> true }
        assertEquals(sqrt(375f / 576f), IconNormalizer.scale(square, size, size), 0.002f)
    }

    @Test
    fun aFullCircleShrinksToAboutTheAdaptiveVisibleSize() {
        val circle = mask { x, y -> hypot(x - 100f, y - 100f) <= 100f }
        val scale = IconNormalizer.scale(circle, size, size)
        // A circle that fills the box lands at roughly an adaptive icon's 0.92.
        assertEquals(IconNormalizer.ICON_VISIBLE_AREA_FACTOR, scale, 0.01f)
    }

    @Test
    fun theHullFillsConcaveGapsSoACrossCountsAsItsOutline() {
        val cross = mask { x, y -> (x in 70f..130f) || (y in 70f..130f) }
        val square = mask { _, _ -> true }
        // The cross's hull is an octagon, rounder than the square, so it may cover more of the box.
        assertTrue(IconNormalizer.scale(cross, size, size) > IconNormalizer.scale(square, size, size))
    }

    @Test
    fun faintPixelsDoNotCount() {
        val faint = ByteArray(size * size) { IconNormalizer.MIN_VISIBLE_ALPHA.toByte() }
        assertEquals(1f, IconNormalizer.scale(faint, size, size), 0f)
    }
}
