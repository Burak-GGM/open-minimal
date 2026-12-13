package org.openminimal.launcher.data

/** 12/24 hour clock, or whatever the system is set to. */
enum class ClockFormat { SYSTEM, H12, H24 }

/** Text size of the vertical home clock. */
enum class ClockSize(val timeSp: Float, val dateSp: Float) {
    SMALL(40f, 14f),
    MEDIUM(56f, 16f),
    LARGE(76f, 18f),
}

/**
 * The clock header at the top of the Vertical List home. It only exists in the vertical layout: the
 * Classic grid has no clock, there it stays a widget.
 */
data class VerticalClockSettings(
    /** Shown by default because Niagara-style homes lead with the time and date. */
    val visible: Boolean = true,
    val format: ClockFormat = ClockFormat.SYSTEM,
    val showDate: Boolean = true,
    val showSeconds: Boolean = false,
    val size: ClockSize = ClockSize.MEDIUM,
    /** Offers a small chevron that folds the clock into one line of date. Off keeps the header fixed. */
    val collapsible: Boolean = false,
    /** Whether the header is currently folded. Only honoured while [collapsible] is on. */
    val collapsed: Boolean = false,
    /**
     * Niagara-style glance lines under the date. They reuse At a Glance's offline sources and defaults:
     * the next alarm and the charging / low battery line are on, while calendar events stay opt-in
     * (they need READ_CALENDAR).
     */
    val showEvent: Boolean = false,
    val showAlarm: Boolean = true,
    val showBattery: Boolean = true,
) {
    /** Folded only when the user can unfold it again, so turning [collapsible] off never strands a hidden clock. */
    val effectivelyCollapsed: Boolean get() = collapsible && collapsed
}

/** Pure clock text decisions, kept free of Android so they are unit-tested on the JVM. */
object ClockPatterns {
    /** Whether a 24 hour clock is wanted given the user's [format] and the system's own preference. */
    fun use24Hour(format: ClockFormat, system24Hour: Boolean): Boolean = when (format) {
        ClockFormat.SYSTEM -> system24Hour
        ClockFormat.H12 -> false
        ClockFormat.H24 -> true
    }

    /**
     * `SimpleDateFormat` pattern for the time. The 12 hour form drops the am/pm marker on purpose: a big
     * "9:41" reads cleaner and [amPmMarker] is drawn small next to it instead.
     */
    fun timePattern(use24Hour: Boolean, showSeconds: Boolean): String {
        val hours = if (use24Hour) "HH" else "h"
        return if (showSeconds) "$hours:mm:ss" else "$hours:mm"
    }

    /** Whether the small am/pm marker belongs next to the time. */
    fun amPmMarker(use24Hour: Boolean): Boolean = !use24Hour

    /** Milliseconds until the visible text next changes, so the clock wakes once per change and not per frame. */
    fun millisUntilNextChange(nowMillis: Long, showSeconds: Boolean): Long {
        val period = if (showSeconds) 1_000L else 60_000L
        val remainder = Math.floorMod(nowMillis, period)
        // Landing exactly on the boundary still waits a full period so a tick never fires twice.
        return period - remainder
    }
}
