package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppProfileKey
import org.openminimal.launcher.data.RestoredWidgetRow
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.RestoredWidgetStatus
import org.openminimal.launcher.data.WidgetBackupMetadata
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.widgets.ResolvedRestoredProvider
import org.openminimal.launcher.ui.widgets.rememberResolvedProviders
import org.openminimal.launcher.widget.WidgetRuntime

/**
 * The widgets a backup restore could not bring back. Android never rebinds another host's widget id silently,
 * so each missing widget is a dashed placeholder card: one tap runs the system bind permission and the widget's
 * own setup screen, and the card turns into a "set up" row when the widget appears on the home.
 */
@Composable
internal fun RestoredWidgetRows(setup: RestoredWidgetSetup, vm: LauncherViewModel) {
    val context = LocalContext.current
    val runtime = remember(context) { WidgetRuntime.get(context) }
    val classic by runtime.coordinator.state.collectAsStateWithLifecycle()
    val vertical by runtime.coordinator.verticalState.collectAsStateWithLifecycle()
    val rows = remember(setup, classic, vertical) {
        setup.rows((classic.items + vertical.items).map { it.placement })
    }
    // The same resolver the home placeholders use, so a card is disabled ("App not installed") exactly when the
    // placeholder is, and both turn into "Tap to set up" together once the provider's app is installed.
    val uiState by vm.state.collectAsStateWithLifecycle()
    val providers = remember(rows) {
        rows.filter { it.status == RestoredWidgetStatus.NEEDS_SETUP }.map { it.action.widget.provider }.distinct()
    }
    val resolved = rememberResolvedProviders(
        providers = providers,
        allApps = uiState?.allApps.orEmpty(),
        refreshKey = vm.widgetProviderRevision to (classic to vertical),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            when (row.status) {
                RestoredWidgetStatus.NEEDS_SETUP -> SetupPlaceholderCard(
                    row,
                    resolved = resolved[row.action.widget.provider],
                    onSetUp = { activity -> vm.setUpRestoredWidget(row.entryId, activity) },
                    onDismiss = { vm.dismissRestoredWidgetById(row.entryId) },
                )
                RestoredWidgetStatus.MOVE_EXISTING -> RestoredWidgetText(
                    stringResource(R.string.backup_widget_move, restoredWidgetLabel(row.action.widget)),
                    row.action.widget,
                )
                RestoredWidgetStatus.SET_UP -> Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.backup_widget_set_up, restoredWidgetLabel(row.action.widget)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupPlaceholderCard(
    row: RestoredWidgetRow,
    resolved: ResolvedRestoredProvider?,
    onSetUp: (android.app.Activity) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val activity = androidx.activity.compose.LocalActivity.current
    val outline = tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline
    val corner = minOf(tokens.settingsCardCorner, 20.dp)
    val widget = row.action.widget
    val loading = resolved == null
    val installed = resolved?.installed == true
    val name = resolved?.liveLabel?.takeIf { it.isNotBlank() } ?: restoredWidgetLabel(widget)
    val title = if (installed || loading) stringResource(R.string.backup_widget_tap_to_set_up, name) else name
    val position = restoredWidgetPosition(widget)
    val state = if (!loading && !installed) stringResource(R.string.widget_restored_app_missing) else null
    val dismissLabel = stringResource(R.string.backup_widget_dismiss)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = outline,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(corner.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            }
            .heightIn(min = 72.dp)
            .alpha(if (installed || loading) 1f else 0.6f)
            .clickable(role = Role.Button, enabled = installed && activity != null) { activity?.let(onSetUp) }
            .semantics(mergeDescendants = true) {
                // One announcement: widget, where it sat, and why it cannot be set up yet.
                contentDescription = listOfNotNull(title, position, state).joinToString(". ")
                if (!installed) disabled()
                customActions = listOf(CustomAccessibilityAction(dismissLabel) { onDismiss(); true })
            }
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                position,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state != null) {
                Text(
                    state,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(dismissLabel) }
    }
}

@Composable
private fun RestoredWidgetText(title: String, widget: WidgetBackupMetadata) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Text(restoredWidgetPosition(widget), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun restoredWidgetLabel(widget: WidgetBackupMetadata): String {
    val profile = AppProfileKey.decode(widget.provider)
    val name = widget.label ?: profile?.component ?: widget.provider
    return profile?.serial?.let { stringResource(R.string.backup_widget_profile, name, it) } ?: name
}

@Composable
private fun restoredWidgetPosition(widget: WidgetBackupMetadata): String =
    if (widget.isVertical) {
        stringResource(R.string.backup_widget_vertical_position, widget.y + 1, widget.spanY)
    } else {
        stringResource(R.string.backup_widget_grid_position, widget.page + 1, widget.y + 1, widget.x + 1, widget.spanX, widget.spanY)
    }
