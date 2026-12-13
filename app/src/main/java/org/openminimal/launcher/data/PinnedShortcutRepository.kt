package org.openminimal.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import android.util.DisplayMetrics
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

/**
 * The launcher's pinned deep shortcuts, as Launcher3's `ShortcutRequest`/`PinRequestHelper` handle them: the
 * shortcuts this launcher pinned (`FLAG_MATCH_PINNED`) in every profile, their icons, launching, and keeping the
 * pinned set equal to what the homes show (`LauncherApps.pinShortcuts`). Icons are also kept on disk so a shortcut
 * Android stops reporting can still be drawn, greyed out, until the user removes it.
 *
 * Everything fails quietly while OpenMinimal is not the default home app: Android then denies shortcut access.
 */
class PinnedShortcutRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshes = Channel<Unit>(Channel.CONFLATED)
    private val pinChanges = Channel<Map<String, Set<String>>>(Channel.UNLIMITED)
    private val iconDir by lazy { File(context.filesDir, "pinned_shortcut_icons") }

    @Volatile
    private var infos: Map<String, ShortcutInfo> = emptyMap()
    @Volatile
    private var loaded: Map<String, LiveShortcut> = emptyMap()

    /** Pins just made, shown as live until Android's next report includes them (or [EXPECT_MILLIS] pass). */
    private val expected = java.util.concurrent.ConcurrentHashMap<String, Pair<LiveShortcut, Long>>()
    private val _live = MutableStateFlow<Map<String, LiveShortcut>>(emptyMap())

    /** Pinned shortcuts Android reports, keyed by [PinnedShortcutKey]. */
    val live: StateFlow<Map<String, LiveShortcut>> = _live.asStateFlow()

    init {
        scope.launch {
            while (true) {
                select<Unit> {
                    // Android replaces the whole set, so apply edits in the order the home made them.
                    pinChanges.onReceive { changes ->
                        for ((owner, ids) in changes) {
                            val packageName = owner.substringBefore('#')
                            val serial = owner.substringAfter('#', "").toLongOrNull()
                            val handle = handleFor(serial) ?: continue
                            runCatching { launcherApps.pinShortcuts(packageName, ids.toList(), handle) }
                        }
                        load()
                    }
                    refreshes.onReceive { load() }
                }
            }
        }
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
            override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
            override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
            override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) = refresh()
        }
        runCatching { launcherApps.registerCallback(callback, Handler(Looper.getMainLooper())) }
        refresh()
    }

    fun refresh() {
        refreshes.trySend(Unit)
    }

    private fun load() {
        if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return
        val myUser = Process.myUserHandle()
        val next = LinkedHashMap<String, ShortcutInfo>()
        for (handle in runCatching { userManager.userProfiles }.getOrDefault(listOf(myUser))) {
            val serial = if (handle == myUser) null else userManager.getSerialNumberForUser(handle).takeIf { it >= 0 } ?: continue
            val query = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            val shortcuts = runCatching { launcherApps.getShortcuts(query, handle) }.getOrNull() ?: continue
            for (info in shortcuts) {
                val key = keyOf(info, serial) ?: continue
                next[key] = info
            }
        }
        infos = next
        loaded = next.mapValues { (key, info) ->
            LiveShortcut(
                key = key,
                label = labelOf(info),
                enabled = info.isEnabled,
                disabledMessage = info.disabledMessage?.toString()?.takeIf { it.isNotBlank() },
                lastChanged = info.lastChangedTimestamp,
            )
        }
        publish()
    }

    @Synchronized
    private fun publish() {
        val now = SystemClock.elapsedRealtime()
        val snapshot = loaded
        expected.entries.removeIf { (key, value) -> key in snapshot || now - value.second > EXPECT_MILLIS }
        _live.value = snapshot + expected.mapValues { it.value.first }.filterKeys { it !in snapshot }
    }

    /**
     * Shows [key] as an enabled shortcut right away. Called when a pin is accepted or dropped, so the new icon is
     * not drawn disabled for the moment before Android reports it.
     */
    fun expect(key: String, label: String) {
        expected[key] = LiveShortcut(key, label) to SystemClock.elapsedRealtime()
        publish()
        refresh()
    }

    /** The key a shortcut of [info] gets on the home. */
    fun keyOf(info: ShortcutInfo, serial: Long? = serialOf(info.userHandle)): String? {
        if (serial == null && info.userHandle != Process.myUserHandle()) return null
        return runCatching { PinnedShortcutKey.encode(info.`package`, info.id, serial) }.getOrNull()
    }

    fun serialOf(handle: UserHandle): Long? =
        if (handle == Process.myUserHandle()) null else userManager.getSerialNumberForUser(handle).takeIf { it >= 0 }

    private fun handleFor(serial: Long?): UserHandle? =
        if (serial == null) Process.myUserHandle() else userManager.getUserForSerialNumber(serial)

    /**
     * Keeps exactly [changes]' ids pinned for each owner (`pkg#serial`), see [PinPlacement.pinChanges]. Android
     * replaces the launcher's pinned set of that package with the list, so a shortcut leaving the home unpins it.
     */
    fun applyPins(changes: Map<String, Set<String>>) {
        if (changes.isNotEmpty()) pinChanges.trySend(changes)
    }

    /** Starts the shortcut behind [key]; false when Android refuses (disabled, removed, profile off). */
    fun start(key: String, sourceBounds: Rect? = null, options: Bundle? = null): Boolean {
        val decoded = PinnedShortcutKey.decode(key) ?: return false
        val handle = handleFor(decoded.serial) ?: return false
        return runCatching {
            launcherApps.startShortcut(decoded.packageName, decoded.shortcutId, sourceBounds, options, handle)
        }.isSuccess
    }

    /** Shortcuts held in a popup drag, not pinned yet, so their icon can be drawn while they travel. */
    private val primed = java.util.concurrent.ConcurrentHashMap<String, ShortcutInfo>()

    fun prime(key: String, info: ShortcutInfo) {
        if (primed.size > MAX_PRIMED) primed.clear()
        primed[key] = info
    }

    /** The shortcut's own icon, live when Android reports it, otherwise the copy saved when it was last seen. */
    fun loadIcon(key: String): Drawable? {
        val info = infos[key] ?: primed[key]
        val density = context.resources.displayMetrics.densityDpi.takeIf { it > 0 } ?: DisplayMetrics.DENSITY_XHIGH
        val live = info?.let { runCatching { launcherApps.getShortcutIconDrawable(it, density) }.getOrNull() }
        if (live != null) {
            saveIcon(key, live)
            return live
        }
        val file = iconFile(key)
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()?.toDrawable(context.resources)
    }

    /** Saves [drawable] as [key]'s fallback icon. Called on accept, before Android may report the pin. */
    fun saveIcon(key: String, drawable: Drawable) {
        val file = iconFile(key)
        runCatching {
            val bitmap = createBitmap(ICON_PX, ICON_PX)
            val safe = drawable.constantState?.newDrawable()?.mutate() ?: drawable
            safe.setBounds(0, 0, ICON_PX, ICON_PX)
            safe.draw(Canvas(bitmap))
            iconDir.mkdirs()
            val temp = File(iconDir, file.name + ".tmp")
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!temp.renameTo(file)) temp.delete()
        }
    }

    /** Deletes saved icons of shortcuts no home shows any more. */
    fun pruneIcons(keep: Set<String>) {
        scope.launch {
            val wanted = keep.mapTo(HashSet()) { iconFile(it).name }
            iconDir.listFiles()?.forEach { if (it.name !in wanted) it.delete() }
        }
    }

    private fun iconFile(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return File(iconDir, digest.joinToString("") { "%02x".format(it) } + ".png")
    }

    companion object {
        private const val ICON_PX = 192
        private const val EXPECT_MILLIS = 15_000L
        private const val MAX_PRIMED = 16

        fun labelOf(info: ShortcutInfo): String =
            (info.shortLabel ?: info.longLabel)?.toString()?.trim().orEmpty()
    }
}
