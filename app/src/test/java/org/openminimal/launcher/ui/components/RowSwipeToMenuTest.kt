package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowSwipeToMenuTest {

    private fun tracker(rtl: Boolean = false, touchSlopPx: Float = 24f, triggerPx: Float = 120f, maxTranslationPx: Float = 168f) =
        RowSwipeTracker(
            touchSlopPx = touchSlopPx,
            triggerPx = triggerPx,
            maxTranslationPx = maxTranslationPx,
            rtl = rtl,
        )

    @Test
    fun movementWithinTouchSlopStaysPendingWithZeroTranslation() {
        val t = tracker()
        val u1 = t.onMove(10f, 2f, consumed = false)
        assertEquals(RowSwipePhase.PENDING, u1.phase)
        assertEquals(0f, u1.translationPx, 0.001f)
        assertFalse(u1.justTriggered)

        // Small jitter in the wrong direction inside slop does not reject a later inward swipe.
        val u2 = t.onMove(-8f, 4f, consumed = false)
        assertEquals(RowSwipePhase.PENDING, u2.phase)

        val u3 = t.onMove(30f, 0f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, u3.phase)
    }

    @Test
    fun verticalScrollCancelsSwipeAndStaysCancelled() {
        val t = tracker()
        val vertical = t.onMove(4f, 30f, consumed = false)
        assertEquals(RowSwipePhase.CANCELLED, vertical.phase)
        assertEquals(0f, vertical.translationPx, 0.001f)
        assertFalse(vertical.justTriggered)

        // Turning horizontal later in the same gesture must not hijack an active scroll.
        val later = t.onMove(200f, 30f, consumed = false)
        assertEquals(RowSwipePhase.CANCELLED, later.phase)
        assertFalse(later.justTriggered)
    }

    @Test
    fun diagonalGestureBelowHorizontalBiasDefersToVerticalScroll() {
        val t = tracker()
        // At 45° (dx == dy), ratio is 1.0 < 1.8 -> vertical scroll wins.
        val diagonal = t.onMove(20f, 20f, consumed = false)
        assertEquals(RowSwipePhase.CANCELLED, diagonal.phase)

        // Clearly horizontal (30 / 10 = 3.0 >= 1.8) -> locks active.
        val t2 = tracker()
        val shallow = t2.onMove(30f, 10f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, shallow.phase)
    }

    @Test
    fun outwardSwipeIsCancelledInLtrAndRtl() {
        val ltr = tracker(rtl = false)
        assertEquals(RowSwipePhase.CANCELLED, ltr.onMove(-30f, 0f, consumed = false).phase)

        val rtl = tracker(rtl = true)
        assertEquals(RowSwipePhase.CANCELLED, rtl.onMove(30f, 0f, consumed = false).phase)
    }

    @Test
    fun ltrInwardSwipeTranslatesWithResistanceAndTriggersAtThreshold() {
        val t = tracker(rtl = false, touchSlopPx = 24f, triggerPx = 120f, maxTranslationPx = 168f)

        // Locks right past touch slop with zero initial jump.
        val locked = t.onMove(25f, 0f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, locked.phase)
        assertEquals(0f, locked.translationPx, 0.001f)
        assertEquals(0f, locked.progress, 0.001f)
        assertFalse(locked.justTriggered)

        // Follows finger positively with resistance (< raw excess and < maxTranslationPx).
        val mid = t.onMove(85f, 4f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, mid.phase)
        assertTrue(mid.translationPx > 0f)
        assertTrue(mid.translationPx < 60f) // excess = 60, damped strictly less than raw
        assertTrue(mid.progress in 0.5f..0.8f)
        assertFalse(mid.justTriggered)

        // Crossing threshold triggers once and resets translation to 0 for spring-back.
        val hit = t.onMove(120f, 4f, consumed = false)
        assertEquals(RowSwipePhase.TRIGGERED, hit.phase)
        assertTrue(hit.justTriggered)
        assertEquals(0f, hit.translationPx, 0.001f)
        assertEquals(1f, hit.progress, 0.001f)

        // Further moves while finger is still down do not re-trigger.
        val after = t.onMove(160f, 4f, consumed = false)
        assertEquals(RowSwipePhase.TRIGGERED, after.phase)
        assertFalse(after.justTriggered)
    }

    @Test
    fun rtlMirrorsDirectionAndTranslationSign() {
        val t = tracker(rtl = true, touchSlopPx = 24f, triggerPx = 120f, maxTranslationPx = 168f)

        val locked = t.onMove(-25f, 0f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, locked.phase)
        assertEquals(0f, locked.translationPx, 0.001f)

        val mid = t.onMove(-85f, 0f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, mid.phase)
        assertTrue("RTL shift should be negative (leftward toward centre)", mid.translationPx < 0f)

        val hit = t.onMove(-122f, 0f, consumed = false)
        assertEquals(RowSwipePhase.TRIGGERED, hit.phase)
        assertTrue(hit.justTriggered)
    }

    @Test
    fun pullingBackWhileActiveClampsAtZeroWithoutCrossingStartEdge() {
        val t = tracker(rtl = false)
        t.onMove(25f, 0f, consumed = false)
        val pulled = t.onMove(70f, 0f, consumed = false)
        assertTrue(pulled.translationPx > 0f)

        val back = t.onMove(-20f, 0f, consumed = false)
        assertEquals(RowSwipePhase.ACTIVE, back.phase)
        assertEquals(0f, back.translationPx, 0.001f)
        assertEquals(0f, back.progress, 0.001f)
    }

    @Test
    fun consumedEventCancelsPendingAndActiveSwipe() {
        // Long-press drag consumes events on Initial pass before horizontal grouping movement.
        val pending = tracker()
        val cancelledPending = pending.onMove(60f, 0f, consumed = true)
        assertEquals(RowSwipePhase.CANCELLED, cancelledPending.phase)
        assertFalse(cancelledPending.justTriggered)

        val active = tracker()
        assertEquals(RowSwipePhase.ACTIVE, active.onMove(30f, 0f, consumed = false).phase)
        val cancelledActive = active.onMove(90f, 0f, consumed = true)
        assertEquals(RowSwipePhase.CANCELLED, cancelledActive.phase)
        assertEquals(0f, cancelledActive.translationPx, 0.001f)
    }

    @Test
    fun fastSingleJumpPastThresholdLocksAndTriggersImmediately() {
        val t = tracker(touchSlopPx = 24f, triggerPx = 120f)
        val jump = t.onMove(140f, 5f, consumed = false)
        assertEquals(RowSwipePhase.TRIGGERED, jump.phase)
        assertTrue(jump.justTriggered)
    }

    @Test
    fun triggerAlwaysExceedsTouchSlopEvenWhenConfiguredSmaller() {
        val t = tracker(touchSlopPx = 50f, triggerPx = 30f)
        assertEquals(RowSwipePhase.PENDING, t.onMove(40f, 0f, consumed = false).phase)
        val hit = t.onMove(52f, 0f, consumed = false)
        assertEquals(RowSwipePhase.TRIGGERED, hit.phase)
        assertTrue(hit.justTriggered)
    }

    @Test
    fun dampingCurveIsMonotonicAndBoundedBelowMax() {
        val spec = RowSwipeSpec.Default
        val max = 168f
        assertEquals(0f, spec.dampedTranslation(0f, max), 0.001f)
        assertEquals(0f, spec.dampedTranslation(-10f, max), 0.001f)

        var prev = 0f
        for (excess in listOf(10f, 30f, 60f, 120f, 500f, 5000f)) {
            val cur = spec.dampedTranslation(excess, max)
            assertTrue("Expected monotonic increase at $excess", cur > prev)
            assertTrue("Expected damped translation < max ($max), got $cur", cur < max)
            prev = cur
        }
    }

    @Test
    fun resetAllowsReusingTrackerForNextGesture() {
        val t = tracker()
        assertEquals(RowSwipePhase.CANCELLED, t.onMove(0f, 40f, consumed = false).phase)
        t.reset()
        assertEquals(RowSwipePhase.PENDING, t.currentPhase)
        assertEquals(RowSwipePhase.ACTIVE, t.onMove(30f, 0f, consumed = false).phase)
    }
}
