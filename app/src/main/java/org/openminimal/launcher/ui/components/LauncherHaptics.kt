package org.openminimal.launcher.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Named tactile events across the launcher.
 *
 * Every haptic call routes through [LauncherHaptics] so the global Settings -> Gestures switch,
 * per-event rate limiting, and API-level fallbacks stay consistent in one place. All events go
 * through Compose's [androidx.compose.ui.hapticfeedback.HapticFeedback] (`View.performHapticFeedback`),
 * which honours Android's system touch-feedback setting and never touches raw `Vibrator` APIs.
 */
enum class LauncherHaptic {
    /** Long-pressing an icon, folder, widget, page indicator, or empty home space. */
    LONG_PRESS_LIFT,

    /** Completing a valid drop, reorder, or removal on Classic Grid, Dock, Vertical, or Widgets. */
    DROP_CONFIRM,

    /** Opening a Classic folder or expanding a Vertical folder. */
    FOLDER_OPEN,

    /** Closing a Classic folder or collapsing a Vertical folder. */
    FOLDER_CLOSE,

    /** Creating a new folder or merging an app into an existing folder on drop. */
    FOLDER_CREATE,

    /** Snapping to an adjacent page on drag edge-dwell or reordering pages. */
    PAGE_SNAP,

    /** Crossing to a new letter or anchor on the A-Z scrubber (paired with [TickLimiter]). */
    SCRUBBER_TICK,

    /** Crossing the swipe-to-menu trigger on a Vertical row or the drawer pull commit threshold. */
    SWIPE_MENU_OPEN,

    /** Snapping a widget by one cell step during resize. */
    WIDGET_RESIZE_STEP,

    /** Turning a switch on or picking a new option in Settings or customize sheets. */
    TOGGLE_ON,

    /** Turning a switch off in Settings or customize sheets. */
    TOGGLE_OFF,

    /** Invalid or rejected drop (full page shake, dropped outside a valid target). */
    INVALID_DROP,

    /** Subtle tick while dragging across a new target, slot, or folder-intent hover. */
    DRAG_STEP,
}

/** Groups of events that share a cooldown so back-to-back triggers cannot buzz, without swallowing distinct outcomes. */
internal enum class HapticRateGroup(val minIntervalMs: Long) {
    LONG_PRESS(80L),
    CONFIRM(80L),
    FOLDER_TOGGLE(60L),
    PAGE_SNAP(120L),
    SCRUBBER(40L),
    SWIPE_ACTIVATE(80L),
    WIDGET_RESIZE(45L),
    TOGGLE(40L),
    REJECT(250L),
    DRAG_STEP(50L),
}

/** Pure mapping from semantic [LauncherHaptic] events to platform [HapticFeedbackType] and cooldown buckets. */
internal object LauncherHapticPolicy {
    fun rateGroup(event: LauncherHaptic): HapticRateGroup = when (event) {
        LauncherHaptic.LONG_PRESS_LIFT -> HapticRateGroup.LONG_PRESS
        LauncherHaptic.DROP_CONFIRM, LauncherHaptic.FOLDER_CREATE -> HapticRateGroup.CONFIRM
        LauncherHaptic.FOLDER_OPEN, LauncherHaptic.FOLDER_CLOSE -> HapticRateGroup.FOLDER_TOGGLE
        LauncherHaptic.PAGE_SNAP -> HapticRateGroup.PAGE_SNAP
        LauncherHaptic.SCRUBBER_TICK -> HapticRateGroup.SCRUBBER
        LauncherHaptic.SWIPE_MENU_OPEN -> HapticRateGroup.SWIPE_ACTIVATE
        LauncherHaptic.WIDGET_RESIZE_STEP -> HapticRateGroup.WIDGET_RESIZE
        LauncherHaptic.TOGGLE_ON, LauncherHaptic.TOGGLE_OFF -> HapticRateGroup.TOGGLE
        LauncherHaptic.INVALID_DROP -> HapticRateGroup.REJECT
        LauncherHaptic.DRAG_STEP -> HapticRateGroup.DRAG_STEP
    }

    fun minIntervalMs(event: LauncherHaptic): Long = rateGroup(event).minIntervalMs

