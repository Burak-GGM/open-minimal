package org.openminimal.launcher

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.openminimal.launcher.data.OrientationPolicy
import org.openminimal.launcher.data.ScreenOrientationLock
import org.openminimal.launcher.ui.LauncherRoot
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.components.LocalAppShortcutRepository
import org.openminimal.launcher.ui.components.LocalIconPackRepository
import org.openminimal.launcher.ui.components.LocalIconRepository
import org.openminimal.launcher.widget.WidgetRuntime

class MainActivity : ComponentActivity() {
    private var allowPhoneRotation: Boolean = false
    private var lastConfigSignature: Triple<Int, Int, Int>? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Re-evaluate on unfold/fold or rotation so an unfolded foldable (>= 600dp) never stays locked to portrait.
        updateOrientationPolicy(newConfig)
        val signature = Triple(newConfig.orientation, newConfig.screenWidthDp, newConfig.screenHeightDp)
        if (lastConfigSignature != null && lastConfigSignature != signature) {
            // Cancel any in-flight drag across an orientation or screen-size change without losing launcher state.
            // The Vertical favorites drag holds its origin in the old window's pixels too, and only cancels by
            // itself when the change crosses the two-pane boundary.
            viewModel.homeDrag.cancel()
            viewModel.verticalFavoriteDrag.cancel()
        }
        lastConfigSignature = signature
        (application as LauncherApplication).appRepository.refresh()
    }

    override fun onResume() {
        super.onResume()
        updateOrientationPolicy(resources.configuration)
        (application as LauncherApplication).appRepository.refresh()
    }

    private val viewModel: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        updateOrientationPolicy(resources.configuration)
        lastConfigSignature = Triple(
            resources.configuration.orientation,
            resources.configuration.screenWidthDp,
            resources.configuration.screenHeightDp,
        )
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Keep the real wallpaper surface below Compose and compositor blur; a black window
        // background would hide it. The wallpaper theme retains FLAG_SHOW_WALLPAPER.
        window.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        val launcherApp = application as LauncherApplication
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launcherApp.settingsRepository.settings
                    .map { it.allowHomeRotation }
                    .distinctUntilChanged()
                    .collect { allow ->
                        allowPhoneRotation = allow
                        updateOrientationPolicy(resources.configuration)
                    }
            }
        }
        if (intent.action == PresetStoreActivity.ACTION_OPEN && savedInstanceState == null) {
            viewModel.openStoreFromIcon()
        }
        setContent {
            CompositionLocalProvider(
                LocalIconRepository provides launcherApp.iconRepository,
                LocalIconPackRepository provides launcherApp.iconPackRepository,
                LocalAppShortcutRepository provides launcherApp.shortcutRepository,
            ) {
                LauncherRoot(viewModel)
            }
        }
    }

    private fun updateOrientationPolicy(config: Configuration) {
        val sw = OrientationPolicy.effectiveSmallestWidthDp(
            smallestScreenWidthDp = config.smallestScreenWidthDp,
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
        )
        val desired = when (OrientationPolicy.lockFor(sw, allowPhoneRotation)) {
            ScreenOrientationLock.UNLOCKED -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientationLock.PORTRAIT_LOCKED -> ActivityInfo.SCREEN_ORIENTATION_NOSENSOR
        }
        if (requestedOrientation != desired) {
            requestedOrientation = desired
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home while we are already on top returns to the home surface.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.onHomeReselected()
        }
        if (intent.action == PresetStoreActivity.ACTION_OPEN) {
            viewModel.openStoreFromIcon()
        }
    }

    // Bind-consent and widget-configure screens return here. The coordinator is not tied to this
    // activity instance, so the result is handled the same way after process death.
    @Deprecated("ComponentActivity's own result API is deprecated; the platform widget host still needs request codes.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        WidgetRuntime.get(this).onActivityResult(this, requestCode, resultCode, data)
    }
}
