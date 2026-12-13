package org.openminimal.launcher.widget

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Date verbosity shown on the top line of At a Glance. */
enum class AtAGlanceDateFormat(val skeleton: String) {
    /** Pixel Launcher default: weekday, day and abbreviated month, e.g. "Sun, 6 Dec". */
    DEFAULT(AtAGlanceFormat.DATE_SKELETON),

    /** Compact date without weekday, e.g. "6 Dec". */
    SHORT(AtAGlanceFormat.DATE_SKELETON_SHORT),

    /** Full weekday and month name, e.g. "Sunday, 6 December". */
    LONG(AtAGlanceFormat.DATE_SKELETON_LONG),
}

/**
 * User preferences for the built-in At a Glance widget.
 *
 * Defaults match the original Pixel-style behavior: abbreviated date, upcoming alarm within 12 hours,
 * charging or low battery, calendar events strictly opt-in, and tapping the date opens the calendar app.
 */
data class AtAGlanceSettings(
    val dateFormat: AtAGlanceDateFormat = AtAGlanceDateFormat.DEFAULT,
    val showAlarm: Boolean = true,
    /** Opt-in: queries local calendar instances only when enabled and `READ_CALENDAR` is granted. */
    val showCalendarEvents: Boolean = false,
    val showBattery: Boolean = true,
    val tapOpensCalendar: Boolean = true,
    /** A compact now-playing line while media plays. Needs notification access, like the dots. */
    val showMedia: Boolean = true,
)

/** Battery facts the glance line may show. */
data class BatteryInfo(val percent: Int, val charging: Boolean) {
    val shouldShow: Boolean get() = if (charging) percent < 100 else percent <= LOW_PERCENT

    companion object {
        const val LOW_PERCENT = 15

        /** Level and scale as reported by the battery broadcast; null when the level is unknown. */
        fun from(level: Int, scale: Int, charging: Boolean): BatteryInfo? {
            if (level < 0 || scale <= 0) return null
            return BatteryInfo((level * 100 / scale).coerceIn(0, 100), charging)
        }
    }
}

/** A local calendar instance candidate for the At a Glance sub-line. */
data class CalendarEventInfo(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    /** Calendar provider event id, so the Vertical clock can open this very event. Null when unknown. */
    val eventId: Long? = null,
)

/** Formatted upcoming or in-progress calendar event for At a Glance. */
data class AtAGlanceEvent(
    val title: String,
    val timeText: String,
    val inProgress: Boolean = false,
    val eventId: Long? = null,
    val startMillis: Long = 0L,
    val endMillis: Long = 0L,
)

/** What the At a Glance widget shows. Everything is formatted already, so drawing is trivial. */
data class AtAGlanceInfo(
    val dateText: String,
    val event: AtAGlanceEvent? = null,
    val alarmText: String? = null,
    val battery: BatteryInfo? = null,
)

/**
 * Pure formatting and "what to show" decisions for the glance line. Skeleton to pattern conversion
 * needs the platform (`DateFormat.getBestDateTimePattern`), so it is injected and the rest stays JVM-testable.
 */
object AtAGlanceFormat {
    internal const val ALARM_LOOKAHEAD_MILLIS = 12 * 60 * 60 * 1000L
    internal const val EVENT_LOOKAHEAD_MILLIS = 3 * 60 * 60 * 1000L

    /** Weekday, day and abbreviated month in the order the locale uses, e.g. "Sat, 6 Dec" or "6 Ara Cmt". */
    const val DATE_SKELETON = "EEEdMMM"

    /** Compact day and abbreviated month without weekday, e.g. "6 Dec" or "6 Ara". */
    const val DATE_SKELETON_SHORT = "dMMM"

    /** Full weekday, day and month name, e.g. "Saturday, 6 December" or "6 Aralık Cumartesi". */
    const val DATE_SKELETON_LONG = "EEEEdMMMM"

    /** Weekday and time for the next alarm, honouring 12/24 hour preference through the skeleton. */
    const val ALARM_SKELETON_24 = "EEEHm"
    const val ALARM_SKELETON_12 = "EEEhm"

    /** Time of day for an upcoming calendar event, honouring 12/24 hour preference. */
    const val EVENT_TIME_SKELETON_24 = "Hm"
    const val EVENT_TIME_SKELETON_12 = "hm"

