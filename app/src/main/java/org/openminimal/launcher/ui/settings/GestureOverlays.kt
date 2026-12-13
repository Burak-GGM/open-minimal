package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * One-time explanation for the double-tap Lock screen gesture when its accessibility service is off.
 * Hosted above home so it appears over the home screen where the gesture was made; it never repeats.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureOverlays(vm: LauncherViewModel) {
    if (vm.showNotificationExplanation) {
        AlertDialog(
            onDismissRequest = vm::dismissNotificationExplanation,
            title = { Text(stringResource(R.string.notification_access_title)) },
            text = { Text(stringResource(R.string.notification_disclosure), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = vm::confirmNotificationExplanation) { Text(stringResource(R.string.access_continue)) }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissNotificationExplanation) { Text(stringResource(R.string.action_not_now)) }
            },
        )
    }
    if (!vm.showLockExplanation) return
    val tokens = LocalStyleTokens.current
    ModalBottomSheet(
        onDismissRequest = vm::dismissLockExplanation,
        containerColor = tokens.sheetColorFallback,
        shape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.gesture_lock_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.gesture_lock_sheet_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = vm::openAccessibilitySettings, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.gesture_lock_sheet_open))
            }
            TextButton(onClick = vm::dismissLockExplanation, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.gesture_lock_sheet_dismiss))
            }
        }
    }
}
