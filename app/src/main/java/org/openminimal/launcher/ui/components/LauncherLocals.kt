package org.openminimal.launcher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppNotificationPreviews
import org.openminimal.launcher.data.NotificationPreview
import org.openminimal.launcher.data.NotificationPreviewAction
import org.openminimal.launcher.data.AppShortcutItem
import org.openminimal.launcher.data.AppShortcutRepository
import org.openminimal.launcher.data.CustomIconRef
import org.openminimal.launcher.data.IconPackRepository
import org.openminimal.launcher.data.NotificationDotAggregator
import org.openminimal.launcher.data.NotificationDotKey
import org.openminimal.launcher.system.AppLaunchSource

/** Active icon pack and per-app icon override configuration consumed by [AppIcon]. */
@Immutable
data class IconOverlayConfig(
    val iconPackPackage: String? = null,
    val iconPackMaskUnsupported: Boolean = true,
    val iconPackRevision: Long = 0,
    val perAppIcons: Map<String, CustomIconRef> = emptyMap(),
    /** Current local day of month (`1..31`), or `0` when unspecified; refreshes dynamic calendar icons at midnight. */
    val calendarDay: Int = 0,
    /** Themed icons: synthesize monochrome icons for apps that ship none (see [AppearanceSettings.synthesizeMonochromeIcons]). */
    val synthesizeMonochrome: Boolean = true,
)

/**
 * Active notification dot state consumed by [AppIcon], [AppTarget], and folders. Settings/access flags stay
 * static; the live per-package counts live in [counts] and are read through [rememberNotificationCount] /
 * [rememberFolderNotificationCount] so a notification update recomposes only the affected app or folder.
 */
@Stable
class NotificationDotConfig(
    val enabled: Boolean = false,
    val showCount: Boolean = false,
    private val counts: State<Map<String, Int>> = mutableStateOf(emptyMap()),
    /** Icon dots take their icon's dominant colour (Launcher3's dot colour) instead of the style's. */
    val iconTinted: Boolean = false,
) {
    internal fun countForKey(dotKey: String): Int =
        if (enabled) counts.value[dotKey] ?: 0 else 0

    fun countFor(packageName: String, profileSerial: Long? = null): Int =
        countForKey(NotificationDotKey.of(packageName, profileSerial))

    /** Unread total over the apps in a folder; 0 while dots are off (setting, access or Focus). */
    fun folderCount(apps: Iterable<AppEntry>): Int =
        if (enabled) NotificationDotAggregator.folderUnreadCount(apps, counts.value) else 0
}

/**
 * Dynamic clock icon state: the resolved clock package name (resolved off the main thread) and the current
 * minute stamp while the launcher is visible. Read through [minuteFor] inside a per-cell `derivedStateOf`
 * so non-clock icons never subscribe to minute ticks and never run PackageManager IPC during composition.
 */
@Stable
class ClockIconState(
    val clockPackage: State<String?> = mutableStateOf(null),
    val minute: State<Long> = mutableLongStateOf(0L),
) {
    fun minuteFor(packageName: String): Long =
        if (clockPackage.value == packageName) minute.value else 0L
}

val LocalIconPackRepository = staticCompositionLocalOf<IconPackRepository?> { null }
val LocalAppShortcutRepository = staticCompositionLocalOf<AppShortcutRepository?> { null }
val LocalIconOverrides = staticCompositionLocalOf { IconOverlayConfig() }
val LocalClockIcon = staticCompositionLocalOf { ClockIconState() }
val LocalNotificationDots = staticCompositionLocalOf { NotificationDotConfig() }

/** [app]'s unread dot count, scoped via [derivedStateOf] so unrelated notifications never recompose this cell. */
@Composable
fun rememberNotificationCount(
    app: AppEntry?,
    config: NotificationDotConfig = LocalNotificationDots.current,
    enabled: Boolean = true,
): Int {
    val dotKey = if (enabled && config.enabled && app != null && !app.isShortcut) {
        NotificationDotKey.of(app.packageName, app.profileSerial)
    } else null
    val count = remember(config, dotKey) {
        derivedStateOf { if (dotKey != null) config.countForKey(dotKey) else 0 }
    }
    return count.value
}

/** Unread total across [apps], scoped via [derivedStateOf] so unrelated notifications never recompose this folder. */
@Composable
fun rememberFolderNotificationCount(
    apps: List<AppEntry>,
    config: NotificationDotConfig = LocalNotificationDots.current,
    enabled: Boolean = true,
): Int {
    val count = remember(config, apps, enabled) {
        derivedStateOf { if (enabled && config.enabled) config.folderCount(apps) else 0 }
    }
    return count.value
}

/**
 * Opt-in notification previews. [enabled] changes only with the setting, access or Focus, so the local itself is
 * static; the content lives in [previews], read through [rememberNotificationPreviews] so a new notification
 * recomposes only the rows and popups of its own app.
 */
@Stable
class NotificationPreviewConfig(
    val enabled: Boolean = false,
    private val previews: State<Map<String, AppNotificationPreviews>> = mutableStateOf(emptyMap()),
    val open: (AppEntry, NotificationPreview, AppLaunchSource?) -> Unit = { _, _, _ -> },
    val dismiss: (NotificationPreview) -> Unit = {},
    val runAction: (NotificationPreviewAction) -> Unit = {},
) {
    fun previewsFor(dotKey: String): AppNotificationPreviews? = if (enabled) previews.value[dotKey] else null
}

val LocalNotificationPreviews = staticCompositionLocalOf { NotificationPreviewConfig() }

/** [app]'s previews, or null when previews are off, [app] is a pinned shortcut, or it has no notifications. */
@Composable
fun rememberNotificationPreviews(app: AppEntry?): AppNotificationPreviews? {
    val config = LocalNotificationPreviews.current
    val dotKey = app?.takeIf { config.enabled && !it.isShortcut }?.let { NotificationDotKey.of(it.packageName, it.profileSerial) }
    val previews = remember(config, dotKey) { derivedStateOf { dotKey?.let(config::previewsFor) } }
    return previews.value
}
val LocalOnShortcutLaunch = staticCompositionLocalOf<(AppShortcutItem, AppLaunchSource?) -> Unit> { { _, _ -> } }

/**
 * Lets a shortcut in an app's popup be dragged out and pinned where it is dropped, as on Launcher3. The popup is
 * its own window, so its positions go through the screen: [screenToRoot] turns them into the launcher's root
 * pixels, which the home drag works in. Null while the active home cannot take a dragged shortcut.
 */
@Immutable
class ShortcutDragSource(
    val screenToRoot: (Offset) -> Offset,
    val dragOf: (AppShortcutItem) -> AppDrag?,
    val pinToHome: (AppShortcutItem) -> Boolean,
)

val LocalShortcutDrag = staticCompositionLocalOf<ShortcutDragSource?> { null }

/** True when Reduce motion is on in Settings or animations are off system-wide. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Current device smallest screen width in dp, reactive to foldable fold/unfold configuration changes.
 * Falls back to the live window container size when `smallestScreenWidthDp` is undefined (`<= 0`).
 */
@Composable
fun rememberSmallestWidthDp(): Int {
    val sw = LocalConfiguration.current.smallestScreenWidthDp
    if (sw > 0) return sw
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    return with(density) { minOf(size.width, size.height).toDp().value.toInt() }
}
