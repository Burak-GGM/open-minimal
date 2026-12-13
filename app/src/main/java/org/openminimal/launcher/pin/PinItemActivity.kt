package org.openminimal.launcher.pin

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import org.openminimal.launcher.LauncherApplication
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppProfileKey
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.PinOutcome
import org.openminimal.launcher.data.PinnedShortcutRepository
import org.openminimal.launcher.data.withPinnedShortcut
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LocalIconPackRepository
import org.openminimal.launcher.ui.components.LocalIconRepository
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.LauncherTheme
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetCoordinator
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetRuntime

/**
 * Confirms a pin request from another app, over that app: `ShortcutManager.requestPinShortcut` (Chrome's "Add to
 * Home screen", a Maps route) and `AppWidgetManager.requestPinAppWidget` (an app's own "Add widget" button).
 * Ported from Launcher3's `AddItemActivity` and `PinRequestHelper`: a sheet in the current style shows what will
 * be added; "Add to home screen" accepts the request and places the item the way Launcher3's `ItemInstallQueue`
 * does (first free Classic grid cell, or the end of the Vertical favorites; widgets go through
 * [WidgetCoordinator.startPinned]). Leaving without accepting rejects the request.
 */
class PinItemActivity : ComponentActivity() {
    private val launcherApp get() = application as LauncherApplication
    private var request: LauncherApps.PinItemRequest? = null

