package org.openminimal.launcher.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.os.UserManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.receiveAsFlow
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.launchOptions

/** Cache-busting revision of an app's icon: changes whenever the package is updated. */
object IconRevision {
    /** The package's last update time when known and positive, else the APK's modification time, else 0. */
    fun of(lastUpdateTime: Long?, apkModified: Long): Long =
        lastUpdateTime?.takeIf { it > 0L } ?: apkModified.coerceAtLeast(0L)
}

/** What kind of secondary profile a [UserHandle] is. Only [WORK] and [PRIVATE] get their own drawer tab. */
enum class ProfileKind {
    WORK,
    /** Android 15+ private space: locking and unlocking always needs the user's credential. */
    PRIVATE,
    /** App clones (for example a second messaging account). Shown with personal apps and never paused here. */
    CLONE;

    companion object {
        /** Maps a [android.os.UserManager] user type. Unknown or missing types are treated as work profiles. */
        fun fromUserType(userType: String?): ProfileKind = when (userType) {
            "android.os.usertype.profile.PRIVATE" -> PRIVATE
            "android.os.usertype.profile.CLONE" -> CLONE
            else -> WORK
        }
    }
}

data class AppProfile(val serial: Long, val user: UserHandle, val paused: Boolean, val kind: ProfileKind = ProfileKind.WORK)

