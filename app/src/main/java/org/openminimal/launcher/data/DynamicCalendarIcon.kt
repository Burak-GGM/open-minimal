package org.openminimal.launcher.data

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure date-to-resource mapping for dynamic calendar icons, adapted from AOSP Launcher3's
 * `iconloaderlib/IconProvider.java` (Apache-2.0, see NOTICE).
 */
object DynamicCalendarIcon {
    /** Launcher3 `IconProvider.ICON_METADATA_KEY_PREFIX` suffix appended to the calendar package name. */
    const val DYNAMIC_ICONS_META_SUFFIX = ".dynamic_icons"

    /** Explicit metadata key used by Google Calendar (and compatible third-party calendar apps). */
    const val GOOGLE_CALENDAR_DYNAMIC_ICONS_KEY = "com.google.android.calendar.dynamic_icons"

    /** Calendar day of month in `1..31` for [nowMillis] in [zone]. */
    fun dayOfMonth(nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Int =
        Calendar.getInstance(zone).apply { timeInMillis = nowMillis }.get(Calendar.DAY_OF_MONTH)

    /** 0-based index into a 31-entry `@array/dynamic_icons` array (`0..30`), or `-1` if out of range. */
    fun dayIndex(dayOfMonth: Int): Int = if (dayOfMonth in 1..31) dayOfMonth - 1 else -1

    /**
     * Resolves the resource ID of the typed array declaring the 31 day icons from an activity or
     * application metadata lookup. Checks `<packageName>.dynamic_icons` first (Launcher3 convention)
     * and falls back to [GOOGLE_CALENDAR_DYNAMIC_ICONS_KEY].
     */
    fun metadataArrayId(packageName: String, metaValue: (String) -> Int): Int {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return 0
        val packageKey = "$pkg$DYNAMIC_ICONS_META_SUFFIX"
        val byPackage = metaValue(packageKey)
        if (byPackage != 0) return byPackage
        if (packageKey == GOOGLE_CALENDAR_DYNAMIC_ICONS_KEY) return 0
        return metaValue(GOOGLE_CALENDAR_DYNAMIC_ICONS_KEY)
    }

    /** Maps a 1-based [dayOfMonth] to its drawable resource ID in [dayResourceIds], or `0` if absent. */
    fun resourceIdForDay(dayOfMonth: Int, dayResourceIds: IntArray): Int {
        val index = dayIndex(dayOfMonth)
        if (index !in dayResourceIds.indices) return 0
        return dayResourceIds[index]
    }

    /**
     * Drawable name candidates for an icon pack `<calendar prefix="...">` tag on [dayOfMonth].
     * Tries the standard unpadded name (`prefix + day`, e.g. `calendar_7`) first, and for single-digit
     * days falls back to a two-digit zero-padded name (`calendar_07`).
     */
    fun packDrawableCandidates(prefix: String, dayOfMonth: Int): List<String> {
        val clean = prefix.trim()
        if (clean.isEmpty() || dayOfMonth !in 1..31) return emptyList()
        return if (dayOfMonth < 10) listOf("$clean$dayOfMonth", "${clean}0$dayOfMonth")
        else listOf("$clean$dayOfMonth")
    }

    /** Milliseconds from [nowMillis] until the next local midnight in [zone], always at least 1 ms. */
    fun millisUntilNextMidnight(nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        return (cal.timeInMillis - nowMillis).coerceAtLeast(1L)
    }

    /** True for Android's disambiguation resolver when multiple calendar apps exist without a default. */
    fun isSystemResolverPackage(packageName: String?): Boolean {
        val pkg = packageName?.trim().orEmpty()
        return pkg.isEmpty() || pkg == "android" || pkg == "com.android.intentresolver"
    }
}

/**
 * Loads today's dynamic icon for the device's default calendar app (resolved via
 * [Intent.CATEGORY_APP_CALENDAR]) when that package exposes Launcher3 / Google Calendar dynamic
 * icon metadata (`com.google.android.calendar.dynamic_icons`).
 *
 * Runs off the main thread when called from [IconRepository]; caches the resolved calendar package
 * until [invalidate] is called on package changes.
 */
class DynamicCalendarIconProvider(private val context: Context) {
    private val pm = context.packageManager

