package org.openminimal.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.DisplayMetrics
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure part of the dynamic clock icon, ported from AOSP Launcher3's `ClockDrawableWrapper` (Apache-2.0, see
 * NOTICE). The clock app ships an adaptive icon whose foreground is a layer list with one level-driven layer
 * per hand; its manifest metadata (`com.android.launcher3.*`) names the icon, the layer of each hand and the
 * time the artwork is drawn at. Setting each layer's level to the elapsed ticks turns the hand.
 */
object DynamicClockIcon {
    private const val PREFIX = "com.android.launcher3."
    const val KEY_ICON = PREFIX + "LEVEL_PER_TICK_ICON_ROUND"
    const val KEY_HOUR_LAYER = PREFIX + "HOUR_LAYER_INDEX"
    const val KEY_MINUTE_LAYER = PREFIX + "MINUTE_LAYER_INDEX"
    const val KEY_SECOND_LAYER = PREFIX + "SECOND_LAYER_INDEX"
    const val KEY_DEFAULT_HOUR = PREFIX + "DEFAULT_HOUR"
    const val KEY_DEFAULT_MINUTE = PREFIX + "DEFAULT_MINUTE"
    const val KEY_DEFAULT_SECOND = PREFIX + "DEFAULT_SECOND"

    const val NO_LAYER = -1

    /** Launcher3 `LEVELS_PER_SECOND`: levels the second hand's layer advances per second. */
    const val LEVELS_PER_SECOND = 10

    private const val MILLIS_PER_MINUTE = 60_000L

    /** What the clock app declares: the icon and where each hand lives ([NO_LAYER] when it has none). */
    data class Metadata(
        val iconResId: Int,
        val hourLayer: Int,
        val minuteLayer: Int,
        val secondLayer: Int,
        val defaultHour: Int,
        val defaultMinute: Int,
        val defaultSecond: Int,
    ) {
        /** Without any hand there is nothing to turn, so the plain icon is the right one. */
        val hasHands: Boolean get() = hourLayer != NO_LAYER || minuteLayer != NO_LAYER || secondLayer != NO_LAYER
    }

    /** Levels for the hand layers; [NO_LAYER] stays [NO_LEVEL] and must not be applied. */
    data class HandLevels(val hour: Int, val minute: Int, val second: Int)

    const val NO_LEVEL = -1

    /**
     * Reads the metadata through [int] (key and default to value). Null when the app declares no icon or no hand,
     * which is the graceful fallback to its ordinary icon.
     */
    fun parseMetadata(int: (key: String, default: Int) -> Int): Metadata? {
        val icon = int(KEY_ICON, 0)
        if (icon == 0) return null
        val metadata = Metadata(
            iconResId = icon,
            hourLayer = int(KEY_HOUR_LAYER, NO_LAYER).coerceAtLeast(NO_LAYER),
            minuteLayer = int(KEY_MINUTE_LAYER, NO_LAYER).coerceAtLeast(NO_LAYER),
            secondLayer = int(KEY_SECOND_LAYER, NO_LAYER).coerceAtLeast(NO_LAYER),
            defaultHour = int(KEY_DEFAULT_HOUR, 0).mod(12),
            defaultMinute = int(KEY_DEFAULT_MINUTE, 0).mod(60),
            defaultSecond = int(KEY_DEFAULT_SECOND, 0).mod(60),
        )
        return metadata.takeIf { it.hasHands }
    }

    /** `AnimationInfo.applyTime`: hour/minute/second levels for a 12-hour [hour12] (`0..11`), minute and second. */
    fun levels(metadata: Metadata, hour12: Int, minute: Int, second: Int): HandLevels {
        // The artwork is drawn at the default time, so every hand turns by its distance from that.
        // The hour hand moves with the minutes since that time (Launcher3 adds the raw minute, which is the same
        // for the usual default minute of 0 and exact for any other).
        val sinceDefault = Math.floorMod((hour12 - metadata.defaultHour) * 60 + (minute - metadata.defaultMinute), 12 * 60)
        val convertedMinute = (minute + (60 - metadata.defaultMinute)) % 60
        val convertedSecond = (second + (60 - metadata.defaultSecond)) % 60
        return HandLevels(
            hour = if (metadata.hourLayer != NO_LAYER) sinceDefault else NO_LEVEL,
            minute = if (metadata.minuteLayer != NO_LAYER) hour12 * 60 + convertedMinute else NO_LEVEL,
            second = if (metadata.secondLayer != NO_LAYER) convertedSecond * LEVELS_PER_SECOND else NO_LEVEL,
        )
    }

