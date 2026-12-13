package org.openminimal.launcher.data

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class FocusPolicyTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun instant(value: String) = Instant.parse(value).toEpochMilli()
    private val minute = FocusPolicy.MINUTE_MILLIS
    private val now = instant("2026-12-06T14:00:00Z")

    @Test fun allToolsAreOffByDefault() {
        val focus = LauncherSettings().focus
        assertFalse(focus.isActive(now))
        assertFalse(focus.grayscale)
        assertFalse(focus.hideNotificationDots)
        assertFalse(focus.showHomeToggle)
        assertFalse(focus.screenTimeGlance)
        assertTrue(focus.apps.isEmpty())
        assertFalse(FocusPolicy.limitReached(AppFocusOptions(), Long.MAX_VALUE, now, zone))
    }

    @Test fun limitIsReachedExactlyAtThreshold() {
        val options = AppFocusOptions(dailyLimitMinutes = 30)
        assertFalse(FocusPolicy.limitReached(options, 30 * minute - 1, now, zone))
        assertTrue(FocusPolicy.limitReached(options, 30 * minute, now, zone))
        assertTrue(FocusPolicy.limitReached(options, 35 * minute, now, zone))
    }

    @Test fun extensionAddsFiveMinutesFromActualUsage() {
        val options = FocusPolicy.extend(AppFocusOptions(dailyLimitMinutes = 30), 42 * minute, now, zone)
        assertEquals(47 * minute, options.extendedUsageMillis)
        assertFalse(FocusPolicy.limitReached(options, 46 * minute, now, zone))
        assertTrue(FocusPolicy.limitReached(options, 47 * minute, now, zone))
    }

    @Test fun oldUsageSnapshotIsNotCarriedAcrossMidnight() {
        val before = instant("2026-12-06T22:59:00Z")
        val after = instant("2026-12-06T23:00:00Z")
        val usage = FocusUsageSnapshot(FocusPolicy.dayStart(before, zone), before, mapOf("a" to 30 * minute))
        assertEquals(30 * minute, FocusPolicy.usedToday(usage, "a", before, zone))
        assertEquals(0L, FocusPolicy.usedToday(usage, "a", after, zone))
    }

    @Test fun extensionExpiresAtLocalMidnight() {
        val before = instant("2026-12-06T22:59:00Z")
        val after = instant("2026-12-06T23:00:00Z")
        val options = FocusPolicy.extend(AppFocusOptions(dailyLimitMinutes = 1), 2 * minute, before, zone)
        assertFalse(FocusPolicy.limitReached(options, 2 * minute, before, zone))
        assertTrue(FocusPolicy.limitReached(options, minute, after, zone))
        assertFalse(FocusPolicy.limitReached(options, 0, after, zone))
        assertEquals(after, FocusPolicy.dayStart(after, zone))
    }

    @Test fun focusEndsAtExactTimestampWithoutChangingSelectedApps() {
        val focus = FocusSettings(apps = mapOf("a/.A" to AppFocusOptions(distracting = true)), active = true, untilEpochMillis = now)
        assertTrue(focus.hides("a/.A", now - 1))
        assertFalse(focus.hides("a/.A", now))
        assertFalse(focus.expired(now).active)
        assertEquals(focus.apps, focus.expired(now).apps)
        assertNull(focus.expired(now).untilEpochMillis)
    }

    @Test fun manualFocusHasNoExpiry() {
        val focus = FocusSettings(active = true)
        assertTrue(focus.isActive(Long.MAX_VALUE))
        assertEquals(focus, focus.expired(Long.MAX_VALUE))
    }

    @Test fun chosenTimeUsesTodayIfStillAhead() {
        assertEquals(instant("2026-12-06T16:30:00Z"), FocusPolicy.endAt(now, LocalTime.of(17, 30), zone))
    }

    @Test fun passedOrEqualTimeUsesTomorrow() {
        assertEquals(instant("2026-12-07T14:00:00Z"), FocusPolicy.endAt(now, LocalTime.of(15, 0), zone))
        assertEquals(instant("2026-12-07T13:00:00Z"), FocusPolicy.endAt(now, LocalTime.of(14, 0), zone))
    }

    @Test fun clockTimeResolvesSpringDstGap() {
        val start = instant("2026-03-28T23:00:00Z")
        assertEquals(instant("2026-03-29T01:30:00Z"), FocusPolicy.endAt(start, LocalTime.of(2, 30), zone))
        assertEquals(instant("2026-03-28T23:00:00Z"), FocusPolicy.dayStart(instant("2026-03-29T12:00:00Z"), zone))
    }

    @Test fun hiddenAppsDoNotChangeHomePlacements() {
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf("a/.A"), dock = listOf("b/.B")),
            vertical = VerticalLayoutState(favorites = listOf("a/.A")),
            focus = FocusSettings(apps = mapOf("a/.A" to AppFocusOptions(distracting = true)), active = true),
        )
        assertEquals(listOf("a/.A"), settings.withInstalledApps(setOf("a/.A", "b/.B")).grid.pinned)
        assertFalse(settings.focus.hides("b/.B", now))
        assertTrue(settings.focus.hides("a/.A", now))
        assertFalse(settings.focus.copy(active = false).hides("a/.A", now))
    }

    @Test fun normalizationBoundsImportedValues() {
        val focus = FocusSettings(apps = mapOf("invalid" to AppFocusOptions(distracting = true), "a/.A" to AppFocusOptions(pauseSeconds = 999, dailyLimitMinutes = 9999)))
        val normalized = focus.normalized()
        assertEquals(setOf("a/.A"), normalized.apps.keys)
        assertEquals(0, normalized.apps.getValue("a/.A").pauseSeconds)
        assertEquals(1440, normalized.apps.getValue("a/.A").dailyLimitMinutes)
    }

    @Test fun expiryDelayIsOnlyScheduledForActiveTimedFocus() {
        assertNull(FocusSettings(active = true).millisUntilExpiry(now))
        assertNull(FocusSettings(active = false, untilEpochMillis = now + minute).millisUntilExpiry(now))
        assertEquals(minute, FocusSettings(active = true, untilEpochMillis = now + minute).millisUntilExpiry(now))
        assertEquals(0L, FocusSettings(active = true, untilEpochMillis = now - 1).millisUntilExpiry(now))
    }

    @Test fun tappingAnExpiredSwitchStartsFocusInsteadOfSilentlyStaying() {
        val expired = FocusSettings(active = true, untilEpochMillis = now - 1)
        assertFalse(expired.isActive(now))
        val tapped = expired.toggled(now)
        assertTrue(tapped.active)
        assertNull(tapped.untilEpochMillis)
    }

    @Test fun switchingOffKeepsTheEndForTheNextSwitchOn() {
        val end = now + 3 * 60 * minute
        val on = FocusSettings(active = true, untilEpochMillis = end)
        val off = on.toggled(now)
        assertFalse(off.isActive(now))
        assertEquals(end, off.untilEpochMillis)
        val again = off.toggled(now + minute)
        assertTrue(again.isActive(now + minute))
        assertEquals(end, again.untilEpochMillis)
    }

    @Test fun passedEndIsDroppedWhenSwitchingOnAgain() {
        val off = FocusSettings(active = false, untilEpochMillis = now - minute)
        val on = off.toggled(now)
        assertTrue(on.isActive(now))
        assertNull(on.untilEpochMillis)
    }

    @Test fun dotsAreHiddenOnlyWhileFocusIsActiveAndAsked() {
        val on = FocusSettings(active = true, hideNotificationDots = true)
        assertTrue(on.suppressesNotificationDots(now))
        assertFalse(on.copy(hideNotificationDots = false).suppressesNotificationDots(now))
        assertFalse(on.copy(active = false).suppressesNotificationDots(now))
        // A timed session ends at its end time, bringing the dots back without a settings change.
        val timed = on.copy(untilEpochMillis = now + minute)
        assertTrue(timed.suppressesNotificationDots(now))
        assertFalse(timed.suppressesNotificationDots(now + minute))
    }

    @Test fun greyscaleIsGlobalOrPerAppAndOnlyDuringFocus() {
        val apps = mapOf("a/.A" to AppFocusOptions(monochrome = true), "b/.B" to AppFocusOptions(pauseSeconds = 3))
        val off = FocusSettings(apps = apps, active = false, grayscale = true)
        assertFalse(off.grayscaleAll(now))
        assertTrue(off.grayscaleApps(now).isEmpty())

        val some = FocusSettings(apps = apps, active = true)
        assertFalse(some.grayscaleAll(now))
        assertEquals(setOf("a/.A"), some.grayscaleApps(now))

        val all = some.copy(grayscale = true)
        assertTrue(all.grayscaleAll(now))
        assertEquals(setOf("a/.A"), all.grayscaleApps(now))
    }

    @Test fun focusNoticesSurviveNormalizationAndCodec() {
        val focus = FocusSettings(
            apps = mapOf("a/.A" to AppFocusOptions(monochrome = true), "b/.B" to AppFocusOptions()),
            active = true, hideNotificationDots = true,
        )
        val restored = FocusCodec.decode(FocusCodec.encode(focus).toString())
        assertTrue(restored.hideNotificationDots)
        // Only the app with a non-default option is kept, and monochrome alone counts as one.
        assertEquals(setOf("a/.A"), restored.apps.keys)
        assertTrue(restored.apps.getValue("a/.A").monochrome)
        // Backups written before these options existed decode with both off.
        val old = FocusCodec.decode("{\"active\":true,\"apps\":[{\"key\":\"a/.A\",\"distracting\":true}]}")
        assertFalse(old.hideNotificationDots)
        assertFalse(old.apps.getValue("a/.A").monochrome)
    }

    @Test fun dailyLaunchLimitAndExtensionWorkLocallyPerDay() {
        val options = AppFocusOptions(dailyLaunchLimit = 5)
        assertFalse(FocusPolicy.launchLimitReached(options, opensToday = 4, now = now, zone = zone))
        assertTrue(FocusPolicy.launchLimitReached(options, opensToday = 5, now = now, zone = zone))

        val extended = FocusPolicy.extendLaunchLimit(options, opensToday = 5, now = now, zone = zone)
        assertFalse(FocusPolicy.launchLimitReached(extended, opensToday = 7, now = now, zone = zone))
        assertTrue(FocusPolicy.launchLimitReached(extended, opensToday = 8, now = now, zone = zone))

        // Extension expires the next calendar day.
        val tomorrow = now + FocusPolicy.DAY_MILLIS
        assertTrue(FocusPolicy.launchLimitReached(extended, opensToday = 5, now = tomorrow, zone = zone))
    }

    @Test fun repeatOpenCooldownTriggersPauseForTrackedApps() {
        val focus = FocusSettings(repeatOpenCooldownMinutes = 10)
        val tracked = AppFocusOptions(distracting = true)
        val untracked = AppFocusOptions()
        assertEquals(0, FocusPolicy.effectivePauseSeconds(focus, tracked, lastLaunchedMillis = null, now = now))
        assertEquals(
            FocusPolicy.COOLDOWN_PAUSE_SECONDS,
            FocusPolicy.effectivePauseSeconds(focus, tracked, lastLaunchedMillis = now - 3 * minute, now = now),
        )
        assertEquals(0, FocusPolicy.effectivePauseSeconds(focus, tracked, lastLaunchedMillis = now - 15 * minute, now = now))
        assertEquals(0, FocusPolicy.effectivePauseSeconds(focus, untracked, lastLaunchedMillis = now - 2 * minute, now = now))
        // Explicit per-app pause still takes priority.
        assertEquals(
            10,
            FocusPolicy.effectivePauseSeconds(focus, AppFocusOptions(pauseSeconds = 10), lastLaunchedMillis = now - minute, now = now),
        )
    }

    @Test fun newDigitalWellbeingOptionsRoundTripThroughCodecAndStartTimed() {
        val started = FocusSettings(
            dailyGoalMinutes = 120,
            strictPause = true,
            mindfulPrompt = true,
            repeatOpenCooldownMinutes = 15,
            apps = mapOf("a/.A" to AppFocusOptions(dailyLaunchLimit = 10)),
        ).startTimed(30, now)
        assertTrue(started.isActive(now))
        assertEquals(now + 30 * minute, started.untilEpochMillis)

        val decoded = FocusCodec.decode(FocusCodec.encode(started).toString())
        assertEquals(120, decoded.dailyGoalMinutes)
        assertTrue(decoded.strictPause)
        assertTrue(decoded.mindfulPrompt)
        assertEquals(15, decoded.repeatOpenCooldownMinutes)
        assertEquals(10, decoded.apps.getValue("a/.A").dailyLaunchLimit)
        assertTrue(FocusScheduleTemplates.WORKDAY.isValid)
        assertTrue(FocusScheduleTemplates.STUDY.isValid)
        assertTrue(FocusScheduleTemplates.WIND_DOWN.isValid)
    }

    @Test fun dailyFocusCountersResetDailyWhileKeepingRecentCooldownsAndRemovingPackages() {
        val t0 = now
        val day1 = "2026-12-13"
        val day2 = "2026-12-14"
        val afterLaunches = DailyFocusCounters()
            .recordLaunch("com.a/.A", nowMillis = t0 - 90 * minute, targetDay = day1)
            .recordLaunch("com.b/.B", nowMillis = t0 - 15 * minute, targetDay = day1)
            .recordLaunch("com.b/.B", nowMillis = t0 - 10 * minute, targetDay = day1)
            .recordSkip(targetDay = day1, nowMillis = t0 - 5 * minute)

        assertEquals(1, afterLaunches.opens["com.a/.A"])
        assertEquals(2, afterLaunches.opens["com.b/.B"])
        assertEquals(1, afterLaunches.mindfulSkips)

        // Rolling to the next day resets opens and skips, prunes stale (>60m) timestamps, keeps recent cooldowns.
        val rolledOver = afterLaunches.forDay(targetDay = day2, nowMillis = t0)
        assertEquals(day2, rolledOver.day)
        assertTrue(rolledOver.opens.isEmpty())
        assertEquals(0, rolledOver.mindfulSkips)
        assertFalse("com.a/.A" in rolledOver.lastLaunched)
        assertEquals(t0 - 10 * minute, rolledOver.lastLaunched["com.b/.B"])

        // Uninstalling a package clears only its counters.
        val pruned = afterLaunches.withoutPackage(RemovedPackage("com.a", null))
        assertFalse("com.a/.A" in pruned.opens)
        assertFalse("com.a/.A" in pruned.lastLaunched)
        assertEquals(2, pruned.opens["com.b/.B"])
        assertEquals(1, pruned.mindfulSkips)
    }

    @Test fun dailyFocusCountersCodecRoundTripsAndResistsMalformedJson() {
        val original = DailyFocusCounters(
            day = "2026-12-13",
            opens = mapOf("com.a/.A" to 3, "com.b/.B" to 1),
            lastLaunched = mapOf("com.a/.A" to 1_700_000_000_000L),
            mindfulSkips = 4,
        )
        val encoded = DailyFocusCountersCodec.encode(original)
        assertEquals(original, DailyFocusCountersCodec.decode(encoded))
        assertEquals(DailyFocusCounters(), DailyFocusCountersCodec.decode(null))
        assertEquals(DailyFocusCounters(), DailyFocusCountersCodec.decode("{bad-json"))
    }
}
