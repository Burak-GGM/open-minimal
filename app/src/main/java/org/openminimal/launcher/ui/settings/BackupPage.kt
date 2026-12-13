package org.openminimal.launcher.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openminimal.launcher.R
import org.openminimal.launcher.system.HiddenAppsLock
import org.openminimal.launcher.system.findHostActivity
import org.openminimal.launcher.ui.BackupWidgetReport
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.widget.WidgetRuntime

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupPage(vm: LauncherViewModel, hasHiddenApps: Boolean, onBack: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val unlockTitle = stringResource(R.string.hidden_apps_unlock_title)
    val coordinator = remember(context) { WidgetRuntime.get(context).coordinator }
    val widgetState by coordinator.state.collectAsStateWithLifecycle()
    val report = BackupWidgetReport(widgetState.restoredSetup)
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.prepareRestoreBackup(uri)
    }

    SettingsPageScaffold(stringResource(R.string.settings_section_backup_restore), onBack) {
        item {
            SettingsCard {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.backup_section_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                fun export() = exportLauncher.launch("openminimal-backup.json")
                                if (!hasHiddenApps) export() else context.findHostActivity()?.let { activity ->
                                    HiddenAppsLock.authenticate(activity, unlockTitle) { if (it) export() }
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_export_action))
                        }
                        OutlinedButton(
                            onClick = {
                                restoreLauncher.launch(
                                    arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"),
                                )
                            },
                            shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 16.dp)),
                            border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_restore_action))
                        }
                    }
                }
            }
        }
        item { NoteText(stringResource(R.string.backup_widgets_note)) }
        if (report.size > 0) {
            item { SectionLabel(stringResource(R.string.backup_widget_report_title)) }
            if (report.setup.actions.isNotEmpty()) item { RestoredWidgetRows(report.setup, vm) }
            if (report.builtInPositionsMissed > 0) {
                item {
                    NoteText(
                        pluralStringResource(
                            R.plurals.backup_widget_builtin_position_unavailable,
                            report.builtInPositionsMissed,
                            report.builtInPositionsMissed,
                        ),
                    )
                }
            }
        }
    }

    val pending = vm.pendingRestore
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissPendingRestore() },
            shape = RoundedCornerShape(tokens.settingsCardCorner),
            containerColor = if (tokens.opaque) MaterialTheme.colorScheme.surfaceContainerHigh else tokens.menuContainer,
            title = { Text(stringResource(R.string.backup_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.backup_confirm_body))
                    if (pending.widgets.isNotEmpty()) {
                        Text(
                            stringResource(R.string.backup_confirm_widgets_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val skippedApps = pending.skippedApps.size
                    if (skippedApps > 0) {
                        Text(
                            pluralStringResource(R.plurals.backup_confirm_missing_apps, skippedApps, skippedApps),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmRestore() }) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissPendingRestore() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
