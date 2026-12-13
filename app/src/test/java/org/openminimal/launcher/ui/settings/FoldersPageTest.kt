package org.openminimal.launcher.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.VerticalLayoutState

class FoldersPageTest {
    private val gridFolder = HomeFolder("f1", "Classic Home")
    private val dockFolder = HomeFolder("f2", "Dock")
    private val verticalFolder = HomeFolder("f1", "Vertical Home")
    private val unplacedFolder = HomeFolder("f3", "Unplaced")

    private val settings = LauncherSettings(
        grid = GridLayoutState(
            pinned = listOf("app", gridFolder.key, "folder:missing"),
            dock = listOf(dockFolder.key, gridFolder.key),
            folders = listOf(dockFolder, unplacedFolder, gridFolder).associateBy { it.id },
        ),
        vertical = VerticalLayoutState(
            favorites = listOf("app", verticalFolder.key),
            folders = listOf(verticalFolder, unplacedFolder).associateBy { it.id },
        ),
    )

    @Test
    fun classicListsOnlyPlacedFoldersFromHomeThenDock() {
        assertEquals(listOf(gridFolder, dockFolder), foldersForSettings(settings))
    }

    @Test
    fun verticalListsItsOwnFavoritesFoldersEvenWhenIdsMatchClassic() {
        val vertical = settings.copy(layoutMode = LayoutMode.VERTICAL)
        assertEquals(listOf(verticalFolder), foldersForSettings(vertical))
    }

    @Test
    fun noFoldersAreShownWhenNoneArePlaced() {
        assertTrue(foldersForSettings(LauncherSettings()).isEmpty())
    }
}
