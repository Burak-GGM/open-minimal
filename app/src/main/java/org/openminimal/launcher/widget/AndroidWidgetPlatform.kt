package org.openminimal.launcher.widget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.SizeF
import org.openminimal.launcher.data.AppProfileKey
import org.openminimal.launcher.data.ProfileKind
import java.lang.ref.WeakReference

/** The one host id this launcher uses. Host ids are scoped to the app's uid, so they cannot collide with other apps. */
internal const val WIDGET_HOST_ID = 0x4F4D

/** Request codes for the two system screens a widget flow can open. Below 0x10000 so they never meet `ActivityResultRegistry` codes. */
internal const val REQUEST_WIDGET_BIND = 0x0A01
internal const val REQUEST_WIDGET_CONFIGURE = 0x0A02

/**
 * The real `AppWidgetHost`/`AppWidgetManager` behind [WidgetPlatform]. This instance only allocates,
 * deletes and launches; the host that listens and creates views is [WidgetViewHost] and lives with
 * the activity so no view ever leaks into process-lifetime state.
 */
internal class AndroidWidgetPlatform(context: Context) : WidgetPlatform {
    private val appContext = context.applicationContext
    private val manager = AppWidgetManager.getInstance(appContext)
    private val host = AppWidgetHost(appContext, WIDGET_HOST_ID)
    private val density get() = appContext.resources.displayMetrics.density

    @Volatile
    private var activity: WeakReference<Activity>? = null

    /** The activity system screens are launched from, and whose `onActivityResult` receives their result. */
    fun attach(activity: Activity) {
        this.activity = WeakReference(activity)
    }

    override val sdkInt: Int = Build.VERSION.SDK_INT

    private val users = appContext.getSystemService(UserManager::class.java)

    /** Provider key of the form `component` (own profile) or `component#userSerial` (another profile). */
    private fun keyOf(info: AppWidgetProviderInfo): String {
        val component = info.provider.flattenToString()
        val serial = profileSerial(info.profile) ?: return component
        return AppProfileKey.encode(component, serial)
    }

    /** Null for the launcher's own profile. */
    private fun profileSerial(handle: UserHandle): Long? =
        if (handle == Process.myUserHandle()) null else runCatching { users.getSerialNumberForUser(handle) }.getOrNull()

    private fun userFor(serial: Long?): UserHandle? =
        if (serial == null) Process.myUserHandle() else runCatching { users.getUserForSerialNumber(serial) }.getOrNull()

    override fun provider(provider: String): WidgetProviderSnapshot? = try {
        installedWithKeys().firstOrNull { it.first == provider }?.second?.toSnapshot()
    } catch (e: RuntimeException) {
        null
    }

    override fun boundProvider(appWidgetId: Int): WidgetProviderSnapshot? =
        try {
            manager.getAppWidgetInfo(appWidgetId)?.toSnapshot()
        } catch (e: RuntimeException) {
            null
        }

    override fun allocateId(): Int = host.allocateAppWidgetId()

    override fun deleteId(appWidgetId: Int) {
        host.deleteAppWidgetId(appWidgetId)
    }

    override fun hostIds(): Set<Int>? = try {
        host.appWidgetIds.toSet()
    } catch (e: RuntimeException) {
        null
    }

    override fun tryBind(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean {
        val key = AppProfileKey.decode(provider) ?: return false
        val component = ComponentName.unflattenFromString(key.component) ?: return false
        val user = userFor(key.serial) ?: return false
        return try {
            manager.bindAppWidgetIdIfAllowed(appWidgetId, user, component, widgetOptions(size))
        } catch (e: RuntimeException) {
            false
        }
    }

    override fun launchBindConsent(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean {
        val key = AppProfileKey.decode(provider) ?: return false
        val component = ComponentName.unflattenFromString(key.component) ?: return false
        val user = userFor(key.serial) ?: return false
        val target = activity?.get() ?: return false
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, user)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, widgetOptions(size))
        return try {
            target.startActivityForResult(intent, REQUEST_WIDGET_BIND)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    override fun launchConfigure(appWidgetId: Int): Boolean {
        val target = activity?.get() ?: return false
        return try {
            host.startAppWidgetConfigureActivityForResult(target, appWidgetId, 0, REQUEST_WIDGET_CONFIGURE, null)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    /** Home-screen providers of one profile; empty when the system refuses (for example a paused work profile). */
    private fun installedFor(user: UserHandle): List<AppWidgetProviderInfo> = try {
        manager.getInstalledProvidersForProfile(user)
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
    } catch (e: RuntimeException) {
        emptyList()
    }

    /** Providers of the launcher's own profile and of every other profile, each with its provider key. */
    fun installedWithKeys(): List<Pair<String, AppWidgetProviderInfo>> = try {
        users.userProfiles.flatMap { user -> installedFor(user).map { keyOf(it) to it } }
    } catch (e: RuntimeException) {
        installedFor(Process.myUserHandle()).map { keyOf(it) to it }
    }

    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)

    /**
     * Picker tab of [info]: the launcher's own profile and app clones list as Personal, a private space on its
     * own tab, every other profile as Work. Mirrors AppRepository's profile kinds (API 35+ knows the user type).
     */
    fun pickerTabOf(info: AppWidgetProviderInfo): PickerTab {
        if (info.profile == Process.myUserHandle()) return PickerTab.PERSONAL
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return PickerTab.WORK
        val kind = ProfileKind.fromUserType(runCatching { launcherApps.getLauncherUserInfo(info.profile)?.userType }.getOrNull())
        return when (kind) {
            ProfileKind.PRIVATE -> PickerTab.PRIVATE
            ProfileKind.CLONE -> PickerTab.PERSONAL
            ProfileKind.WORK -> PickerTab.WORK
        }
    }

    internal fun toSnapshot(info: AppWidgetProviderInfo): WidgetProviderSnapshot = info.toSnapshot()

    private fun AppWidgetProviderInfo.toSnapshot(): WidgetProviderSnapshot {
        // The platform reports every size in pixels, including the minimums declared in dp in XML.
        val d = density
        val api31 = Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS
        return WidgetProviderSnapshot(
            provider = keyOf(this),
            // A provider with broken resources must not take the whole picker down with it.
            label = runCatching { loadLabel(appContext.packageManager) }.getOrNull() ?: provider.shortClassName,
            sizing = ProviderSizing(
                minWidthDp = minWidth / d,
                minHeightDp = minHeight / d,
                minResizeWidthDp = minResizeWidth / d,
                minResizeHeightDp = minResizeHeight / d,
                maxResizeWidthDp = if (api31) maxResizeWidth / d else 0f,
                maxResizeHeightDp = if (api31) maxResizeHeight / d else 0f,
                targetCellWidth = if (api31) targetCellWidth else 0,
                targetCellHeight = if (api31) targetCellHeight else 0,
                resizeHorizontal = resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
                resizeVertical = resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
            ),
            hasConfigure = configure != null,
            configurationOptional = api31 && widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0,
            reconfigurable = api31 && widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0,
        )
    }
}

/**
 * Options handed to a provider: the home-screen host category and the size it will be drawn at.
 * `SIZES` (API 31) is what responsive providers read; `MIN/MAX` are the pre-31 fields.
 */
internal fun widgetOptions(size: WidgetSizeDp): Bundle = Bundle().apply {
    putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.toInt())
    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.height.toInt())
    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, size.width.toInt())
    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.toInt())
    if (Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS) {
        putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(size.width, size.height)))
    }
}
