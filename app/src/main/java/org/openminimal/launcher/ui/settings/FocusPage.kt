package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppFocusOptions
import org.openminimal.launcher.data.AppSearch
import org.openminimal.launcher.data.CONTINUOUS_FOCUS_SCHEDULE
import org.openminimal.launcher.data.FocusPolicy
import org.openminimal.launcher.data.FocusSchedule
import org.openminimal.launcher.data.FocusScheduleTemplates
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.home.formatScreenTimeCompact
import org.openminimal.launcher.ui.theme.LocalStyleTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val focus = state.settings.focus
    val profiles by vm.workProfiles.collectAsStateWithLifecycle()
    val workLabel = stringResource(R.string.work_profile_work)
    val privateLabel = stringResource(R.string.private_space_tab)
    val active = state.focusActive
    val haptics = LocalLauncherHaptics.current
    var choosingEnd by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<Int?>(null) }
    var appFilter by remember { mutableStateOf("") }
    var onlyConfigured by remember { mutableStateOf(false) }

    LaunchedEffect(focus.screenTimeGlance, focus.dailyGoalMinutes) { vm.refreshFocus() }

    val configuredCount = remember(focus.apps) { focus.apps.count { it.value != AppFocusOptions() } }
    val filteredApps = remember(state.allApps, state.settings.hiddenApps, focus.apps, appFilter, onlyConfigured) {
        state.allApps.filter { app ->
            val matchesFilter = !onlyConfigured || (focus.apps[app.key] != null && focus.apps[app.key] != AppFocusOptions())
            val matchesQuery = AppSearch.matches(app.label, appFilter)
            app.key !in state.settings.hiddenApps && matchesFilter && matchesQuery
        }
    }

    SettingsPageScaffold(stringResource(R.string.focus_title), onBack) {
        // 1. Hero Focus Session & Quick Timer Card
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.focus_mode),
                    summary = if (active) {
                        focus.untilEpochMillis?.let {
                            stringResource(
                                R.string.focus_active_until,
                                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())),
                            )
                        } ?: stringResource(R.string.focus_active_now)
                    } else {
                        stringResource(R.string.focus_mode_summary)
                    },
                    checked = active,
                    onCheckedChange = { vm.toggleFocus() },
                )
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.focus_quick_session),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(15, 30, 60).forEach { mins ->
                            SuggestionChip(
                                onClick = {
                                    haptics.performToggle(true)
                                    vm.startQuickFocus(mins)
                                },
                                label = { Text(stringResource(R.string.focus_quick_minutes, mins)) },
                            )
                        }
                        SuggestionChip(
                            onClick = { choosingEnd = true },
                            label = { Text(stringResource(R.string.focus_end_custom)) },
                        )
                    }
                    if (vm.mindfulSkipsToday > 0) {
                        Text(
                            pluralStringResource(R.plurals.focus_mindful_skips_badge, vm.mindfulSkipsToday, vm.mindfulSkipsToday),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                SettingsDivider()
                SwitchRow(
                    stringResource(R.string.focus_grayscale),
                    stringResource(R.string.focus_grayscale_summary),
                    focus.grayscale,
                    { value -> vm.update { it.copy(focus = it.focus.copy(grayscale = value)) } },
                )
                SettingsDivider()
                SwitchRow(
                    stringResource(R.string.focus_hide_dots),
                    stringResource(R.string.focus_hide_dots_summary),
                    focus.hideNotificationDots,
                    { value -> vm.update { it.copy(focus = it.focus.copy(hideNotificationDots = value)) } },
                )
                SettingsDivider()
                SwitchRow(
                    stringResource(R.string.focus_home_toggle),
                    null,
                    focus.showHomeToggle,
                    { value -> vm.update { it.copy(focus = it.focus.copy(showHomeToggle = value)) } },
                )
            }
        }

        // 2. Screen Time Dashboard & Daily Goal
        item { SectionLabel(stringResource(R.string.focus_glance)) }
        item {
            SettingsCard {
                SwitchRow(
                    stringResource(R.string.focus_glance),
                    stringResource(R.string.focus_glance_summary),
                    focus.screenTimeGlance,
                    { enabled ->
                        vm.update { it.copy(focus = it.focus.copy(screenTimeGlance = enabled)) }
                        if (enabled) {
                            vm.refreshUsageGlance()
                            if (!vm.hasUsageAccess) vm.explainUsageAccess()
                        }
                    },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.focus_daily_goal_title),
                    options = listOf(0, 60, 120, 180, 240).map { mins ->
                        mins to when (mins) {
                            0 -> stringResource(R.string.focus_off)
                            else -> stringResource(R.string.focus_duration_h, mins / 60)
                        }
                    },
                    selected = focus.dailyGoalMinutes,
                    onSelect = { mins ->
                        vm.update { it.copy(focus = it.focus.copy(dailyGoalMinutes = mins)) }
                        if (mins > 0) {
                            vm.refreshUsageGlance()
                            if (!vm.hasUsageAccess) vm.explainUsageAccess()
                        }
                    },
                )
                if (focus.screenTimeGlance || focus.dailyGoalMinutes > 0) {
                    SettingsDivider()
                    val usage = vm.usageSnapshot
                    if (vm.usageLoading) {
                        NoteText(stringResource(R.string.focus_loading))
                    } else if (usage == null) {
                        NavRow(stringResource(R.string.focus_usage_required), stringResource(R.string.focus_usage_denied)) {
                            vm.explainUsageAccess()
                        }
                    } else {
                        val goalMs = focus.dailyGoalMinutes * FocusPolicy.MINUTE_MILLIS
                        val overGoal = goalMs > 0 && usage.totalMillis > goalMs
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column {
                                    Text(
                                        formatScreenTimeCompact(usage.totalMillis),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        if (goalMs > 0) stringResource(R.string.focus_daily_goal_of, formatScreenTimeCompact(goalMs))
                                        else stringResource(R.string.focus_today_screen_time),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (overGoal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    pluralStringResource(R.plurals.widget_native_screen_time_opens, vm.totalOpensToday(), vm.totalOpensToday()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (goalMs > 0) {
                                LinearProgressIndicator(
                                    progress = { (usage.totalMillis.toFloat() / goalMs.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                    color = if (overGoal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                            val maxAppMs = usage.topApps.firstOrNull()?.second?.coerceAtLeast(1L) ?: 1L
                            usage.topApps.forEach { (pkg, duration) ->
                                val app = state.apps.firstOrNull { it.packageName == pkg && it.profileSerial == null }
                                    ?: return@forEach
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AppIcon(app, 24.dp, showNotificationDot = false)
                                    Text(
                                        app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        Modifier
                                            .width(72.dp)
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((duration.toFloat() / maxAppMs.toFloat()).coerceIn(0.08f, 1f))
                                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                                        )
                                    }
                                    Text(
                                        formatScreenTimeCompact(duration),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Mindful Friction & Habits
        item { SectionLabel(stringResource(R.string.focus_section_mindful)) }
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.focus_strict_pause),
                    summary = stringResource(R.string.focus_strict_pause_summary),
                    checked = focus.strictPause,
                    onCheckedChange = { value -> vm.update { it.copy(focus = it.focus.copy(strictPause = value)) } },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.focus_mindful_prompt),
                    summary = stringResource(R.string.focus_mindful_prompt_summary),
                    checked = focus.mindfulPrompt,
                    onCheckedChange = { value -> vm.update { it.copy(focus = it.focus.copy(mindfulPrompt = value)) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.focus_cooldown_title),
                    options = listOf(0, 5, 10, 15, 30).map { mins ->
                        mins to if (mins == 0) stringResource(R.string.focus_off) else stringResource(R.string.focus_minutes, mins)
                    },
                    selected = focus.repeatOpenCooldownMinutes,
                    onSelect = { mins -> vm.update { it.copy(focus = it.focus.copy(repeatOpenCooldownMinutes = mins)) } },
                )
            }
        }

        // 4. Schedules + 1-Tap Templates
        item { SectionLabel(stringResource(R.string.focus_schedules)) }
        item { NoteText(stringResource(R.string.focus_schedules_summary)) }
        item {
            SettingsCard {
                focus.schedules.forEachIndexed { index, schedule ->
                    ScheduleRow(
                        schedule,
                        onEdit = { editingSchedule = index },
                        onEnabled = { enabled ->
                            vm.setFocusSchedules(focus.schedules.toMutableList().also { it[index] = schedule.copy(enabled = enabled) })
                        },
                    )
                    SettingsDivider()
                }
                if (focus.schedules.size < FocusSchedule.MAX) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.focus_schedule_templates),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                R.string.focus_template_workday to FocusScheduleTemplates.WORKDAY,
                                R.string.focus_template_study to FocusScheduleTemplates.STUDY,
                                R.string.focus_template_wind_down to FocusScheduleTemplates.WIND_DOWN,
                            ).forEach { (labelRes, template) ->
                                val alreadyAdded = focus.schedules.any {
                                    it.startMinutes == template.startMinutes && it.endMinutes == template.endMinutes && it.days == template.days
                                }
                                SuggestionChip(
                                    onClick = {
                                        if (!alreadyAdded) vm.setFocusSchedules(focus.schedules + template)
                                    },
                                    enabled = !alreadyAdded,
                                    label = { Text(stringResource(labelRes)) },
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    NavRow(stringResource(R.string.focus_schedule_add), stringResource(R.string.focus_schedule_add_summary)) { editingSchedule = -1 }
                } else {
                    NoteText(stringResource(R.string.focus_schedule_limit, FocusSchedule.MAX))
                }
            }
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val scheduleEnd = if (active && focus.scheduleActive(now, zone)) focus.scheduleRunEnd(now, zone) else null
        if (scheduleEnd != null) item {
            if (scheduleEnd == CONTINUOUS_FOCUS_SCHEDULE) {
                NoteText(stringResource(R.string.focus_schedule_continuous))
            } else {
                val end = Instant.ofEpochMilli(scheduleEnd).atZone(zone)
                val formatter = if (end.toLocalDate() == FocusPolicy.day(now, zone)) {
                    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                } else {
                    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                }
                NoteText(stringResource(R.string.focus_schedule_running, formatter.format(end)))
            }
        }

        if (focus.apps.values.any { it.dailyLimitMinutes > 0 } && !vm.hasUsageAccess) item {
            SettingsCard {
                NavRow(stringResource(R.string.focus_usage_required), stringResource(R.string.focus_limits_unavailable)) { vm.explainUsageAccess() }
            }
        }

        // 5. Per-App Controls with Search & Filter
        item { SectionLabel(stringResource(R.string.focus_app_options)) }
        item { NoteText(stringResource(R.string.focus_apps_summary)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = appFilter,
                    onValueChange = { appFilter = it },
                    placeholder = { Text(stringResource(R.string.search_apps)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (appFilter.isNotEmpty()) {
                            IconButton(onClick = { appFilter = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !onlyConfigured,
                        onClick = { onlyConfigured = false },
                        label = { Text(stringResource(R.string.focus_filter_all)) },
                    )
                    FilterChip(
                        selected = onlyConfigured,
                        onClick = { onlyConfigured = true },
                        label = { Text(stringResource(R.string.focus_filter_configured, configuredCount)) },
                    )
                }
            }
        }
        if (filteredApps.isEmpty()) {
            item(key = "focus_apps_empty") {
                val emptyText = when {
                    appFilter.isNotBlank() -> stringResource(R.string.focus_no_matching_apps, appFilter.trim())
                    onlyConfigured -> stringResource(R.string.focus_no_configured_apps)
                    else -> stringResource(R.string.drawer_no_apps)
                }
                NoteText(emptyText)
            }
        } else {
            item(key = "focus_apps_card") {
                SettingsCard {
                    filteredApps.forEachIndexed { index, app ->
                        if (index > 0) SettingsDivider(insetStart = 64.dp)
                        key(app.key) {
                            val options = focus.apps[app.key]
                            val pause = options?.pauseSeconds ?: 0
                            val limit = options?.dailyLimitMinutes ?: 0
                            val launches = options?.dailyLaunchLimit ?: 0
                            val opensToday = vm.opensTodayFor(app.key)
                            val profileLabel = app.profileSerial?.let { serial ->
                                when (profiles.firstOrNull { it.serial == serial }?.kind) {
                                    ProfileKind.PRIVATE -> privateLabel
                                    ProfileKind.CLONE -> null
                                    else -> workLabel
                                }
                            }
                            val title = if (profileLabel == null) app.label else stringResource(R.string.app_label_with_profile, app.label, profileLabel)
                            val tags = buildList {
                                if (pause > 0) add(stringResource(R.string.focus_seconds, pause))
                                if (limit > 0) add(stringResource(R.string.focus_minutes, limit))
                                if (launches > 0) add(stringResource(R.string.focus_opens_short, launches))
                                if (options?.distracting == true) add(stringResource(R.string.focus_tag_hidden))
                                if (options?.monochrome == true) add(stringResource(R.string.focus_tag_gray))
                            }
                            val subtitleParts = buildList {
                                addAll(tags)
                                if (opensToday > 0) {
                                    add(pluralStringResource(R.plurals.focus_opens_today_context, opensToday, opensToday))
                                }
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable(role = Role.Button) { vm.openFocusOptions(app.key) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(app, 36.dp, showNotificationDot = false)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (subtitleParts.isEmpty()) stringResource(R.string.focus_no_limits_set) else subtitleParts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (tags.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    editingSchedule?.let { index ->
        val existing = focus.schedules.getOrNull(index)
        ScheduleDialog(
            initial = existing ?: FocusSchedule(),
            onDismiss = { editingSchedule = null },
            onSave = { saved ->
                vm.setFocusSchedules(if (existing == null) focus.schedules + saved else focus.schedules.toMutableList().also { it[index] = saved })
                editingSchedule = null
            },
            // By index: two identical schedules are equal data classes, and `-` would remove both.
            onDelete = existing?.let { { vm.setFocusSchedules(focus.schedules.filterIndexed { i, _ -> i != index }); editingSchedule = null } },
        )
    }
    if (choosingEnd) FocusEndDialog(
        onDismiss = { choosingEnd = false },
        onEnd = { end ->
            vm.update { it.copy(focus = it.focus.copy(untilEpochMillis = end)) }
            choosingEnd = false
        },
    )
}

@Composable
private fun FocusEndDialog(onDismiss: () -> Unit, onEnd: (Long?) -> Unit) {
    val time = remember { LocalTime.now().plusHours(1) }
    var hour by remember { mutableStateOf(time.hour.toString()) }
    var minute by remember { mutableStateOf(time.minute.toString()) }
    val parsedHour = hour.toIntOrNull()?.takeIf { it in 0..23 }
    val parsedMinute = minute.toIntOrNull()?.takeIf { it in 0..59 }
    val tokens = LocalStyleTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.sheetColorFallback,
        title = { Text(stringResource(R.string.focus_end)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.focus_clock_hint))
                OutlinedTextField(hour, { hour = it.take(2) }, label = { Text(stringResource(R.string.focus_hour)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(minute, { minute = it.take(2) }, label = { Text(stringResource(R.string.focus_minute)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedHour != null && parsedMinute != null,
                onClick = {
                    onEnd(FocusPolicy.endAt(System.currentTimeMillis(), LocalTime.of(parsedHour!!, parsedMinute!!)))
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.focus_save)) }
        },
        dismissButton = {
            TextButton(onClick = { onEnd(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.focus_until_off))
            }
        },
    )
}
