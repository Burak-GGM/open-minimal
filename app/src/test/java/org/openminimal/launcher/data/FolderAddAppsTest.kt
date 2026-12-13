package org.openminimal.launcher.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.openminimal.launcher.widget.CellRect

class FolderAddAppsTest {
    private val context = GridContext(columns = 4, rows = 5, blocked = emptyList<CellRect>())
    private fun app(key: String, label: String) = AppEntry(key = key, packageName = key, label = label)

    @Test
    fun candidatesSkipFolderMembersAndShortcutsAndFilterByLabel() {
        val apps = listOf(app("a", "Alpha"), app("b", "Beta"), app("c", "Gamma"), app("d", "alphabet"))
        assertEquals(listOf("c", "d"), FolderAddApps.candidates(apps, setOf("a", "b"), "", Locale.ENGLISH).map { it.key })
        assertEquals(listOf("d"), FolderAddApps.candidates(apps, setOf("a"), " ALPHA ", Locale.ENGLISH).map { it.key })
        assertEquals(listOf("b", "c", "d"), FolderAddApps.candidates(apps, listOf("a"), "", Locale.ENGLISH).map { it.key })
        val shortcut = AppEntry(key = PinnedShortcutKey.encode("pkg", "id", null), packageName = "pkg", label = "Shortcut")
        assertFalse(FolderAddApps.candidates(listOf(shortcut), emptyList(), "", Locale.ENGLISH).isNotEmpty())
    }

    @Test
    fun classicBatchAddMovesEveryKeyIntoTheFolderOnce() {
        val f1 = HomeFolder("f1", "Media", listOf("a", "b"))
        val s = LauncherSettings(
            grid = GridLayoutState(
                pinned = listOf(f1.key, "c", "d"),
                cells = mapOf(f1.key to GridCell(0, 0, 0), "c" to GridCell(1, 0, 0), "d" to GridCell(2, 0, 0)),
                folders = mapOf("f1" to f1),
                configured = true,
            ),
        )
        val added = s.withAppsAddedToFolder("f1", listOf("c", "e", "c", "a"), context)
        assertEquals(listOf("a", "b", "c", "e"), added.grid.folders["f1"]?.apps)
        assertFalse("c" in added.grid.pinned)
        assertEquals(listOf(f1.key, "d"), added.grid.pinned)
        assertSame(s, s.withAppsAddedToFolder("missing", listOf("c"), context))
    }

    @Test
    fun verticalBatchAddTakesKeysOutOfFavoritesAndOtherFolders() {
        val f1 = HomeFolder("f1", "Work", listOf("a", "b"))
        val f2 = HomeFolder("f2", "Fun", listOf("x", "y", "z"))
        val s = LauncherSettings(
            vertical = VerticalLayoutState(
                favorites = listOf(f1.key, "c", f2.key),
                folders = mapOf("f1" to f1, "f2" to f2),
                configured = true,
            ),
        )
        val added = s.withAppsAddedToVerticalFolder(f1.key, listOf("c", "x", "new", "a"))
        assertEquals(listOf("a", "b", "c", "x", "new"), added.vertical.folders["f1"]?.apps)
        assertEquals(listOf("y", "z"), added.vertical.folders["f2"]?.apps)
        assertEquals(listOf(f1.key, f2.key), added.vertical.favorites)
        assertSame(s, s.withAppsAddedToVerticalFolder(f1.key, listOf("a", "b")))
        assertSame(s, s.withAppsAddedToVerticalFolder("folder:none", listOf("c")))
    }
}
