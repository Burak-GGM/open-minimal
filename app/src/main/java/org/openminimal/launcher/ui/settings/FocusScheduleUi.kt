package org.openminimal.launcher.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import org.openminimal.launcher.R
import org.openminimal.launcher.data.FocusDaysPreset
import org.openminimal.launcher.data.FocusSchedule
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/** A schedule's one-line summary, e.g. "Weekdays · 09:00–17:00", using the device's time format. */
@Composable
internal fun scheduleSummary(schedule: FocusSchedule): String {
    val locale = LocalConfiguration.current.locales[0]
    val days = when (FocusSchedule.preset(schedule.days)) {
        FocusDaysPreset.EVERY_DAY -> stringResource(R.string.focus_days_every_day)
        FocusDaysPreset.WEEKDAYS -> stringResource(R.string.focus_days_weekdays)
        FocusDaysPreset.WEEKENDS -> stringResource(R.string.focus_days_weekends)
        FocusDaysPreset.CUSTOM -> orderedDays(locale).filter { it in schedule.days }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }
    return stringResource(
        if (schedule.crossesMidnight) R.string.focus_schedule_summary_overnight else R.string.focus_schedule_summary,
        days, formatMinutes(schedule.startMinutes), formatMinutes(schedule.endMinutes),
    )
}

private fun formatMinutes(minutes: Int): String =
    LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** Days starting from the locale's first day of the week. */
private fun orderedDays(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return List(7) { first.plus(it.toLong()) }
}

/** One schedule: tap the text to edit it, the switch turns it on or off without losing it. */
@Composable
internal fun ScheduleRow(schedule: FocusSchedule, onEdit: () -> Unit, onEnabled: (Boolean) -> Unit) {
    val summary = scheduleSummary(schedule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 64.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.focus_schedule_edit_title),
                    onClick = onEdit,
                )
                .padding(end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                summary,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        val haptics = LocalLauncherHaptics.current
        Switch(
            checked = schedule.enabled,
            onCheckedChange = {
                haptics.performToggle(it)
                onEnabled(it)
            },
            modifier = Modifier.semantics { contentDescription = summary },
        )
    }
}

/** Adds or edits one schedule. [onDelete] is null while adding. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleDialog(
    initial: FocusSchedule,
    onDismiss: () -> Unit,
    onSave: (FocusSchedule) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val tokens = LocalStyleTokens.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]
    var days by remember { mutableStateOf(initial.days) }
    val start = rememberTimePickerState(initial.startMinutes / 60, initial.startMinutes % 60, is24Hour)
    val end = rememberTimePickerState(initial.endMinutes / 60, initial.endMinutes % 60, is24Hour)
    val candidate = initial.copy(
        days = days,
        startMinutes = start.hour * 60 + start.minute,
        endMinutes = end.hour * 60 + end.minute,
    )
    val chipShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp))
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.sheetColorFallback,
        title = { Text(stringResource(if (onDelete == null) R.string.focus_schedule_new_title else R.string.focus_schedule_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.focus_schedule_days),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    orderedDays(locale).forEach { day ->
                        val selected = day in days
                        val fullDayName = day.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                        FilterChip(
                            selected = selected,
                            onClick = { days = if (selected) days - day else days + day },
                            modifier = Modifier.semantics { contentDescription = fullDayName },
                            shape = chipShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.iconBadgeContainer,
                                selectedLabelColor = tokens.iconBadgeContent,
                                selectedLeadingIconColor = tokens.iconBadgeContent,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = tokens.settingsCardBorder ?: tokens.dividerColor,
                                selectedBorderColor = Color.Transparent,
                            ),
                            label = {
                                Text(
                                    day.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                            },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                }
                Text(
                    stringResource(R.string.focus_schedule_start),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    TimeInput(start)
                }
                Text(
                    stringResource(R.string.focus_schedule_end),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    TimeInput(end)
                }
                val problem = when {
                    days.isEmpty() -> R.string.focus_schedule_need_day
                    candidate.startMinutes == candidate.endMinutes -> R.string.focus_schedule_same_time
                    candidate.crossesMidnight -> R.string.focus_schedule_crosses_midnight
                    else -> null
                }
                if (problem != null) Text(
                    stringResource(problem),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (candidate.isValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = candidate.isValid,
                onClick = { onSave(candidate) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.focus_save)) }
        },
        dismissButton = {
            FlowRow {
                if (onDelete != null) {
                    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.focus_schedule_delete))
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.focus_cancel))
                }
            }
        },
    )
}
