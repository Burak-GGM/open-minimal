package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrubberFastScrollTest {
    // 26 letters, 10 px each.
    private fun index(y: Float, current: Int = -1) = ScrubberMath.indexAt(y, 260, 26, current)

    @Test
    fun withoutACurrentLetterTheFingerPicksTheCellUnderIt() {
        assertEquals(4, index(41f))
        assertEquals(3, index(39f))
    }

    @Test
    fun theCurrentLetterHoldsJustPastItsEdge() {
        // Letter 3 spans 30..40 px; it holds until 2 px (a fifth of a letter) past either edge.
        assertEquals(3, index(41f, current = 3))
        assertEquals(3, index(28.5f, current = 3))
        assertEquals(4, index(42.5f, current = 3))
        assertEquals(2, index(27.5f, current = 3))
    }

    @Test
    fun aFastFlickStillLandsOnTheLetterUnderTheFinger() {
        assertEquals(20, index(205f, current = 3))
        assertEquals(25, index(9999f, current = 3))
        assertEquals(0, index(-50f, current = 3))
    }

    @Test
    fun aStaleCurrentLetterIsIgnored() {
        assertEquals(5, ScrubberMath.indexAt(55f, 260, 26, current = 40))
    }

    @Test
    fun accessibilityProgressSelectsTheNearestAvailableLetter() {
        assertEquals(2, ScrubberMath.progressIndex(1.6f, 3))
        assertEquals(1, ScrubberMath.progressIndex(1.4f, 3))
        assertEquals(0, ScrubberMath.progressIndex(-5f, 3))
        assertEquals(2, ScrubberMath.progressIndex(5f, 3))
        assertNull(ScrubberMath.progressIndex(0f, 0))
        assertNull(ScrubberMath.progressIndex(Float.NaN, 3))
    }

    @Test
    fun theBubbleCentresOnTheFingerInsideTheScrubber() {
        assertEquals(69f, ScrubberMath.bubbleTop(100f, 62f, 500f), 0.001f)
        assertEquals(0f, ScrubberMath.bubbleTop(10f, 62f, 500f), 0.001f)
        assertEquals(438f, ScrubberMath.bubbleTop(495f, 62f, 500f), 0.001f)
        // A scrubber shorter than the bubble pins it to the top.
        assertEquals(0f, ScrubberMath.bubbleTop(20f, 62f, 40f), 0.001f)
    }

    @Test
    fun theBackGestureExclusionBandStaysInsideTheScrubber() {
        // Centred on the last scrub.
        assertEquals(200, ScrubberMath.exclusionTop(300f, 200, 600))
        // Clamped at both ends, so the band never claims edge space beyond the strip.
        assertEquals(0, ScrubberMath.exclusionTop(20f, 200, 600))
        assertEquals(400, ScrubberMath.exclusionTop(590f, 200, 600))
        // A strip shorter than the band is covered from its top.
        assertEquals(0, ScrubberMath.exclusionTop(50f, 200, 120))
    }
}
