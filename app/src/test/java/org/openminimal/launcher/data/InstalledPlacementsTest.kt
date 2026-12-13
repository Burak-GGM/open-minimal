package org.openminimal.launcher.data

import org.junit.Assert.*
import org.junit.Test

class InstalledPlacementsTest {
    @Test fun removedDockAppDoesNotBlockReplacement() {
        val original = LauncherSettings(grid = GridLayoutState(dock = listOf("a", "b", "c", "d", "removed")))
        val resolved = original.withInstalledApps(setOf("a", "b", "c", "d", "new"))
        val updated = resolved.withPlacement("new", Placement.GRID_DOCK)
        assertEquals(listOf("a", "b", "c", "d", "new"), updated.grid.dock)
        assertEquals(5, original.grid.dock.size)
    }
    @Test fun removedKeysDoNotConsumeMoveSteps() {
        val original = LauncherSettings(vertical = VerticalLayoutState(favorites = listOf("a", "removed", "b")))
        val resolved = original.withInstalledApps(setOf("a", "b"))
        assertEquals(listOf("b", "a"), resolved.withMoved("b", Placement.VERTICAL_FAVORITES, -1).vertical.favorites)
    }
}
