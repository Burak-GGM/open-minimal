package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockScalingTest {
    @Test
    fun smallFontScaleIsLeftAlone() {
        assertEquals(80f, ClockScaling.timeSp(80f, 1f), 0.001f)
        // Below the cap the on-screen size is still base * scale, i.e. the sp value is unchanged.
        assertEquals(80f, ClockScaling.timeSp(80f, 1.15f), 0.001f)
    }

    @Test
    fun onScreenSizeStopsGrowingAtTheCap() {
        for (scale in listOf(1.5f, 2f, 3f)) {
            val onScreen = ClockScaling.timeSp(80f, scale) * scale
            assertEquals(80f * ClockScaling.MAX_FONT_SCALE, onScreen, 0.01f)
        }
    }

    @Test
    fun degenerateScaleDoesNotDivideByZero() {
        assertEquals(true, ClockScaling.timeSp(56f, 0f).isFinite())
    }
}
