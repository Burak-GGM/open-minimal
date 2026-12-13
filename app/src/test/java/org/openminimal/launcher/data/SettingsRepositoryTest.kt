package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.openminimal.launcher.widget.AtAGlanceDateFormat
import org.openminimal.launcher.widget.AtAGlanceSettings

class SettingsRepositoryTest {
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("settings-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    /** A repository on the shared test file. Closing the previous one simulates a process restart. */
    private fun openRepository(): SettingsRepository {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        scopes.clear()
        val job = Job()
        scopes += job
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        return SettingsRepository(store)
    }

    @Test fun glassFramesDefaultOnAndCanBeTurnedOffAcrossRestarts() = runBlocking {
        val repo = openRepository()
        assertTrue(repo.settings.first().appearance.glassIconFrame)
        repo.update { it.copy(appearance = it.appearance.copy(glassIconFrame = false)) }
        assertFalse(openRepository().settings.first().appearance.glassIconFrame)
    }

    @Test
    fun uninstallClearsSettingsAndUsageForOnlyTheRemovedProfile() = runBlocking {
        val personal = "example.app/.Main"
        val anotherActivity = "example.app/.Other"
        val work = "$personal#7"
        val shortcut = PinnedShortcutKey.encode("example.app", "shortcut")
        val workShortcut = PinnedShortcutKey.encode("example.app", "shortcut", 7)
        val folder = HomeFolder("group", "Group", listOf(personal, work))
        val custom = AppOverride("Name", CustomIconRef.Pack("example.icons", "icon"))
        val focus = AppFocusOptions(pauseSeconds = 5)
        val repo = openRepository()
        repo.update {
            it.copy(
                grid = it.grid.copy(
                    pinned = listOf(folder.key),
                    cells = mapOf(folder.key to GridCell(0, 0, 0)),
                    folders = mapOf(folder.id to folder),
                    dock = listOf(shortcut, workShortcut),
                ),
                vertical = it.vertical.copy(favorites = listOf(personal, work, shortcut, workShortcut)),
                appOverrides = mapOf(personal to custom, anotherActivity to custom, work to custom),
                hiddenApps = listOf(anotherActivity),
                focus = it.focus.copy(apps = mapOf(personal to focus, work to focus)),
                pinnedShortcuts = mapOf(shortcut to PinnedShortcut("One"), workShortcut to PinnedShortcut("Two")),
            )
        }
        for (key in listOf(personal, anotherActivity, work, shortcut, workShortcut)) repo.recordLaunch(key)
        repo.removePackage(RemovedPackage("example.app", null))
        val reopened = openRepository()
        val saved = reopened.settings.first()
        assertEquals(listOf(work), saved.grid.pinned)
        assertEquals(mapOf(work to GridCell(0, 0, 0)), saved.grid.cells)
        assertTrue(saved.grid.folders.isEmpty())
        assertEquals(listOf(workShortcut), saved.grid.dock)
        assertEquals(listOf(work, workShortcut), saved.vertical.favorites)
        assertEquals(mapOf(work to custom), saved.appOverrides)
        assertTrue(saved.hiddenApps.isEmpty())
        assertEquals(mapOf(work to focus), saved.focus.apps)
        assertEquals(setOf(workShortcut), saved.pinnedShortcuts.keys)
        val (counts, history) = reopened.launchUsage.first()
        assertEquals(setOf(work, workShortcut), counts.keys)
        assertEquals(counts.keys, history.keys)
    }

    @Test
    fun focusSettingsSurviveRestartAndAtomicRestore() = runBlocking {
        val focus = FocusSettings(
            apps = mapOf("a/.A" to AppFocusOptions(5, 30, true, "2026-12-06", 2400000)),
            active = true, untilEpochMillis = 1800000000000, grayscale = true,
            showHomeToggle = true, screenTimeGlance = true,
        )
        openRepository().update { it.copy(focus = focus) }
        assertEquals(focus, openRepository().settings.first().focus)
        openRepository().restoreSnapshot(LauncherSettings())
        assertEquals(FocusSettings(), openRepository().settings.first().focus)
    }

    @Test
    fun verticalAndGridFoldersWithSameIdSurviveRestartIndependently() = runBlocking {
        val gridFolder = HomeFolder("f1", "Grid", listOf("a/.Main", "b/.Main"))
        val verticalFolder = HomeFolder("f1", "Vertical", listOf("b/.Main", "c/.Main"))
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf(gridFolder.key), folders = mapOf(gridFolder.id to gridFolder)),
            vertical = VerticalLayoutState(favorites = listOf(verticalFolder.key), folders = mapOf(verticalFolder.id to verticalFolder)),
        )
        openRepository().restoreSnapshot(settings)
        val reopened = openRepository().settings.first()
        assertEquals(settings.grid, reopened.grid)
        assertEquals(settings.vertical, reopened.vertical)
    }

    @Test
    fun newAppsSettingAndPagePreferencesSurviveRestart() = runBlocking {
        assertEquals(true, openRepository().settings.first().grid.addNewApps)
        openRepository().update {
            it.copy(grid = it.grid.copy(addNewApps = false, defaultPage = 2, keptPages = setOf(2, 4)))
        }
        val grid = openRepository().settings.first().grid
        assertEquals(false, grid.addNewApps)
        assertEquals(2, grid.defaultPage)
        assertEquals(setOf(2, 4), grid.keptPages)
    }

    @Test
    fun lockHomeLayoutIsOffByDefaultAndSurvivesRestart() = runBlocking {
        assertEquals(false, openRepository().settings.first().lockHomeLayout)
        openRepository().update { it.copy(lockHomeLayout = true) }
        assertEquals(true, openRepository().settings.first().lockHomeLayout)
    }

    @Test
    fun verticalTextAlignmentDefaultsToStartAndSurvivesRestart() = runBlocking {
        assertEquals(VerticalTextAlignment.START, openRepository().settings.first().vertical.textAlignment)
        openRepository().update { it.copy(vertical = it.vertical.copy(textAlignment = VerticalTextAlignment.CENTER)) }
        assertEquals(VerticalTextAlignment.CENTER, openRepository().settings.first().vertical.textAlignment)
        openRepository().restoreSnapshot(LauncherSettings())
        assertEquals(VerticalTextAlignment.START, openRepository().settings.first().vertical.textAlignment)
    }

    @Test
    fun verticalFolderStyleDefaultsToInline() = runBlocking {
        assertEquals(VerticalFolderStyle.INLINE, openRepository().settings.first().vertical.folderStyle)
    }

    @Test
    fun emptyStoreYieldsDefaults() = runBlocking {
        val defaults = openRepository().settings.first()
        assertEquals(LauncherSettings(), defaults)
        assertFalse(defaults.contrastBoost)
        assertFalse(defaults.allowHomeRotation)
    }

    @Test
    fun allowHomeRotationPersistsAcrossRestarts() = runBlocking {
        val repo = openRepository()
        assertFalse(repo.settings.first().allowHomeRotation)
        repo.update { it.copy(allowHomeRotation = true) }
        assertTrue(openRepository().settings.first().allowHomeRotation)
        openRepository().update { it.copy(allowHomeRotation = false) }
        assertFalse(openRepository().settings.first().allowHomeRotation)
    }

    @Test
    fun contrastBoostPersistsAcrossRestarts() = runBlocking {
        val repo = openRepository()
        assertFalse(repo.settings.first().contrastBoost)
        repo.update { it.copy(contrastBoost = true) }
        assertTrue(openRepository().settings.first().contrastBoost)
        openRepository().update { it.copy(contrastBoost = false) }
        assertFalse(openRepository().settings.first().contrastBoost)
    }

    @Test
    fun wallpaperScrollFollowsTheStyleDefaultUntilExplicitlyChanged() = runBlocking {
        val repo = openRepository()
        val defaults = repo.settings.first().grid
        assertTrue(defaults.scrollsWallpaper(LauncherStyle.ANDROID))
        assertFalse(defaults.scrollsWallpaper(LauncherStyle.MINIMAL))
        repo.update { it.copy(grid = it.grid.copy(scrollWallpaper = false)) }
        val reloaded = openRepository()
        assertFalse(reloaded.settings.first().grid.scrollsWallpaper(LauncherStyle.ANDROID))
        reloaded.update { it.copy(grid = it.grid.copy(scrollWallpaper = true), style = LauncherStyle.GLASS) }
        val restored = openRepository().settings.first()
        assertTrue(restored.grid.scrollsWallpaper(restored.style))
    }

    @Test
    fun privateSpaceStartsHiddenAndRespectsAnExplicitOptIn() = runBlocking {
        val repo = openRepository()
        assertFalse(repo.settings.first().drawer.showPrivateSpace)
        repo.update { it.copy(drawer = it.drawer.copy(showPrivateSpace = true)) }
        assertTrue(openRepository().settings.first().drawer.showPrivateSpace)
    }

    @Test
    fun suggestionsFollowTheStyleUntilTheUserChoosesAndLaunchesBuildHistory() = runBlocking {
        val repo = openRepository()
        val fresh = repo.settings.first()
        assertTrue(fresh.drawer.showsSuggestions(LauncherStyle.ANDROID))
        assertFalse(fresh.drawer.showsSuggestions(LauncherStyle.MINIMAL))
        repo.update { it.copy(drawer = it.drawer.copy(showSuggestions = false)) }
        val reopened = openRepository()
        assertFalse(reopened.settings.first().drawer.showsSuggestions(LauncherStyle.ANDROID))
        reopened.update { it.copy(drawer = it.drawer.copy(showSuggestions = null)) }
        val again = openRepository()
        assertTrue(again.settings.first().drawer.showsSuggestions(LauncherStyle.ANDROID))

        again.recordLaunch("a/.M")
        again.recordLaunch("a/.M")
        val (counts, history) = again.launchUsage.first()
        assertEquals(2, counts.getValue("a/.M"))
        assertEquals(2, history.getValue("a/.M").slots.sum())
        again.setLaunchCounts(emptyMap())
        assertEquals(emptyMap<String, Int>() to emptyMap<String, LaunchStats>(), again.launchUsage.first())
    }

    @Test
    fun minimalListIconChoiceIsIndependentFromOtherStyles() = runBlocking {
        val repo = openRepository()
        val initial = repo.settings.first().vertical
        assertFalse(initial.showsIcons(LauncherStyle.MINIMAL))
        assertTrue(initial.showsIcons(LauncherStyle.ANDROID))
        repo.update {
            it.copy(vertical = it.vertical.withIcons(LauncherStyle.MINIMAL, true).withIcons(LauncherStyle.ANDROID, false))
        }
        val restored = openRepository().settings.first().vertical
        assertTrue(restored.showsIcons(LauncherStyle.MINIMAL))
        assertFalse(restored.showsIcons(LauncherStyle.ANDROID))
    }

    @Test
    fun layoutAndStyleAreStoredIndependently() = runBlocking {
        val repo = openRepository()
        repo.update { it.copy(style = LauncherStyle.GLASS) }
        repo.update { it.withLayout(LayoutMode.VERTICAL) }
        repo.update { it.copy(style = LauncherStyle.VIVID) }

        val restored = openRepository().settings.first()
        assertEquals(LayoutMode.VERTICAL, restored.layoutMode)
        assertEquals(LauncherStyle.VIVID, restored.style)
    }

    @Test
    fun everyStyleIsPersistedWithEveryLayout() = runBlocking {
        for (layout in LayoutMode.entries) for (style in LauncherStyle.entries) {
            val repo = openRepository()
            repo.update { it.withLayout(layout).copy(style = style) }
            val restored = openRepository().settings.first()
            assertEquals(layout, restored.layoutMode)
            assertEquals(style, restored.style)
        }
    }

    @Test
    fun gridAndVerticalFavoritesAreSeparateAndSurviveRestart() = runBlocking {
        val repo = openRepository()
        repo.update { it.withPlacement("a/.A", Placement.GRID_DOCK) }
        repo.update { it.withPlacement("b/.B", Placement.GRID_HOME) }
        repo.update { it.withPlacement("c/.C", Placement.VERTICAL_FAVORITES) }

        val restored = openRepository().settings.first()
        assertEquals(listOf("a/.A"), restored.grid.dock)
        assertEquals(listOf("b/.B"), restored.grid.pinned)
        assertEquals(listOf("c/.C"), restored.vertical.favorites)
    }

    @Test
    fun orderOfFavoritesIsPreserved() = runBlocking {
        val repo = openRepository()
        listOf("z/.Z", "a/.A", "m/.M").forEach { key -> repo.update { it.withPlacement(key, Placement.VERTICAL_FAVORITES) } }
        repo.update { it.withMoved("m/.M", Placement.VERTICAL_FAVORITES, -2) }

        assertEquals(listOf("m/.M", "z/.Z", "a/.A"), openRepository().settings.first().vertical.favorites)
    }

    @Test
    fun changingGridOptionsDoesNotTouchVerticalLayout() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                vertical = it.vertical.copy(
                    showIcons = false,
                    listPosition = ListPosition.TOP,
                    scrubberSide = ScrubberSide.LEFT,
                    scrubberSearchAnchor = false,
                    floatingSearchButton = true,
                    scrubberAutoHide = true,
                    swipeAppActions = false,
                    folderStyle = VerticalFolderStyle.POPUP,
                ),
            )
        }
        repo.update { it.copy(grid = it.grid.copy(columns = 6, showLabels = false)) }

        val restored = openRepository().settings.first()
        assertEquals(6, restored.grid.columns)
        assertFalse(restored.grid.showLabels)
        assertFalse(restored.vertical.showIcons)
        assertEquals(ListPosition.TOP, restored.vertical.listPosition)
        assertEquals(ScrubberSide.LEFT, restored.vertical.scrubberSide)
        assertFalse(restored.vertical.scrubberSearchAnchor)
        assertTrue(restored.vertical.floatingSearchButton)
        assertTrue(restored.vertical.scrubberAutoHide)
        assertFalse(restored.vertical.swipeAppActions)
        assertEquals(VerticalFolderStyle.POPUP, restored.vertical.folderStyle)
    }

    @Test
    fun outOfRangeValuesAreClamped() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                iconScale = 9f,
                textScale = 0.1f,
                wallpaperDim = 5f,
                grid = it.grid.copy(columns = 99, dock = (1..9).map { n -> "p$n/.A" }),
            )
        }
        val restored = openRepository().settings.first()
        assertEquals(LauncherSettings.MAX_ICON_SCALE, restored.iconScale, 0f)
        assertEquals(LauncherSettings.MIN_TEXT_SCALE, restored.textScale, 0f)
        assertEquals(LauncherSettings.MAX_WALLPAPER_DIM, restored.wallpaperDim, 0f)
        assertEquals(GridLayoutState.MAX_COLUMNS, restored.grid.columns)
        assertEquals(GridLayoutState.MAX_DOCK, restored.grid.dock.size)
    }

    @Test
    fun storeBackdropCanBeSavedAndRemoved() = runBlocking {
        openRepository().update { it.copy(homeBackdrop = HomeBackdrop.PRISM) }
        assertEquals(HomeBackdrop.PRISM, openRepository().settings.first().homeBackdrop)
        openRepository().update { it.copy(homeBackdrop = null) }
        assertEquals(null, openRepository().settings.first().homeBackdrop)
    }

    @Test
    fun offlineAndOnboardingFlagsPersist() = runBlocking {
        val repo = openRepository()
        repo.update { it.copy(offlineMode = true, onboardingCompleted = true, hiddenApps = listOf("h/.H")) }
        val restored = openRepository().settings.first()
        assertTrue(restored.offlineMode)
        assertTrue(restored.onboardingCompleted)
        assertEquals(listOf("h/.H"), restored.hiddenApps)
        assertFalse(restored.webSearchAllowed)
    }

    @Test
    fun unknownStoredEnumFallsBackToDefault() {
        val prefs = androidx.datastore.preferences.core.mutablePreferencesOf(
            Keys.style to "HOLOGRAM",
            Keys.homeBackdrop to "future-background",
            Keys.layoutMode to "RADIAL",
        )
        val settings = prefs.toSettings()
        assertEquals(LauncherSettings().style, settings.style)
        assertEquals(LauncherSettings().layoutMode, settings.layoutMode)
        assertEquals(null, settings.homeBackdrop)
    }

    // region home pages

    @Test
    fun rowsAndPagedCellsSurviveARestart() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                grid = GridLayoutState(
                    columns = 5,
                    rows = 7,
                    pinned = listOf("a", "b", "c"),
                    dock = listOf("d"),
                    cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(4, 6, 2), "c" to GridCell(1, 3, 1)),
                    configured = true,
                ),
            )
        }
        val restored = openRepository().settings.first().grid
        assertEquals(5, restored.columns)
        assertEquals(7, restored.rows)
        assertEquals(GridCell(4, 6, 2), restored.cells["b"])
        assertEquals(GridCell(1, 3, 1), restored.cells["c"])
        assertEquals(listOf("d"), restored.dock)
    }

    @Test
    fun rowsDefaultToFiveAndAreClamped() = runBlocking {
        assertEquals(5, openRepository().settings.first().grid.rows)
        val repo = openRepository()
        repo.update { it.copy(grid = it.grid.copy(rows = 99)) }
        assertEquals(GridLayoutState.MAX_ROWS, repo.settings.first().grid.rows)
        repo.update { it.copy(grid = it.grid.copy(rows = 1)) }
        assertEquals(GridLayoutState.MIN_ROWS, repo.settings.first().grid.rows)
    }

    @Test
    fun gridSavedBeforePagesLoadsIntoPageZeroAndSpillsDeterministically() = runBlocking {
        // What an older build wrote: no rows key, cells as x:y:key on one tall page.
        val job = Job().also { scopes += it }
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        store.edit { prefs ->
            prefs[Keys.gridPinned] = "a\nb\nc"
            prefs[Keys.gridCells] = "0:0:a\n1:6:b\n2:11:c"
            prefs[Keys.gridConfigured] = true
        }
        val loaded = SettingsRepository(store).settings.first().grid
        assertEquals(GridLayoutState.DEFAULT_ROWS, loaded.rows)
        assertEquals(GridCell(1, 6, 0), loaded.cells["b"]) // stored as read: page 0, tall row
        val resolved = ClassicPlacement.resolve(loaded.columns, loaded.pinned, loaded.cells, emptyList(), loaded.rows)
        assertEquals(GridCell(0, 0, 0), resolved["a"])
        assertEquals(GridCell(1, 1, 1), resolved["b"])
        assertEquals(GridCell(2, 1, 2), resolved["c"])
        // The next write stores the paged cells, and reading them back gives the same picture.
        val repo = SettingsRepository(store)
        repo.update { it.copy(grid = it.grid.copy(cells = resolved)) }
        val after = repo.settings.first().grid
        assertEquals(resolved, ClassicPlacement.resolve(after.columns, after.pinned, after.cells, emptyList(), after.rows))
        assertEquals(GridCell(1, 1, 1), after.cells["b"])
    }

    // endregion

    @Test fun searchProvidersAndKeyboardSurviveRestartIndependently() = runBlocking {
        val changed = SearchSettings(apps = false, shortcuts = false, systemSettings = false,
            contacts = true, calculator = false, autoKeyboard = true, autoLaunchSingleMatch = true,
            webSearchEngine = WebSearchEngine.CUSTOM, webSearchCustomUrl = "https://example.org/?q=%s")
        openRepository().update { it.copy(search = changed, webSearchHandoff = false) }
        val restored = openRepository().settings.first()
        assertEquals(changed, restored.search)
        assertFalse(restored.webSearchHandoff)
        openRepository().update { it.copy(search = it.search.copy(apps = true)) }
        assertEquals(changed.copy(apps = true), openRepository().settings.first().search)
    }

    @Test fun searchOptionsRoundTripInBackup() {
        val settings = LauncherSettings(search = SearchSettings(apps = false, shortcuts = false,
            systemSettings = false, contacts = true, calculator = false, autoKeyboard = true, autoLaunchSingleMatch = true))
        val decoded = BackupCodec.decodeBackup(BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings)))
            as BackupImportResult.Success
        assertEquals(settings.search, decoded.settings.search)
    }

    @Test fun contactsAreOffByDefaultAndOfflineDoesNotDisableLocalProviders() {
        assertFalse(LauncherSettings().search.contacts)
        assertFalse(LauncherSettings().search.autoLaunchSingleMatch)
        val offline = LauncherSettings(offlineMode = true)
        assertEquals(SearchSettings(), offline.search)
        assertFalse(offline.webSearchAllowed)
    }

    @Test fun atAGlanceSettingsSurviveRestartAndDefaultToPixelStyle() = runBlocking {
        assertEquals(AtAGlanceSettings(), openRepository().settings.first().atAGlance)
        val custom = AtAGlanceSettings(
            dateFormat = AtAGlanceDateFormat.LONG,
            showAlarm = false,
            showCalendarEvents = true,
            showBattery = false,
            tapOpensCalendar = false,
            showMedia = false,
        )
        openRepository().update { it.copy(atAGlance = custom) }
        assertEquals(custom, openRepository().settings.first().atAGlance)
    }

    @Test fun mediaCardSwitchesDefaultOnAndSurviveRestart() = runBlocking {
        assertEquals(true, openRepository().settings.first().vertical.showMedia)
        openRepository().update { it.copy(vertical = it.vertical.copy(showMedia = false)) }
        assertEquals(false, openRepository().settings.first().vertical.showMedia)
    }

    @Test fun hapticsEnabledDefaultsOnAndSurvivesRestartAndRestore() = runBlocking {
        assertTrue(openRepository().settings.first().hapticsEnabled)
        openRepository().update { it.copy(hapticsEnabled = false) }
        assertFalse(openRepository().settings.first().hapticsEnabled)
        openRepository().restoreSnapshot(LauncherSettings(hapticsEnabled = true))
        assertTrue(openRepository().settings.first().hapticsEnabled)
        openRepository().restoreSnapshot(LauncherSettings(hapticsEnabled = false))
        assertFalse(openRepository().settings.first().hapticsEnabled)
    }

    @Test fun dailyFocusCountersPersistAcrossRestartsAndClearOnPackageRemoval() = runBlocking {
        val day = "2026-12-13"
        val repo = openRepository()
        repo.recordDailyAppOpen("com.a/.A", nowMillis = 1_000_000L, day = day)
        repo.recordDailyAppOpen("com.a/.A", nowMillis = 1_005_000L, day = day)
        repo.recordDailyAppOpen("com.b/.B", nowMillis = 1_010_000L, day = day)
        repo.recordMindfulSkip(day = day, nowMillis = 1_015_000L)

        val restored = openRepository().dailyFocusCounters.first()
        assertEquals(day, restored.day)
        assertEquals(2, restored.opens["com.a/.A"])
        assertEquals(1, restored.opens["com.b/.B"])
        assertEquals(1_005_000L, restored.lastLaunched["com.a/.A"])
        assertEquals(1, restored.mindfulSkips)

        openRepository().removePackage(RemovedPackage("com.a", null))
        val afterRemove = openRepository().dailyFocusCounters.first()
        assertFalse("com.a/.A" in afterRemove.opens)
        assertFalse("com.a/.A" in afterRemove.lastLaunched)
        assertEquals(1, afterRemove.opens["com.b/.B"])
        assertEquals(1, afterRemove.mindfulSkips)
    }
}
