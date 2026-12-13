package org.openminimal.launcher.widget

import kotlin.math.abs
import kotlin.math.hypot

enum class WidgetSwipeDirection {
    UP,
    DOWN;

    /**
     * Direction argument for `View.canScrollVertically(int)`:
     * swiping the finger up scrolls content down (+1); swiping down scrolls content up (-1).
     */
    fun androidScrollDirection(): Int = when (this) {
        UP -> 1
        DOWN -> -1
    }
}

enum class WidgetTouchMode {
    IDLE,
    PENDING,
    VERTICAL_SWIPE,
    LONG_PRESSED,
    DRAGGING_WIDGET,
    DEFERRED_TO_WIDGET,
}

sealed interface WidgetMoveDecision {
    /** Still within touch slop before long-press; let child observe events and keep timer running. */
    data object KeepWaiting : WidgetMoveDecision

    /** Moved past slop in a non-intercepted direction or over a scrollable child; cancel long-press and defer. */
    data object CancelLongPressAndDefer : WidgetMoveDecision

    /** Intercept the gesture from the widget child as a vertical home swipe (threshold not yet reached). */
    data object InterceptSwipe : WidgetMoveDecision

    /** Intercept the gesture and immediately trigger the home swipe (single large jump past threshold). */
    data class InterceptAndFireSwipe(val direction: WidgetSwipeDirection) : WidgetMoveDecision

    /** Already intercepting a vertical swipe; threshold has not yet been crossed. */
    data object ContinueSwipe : WidgetMoveDecision

    /** Already intercepting a vertical swipe; threshold crossed now. */
    data class FireSwipe(val direction: WidgetSwipeDirection) : WidgetMoveDecision

    /** Long-press active, finger still inside drag slop. */
    data object HoldLongPress : WidgetMoveDecision

    /** Finger moved past drag slop after long-press; transition from lifted to dragging. */
    data object StartWidgetDrag : WidgetMoveDecision

    /** Continue moving the dragged widget. */
    data object MoveWidgetDrag : WidgetMoveDecision

    /** Gesture already deferred or idle. */
    data object Ignore : WidgetMoveDecision
}

sealed interface WidgetUpDecision {
    data class FireSwipe(val direction: WidgetSwipeDirection) : WidgetUpDecision
    data object SwipeEnded : WidgetUpDecision
    data object SelectForResize : WidgetUpDecision
    data object DropWidget : WidgetUpDecision
    data object None : WidgetUpDecision
}

enum class WidgetCancelDecision {
    NONE,
    CANCEL_WIDGET_DRAG,
}

/**
 * Pure state machine classifying touches on a home-screen `AppWidgetHostView`.
 *
 * - Taps (< [touchSlopPx], < long-press timeout) stay unintercepted so widgets launch or handle clicks.
 * - Vertical drags past [touchSlopPx] with clear vertical dominance are deferred when the touched child
 *   can scroll in that direction, and otherwise intercepted as home swipes (triggering once
 *   [swipeThresholdPx] is reached or on a fast vertical fling past [minFlingDistancePx]).
 * - Long-presses lift the widget; releasing without moving past [touchSlopPx] enters resize mode,
 *   while moving drags the widget body across cells and pages.
 */