    /** A widget id waiting on the system bind screen; survives recreation. */
    private var pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingWidgetId = savedInstanceState?.getInt(STATE_PENDING_WIDGET, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val launcherApps = getSystemService(LauncherApps::class.java)
        val pin = runCatching { launcherApps.getPinItemRequest(intent) }.getOrNull()
        if (pin == null || !pin.isValid) {
            finish()
            return
        }
        request = pin
        // The bind screen is showing; its result decides, so no sheet.
        if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) return
        val preview = when (pin.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> pin.shortcutInfo?.let(::shortcutPreview)
            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> pin.getAppWidgetProviderInfo(this)?.let(::widgetPreview)
            else -> null
        }
        if (preview == null) {
            finish()
            return
        }
        setContent {
            val settings by launcherApp.settingsRepository.settings.collectAsState(initial = null)
            val current = settings ?: return@setContent
            LauncherTheme(current.style, current.themeMode, current.reduceTransparency, current.appearance) {
                CompositionLocalProvider(
                    LocalIconRepository provides launcherApp.iconRepository,
                    LocalIconPackRepository provides launcherApp.iconPackRepository,
                ) {
                    PinSheet(preview, onAdd = { confirm(pin) }, onCancel = ::finish)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PENDING_WIDGET, pendingWidgetId)
    }

    override fun onDestroy() {
        if (isFinishing && pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val id = pendingWidgetId
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            cancelWidget(id)
        }
        super.onDestroy()
    }

    /** True once Add was tapped: a second tap must not accept the request twice. */
    private var confirming = false

    private fun confirm(pin: LauncherApps.PinItemRequest) {
        if (confirming) return
        confirming = true
        if (!pin.isValid) return finishWith(R.string.pin_failed)
        when (pin.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> pin.shortcutInfo?.let { acceptShortcut(pin, it) }
                ?: finishWith(R.string.pin_failed)
            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> pin.getAppWidgetProviderInfo(this)?.let { startWidget(pin, it) }
                ?: finishWith(R.string.pin_failed)
        }
    }

    // region shortcuts

    private fun shortcutPreview(info: ShortcutInfo): PinPreview? {
        val pinned = launcherApp.pinnedShortcuts
        val serial = pinned.serialOf(info.userHandle)
        val key = pinned.keyOf(info, serial) ?: return null
        // The shortcut is not pinned yet, so its icon comes from the request.
        pinned.prime(key, info)
        val label = PinnedShortcutRepository.labelOf(info).ifEmpty { return null }
        return PinPreview.Shortcut(
            title = label,
            appLabel = appLabel(info.`package`, info.userHandle),
            entry = AppEntry(
                key = key,
                packageName = info.`package`,
                label = label,
                isSystem = true,
                iconRevision = info.lastChangedTimestamp * 31,
                profileSerial = serial,
            ),
        )
    }

    private fun acceptShortcut(pin: LauncherApps.PinItemRequest, info: ShortcutInfo) {
        val pinned = launcherApp.pinnedShortcuts
        val key = pinned.keyOf(info) ?: return finishWith(R.string.pin_failed)
        val label = PinnedShortcutRepository.labelOf(info)
        val settingsRepository = launcherApp.settingsRepository
        val runtime = WidgetRuntime.get(this)
        runtime.scope.launch {
            var message = R.string.pin_failed
            try {
                runtime.coordinator.withPinPlacementWidgets { widgetRects ->
                    settingsRepository.update { current ->
                        if (isFinishing || isDestroyed) return@update current
                        if (current.lockHomeLayout) {
                            message = R.string.home_layout_locked_message
                            return@update current
                        }
                        val result = current.withPinnedShortcut(key, label, HomePinTargets.classicContext(current, widgetRects))
                        if (result.outcome == PinOutcome.NO_ROOM) {
                            message = R.string.pin_no_room
                            return@update current
                        }
                        // Validate space and accept against the same settings snapshot we will persist.
                        if (!runCatching { pin.accept() }.getOrDefault(false)) return@update current
                        pinned.expect(key, label)
                        message = R.string.pin_added
                        result.settings
                    }
                }
            } catch (_: IOException) {
                message = R.string.pin_failed
            }
            if (!isFinishing && !isDestroyed) finishWith(message)
            if (message == R.string.pin_added) {
                val app = launcherApp
                withContext(Dispatchers.IO) {
                    runCatching {
                        app.getSystemService(LauncherApps::class.java).getShortcutIconDrawable(info, app.resources.displayMetrics.densityDpi)
                    }.getOrNull()?.let { pinned.saveIcon(key, it) }
                }
            }
        }
    }

    // endregion

    // region widgets

    private fun widgetPreview(info: AppWidgetProviderInfo): PinPreview {
        val dpi = resources.displayMetrics.densityDpi
        return PinPreview.Widget(
            title = info.loadLabel(packageManager).orEmpty(),
            appLabel = appLabel(info.provider.packageName, info.profile),
            image = { runCatching { (info.loadPreviewImage(this, dpi) ?: info.loadIcon(this, dpi))?.let(::rasterize) }.getOrNull() },
        )
    }

    private fun providerKey(info: AppWidgetProviderInfo): String? {
        val serial = if (info.profile == Process.myUserHandle()) null
        else getSystemService(UserManager::class.java).getSerialNumberForUser(info.profile).takeIf { it >= 0 } ?: return null
        return AppProfileKey.encode(info.provider.flattenToString(), serial)
    }

    private fun startWidget(pin: LauncherApps.PinItemRequest, info: AppWidgetProviderInfo) {
        val runtime = WidgetRuntime.get(this)
        val provider = providerKey(info) ?: return finishWith(R.string.pin_failed)
        runtime.scope.launch {
            val settings = launcherApp.settingsRepository.settings.first()
            if (settings.lockHomeLayout) {
                if (!isFinishing && !isDestroyed) finishWith(R.string.home_layout_locked_message)
                return@launch
            }
            val widgets = runtime.store.read().placements
            val metrics = resources.configuration
            val start = if (settings.layoutMode == LayoutMode.VERTICAL) {
                runtime.coordinator.startPinned(
                    provider,
                    HomePinTargets.verticalWidgetGrid(metrics.screenWidthDp.toFloat()),
                    VerticalWidgets.PAGE,
                )
            } else {
                val grid = HomePinTargets.classicWidgetGrid(settings, metrics.screenWidthDp.toFloat(), metrics.screenHeightDp.toFloat())
                runtime.coordinator.startPinned(
                    provider,
                    grid,
                    page = 0,
                    occupiedExtra = HomePinTargets.classicIconRects(settings, grid.columns, grid.rows, widgets),
                    maxPages = WidgetGrid.MAX_PAGES,
                )
            }
            when (start) {
                is WidgetCoordinator.PinStart.Bound -> acceptWidget(pin, start.appWidgetId)
                is WidgetCoordinator.PinStart.NeedsConsent -> {
                    if (isFinishing || isDestroyed) cancelWidget(start.appWidgetId)
                    else requestBind(info, start.appWidgetId)
                }
                // The coordinator reported why (no room, busy) to the home; say it here too, over the app.
                WidgetCoordinator.PinStart.Failed -> finishWith(R.string.pin_failed)
            }
        }
    }

    /** Launcher3's `AppWidgetHost.startBindFlow`: Android asks the user to let this launcher show the widget. */
    private fun requestBind(info: AppWidgetProviderInfo, appWidgetId: Int) {
        pendingWidgetId = appWidgetId
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        val started = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_BIND)
        }.isSuccess
        if (!started) {
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            cancelWidget(appWidgetId)
            finishWith(R.string.pin_failed)
        }
    }

    @Deprecated("ComponentActivity's own result API is deprecated; the bind screen still needs a request code.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_BIND) return
        val id = pendingWidgetId
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val pin = request
        if (resultCode == RESULT_OK && pin != null && pin.isValid) {
            WidgetRuntime.get(this).scope.launch { acceptWidget(pin, id) }
        } else {
            cancelWidget(id)
            finish()
        }
    }

    /** Launcher3's `acceptWidget`: the request learns the bound id, then the widget is placed. */
    private suspend fun acceptWidget(pin: LauncherApps.PinItemRequest, appWidgetId: Int) {
        val locked = launcherApp.settingsRepository.settings.first().lockHomeLayout
        val accepted = WidgetRuntime.get(this).coordinator.finishPinned(appWidgetId) {
            !locked && !isFinishing && !isDestroyed && runCatching {
                pin.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId) })
            }.getOrDefault(false)
        }
        if (!isFinishing && !isDestroyed) {
            finishWith(when {
                locked -> R.string.home_layout_locked_message
                accepted -> R.string.pin_added
                else -> R.string.pin_failed
            })
        }
    }

    private fun cancelWidget(appWidgetId: Int) {
        val runtime = WidgetRuntime.get(this)
        runtime.scope.launch { runtime.coordinator.finishPinned(appWidgetId) }
    }

    // endregion

    private fun appLabel(packageName: String, user: android.os.UserHandle): String = runCatching {
        getSystemService(LauncherApps::class.java).getApplicationInfo(packageName, 0, user).loadLabel(packageManager).toString()
    }.getOrDefault(packageName)

    private fun finishWith(message: Int) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private companion object {
        const val REQUEST_BIND = 0x0B01
        const val STATE_PENDING_WIDGET = "pending_widget_id"
        const val MAX_PREVIEW_PX = 512

        fun rasterize(drawable: android.graphics.drawable.Drawable): ImageBitmap {
            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
            val scale = minOf(1f, MAX_PREVIEW_PX.toFloat() / maxOf(w, h))
            return drawable.toBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1)).asImageBitmap()
        }
    }
}

