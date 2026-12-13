package org.openminimal.launcher.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

internal const val CONTINUOUS_FOCUS_SCHEDULE = Long.MAX_VALUE

/** Optional, local-only tools. An empty configuration leaves normal launching untouched. */
data class FocusSettings(
    val apps: Map<String, AppFocusOptions> = emptyMap(),
    val active: Boolean = false,
    /**
     * Null means until manually turned off. The ViewModel clears an elapsed end at the exact
     * time ([millisUntilExpiry]); resume and launch checks remain as a backstop.
     * The end is kept while focus is switched off so switching it on again reuses it.
     */
    val untilEpochMillis: Long? = null,
    /** Greyscale for every icon while Focus is active; [AppFocusOptions.monochrome] picks single apps instead. */
    val grayscale: Boolean = false,
    /** Hides notification dots and counts on icons and folders while Focus is active. */
    val hideNotificationDots: Boolean = false,
    val showHomeToggle: Boolean = false,
    val screenTimeGlance: Boolean = false,
    /** Optional overall daily screen-time budget in minutes (0 = off). Shown on Focus & Screen Time widget. */
    val dailyGoalMinutes: Int = 0,
    /** When true, "Open anyway" stays locked until the breathing countdown finishes. */
    val strictPause: Boolean = false,
    /** When true, the pause screen asks an intentionality reflection and shows today's open count. */
    val mindfulPrompt: Boolean = false,
    /**
     * When > 0, reopening a focus-tracked app within this many minutes of its previous launch
     * triggers a gentle 5-second pause even if its own pause is off (breaks reflex re-checking).
     */
    val repeatOpenCooldownMinutes: Int = 0,
    /** Recurring windows that switch Focus on by themselves; the options above apply while one is running. */
    val schedules: List<FocusSchedule> = emptyList(),
    /**
     * Schedules are ignored until the current run ends. [CONTINUOUS_FOCUS_SCHEDULE] means the weekly
     * schedule has no gaps, so a manual toggle or a schedule edit ends the skip.
     */
    val scheduleSkippedUntil: Long? = null,
) {
    /** The manual switch alone: on, and not past its optional end. */
    fun manualActive(now: Long): Boolean = active && (untilEpochMillis == null || now < untilEpochMillis)
    /** End of the scheduled window running at [now], ignoring a manual skip; null outside every window. */
    fun scheduleWindowEnd(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        schedules.mapNotNull { it.activeEnd(now, zone) }.maxOrNull()
    /**
     * End of the unbroken stretch of windows containing [now]: a window that overlaps or directly follows the
     * running one extends it. Turning Focus off skips this whole run, not just the window that happened to be
     * running, so an overlapping window starting later does not switch Focus back on mid-run.
     */
    fun scheduleRunEnd(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val firstEnd = scheduleWindowEnd(now, zone) ?: return null
        val weekLater = now + 7 * FocusPolicy.DAY_MILLIS
        val end = followScheduleUntil(firstEnd, weekLater, zone)
        if (end < weekLater) return end
        // A clock change can close a real gap for one occurrence. Check the weekly pattern
        // in a fixed offset before deciding this run never ends.
        if (followScheduleUntil(now, weekLater, ZoneOffset.UTC) >= weekLater) return CONTINUOUS_FOCUS_SCHEDULE
        return followScheduleUntil(end, CONTINUOUS_FOCUS_SCHEDULE, zone)
    }

    private fun followScheduleUntil(start: Long, limit: Long, zone: ZoneId): Long {
        var end = start
        while (end < limit) end = scheduleWindowEnd(end, zone) ?: break
        return end
    }
    /** True while a schedule applies Focus: inside a window the user has not switched off. */
    fun scheduleActive(now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        scheduleWindowEnd(now, zone) != null && (scheduleSkippedUntil == null || now >= scheduleSkippedUntil)
    fun isActive(now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = manualActive(now) || scheduleActive(now, zone)
    fun hides(key: String, now: Long): Boolean = isActive(now) && apps[key]?.distracting == true
    /** True while Focus is on and the user asked for quiet icons: the dot config is switched off then. */
    fun suppressesNotificationDots(now: Long): Boolean = hideNotificationDots && isActive(now)
    /** True while every icon is drawn in greyscale. */
    fun grayscaleAll(now: Long): Boolean = grayscale && isActive(now)
    /** Keys of the apps whose icon alone is greyscale now; empty when Focus is off. */
    fun grayscaleApps(now: Long): Set<String> =
        if (isActive(now)) apps.filterValues { it.monochrome }.keys else emptySet()
    /** Drops what has run out: an elapsed manual session and a skip whose window is over. Schedules stay. */
    fun expired(now: Long): FocusSettings {
        val manual = if (active && !manualActive(now)) copy(active = false, untilEpochMillis = null) else this
        return if (manual.scheduleSkippedUntil != null && now >= manual.scheduleSkippedUntil) manual.copy(scheduleSkippedUntil = null) else manual
    }
    /** Delay until an active, timed session ends; null when nothing needs scheduling. */
    fun millisUntilExpiry(now: Long): Long? =
        if (active && untilEpochMillis != null) (untilEpochMillis - now).coerceAtLeast(0) else null
    /**
     * Delay until Focus may change by itself: the end of a timed session or skip, or a schedule boundary.
     * A clock or zone change can make the skip end between two scheduled boundaries.
     */
    fun millisUntilNextBoundary(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        listOfNotNull(
            millisUntilExpiry(now),
            scheduleSkippedUntil?.takeUnless { it == CONTINUOUS_FOCUS_SCHEDULE }?.let { (it - now).coerceAtLeast(0) },
            schedules.mapNotNull { it.nextBoundary(now, zone) }.minOrNull()?.let { it - now },
        ).minOrNull()
    /**
     * The state after the Focus switch is tapped. An expired session counts as off, so a tap
     * starts a new one. Switching off keeps a still-future end time for the next switch on.
     * Switching off inside a scheduled run skips the rest of that run.
     */
    fun toggled(now: Long, zone: ZoneId = ZoneId.systemDefault()): FocusSettings =
        if (isActive(now, zone)) copy(active = false, scheduleSkippedUntil = scheduleRunEnd(now, zone) ?: scheduleSkippedUntil)
        else copy(active = true, untilEpochMillis = untilEpochMillis?.takeIf { it > now }, scheduleSkippedUntil = null)

    /** Starts a manual Focus session for [durationMinutes] (or until manually turned off when null). */
    fun startTimed(durationMinutes: Int?, now: Long): FocusSettings = copy(
        active = true,
        untilEpochMillis = durationMinutes?.takeIf { it > 0 }?.let { now + it * FocusPolicy.MINUTE_MILLIS },
        scheduleSkippedUntil = null,
    )

    fun normalized() = copy(
        apps = apps.filterKeys { AppProfileKey.decode(it) != null }.mapValues { it.value.normalized() }
            .filterValues { it != AppFocusOptions() },
        untilEpochMillis = untilEpochMillis?.takeIf { it > 0 },
        dailyGoalMinutes = dailyGoalMinutes.coerceIn(0, 720),
        repeatOpenCooldownMinutes = repeatOpenCooldownMinutes.takeIf { it in listOf(0, 5, 10, 15, 30) } ?: 0,
        schedules = schedules.map { it.normalized() }.filter { it.isValid }.take(FocusSchedule.MAX),
        scheduleSkippedUntil = scheduleSkippedUntil?.takeIf { it > 0 },
    )
}

data class AppFocusOptions(
    val pauseSeconds: Int = 0,
    val dailyLimitMinutes: Int = 0,
    val distracting: Boolean = false,
    /** A five-minute extension is usage time, valid only on the local calendar day it was granted. */
    val extensionDay: String? = null,
    val extendedUsageMillis: Long = 0,
    /** Draws this app's icon in greyscale while Focus is active, even when [FocusSettings.grayscale] is off. */
    val monochrome: Boolean = false,
    /** Optional cap on how many times this app can be opened per local day (0 = unlimited; works without Usage Access). */
    val dailyLaunchLimit: Int = 0,
    /** An open-count extension (+3 opens), valid only on the local calendar day it was granted. */
    val launchExtensionDay: String? = null,
    val extendedLaunchLimit: Int = 0,
) {
    fun normalized() = copy(
        pauseSeconds = pauseSeconds.takeIf { it in listOf(0, 3, 5, 10) } ?: 0,
        dailyLimitMinutes = dailyLimitMinutes.coerceIn(0, 1440),
        dailyLaunchLimit = dailyLaunchLimit.coerceIn(0, 200),
        extendedUsageMillis = extendedUsageMillis.coerceIn(0, 2 * FocusPolicy.DAY_MILLIS),
        extendedLaunchLimit = extendedLaunchLimit.coerceIn(0, 500),
    )
}

object FocusPolicy {
    const val MINUTE_MILLIS = 60_000L
    const val DAY_MILLIS = 24 * 60 * MINUTE_MILLIS
    const val COOLDOWN_PAUSE_SECONDS = 5
    const val LAUNCH_EXTENSION_STEP = 3

    fun day(now: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun dayStart(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long = day(now, zone).atStartOfDay(zone).toInstant().toEpochMilli()
    fun usedToday(snapshot: FocusUsageSnapshot, packageName: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        if (snapshot.dayStart == dayStart(now, zone)) snapshot.packages[packageName] ?: 0L else 0L
    fun totalUsedToday(snapshot: FocusUsageSnapshot, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        if (snapshot.dayStart == dayStart(now, zone)) snapshot.totalMillis else 0L
    fun limitReached(options: AppFocusOptions, usedMillis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (options.dailyLimitMinutes <= 0) return false
        val base = options.dailyLimitMinutes * MINUTE_MILLIS
        val threshold = if (options.extensionDay == day(now, zone).toString()) maxOf(base, options.extendedUsageMillis) else base
        return usedMillis >= threshold
    }
    fun extend(options: AppFocusOptions, usedMillis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()) = options.copy(
        extensionDay = day(now, zone).toString(),
        extendedUsageMillis = usedMillis.coerceAtLeast(0) + 5 * MINUTE_MILLIS,
    )
    fun launchLimitReached(options: AppFocusOptions, opensToday: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (options.dailyLaunchLimit <= 0) return false
        val base = options.dailyLaunchLimit
        val threshold = if (options.launchExtensionDay == day(now, zone).toString()) maxOf(base, options.extendedLaunchLimit) else base
        return opensToday >= threshold
    }
    fun extendLaunchLimit(options: AppFocusOptions, opensToday: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()) = options.copy(
        launchExtensionDay = day(now, zone).toString(),
        extendedLaunchLimit = opensToday.coerceAtLeast(0) + LAUNCH_EXTENSION_STEP,
    )
    /**
     * Effective mindful pause duration for a launch: uses the app's own pause when configured, or falls
     * back to a gentle [COOLDOWN_PAUSE_SECONDS] pause when a focus-tracked app is reopened within
     * [FocusSettings.repeatOpenCooldownMinutes] of its previous launch.
     */
    fun effectivePauseSeconds(
        focus: FocusSettings,
        options: AppFocusOptions,
        lastLaunchedMillis: Long?,
        now: Long,
    ): Int {
        if (options.pauseSeconds > 0) return options.pauseSeconds
        val cooldown = focus.repeatOpenCooldownMinutes
        val tracked = options.distracting || options.dailyLimitMinutes > 0 || options.dailyLaunchLimit > 0 || options.monochrome
        if (cooldown <= 0 || !tracked || lastLaunchedMillis == null) return 0
        val elapsed = now - lastLaunchedMillis
        return if (elapsed in 1 until (cooldown * MINUTE_MILLIS)) COOLDOWN_PAUSE_SECONDS else 0
    }
    /** The next occurrence of a chosen local clock time, including tomorrow and DST transitions. */
    fun endAt(now: Long, time: LocalTime, zone: ZoneId = ZoneId.systemDefault()): Long {
        val current = Instant.ofEpochMilli(now).atZone(zone)
        var end = current.toLocalDate().atTime(time).atZone(zone)
        if (!end.isAfter(current)) end = current.toLocalDate().plusDays(1).atTime(time).atZone(zone)
        return end.toInstant().toEpochMilli()
    }
}

/** One-tap Focus schedule presets for common routines. */
object FocusScheduleTemplates {
    val WORKDAY = FocusSchedule(
        enabled = true,
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
        startMinutes = 9 * 60,
        endMinutes = 17 * 60,
    )
    val STUDY = FocusSchedule(
        enabled = true,
        days = DayOfWeek.entries.toSet(),
        startMinutes = 19 * 60,
        endMinutes = 22 * 60,
    )
    val WIND_DOWN = FocusSchedule(
        enabled = true,
        days = DayOfWeek.entries.toSet(),
        startMinutes = 22 * 60 + 30,
        endMinutes = 7 * 60,
    )
}

/** Shared by DataStore and full backups. Older backups decode to all tools off. */
object FocusCodec {
    fun encode(settings: FocusSettings): JSONObject = JSONObject().apply {
        val s = settings.normalized()
        put("active", s.active)
        s.untilEpochMillis?.let { put("until", it) }
        put("grayscale", s.grayscale)
        put("hideDots", s.hideNotificationDots)
        put("homeToggle", s.showHomeToggle)
        put("glance", s.screenTimeGlance)
        if (s.dailyGoalMinutes > 0) put("dailyGoal", s.dailyGoalMinutes)
        if (s.strictPause) put("strictPause", true)
        if (s.mindfulPrompt) put("mindfulPrompt", true)
        if (s.repeatOpenCooldownMinutes > 0) put("cooldownMin", s.repeatOpenCooldownMinutes)
        s.scheduleSkippedUntil?.let { put("skipUntil", it) }
        put("schedules", JSONArray().apply {
            s.schedules.forEach { schedule -> put(JSONObject().apply {
                put("enabled", schedule.enabled)
                put("days", FocusSchedule.daysToMask(schedule.days))
                put("start", schedule.startMinutes)
                put("end", schedule.endMinutes)
            }) }
        })
        put("apps", JSONArray().apply {
            s.apps.forEach { (key, app) -> put(JSONObject().apply {
                put("key", key)
                put("pause", app.pauseSeconds)
                put("limit", app.dailyLimitMinutes)
                if (app.dailyLaunchLimit > 0) put("launchLimit", app.dailyLaunchLimit)
                put("distracting", app.distracting)
                put("monochrome", app.monochrome)
                app.extensionDay?.let { put("extensionDay", it) }
                put("extendedUsage", app.extendedUsageMillis)
                app.launchExtensionDay?.let { put("launchExtDay", it) }
                if (app.extendedLaunchLimit > 0) put("extLaunchLimit", app.extendedLaunchLimit)
            }) }
        })
    }
    fun decode(raw: String?): FocusSettings = if (raw.isNullOrBlank()) FocusSettings()
        else runCatching { decode(JSONObject(raw)) }.getOrDefault(FocusSettings())
    fun decode(obj: JSONObject): FocusSettings {
        val apps = obj.optJSONArray("apps")
        val schedules = obj.optJSONArray("schedules")
        return FocusSettings(
            apps = buildMap {
                if (apps != null) for (i in 0 until apps.length()) {
                    val entry = apps.optJSONObject(i) ?: continue
                    put(entry.optString("key"), AppFocusOptions(
                        pauseSeconds = entry.optInt("pause", 0),
                        dailyLimitMinutes = entry.optInt("limit", 0),
                        dailyLaunchLimit = entry.optInt("launchLimit", 0),
                        distracting = entry.optBoolean("distracting", false),
                        monochrome = entry.optBoolean("monochrome", false),
                        extensionDay = entry.optString("extensionDay").takeIf { it.isNotBlank() },
                        extendedUsageMillis = entry.optLong("extendedUsage", 0),
                        launchExtensionDay = entry.optString("launchExtDay").takeIf { it.isNotBlank() },
                        extendedLaunchLimit = entry.optInt("extLaunchLimit", 0),
                    ))
                }
            },
            active = obj.optBoolean("active", false),
            untilEpochMillis = obj.optLong("until", 0).takeIf { it > 0 },
            grayscale = obj.optBoolean("grayscale", false),
            hideNotificationDots = obj.optBoolean("hideDots", false),
            showHomeToggle = obj.optBoolean("homeToggle", false),
            screenTimeGlance = obj.optBoolean("glance", false),
            dailyGoalMinutes = obj.optInt("dailyGoal", 0),
            strictPause = obj.optBoolean("strictPause", false),
            mindfulPrompt = obj.optBoolean("mindfulPrompt", false),
            repeatOpenCooldownMinutes = obj.optInt("cooldownMin", 0),
            schedules = buildList {
                if (schedules != null) for (i in 0 until schedules.length()) {
                    val entry = schedules.optJSONObject(i) ?: continue
                    // An entry without both times is damaged; coercing it to midnight would invent a window.
                    if (!entry.has("start") || !entry.has("end")) continue
                    add(FocusSchedule(
                        enabled = entry.optBoolean("enabled", true),
                        days = FocusSchedule.daysFromMask(entry.optInt("days", 0)),
                        startMinutes = entry.optInt("start"),
                        endMinutes = entry.optInt("end"),
                    ))
                }
            },
            scheduleSkippedUntil = obj.optLong("skipUntil", 0).takeIf { it > 0 },
        ).normalized()
    }
}

/**
 * Persisted per-day Focus telemetry (app open counts, recent launch timestamps for repeat-open
 * cooldowns, and honored mindful skips). Stored as JSON in DataStore so daily limits and streaks
 * survive process death and reboots, while automatically rolling over at local midnight.
 */
data class DailyFocusCounters(
    val day: String = "",
    val opens: Map<String, Int> = emptyMap(),
    val lastLaunched: Map<String, Long> = emptyMap(),
    val mindfulSkips: Int = 0,
) {
    /**
     * Returns counters valid for [targetDay], resetting daily opens/skips on day rollover while
     * keeping only recent launch timestamps needed by repeat-open cooldowns.
     */
    fun forDay(targetDay: String, nowMillis: Long = System.currentTimeMillis()): DailyFocusCounters {
        val recentCutoff = if (nowMillis > 0L) nowMillis - COOLDOWN_RETENTION_MILLIS else 0L
        val retainedLaunches = lastLaunched.filterValues { ts ->
            ts > 0L && (nowMillis <= 0L || (ts <= nowMillis && ts >= recentCutoff))
        }
        return if (day == targetDay) {
            copy(
                opens = opens.filterValues { it > 0 },
                lastLaunched = retainedLaunches,
                mindfulSkips = mindfulSkips.coerceAtLeast(0),
            )
        } else {
            DailyFocusCounters(
                day = targetDay,
                opens = emptyMap(),
                lastLaunched = retainedLaunches,
                mindfulSkips = 0,
            )
        }
    }

    fun recordLaunch(key: String, nowMillis: Long, targetDay: String): DailyFocusCounters {
        if (key.isBlank()) return forDay(targetDay, nowMillis)
        val current = forDay(targetDay, nowMillis)
        return current.copy(
            opens = current.opens + (key to ((current.opens[key] ?: 0) + 1)),
            lastLaunched = current.lastLaunched + (key to nowMillis),
        )
    }

    fun recordSkip(targetDay: String, nowMillis: Long = System.currentTimeMillis()): DailyFocusCounters {
        val current = forDay(targetDay, nowMillis)
        return current.copy(mindfulSkips = current.mindfulSkips + 1)
    }

    internal fun withoutPackage(removal: RemovedPackage): DailyFocusCounters = copy(
        opens = opens.filterKeys { !removal.owns(it) },
        lastLaunched = lastLaunched.filterKeys { !removal.owns(it) },
    )

    companion object {
        /** Max cooldown is 30 min; keep recent launch timestamps for up to 60 min across day boundaries. */
        private const val COOLDOWN_RETENTION_MILLIS = 60 * FocusPolicy.MINUTE_MILLIS
    }
}

object DailyFocusCountersCodec {
    fun encode(counters: DailyFocusCounters): String = JSONObject().apply {
        if (counters.day.isNotBlank()) put("day", counters.day)
        if (counters.mindfulSkips > 0) put("skips", counters.mindfulSkips)
        if (counters.opens.isNotEmpty()) {
            put("opens", JSONObject().apply {
                counters.opens.forEach { (k, v) -> if (k.isNotBlank() && v > 0) put(k, v) }
            })
        }
        if (counters.lastLaunched.isNotEmpty()) {
            put("last", JSONObject().apply {
                counters.lastLaunched.forEach { (k, ts) -> if (k.isNotBlank() && ts > 0L) put(k, ts) }
            })
        }
    }.toString()

    fun decode(raw: String?): DailyFocusCounters {
        if (raw.isNullOrBlank()) return DailyFocusCounters()
        return runCatching {
            val obj = JSONObject(raw)
            val opensObj = obj.optJSONObject("opens")
            val opens = buildMap {
                if (opensObj != null) {
                    val keys = opensObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = opensObj.optInt(k, 0)
                        if (k.isNotBlank() && v > 0) put(k, v)
                    }
                }
            }
            val lastObj = obj.optJSONObject("last")
            val last = buildMap {
                if (lastObj != null) {
                    val keys = lastObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = lastObj.optLong(k, 0L)
                        if (k.isNotBlank() && v > 0L) put(k, v)
                    }
                }
            }
            DailyFocusCounters(
                day = obj.optString("day", ""),
                opens = opens,
                lastLaunched = last,
                mindfulSkips = obj.optInt("skips", 0).coerceAtLeast(0),
            )
        }.getOrDefault(DailyFocusCounters())
    }
}
