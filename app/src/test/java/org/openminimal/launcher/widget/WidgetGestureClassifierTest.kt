package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGestureClassifierTest {
    private fun classifier() = WidgetGestureClassifier(
        touchSlopPx = 20f,
        swipeThresholdPx = 100f,
        minFlingDistancePx = 45f,
        minFlingVelocityPxPerSec = 800f,
    )

    @Test
    fun androidScrollDirectionMatchesViewCanScrollVerticallyConvention() {
        assertEquals(1, WidgetSwipeDirection.UP.androidScrollDirection())
        assertEquals(-1, WidgetSwipeDirection.DOWN.androidScrollDirection())
    }

    @Test
    fun tapWithinSlopStaysUnintercepted() {
        val c = classifier()
        c.onDown(100f, 200f)
        assertEquals(
            WidgetMoveDecision.KeepWaiting,
            c.onMove(105f, 192f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertFalse(c.isIntercepting)
        assertEquals(
            WidgetUpDecision.None,
            c.onUp(105f, 192f, velocityYPxPerSec = 0f, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(WidgetTouchMode.IDLE, c.mode)
    }

    @Test
    fun clearVerticalSwipeUpOverNonScrollableWidgetInterceptsAndFiresOnce() {
        val c = classifier()
        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptSwipe,
            c.onMove(205f, 270f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertTrue(c.isIntercepting)
        assertEquals(WidgetTouchMode.VERTICAL_SWIPE, c.mode)

        // Past threshold fires once.
        assertEquals(
            WidgetMoveDecision.FireSwipe(WidgetSwipeDirection.UP),
            c.onMove(210f, 195f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        // Further movement never double-fires.
        assertEquals(
            WidgetMoveDecision.ContinueSwipe,
            c.onMove(210f, 120f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        // Release after already firing returns SwipeEnded, not a second FireSwipe.
        assertEquals(
            WidgetUpDecision.SwipeEnded,
            c.onUp(210f, 120f, velocityYPxPerSec = -1500f, swipeUpEnabled = true, swipeDownEnabled = false),
        )
    }

    @Test
    fun singleLargeJumpUpImmediatelyInterceptsAndFires() {
        val c = classifier()
        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptAndFireSwipe(WidgetSwipeDirection.UP),
            c.onMove(200f, 150f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertTrue(c.isIntercepting)
    }

    @Test
    fun fastVerticalFlingBelowDistanceThresholdFiresOnUp() {
        val c = classifier()
        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptSwipe,
            c.onMove(200f, 270f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertEquals(
            WidgetMoveDecision.ContinueSwipe,
            c.onMove(204f, 240f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertEquals(
            WidgetUpDecision.FireSwipe(WidgetSwipeDirection.UP),
            c.onUp(204f, 240f, velocityYPxPerSec = -1200f, swipeUpEnabled = true, swipeDownEnabled = false),
        )
    }

    @Test
    fun slowShortDragInterceptsClickWithoutOpeningDrawer() {
        val c = classifier()
        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptSwipe,
            c.onMove(200f, 270f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertEquals(
            WidgetUpDecision.SwipeEnded,
            c.onUp(200f, 250f, velocityYPxPerSec = -200f, swipeUpEnabled = true, swipeDownEnabled = false),
        )
    }

    @Test
    fun scrollableWidgetKeepsItsOwnScrollingInScrollableDirectionOnly() {
        val c = classifier()
        // Widget at top of list: can scroll down (UP swipe -> true), cannot scroll up (DOWN swipe -> false).
        val atTop: (WidgetSwipeDirection) -> Boolean = { it == WidgetSwipeDirection.UP }

        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.CancelLongPressAndDefer,
            c.onMove(200f, 260f, canWidgetScroll = atTop, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertFalse(c.isIntercepting)
        assertEquals(WidgetTouchMode.DEFERRED_TO_WIDGET, c.mode)

        // Same widget swiped DOWN (cannot scroll further up) intercepts for home swipe-down.
        c.onDown(200f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptSwipe,
            c.onMove(200f, 335f, canWidgetScroll = atTop, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(
            WidgetMoveDecision.FireSwipe(WidgetSwipeDirection.DOWN),
            c.onMove(200f, 410f, canWidgetScroll = atTop, swipeUpEnabled = true, swipeDownEnabled = true),
        )
    }

    @Test
    fun horizontalAndDiagonalDragsDeferWithoutIntercepting() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertEquals(
            WidgetMoveDecision.CancelLongPressAndDefer,
            c.onMove(135f, 105f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertFalse(c.isIntercepting)

        // 45-degree diagonal fails vertical dominance (1.25x).
        c.onDown(100f, 100f)
        assertEquals(
            WidgetMoveDecision.CancelLongPressAndDefer,
            c.onMove(125f, 75f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertFalse(c.isIntercepting)
    }

    @Test
    fun disabledSwipeDownDoesNotInterceptDownwardDrag() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertEquals(
            WidgetMoveDecision.CancelLongPressAndDefer,
            c.onMove(100f, 140f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = false),
        )
        assertFalse(c.isIntercepting)
    }

    @Test
    fun reversingSwipeDirectionDoesNotFireOppositeDirection() {
        val c = classifier()
        c.onDown(100f, 300f)
        assertEquals(
            WidgetMoveDecision.InterceptSwipe,
            c.onMove(100f, 270f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        // Finger reverses downward past threshold.
        assertEquals(
            WidgetMoveDecision.ContinueSwipe,
            c.onMove(100f, 450f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(
            WidgetUpDecision.SwipeEnded,
            c.onUp(100f, 450f, velocityYPxPerSec = 1500f, swipeUpEnabled = true, swipeDownEnabled = true),
        )
    }

    @Test
    fun longPressWithoutMovingSelectsWidgetForResizeOnRelease() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertTrue(c.onLongPressTimeout(102f, 103f, enabled = true))
        assertEquals(WidgetTouchMode.LONG_PRESSED, c.mode)
        assertTrue(c.isIntercepting)

        // Small jitter below slop stays in HoldLongPress.
        assertEquals(
            WidgetMoveDecision.HoldLongPress,
            c.onMove(110f, 110f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(
            WidgetUpDecision.SelectForResize,
            c.onUp(110f, 110f, velocityYPxPerSec = 0f, swipeUpEnabled = true, swipeDownEnabled = true),
        )
    }

    @Test
    fun longPressThenMoveStartsBodyDragAndDropsOnRelease() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertTrue(c.onLongPressTimeout(100f, 100f, enabled = true))

        assertEquals(
            WidgetMoveDecision.StartWidgetDrag,
            c.onMove(125f, 105f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(WidgetTouchMode.DRAGGING_WIDGET, c.mode)
        assertEquals(
            WidgetMoveDecision.MoveWidgetDrag,
            c.onMove(160f, 220f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true),
        )
        assertEquals(
            WidgetUpDecision.DropWidget,
            c.onUp(160f, 220f, velocityYPxPerSec = 0f, swipeUpEnabled = true, swipeDownEnabled = true),
        )
    }

    @Test
    fun longPressIgnoredWhenDisabledOrAlreadyMovedPastSlop() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertFalse(c.onLongPressTimeout(100f, 100f, enabled = false))
        assertEquals(WidgetTouchMode.PENDING, c.mode)

        c.onMove(140f, 100f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true)
        assertEquals(WidgetTouchMode.DEFERRED_TO_WIDGET, c.mode)
        assertFalse(c.onLongPressTimeout(140f, 100f, enabled = true))
    }

    @Test
    fun cancelReportsDragCancelOnlyWhenLiftedOrDragging() {
        val c = classifier()
        c.onDown(100f, 100f)
        assertEquals(WidgetCancelDecision.NONE, c.onCancel())

        c.onDown(100f, 100f)
        c.onLongPressTimeout(100f, 100f, enabled = true)
        assertEquals(WidgetCancelDecision.CANCEL_WIDGET_DRAG, c.onCancel())

        c.onDown(100f, 100f)
        c.onLongPressTimeout(100f, 100f, enabled = true)
        c.onMove(140f, 140f, canWidgetScroll = { false }, swipeUpEnabled = true, swipeDownEnabled = true)
        assertEquals(WidgetCancelDecision.CANCEL_WIDGET_DRAG, c.onCancel())
    }
}
