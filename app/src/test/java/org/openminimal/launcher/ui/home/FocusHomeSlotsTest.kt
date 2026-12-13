package org.openminimal.launcher.ui.home

import org.junit.Assert.*
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.ui.UiState

class FocusHomeSlotsTest {
    private val a = AppEntry("a/.A", "a", "A")
    private val b = AppEntry("b/.B", "b", "B")
    private val folder = HomeFolder("f1", "Apps", listOf(a.key, b.key))
    private val settings = LauncherSettings(grid = GridLayoutState(pinned = listOf(folder.key), folders = mapOf(folder.id to folder)))

    @Test fun remainingVisibleAppStaysAccessibleInsideFolder() {
        val state = UiState(settings, listOf(a), emptyList(), true, allApps = listOf(a, b))
        val slots = resolveHomeSlots(listOf(folder.key), state)
        assertEquals(1, slots.size)
        val visibleFolder = slots.single() as HomeSlotItem.Folder
        assertEquals(listOf(a), visibleFolder.apps)
        assertEquals(listOf(a.key, b.key), visibleFolder.folder.apps)
        assertEquals(settings.grid, state.settings.grid)
    }

    @Test fun folderDisappearsOnlyWhenAllChildrenAreTemporarilyHidden() {
        val state = UiState(settings, emptyList(), emptyList(), true, allApps = listOf(a, b))
        assertTrue(resolveHomeSlots(listOf(folder.key), state).isEmpty())
        val restored = state.copy(apps = listOf(a, b))
        assertEquals(2, (resolveHomeSlots(listOf(folder.key), restored).single() as HomeSlotItem.Folder).apps.size)
    }
}
