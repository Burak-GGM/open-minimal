package org.openminimal.launcher.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import org.openminimal.launcher.system.HomeRole
import org.openminimal.launcher.ui.LauncherViewModel

/**
 * Returns a function that asks Android to make OpenMinimal the default home app.
 * [onResult] runs after the system dialog closes, whatever the user chose.
 */
@Composable
fun rememberHomeRoleRequester(vm: LauncherViewModel, onResult: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val currentOnResult = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshHomeRole()
        currentOnResult.value()
    }
    return {
        // Role ownership may have changed while DataStore was saving setup.
        if (HomeRole.isHeld(context)) {
            vm.refreshHomeRole()
            currentOnResult.value()
        } else {
            launcher.launch(HomeRole.requestIntent(context))
        }
    }
}
