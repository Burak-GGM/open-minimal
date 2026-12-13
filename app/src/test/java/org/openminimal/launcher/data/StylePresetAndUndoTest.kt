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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StylePresetAndUndoTest {
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("presets-undo-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    private fun openRepository(): SettingsRepository {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        scopes.clear()
        val job = Job()
        scopes += job
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        return SettingsRepository(store)
    }

    @Test
    fun builtInPresetsMatchProductSpecification() {
        assertEquals(4, StylePreset.builtInPresets.size)

        val stock = StylePreset.StockAndroid
        assertEquals(LauncherStyle.ANDROID, stock.style)
        assertTrue(stock.appearance.showDock)
        assertFalse(stock.appearance.homeTextOnly)
        assertEquals(SearchBarPosition.BOTTOM, stock.appearance.searchBarPosition)
        assertTrue(stock.matches(LauncherSettings()))

        val minimalText = StylePreset.MinimalText
        assertEquals(LauncherStyle.MINIMAL, minimalText.style)
        assertTrue(minimalText.appearance.homeTextOnly)
        assertFalse(minimalText.appearance.showDock)
        assertEquals(SearchBarPosition.HIDDEN, minimalText.appearance.searchBarPosition)

        val glass = StylePreset.Glass
        assertEquals(LauncherStyle.GLASS, glass.style)
        assertEquals(IconShape.SQUIRCLE, glass.appearance.iconShape)

        val dense = StylePreset.DenseWidgets
        assertEquals(Density.COMPACT, dense.density)
        assertTrue(dense.iconScale < 1f)
        assertTrue(dense.textScale < 1f)
    }

    @Test
    fun applyingPresetOnlyChangesLooksAndLeavesPlacementsLayoutsAndAppsUntouched() {
        val initial = LauncherSettings(
            onboardingCompleted = true,
            layoutMode = LayoutMode.GRID,
            style = LauncherStyle.VIVID,
            themeMode = ThemeMode.LIGHT,
            density = Density.SPACIOUS,
            iconScale = 1.3f,
            textScale = 1.25f,
            wallpaperDim = 0.25f,
            hideStatusBar = true,
            reduceMotion = true,
            offlineMode = true,
            hiddenApps = listOf("com.hidden/.App"),
            gestures = GestureSettings(doubleTap = DoubleTapAction.OPEN_DRAWER),
            drawer = DrawerSettings(layout = DrawerLayout.LIST, columns = 6, sort = DrawerSort.MOST_USED),
            grid = GridLayoutState(
                columns = 5,
                rows = 6,
                pinned = listOf("a/.A", "b/.B"),
                dock = listOf("d/.D"),
                cells = mapOf("a/.A" to GridCell(1, 2, page = 0), "b/.B" to GridCell(4, 5, page = 1)),
                configured = true,
            ),
            vertical = VerticalLayoutState(
                showIcons = true,
                listPosition = ListPosition.BOTTOM,
                favorites = listOf("v/.V"),
                configured = true,
            ),
        )

        val afterMinimal = StylePreset.MinimalText.applyTo(initial)
        // Visual properties updated to Minimal text preset:
        assertEquals(LauncherStyle.MINIMAL, afterMinimal.style)
        assertTrue(afterMinimal.appearance.homeTextOnly)
        assertFalse(afterMinimal.appearance.showDock)
        assertEquals(SearchBarPosition.HIDDEN, afterMinimal.appearance.searchBarPosition)
        assertTrue(StylePreset.MinimalText.matches(afterMinimal))

        // Non-visual properties (layouts, placements, cells, hidden apps, gestures, drawer, privacy) untouched:
        assertEquals(initial.layoutMode, afterMinimal.layoutMode)
        assertEquals(initial.grid, afterMinimal.grid)
        assertEquals(initial.vertical, afterMinimal.vertical)
        assertEquals(initial.hiddenApps, afterMinimal.hiddenApps)
        assertEquals(initial.gestures, afterMinimal.gestures)
        assertEquals(initial.drawer, afterMinimal.drawer)
        assertEquals(initial.offlineMode, afterMinimal.offlineMode)
        assertEquals(initial.hideStatusBar, afterMinimal.hideStatusBar)
        assertEquals(initial.reduceMotion, afterMinimal.reduceMotion)
    }

    @Test
    fun presetApplyAndSingleLevelUndoRestoresExactPreviousLook() {
        val undo = UndoTracker()
        val customLook = LauncherSettings(
            style = LauncherStyle.VIVID,
            themeMode = ThemeMode.DARK,
            density = Density.SPACIOUS,
            iconScale = 1.25f,
            textScale = 1.15f,
            wallpaperDim = 0.2f,
            appearance = AppearanceSettings(
                iconShape = IconShape.CIRCLE,
                accentColor = AccentColor.CORAL,
                font = LauncherFont.SERIF,
                dockBackgroundOpacity = 0.5f,
            ),
            grid = GridLayoutState(pinned = listOf("app/.One"), cells = mapOf("app/.One" to GridCell(2, 3, 1)), configured = true),
        )

        val applied = StylePreset.DenseWidgets.applyTo(customLook)
        val token = undo.recordIfChanged(customLook, applied)
        assertNotNull(token)
        assertTrue(StylePreset.DenseWidgets.matches(applied))

        val snapshot = undo.consume(token)
        assertNotNull(snapshot)
        assertEquals(customLook, snapshot!!.settings)
        assertNull(undo.consume(token))
    }

    @Test
    fun undoRestoresGridCellCoordinatesOnRemoveAndHomePlacementsOnHide() {
        val undo = UndoTracker()
        val before = LauncherSettings(
            grid = GridLayoutState(
                columns = 4,
                rows = 5,
                pinned = listOf("app/.Camera", "app/.Maps"),
                dock = listOf("app/.Phone"),
                cells = mapOf(
                    "app/.Camera" to GridCell(3, 4, page = 2),
                    "app/.Maps" to GridCell(0, 1, page = 0),
                ),
                configured = true,
            ),
            vertical = VerticalLayoutState(
                favorites = listOf("app/.Camera", "app/.Phone"),
                configured = true,
            ),
        )

        // Removing from home drops the app and its cell; Undo brings back the exact cell on page 2.
        val afterRemove = before.withoutPlacement("app/.Camera", Placement.GRID_HOME).normalized()
        assertFalse("app/.Camera" in afterRemove.grid.pinned)
        assertFalse("app/.Camera" in afterRemove.grid.cells)
        val removeToken = undo.recordIfChanged(before, afterRemove)!!
        assertEquals(before, undo.consume(removeToken)!!.settings)

        // Hiding an app removes it from grid, dock, and favorites; Undo brings back all placements and un-hides.
        val afterHide = before.withHidden("app/.Camera", true).normalized()
        assertTrue("app/.Camera" in afterHide.hiddenApps)
        assertFalse("app/.Camera" in afterHide.grid.pinned)
        assertFalse("app/.Camera" in afterHide.vertical.favorites)
        val hideToken = undo.recordIfChanged(before, afterHide)!!
        assertEquals(before, undo.consume(hideToken)!!.settings)
    }

    @Test
    fun undoRestoresRemovedClassicGridAndDockFolders() {
        val undo = UndoTracker()
        val homeFolder = HomeFolder("f1", "Social", listOf("app/.Chat", "app/.Mail"))
        val dockFolder = HomeFolder("f2", "Tools", listOf("app/.Calc", "app/.Clock"))
        val before = LauncherSettings(
            grid = GridLayoutState(
                columns = 4,
                rows = 5,
                pinned = listOf(homeFolder.key, "app/.Maps"),
                dock = listOf(dockFolder.key, "app/.Phone"),
                cells = mapOf(
                    homeFolder.key to GridCell(1, 2, page = 0),
                    "app/.Maps" to GridCell(0, 0, page = 0),
                ),
                folders = mapOf(homeFolder.id to homeFolder, dockFolder.id to dockFolder),
                configured = true,
            ),
        )
        val context = GridContext(columns = 4, rows = 5, blocked = emptyList())

        assertEquals(Placement.GRID_HOME, before.grid.folderRemovalPlacement(homeFolder.id))
        assertEquals(Placement.GRID_DOCK, before.grid.folderRemovalPlacement(dockFolder.id))

        val afterHomeRemove = before.withFolderRemoved(homeFolder.id, context).normalized()
        assertFalse(homeFolder.id in afterHomeRemove.grid.folders)
        val homeToken = undo.recordIfChanged(before, afterHomeRemove)!!
        assertEquals(before, undo.consume(homeToken)!!.settings)

        val afterDockRemove = before.withFolderRemoved(dockFolder.id, context).normalized()
        assertFalse(dockFolder.id in afterDockRemove.grid.folders)
        val dockToken = undo.recordIfChanged(before, afterDockRemove)!!
        assertEquals(before, undo.consume(dockToken)!!.settings)
    }

    @Test
    fun newerDestructiveActionSupersedesStaleUndoToken() {
        val undo = UndoTracker()
        val s0 = LauncherSettings(style = LauncherStyle.ANDROID)
        val s1 = StylePreset.Glass.applyTo(s0)
        val token1 = undo.recordIfChanged(s0, s1)!!

        val s2 = StylePreset.MinimalText.applyTo(s1)
        val token2 = undo.recordIfChanged(s1, s2)!!

        assertNull(undo.consume(token1))
        assertEquals(s1, undo.consume(token2)!!.settings)
    }

    @Test
    fun presetJsonShareAndImportRoundTripsAndValidatesVersion() {
        val source = LauncherSettings(
            style = LauncherStyle.GLASS,
            themeMode = ThemeMode.DARK,
            density = Density.COMPACT,
            iconScale = 0.95f,
            textScale = 1.1f,
            wallpaperDim = 0.3f,
            appearance = AppearanceSettings(
                iconTreatment = IconTreatment.MONOCHROME,
                iconShape = IconShape.ROUNDED_SQUARE,
                showDock = false,
                drawerBackgroundOpacity = 0.4f,
                accentColor = AccentColor.BLUE,
            ),
        )
        val saved = StylePreset.fromSettings("orig_id", "Midnight Glass", source)
        val json = BackupCodec.encodePreset(saved)

        val imported = BackupCodec.decodePreset(json, assignedId = "imported_id")
        assertTrue(imported is PresetImportResult.Success)
        val importedPreset = (imported as PresetImportResult.Success).preset
        assertEquals("imported_id", importedPreset.id)
        assertEquals("Midnight Glass", importedPreset.name)
        assertFalse(importedPreset.builtIn)
        assertEquals(saved.copy(id = "imported_id"), importedPreset)

        val futureJson = JSONObject(json).apply { put("version", 5) }.toString()
        assertEquals(
            PresetImportResult.VersionMismatch(foundVersion = 5, supportedVersion = 1),
            BackupCodec.decodePreset(futureJson, assignedId = "x"),
        )

        val backupJson = BackupCodec.encodeBackup(LauncherBackupPayload(settings = source))
        assertTrue(BackupCodec.decodePreset(backupJson, assignedId = "x") is PresetImportResult.InvalidFormat)
    }

    @Test
    fun userPresetsPersistRenameDeleteAndSurviveRestartInRepository() = runBlocking {
        val repo = openRepository()
        val p1 = StylePreset.fromSettings("p1", "Warm Serif", LauncherSettings(style = LauncherStyle.MINIMAL))
        val p2 = StylePreset.fromSettings("p2", "Bold Neon", LauncherSettings(style = LauncherStyle.VIVID))

        repo.savePreset(p1)
        repo.savePreset(p2)
        repo.savePreset(StylePreset.StockAndroid) // built-ins are never persisted as user presets

        val afterSave = openRepository().presets.first()
        assertEquals(listOf(p1, p2), afterSave)

        openRepository().renamePreset("p1", "Calm Serif")
        val afterRename = openRepository().presets.first()
        assertEquals("Calm Serif", afterRename.first { it.id == "p1" }.name)

        openRepository().deletePreset("p1")
        val afterDelete = openRepository().presets.first()
        assertEquals(listOf(p2), afterDelete)
    }
}
