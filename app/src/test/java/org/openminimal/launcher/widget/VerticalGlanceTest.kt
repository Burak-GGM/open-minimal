package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.VerticalClockSettings

class VerticalGlanceTest {
    private val full = AtAGlanceInfo(
        dateText = "Mon, 7 Dec",
        event = AtAGlanceEvent("Standup", "10:00", inProgress = false, eventId = 42L, startMillis = 1_000L, endMillis = 2_000L),
        alarmText = "Tue 07:30",
        battery = BatteryInfo(percent = 14, charging = false),
    )

    @Test
    fun defaultsMatchAtAGlance() {
        val clock = VerticalClockSettings()
        val glance = AtAGlanceSettings()
        assertEquals(glance.showAlarm, clock.showAlarm)
        assertEquals(glance.showBattery, clock.showBattery)
        assertEquals(glance.showCalendarEvents, clock.showEvent)
        // The event is opt-in, so a fresh install never asks for calendar access on its own.
        assertFalse(clock.showEvent)
    }

    @Test
    fun togglesMapOntoGlanceSettings() {
        val settings = VerticalGlance.glanceSettings(VerticalClockSettings(showEvent = true, showAlarm = false, showBattery = true))
        assertTrue(settings.showCalendarEvents)
        assertFalse(settings.showAlarm)
        assertTrue(settings.showBattery)
    }

    @Test
    fun linesComeInReadingOrderWithTheirTapData() {
        val lines = VerticalGlance.lines(full)
        assertEquals(
            listOf(
                VerticalGlanceLine.Event("Standup", "10:00", false, 42L, 1_000L, 2_000L),
                VerticalGlanceLine.Alarm("Tue 07:30"),
                VerticalGlanceLine.Battery(14, false),
            ),
            lines,
        )
    }

    @Test
    fun missingFactsLeaveNoEmptyLines() {
        assertEquals(emptyList<VerticalGlanceLine>(), VerticalGlance.lines(AtAGlanceInfo(dateText = "Mon")))
        assertEquals(
            listOf(VerticalGlanceLine.Alarm("Tue 07:30")),
            VerticalGlance.lines(AtAGlanceInfo(dateText = "Mon", alarmText = "Tue 07:30")),
        )
    }

    @Test
    fun activeOnlyWhenShownExpandedAndAnyToggleOn() {
        assertTrue(VerticalGlance.active(VerticalClockSettings()))
        assertFalse(VerticalGlance.active(VerticalClockSettings(visible = false)))
        assertFalse(VerticalGlance.active(VerticalClockSettings(showAlarm = false, showBattery = false, showEvent = false)))
        assertTrue(VerticalGlance.active(VerticalClockSettings(showAlarm = false, showBattery = false, showEvent = true)))
        // Folded into one line only when the user can unfold it again.
        assertFalse(VerticalGlance.active(VerticalClockSettings(collapsible = true, collapsed = true)))
        assertTrue(VerticalGlance.active(VerticalClockSettings(collapsible = false, collapsed = true)))
    }

    @Test
    fun glanceInfoCarriesEventIdentityThroughTheSharedFormatter() {
        val zone = java.util.TimeZone.getTimeZone("UTC")
        val now = 1_800_000_000_000L
        val info = AtAGlanceFormat.info(
            now = now,
            nextAlarmMillis = null,
            battery = null,
            locale = java.util.Locale.ENGLISH,
            zone = zone,
            is24Hour = true,
            patternFor = { _, _ -> "HH:mm" },
            settings = VerticalGlance.glanceSettings(VerticalClockSettings(showEvent = true)),
            events = listOf(CalendarEventInfo("Dentist", now + 600_000L, now + 1_200_000L, eventId = 7L)),
            hasCalendarPermission = true,
        )
        val event = VerticalGlance.lines(info).filterIsInstance<VerticalGlanceLine.Event>().single()
        assertEquals(7L, event.eventId)
        assertEquals(now + 600_000L, event.startMillis)
    }
}