/** Enumerates accessible profiles and launches every activity with its owning UserHandle. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val user: UserHandle = Process.myUserHandle()
    private val userManager = context.getSystemService(UserManager::class.java)
    private val _workProfiles = MutableStateFlow<List<AppProfile>>(emptyList())
    val workProfiles = _workProfiles.asStateFlow()
    @Volatile private var previousEntries: List<AppEntry> = emptyList()

    @Volatile
    private var activities: Map<String, LauncherActivityInfo> = emptyMap()

    /** Cached (sourceDir, revision) per personal package so no-op refreshes skip per-package PackageManager IPCs. */
    private val revisionCache = ConcurrentHashMap<String, Pair<String?, Long>>()

    private val refreshSignals = Channel<Unit>(Channel.CONFLATED)
    private val _packageChanges = MutableSharedFlow<String?>(extraBufferCapacity = 16)
    /** Emits changed package names (or null for bulk changes) so icon packs and caches can invalidate. */
    val packageChanges: SharedFlow<String?> = _packageChanges.asSharedFlow()

    /** Packages Android reported as added that the next load has not resolved yet; see [newApps]. */
    private val pendingAdds: MutableSet<AddedPackage> = ConcurrentHashMap.newKeySet()
    private val newAppKeys = Channel<List<String>>(Channel.UNLIMITED)

    /**
     * Keys of apps that were newly installed, in the order they appeared. Buffered, so an install that
     * happens while the launcher is in the background is delivered when the view model collects again.
     * Updates and re-enabled apps never show up here, see [NewAppPlacement.newKeys].
     */
    val newApps: Flow<List<String>> = newAppKeys.receiveAsFlow()

    private val removals = Channel<RemovedPackage>(Channel.UNLIMITED)
    internal val removedPackages: Flow<RemovedPackage> = removals.receiveAsFlow()

    init {
        // The app list only listens while the home is on screen, but an install usually happens while it is
        // not. This listener lives as long as the process, so the next load still knows which packages are new.
        launcherApps.registerCallback(
            object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) {
                    revisionCache.remove(packageName)
                    val serial = if (user == this@AppRepository.user) null
                    else userManager.getSerialNumberForUser(user).takeIf { it >= 0 } ?: return
                    pendingAdds += AddedPackage(packageName, serial)
                    refresh()
                }
                override fun onPackageRemoved(packageName: String, user: UserHandle) {
                    revisionCache.remove(packageName)
                    val serial = if (user == this@AppRepository.user) null
                    else userManager.getSerialNumberForUser(user).takeIf { it >= 0 } ?: return
                    pendingAdds.remove(AddedPackage(packageName, serial))
                    removals.trySend(RemovedPackage(packageName, serial))
                }
                override fun onPackageChanged(packageName: String, user: UserHandle) {
                    revisionCache.remove(packageName)
                }
                override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                    packageNames.forEach(revisionCache::remove)
                }
                override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                    packageNames.forEach(revisionCache::remove)
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    fun refresh() { refreshSignals.trySend(Unit) }

    /** Emits the sorted app list now and again whenever packages are installed, removed or changed. */
    @SuppressLint("InlinedApi")
    val apps: Flow<List<AppEntry>> = callbackFlow {
        val loader = launch(Dispatchers.Default) {
            for (signal in refreshSignals) trySend(load())
        }
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                _packageChanges.tryEmit(packageName)
                refresh()
            }
            override fun onPackageAdded(packageName: String, user: UserHandle) {
                _packageChanges.tryEmit(packageName)
                refresh()
            }
            override fun onPackageChanged(packageName: String, user: UserHandle) {
                _packageChanges.tryEmit(packageName)
                refresh()
            }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                _packageChanges.tryEmit(null)
                refresh()
            }
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                _packageChanges.tryEmit(null)
                refresh()
            }
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        val profileReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                _packageChanges.tryEmit(null)
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(Intent.ACTION_USER_UNLOCKED)
            // Private space and clone profiles do not send the managed-profile broadcasts.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            }
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
        }
        // Profile broadcasts are protected system broadcasts; they contain no app-supplied state.
        ContextCompat.registerReceiver(context, profileReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        refresh()
        awaitClose {
            loader.cancel()
            launcherApps.unregisterCallback(callback)
            context.unregisterReceiver(profileReceiver)
        }
    }.conflate().distinctUntilChanged()

    private fun load(): List<AppEntry> {
        val added = pendingAdds.toList()
        val previousKeys = previousEntries.mapTo(HashSet()) { it.key }
        val users = runCatching { userManager.userProfiles }.getOrDefault(listOf(user))
        val profiles = users.filter { it != user }.mapNotNull { handle ->
            val serial = userManager.getSerialNumberForUser(handle).takeIf { it >= 0 } ?: return@mapNotNull null
            AppProfile(serial, handle, runCatching { userManager.isQuietModeEnabled(handle) }.getOrDefault(false), kindOf(handle))
        }
        _workProfiles.value = profiles
        val nextActivities = LinkedHashMap<String, LauncherActivityInfo>()
        val result = ArrayList<AppEntry>()
        for (handle in users) {
            val profile = profiles.firstOrNull { it.user == handle }
            if (handle != user && profile == null) continue
            val infos = runCatching { launcherApps.getActivityList(null, handle) }.getOrNull()
            // A quiet/locked profile can return no activities. Retain its cached entries and layout keys.
            if (infos == null || (infos.isEmpty() && profile?.paused == true)) {
                previousEntries.filter { it.profileSerial == profile?.serial }.forEach { entry ->
                    result += entry.copy(profilePaused = profile?.paused == true)
                    activities[entry.key]?.let { nextActivities[entry.key] = it }
                }
                continue
            }
            // PackageManager only knows packages of the launcher's own profile; work and private apps fall back to
            // the base APK's mtime, which changes on every update and is readable without extra permissions.
            val revisions = HashMap<String, Long>(infos.size)
            for (info in infos) {
                val appInfo = info.applicationInfo
                val pkg = appInfo.packageName
                if (revisions.containsKey(pkg)) continue
                val sourceDir = appInfo.sourceDir
                val revision = if (handle == user) {
                    val cached = revisionCache[pkg]
                    if (cached != null && cached.first == sourceDir) {
                        cached.second
                    } else {
                        val lastUpdate = runCatching {
                            context.packageManager.getPackageInfo(pkg, 0).lastUpdateTime
                        }.getOrNull()
                        val apkModified = if (lastUpdate != null && lastUpdate > 0L) 0L
                        else runCatching { File(sourceDir).lastModified() }.getOrDefault(0L)
                        IconRevision.of(lastUpdate, apkModified).also { revisionCache[pkg] = sourceDir to it }
                    }
                } else {
                    IconRevision.of(null, runCatching { File(sourceDir).lastModified() }.getOrDefault(0L))
                }
                revisions[pkg] = revision
            }
            infos.filter {
                it.applicationInfo.packageName != context.packageName ||
                    (handle == user && it.componentName.className == org.openminimal.launcher.PresetStoreActivity::class.java.name)
            }.forEach { info ->
                val key = AppProfileKey.encode(info.componentName.flattenToString(), profile?.serial)
                nextActivities[key] = info
                result += AppEntry(
                    key = key,
                    iconRevision = revisions.getValue(info.applicationInfo.packageName),
                    packageName = info.applicationInfo.packageName,
                    label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName },
                    // Uninstalling this entry would remove the launcher itself.
                    isPresetStore = info.applicationInfo.packageName == context.packageName,
                    isSystem = info.applicationInfo.packageName == context.packageName || info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                    profileSerial = profile?.serial,
                    profilePaused = profile?.paused == true,
                )
            }
        }
        activities = nextActivities
        val collator = Collator.getInstance(Locale.getDefault())
        val sorted = result.sortedWith { a, b -> collator.compare(a.label, b.label) }
        previousEntries = sorted
        if (added.isNotEmpty()) {
            pendingAdds.removeAll(added.toSet())
            val fresh = NewAppPlacement.newKeys(previousKeys, sorted, added)
            if (fresh.isNotEmpty()) newAppKeys.trySend(fresh)
        }
        return sorted
    }

    /** Serial numbers survive reboot; never reinterpret an unknown work key as a personal app. */
    private fun target(key: String): Pair<ComponentName, UserHandle>? {
        val decoded = AppProfileKey.decode(key) ?: return null
        val component = ComponentName.unflattenFromString(decoded.component) ?: return null
        val handle = if (decoded.serial == null) user else userManager.getUserForSerialNumber(decoded.serial) ?: return null
        return component to handle
    }

    private fun kindOf(handle: UserHandle): ProfileKind {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return ProfileKind.WORK
        return ProfileKind.fromUserType(runCatching { launcherApps.getLauncherUserInfo(handle)?.userType }.getOrNull())
    }

    /**
     * Pauses or resumes every profile of [kind]. Returns false only when Android refused the request.
     * Resuming a locked profile (always the case for private space) makes Android show its own
     * credential screen; that is not a failure; the profile broadcasts refresh the list afterwards.
     */
    fun setProfilesPaused(kind: ProfileKind, paused: Boolean): Boolean {
        if (kind == ProfileKind.CLONE) return false
        val profiles = workProfiles.value.filter { it.kind == kind }
        if (profiles.isEmpty()) return false
        val success = profiles.map { profile ->
            profile.paused == paused || runCatching { userManager.requestQuietModeEnabled(paused, profile.user) }.isSuccess
        }.all { it }
        refresh()
        return success
    }

    /** Keep saved placements for quiet profiles even after a cold start with no activity metadata. */
    fun installedKeys(settings: LauncherSettings, apps: List<AppEntry>): Set<String> {
        val paused = workProfiles.value.filter { it.paused }.mapTo(HashSet()) { it.serial }
        return settings.installedKeysIncludingPausedProfiles(apps.mapTo(HashSet()) { it.key }, paused)
    }

    /** Reconcile gallery owners whose uninstall happened while the launcher process was stopped. */
    internal fun uninstalledGalleryApps(keys: Set<String>): Set<String> = keys.filterTo(HashSet()) { key ->
        val shortcut = PinnedShortcutKey.decode(key)
        val app = AppProfileKey.decode(key)
        val packageName = shortcut?.packageName ?: app?.component?.substringBefore('/') ?: return@filterTo false
        val serial = shortcut?.serial ?: app?.serial
        val handle = if (serial == null) user else userManager.getUserForSerialNumber(serial) ?: return@filterTo true
        if (handle != user && (handle !in launcherApps.profiles || userManager.isQuietModeEnabled(handle))) {
            return@filterTo false
        }
        try {
            if (handle == user && Build.VERSION.SDK_INT >= 35) {
                val flags = PackageManager.MATCH_DISABLED_COMPONENTS.toLong() or PackageManager.MATCH_ARCHIVED_PACKAGES
                context.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(flags))
            } else {
                launcherApps.getApplicationInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS, handle)
            }
            false
        } catch (_: PackageManager.NameNotFoundException) {
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun loadIcon(key: String): Drawable? = activities[key]?.getIcon(0)

    /** The launcher activity key of [packageName] in profile [serial], used to badge and launch its pinned shortcuts. */
    fun appKeyFor(packageName: String, serial: Long?): String? = activities.keys.firstOrNull { key ->
        val decoded = AppProfileKey.decode(key)
        decoded != null && decoded.serial == serial && decoded.component.substringBefore('/') == packageName
    }

    /** Badge after all styling so icon packs and per-app overrides retain their profile identity. */
    fun badgeIcon(key: String, bitmap: Bitmap): Bitmap {
        val decoded = AppProfileKey.decode(key) ?: return bitmap
        if (decoded.serial == null) return bitmap
        val handle = userManager.getUserForSerialNumber(decoded.serial) ?: return bitmap
        val drawable = runCatching {
            context.packageManager.getUserBadgedIcon(bitmap.toDrawable(context.resources), handle)
        }.getOrNull() ?: return bitmap
        return createBitmap(bitmap.width, bitmap.height).also { result ->
            drawable.setBounds(0, 0, result.width, result.height)
            drawable.draw(Canvas(result))
        }
    }

    /** @return false if the app could not be started (removed, disabled, or not exported). */
    fun launch(key: String, source: AppLaunchSource?, reduceMotion: Boolean): Boolean = runCatching {
        val (component, handle) = target(key) ?: return false
        if (handle != user && userManager.isQuietModeEnabled(handle)) return false
        launcherApps.startMainActivity(component, handle, source?.bounds, launchOptions(context, source, reduceMotion))
    }.isSuccess

    fun uninstall(key: String): Boolean = runCatching {
        val (component, handle) = target(key) ?: return false
        context.startActivity(
            Intent(Intent.ACTION_DELETE, android.net.Uri.fromParts("package", component.packageName, null))
                .putExtra(Intent.EXTRA_USER, handle)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    fun openAppInfo(key: String): Boolean = runCatching {
        val (component, handle) = target(key) ?: return false
        launcherApps.startAppDetailsActivity(component, handle, null, null)
    }.isSuccess
}
