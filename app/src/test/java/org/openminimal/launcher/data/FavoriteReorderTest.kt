package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FavoriteReorderTest {
    @Test
    fun slotChangesWhenTheDraggedCenterCrossesAVariableHeightNeighbor() {
        val slots = listOf(FavoriteSlot(0, 25f), FavoriteSlot(1, 62f), FavoriteSlot(2, 110f), FavoriteSlot(3, 170f))
        assertEquals(1, favoriteSlotAt(1, 25f, slots))
        assertEquals(0, favoriteSlotAt(1, 24f, slots))
        assertEquals(1, favoriteSlotAt(1, 110f, slots))
        assertEquals(2, favoriteSlotAt(1, 111f, slots))
        assertEquals(3, favoriteSlotAt(1, 171f, slots))
        assertEquals(listOf(0, 0, -1, -1), slots.map { favoriteRowShift(it.index, 1, 3) })
        assertEquals(listOf(1, 1, 1, 0), slots.map { favoriteRowShift(it.index, 3, 0) })
    }

    @Test
    fun moveResolvesCurrentIndicesAndPreservesUnseenFavoritesAndGrid() {
        val initial = LauncherSettings(
            grid = GridLayoutState(pinned = listOf("c", "a")),
            vertical = VerticalLayoutState(favorites = listOf("a", "unseen", "b", "c")),
        )
        val moved = initial.withFavoriteMovedTo("a", "c")
        assertEquals(listOf("unseen", "b", "c", "a"), moved.vertical.favorites)
        assertEquals(initial.grid, moved.grid)
        assertSame(initial, initial.withFavoriteMovedTo("gone", "c"))
        assertSame(initial, initial.withFavoriteMovedTo("a", "gone"))
    }

    @Test
    fun anAppDraggedOutOfItsFolderLandsBetweenTheRowsAroundTheFinger() {
        // Rows 0..3 centred every 60 px; the folder (row 1) spans 30..150 while expanded.
        val slots = listOf(FavoriteSlot(0, 0f), FavoriteSlot(1, 90f), FavoriteSlot(2, 180f), FavoriteSlot(3, 240f))
        // Over its own folder it stays.
        assertNull(favoriteInsertAt(100f, 30f, 150f, slots))
        // Above everything: first; just above the folder: before it; just below: after it; past the end: last.
        assertEquals(0, favoriteInsertAt(-10f, 30f, 150f, slots))
        assertEquals(1, favoriteInsertAt(20f, 30f, 150f, slots))
        assertEquals(2, favoriteInsertAt(160f, 30f, 150f, slots))
        assertEquals(4, favoriteInsertAt(300f, 30f, 150f, slots))
        // Rows scrolled out of the layout are missing: it goes before the first row still shown.
        assertEquals(2, favoriteInsertAt(160f, 30f, 150f, slots.drop(2)))
        assertNull(favoriteInsertAt(160f, 30f, 150f, emptyList()))
    }
}
