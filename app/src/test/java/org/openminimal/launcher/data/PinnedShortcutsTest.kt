package org.openminimal.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect

class PinnedShortcutsTest {
    private val chrome = "com.android.chrome"
    private val chromeApp = "$chrome/com.google.android.apps.chrome.Main"

    // region keys

    @Test
    fun keyRoundTripsAwkwardIdsAndProfiles() {
        val ids = listOf("plain", "with space", "a/b#c:d%e", "tab\tnew\nline", "ünïcödé-🙂", "https://example.com/?q=1&x=%20")
        for (id in ids) for (serial in listOf(null, 0L, 11L)) {
            val key = PinnedShortcutKey.encode(chrome, id, serial)
            assertEquals(PinnedShortcutKey.Decoded(chrome, id, serial), PinnedShortcutKey.decode(key))
            // Never mistaken for an app or a folder, and safe in the newline/tab separated stores.
            assertNull(AppProfileKey.decode(key))
            assertFalse(HomeFolder.isFolderKey(key))
            assertFalse(key.any { it.isWhitespace() || it == '/' })
            assertEquals(serial != null, '#' in key)
        }
    }

    @Test
    fun malformedKeysDecodeToNull() {
        listOf(
            "shortcut:", "shortcut::id", "shortcut:pkg:", "shortcut:pkg:%zz", "shortcut:pkg:%4", "shortcut:pkg:id#",
            "shortcut:pkg:id#x", "shortcut:pkg:a/b", "shortcut:pk g:id", "pkg/.A", "folder:f1",
        ).forEach { assertNull(it, PinnedShortcutKey.decode(it)) }
    }

    @Test
    fun ownerAndSerialOfKeys() {
        assertEquals("$chrome#7", PinnedShortcutKey.ownerOf(PinnedShortcutKey.encode(chrome, "x", 7)))
        assertEquals(chrome, PinnedShortcutKey.ownerOf(PinnedShortcutKey.encode(chrome, "x")))
        assertEquals(7L, profileSerialOfKey(PinnedShortcutKey.encode(chrome, "x", 7)))
        assertEquals(7L, profileSerialOfKey("$chromeApp#7"))
        assertEquals(setOf(chrome, "a#3"), ownersOf(listOf(chromeApp, "a/.Main#3", "folder:f1")))
    }

    // endregion

    // region persistence