class WidgetGestureClassifier(
    private val touchSlopPx: Float,
    private val swipeThresholdPx: Float,
    private val minFlingDistancePx: Float = maxOf(touchSlopPx * 2f, swipeThresholdPx * 0.4f),
    private val minFlingVelocityPxPerSec: Float = 800f,
    private val verticalDominanceRatio: Float = DEFAULT_VERTICAL_DOMINANCE,
) {
    var mode: WidgetTouchMode = WidgetTouchMode.IDLE
        private set

    private var downX = 0f
    private var downY = 0f
    private var longPressX = 0f
    private var longPressY = 0f
    private var swipeDirection: WidgetSwipeDirection? = null
    private var swipeFired = false

    val isIntercepting: Boolean
        get() = mode == WidgetTouchMode.VERTICAL_SWIPE ||
            mode == WidgetTouchMode.LONG_PRESSED ||
            mode == WidgetTouchMode.DRAGGING_WIDGET

    fun reset() {
        mode = WidgetTouchMode.IDLE
        swipeDirection = null
        swipeFired = false
    }

    fun onDown(x: Float, y: Float) {
        mode = WidgetTouchMode.PENDING
        downX = x
        downY = y
        longPressX = x
        longPressY = y
        swipeDirection = null
        swipeFired = false
    }

    /** Fires when the platform long-press timeout elapses while the finger is still within slop. */
    fun onLongPressTimeout(currentX: Float, currentY: Float, enabled: Boolean): Boolean {
        if (mode != WidgetTouchMode.PENDING || !enabled) return false
        mode = WidgetTouchMode.LONG_PRESSED
        longPressX = currentX
        longPressY = currentY
        return true
    }

    fun onMove(
        x: Float,
        y: Float,
        canWidgetScroll: (WidgetSwipeDirection) -> Boolean,
        swipeUpEnabled: Boolean,
        swipeDownEnabled: Boolean,
    ): WidgetMoveDecision = when (mode) {
        WidgetTouchMode.PENDING -> {
            val dx = x - downX
            val dy = y - downY
            if (hypot(dx, dy) <= touchSlopPx) {
                WidgetMoveDecision.KeepWaiting
            } else {
                val absDx = abs(dx)
                val absDy = abs(dy)
                if (absDy > 0f && absDy >= absDx * verticalDominanceRatio) {
                    val direction = if (dy < 0f) WidgetSwipeDirection.UP else WidgetSwipeDirection.DOWN
                    val enabled = if (direction == WidgetSwipeDirection.UP) swipeUpEnabled else swipeDownEnabled
                    if (enabled && !canWidgetScroll(direction)) {
                        mode = WidgetTouchMode.VERTICAL_SWIPE
                        swipeDirection = direction
                        if (absDy >= swipeThresholdPx) {
                            swipeFired = true
                            WidgetMoveDecision.InterceptAndFireSwipe(direction)
                        } else {
                            WidgetMoveDecision.InterceptSwipe
                        }
                    } else {
                        mode = WidgetTouchMode.DEFERRED_TO_WIDGET
                        WidgetMoveDecision.CancelLongPressAndDefer
                    }
                } else {
                    mode = WidgetTouchMode.DEFERRED_TO_WIDGET
                    WidgetMoveDecision.CancelLongPressAndDefer
                }
            }
        }
        WidgetTouchMode.VERTICAL_SWIPE -> {
            if (!swipeFired) {
                val dx = x - downX
                val dy = y - downY
                val absDx = abs(dx)
                val absDy = abs(dy)
                val expected = swipeDirection
                if (expected != null && absDy >= swipeThresholdPx && absDy >= absDx * verticalDominanceRatio) {
                    val currentDir = if (dy < 0f) WidgetSwipeDirection.UP else WidgetSwipeDirection.DOWN
                    val enabled = if (currentDir == WidgetSwipeDirection.UP) swipeUpEnabled else swipeDownEnabled
                    if (enabled && currentDir == expected) {
                        swipeFired = true
                        return WidgetMoveDecision.FireSwipe(currentDir)
                    }
                }
            }
            WidgetMoveDecision.ContinueSwipe
        }
        WidgetTouchMode.LONG_PRESSED -> {
            val dx = x - longPressX
            val dy = y - longPressY
            if (hypot(dx, dy) >= touchSlopPx) {
                mode = WidgetTouchMode.DRAGGING_WIDGET
                WidgetMoveDecision.StartWidgetDrag
            } else {
                WidgetMoveDecision.HoldLongPress
            }
        }
        WidgetTouchMode.DRAGGING_WIDGET -> WidgetMoveDecision.MoveWidgetDrag
        WidgetTouchMode.IDLE, WidgetTouchMode.DEFERRED_TO_WIDGET -> WidgetMoveDecision.Ignore
    }

    fun onUp(
        x: Float,
        y: Float,
        velocityYPxPerSec: Float,
        swipeUpEnabled: Boolean,
        swipeDownEnabled: Boolean,
    ): WidgetUpDecision {
        val previous = mode
        val wasFired = swipeFired
        val expectedDir = swipeDirection
        reset()
        return when (previous) {
            WidgetTouchMode.VERTICAL_SWIPE -> {
                if (!wasFired && expectedDir != null) {
                    val dx = x - downX
                    val dy = y - downY
                    val absDx = abs(dx)
                    val absDy = abs(dy)
                    val matchesDir = (expectedDir == WidgetSwipeDirection.UP && dy < 0f) ||
                        (expectedDir == WidgetSwipeDirection.DOWN && dy > 0f)
                    val enabled = if (expectedDir == WidgetSwipeDirection.UP) swipeUpEnabled else swipeDownEnabled
                    val speedAlongDir = if (expectedDir == WidgetSwipeDirection.UP) -velocityYPxPerSec else velocityYPxPerSec
                    val qualifies = absDy >= swipeThresholdPx ||
                        (absDy >= minFlingDistancePx && speedAlongDir >= minFlingVelocityPxPerSec)
                    if (matchesDir && enabled && absDy >= absDx * verticalDominanceRatio && qualifies) {
                        return WidgetUpDecision.FireSwipe(expectedDir)
                    }
                }
                WidgetUpDecision.SwipeEnded
            }
            WidgetTouchMode.LONG_PRESSED -> WidgetUpDecision.SelectForResize
            WidgetTouchMode.DRAGGING_WIDGET -> WidgetUpDecision.DropWidget
            WidgetTouchMode.IDLE, WidgetTouchMode.PENDING, WidgetTouchMode.DEFERRED_TO_WIDGET -> WidgetUpDecision.None
        }
    }

    fun onCancel(): WidgetCancelDecision {
        val previous = mode
        reset()
        return if (previous == WidgetTouchMode.LONG_PRESSED || previous == WidgetTouchMode.DRAGGING_WIDGET) {
            WidgetCancelDecision.CANCEL_WIDGET_DRAG
        } else {
            WidgetCancelDecision.NONE
        }
    }

    companion object {
        const val DEFAULT_VERTICAL_DOMINANCE = 1.25f
    }
}
