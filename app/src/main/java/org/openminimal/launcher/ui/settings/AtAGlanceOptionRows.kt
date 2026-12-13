package org.openminimal.launcher.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.widget.AtAGlanceDateFormat

@Composable
internal fun atAGlanceDateFormatName(format: AtAGlanceDateFormat): String = stringResource(
    when (format) {
        AtAGlanceDateFormat.DEFAULT -> R.string.at_a_glance_date_format_default
        AtAGlanceDateFormat.SHORT -> R.string.at_a_glance_date_format_short
        AtAGlanceDateFormat.LONG -> R.string.at_a_glance_date_format_long
    },
)

/**
 * Shared option rows for the built-in At a Glance widget, rendered both on Settings → Home screen
 * and inside the in-place widget settings sheet.
 */
@Composable
internal fun AtAGlanceOptionRows(settings: LauncherSettings, vm: LauncherViewModel) {
    val glance = settings.atAGlance
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.setAtAGlanceCalendarEnabled(true)
    }

    ChoiceChips(
        title = stringResource(R.string.at_a_glance_date_format_title),
        options = AtAGlanceDateFormat.entries.map { it to atAGlanceDateFormatName(it) },
        selected = glance.dateFormat,
        onSelect = { format -> vm.update { it.copy(atAGlance = it.atAGlance.copy(dateFormat = format)) } },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.at_a_glance_show_alarm_title),
        summary = stringResource(R.string.at_a_glance_show_alarm_summary),
        checked = glance.showAlarm,
        onCheckedChange = { show -> vm.update { it.copy(atAGlance = it.atAGlance.copy(showAlarm = show)) } },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.at_a_glance_show_calendar_title),
        summary = stringResource(R.string.at_a_glance_show_calendar_summary),
        checked = glance.showCalendarEvents && vm.hasCalendarPermission,
        onCheckedChange = { enabled ->
            when {
                !enabled -> vm.setAtAGlanceCalendarEnabled(false)
                vm.hasCalendarPermission -> vm.setAtAGlanceCalendarEnabled(true)
                else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
            }
        },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.at_a_glance_show_battery_title),
        summary = stringResource(R.string.at_a_glance_show_battery_summary),
        checked = glance.showBattery,
        onCheckedChange = { show -> vm.update { it.copy(atAGlance = it.atAGlance.copy(showBattery = show)) } },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.at_a_glance_show_media_title),
        summary = stringResource(
            if (vm.hasNotificationAccess) R.string.at_a_glance_show_media_summary else R.string.media_show_summary_needs_access,
        ),
        checked = glance.showMedia && vm.hasNotificationAccess,
        onCheckedChange = { show ->
            vm.requestNotificationFeature(show) { it.copy(atAGlance = it.atAGlance.copy(showMedia = show)) }
        },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.at_a_glance_tap_calendar_title),
        summary = stringResource(R.string.at_a_glance_tap_calendar_summary),
        checked = glance.tapOpensCalendar,
        onCheckedChange = { open -> vm.update { it.copy(atAGlance = it.atAGlance.copy(tapOpensCalendar = open)) } },
    )
}

/** Compact style-aware bottom sheet opened from the selected At a Glance widget's Settings action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AtAGlanceCustomizeSheet(
    settings: LauncherSettings,
    vm: LauncherViewModel,
    onMoreSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val sheetShape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val windowHeightDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxBodyHeight = (windowHeightDp * 0.45f).coerceIn(240.dp, 400.dp)

    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
        scrimColor = Color.Black.copy(alpha = 0.08f),
    ) {
        FrostedSheetContent {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.widget_at_a_glance_label),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = tokens.fontFamily,
                        ),
                        color = tokens.onContainer,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.inplace_done),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = tokens.fontFamily,
                            ),
                        )
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxBodyHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SettingsCard {
                        AtAGlanceOptionRows(settings, vm)
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(minOf(tokens.settingsCardCorner, 14.dp)))
                        .clickable(role = Role.Button, onClick = onMoreSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.inplace_more_settings),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFamily = tokens.fontFamily,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
