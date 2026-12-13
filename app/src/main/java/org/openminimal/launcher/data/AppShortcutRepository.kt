package org.openminimal.launcher.data

import org.openminimal.launcher.system.HomeRole
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.UserManager
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import android.os.Process
import android.os.UserHandle
import android.util.DisplayMetrics
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.launchOptions

/** A single dynamic or manifest shortcut shown in an app's long-press context menu. */
@Immutable
data class AppShortcutItem(
    val id: String,
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val info: ShortcutInfo,
    val appLabel: String = packageName,
    val appKey: String = "",
)

/**
 * Queries and launches Android app shortcuts via [LauncherApps].
 * Gracefully returns empty results whenever OpenMinimal is not the default home app
 * or when the OS denies shortcut host access.
 */
class AppShortcutRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val user: UserHandle = Process.myUserHandle()
    private val userManager = context.getSystemService(UserManager::class.java)

    suspend fun loadShortcuts(app: AppEntry, maxCount: Int = MAX_SHORTCUTS): List<AppShortcutItem> =
        withContext(Dispatchers.Default) {
            if (maxCount <= 0) return@withContext emptyList()
            val hasPermission = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
            if (!hasPermission) return@withContext emptyList()

            // A pinned shortcut on the home shows its app's shortcuts, as on Launcher3.
            val decoded = AppProfileKey.decode(app.key)
            val pinned = if (decoded == null) PinnedShortcutKey.decode(app.key) ?: return@withContext emptyList() else null
            val serial = decoded?.serial ?: pinned?.serial
            val handle = if (serial == null) user else userManager.getUserForSerialNumber(serial)
                ?: return@withContext emptyList()
            if (app.profilePaused) return@withContext emptyList()
            val component = decoded?.component?.let(ComponentName::unflattenFromString)
            val rawShortcuts = queryShortcuts(app.packageName, component, handle)
                .ifEmpty { if (component != null) queryShortcuts(app.packageName, null, handle) else emptyList() }

            if (rawShortcuts.isEmpty()) return@withContext emptyList()

            val densityDpi = context.resources.displayMetrics.densityDpi.takeIf { it > 0 }
                ?: DisplayMetrics.DENSITY_XHIGH

            rawShortcuts
                .asSequence()
                .filter { it.isEnabled }
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<ShortcutInfo>({ it.isDynamic }, { it.rank }),
                )
                .mapNotNull { info ->
                    val label = (info.shortLabel ?: info.longLabel)?.toString()?.trim().orEmpty()
                    if (label.isEmpty()) return@mapNotNull null
                    val drawable = runCatching {
                        launcherApps.getShortcutIconDrawable(info, densityDpi)
                    }.getOrNull()
                    AppShortcutItem(
                        id = info.id,
                        packageName = info.`package`,
                        label = label,
                        icon = drawable?.let { renderShortcutIcon(it) },
                        info = info,
                        appLabel = app.label,
                        appKey = app.key,
                    )
                }
                .take(maxCount)
                .toList()
        }

    /** One LauncherApps query per accessible profile, limited before loading any shortcut icons. */
    suspend fun search(apps: List<AppEntry>, query: String): List<AppShortcutItem> = withContext(Dispatchers.Default) {
        if (!runCatching { HomeRole.isHeld(context) && launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) {
            return@withContext emptyList()
        }
        val results = ArrayList<AppShortcutItem>()
        val density = context.resources.displayMetrics.densityDpi
        for ((serial, entries) in apps.filterNot { it.profilePaused }.groupBy { it.profileSerial }) {
            coroutineContext.ensureActive()
            val handle = if (serial == null) user else userManager.getUserForSerialNumber(serial) ?: continue
            val byPackage = entries.groupBy { it.packageName }
            for (info in queryShortcuts(null, null, handle).sortedBy { it.rank }) {
                coroutineContext.ensureActive()
                if (!info.isEnabled) continue
                val owners = byPackage[info.`package`] ?: continue
                val owner = owners.firstOrNull {
                    AppProfileKey.decode(it.key)?.component == info.activity?.flattenToString()
                } ?: owners.first()
                val label = (info.shortLabel ?: info.longLabel)?.toString()?.trim().orEmpty()
                if (label.isEmpty() || !AppSearch.matches(label, query)) continue
                val drawable = runCatching { launcherApps.getShortcutIconDrawable(info, density) }.getOrNull()
                results += AppShortcutItem(info.id, info.`package`, label, drawable?.let(::renderShortcutIcon), info,
                    owner.label, owner.key)
                if (results.size >= 20) return@withContext results
            }
        }
        results
    }

    fun startShortcut(item: AppShortcutItem, source: AppLaunchSource?, reduceMotion: Boolean): Boolean = runCatching {
        launcherApps.startShortcut(item.info, source?.bounds, launchOptions(context, source, reduceMotion))
    }.isSuccess

    private fun queryShortcuts(packageName: String?, activity: ComponentName?, handle: UserHandle): List<ShortcutInfo> =
        runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                if (packageName != null) setPackage(packageName)
                if (activity != null) setActivity(activity)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
                )
            }
            launcherApps.getShortcuts(query, handle).orEmpty()
        }.getOrDefault(emptyList())

    private fun renderShortcutIcon(drawable: Drawable): ImageBitmap {
        val size = ICON_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val safe = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        val iw = safe.intrinsicWidth
        val ih = safe.intrinsicHeight
        if (iw > 0 && ih > 0 && iw != ih) {
            val scale = size.toFloat() / maxOf(iw, ih)
            val w = (iw * scale).roundToInt().coerceAtLeast(1)
            val h = (ih * scale).roundToInt().coerceAtLeast(1)
            val left = (size - w) / 2
            val top = (size - h) / 2
            safe.setBounds(left, top, left + w, top + h)
        } else {
            safe.setBounds(0, 0, size, size)
        }
        safe.draw(canvas)
        return bitmap.asImageBitmap()
    }

    companion object {
        const val MAX_SHORTCUTS = 4
        private const val ICON_PX = 96
    }
}
