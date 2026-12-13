package org.openminimal.launcher.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import org.openminimal.launcher.data.HomeFolder

class HomeListRowsTest {
    private val folder = HomeFolder("f1", "Social", listOf("b", "gone", "c"))
    private val empty = HomeFolder("f2", "Empty", listOf("gone"))
    private val folders = mapOf(folder.key to folder, empty.key to empty)
    private val keys = listOf("a", folder.key, empty.key, "missing", "d")

    private fun rows(listFolderApps: Boolean) =
        homeListRows(keys, folders::get, { key -> key.takeIf { it != "gone" && it != "missing" }?.uppercase() }, listFolderApps)

    private fun HomeListRow<String>.arrows() = canMoveEarlier to canMoveLater

    @Test
    fun foldersAreListedAndMoveAsOneItemAmongTheTopLevelEntries() {
        val rows = rows(listFolderApps = false)
        // An unresolvable app and a folder with nothing to show are left out, so the arrows skip them too.
        assertEquals(listOf("a", folder.key, "d"), rows.map { it.key })
        assertEquals(listOf(false to true, true to true, true to false), rows.map { it.arrows() })
        assertEquals(listOf("B", "C"), (rows[1] as HomeListRow.Folder).apps)
    }

    @Test
    fun folderAppsFollowTheirFolderAndMoveOnlyWithinIt() {
        val rows = rows(listFolderApps = true)
        assertEquals(listOf("a", folder.key, "b", "c", "d"), rows.map { it.key })
        // The app just above a folder can still move later: past the folder, not into it.
        assertEquals(false to true, rows[0].arrows())
        assertEquals(false to true, rows[2].arrows())
        assertEquals(true to false, rows[3].arrows())
        assertEquals(folder, (rows[2] as HomeListRow.App).folder)
        assertEquals(null, (rows[4] as HomeListRow.App).folder)
    }
}