    @Test
    fun labelsSurviveTheDataStoreAndDropWhenNotPlaced() {
        val key = PinnedShortcutKey.encode(chrome, "site\twith tab")
        val orphan = PinnedShortcutKey.encode(chrome, "gone")
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf(key), cells = mapOf(key to GridCell(1, 2, 1)), configured = true),
            pinnedShortcuts = mapOf(key to PinnedShortcut("News\tlabel\n%"), orphan to PinnedShortcut("Gone")),
        )
        val prefs = mutablePreferencesOf()
        prefs.write(settings.normalized())
        val restored = prefs.toSettings()
        assertEquals(listOf(key), restored.grid.pinned)
        assertEquals(GridCell(1, 2, 1), restored.grid.cells[key])
        assertEquals(mapOf(key to PinnedShortcut("News\tlabel\n%")), restored.pinnedShortcuts)
    }

    @Test
    fun shortcutsInFoldersAndFavoritesKeepTheirLabels() {
        val inFolder = PinnedShortcutKey.encode(chrome, "a")
        val favorite = PinnedShortcutKey.encode(chrome, "b", 4)
        val settings = LauncherSettings(
            grid = GridLayoutState(
                pinned = listOf(HomeFolder.keyFor("f1")),
                folders = mapOf("f1" to HomeFolder("f1", apps = listOf(chromeApp, inFolder))),
            ),
            vertical = VerticalLayoutState(favorites = listOf(favorite)),
            pinnedShortcuts = mapOf(inFolder to PinnedShortcut("A"), favorite to PinnedShortcut("B")),
        ).normalized()
        assertEquals(setOf(inFolder, favorite), settings.referencedShortcutKeys())
        assertEquals(setOf(inFolder, favorite), settings.pinnedShortcuts.keys)
        val prefs = mutablePreferencesOf()
        prefs.write(settings)
        assertEquals(settings.grid.folders, prefs.toSettings().grid.folders)
    }

    @Test
    fun backupRoundTripsAndRestoresOnlyShortcutsOfInstalledApps() {
        val kept = PinnedShortcutKey.encode(chrome, "news")
        val work = PinnedShortcutKey.encode("org.work", "x", 9)
        val gone = PinnedShortcutKey.encode("org.gone", "y")
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf(chromeApp, kept, gone), dock = listOf(work), configured = true),
            vertical = VerticalLayoutState(favorites = listOf(kept)),
            pinnedShortcuts = mapOf(kept to PinnedShortcut("News"), work to PinnedShortcut("Work"), gone to PinnedShortcut("Gone")),
        ).normalized()
        val raw = BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings))

        val all = BackupCodec.decodeBackup(raw) as BackupImportResult.Success
        assertEquals(settings.pinnedShortcuts, all.settings.pinnedShortcuts)
        assertEquals(settings.grid.pinned, all.settings.grid.pinned)

        // Chrome is installed, the work profile is paused, org.gone is not installed.
        val filtered = BackupCodec.decodeBackup(raw, installedApps = setOf(chromeApp), pausedProfileSerials = setOf(9L))
            as BackupImportResult.Success
        assertEquals(listOf(chromeApp, kept), filtered.settings.grid.pinned)
        assertEquals(listOf(work), filtered.settings.grid.dock)
        assertEquals(listOf(kept), filtered.settings.vertical.favorites)
        assertEquals(setOf(kept, work), filtered.settings.pinnedShortcuts.keys)
        assertEquals(setOf(gone), filtered.skippedApps)
    }

    @Test
    fun olderBackupsHaveNoPinnedShortcuts() {
        val root = org.json.JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        root.getJSONObject("settings").remove("pinnedShortcuts")
        val restored = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertTrue(restored.settings.pinnedShortcuts.isEmpty())
    }

    @Test
    fun installedFilteringFollowsTheOwningApp() {
        val live = PinnedShortcutKey.encode(chrome, "a")
        val orphan = PinnedShortcutKey.encode("org.gone", "b")
        val reported = PinnedShortcutKey.encode("org.nolauncher", "c")
        val settings = LauncherSettings(
            grid = GridLayoutState(
                pinned = listOf(live, orphan, reported),
                folders = mapOf("f1" to HomeFolder("f1", apps = listOf(chromeApp, live, orphan))),
                dock = listOf(HomeFolder.keyFor("f1")),
            ),
            vertical = VerticalLayoutState(favorites = listOf(orphan, live)),
        )
        // An app with no launcher activity keeps a shortcut Android still reports.
        val result = settings.withInstalledApps(setOf(chromeApp, reported))
        assertEquals(listOf(live, reported), result.grid.pinned)
        assertEquals(listOf(chromeApp, live), result.grid.folders.getValue("f1").apps)
        assertEquals(listOf(live), result.vertical.favorites)
        // A paused profile keeps its shortcuts even with no activities listed.
        val work = PinnedShortcutKey.encode(chrome, "w", 5)
        val paused = settings.copy(vertical = VerticalLayoutState(favorites = listOf(work)))
        assertEquals(setOf(work), paused.installedKeysIncludingPausedProfiles(emptySet(), setOf(5L)) intersect setOf(work))
    }

    // endregion

    // region placement

    @Test
    fun pinGoesToTheFirstFreeClassicCellAroundIconsAndWidgets() {
        val key = PinnedShortcutKey.encode(chrome, "a")
        val settings = LauncherSettings(
            layoutMode = LayoutMode.GRID,
            grid = GridLayoutState(
                columns = 4, rows = 5,
                pinned = listOf("a/.A", "b/.B"),
                cells = mapOf("a/.A" to GridCell(0, 1), "b/.B" to GridCell(2, 1)),
                configured = true,
            ),
        )
        // A 4x1 widget fills the first row, so the first free cell is (1, 1).
        val context = GridContext(4, 5, listOf(CellRect(0, 0, 4, 1, 0)))
        val result = settings.withPinnedShortcut(key, "News", context)
        assertEquals(PinOutcome.GRID, result.outcome)
        assertEquals(GridCell(1, 1), result.settings.grid.cells[key])
        assertEquals(GridCell(0, 1), result.settings.grid.cells["a/.A"])
        assertEquals(PinnedShortcut("News"), result.settings.normalized().pinnedShortcuts[key])
        // Pinning it again changes nothing on the grid.
        val again = result.settings.withPinnedShortcut(key, "News", context)
        assertEquals(PinOutcome.ALREADY_PLACED, again.outcome)
        assertEquals(result.settings.grid, again.settings.grid)
    }

    @Test
    fun pinSpillsOntoTheNextPageAndReportsAFullHome() {
        val columns = 3
        val rows = 3
        val full = (0 until rows).flatMap { y -> (0 until columns).map { x -> GridCell(x, y) } }
        val keys = full.indices.map { "p$it/.A" }
        val settings = LauncherSettings(
            grid = GridLayoutState(columns = columns, rows = rows, pinned = keys, cells = keys.zip(full).toMap(), configured = true),
        )
        val key = PinnedShortcutKey.encode(chrome, "a")
        val next = settings.withPinnedShortcut(key, "A", GridContext(columns, rows, emptyList()))
        assertEquals(GridCell(0, 0, page = 1), next.settings.grid.cells[key])

        val everyPage = (0..ClassicPlacement.MAX_PAGE).map { CellRect(0, 0, columns, rows, it) }
        val none = settings.copy(grid = settings.grid.copy(pinned = emptyList(), cells = emptyMap()))
            .withPinnedShortcut(key, "A", GridContext(columns, rows, everyPage))
        assertEquals(PinOutcome.NO_ROOM, none.outcome)
        assertFalse(key in none.settings.grid.pinned)
        assertFalse(key in none.settings.pinnedShortcuts)
    }

    @Test
    fun verticalPinAppendsToFavoritesOnce() {
        val key = PinnedShortcutKey.encode(chrome, "a")
        val settings = LauncherSettings(layoutMode = LayoutMode.VERTICAL, vertical = VerticalLayoutState(favorites = listOf(chromeApp)))
        val result = settings.withPinnedShortcut(key, "A", null)
        assertEquals(PinOutcome.FAVORITES, result.outcome)
        assertEquals(listOf(chromeApp, key), result.settings.vertical.favorites)
        assertTrue(result.settings.grid.pinned.isEmpty())
        assertEquals(PinOutcome.ALREADY_PLACED, result.settings.withPinnedShortcut(key, "A", null).outcome)
    }

    @Test
    fun pinWithoutDrawnGeometryUsesTheSavedGridSize() {
        val key = PinnedShortcutKey.encode(chrome, "a")
        val settings = LauncherSettings(grid = GridLayoutState(columns = 3, rows = 3, configured = true))
        assertEquals(GridCell(0, 0), settings.withPinnedShortcut(key, "A", null).settings.grid.cells[key])
    }

    // endregion

    // region pin sync

    @Test
    fun pinSyncPinsAtOnceAndUnpinsOnlyWhenSettled() {
        val a = PinnedShortcutKey.encode(chrome, "a")
        val b = PinnedShortcutKey.encode(chrome, "b")
        val w = PinnedShortcutKey.encode(chrome, "w", 3)
        val sync = PinSync()
        assertEquals(mapOf(chrome to setOf(a.id()), "$chrome#3" to setOf(w.id())), sync.onHomeChanged(setOf(a, w)))
        assertFalse(sync.hasRemovals(setOf(a, w)))
        // Adding keeps everything already pinned for that package.
        assertEquals(mapOf(chrome to setOf(a.id(), b.id())), sync.onHomeChanged(setOf(a, b, w)))
        // Removing pins nothing new and waits: Undo may bring the shortcut back.
        assertEquals(emptyMap<String, Set<String>>(), sync.onHomeChanged(setOf(b)))
        assertTrue(sync.hasRemovals(setOf(b)))
        // Undo before settling: nothing to do.
        assertEquals(emptyMap<String, Set<String>>(), sync.onHomeChanged(setOf(a, b, w)))
        assertEquals(emptyMap<String, Set<String>>(), sync.settle(setOf(a, b, w)))
        // Settling after a real removal unpins, including a whole profile's last shortcut.
        sync.onHomeChanged(setOf(b))
        assertEquals(mapOf(chrome to setOf(b.id()), "$chrome#3" to emptySet<String>()), sync.settle(setOf(b)))
        assertFalse(sync.hasRemovals(setOf(b)))
    }

    private fun String.id(): String = PinnedShortcutKey.decode(this)!!.shortcutId

    // endregion

    // region entries

    @Test
    fun entriesShowLiveLabelsAndDisableWhatAndroidNoLongerReports() {
        val live = PinnedShortcutKey.encode(chrome, "live")
        val off = PinnedShortcutKey.encode(chrome, "off")
        val missing = PinnedShortcutKey.encode(chrome, "missing")
        val paused = PinnedShortcutKey.encode(chrome, "paused", 4)
        val hiddenProfile = PinnedShortcutKey.encode(chrome, "private", 8)
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf(live, off, missing, paused, hiddenProfile)),
            pinnedShortcuts = mapOf(missing to PinnedShortcut("Saved label")),
            appOverrides = mapOf(live to AppOverride(label = "Renamed")),
        )
        val apps = listOf(
            AppEntry(chromeApp, chrome, "Chrome", iconRevision = 2),
            AppEntry("$chromeApp#4", chrome, "Work Chrome", profilePaused = true),
        )
        val entries = pinnedShortcutEntries(
            settings,
            apps,
            mapOf(
                live to LiveShortcut(live, "Live", lastChanged = 10),
                off to LiveShortcut(off, "Off", enabled = false, disabledMessage = "Gone"),
                paused to LiveShortcut(paused, "Paused"),
            ),
            hiddenSerials = setOf(8L),
        )
        assertEquals(listOf(live, off, missing, paused), entries.keys.toList())
        with(entries.getValue(live)) {
            assertEquals("Renamed", label)
            assertEquals("Live", originalLabel)
            assertFalse(disabled)
            assertTrue(isSystem)
            assertTrue(isShortcut)
            assertEquals(chrome, packageName)
        }
        assertTrue(entries.getValue(off).disabled)
        assertEquals("Saved label", entries.getValue(missing).label)
        assertTrue(entries.getValue(missing).disabled)
        assertTrue(entries.getValue(paused).disabled)
        assertEquals(4L, entries.getValue(paused).profileSerial)
        // Focus hiding the app hides its shortcuts too.
        assertNotNull(entries[live])
        assertEquals(
            setOf(paused),
            pinnedShortcutEntries(settings, apps, emptyMap(), setOf(8L), focusHides = { it == chromeApp }).keys,
        )
    }

    // endregion
}
