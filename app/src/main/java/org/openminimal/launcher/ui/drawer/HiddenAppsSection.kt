package org.openminimal.launcher.ui.drawer

import org.openminimal.launcher.ui.components.MenuActions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openminimal.launcher.R
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.AppTarget
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.system.findHostActivity

/**
 * The locked Hidden apps section at the very end of the drawer. Tapping it asks for the fingerprint, face or
 * device PIN; once unlocked it lists the hidden apps (tap to open, hold for Unhide) until the drawer closes
 * or the launcher pauses. Hidden apps never appear anywhere else in the drawer, search or home.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HiddenAppsDrawerSection(
    state: UiState,
    vm: LauncherViewModel,
    colour: Color = LocalStyleTokens.current.drawerContentColor,
    showManage: Boolean = true,
) {
    val profiles by vm.workProfiles.collectAsStateWithLifecycle()
    val hiddenApps = remember(state.hiddenApps, profiles, state.settings.drawer.showPrivateSpace) {
        val profilesBySerial = profiles.associateBy { it.serial }
        state.hiddenApps.filter { app ->
            val serial = app.profileSerial ?: return@filter true
            val profile = profilesBySerial[serial] ?: return@filter false
            profile.kind != ProfileKind.PRIVATE || (!profile.paused && !app.profilePaused && state.settings.drawer.showPrivateSpace)
        }
    }
    val context = LocalContext.current
    val unlockTitle = stringResource(R.string.hidden_apps_unlock_title)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.lockHidden() }
    val unlocked = vm.hiddenUnlocked
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, enabled = !unlocked && (showManage || hiddenApps.isNotEmpty())) {
                    if (hiddenApps.isEmpty()) {
                        vm.openSettings(SettingsPage.HIDDEN_APPS)
                    } else {
                        context.findHostActivity()?.let { vm.unlockHidden(it, unlockTitle) }
                    }
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = colour.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.hidden_apps_title),
                    color = colour,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics { heading() },
                )
                if (!unlocked) {
                    Text(
                        stringResource(if (hiddenApps.isEmpty()) R.string.hidden_apps_none else R.string.hidden_apps_unlock),
                        color = colour.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                    )
                }
            }
            if (unlocked || showManage) {
                FlowRow(horizontalArrangement = Arrangement.End) {
                    if (unlocked) {
                        TextButton(
                            onClick = { vm.lockHidden(leavingSection = true) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.hidden_apps_lock), color = colour) }
                    }
                    if (showManage) {
                        TextButton(
                            onClick = { vm.openSettings(SettingsPage.HIDDEN_APPS) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.hidden_apps_manage), color = colour)
                        }
                    }
                }
            }
        }
        if (unlocked) {
            val unhideLabel = stringResource(R.string.action_unhide)
            hiddenApps.forEach { app ->
                val actions = remember(app, unhideLabel) {
                    MenuActions.of(
                        listOf(MenuAction(label = unhideLabel, icon = LauncherIcons.VisibilityOff, subject = app) { vm.unhide(app.key) }),
                    )
                }
                AppTarget(
                    onClick = {
                        vm.launch(app, it)
                        vm.closeDrawer()
                    },
                    actions = actions,
                    headerApp = app,
                    announceNotifications = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AppIcon(app, 36.dp, modifier = it, showNotificationDot = false)
                        Text(
                            app.label,
                            color = colour,
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
