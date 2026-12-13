package org.openminimal.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.ui.components.ScrubberMath
import org.openminimal.launcher.ui.components.SwipeDirection
import org.openminimal.launcher.ui.components.VerticalSwipeTracker

class SwipeUpTrackerTest {
    private fun tracker() = VerticalSwipeTracker(thresholdPx = 100f)

    @Test
    fun blankAreaSwipeFiresOnceEvenWhenAScrollableConsumedEvents() {
        val t = tracker()
        // A list with nothing to scroll still claims the drag and reports zero consumption.
        t.onNestedScroll(consumedY = 0f)
        assertEquals(null, t.onMove(0f, -50f, consumed = true))
        assertEquals(SwipeDirection.UP, t.onMove(5f, -120f, consumed = true))
        assertEquals("fires only once", null, t.onMove(5f, -200f, consumed = true))
    }

    @Test
    fun swipeFromUnconsumedBlankSpaceFires() {
        assertEquals(SwipeDirection.UP, tracker().onMove(0f, -150f, consumed = false))
    }

    @Test
    fun scrollingOverflowingContentNeverOpensTheDrawer() {
        val t = tracker()
        t.onNestedScroll(consumedY = -40f)
        assertEquals(null, t.onMove(0f, -300f, consumed = true))
        // Even after the list reaches its end within the same gesture.
        t.onNestedScroll(consumedY = 0f)
        assertEquals(null, t.onMove(0f, -500f, consumed = true))
    }

    @Test
    fun listAlreadyAtItsEndLetsTheSwipeThrough() {
        val t = tracker()
        t.onNestedScroll(consumedY = 0f)
        assertEquals(SwipeDirection.UP, t.onMove(0f, -140f, consumed = true))
    }

    @Test
    fun scrubberDragsThatConsumeWithoutScrollingAreIgnored() {
        val t = tracker()
        assertEquals(null, t.onMove(0f, -200f, consumed = true))
    }

    @Test
    fun diagonalAndDownwardGesturesDoNotFireUp() {
        assertEquals(null, tracker().onMove(100f, -150f, consumed = false))
        assertEquals(SwipeDirection.DOWN, tracker().onMove(0f, 150f, consumed = false))
        assertEquals(null, tracker().onMove(0f, -99f, consumed = false))
    }

    @Test
    fun resetStartsAFreshGesture() {
        val t = tracker()
        t.onNestedScroll(consumedY = -10f)
        assertEquals(null, t.onMove(0f, -200f, consumed = true))
        t.reset()
        assertEquals(SwipeDirection.UP, t.onMove(0f, -200f, consumed = false))
    }

    @Test
    fun scrubberMapsTouchToClampedLetterIndex() {
        assertEquals(0, ScrubberMath.indexAt(-20f, 260, 26))
        assertEquals(0, ScrubberMath.indexAt(5f, 260, 26))
        assertEquals(13, ScrubberMath.indexAt(135f, 260, 26))
        assertEquals(25, ScrubberMath.indexAt(900f, 260, 26))
        assertEquals("zero height must not divide by zero", 2, ScrubberMath.indexAt(10f, 0, 3))
    }

    @Test
    fun verticalSwipeTrackerDetectsBothUpAndDownAndFiresOnce() {
        val t = VerticalSwipeTracker(thresholdPx = 100f)
        assertEquals(null, t.onMove(0f, 50f, consumed = false))
        assertEquals(SwipeDirection.DOWN, t.onMove(10f, 120f, consumed = false))
        assertEquals(null, t.onMove(10f, 200f, consumed = false))

        t.reset()
        assertEquals(SwipeDirection.UP, t.onMove(-5f, -130f, consumed = false))

        t.reset()
        t.onNestedScroll(consumedY = 25f)
        assertEquals(null, t.onMove(0f, 200f, consumed = true))
    }
    @Test
    fun continuousUpwardDragStartsAtSlopWithoutChangingDownwardThreshold() {
        val t = VerticalSwipeTracker(thresholdPx = 100f, upwardThresholdPx = 12f)
        assertEquals(null, t.onMove(0f, -10f, consumed = false))
        assertEquals(SwipeDirection.UP, t.onMove(0f, -15f, consumed = false))
        t.reset()
        assertEquals(null, t.onMove(0f, 15f, consumed = false))
        assertEquals(SwipeDirection.DOWN, t.onMove(0f, 110f, consumed = false))
    }

    @Test
    fun earlyUpwardThresholdStillDefersToScrolledContent() {
        val t = VerticalSwipeTracker(thresholdPx = 100f, upwardThresholdPx = 12f)
        t.onNestedScroll(-1f)
        assertEquals(null, t.onMove(0f, -15f, consumed = true))
    }

}