    /**
     * Maps each launcher event to Android 14+ semantic constants when available, falling back cleanly
     * to API 30 (`Confirm`/`Reject`/`GestureEnd`) and API 29 (`ContextClick`/`TextHandleMove`/`LongPress`)
     * so older devices do not silently drop feedback.
     */
    fun feedbackType(event: LauncherHaptic, sdkInt: Int = Build.VERSION.SDK_INT): HapticFeedbackType = when (event) {
        LauncherHaptic.LONG_PRESS_LIFT -> HapticFeedbackType.LongPress
        LauncherHaptic.DROP_CONFIRM, LauncherHaptic.FOLDER_CREATE ->
            if (sdkInt >= 30) HapticFeedbackType.Confirm else HapticFeedbackType.ContextClick
        LauncherHaptic.FOLDER_OPEN ->
            if (sdkInt >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.ContextClick
        LauncherHaptic.FOLDER_CLOSE ->
            if (sdkInt >= 30) HapticFeedbackType.GestureEnd else HapticFeedbackType.ContextClick
        LauncherHaptic.PAGE_SNAP ->
            if (sdkInt >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove
        LauncherHaptic.SCRUBBER_TICK ->
            if (sdkInt >= 34) HapticFeedbackType.SegmentFrequentTick else HapticFeedbackType.TextHandleMove
        LauncherHaptic.SWIPE_MENU_OPEN ->
            if (sdkInt >= 34) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.ContextClick
        LauncherHaptic.WIDGET_RESIZE_STEP ->
            if (sdkInt >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove
        LauncherHaptic.TOGGLE_ON ->
            if (sdkInt >= 34) HapticFeedbackType.ToggleOn else HapticFeedbackType.ContextClick
        LauncherHaptic.TOGGLE_OFF ->
            if (sdkInt >= 34) HapticFeedbackType.ToggleOff else HapticFeedbackType.ContextClick
        LauncherHaptic.INVALID_DROP ->
            if (sdkInt >= 30) HapticFeedbackType.Reject else HapticFeedbackType.LongPress
        LauncherHaptic.DRAG_STEP ->
            if (sdkInt >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove
    }
}

/** Allocation-free per-group cooldown gate preventing haptic storms from rapid gesture callbacks. */
internal class HapticRateLimiter {
    private val lastFiredMs = LongArray(HapticRateGroup.entries.size) { Long.MIN_VALUE }

    fun tryAcquire(event: LauncherHaptic, nowMs: Long): Boolean {
        val group = LauncherHapticPolicy.rateGroup(event)
        val index = group.ordinal
        val last = lastFiredMs[index]
        if (last != Long.MIN_VALUE && nowMs - last in 0 until group.minIntervalMs) return false
        lastFiredMs[index] = nowMs
        return true
    }

    fun reset() {
        lastFiredMs.fill(Long.MIN_VALUE)
    }
}

/**
 * Single launcher haptic entry point provided via [LocalLauncherHaptics].
 *
 * Kept stable across recompositions: [enabled] is mutated via `SideEffect` from persisted settings so
 * toggling haptics never invalidates pointer inputs or recomposes the home tree.
 */
@Stable
class LauncherHaptics(
    initialEnabled: Boolean = true,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val nowMs: () -> Long = SystemClock::uptimeMillis,
    private val sink: (HapticFeedbackType) -> Unit,
) {
    @Volatile
    var enabled: Boolean = initialEnabled

    private val limiter = HapticRateLimiter()

    /** Emits [event] if haptics are enabled and not rate-limited; returns true when dispatched. */
    fun perform(event: LauncherHaptic, timeMs: Long = nowMs()): Boolean {
        if (!enabled) return false
        if (!limiter.tryAcquire(event, timeMs)) return false
        sink(LauncherHapticPolicy.feedbackType(event, sdkInt))
        return true
    }

    /** Convenience for boolean switch toggles. */
    fun performToggle(checked: Boolean, timeMs: Long = nowMs()): Boolean =
        perform(if (checked) LauncherHaptic.TOGGLE_ON else LauncherHaptic.TOGGLE_OFF, timeMs)

    companion object {
        val NoOp = LauncherHaptics(initialEnabled = false, sink = {})
    }
}

val LocalLauncherHaptics = staticCompositionLocalOf { LauncherHaptics.NoOp }
