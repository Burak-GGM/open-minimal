package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutLockTest {
    private val settings = LauncherSettings(
        grid = GridLayoutState(pinned = listOf("a"), dock = listOf("b")),
        vertical = VerticalLayoutState(favorites = listOf("a", "b")),
    )

    @Test
    fun aLockedLayoutSkipsQueuedEdits() {
        val locked = settings.copy(lockHomeLayout = true)
        val edits: List<(LauncherSettings) -> LauncherSettings> = listOf(
            { it.withPlacement("c", Placement.GRID_HOME) },
            { it.withPlacement("c", Placement.GRID_DOCK) },
            { it.withMoved("a", Placement.VERTICAL_FAVORITES, 1) },
            { it.withoutPlacement("a", Placement.VERTICAL_FAVORITES) },
        )

        edits.forEach { assertSame(locked, locked.editHomeLayout(it)) }
    }

    @Test
    fun anUnlockedLayoutAppliesQueuedEdits() {
        val changed = settings.editHomeLayout { it.withMoved("a", Placement.VERTICAL_FAVORITES, 1) }

        assertEquals(listOf("b", "a"), changed.vertical.favorites)
    }

    @Test
    fun lockedHomeDoesNotAutoPlaceNewApps() {
        val unlocked = settings.copy(
            onboardingCompleted = true,
            layoutMode = LayoutMode.GRID,
            grid = settings.grid.copy(configured = true),
        )
        val locked = unlocked.copy(lockHomeLayout = true)
        val keys = listOf("new")

        assertTrue("new" in NewAppPlacement.withNewApps(unlocked, keys, emptySet(), 4, 5, emptyList()).grid.pinned)
        assertSame(locked, NewAppPlacement.withNewApps(locked, keys, emptySet(), 4, 5, emptyList()))
    }
}
