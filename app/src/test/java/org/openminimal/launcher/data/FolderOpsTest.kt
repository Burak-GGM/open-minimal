package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.openminimal.launcher.widget.CellRect

class FolderOpsTest {
    private val none = emptyList<CellRect>()
    private val context = GridContext(columns = 4, rows = 5, blocked = none)
    private fun cell(x: Int, y: Int, page: Int = 0) = GridCell(x, y, page)

    private fun home(
        pinned: List<String> = emptyList(),
        dock: List<String> = emptyList(),
        cells: Map<String, GridCell> = emptyMap(),
        folders: Map<String, HomeFolder> = emptyMap(),
    ) = LauncherSettings(
        grid = GridLayoutState(
            pinned = pinned,
            dock = dock,
            cells = cells,
            folders = folders,
            configured = true,
        ),
    )

    private lateinit var storeFile: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        storeFile = File(Files.createTempDirectory("folder-settings-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        storeFile.parentFile?.deleteRecursively()
    }

    private fun openRepository(): SettingsRepository {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        scopes.clear()
        val job = Job()
        scopes += job
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { storeFile }
        return SettingsRepository(store)
    }

    // region create

    @Test
    fun createFolderFromTwoHomeAppsPlacesFolderAtTargetCell() {
        val s = home(
            pinned = listOf("a", "b", "c"),
            cells = mapOf("a" to cell(0, 0), "b" to cell(2, 1), "c" to cell(3, 4)),
        )
        val created = s.withFolderCreated("b", "a", context)
        val folder = created.grid.folders.values.single()
        assertEquals(HomeFolder.DEFAULT_NAME, folder.name)
        assertEquals(listOf("b", "a"), folder.apps)
        assertEquals(cell(2, 1), created.grid.cells[folder.key])
        assertEquals(cell(3, 4), created.grid.cells["c"])
        assertEquals(listOf(folder.key, "c"), created.grid.pinned)
        assertFalse("a" in created.grid.pinned)
        assertFalse("b" in created.grid.pinned)
    }

    @Test
    fun createFolderOnDockReplacesTargetSlotAndRemovesDraggedFromHome() {
        val s = home(
            pinned = listOf("a", "c"),
            dock = listOf("d1", "d2"),
            cells = mapOf("a" to cell(0, 0), "c" to cell(1, 0)),
        )
        val created = s.withFolderCreated("d1", "a", context)
        val folder = created.grid.folders.values.single()
        assertEquals(listOf("d1", "a"), folder.apps)
        assertEquals(listOf(folder.key, "d2"), created.grid.dock)
        assertEquals(listOf("c"), created.grid.pinned)
        assertEquals(cell(1, 0), created.grid.cells["c"])
    }

    @Test
    fun createFolderFromTwoDockAppsShrinksDockByOne() {
        val s = home(dock = listOf("d1", "d2", "d3"))
        val created = s.withFolderCreated("d2", "d1", context)
        val folder = created.grid.folders.values.single()
        assertEquals(listOf("d2", "d1"), folder.apps)
        assertEquals(listOf(folder.key, "d3"), created.grid.dock)
    }

    @Test
    fun createFolderFromDrawerAppLeavesExistingHomeIconsUntouched() {
        val s = home(
            pinned = listOf("a", "b"),
            cells = mapOf("a" to cell(0, 0), "b" to cell(3, 2)),
        )
        val created = s.withFolderCreated("a", "drawerApp", context)
        val folder = created.grid.folders.values.single()
        assertEquals(listOf("a", "drawerApp"), folder.apps)
        assertEquals(cell(0, 0), created.grid.cells[folder.key])
        assertEquals(cell(3, 2), created.grid.cells["b"])
    }

    @Test
    fun createFolderOntoExistingFolderAddsAppInstead() {
        val f1 = HomeFolder("f1", "Games", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key, "c"),
            cells = mapOf(f1.key to cell(0, 0), "c" to cell(1, 0)),
            folders = mapOf("f1" to f1),
        )
        val updated = s.withFolderCreated(f1.key, "c", context)
        assertEquals(1, updated.grid.folders.size)
        assertEquals(listOf("a", "b", "c"), updated.grid.folders["f1"]?.apps)
        assertEquals(listOf(f1.key), updated.grid.pinned)
    }