    @Volatile
    private var resolvedDefaultPackage: String? = null

    @Volatile
    private var defaultPackageResolved: Boolean = false

    fun invalidate() {
        defaultPackageResolved = false
        resolvedDefaultPackage = null
    }

    /** Returns today's dynamic drawable if [appKey] belongs to the default calendar app with metadata. */
    fun loadIcon(appKey: String, dayOfMonth: Int): Drawable? {
        if (dayOfMonth !in 1..31) return null
        val componentStr = AppProfileKey.decode(appKey)?.component ?: appKey
        val component = ComponentName.unflattenFromString(componentStr) ?: return null
        val defaultCalendar = resolveDefaultCalendarPackage() ?: return null
        if (component.packageName != defaultCalendar) return null
        return loadDynamicDrawable(component, dayOfMonth)
    }

    private fun resolveDefaultCalendarPackage(): String? {
        if (defaultPackageResolved) return resolvedDefaultPackage
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        val defaultResolve = resolveActivityCompat(intent)
        val directPkg = defaultResolve?.activityInfo?.packageName
        val chosen = if (!DynamicCalendarIcon.isSystemResolverPackage(directPkg)) {
            directPkg
        } else {
            val candidates = queryIntentActivitiesCompat(intent)
                .mapNotNull { it.activityInfo }
                .filterNot { DynamicCalendarIcon.isSystemResolverPackage(it.packageName) }
            candidates.firstOrNull { info ->
                hasDynamicIconMetadata(ComponentName(info.packageName, info.name))
            }?.packageName ?: candidates.firstOrNull()?.packageName
        }
        resolvedDefaultPackage = chosen
        defaultPackageResolved = true
        return chosen
    }

    private fun hasDynamicIconMetadata(component: ComponentName): Boolean =
        findDynamicIconsArrayId(component) != 0

    @SuppressLint("Recycle")
    private fun loadDynamicDrawable(component: ComponentName, dayOfMonth: Int): Drawable? {
        val arrayId = findDynamicIconsArrayId(component)
        if (arrayId == 0) return null
        val resources = runCatching { pm.getResourcesForApplication(component.packageName) }.getOrNull() ?: return null
        val resId = runCatching {
            val array = resources.obtainTypedArray(arrayId)
            try {
                val ids = IntArray(array.length()) { index -> array.getResourceId(index, 0) }
                DynamicCalendarIcon.resourceIdForDay(dayOfMonth, ids)
            } finally {
                array.recycle()
            }
        }.getOrDefault(0)
        if (resId == 0) return null
        return runCatching {
            resources.getDrawableForDensity(resId, DisplayMetrics.DENSITY_XXXHIGH, null)
        }.getOrNull() ?: runCatching { resources.getDrawable(resId, null) }.getOrNull()
    }

    private fun findDynamicIconsArrayId(component: ComponentName): Int {
        val pkg = component.packageName
        val activityMeta = getActivityMetaData(component)
        if (activityMeta != null) {
            val fromActivity = DynamicCalendarIcon.metadataArrayId(pkg) { key -> activityMeta.getInt(key, 0) }
            if (fromActivity != 0) return fromActivity
        }
        val appMeta = getApplicationMetaData(pkg) ?: return 0
        return DynamicCalendarIcon.metadataArrayId(pkg) { key -> appMeta.getInt(key, 0) }
    }

    private fun getActivityMetaData(component: ComponentName): Bundle? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(PackageManager.GET_META_DATA.toLong())).metaData
        } else {
            @Suppress("DEPRECATION")
            pm.getActivityInfo(component, PackageManager.GET_META_DATA).metaData
        }
    }.getOrNull()

    private fun getApplicationMetaData(packageName: String): Bundle? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())).metaData
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData
        }
    }.getOrNull()

    private fun resolveActivityCompat(intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrNull()

    private fun queryIntentActivitiesCompat(intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())
}
