package org.openminimal.launcher.widget

import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtAGlanceTest {
    private val zone = TimeZone.getTimeZone("UTC")

    /** 2026-12-06T09:51:00Z, a Sunday. */
    private val now = 1_796_550_660_000L

    // Stand-in for DateFormat.getBestDateTimePattern: weekday, day, month in the locale's order.
    private val patterns = { locale: Locale, skeleton: String ->
        when (skeleton) {
            AtAGlanceFormat.DATE_SKELETON -> if (locale.language == "tr") "d MMM EEE" else "EEE, d MMM"
            AtAGlanceFormat.DATE_SKELETON_SHORT -> "d MMM"
            AtAGlanceFormat.DATE_SKELETON_LONG -> if (locale.language == "tr") "d MMMM EEEE" else "EEEE, d MMMM"
            AtAGlanceFormat.ALARM_SKELETON_24 -> "EEE HH:mm"
            AtAGlanceFormat.ALARM_SKELETON_12 -> "EEE h:mm a"
            AtAGlanceFormat.EVENT_TIME_SKELETON_24 -> "HH:mm"
            else -> "h:mm a"
        }
    }

    @Test
    fun defaultsPreservePixelDateStyleAndKeepCalendarOptIn() {
        val defaults = AtAGlanceSettings()
        assertEquals(AtAGlanceDateFormat.DEFAULT, defaults.dateFormat)
        assertTrue(defaults.showAlarm)
        assertFalse(defaults.showCalendarEvents)
        assertTrue(defaults.showBattery)
        assertTrue(defaults.tapOpensCalendar)
    }

    @Test
    fun dateFollowsLocaleOrder() {
        val en = AtAGlanceFormat.info(now, null, null, Locale.ENGLISH, zone, true, patterns)
        val tr = AtAGlanceFormat.info(now, null, null, Locale.forLanguageTag("tr"), zone, true, patterns)
        assertEquals("Sun, 6 Dec", en.dateText)
        assertEquals("6 Ara Paz", tr.dateText)
    }

    @Test
    fun dateFormatSupportsDefaultShortAndLong() {
        val def = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(dateFormat = AtAGlanceDateFormat.DEFAULT),
        )
        val short = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(dateFormat = AtAGlanceDateFormat.SHORT),
        )
        val long = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(dateFormat = AtAGlanceDateFormat.LONG),
        )
        assertEquals("Sun, 6 Dec", def.dateText)
        assertEquals("6 Dec", short.dateText)
        assertEquals("Sunday, 6 December", long.dateText)
    }

    @Test
    fun dateRollsOverWithTheTimeZone() {
        val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
        val late = AtAGlanceFormat.info(now + 15 * 3_600_000L, null, null, Locale.ENGLISH, tokyo, true, patterns)
        assertEquals("Mon, 7 Dec", late.dateText)
    }

    @Test
    fun nextAlarmIsShownOnlyInTheNextTwelveHoursAndCanBeDisabled() {
        val twelveHours = 12 * 3_600_000L
        val soon = AtAGlanceFormat.info(now, now + 3_600_000L, null, Locale.ENGLISH, zone, true, patterns)
        assertEquals("Sun 10:51", soon.alarmText)
        val atLimit = AtAGlanceFormat.info(now, now + twelveHours, null, Locale.ENGLISH, zone, true, patterns)
        assertEquals("Sun 21:51", atLimit.alarmText)
        assertNull(AtAGlanceFormat.info(now, now + twelveHours + 1, null, Locale.ENGLISH, zone, true, patterns).alarmText)
        assertNull(AtAGlanceFormat.info(now, null, null, Locale.ENGLISH, zone, true, patterns).alarmText)
        assertNull(AtAGlanceFormat.info(now, now, null, Locale.ENGLISH, zone, true, patterns).alarmText)
        assertNull(AtAGlanceFormat.info(now, now - 1, null, Locale.ENGLISH, zone, true, patterns).alarmText)

        val disabled = AtAGlanceFormat.info(
            now, now + 3_600_000L, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showAlarm = false),
        )
        assertNull(disabled.alarmText)
    }

    @Test
    fun alarmHonoursTwelveHourPreference() {
        val info = AtAGlanceFormat.info(now, now + 3_600_000L, null, Locale.ENGLISH, zone, false, patterns)
        assertEquals("Sun 10:51 AM", info.alarmText)
    }

    @Test
    fun batteryShowsOnlyWhileChargingBelowFullOrLowAndCanBeDisabled() {
        assertTrue(BatteryInfo(99, charging = true).shouldShow)
        assertTrue(BatteryInfo(15, charging = true).shouldShow)
        assertFalse(BatteryInfo(100, charging = true).shouldShow)
        assertTrue(BatteryInfo(15, charging = false).shouldShow)
        assertFalse(BatteryInfo(16, charging = false).shouldShow)
        val hidden = AtAGlanceFormat.info(now, null, BatteryInfo(80, false), Locale.ENGLISH, zone, true, patterns)
        assertNull(hidden.battery)
        val shown = AtAGlanceFormat.info(now, null, BatteryInfo(80, true), Locale.ENGLISH, zone, true, patterns)
        assertEquals(BatteryInfo(80, true), shown.battery)

        val disabledCharging = AtAGlanceFormat.info(
            now, null, BatteryInfo(80, true), Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showBattery = false),
        )
        assertNull(disabledCharging.battery)
        val disabledLow = AtAGlanceFormat.info(
            now, null, BatteryInfo(10, false), Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showBattery = false),
        )
        assertNull(disabledLow.battery)
    }

    @Test
    fun calendarEventsRequireOptInAndPermission() {
        val soonEvent = CalendarEventInfo("Standup", now + 30 * 60_000L, now + 60 * 60_000L)

        // Default (opt-in off) ignores events even if permission is held.
        val defaultOff = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(),
            events = listOf(soonEvent),
            hasCalendarPermission = true,
        )
        assertNull(defaultOff.event)

        // Opt-in on without permission degrades cleanly to null.
        val denied = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showCalendarEvents = true),
            events = listOf(soonEvent),
            hasCalendarPermission = false,
        )
        assertNull(denied.event)

        // Opt-in on with permission formats the next event using 24h or 12h preference.
        val shown24 = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showCalendarEvents = true),
            events = listOf(soonEvent),
            hasCalendarPermission = true,
        )
        assertEquals(AtAGlanceEvent("Standup", "10:21", inProgress = false, startMillis = soonEvent.startMillis, endMillis = soonEvent.endMillis), shown24.event)

        val shown12 = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, false, patterns,
            settings = AtAGlanceSettings(showCalendarEvents = true),
            events = listOf(soonEvent),
            hasCalendarPermission = true,
        )
        assertEquals(AtAGlanceEvent("Standup", "10:21 AM", inProgress = false, startMillis = soonEvent.startMillis, endMillis = soonEvent.endMillis), shown12.event)
    }

    @Test
    fun nextEventFiltersAllDayEndedBlankAndFarFutureAndPicksEarliest() {
        val threeHours = AtAGlanceFormat.EVENT_LOOKAHEAD_MILLIS
        val events = listOf(
            CalendarEventInfo("All day", now - 60_000L, now + 86_400_000L, allDay = true),
            CalendarEventInfo("   ", now + 10 * 60_000L, now + 20 * 60_000L),
            CalendarEventInfo("Past", now - 2 * 3_600_000L, now - 1),
            CalendarEventInfo("Too far", now + threeHours + 1, now + threeHours + 60_000L),
            CalendarEventInfo("Later", now + 2 * 3_600_000L, now + 3 * 3_600_000L),
            CalendarEventInfo("At limit", now + threeHours, now + threeHours + 60_000L),
            CalendarEventInfo("Soonest", now + 45 * 60_000L, now + 90 * 60_000L),
        )
        assertEquals("Soonest", AtAGlanceFormat.nextEvent(now, events)?.title)

        // An ongoing timed event is marked inProgress.
        val ongoing = CalendarEventInfo("Design review", now - 15 * 60_000L, now + 15 * 60_000L)
        val info = AtAGlanceFormat.info(
            now, null, null, Locale.ENGLISH, zone, true, patterns,
            settings = AtAGlanceSettings(showCalendarEvents = true),
            events = listOf(ongoing, CalendarEventInfo("Next", now + 60 * 60_000L, now + 2 * 3_600_000L)),
            hasCalendarPermission = true,
        )
        assertEquals(AtAGlanceEvent("Design review", "09:36", inProgress = true, startMillis = ongoing.startMillis, endMillis = ongoing.endMillis), info.event)
    }

    @Test
    fun nextUpdateWakesForEarliestRelevantBoundaryOrMidnight() {
        // With no alarm or event, wakes at next UTC midnight (2026-12-07T00:00:00Z = 14h 9m after 09:51).
        val midnightWait = AtAGlanceFormat.millisUntilNextUpdate(
            now = now,
            nextAlarmMillis = null,
            events = emptyList(),
            settings = AtAGlanceSettings(),
            hasCalendarPermission = false,
            zone = zone,
        )
        assertEquals((14 * 60 + 9) * 60_000L, midnightWait)

        // An upcoming calendar event entering its 3h window wakes sooner than midnight when opted in.
        val futureEvent = CalendarEventInfo("Sync", now + 4 * 3_600_000L, now + 5 * 3_600_000L)
        val eventWait = AtAGlanceFormat.millisUntilNextUpdate(
            now = now,
            nextAlarmMillis = null,
            events = listOf(futureEvent),
            settings = AtAGlanceSettings(showCalendarEvents = true),
            hasCalendarPermission = true,
            zone = zone,
        )
        assertEquals(3_600_000L, eventWait)

        // When calendar events are off, that event does not shorten the wake timer.
        val ignoredEventWait = AtAGlanceFormat.millisUntilNextUpdate(
            now = now,
            nextAlarmMillis = null,
            events = listOf(futureEvent),
            settings = AtAGlanceSettings(showCalendarEvents = false),
            hasCalendarPermission = true,
            zone = zone,
        )
        assertEquals(midnightWait, ignoredEventWait)
    }

    @Test
    fun dateIsTheOnlyLineWhenTheAlarmIsFarAwayAndTheBatteryIsFull() {
        val info = AtAGlanceFormat.info(now, now + 18 * 3_600_000L, BatteryInfo(100, true), Locale.ENGLISH, zone, true, patterns)
        assertEquals(AtAGlanceInfo(dateText = "Sun, 6 Dec"), info)
    }

    @Test
    fun batteryLevelIsScaledAndUnknownLevelsAreDropped() {
        assertEquals(BatteryInfo(50, true), BatteryInfo.from(50, 100, true))
        assertEquals(BatteryInfo(25, false), BatteryInfo.from(1, 4, false))
        assertNull(BatteryInfo.from(-1, 100, true))
        assertNull(BatteryInfo.from(50, 0, true))
        assertEquals(100, BatteryInfo.from(200, 100, true)!!.percent)
    }

    @Test
    fun internalWidgetIdsNeverClashWithHostIds() {
        InternalWidget.entries.forEach {
            assertTrue(InternalWidget.isInternalId(it.id))
            assertEquals(it, InternalWidget.fromId(it.id))
            assertEquals(it, InternalWidget.fromProvider(it.provider))
        }
        assertFalse(InternalWidget.isInternalId(1))
        assertNull(InternalWidget.fromProvider("com.clock/.W"))
    }

    @Test
    fun glanceSpansTheFullRowAndResizesWithinLimits() {
        val grid = WidgetGridSpec(4, 80f, 100f, rows = 5)
        assertEquals(WidgetSpan(4, 1), InternalWidgets.defaultSpan(InternalWidget.AT_A_GLANCE, grid))
        val b = InternalWidgets.bounds(InternalWidget.AT_A_GLANCE, grid)
        assertEquals(SpanBounds(2, 1, 4, 2), b)
        assertEquals(CellRect(0, 0, 5, 1), InternalWidgets.topRect(InternalWidget.AT_A_GLANCE, 5))
    }
}
