package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.BuildConfig
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AboutInfo
import org.openminimal.launcher.data.CustomizedAppRow
import org.openminimal.launcher.data.CustomizedApps
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.system.AppLanguageSettings
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.rememberHomeRoleRequester
import org.openminimal.launcher.ui.theme.LocalStyleTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutPage(vm: LauncherViewModel, onBack: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val requestRole = rememberHomeRoleRequester(vm)
    var privacy by rememberSaveable { mutableStateOf(false) }
    if (privacy) PrivacyPolicy { privacy = false }

    SettingsPageScaffold(stringResource(R.string.settings_section_about), onBack) {
        item {
            SettingsCard {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Box(
                            Modifier
                                .align(Alignment.CenterVertically)
                                .clip(RoundedCornerShape(999.dp))
                                .background(tokens.iconBadgeContainer)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                stringResource(
                                    R.string.about_version,
                                    AboutInfo.versionLabel(
                                        BuildConfig.VERSION_NAME,
                                        AboutInfo.isDevBuild(BuildConfig.APPLICATION_ID),
                                        stringResource(R.string.about_dev_label),
                                    ),
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.iconBadgeContent,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.about_license),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.about_body),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.privacy_policy_title),
                    summary = stringResource(R.string.privacy_policy_summary),
                    onClick = { privacy = true },
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.about_licenses_title),
                    summary = stringResource(R.string.about_licenses_summary),
                    onClick = { vm.openSettings(SettingsPage.ABOUT_LICENSES) },
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.about_diagnostics_title),
                    summary = stringResource(R.string.about_diagnostics_summary),
                    onClick = { vm.copyDiagnostics() },
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_actions)) }
        item {
            SettingsCard {
                if (AppLanguageSettings.isSupported()) {
                    val context = LocalContext.current
                    NavRow(
                        title = stringResource(R.string.language_title),
                        summary = AppLanguageSettings.currentName(context),
                        onClick = { vm.openAppLanguageSettings() },
                    )
                    SettingsDivider()
                }
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!vm.isDefaultHome) {
                        Button(
                            onClick = requestRole,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.action_set_default_launcher)) }
                    } else {
                        Text(
                            stringResource(R.string.default_home_active),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { vm.reopenOnboarding() },
                        shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 16.dp)),
                        border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_replay_onboarding)) }
                }
            }
        }
        item { NoteText(stringResource(R.string.settings_reset_launcher_note)) }
        item {
            val defaults = LauncherSettings()
            ResetSectionButton(
                label = stringResource(R.string.settings_reset_launcher),
                onClick = {
                    vm.resetSection {
                        it.copy(
                            hideStatusBar = defaults.hideStatusBar,
                            wallpaperDim = defaults.wallpaperDim,
                            contrastBoost = defaults.contrastBoost,
                            reduceTransparency = defaults.reduceTransparency,
                            reduceMotion = defaults.reduceMotion,
                            offlineMode = defaults.offlineMode,
                            webSearchHandoff = defaults.webSearchHandoff,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun PrivacyPolicy(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.privacy_policy_title)) },
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.privacy_intro))
                    listOf(
                        R.string.privacy_local to R.string.privacy_local_body,
                        R.string.privacy_permissions to R.string.privacy_permissions_body,
                        R.string.privacy_sharing to R.string.privacy_sharing_body,
                        R.string.privacy_delete to R.string.privacy_delete_body,
                        R.string.privacy_contact to R.string.support_email,
                    ).forEach { (title, body) ->
                        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(body))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.onboarding_pick_done)) } },
    )
}

/** The bundled NOTICE (copied from the repo root at build time, see app/build.gradle.kts), or null if unreadable. */
private fun readNotice(context: android.content.Context, name: String): String? = runCatching {
    context.assets.open(name).bufferedReader().use { it.readText() }
}.getOrNull()

/** Settings > About > Open-source licenses: our own license, the Apache-2.0 attribution, and NOTICE. */
@Composable
internal fun LicensesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf("NOTICE") }
    val notice = remember(context, selected) { readNotice(context, selected) }
    SettingsPageScaffold(stringResource(R.string.about_licenses_title), onBack) {
        item { NoteText(stringResource(R.string.about_licenses_intro)) }
        item {
            ChoiceChips(
                title = stringResource(R.string.about_licenses_title),
                options = listOf(
                    "NOTICE" to stringResource(R.string.about_licenses_notice_heading),
                    "GPL-3.0.txt" to stringResource(R.string.gpl_license),
                    "Apache-2.0.txt" to stringResource(R.string.apache_license),
                ),
                selected = selected,
                onSelect = { selected = it },
            )
        }
        item {
            SettingsCard {
                SelectionContainer {
                    Text(
                        notice ?: stringResource(R.string.about_licenses_missing),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
    }
}

/** Settings > App drawer > Renamed & customized apps: every custom label or icon, each resettable. */
@Composable
internal fun CustomizedAppsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val rows = remember(state.settings.appOverrides, state.settings.hiddenApps, state.allApps, locale) {
        CustomizedApps.rows(state.settings, state.allApps, locale)
    }
    var confirmResetAll by remember { mutableStateOf(false) }
    SettingsPageScaffold(stringResource(R.string.customized_apps_title), onBack) {
        if (rows.isEmpty()) {
            item { NoteText(stringResource(R.string.customized_apps_none)) }
        } else {
            item { NoteText(stringResource(R.string.customized_apps_note)) }
            item {
                SettingsCard {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) SettingsDivider(insetStart = 60.dp)
                        CustomizedAppItem(row, onEdit = { vm.openAppEditor(row.key) }, onReset = { vm.resetAppOverride(row.key) })
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = { confirmResetAll = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.customized_apps_reset_all)) }
            }
        }
    }
    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text(stringResource(R.string.customized_apps_reset_all)) },
            text = { Text(pluralStringResource(R.plurals.customized_apps_reset_all_body, rows.size, rows.size)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetAllAppOverrides()
                    confirmResetAll = false
                }) { Text(stringResource(R.string.action_reset)) }
            },
            dismissButton = { TextButton(onClick = { confirmResetAll = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun CustomizedAppItem(row: CustomizedAppRow, onEdit: () -> Unit, onReset: () -> Unit) {
    val app = row.app
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (app != null) AppIcon(app, 32.dp, showNotificationDot = false) else Box(Modifier.size(32.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                row.displayLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
            )
            val details = buildList {
                if (app == null) add(stringResource(R.string.customized_apps_not_installed))
                else if (row.override.label != null) add(stringResource(R.string.customized_apps_original, app.originalLabel))
                if (row.override.icon != null) add(stringResource(R.string.customized_apps_custom_icon))
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            if (app != null) TextButton(onClick = onEdit) { Text(stringResource(R.string.action_edit_app)) }
            TextButton(onClick = onReset) { Text(stringResource(R.string.action_reset)) }
        }
    }
}