/** What the confirmation sheet shows. */
private sealed interface PinPreview {
    val title: String
    val appLabel: String

    data class Shortcut(override val title: String, override val appLabel: String, val entry: AppEntry) : PinPreview

    class Widget(override val title: String, override val appLabel: String, val image: () -> ImageBitmap?) : PinPreview
}

/** The confirmation sheet: a preview card in the current style, then Cancel and Add to home screen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PinSheet(preview: PinPreview, onAdd: () -> Unit, onCancel: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)
    ModalBottomSheet(
        onDismissRequest = onCancel,
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = shape,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
    ) {
        FrostedSheetContent {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(if (preview is PinPreview.Widget) R.string.pin_widget_title else R.string.pin_shortcut_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.semantics { heading() },
                )
                val cardShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 18.dp))
                val spoken = stringResource(R.string.pin_preview_description, preview.title, preview.appLabel)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(tokens.settingsCardContainer, cardShape)
                        .clearAndSetSemantics { contentDescription = spoken }
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (preview) {
                        is PinPreview.Shortcut -> AppIcon(preview.entry, 64.dp, showNotificationDot = false)
                        is PinPreview.Widget -> {
                            val image by produceState<ImageBitmap?>(null, preview) {
                                value = withContext(Dispatchers.Default) { preview.image() }
                            }
                            Box(Modifier.fillMaxWidth().heightIn(min = 72.dp, max = 220.dp), contentAlignment = Alignment.Center) {
                                image?.let {
                                    Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.heightIn(max = 220.dp))
                                }
                            }
                        }
                    }
                    Text(
                        preview.title,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        preview.appLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.onContainer.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = onAdd,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.pin_add_action)) }
                }
            }
        }
    }
}