    // endregion

    // region add, reorder, rename

    @Test
    fun addAppToFolderAppendsAndDeduplicates() {
        val f1 = HomeFolder("f1", "Work", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key, "c"),
            cells = mapOf(f1.key to cell(1, 1), "c" to cell(2, 2)),
            folders = mapOf("f1" to f1),
        )
        val added = s.withAppAddedToFolder("f1", "c", context)
        assertEquals(listOf("a", "b", "c"), added.grid.folders["f1"]?.apps)
        assertFalse("c" in added.grid.pinned)
        assertEquals(added, added.withAppAddedToFolder("f1", "b", context))
    }

    @Test
    fun reorderAndMoveInsideFolderRespectBounds() {
        val f1 = HomeFolder("f1", "Media", listOf("a", "b", "c"))
        val s = home(pinned = listOf(f1.key), cells = mapOf(f1.key to cell(0, 0)), folders = mapOf("f1" to f1))

        val reordered = s.withFolderAppReordered("f1", "c", 0)
        assertEquals(listOf("c", "a", "b"), reordered.grid.folders["f1"]?.apps)

        val moved = reordered.withFolderAppMoved("f1", "a", 1)
        assertEquals(listOf("c", "b", "a"), moved.grid.folders["f1"]?.apps)
        assertEquals(moved, moved.withFolderAppMoved("f1", "a", 5))
    }

    @Test
    fun renameFolderSanitizesBlankAndLongNames() {
        val f1 = HomeFolder("f1", "Old", listOf("a", "b"))
        val s = home(pinned = listOf(f1.key), folders = mapOf("f1" to f1))

        assertEquals("Finance", s.withFolderRenamed("f1", "  Finance  ").grid.folders["f1"]?.name)
        assertEquals(HomeFolder.DEFAULT_NAME, s.withFolderRenamed("f1", "   ").grid.folders["f1"]?.name)
        // The view model passes the localized default for an emptied name.
        assertEquals("Klasör", s.withFolderRenamed("f1", "  ", defaultName = "Klasör").grid.folders["f1"]?.name)
        val longName = "X".repeat(HomeFolder.MAX_NAME_LENGTH + 15)
        assertEquals(HomeFolder.MAX_NAME_LENGTH, s.withFolderRenamed("f1", longName).grid.folders["f1"]?.name?.length)
    }

    // endregion

    // region remove, dissolve, hidden, uninstalled

    @Test
    fun dragLastSecondAppOutToHomeCellDissolvesFolderIntoRemainingApp() {
        val f1 = HomeFolder("f1", "Tools", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key),
            cells = mapOf(f1.key to cell(0, 0)),
            folders = mapOf("f1" to f1),
        )
        val after = s.withFolderAppDroppedToGrid("f1", "b", cell(2, 3), context)
        assertTrue(after.grid.folders.isEmpty())
        assertEquals(cell(0, 0), after.grid.cells["a"])
        assertEquals(cell(2, 3), after.grid.cells["b"])
        assertEquals(listOf("a", "b"), after.grid.pinned)
    }

    @Test
    fun dragOutOfDockFolderDissolvesDockFolderIntoRemainingApp() {
        val f1 = HomeFolder("f1", "Chat", listOf("a", "b"))
        val s = home(
            dock = listOf("d1", f1.key),
            folders = mapOf("f1" to f1),
        )
        val after = s.withFolderAppDroppedToGrid("f1", "a", cell(1, 2), context)
        assertTrue(after.grid.folders.isEmpty())
        assertEquals(listOf("d1", "b"), after.grid.dock)
        assertEquals(cell(1, 2), after.grid.cells["a"])
    }

    @Test
    fun dragOutOfHomeFolderToDockDissolvesFolderAndInsertsInDock() {
        val f1 = HomeFolder("f1", "Chat", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key),
            dock = listOf("d1"),
            cells = mapOf(f1.key to cell(0, 1)),
            folders = mapOf("f1" to f1),
        )
        val after = s.withFolderAppDroppedToDock("f1", "b", index = 0, replace = false, context = context)
        assertTrue(after.grid.folders.isEmpty())
        assertEquals(listOf("b", "d1"), after.grid.dock)
        assertEquals(cell(0, 1), after.grid.cells["a"])
    }

    @Test
    fun movingFolderBetweenHomeCellsAndDockPreservesFolderContents() {
        val f1 = HomeFolder("f1", "Tools", listOf("a", "b", "c"))
        val s = home(
            pinned = listOf(f1.key, "x"),
            dock = listOf("d1"),
            cells = mapOf(f1.key to cell(0, 0), "x" to cell(1, 0)),
            folders = mapOf("f1" to f1),
        )
        val movedCell = s.withGridIconDropped(f1.key, cell(2, 2, 1), 4, none, 5)
        assertEquals(cell(2, 2, 1), movedCell.grid.cells[f1.key])
        assertEquals(f1, movedCell.grid.folders["f1"])

        val movedToDock = movedCell.withDockDrop(f1.key, index = 1, replace = false, context = context)
        assertEquals(listOf("d1", f1.key), movedToDock.grid.dock)
        assertFalse(f1.key in movedToDock.grid.pinned)
        assertEquals(f1, movedToDock.grid.folders["f1"])
    }

    @Test
    fun dragOutOfFolderIntoAnotherFolderMovesAppAndDissolvesSourceIfOneLeft() {
        val f1 = HomeFolder("f1", "One", listOf("a", "b"))
        val f2 = HomeFolder("f2", "Two", listOf("c", "d"))
        val s = home(
            pinned = listOf(f1.key, f2.key),
            cells = mapOf(f1.key to cell(0, 0), f2.key to cell(1, 0)),
            folders = mapOf("f1" to f1, "f2" to f2),
        )
        val after = s.withFolderAppDroppedToGrid("f1", "b", cell(1, 0), context)
        assertNull(after.grid.folders["f1"])
        assertEquals(cell(0, 0), after.grid.cells["a"])
        assertEquals(listOf("c", "d", "b"), after.grid.folders["f2"]?.apps)
    }

    @Test
    fun moveOutOfFolderPlacesAppInFreeCellAndDissolvesIfNeeded() {
        val f1 = HomeFolder("f1", "Tools", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key),
            cells = mapOf(f1.key to cell(0, 0, page = 1)),
            folders = mapOf("f1" to f1),
        )
        val after = s.withAppMovedOutOfFolder("f1", "b", context)
        assertTrue(after.grid.folders.isEmpty())
        assertEquals(cell(0, 0, page = 1), after.grid.cells["a"])
        assertEquals(cell(1, 0, page = 1), after.grid.cells["b"])
    }

    @Test
    fun removeFolderReturnsAllAppsToFreeCellsWithoutDisturbingOthers() {
        val f1 = HomeFolder("f1", "Social", listOf("a", "b", "c"))
        val s = home(
            pinned = listOf("x", f1.key),
            cells = mapOf("x" to cell(0, 0), f1.key to cell(1, 0)),
            folders = mapOf("f1" to f1),
        )
        val removed = s.withFolderRemoved("f1", context)
        assertTrue(removed.grid.folders.isEmpty())
        assertEquals(cell(0, 0), removed.grid.cells["x"])
        assertEquals(cell(1, 0), removed.grid.cells["a"])
        assertEquals(cell(2, 0), removed.grid.cells["b"])
        assertEquals(cell(3, 0), removed.grid.cells["c"])
    }

    @Test
    fun removeDockFolderKeepsFirstAppInDockAndPutsRestInFreeHomeCells() {
        val f1 = HomeFolder("f1", "Social", listOf("a", "b", "c"))
        val s = home(
            pinned = listOf("x"),
            dock = listOf("d1", f1.key),
            cells = mapOf("x" to cell(0, 0)),
            folders = mapOf("f1" to f1),
        )
        val removed = s.withFolderRemoved("f1", context)
        assertTrue(removed.grid.folders.isEmpty())
        assertEquals(listOf("d1", "a"), removed.grid.dock)
        assertEquals(cell(0, 0), removed.grid.cells["x"])
        assertEquals(cell(1, 0), removed.grid.cells["b"])
        assertEquals(cell(2, 0), removed.grid.cells["c"])
    }

    @Test
    fun aFolderLeftWithOneAppTurnsBackIntoThatAppInItsCellOrDockSlot() {
        val home = GridLayoutState(
            pinned = listOf("x", "folder:f1"),
            dock = listOf("d", "folder:f2"),
            cells = mapOf("x" to cell(0, 0), "folder:f1" to cell(2, 3)),
            folders = mapOf(
                "f1" to HomeFolder("f1", "One", listOf("a")),
                "f2" to HomeFolder("f2", "Two", listOf("b")),
            ),
        ).normalized()
        assertTrue(home.folders.isEmpty())
        assertEquals(cell(2, 3), home.cells["a"])
        assertEquals(listOf("x", "a"), home.pinned)
        assertEquals(listOf("d", "b"), home.dock)
    }

    @Test
    fun removingAnAppDraggedOutOfAFolderCollapsesTheFolderOntoTheLastApp() {
        val f1 = HomeFolder("f1", "Tools", listOf("a", "b"))
        val s = home(pinned = listOf(f1.key), cells = mapOf(f1.key to cell(1, 1)), folders = mapOf("f1" to f1))
        val after = s.withoutPlacement("b", Placement.GRID_HOME).normalized()
        assertTrue(after.grid.folders.isEmpty())
        assertEquals(listOf("a"), after.grid.pinned)
        assertEquals(cell(1, 1), after.grid.cells["a"])

        val f2 = HomeFolder("f2", "Dock", listOf("a", "b", "c"))
        val dock = home(dock = listOf(f2.key), folders = mapOf("f2" to f2))
        val fromDock = dock.withoutPlacement("c", Placement.GRID_DOCK).normalized()
        assertEquals(listOf("a", "b"), fromDock.grid.folders["f2"]?.apps)
        assertEquals(listOf(f2.key), fromDock.grid.dock)
    }

    @Test
    fun emptyFolderDisappearsOnNormalize() {
        val empty = HomeFolder("f1", "Empty", emptyList())
        val normalized = GridLayoutState(
            pinned = listOf(empty.key, "a"),
            cells = mapOf(empty.key to cell(0, 0), "a" to cell(1, 0)),
            folders = mapOf("f1" to empty),
        ).normalized()
        assertTrue(normalized.folders.isEmpty())
        assertEquals(listOf("a"), normalized.pinned)
        assertFalse(empty.key in normalized.cells)
    }

    @Test
    fun hidingAndUninstallingAppsDropFromFoldersAndDissolveWhenOneRemains() {
        val f1 = HomeFolder("f1", "Work", listOf("a", "b"))
        val f2 = HomeFolder("f2", "Extra", listOf("c", "d", "e"))
        val s = home(
            pinned = listOf(f1.key, f2.key),
            cells = mapOf(f1.key to cell(0, 0), f2.key to cell(1, 0)),
            folders = mapOf("f1" to f1, "f2" to f2),
        )
        val afterHide = s.withHidden("b", true)
        assertNull(afterHide.grid.folders["f1"])
        assertEquals(cell(0, 0), afterHide.grid.cells["a"])
        assertEquals(setOf(Placement.GRID_HOME), afterHide.placements("a"))
        assertTrue(afterHide.placements("b").isEmpty())

        val afterUninstall = afterHide.withInstalledApps(setOf("a", "c"))
        assertTrue(afterUninstall.grid.folders.isEmpty())
        assertEquals(cell(0, 0), afterUninstall.grid.cells["a"])
        assertEquals(cell(1, 0), afterUninstall.grid.cells["c"])
    }

    @Test
    fun verticalSeedingExpandsFolderAppsInsteadOfStoringFolderKeys() {
        val f1 = HomeFolder("f1", "Work", listOf("a", "b"))
        val s = home(
            pinned = listOf(f1.key, "c"),
            dock = listOf("d1"),
            folders = mapOf("f1" to f1),
        )
        val vertical = s.withLayout(LayoutMode.VERTICAL).vertical
        assertEquals(listOf("d1", "a", "b", "c"), vertical.favorites)
    }

    // endregion

    // region persistence and migration

    @Test
    fun folderCodecRoundTripsSpecialCharactersAndSkipsMalformedLines() {
        val f1 = HomeFolder("f1", "Work\t&\nPlay %100", listOf("pkg.a/.Main", "pkg.b/.Main"))
        val f2 = HomeFolder("f2", "Social 🚀", listOf("pkg.c/.C", "pkg.d/.D", "pkg.e/.E"))
        val encoded = FolderCodec.encode(listOf(f1, f2))
        val decoded = FolderCodec.decode(encoded)
        assertEquals(mapOf("f1" to f1, "f2" to f2), decoded)

        val noisy = "$encoded\nbadline\n\tNoId\tpkg.x/.X\nf3\tOnlyName\nf4\tDupeApp\tpkg.y/.Y\tpkg.y/.Y"
        val fromNoisy = FolderCodec.decode(noisy)
        assertEquals(f1, fromNoisy["f1"])
        assertEquals(f2, fromNoisy["f2"])
        assertEquals(listOf("pkg.y/.Y"), fromNoisy["f4"]?.apps)
    }

    @Test
    fun foldersSurviveSettingsRepositoryRoundTrip() = runBlocking {
        val f1 = HomeFolder("f1", "Reading", listOf("pkg.a/.A", "pkg.b/.B"))
        val f2 = HomeFolder("f2", "Quick", listOf("pkg.c/.C", "pkg.d/.D"))
        val repo = openRepository()
        repo.update {
            home(
                pinned = listOf(f1.key, "pkg.x/.X"),
                dock = listOf(f2.key),
                cells = mapOf(f1.key to cell(1, 2, 1), "pkg.x/.X" to cell(0, 0, 0)),
                folders = mapOf("f1" to f1, "f2" to f2),
            )
        }
        val restored = openRepository().settings.first().grid
        assertEquals(mapOf("f1" to f1, "f2" to f2), restored.folders)
        assertEquals(cell(1, 2, 1), restored.cells[f1.key])
        assertEquals(listOf(f2.key), restored.dock)
    }

    @Test
    fun existingDataWithoutFoldersLoadsUnchanged() = runBlocking {
        val job = Job().also { scopes += it }
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { storeFile }
        store.edit { prefs ->
            prefs[Keys.gridPinned] = "pkg.a/.A\npkg.b/.B"
            prefs[Keys.gridDock] = "pkg.d/.D"
            prefs[Keys.gridCells] = "p0:0:0:pkg.a/.A\np0:2:1:pkg.b/.B"
            prefs[Keys.gridConfigured] = true
        }
        val restored = SettingsRepository(store).settings.first().grid
        assertTrue(restored.folders.isEmpty())
        assertEquals(listOf("pkg.a/.A", "pkg.b/.B"), restored.pinned)
        assertEquals(listOf("pkg.d/.D"), restored.dock)
        assertEquals(cell(2, 1), restored.cells["pkg.b/.B"])
    }

    // endregion

    @Test
    fun folderAppearanceRoundTripsAndOldRecordsFollowDefaults() {
        val appearance = FolderAppearance(FolderColor.SECONDARY, FolderPreviewStyle.STACK, FolderLabel.HIDE)
        val folder = HomeFolder("f1", "Two apps", listOf("a", "b"), appearance)
        assertEquals(folder, FolderCodec.decode(FolderCodec.encode(listOf(folder)))["f1"])
        assertEquals(FolderAppearance(), FolderCodec.decode("f2\tLegacy\ta\tb")["f2"]?.appearance)
        assertEquals(FolderAppearance(), FolderAppearance.decode("future", "future", "future"))
        assertTrue(FolderLabel.AUTO.isVisible(true))
        assertFalse(FolderLabel.AUTO.isVisible(false))
        assertFalse(FolderLabel.HIDE.isVisible(true))
        assertTrue(FolderLabel.SHOW.isVisible(false))
    }
}
