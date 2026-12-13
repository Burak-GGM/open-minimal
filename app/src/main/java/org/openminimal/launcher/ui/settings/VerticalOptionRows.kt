package org.openminimal.launcher.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ClockFormat
import org.openminimal.launcher.data.ClockSize
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.VerticalClockSettings
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.customize.CustomizeOption
import org.openminimal.launcher.ui.customize.CustomizeOptions

private typealias VerticalSettingsUpdater = ((LauncherSettings) -> LauncherSettings) -> Unit

private fun LauncherSettings.withClock(change: (VerticalClockSettings) -> VerticalClockSettings): LauncherSettings =
    copy(vertical = vertical.copy(clock = change(vertical.clock)))

/** The clock header of the Vertical List home. Seconds, size and the rest only matter while it is shown. */
@Composable
internal fun VerticalClockOptionRows(settings: LauncherSettings, vm: LauncherViewModel) {
    CustomizeOptions.clockRows.forEachIndexed { index, option ->
        if (index > 0) SettingsDivider()
        VerticalClockOptionRow(option, settings, vm)
    }
}

@Composable
internal fun VerticalClockOptionRow(
    option: CustomizeOption,
    settings: LauncherSettings,
    vm: LauncherViewModel,
) {
    val onUpdate: VerticalSettingsUpdater = vm::update
    val clock = settings.vertical.clock
    // Same permission flow as At a Glance: ask once, and a denial leaves the toggle off with a message.
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.setVerticalClockEventEnabled(true)
    }
    when (option) {
        CustomizeOption.CLOCK_SHOW -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show),
            summary = stringResource(R.string.vertical_clock_show_summary),
            checked = clock.visible,
            onCheckedChange = { show -> onUpdate { it.withClock { c -> c.copy(visible = show) } } },
        )
        CustomizeOption.CLOCK_FORMAT -> ChoiceChips(
            title = stringResource(R.string.vertical_clock_format),
            options = listOf(
                ClockFormat.SYSTEM to stringResource(R.string.vertical_clock_format_system),
                ClockFormat.H12 to stringResource(R.string.vertical_clock_format_12),
                ClockFormat.H24 to stringResource(R.string.vertical_clock_format_24),
            ),
            selected = clock.format,
            onSelect = { format -> onUpdate { it.withClock { c -> c.copy(format = format) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_SIZE -> ChoiceChips(
            title = stringResource(R.string.vertical_clock_size),
            options = listOf(
                ClockSize.SMALL to stringResource(R.string.vertical_clock_size_small),
                ClockSize.MEDIUM to stringResource(R.string.vertical_clock_size_medium),
                ClockSize.LARGE to stringResource(R.string.vertical_clock_size_large),
            ),
            selected = clock.size,
            onSelect = { size -> onUpdate { it.withClock { c -> c.copy(size = size) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_DATE -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show_date),
            summary = null,
            checked = clock.showDate,
            onCheckedChange = { show -> onUpdate { it.withClock { c -> c.copy(showDate = show) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_SECONDS -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show_seconds),
            summary = null,
            checked = clock.showSeconds,
            onCheckedChange = { show -> onUpdate { it.withClock { c -> c.copy(showSeconds = show) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_COLLAPSIBLE -> SwitchRow(
            title = stringResource(R.string.vertical_clock_collapsible),
            summary = stringResource(R.string.vertical_clock_collapsible_summary),
            checked = clock.collapsible,
            onCheckedChange = { on -> onUpdate { it.withClock { c -> c.copy(collapsible = on, collapsed = on && c.collapsed) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_EVENT -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show_event),
            summary = stringResource(R.string.vertical_clock_show_event_summary),
            checked = clock.showEvent && vm.hasCalendarPermission,
            onCheckedChange = { enabled ->
                when {
                    !enabled -> vm.setVerticalClockEventEnabled(false)
                    vm.hasCalendarPermission -> vm.setVerticalClockEventEnabled(true)
                    else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                }
            },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_ALARM -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show_alarm),
            summary = stringResource(R.string.vertical_clock_show_alarm_summary),
            checked = clock.showAlarm,
            onCheckedChange = { show -> onUpdate { it.withClock { c -> c.copy(showAlarm = show) } } },
            enabled = clock.visible,
        )
        CustomizeOption.CLOCK_BATTERY -> SwitchRow(
            title = stringResource(R.string.vertical_clock_show_battery),
            summary = stringResource(R.string.vertical_clock_show_battery_summary),
            checked = clock.showBattery,
            onCheckedChange = { show -> onUpdate { it.withClock { c -> c.copy(showBattery = show) } } },
            enabled = clock.visible,
        )
        else -> error("Expected a clock option: $option")
    }
}

/** Whether the widget area above the Vertical List favorites is drawn. Adding happens on the home screen. */
@Composable
internal fun VerticalWidgetOptionRows(settings: LauncherSettings, vm: LauncherViewModel, onUpdate: VerticalSettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.vertical_widgets_show),
        summary = stringResource(R.string.vertical_widgets_show_summary),
        checked = settings.vertical.showWidgets,
        onCheckedChange = { show -> onUpdate { it.copy(vertical = it.vertical.copy(showWidgets = show)) } },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.media_show_title),
        summary = stringResource(if (vm.hasNotificationAccess) R.string.media_show_summary else R.string.media_show_summary_needs_access),
        checked = settings.vertical.showMedia && vm.hasNotificationAccess,
        onCheckedChange = { show ->
            // Same access the dots use: asking for it is the one extra step, taken only when the user turns this on.
            vm.requestNotificationFeature(show) { it.copy(vertical = it.vertical.copy(showMedia = show)) }
        },
    )
}
