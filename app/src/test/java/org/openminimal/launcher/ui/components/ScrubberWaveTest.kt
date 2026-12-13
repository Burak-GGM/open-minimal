package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrubberWaveTest {
    private val spec = ScrubberWaveSpec.Default

    @Test
    fun touchedLetterGetsTheFullPushAndPeakScale() {
        assertEquals(1f, spec.push(0f), 0.0001f)
        assertEquals(spec.peakScale, spec.scale(0f), 0.0001f)
        assertEquals(0f, spec.shift(0f), 0f)
    }

    @Test
    fun defaultsAreNiagaraDeep() {
        // Deep enough to clear a thumb: the gap analysis puts Niagara at ~44–56dp and ~2.0–2.4x.
        assertTrue(spec.pushDp in 44f..56f)
        assertTrue(spec.peakScale in 2.0f..2.4f)
        assertTrue("springy coming in", spec.enterDamping < 1f)
        assertTrue("settles back calmer than it came in", spec.exitDamping > spec.enterDamping)
    }

    @Test
    fun curvesFallOffSmoothlyAndSymmetrically() {
        val pushes = (0..8).map { spec.push(it.toFloat()) }
        val scales = (0..8).map { spec.scale(it.toFloat()) }
        assertTrue(pushes.zipWithNext().all { (near, far) -> near >= far })
        assertTrue(scales.zipWithNext().all { (near, far) -> near >= far })
        assertEquals(spec.push(2f), spec.push(-2f), 0.0001f)
        assertEquals(spec.scale(1.5f), spec.scale(-1.5f), 0.0001f)
        // Small steps of the finger move the curve by small amounts: no jumps as it crosses letters.
        var previous = spec.push(0f)
        var d = 0.05f
        while (d < 8f) {
            val value = spec.push(d)
            assertTrue("push jumps at $d", previous - value < 0.05f)
            previous = value
            d += 0.05f
        }
    }

    @Test
    fun theArcIsWiderThanTheMagnification() {
        // Neighbours stay well pushed out (a smooth arc) while only the touched letter is clearly enlarged.
        assertTrue(spec.push(1f) > 0.8f)
        val neighbourGrowth = (spec.scale(1f) - 1f) / (spec.peakScale - 1f)
        assertTrue(neighbourGrowth in 0.3f..0.7f)
    }

    @Test
    fun farLettersDoNotMoveAtAll() {
        assertEquals(0f, spec.push(7f), 0f)
        assertEquals(0f, spec.push(25f), 0f)
        assertEquals(1f, spec.scale(4f), 0f)
        assertEquals(1f, spec.scale(25f), 0f)
    }

    @Test
    fun neighboursPartToMakeRoomThenHoldStill() {
        assertTrue(spec.shift(1f) > 0f)
        assertTrue(spec.shift(-1f) < 0f)
        assertEquals(-spec.shift(2f), spec.shift(-2f), 0.0001f)
        // Beyond the magnified letters the shift is constant: the far strip moves as one, without bunching.
        assertEquals(spec.shift(6f), spec.shift(20f), 0.001f)
        assertTrue("under half a letter", spec.shift(20f) < 0.5f)
        // The gap between the touched letter and its neighbour widens by most of what the growth needs.
        val needed = (spec.scale(0f) + spec.scale(1f)) / 2f - 1f
        assertTrue(spec.shift(1f) in 0.2f * needed..needed)
    }

    @Test
    fun largeLettersAreNotMagnifiedPastTheCap() {
        assertEquals(spec.peakScale, spec.peakScaleFor(11f), 0.0001f)
        assertEquals(spec.maxPeakGlyphDp / 20f, spec.peakScaleFor(20f), 0.0001f)
        assertEquals(1f, spec.peakScaleFor(100f), 0f)
        assertEquals(spec.peakScale, spec.peakScaleFor(0f), 0f)
    }

    @Test
    fun erfMatchesKnownValues() {
        assertEquals(0f, ScrubberWaveSpec.erf(0f), 1e-6f)
        assertEquals(0.5205f, ScrubberWaveSpec.erf(0.5f), 1e-4f)
        assertEquals(0.8427f, ScrubberWaveSpec.erf(1f), 1e-4f)
        assertEquals(-0.8427f, ScrubberWaveSpec.erf(-1f), 1e-4f)
        assertEquals(1f, ScrubberWaveSpec.erf(5f), 1e-5f)
    }

    @Test
    fun anchorsBookendTheLettersOnlyWhenAsked() {
        val letters = listOf("A", "B", "Ç", "İ", "Ş", "#")
        val both = ScrubberEntry.build(letters, favorites = true, search = true)
        assertEquals(ScrubberEntry.Favorites, both.first())
        assertEquals(ScrubberEntry.Search, both.last())
        assertEquals(letters, both.filterIsInstance<ScrubberEntry.Letter>().map { it.letter })
        assertEquals(3, ScrubberEntry.indexOf(both, "Ç"))
        assertEquals(-1, ScrubberEntry.indexOf(both, "Z"))
        assertEquals(-1, ScrubberEntry.indexOf(both, null))

        val plain = ScrubberEntry.build(letters, favorites = false, search = false)
        assertEquals(letters.map(ScrubberEntry::Letter), plain)
        assertEquals(2, ScrubberEntry.indexOf(plain, "Ç"))

        assertTrue("no anchors without sections", ScrubberEntry.build(emptyList(), true, true).isEmpty())
    }

    @Test
    fun touchMapsOntoAnchorsAtTheEnds() {
        val entries = ScrubberEntry.build(listOf("A", "B", "C"), favorites = true, search = true)
        assertEquals(ScrubberEntry.Favorites, entries[ScrubberMath.indexAt(-5f, 500, entries.size)])
        assertEquals(ScrubberEntry.Letter("A"), entries[ScrubberMath.indexAt(150f, 500, entries.size)])
        assertEquals(ScrubberEntry.Search, entries[ScrubberMath.indexAt(9999f, 500, entries.size)])
    }

    @Test
    fun ticksAreRateLimited() {
        val ticks = TickLimiter(minIntervalMs = 40L)
        assertTrue(ticks.tryTick(1_000L))
        assertFalse(ticks.tryTick(1_010L))
        assertFalse(ticks.tryTick(1_039L))
        assertTrue(ticks.tryTick(1_040L))
        assertFalse(ticks.tryTick(1_041L))
        // A fresh scrub always ticks on touch-down, even right after the last one.
        ticks.reset()
        assertTrue(ticks.tryTick(1_042L))
        // A clock that goes backwards (a new event stream) is not held off for ever.
        assertTrue(ticks.tryTick(10L))
    }

    @Test
    fun indexMappingStillClampsToTheLetters() {
        assertEquals(0, ScrubberMath.indexAt(-10f, 260, 26))
        assertEquals(25, ScrubberMath.indexAt(9999f, 260, 26))
        assertEquals(13, ScrubberMath.indexAt(135f, 260, 26))
    }
}
