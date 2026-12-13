package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalHomeHorizontalSwipeTest {
    private fun tracker(
        thresholdPx: Float = 144f,
        touchSlopPx: Float = 16f,
        leftGuardPx: Float = 64f,
        rightGuardPx: Float = 96f,
    ) = HorizontalSwipeTracker(
        thresholdPx = thresholdPx,
        touchSlopPx = touchSlopPx,
        leftGuardPx = leftGuardPx,
        rightGuardPx = rightGuardPx,
    )

    @Test
    fun middleScreenHorizontalSwipesFireOncePerDirection() {
        val t = tracker()
        t.reset(downX = 300f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = 12f, totalDy = 0f, consumed = false))
        assertFalse(t.isHorizontalLocked)
        assertNull(t.onMove(totalDx = 40f, totalDy = 5f, consumed = false))
        assertTrue(t.isHorizontalLocked)
        assertEquals(HorizontalSwipeDirection.RIGHT, t.onMove(totalDx = 150f, totalDy = 10f, consumed = false))
        assertNull("fires at most once per gesture", t.onMove(totalDx = 240f, totalDy = 10f, consumed = false))

        t.reset(downX = 500f, containerWidthPx = 1080f)
        assertEquals(HorizontalSwipeDirection.LEFT, t.onMove(totalDx = -160f, totalDy = 20f, consumed = false))
        assertNull(t.onMove(totalDx = -260f, totalDy = 20f, consumed = false))
    }

    @Test
    fun rejectsTouchesStartingInBackEdgeOrScrubberGuardZones() {
        val t = tracker(leftGuardPx = 64f, rightGuardPx = 96f)
        // Left system Back edge.
        t.reset(downX = 40f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = 200f, totalDy = 0f, consumed = false))

        // Right scrubber + system Back edge.
        t.reset(downX = 1000f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = -200f, totalDy = 0f, consumed = false))

        // Just inside the safe middle zone succeeds.
        t.reset(downX = 64f, containerWidthPx = 1080f)
        assertEquals(HorizontalSwipeDirection.RIGHT, t.onMove(totalDx = 160f, totalDy = 0f, consumed = false))
    }

    @Test
    fun guardZonesProtectScrubberSideAndOppositeBackEdge() {
        assertEquals(96f to 64f, HorizontalSwipeTracker.guardZonesPx(edgeGuardPx = 64f, scrubberGuardPx = 96f, scrubberOnLeft = true))
        assertEquals(64f to 96f, HorizontalSwipeTracker.guardZonesPx(edgeGuardPx = 64f, scrubberGuardPx = 96f, scrubberOnLeft = false))
        assertEquals(120f to 120f, HorizontalSwipeTracker.guardZonesPx(edgeGuardPx = 120f, scrubberGuardPx = 96f, scrubberOnLeft = false))
    }

    @Test
    fun childConsumptionFromRowSwipeOrDragBlocksHorizontalSwipe() {
        val t = tracker()
        t.reset(downX = 300f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = 30f, totalDy = 0f, consumed = true))
        assertNull(t.onMove(totalDx = 220f, totalDy = 0f, consumed = false))
    }

    @Test
    fun nestedScrollBlocksHorizontalSwipeEvenIfGestureTurnsSideways() {
        val t = tracker()
        t.reset(downX = 300f, containerWidthPx = 1080f)
        t.onNestedScroll(consumedX = 0f, consumedY = -20f)
        assertNull(t.onMove(totalDx = 220f, totalDy = 10f, consumed = false))
    }

    @Test
    fun verticalScrollCrossingSlopFirstLocksOutLaterHorizontalDrift() {
        val t = tracker(touchSlopPx = 16f)
        t.reset(downX = 300f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = 4f, totalDy = 24f, consumed = false))
        assertFalse(t.isHorizontalLocked)
        assertNull(t.onMove(totalDx = 240f, totalDy = 24f, consumed = false))
    }

    @Test
    fun diagonalGestureNeverFires() {
        val t = tracker()
        t.reset(downX = 300f, containerWidthPx = 1080f)
        assertNull(t.onMove(totalDx = 180f, totalDy = 120f, consumed = false))
    }

    @Test
    fun narrowContainerWithNoMiddleBandNeverFires() {
        val t = tracker(leftGuardPx = 64f, rightGuardPx = 96f)
        t.reset(downX = 80f, containerWidthPx = 160f)
        assertNull(t.onMove(totalDx = 200f, totalDy = 0f, consumed = false))
    }
}
