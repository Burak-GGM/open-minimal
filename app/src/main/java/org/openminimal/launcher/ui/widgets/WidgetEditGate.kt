package org.openminimal.launcher.ui.widgets

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Launcher3's resize mode rule: while a widget is selected for editing, the first touch anywhere else only
 * leaves the mode. Nothing underneath launches, opens or starts a drag.
 */
internal object WidgetEditGate {
    /** A press that stays within [slopPx] of where it started and lifts is the tap that exits; a drag only absorbs. */
    fun exitsOnRelease(travelPx: Float, slopPx: Float, cancelled: Boolean = false): Boolean =
        !cancelled && travelPx <= slopPx

    /** True when a press is swallowed: [editing] is on, so this press must not reach the surface below. */
    fun swallows(editing: Boolean): Boolean = editing
}

/**
 * Applied to a surface that has its own taps and drags (Dock, SearchPill, app rows, hosted widgets): while
 * [controller] is editing, presses on it are consumed before its children see them (Initial pass), and a
 * clean tap clears the selection. Outside editing it does nothing and consumes nothing.
 */
internal fun Modifier.exitWidgetEditOnTap(controller: WidgetController): Modifier =
    pointerInput(controller) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!WidgetEditGate.swallows(controller.editing)) return@awaitEachGesture
            down.consume()
            var travel = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val cancelled = change.isConsumed
                change.consume()
                travel = maxOf(travel, (change.position - down.position).getDistance())
                if (event.changes.size > 1) travel = Float.MAX_VALUE
                if (!change.pressed) {
                    if (WidgetEditGate.exitsOnRelease(travel, viewConfiguration.touchSlop, cancelled)) {
                        controller.clearSelection()
                    }
                    break
                }
            }
        }
    }
