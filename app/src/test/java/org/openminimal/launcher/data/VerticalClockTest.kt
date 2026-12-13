package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VerticalClockTest {
    private lateinit var file: File
    private val jobs = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("clock-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    private fun openRepository(): SettingsRepository {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
        val job = Job()
        jobs += job
        return SettingsRepository(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file })
    }

    @Test
    fun defaultsShowTheClockAndDateWithoutSecondsOrChevron() {
        val clock = LauncherSettings().vertical.clock
        assertTrue(clock.visible)
        assertTrue(clock.showDate)
        assertFalse(clock.showSeconds)
        assertFalse(clock.collapsible)
        assertFalse(clock.collapsed)
        assertEquals(ClockFormat.SYSTEM, clock.format)
        assertEquals(ClockSize.MEDIUM, clock.size)
        assertTrue(LauncherSettings().vertical.showWidgets)
    }

    @Test
    fun emptyStoreYieldsClockDefaults() = runBlocking {
        assertEquals(VerticalClockSettings(), openRepository().settings.first().vertical.clock)
    }

    @Test
    fun clockSettingsSurviveRestart() = runBlocking {
        val clock = VerticalClockSettings(
            visible = false, format = ClockFormat.H24, showDate = false, showSeconds = true,
            size = ClockSize.LARGE, collapsible = true, collapsed = true,
            showEvent = true, showAlarm = false, showBattery = false,
        )
        openRepository().update { it.copy(vertical = it.vertical.copy(clock = clock, showWidgets = false)) }
        val restored = openRepository().settings.first()
        assertEquals(clock, restored.vertical.clock)
        assertFalse(restored.vertical.showWidgets)
    }

    @Test
    fun clockSettingsDoNotTouchGridOrOtherVerticalState() = runBlocking {
        val repo = openRepository()
        repo.update { it.copy(vertical = it.vertical.copy(favorites = listOf("a/.A"), listPosition = ListPosition.TOP)) }
        repo.update { it.copy(vertical = it.vertical.copy(clock = it.vertical.clock.copy(format = ClockFormat.H12))) }
        val restored = openRepository().settings.first()
        assertEquals(listOf("a/.A"), restored.vertical.favorites)
        assertEquals(ListPosition.TOP, restored.vertical.listPosition)
        assertEquals(ClockFormat.H12, restored.vertical.clock.format)
        assertEquals(GridLayoutState(), restored.grid)
    }

    @Test
    fun resettingVerticalLayoutRestoresClockDefaults() {
        val changed = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            vertical = VerticalLayoutState(clock = VerticalClockSettings(visible = false, size = ClockSize.SMALL)),
        )
        assertEquals(VerticalClockSettings(), changed.withActiveLayoutReset().vertical.clock)
    }

    @Test
    fun backupRoundTripKeepsClockSettings() {
        val clock = VerticalClockSettings(
            visible = false, format = ClockFormat.H12, showDate = false, showSeconds = true,
            size = ClockSize.SMALL, collapsible = true, collapsed = true,
            showEvent = true, showAlarm = false, showBattery = false,
        )
        val settings = LauncherSettings(vertical = VerticalLayoutState(clock = clock, showWidgets = false))
        val result = BackupCodec.decodeBackup(
            BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings)),
        ) as BackupImportResult.Success
        assertEquals(clock, result.settings.vertical.clock)
        assertFalse(result.settings.vertical.showWidgets)
    }

    @Test
    fun backupFromBeforeGlanceLinesKeepsTheirDefaults() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        val clock = root.getJSONObject("settings").getJSONObject("vertical").getJSONObject("clock")
        clock.remove("showEvent")
        clock.remove("showAlarm")
        clock.remove("showBattery")
        val result = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(VerticalClockSettings(), result.settings.vertical.clock)
    }

    @Test
    fun backupWithoutClockFieldsFallsBackToDefaults() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        val vertical = root.getJSONObject("settings").getJSONObject("vertical")
        vertical.remove("clock")
        vertical.remove("showWidgets")
        val result = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(VerticalClockSettings(), result.settings.vertical.clock)
        assertTrue(result.settings.vertical.showWidgets)
    }

    @Test
    fun backupWithUnknownEnumValuesFallsBackToDefaults() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        val clock = root.getJSONObject("settings").getJSONObject("vertical").getJSONObject("clock")
        clock.put("format", "H99")
        clock.put("size", "HUGE")
        val result = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(ClockFormat.SYSTEM, result.settings.vertical.clock.format)
        assertEquals(ClockSize.MEDIUM, result.settings.vertical.clock.size)
    }

    @Test
    fun collapsedOnlyAppliesWhileCollapsible() {
        assertFalse(VerticalClockSettings(collapsible = false, collapsed = true).effectivelyCollapsed)
        assertTrue(VerticalClockSettings(collapsible = true, collapsed = true).effectivelyCollapsed)
        assertFalse(VerticalClockSettings(collapsible = true, collapsed = false).effectivelyCollapsed)
    }

    @Test
    fun hourFormatFollowsTheUserChoiceThenTheSystem() {
        assertTrue(ClockPatterns.use24Hour(ClockFormat.SYSTEM, system24Hour = true))
        assertFalse(ClockPatterns.use24Hour(ClockFormat.SYSTEM, system24Hour = false))
        assertFalse(ClockPatterns.use24Hour(ClockFormat.H12, system24Hour = true))
        assertTrue(ClockPatterns.use24Hour(ClockFormat.H24, system24Hour = false))
    }

    @Test
    fun timePatternsOmitTheMarkerAndOptionallyAddSeconds() {
        assertEquals("HH:mm", ClockPatterns.timePattern(use24Hour = true, showSeconds = false))
        assertEquals("h:mm", ClockPatterns.timePattern(use24Hour = false, showSeconds = false))
        assertEquals("HH:mm:ss", ClockPatterns.timePattern(use24Hour = true, showSeconds = true))
        assertEquals("h:mm:ss", ClockPatterns.timePattern(use24Hour = false, showSeconds = true))
        assertTrue(ClockPatterns.amPmMarker(use24Hour = false))
        assertFalse(ClockPatterns.amPmMarker(use24Hour = true))
    }

    @Test
    fun clockWakesOnceAtTheNextMinuteOrSecond() {
        assertEquals(60_000L, ClockPatterns.millisUntilNextChange(0L, showSeconds = false))
        assertEquals(1L, ClockPatterns.millisUntilNextChange(59_999L, showSeconds = false))
        assertEquals(1_000L, ClockPatterns.millisUntilNextChange(5_000L, showSeconds = true))
        assertEquals(250L, ClockPatterns.millisUntilNextChange(5_750L, showSeconds = true))
        // Before the epoch the remainder must still land in the future.
        assertEquals(1L, ClockPatterns.millisUntilNextChange(-1L, showSeconds = true))
    }

    @Test
    fun clockSizesGrowInOrder() {
        assertTrue(ClockSize.SMALL.timeSp < ClockSize.MEDIUM.timeSp)
        assertTrue(ClockSize.MEDIUM.timeSp < ClockSize.LARGE.timeSp)
        assertTrue(ClockSize.SMALL.dateSp <= ClockSize.LARGE.dateSp)
    }
}
