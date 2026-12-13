package org.openminimal.launcher.widget

import org.openminimal.launcher.data.VerticalClockSettings

/** One line of the Niagara-style glance under the Vertical clock and date. */
sealed interface VerticalGlanceLine {
    /** Next calendar event; its tap opens that event (or the calendar when the id is unknown). */
    data class Event(
        val title: String,
        val timeText: String,
        val inProgress: Boolean,
        val eventId: Long?,
        val startMillis: Long,
        val endMillis: Long,
    ) : VerticalGlanceLine

    /** Next alarm; its tap opens the clock app's alarms. */
    data class Alarm(val text: String) : VerticalGlanceLine

    /** Charging or low battery. Informational, so it has no tap target of its own. */
    data class Battery(val percent: Int, val charging: Boolean) : VerticalGlanceLine
}

/**
 * Which glance lines the Vertical clock header shows. The facts come from the same offline sources and
 * rules as the Classic At a Glance widget ([AtAGlanceFormat]); this only maps the Vertical toggles onto
 * them and orders the result, so the two layouts can never disagree about what is worth a line.
 */
object VerticalGlance {
    /** The At a Glance settings equivalent to [clock]'s toggles. The date format and tap action do not apply. */
    fun glanceSettings(clock: VerticalClockSettings): AtAGlanceSettings = AtAGlanceSettings(
        showAlarm = clock.showAlarm,
        showCalendarEvents = clock.showEvent,
        showBattery = clock.showBattery,
    )

    /**
     * Whether the header needs to listen for glance data at all. A folded clock is one calm line, so it
     * shows none, and with every toggle off nothing registers receivers or queries the calendar.
     */
    fun active(clock: VerticalClockSettings): Boolean =
        clock.visible && !clock.effectivelyCollapsed && (clock.showEvent || clock.showAlarm || clock.showBattery)

    /** The lines to draw for [info], in reading order: event, alarm, battery. */
    fun lines(info: AtAGlanceInfo): List<VerticalGlanceLine> = buildList {
        info.event?.let {
            add(VerticalGlanceLine.Event(it.title, it.timeText, it.inProgress, it.eventId, it.startMillis, it.endMillis))
        }
        info.alarmText?.let { add(VerticalGlanceLine.Alarm(it)) }
        info.battery?.let { add(VerticalGlanceLine.Battery(it.percent, it.charging)) }
    }
}