    fun levelsAt(metadata: Metadata, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): HandLevels {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        return levels(metadata, cal.get(Calendar.HOUR), cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND))
    }

    /** Whole minutes since the epoch: the cache stamp that changes once a minute (the second hand is not animated). */
    fun minuteStamp(nowMillis: Long): Long = nowMillis.coerceAtLeast(0L) / MILLIS_PER_MINUTE + 1

    /** The time a [minuteStamp] stands for, in milliseconds (the start of that minute). */
    fun millisOfStamp(stamp: Long): Long = (stamp - 1).coerceAtLeast(0L) * MILLIS_PER_MINUTE

    /** Milliseconds from [nowMillis] to the next minute boundary, at least 1. */
    fun millisUntilNextMinute(nowMillis: Long): Long = MILLIS_PER_MINUTE - Math.floorMod(nowMillis, MILLIS_PER_MINUTE)
}

/**
 * Loads the default clock app's icon with its hands set to a given time. The clock app is the one answering
 * [AlarmClock.ACTION_SHOW_ALARMS] that declares Launcher3 clock metadata; without it (a clock app that has none,
 * or none installed) [loadIcon] returns null and the ordinary icon is used.
 */
class DynamicClockIconProvider(private val context: Context) {
    private val pm = context.packageManager

    private data class ClockApp(val packageName: String, val metadata: DynamicClockIcon.Metadata?)

    @Volatile
    private var resolved: ClockApp? = null

    @Volatile
    private var didResolve = false

    fun invalidate() {
        didResolve = false
        resolved = null
    }

    /**
     * Fast, non-blocking read of the resolved clock package name, or null if not yet resolved or unavailable.
     * Safe on the main thread during composition: never triggers PackageManager IPC.
     */
    fun cachedClockPackage(): String? = if (didResolve) resolved?.takeIf { it.metadata != null }?.packageName else null

    /** Resolves and returns the dynamic clock package name off the main thread, or null when unavailable. */
    fun resolveClockPackage(): String? = resolve()?.takeIf { it.metadata != null }?.packageName

    /** True when [appKey] is the clock app and it can draw hands. */
    fun isClock(appKey: String): Boolean {
        val app = resolve()?.takeIf { it.metadata != null } ?: return false
        val component = componentOf(appKey) ?: return false
        return component.packageName == app.packageName
    }

    /** True when a clock app with hand metadata is installed, so there is a minute tick worth running. */
    fun available(): Boolean = resolve()?.metadata != null

    /** The clock icon drawn at [nowMillis], or null to fall back. The drawable is fresh and owned by the caller. */
    fun loadIcon(appKey: String, nowMillis: Long): Drawable? {
        val app = resolve() ?: return null
        val metadata = app.metadata ?: return null
        val component = componentOf(appKey) ?: return null
        if (component.packageName != app.packageName) return null
        return runCatching {
            val resources = pm.getResourcesForApplication(app.packageName)
            val icon = (resources.getDrawableForDensity(metadata.iconResId, DisplayMetrics.DENSITY_XXXHIGH, null)
                ?: resources.getDrawable(metadata.iconResId, null))?.mutate() as? AdaptiveIconDrawable ?: return null
            val foreground = icon.foreground as? LayerDrawable ?: return null
            val levels = DynamicClockIcon.levelsAt(metadata, nowMillis)
            // Launcher3 ignores a hand whose index is outside the layer list, and so do we.
            fun apply(layer: Int, level: Int) {
                if (layer in 0 until foreground.numberOfLayers && level != DynamicClockIcon.NO_LEVEL) {
                    foreground.getDrawable(layer).level = level
                }
            }
            apply(metadata.hourLayer, levels.hour)
            apply(metadata.minuteLayer, levels.minute)
            apply(metadata.secondLayer, levels.second)
            icon
        }.getOrNull()
    }

    @Synchronized
    private fun resolve(): ClockApp? {
        if (didResolve) return resolved
        val candidates = LinkedHashSet<String>()
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        resolveDefault(intent)?.let(candidates::add)
        queryAll(intent).forEach(candidates::add)
        candidates += KNOWN_CLOCK_PACKAGES
        val found = candidates.firstNotNullOfOrNull { pkg ->
            val metaData = applicationMetaData(pkg) ?: return@firstNotNullOfOrNull null
            DynamicClockIcon.parseMetadata { key, default -> metaData.getInt(key, default) }
                ?.let { ClockApp(pkg, it) }
        }
        resolved = found
        didResolve = true
        return found
    }

    private fun componentOf(appKey: String): ComponentName? =
        ComponentName.unflattenFromString(AppProfileKey.decode(appKey)?.component ?: appKey)

    private fun resolveDefault(intent: Intent): String? = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        info?.activityInfo?.packageName?.takeUnless(DynamicCalendarIcon::isSystemResolverPackage)
    }.getOrNull()

    private fun queryAll(intent: Intent): List<String> = runCatching {
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        infos.mapNotNull { it.activityInfo?.packageName }.filterNot(DynamicCalendarIcon::isSystemResolverPackage)
    }.getOrDefault(emptyList())

    private fun applicationMetaData(packageName: String): Bundle? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())).metaData
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData
        }
    }.getOrNull()

    private companion object {
        /** The AOSP and Google clock apps, tried when no installed app answers the show-alarms intent. */
        val KNOWN_CLOCK_PACKAGES = listOf("com.google.android.deskclock", "com.android.deskclock")
    }
}