    fun format(
        millis: Long,
        locale: Locale,
        zone: TimeZone,
        skeleton: String,
        patternFor: (Locale, String) -> String,
    ): String {
        val formatter = java.text.SimpleDateFormat(patternFor(locale, skeleton), locale)
        formatter.timeZone = zone
        return formatter.format(java.util.Date(millis))
    }

    /**
     * Picks the single calendar event At a Glance should highlight at [now]: either currently in progress
     * or starting within [EVENT_LOOKAHEAD_MILLIS]. All-day, ended and untitled events are ignored.
     */
    fun nextEvent(now: Long, events: List<CalendarEventInfo>): CalendarEventInfo? = events
        .asSequence()
        .filter { !it.allDay && it.title.isNotBlank() && it.endMillis > now && it.startMillis - now <= EVENT_LOOKAHEAD_MILLIS }
        .sortedWith(compareBy<CalendarEventInfo> { it.startMillis }.thenBy { it.endMillis })
        .firstOrNull()

    /**
     * Milliseconds from [now] until the glance line could next change on its own (midnight rollover,
     * alarm entering/leaving its 12-hour window, or a calendar event entering/starting/ending).
     */
    fun millisUntilNextUpdate(
        now: Long,
        nextAlarmMillis: Long?,
        events: List<CalendarEventInfo>,
        settings: AtAGlanceSettings,
        hasCalendarPermission: Boolean,
        zone: TimeZone,
    ): Long {
        var nextBoundary = nextMidnightMillis(now, zone)
        if (settings.showAlarm && nextAlarmMillis != null && nextAlarmMillis > now) {
            val entersWindow = nextAlarmMillis - ALARM_LOOKAHEAD_MILLIS
            val alarmChange = if (entersWindow > now) entersWindow else nextAlarmMillis
            if (alarmChange < nextBoundary) nextBoundary = alarmChange
        }
        if (settings.showCalendarEvents && hasCalendarPermission) {
            for (event in events) {
                if (event.allDay || event.title.isBlank() || event.endMillis <= now) continue
                val entersWindow = event.startMillis - EVENT_LOOKAHEAD_MILLIS
                val candidate = when {
                    entersWindow > now -> entersWindow
                    event.startMillis > now -> event.startMillis
                    else -> event.endMillis
                }
                if (candidate < nextBoundary) nextBoundary = candidate
            }
        }
        return (nextBoundary - now).coerceAtLeast(1L)
    }

    internal fun nextMidnightMillis(now: Long, zone: TimeZone): Long {
        val cal = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    /** The glance info for [now]; [nextAlarmMillis] is null when no alarm is set. */
    fun info(
        now: Long,
        nextAlarmMillis: Long?,
        battery: BatteryInfo?,
        locale: Locale,
        zone: TimeZone,
        is24Hour: Boolean,
        patternFor: (Locale, String) -> String,
        settings: AtAGlanceSettings = AtAGlanceSettings(),
        events: List<CalendarEventInfo> = emptyList(),
        hasCalendarPermission: Boolean = false,
    ): AtAGlanceInfo {
        val chosenEvent = if (settings.showCalendarEvents && hasCalendarPermission) {
            nextEvent(now, events)?.let { ev ->
                val inProgress = ev.startMillis <= now
                val timeSkeleton = if (is24Hour) EVENT_TIME_SKELETON_24 else EVENT_TIME_SKELETON_12
                AtAGlanceEvent(
                    title = ev.title.trim(),
                    timeText = format(ev.startMillis, locale, zone, timeSkeleton, patternFor),
                    inProgress = inProgress,
                    eventId = ev.eventId,
                    startMillis = ev.startMillis,
                    endMillis = ev.endMillis,
                )
            }
        } else {
            null
        }
        val alarmText = if (settings.showAlarm) {
            nextAlarmMillis?.takeIf { it > now && it - now <= ALARM_LOOKAHEAD_MILLIS }?.let {
                format(it, locale, zone, if (is24Hour) ALARM_SKELETON_24 else ALARM_SKELETON_12, patternFor)
            }
        } else {
            null
        }
        val shownBattery = if (settings.showBattery) battery?.takeIf { it.shouldShow } else null
        return AtAGlanceInfo(
            dateText = format(now, locale, zone, settings.dateFormat.skeleton, patternFor),
            event = chosenEvent,
            alarmText = alarmText,
            battery = shownBattery,
        )
    }
}
