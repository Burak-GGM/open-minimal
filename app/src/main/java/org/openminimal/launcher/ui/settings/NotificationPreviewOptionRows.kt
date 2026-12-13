package org.openminimal.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.data.LauncherSettings

/**
 * The opt-in for notification previews, shared by Icons (beside the dots) and the Vertical home. Its summary
 * always says what is read and that it stays in memory, because turning it on changes what the launcher sees.
 */
@Composable
internal fun NotificationPreviewsOptionRow(settings: LauncherSettings, vm: LauncherViewModel) {
    val on = settings.appearance.showNotificationPreviews && vm.hasNotificationAccess
    SwitchRow(
        title = stringResource(R.string.notification_previews_title),
        summary = stringResource(
            when {
                on -> R.string.notification_previews_summary_on
                vm.hasNotificationAccess -> R.string.notification_previews_summary_off
                else -> R.string.notification_previews_summary_needs_access
            },
        ),
        checked = on,
        onCheckedChange = { enable ->
            vm.requestNotificationFeature(enable) { it.copy(appearance = it.appearance.copy(showNotificationPreviews = enable)) }
        },
    )
}

@Composable
internal fun IconTintedDotsOptionRow(settings: LauncherSettings, vm: LauncherViewModel, enabled: Boolean) {
    SwitchRow(
        title = stringResource(R.string.icon_tinted_dots_title),
        summary = stringResource(R.string.icon_tinted_dots_summary),
        checked = settings.appearance.iconTintedDots,
        onCheckedChange = { tinted -> vm.update { it.copy(appearance = it.appearance.copy(iconTintedDots = tinted)) } },
        enabled = enabled,
    )
}
