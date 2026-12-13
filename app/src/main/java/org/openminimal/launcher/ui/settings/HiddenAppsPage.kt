package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.openminimal.launcher.system.HiddenAppsLock
import org.openminimal.launcher.system.findHostActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.HiddenAppsModel
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon

/**
 * Settings > App drawer > Hidden apps: the apps kept off the home, drawer and search, each with Unhide, an
 * "Add apps to hide" picker, and the switch for the locked section at the end of the drawer.
 */
@Composable
internal fun HiddenAppsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    // Keep Settings authorization local. Unlocking here must not unlock a drawer behind the page.
    val context = LocalContext.current
    val title = stringResource(R.string.hidden_apps_unlock_title)
    var authorized by remember { mutableStateOf(false) }
    var authenticating by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { authorized = false }
    if (settings.hiddenApps.isNotEmpty() && !authorized && HiddenAppsLock.isDeviceSecure(context)) {
        SettingsPageScaffold(stringResource(R.string.hidden_apps_title), onBack) {
            item {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !authenticating,
                    onClick = {
                        context.findHostActivity()?.let { activity ->
                            authenticating = true
                            HiddenAppsLock.authenticate(activity, title) {
                                authorized = it
                                authenticating = false
                            }
                        }
                    },
                ) { Text(title) }
            }
        }
        return
    }
    var picking by remember { mutableStateOf(false) }
    SettingsPageScaffold(stringResource(R.string.hidden_apps_title), onBack) {
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.hidden_apps_show_in_drawer),
                    summary = stringResource(R.string.hidden_apps_show_in_drawer_summary),
                    checked = settings.drawerHiddenSection,
                    onCheckedChange = { value -> vm.update { it.copy(drawerHiddenSection = value) } },
                )
            }
        }
        item { NoteText(stringResource(R.string.hidden_apps_note)) }
        item { SectionLabel(stringResource(R.string.hidden_apps_title)) }
        if (state.hiddenApps.isEmpty()) {
            item { NoteText(stringResource(R.string.hidden_apps_none)) }
        } else {
            item {
                SettingsCard {
                    state.hiddenApps.forEachIndexed { index, app ->
                        if (index > 0) SettingsDivider(insetStart = 60.dp)
                        AppRow(app) {
                            TextButton(
                                onClick = { vm.unhide(app.key) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.action_unhide)) }
                        }
                    }
                }
            }
        }
        item {
            Button(
                onClick = { picking = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
            ) {
                Text(stringResource(R.string.hidden_apps_add))
            }
        }
    }
    if (picking) {
        HideAppsPicker(
            apps = state.apps.filterNot { it.isPresetStore },
            onDismiss = { picking = false },
            onHide = { keys ->
                authorized = true
                vm.hideAll(keys)
                picking = false
            },
        )
    }
}

@Composable
private fun AppRow(app: AppEntry, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, 32.dp, showNotificationDot = false)
        Text(
            app.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        trailing()
    }
}

/** A searchable, multi-select list of the visible apps; Hide hides every checked one at once. */
@Composable
private fun HideAppsPicker(apps: List<AppEntry>, onDismiss: () -> Unit, onHide: (Set<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val locale = LocalConfiguration.current.locales[0]
    val shown = remember(apps, query, locale) { HiddenAppsModel.candidates(apps, query, locale) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hidden_apps_add)) },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.hidden_apps_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.key }) { app ->
                        val checked = app.key in selected
                        val toggle = { selected = if (checked) selected - app.key else selected + app.key }
                        AppRow(app, Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { toggle() })) {
                            Checkbox(checked = checked, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onHide(selected) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.hidden_apps_hide_selected))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
