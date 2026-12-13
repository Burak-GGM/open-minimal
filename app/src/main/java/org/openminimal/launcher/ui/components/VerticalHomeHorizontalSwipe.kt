package org.openminimal.launcher.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Physical screen direction of a horizontal swipe on Vertical List home. */
enum class HorizontalSwipeDirection { LEFT, RIGHT }

/**
 * Pure state machine deciding whether a touch gesture on Vertical List home is a deliberate
 * horizontal swipe that belongs to no child and no system edge.
 *
 * Arbitration guarantees:
 * - Touches starting inside the system Back edge guard (`[0, leftGuardPx)` or `(width - rightGuardPx, width]`)
 *   or over the A–Z scrubber band are rejected on touch-down.
 * - Any descendant move consumption (`RowSwipeToMenu`, `LetterScrubber`, `VerticalFavoriteDrag`, widgets)
 *   or descendant scroll (`LazyColumn`, horizontal widget) blocks the gesture immediately.
 * - Once touch slop is crossed vertically or diagonally, the gesture stays blocked so scrolling to the
 *   list end and drifting sideways never fires a horizontal swipe.
 */
class HorizontalSwipeTracker(
    private val thresholdPx: Float,
    private val touchSlopPx: Float,
    private val leftGuardPx: Float,
    private val rightGuardPx: Float,
) {
    private val effectiveThresholdPx: Float = maxOf(thresholdPx, touchSlopPx + 1f)
    private var blocked = false
    private var horizontalLocked = false
    private var fired = false

    val isHorizontalLocked: Boolean get() = horizontalLocked

    fun reset(downX: Float, containerWidthPx: Float) {
        fired = false
        horizontalLocked = false
        blocked = containerWidthPx <= leftGuardPx + rightGuardPx ||
            downX < leftGuardPx ||
            downX > containerWidthPx - rightGuardPx
    }

    /** A descendant scrollable moved content in either axis. */
    fun onNestedScroll(consumedX: Float, consumedY: Float) {
        if (consumedX != 0f || consumedY != 0f) blocked = true
    }

    /**
     * Feeds cumulative displacement from touch-down and whether a child already consumed this move.
     * Returns [HorizontalSwipeDirection.LEFT] or [HorizontalSwipeDirection.RIGHT] at most once per gesture.
     */
    fun onMove(totalDx: Float, totalDy: Float, consumed: Boolean): HorizontalSwipeDirection? {
        if (consumed) blocked = true
        if (fired || blocked) return null
        val absX = abs(totalDx)
        val absY = abs(totalDy)
        if (!horizontalLocked) {
            if (absX <= touchSlopPx && absY <= touchSlopPx) return null
            if (absX > HORIZONTAL_DOMINANCE_RATIO * absY) {
                horizontalLocked = true
            } else {
                blocked = true
                return null
            }
        }
        if (absX <= HORIZONTAL_DOMINANCE_RATIO * absY) return null
        return when {
            totalDx <= -effectiveThresholdPx -> {
                fired = true
                HorizontalSwipeDirection.LEFT
            }
            totalDx >= effectiveThresholdPx -> {
                fired = true
                HorizontalSwipeDirection.RIGHT
            }
            else -> null
        }
    }

    companion object {
        /** Required `|dx| / |dy|` dominance so vertical scrolls never misfire as horizontal swipes. */
        const val HORIZONTAL_DOMINANCE_RATIO = 2.0f

        /** Physical edge inset kept clear of Android's system Back gesture on both screen edges. */
        const val EDGE_BACK_GUARD_DP = 32f

        /** Physical width of the A–Z scrubber edge strip so edge scrubs never trigger horizontal swipes. */
        const val SCRUBBER_GUARD_DP = 48f

        /** Deliberate horizontal travel (above `RowSwipeToMenu`'s 40 dp trigger) before firing. */
        const val DEFAULT_THRESHOLD_DP = 72f

        /** Computes the physical `(leftGuardPx, rightGuardPx)` margins for the current scrubber side. */
        fun guardZonesPx(
            edgeGuardPx: Float,
            scrubberGuardPx: Float,
            scrubberOnLeft: Boolean,
        ): Pair<Float, Float> {
            val left = if (scrubberOnLeft) maxOf(edgeGuardPx, scrubberGuardPx) else edgeGuardPx
            val right = if (!scrubberOnLeft) maxOf(edgeGuardPx, scrubberGuardPx) else edgeGuardPx
            return left to right
        }
    }
}

/**
 * Observes horizontal swipes on Vertical List home without adding `systemGestureExclusion` and without
 * competing with the A–Z scrubber edge, `RowSwipeToMenu`, vertical scrolling, or system Back gestures.
 */
@Composable
internal fun Modifier.onVerticalHomeHorizontalSwipes(
    enabled: Boolean,
    scrubberOnLeft: Boolean,
    onSwipeLeft: (() -> Unit)?,
    onSwipeRight: (() -> Unit)?,
    thresholdDp: Dp = HorizontalSwipeTracker.DEFAULT_THRESHOLD_DP.dp,
): Modifier {
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalLauncherHaptics.current
    val thresholdPx = with(density) { thresholdDp.toPx() }
    val edgeGuardPx = with(density) { HorizontalSwipeTracker.EDGE_BACK_GUARD_DP.dp.toPx() }
    val scrubberGuardPx = with(density) { HorizontalSwipeTracker.SCRUBBER_GUARD_DP.dp.toPx() }
    val touchSlopPx = viewConfiguration.touchSlop
    val (leftGuardPx, rightGuardPx) = remember(edgeGuardPx, scrubberGuardPx, scrubberOnLeft) {
        HorizontalSwipeTracker.guardZonesPx(edgeGuardPx, scrubberGuardPx, scrubberOnLeft)
    }
    val tracker = remember(thresholdPx, touchSlopPx, leftGuardPx, rightGuardPx) {
        HorizontalSwipeTracker(thresholdPx, touchSlopPx, leftGuardPx, rightGuardPx)
    }
    val currentLeft by rememberUpdatedState(onSwipeLeft)
    val currentRight by rememberUpdatedState(onSwipeRight)
    val connection = remember(tracker) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) tracker.onNestedScroll(consumed.x, consumed.y)
                return Offset.Zero
            }
        }
    }
    val active = enabled && (onSwipeLeft != null || onSwipeRight != null)
    return nestedScroll(connection).pointerInput(tracker, active, viewConfiguration, haptics) {
        if (!active) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            tracker.reset(down.position.x, size.width.toFloat())
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.changes.size > 1) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!tracker.isHorizontalLocked &&
                    change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                ) {
                    break
                }
                val offset = change.position - down.position
                val moved = change.position != change.previousPosition
                when (tracker.onMove(offset.x, offset.y, change.isConsumed && moved)) {
                    HorizontalSwipeDirection.LEFT -> {
                        val action = currentLeft
                        if (action != null) {
                            haptics.perform(LauncherHaptic.SWIPE_MENU_OPEN)
                            action()
                        }
                        break
                    }
                    HorizontalSwipeDirection.RIGHT -> {
                        val action = currentRight
                        if (action != null) {
                            haptics.perform(LauncherHaptic.SWIPE_MENU_OPEN)
                            action()
                        }
                        break
                    }
                    null -> Unit
                }
            }
        }
    }
}
