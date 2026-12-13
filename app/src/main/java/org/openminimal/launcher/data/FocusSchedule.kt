package org.openminimal.launcher.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A recurring Focus window (UX-SPEC M3 §10): on the chosen [days] Focus applies from [startMinutes] to
 * [endMinutes] (minutes after local midnight). An end before the start crosses midnight, so "Fri 22:00–07:00"
 * runs into Saturday morning; the window belongs to the day it starts on.
 *
 * Everything here is a pure function of the instant and the zone, so the launcher needs no exact alarm and
 * no persisted "active" flag: it just asks again on resume, at the next [nextBoundary] and when the clock changes.
 * Wall-clock times are resolved with `java.time` zone rules, so a window over a DST change is an hour shorter
 * or longer instead of drifting, and a time inside a spring-forward gap means the moment the clock jumps.
 */
data class FocusSchedule(
    val enabled: Boolean = true,
    val days: Set<DayOfWeek> = WEEKDAYS,
    val startMinutes: Int = 9 * 60,
    val endMinutes: Int = 17 * 60,
) {
    /** A window needs a day and a non-empty span; start == end would mean "all day", which Focus's manual switch covers. */
    val isValid: Boolean
        get() = days.isNotEmpty() && startMinutes in 0 until MINUTES_PER_DAY &&
            endMinutes in 0 until MINUTES_PER_DAY && startMinutes != endMinutes

    val crossesMidnight: Boolean get() = endMinutes < startMinutes

    /** The end of the window that contains [now], or null when [now] is outside this schedule (or it is off). */
    fun activeEnd(now: Long, zone: ZoneId): Long? {
        if (!enabled || !isValid) return null
        val today = dateOf(now, zone)
        // A window is at most a day long (25 h over a DST change), so only yesterday's and today's can contain now.
        return (-1L..0L).firstNotNullOfOrNull { offset ->
            window(today.plusDays(offset), zone)?.takeIf { now >= it.first && now < it.second }?.second
        }
    }

    /** The next instant after [now] where this schedule starts or ends a window; null when it never will. */
    fun nextBoundary(now: Long, zone: ZoneId): Long? {
        if (!enabled || !isValid) return null
        val today = dateOf(now, zone)
        // Seven days ahead covers every weekday pattern, one back catches a window still running from yesterday.
        return (-1L..7L).asSequence()
            .mapNotNull { window(today.plusDays(it), zone) }
            .flatMap { sequenceOf(it.first, it.second) }
            .filter { it > now }
            .minOrNull()
    }

    /** The [start, end) instants of the window that begins on [date], or null when that weekday is not selected. */
    private fun window(date: LocalDate, zone: ZoneId): Pair<Long, Long>? {
        if (date.dayOfWeek !in days) return null
        val start = instantOf(date, startMinutes, zone)
        val end = instantOf(if (crossesMidnight) date.plusDays(1) else date, endMinutes, zone)
        // A window that sits entirely inside a spring-forward gap has no length left.
        return if (end > start) start to end else null
    }

    /** A wall-clock time inside a spring-forward gap does not exist; it maps to the moment the clock jumps. */
    private fun instantOf(date: LocalDate, minutes: Int, zone: ZoneId): Long {
        val local = date.atTime(minutes / 60, minutes % 60)
        val gap = zone.rules.getTransition(local)?.takeIf { it.isGap }
        return (gap?.instant ?: local.atZone(zone).toInstant()).toEpochMilli()
    }

    fun normalized() = copy(
        startMinutes = startMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
        endMinutes = endMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
    )

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        /** Few schedules are ever useful; the cap keeps the page and the boundary scan small. */
        const val MAX = 8
        val WEEKDAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )

        /** Names a day set for the summary line; anything else is listed day by day. */
        fun preset(days: Set<DayOfWeek>): FocusDaysPreset = when (days) {
            DayOfWeek.entries.toSet() -> FocusDaysPreset.EVERY_DAY
            WEEKDAYS -> FocusDaysPreset.WEEKDAYS
            setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> FocusDaysPreset.WEEKENDS
            else -> FocusDaysPreset.CUSTOM
        }

        private fun dateOf(now: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

        /** Monday is bit 0, Sunday bit 6, so the stored form does not depend on the locale. */
        fun daysToMask(days: Set<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

        fun daysFromMask(mask: Int): Set<DayOfWeek> =
            DayOfWeek.entries.filterTo(LinkedHashSet()) { mask and (1 shl (it.value - 1)) != 0 }
    }
}

/** How [FocusSchedule.preset] names a set of days. */
enum class FocusDaysPreset { EVERY_DAY, WEEKDAYS, WEEKENDS, CUSTOM }
