package org.openminimal.launcher.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusScheduleTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val utc = ZoneId.of("UTC")
    private val minute = FocusPolicy.MINUTE_MILLIS
    private fun at(value: String) = Instant.parse(value).toEpochMilli()
    private fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    // 2026-12-07 is a Monday; Rome is on CET (UTC+1) in December.
    private val workdays = FocusSchedule(days = FocusSchedule.WEEKDAYS, startMinutes = hm(9), endMinutes = hm(17))

    @Test fun mondayToFridayDaytimeWindowIsHalfOpen() {
        assertEquals(DayOfWeek.MONDAY, Instant.parse("2026-12-07T12:00:00Z").atZone(rome).dayOfWeek)
        assertNull(workdays.activeEnd(at("2026-12-07T07:59:59.999Z"), rome))
        assertEquals(at("2026-12-07T16:00:00Z"), workdays.activeEnd(at("2026-12-07T08:00:00Z"), rome))
        assertEquals(at("2026-12-07T16:00:00Z"), workdays.activeEnd(at("2026-12-07T15:59:59.999Z"), rome))
        assertNull(workdays.activeEnd(at("2026-12-07T16:00:00Z"), rome))
    }

    @Test fun unselectedDaysStayOff() {
        // Saturday 2026-12-12 noon.
        assertNull(workdays.activeEnd(at("2026-12-12T11:00:00Z"), rome))
    }

    @Test fun windowIsMeasuredInTheGivenZone() {
        // 08:00Z is 09:00 in Rome (inside 9–17) but 08:00 in UTC (outside).
        assertTrue(workdays.activeEnd(at("2026-12-07T08:00:00Z"), rome) != null)
        assertNull(workdays.activeEnd(at("2026-12-07T08:00:00Z"), utc))
    }

    @Test fun overnightWindowRunsIntoTheNextMorning() {
        val fridayNight = FocusSchedule(days = setOf(DayOfWeek.FRIDAY), startMinutes = hm(22), endMinutes = hm(7))
        assertTrue(fridayNight.crossesMidnight)
        // Friday 2026-12-11 21:59 local (20:59Z) off, 22:00 on.
        assertNull(fridayNight.activeEnd(at("2026-12-11T20:59:59.999Z"), rome))
        assertEquals(at("2026-12-12T06:00:00Z"), fridayNight.activeEnd(at("2026-12-11T21:00:00Z"), rome))
        // Still on after midnight, on Saturday 06:59 local; off at 07:00.
        assertEquals(at("2026-12-12T06:00:00Z"), fridayNight.activeEnd(at("2026-12-12T05:59:59.999Z"), rome))
        assertNull(fridayNight.activeEnd(at("2026-12-12T06:00:00Z"), rome))
        // Saturday night is not a selected start day, and Friday morning belongs to Thursday's window.
        assertNull(fridayNight.activeEnd(at("2026-12-12T21:30:00Z"), rome))
        assertNull(fridayNight.activeEnd(at("2026-12-11T04:00:00Z"), rome))
    }

    @Test fun overnightWindowOfThursdayCoversFridayMorning() {
        val thursday = FocusSchedule(days = setOf(DayOfWeek.THURSDAY), startMinutes = hm(23), endMinutes = hm(6))
        assertEquals(at("2026-12-11T05:00:00Z"), thursday.activeEnd(at("2026-12-11T01:00:00Z"), rome))
    }

    @Test fun invalidAndDisabledSchedulesNeverApply() {
        val now = at("2026-12-07T10:00:00Z")
        assertFalse(workdays.copy(startMinutes = hm(9), endMinutes = hm(9)).isValid)
        assertFalse(workdays.copy(days = emptySet()).isValid)
        assertNull(workdays.copy(days = emptySet()).activeEnd(now, rome))
        assertNull(workdays.copy(enabled = false).activeEnd(now, rome))
        assertNull(workdays.copy(enabled = false).nextBoundary(now, rome))
    }

    @Test fun nextBoundaryIsTheEndInsideAndTheNextStartOutside() {
        assertEquals(at("2026-12-07T16:00:00Z"), workdays.nextBoundary(at("2026-12-07T10:00:00Z"), rome))
        assertEquals(at("2026-12-08T08:00:00Z"), workdays.nextBoundary(at("2026-12-07T16:00:00Z"), rome))
        // Friday evening to Monday morning.
        assertEquals(at("2026-12-14T08:00:00Z"), workdays.nextBoundary(at("2026-12-11T16:00:00Z"), rome))
        // A boundary is strictly after now, so a timer armed from it cannot spin.
        assertEquals(at("2026-12-07T16:00:00Z"), workdays.nextBoundary(at("2026-12-07T08:00:00Z"), rome))
    }

    @Test fun nextBoundaryFindsAWindowSevenDaysAway() {
        val mondayOnly = workdays.copy(days = setOf(DayOfWeek.MONDAY))
        // Right after Monday's window, the next start is a week later.
        assertEquals(at("2026-12-14T08:00:00Z"), mondayOnly.nextBoundary(at("2026-12-07T16:00:00Z"), rome))
    }

    @Test fun nextBoundaryOfAnOvernightWindowSeesYesterdaysEnd() {
        val fridayNight = FocusSchedule(days = setOf(DayOfWeek.FRIDAY), startMinutes = hm(22), endMinutes = hm(7))
        assertEquals(at("2026-12-12T06:00:00Z"), fridayNight.nextBoundary(at("2026-12-12T01:00:00Z"), rome))
        assertEquals(at("2026-12-18T21:00:00Z"), fridayNight.nextBoundary(at("2026-12-12T06:00:00Z"), rome))
    }

    @Test fun springForwardMakesAnOvernightWindowAnHourShorter() {
        // Saturday 2026-03-28 22:00 CET (21:00Z) to Sunday 07:00 CEST (05:00Z): eight real hours.
        val night = FocusSchedule(days = setOf(DayOfWeek.SATURDAY), startMinutes = hm(22), endMinutes = hm(7))
        assertEquals(at("2026-03-29T05:00:00Z"), night.activeEnd(at("2026-03-28T21:00:00Z"), rome))
        assertEquals(at("2026-03-29T05:00:00Z"), night.activeEnd(at("2026-03-29T01:30:00Z"), rome))
        assertEquals(at("2026-03-29T05:00:00Z"), night.activeEnd(at("2026-03-29T04:59:59.999Z"), rome))
        assertNull(night.activeEnd(at("2026-03-29T05:00:00Z"), rome))
        assertEquals(8 * 60 * minute, at("2026-03-29T05:00:00Z") - at("2026-03-28T21:00:00Z"))
    }

    @Test fun fallBackMakesAnOvernightWindowAnHourLonger() {
        // Saturday 2026-10-24 22:00 CEST (20:00Z) to Sunday 07:00 CET (06:00Z): ten real hours.
        val night = FocusSchedule(days = setOf(DayOfWeek.SATURDAY), startMinutes = hm(22), endMinutes = hm(7))
        assertNull(night.activeEnd(at("2026-10-24T19:59:59.999Z"), rome))
        assertEquals(at("2026-10-25T06:00:00Z"), night.activeEnd(at("2026-10-24T20:00:00Z"), rome))
        // Both passes through 02:30 local (00:30Z and 01:30Z) are inside.
        assertEquals(at("2026-10-25T06:00:00Z"), night.activeEnd(at("2026-10-25T00:30:00Z"), rome))
        assertEquals(at("2026-10-25T06:00:00Z"), night.activeEnd(at("2026-10-25T01:30:00Z"), rome))
        assertEquals(at("2026-10-25T06:00:00Z"), night.activeEnd(at("2026-10-25T05:59:59.999Z"), rome))
        assertNull(night.activeEnd(at("2026-10-25T06:00:00Z"), rome))
    }

    @Test fun aStartInsideTheSpringGapBeginsWhenTheClockJumps() {
        // 02:30 does not exist on 2026-03-29 in Rome; the clock jumps 02:00 -> 03:00 at 01:00Z.
        val sunday = FocusSchedule(days = setOf(DayOfWeek.SUNDAY), startMinutes = hm(2, 30), endMinutes = hm(4))
        assertNull(sunday.activeEnd(at("2026-03-29T00:59:59.999Z"), rome))
        assertEquals(at("2026-03-29T02:00:00Z"), sunday.activeEnd(at("2026-03-29T01:00:00Z"), rome))
        assertEquals(at("2026-03-29T01:00:00Z"), sunday.nextBoundary(at("2026-03-29T00:00:00Z"), rome))
    }

    @Test fun aWindowWhollyInsideTheGapIsEmpty() {
        val gap = FocusSchedule(days = setOf(DayOfWeek.SUNDAY), startMinutes = hm(2, 15), endMinutes = hm(2, 45))
        assertNull(gap.activeEnd(at("2026-03-29T01:00:00Z"), rome))
        assertNull(gap.nextBoundary(at("2026-03-29T00:00:00Z"), rome)?.takeIf { it < at("2026-03-30T00:00:00Z") })
    }

    @Test fun maskKeepsMondayFirstAndRoundTrips() {
        assertEquals(0b0011111, FocusSchedule.daysToMask(FocusSchedule.WEEKDAYS))
        assertEquals(0b1000000, FocusSchedule.daysToMask(setOf(DayOfWeek.SUNDAY)))
        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), FocusSchedule.daysFromMask(0b1100000))
        assertTrue(FocusSchedule.daysFromMask(0).isEmpty())
    }

    // region FocusSettings with schedules

    private fun focus(vararg schedules: FocusSchedule, active: Boolean = false, until: Long? = null, skip: Long? = null) =
        FocusSettings(active = active, untilEpochMillis = until, schedules = schedules.toList(), scheduleSkippedUntil = skip)

    @Test fun focusIsActiveInsideAScheduleWithoutTheManualSwitch() {
        val settings = focus(workdays)
        assertFalse(settings.isActive(at("2026-12-07T07:00:00Z"), rome))
        assertTrue(settings.isActive(at("2026-12-07T10:00:00Z"), rome))
        assertFalse(settings.manualActive(at("2026-12-07T10:00:00Z")))
        assertFalse(settings.isActive(at("2026-12-07T16:00:00Z"), rome))
    }

    @Test fun manualSessionAndScheduleCombine() {
        val outside = at("2026-12-07T18:00:00Z")
        assertTrue(focus(workdays, active = true).isActive(outside, rome))
        assertFalse(focus(workdays, active = true, until = outside).isActive(outside, rome))
    }

    @Test fun turningFocusOffInsideAWindowSkipsOnlyThatWindow() {
        val settings = focus(workdays)
        val now = at("2026-12-07T10:00:00Z")
        val off = settings.toggled(now, rome)
        assertFalse(off.active)
        assertEquals(at("2026-12-07T16:00:00Z"), off.scheduleSkippedUntil)
        assertFalse(off.isActive(now, rome))
        assertFalse(off.isActive(at("2026-12-07T15:59:59Z"), rome))
        // The skip ends with the window: it is cleared, and tomorrow's window runs normally.
        val after = at("2026-12-07T16:00:00Z")
        val cleared = off.expired(after)
        assertNull(cleared.scheduleSkippedUntil)
        assertTrue(cleared.isActive(at("2026-12-08T09:00:00Z"), rome))
        // Even without the cleanup, the stale skip does not hide tomorrow's window.
        assertTrue(off.isActive(at("2026-12-08T09:00:00Z"), rome))
    }

    @Test fun turningFocusOffAlsoEndsTheManualSessionInsideAWindow() {
        val now = at("2026-12-07T10:00:00Z")
        val off = focus(workdays, active = true).toggled(now, rome)
        assertFalse(off.active)
        assertFalse(off.isActive(now, rome))
    }

    @Test fun turningFocusOnInsideASkippedWindowStartsAManualSession() {
        val skipped = focus(workdays, skip = at("2026-12-07T16:00:00Z"))
        val now = at("2026-12-07T10:00:00Z")
        val on = skipped.toggled(now, rome)
        assertTrue(on.active)
        assertNull(on.scheduleSkippedUntil)
        assertTrue(on.isActive(now, rome))
    }

    @Test fun turningFocusOffOutsideAnyWindowSetsNoSkip() {
        val now = at("2026-12-07T18:00:00Z")
        val off = focus(workdays, active = true).toggled(now, rome)
        assertFalse(off.active)
        assertNull(off.scheduleSkippedUntil)
    }

    @Test fun expiryDoesNotTouchSchedules() {
        val settings = focus(workdays, active = true, until = at("2026-12-07T10:00:00Z"))
        val expired = settings.expired(at("2026-12-07T10:00:00Z"))
        assertFalse(expired.active)
        assertEquals(settings.schedules, expired.schedules)
    }

    @Test fun nextBoundaryCoversManualEndAndScheduleEdges() {
        val now = at("2026-12-07T07:00:00Z")
        // Schedule starts in an hour.
        assertEquals(60 * minute, focus(workdays).millisUntilNextBoundary(now, rome))
        // A manual end sooner than the schedule wins.
        assertEquals(10 * minute, focus(workdays, active = true, until = now + 10 * minute).millisUntilNextBoundary(now, rome))
        // An inactive manual end is not a boundary.
        assertEquals(60 * minute, focus(workdays, until = now + 10 * minute).millisUntilNextBoundary(now, rome))
        assertNull(FocusSettings().millisUntilNextBoundary(now, rome))
        assertNull(focus(workdays.copy(enabled = false)).millisUntilNextBoundary(now, rome))
    }

    @Test fun nextBoundaryPicksTheEarliestOfSeveralSchedules() {
        val evening = FocusSchedule(days = FocusSchedule.WEEKDAYS, startMinutes = hm(20), endMinutes = hm(22))
        val now = at("2026-12-07T16:00:00Z")
        assertEquals(at("2026-12-07T19:00:00Z") - now, focus(workdays, evening).millisUntilNextBoundary(now, rome))
    }

    @Test fun nextBoundaryIncludesSkipExpiryAfterATimeZoneChange() {
        val now = at("2026-12-07T15:00:00Z")
        val skip = now + 30 * minute
        val settings = focus(workdays, skip = skip)
        val newZone = ZoneId.of("Europe/London")

        assertEquals(30 * minute, settings.millisUntilNextBoundary(now, newZone))
        assertFalse(settings.isActive(now, newZone))
        assertTrue(settings.isActive(skip, newZone))
    }

    @Test fun overlappingWindowsKeepFocusUntilTheLastEnds() {
        val late = workdays.copy(startMinutes = hm(12), endMinutes = hm(19))
        val settings = focus(workdays, late)
        assertEquals(at("2026-12-07T18:00:00Z"), settings.scheduleWindowEnd(at("2026-12-07T12:00:00Z"), rome))
    }

    @Test fun turningFocusOffBeforeAnOverlappingWindowStartsSkipsTheWholeRun() {
        // 09-17 and 12-19 in Rome overlap: Focus runs 09-19 without a gap, so one tap at 10:00 ends all of it.
        val late = workdays.copy(startMinutes = hm(12), endMinutes = hm(19))
        val off = focus(workdays, late).toggled(at("2026-12-07T09:00:00Z"), rome)
        assertEquals(at("2026-12-07T18:00:00Z"), off.scheduleSkippedUntil)
        assertFalse(off.isActive(at("2026-12-07T13:00:00Z"), rome))
        // At 17:00 Rome the first window is over but the second still runs; it must not switch Focus back on.
        assertFalse(off.isActive(at("2026-12-07T16:30:00Z"), rome))
        assertTrue(off.isActive(at("2026-12-08T09:00:00Z"), rome))
    }

    @Test fun runEndFollowsAChainOfOverlapsButIsNullOutsideWindows() {
        val second = workdays.copy(startMinutes = hm(12), endMinutes = hm(19))
        val third = workdays.copy(startMinutes = hm(18), endMinutes = hm(21))
        val settings = focus(workdays, second, third)
        assertEquals(at("2026-12-07T20:00:00Z"), settings.scheduleRunEnd(at("2026-12-07T08:30:00Z"), rome))
        assertNull(settings.scheduleRunEnd(at("2026-12-07T05:00:00Z"), rome))
    }

    @Test fun skipLastsUntilTheFirstGapEvenWhenSchedulesRepeatWithinTheRun() {
        val days = DayOfWeek.entries.toSet()
        val day = workdays.copy(days = days, startMinutes = hm(8), endMinutes = hm(20))
        val night = day.copy(days = days - DayOfWeek.SUNDAY, startMinutes = hm(20), endMinutes = hm(8))
        val off = focus(day, night).toggled(at("2026-12-07T08:00:00Z"), rome)
        assertEquals(at("2026-12-13T19:00:00Z"), off.scheduleSkippedUntil)
        assertFalse(off.isActive(at("2026-12-13T18:59:00Z"), rome))
        assertTrue(off.isActive(at("2026-12-14T07:00:00Z"), rome))
    }

    @Test fun skipForSchedulesCoveringTheWholeWeekDoesNotExpireMidRun() {
        val day = workdays.copy(days = DayOfWeek.entries.toSet(), startMinutes = hm(8), endMinutes = hm(20))
        val night = day.copy(startMinutes = hm(20), endMinutes = hm(8))
        val off = focus(day, night).toggled(at("2026-03-26T08:00:00Z"), rome)
        assertFalse(off.isActive(at("2026-04-10T08:00:00Z"), rome))
        assertTrue(off.toggled(at("2026-04-10T08:00:00Z"), rome).isActive(at("2026-04-10T08:00:00Z"), rome))
    }

    @Test fun gapClosedBySpringForwardStillResolvesToNextWeeksGap() {
        val days = DayOfWeek.entries.toSet()
        // Only Sunday 02:00–02:30 is uncovered; Rome's spring-forward on 2026-03-29 skips that 30-minute gap once.
        val day = workdays.copy(days = days, startMinutes = hm(2, 30), endMinutes = hm(14, 30))
        val nightMost = workdays.copy(days = days - DayOfWeek.SATURDAY, startMinutes = hm(14, 30), endMinutes = hm(2, 30))
        val nightSat = workdays.copy(days = setOf(DayOfWeek.SATURDAY), startMinutes = hm(14, 30), endMinutes = hm(2, 0))
        val settings = focus(day, nightMost, nightSat)
        assertEquals(at("2026-04-05T00:00:00Z"), settings.scheduleRunEnd(at("2026-03-26T09:00:00Z"), rome))
    }

    @Test fun schedulesSurviveNormalizationAndTheCodec() {
        val overnight = FocusSchedule(enabled = false, days = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), startMinutes = hm(22), endMinutes = hm(7))
        val settings = focus(workdays, overnight, skip = 5_000L)
        val restored = FocusCodec.decode(FocusCodec.encode(settings).toString())
        assertEquals(listOf(workdays, overnight), restored.schedules)
        assertEquals(5_000L, restored.scheduleSkippedUntil)
    }

    @Test fun olderBackupsHaveNoSchedules() {
        val old = FocusCodec.decode("{\"active\":true}")
        assertTrue(old.schedules.isEmpty())
        assertNull(old.scheduleSkippedUntil)
    }

    @Test fun damagedAndImpossibleSchedulesAreDropped() {
        val raw = """{"schedules":[
            {"days":31,"start":540},
            {"days":0,"start":540,"end":1020},
            {"days":31,"start":600,"end":600},
            {"days":31,"start":540,"end":1020}
        ]}"""
        val decoded = FocusCodec.decode(raw)
        assertEquals(listOf(workdays), decoded.schedules)
    }

    @Test fun scheduleCountIsCappedAndTimesAreClamped() {
        val many = List(12) { workdays }
        assertEquals(FocusSchedule.MAX, FocusSettings(schedules = many).normalized().schedules.size)
        val clamped = FocusSettings(schedules = listOf(workdays.copy(startMinutes = -5, endMinutes = 5_000))).normalized()
        assertEquals(hm(0), clamped.schedules.single().startMinutes)
        assertEquals(hm(23, 59), clamped.schedules.single().endMinutes)
    }
    // endregion
}
