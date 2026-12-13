package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutOpsTest {
    private fun configuredGrid() = LauncherSettings(
        layoutMode = LayoutMode.GRID,
        grid = GridLayoutState(
            columns = 4,
            dock = listOf("d1", "d2", "d3", "d4"),
            pinned = listOf("p1", "p2", "p3", "p4", "p5", "p6"),
            configured = true,
        ),
    )

    @Test
    fun firstSwitchToVerticalSeedsFromDockAndFirstRow() {
        val switched = configuredGrid().withLayout(LayoutMode.VERTICAL)
        assertEquals(LayoutMode.VERTICAL, switched.layoutMode)
        assertEquals(listOf("d1", "d2", "d3", "d4", "p1", "p2", "p3", "p4"), switched.vertical.favorites)
        assertTrue(switched.vertical.configured)
    }

    @Test
    fun secondSwitchDoesNotReseedAndLayoutsDiverge() {
        val vertical = configuredGrid().withLayout(LayoutMode.VERTICAL)
        val edited = vertical.withoutPlacement("d1", Placement.VERTICAL_FAVORITES)
        val back = edited.withLayout(LayoutMode.GRID).withLayout(LayoutMode.VERTICAL)

        assertFalse("d1" in back.vertical.favorites)
        assertEquals("grid untouched", configuredGrid().grid, back.grid)
    }

    @Test
    fun firstSwitchToGridSeedsDockThenFirstRow() {
        val vertical = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            vertical = VerticalLayoutState(favorites = (1..8).map { "f$it" }, configured = true),
        )
        val grid = vertical.withLayout(LayoutMode.GRID).grid
        assertEquals(listOf("f1", "f2", "f3", "f4"), grid.dock)
        assertEquals(listOf("f5", "f6", "f7", "f8"), grid.pinned)
        assertTrue(grid.configured)
    }

    @Test
    fun switchingToAnAlreadyConfiguredLayoutKeepsItsOwnApps() {
        val settings = configuredGrid().copy(
            vertical = VerticalLayoutState(favorites = listOf("only"), configured = true),
        )
        val switched = settings.withLayout(LayoutMode.VERTICAL)
        assertEquals(listOf("only"), switched.vertical.favorites)
    }

    @Test
    fun switchingLayoutNeverChangesStyleOrSharedSettings() {
        val settings = configuredGrid().copy(style = LauncherStyle.VIVID, density = Density.COMPACT, iconScale = 1.2f)
        val switched = settings.withLayout(LayoutMode.VERTICAL)
        assertEquals(LauncherStyle.VIVID, switched.style)
        assertEquals(Density.COMPACT, switched.density)
        assertEquals(1.2f, switched.iconScale, 0f)
    }

    @Test
    fun appLivesInGridHomeOrDockNotBoth() {
        val s = LauncherSettings().withPlacement("x", Placement.GRID_HOME).withPlacement("x", Placement.GRID_DOCK)
        assertEquals(listOf("x"), s.grid.dock)
        assertTrue(s.grid.pinned.isEmpty())
        val back = s.withPlacement("x", Placement.GRID_HOME)
        assertTrue(back.grid.dock.isEmpty())
        assertEquals(listOf("x"), back.grid.pinned)
    }

    @Test
    fun dockRefusesMoreThanItsCapacity() {
        var s = LauncherSettings()
        (1..GridLayoutState.MAX_DOCK + 2).forEach { s = s.withPlacement("a$it", Placement.GRID_DOCK) }
        assertEquals(GridLayoutState.MAX_DOCK, s.grid.dock.size)
    }

    @Test
    fun dockRespectsConfiguredMaxIconsAboveAndBelowDefault() {
        val ctx = GridContext(columns = 4, rows = 5, blocked = emptyList())
        var seven = LauncherSettings(appearance = AppearanceSettings(dockMaxIcons = 7))
        (1..8).forEach { seven = seven.withPlacement("a$it", Placement.GRID_DOCK) }
        assertEquals(7, seven.grid.dock.size)
        assertEquals(7, seven.normalized().grid.dock.size)

        val dropped6 = LauncherSettings(
            appearance = AppearanceSettings(dockMaxIcons = 7),
            grid = GridLayoutState(dock = listOf("d1", "d2", "d3", "d4", "d5"), configured = true),
        ).withDockDrop("d6", 5, replace = false, ctx).normalized()
        assertEquals(listOf("d1", "d2", "d3", "d4", "d5", "d6"), dropped6.grid.dock)

        val three = LauncherSettings(
            appearance = AppearanceSettings(dockMaxIcons = 3),
            grid = GridLayoutState(dock = listOf("d1", "d2", "d3"), configured = true),
        )
        assertEquals(three, three.withDockDrop("d4", 3, replace = false, ctx))
        assertEquals(3, three.withPlacement("d4", Placement.GRID_DOCK).grid.dock.size)
    }

    @Test
    fun verticalFavoritesAreIndependentOfGridPlacements() {
        val s = LauncherSettings().withPlacement("x", Placement.GRID_DOCK).withPlacement("y", Placement.VERTICAL_FAVORITES)
        assertEquals(setOf(Placement.GRID_DOCK), s.placements("x"))
        assertEquals(setOf(Placement.VERTICAL_FAVORITES), s.placements("y"))
    }

    @Test
    fun hidingRemovesAppFromEveryLayoutAndUnhidingDoesNotRestoreIt() {
        val s = LauncherSettings()
            .withPlacement("x", Placement.GRID_HOME)
            .withPlacement("x", Placement.VERTICAL_FAVORITES)
            .withHidden("x", true)
        assertEquals(listOf("x"), s.hiddenApps)
        assertTrue(s.placements("x").isEmpty())
        assertTrue(s.withHidden("x", false).hiddenApps.isEmpty())
    }

    @Test
    fun resetAffectsOnlyTheActiveLayout() {
        val settings = configuredGrid().copy(
            style = LauncherStyle.GLASS,
            vertical = VerticalLayoutState(favorites = listOf("keep"), configured = true),
        )
        val reset = settings.withActiveLayoutReset()
        assertTrue(reset.grid.pinned.isEmpty() && reset.grid.dock.isEmpty())
        assertEquals(listOf("keep"), reset.vertical.favorites)
        assertEquals(LauncherStyle.GLASS, reset.style)
    }

    @Test
    fun moveIsClampedAndIgnoresUnknownKeys() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("b", "c", "a"), Favorites.move(list, "a", 99))
        assertEquals(listOf("c", "a", "b"), Favorites.move(list, "c", -99))
        assertEquals(list, Favorites.move(list, "zzz", 1))
        assertEquals(list, Favorites.move(list, "a", -1))
    }
}

/** Dragging between home pages, the dock and the drawer. */
class HomeDragOpsTest {
    private val none = emptyList<org.openminimal.launcher.widget.CellRect>()
    private val context = GridContext(columns = 4, rows = 5, blocked = none)
    private fun cell(x: Int, y: Int, page: Int = 0) = GridCell(x, y, page)

    private fun home(
        pinned: List<String> = emptyList(),
        dock: List<String> = emptyList(),
        cells: Map<String, GridCell> = emptyMap(),
    ) = LauncherSettings(grid = GridLayoutState(pinned = pinned, dock = dock, cells = cells, configured = true))

    // region cell drops

    @Test
    fun drawerAppIsPinnedToTheVacantCellItWasDroppedOn() {
        val s = home(listOf("a"), cells = mapOf("a" to cell(0, 0)))
        val dropped = s.withGridIconDropped("new", cell(2, 3, 1), 4, none, 5)
        assertEquals(cell(2, 3, 1), dropped.grid.cells["new"])
        assertEquals(cell(0, 0), dropped.grid.cells["a"])
        assertEquals(listOf("a", "new"), dropped.grid.pinned)
    }

    @Test
    fun drawerAppNeverDisplacesAnIconOrWidget() {
        val s = home(listOf("a"), cells = mapOf("a" to cell(0, 0)))
        assertEquals(s, s.withGridIconDropped("new", cell(0, 0), 4, none, 5))
        val widget = listOf(org.openminimal.launcher.widget.CellRect(1, 0, 1, 1))
        assertEquals(s, s.withGridIconDropped("new", cell(1, 0), 4, widget, 5))
    }

    @Test
    fun drawerAppAlreadyOnTheHomeMovesInsteadOfDuplicating() {
        val s = home(listOf("a", "b"), cells = mapOf("a" to cell(0, 0), "b" to cell(1, 0)))
        val moved = s.withGridIconDropped("a", cell(3, 3), 4, none, 5)
        assertEquals(listOf("b", "a"), moved.grid.pinned)
        assertEquals(cell(3, 3), moved.grid.cells["a"])
    }

    @Test
    fun dockIconDroppedOnAVacantCellLeavesTheDockAndKeepsEveryOtherCell() {
        val s = home(listOf("a", "b", "c"), dock = listOf("d1", "d2"))
        val flowed = ClassicPlacement.resolve(4, s.grid.pinned, s.grid.cells, none, 5)
        val moved = s.withGridIconDropped("d1", cell(3, 4), 4, none, 5)
        assertEquals(listOf("d2"), moved.grid.dock)
        assertEquals(cell(3, 4), moved.grid.cells["d1"])
        assertEquals(flowed["a"], moved.grid.cells["a"])
        assertEquals(flowed["c"], moved.grid.cells["c"])
    }

    @Test
    fun dockIconDroppedOnAnIconSwapsPlacesWithIt() {
        val s = home(listOf("a"), dock = listOf("d1", "d2"), cells = mapOf("a" to cell(1, 1)))
        val moved = s.withGridIconDropped("d2", cell(1, 1), 4, none, 5)
        assertEquals(listOf("d1", "a"), moved.grid.dock)
        assertEquals(listOf("d2"), moved.grid.pinned)
        assertEquals(cell(1, 1), moved.grid.cells["d2"])
        assertFalse("a" in moved.grid.cells)
    }

    @Test
    fun movingToAnotherPageIsAtomicAndFollowsReadingOrder() {
        val s = home(listOf("a", "b"), cells = mapOf("a" to cell(0, 0), "b" to cell(1, 0)))
        val paged = s.withGridIconPaged("a", 1, context)
        assertEquals(cell(0, 0, 1), paged.grid.cells["a"])
        assertEquals(listOf("b", "a"), paged.grid.pinned)
        assertEquals(paged, paged.withGridIconPaged("a", 1, context)) // alone on the last page: nowhere to open
    }

    // endregion

    // region dock drops

    @Test
    fun homeIconInsertedIntoADockWithRoomLeavesItsCellEmpty() {
        val s = home(listOf("a", "b", "c"), dock = listOf("d1", "d2"))
        val flowed = ClassicPlacement.resolve(4, s.grid.pinned, s.grid.cells, none, 5)
        val moved = s.withDockDrop("b", 1, replace = false, context)
        assertEquals(listOf("d1", "b", "d2"), moved.grid.dock)
        assertEquals(listOf("a", "c"), moved.grid.pinned)
        // c must stay where it was drawn, not flow into b's vacated cell.
        assertEquals(flowed["c"], moved.grid.cells["c"])
        assertEquals(flowed["a"], moved.grid.cells["a"])
    }

    @Test
    fun drawerAppInsertedIntoTheDock() {
        val moved = home(dock = listOf("d1")).withDockDrop("new", 0, replace = false, context)
        assertEquals(listOf("new", "d1"), moved.grid.dock)
    }

    @Test
    fun fullDockOnlyAcceptsAReplacingDrop() {
        val full = home(listOf("a"), dock = listOf("d1", "d2", "d3", "d4", "d5"), cells = mapOf("a" to cell(2, 2)))
        assertEquals(full, full.withDockDrop("a", 2, replace = false, context))
        val replaced = full.withDockDrop("a", 2, replace = true, context)
        assertEquals(listOf("d1", "d2", "a", "d4", "d5"), replaced.grid.dock)
        // The displaced app takes the cell the dropped icon left.
        assertEquals(listOf("d3"), replaced.grid.pinned)
        assertEquals(cell(2, 2), replaced.grid.cells["d3"])
    }

    @Test
    fun fullDockReplacedByADrawerAppSendsTheDisplacedOneToTheFirstFreeCell() {
        val full = home(listOf("a"), dock = listOf("d1", "d2", "d3", "d4", "d5"), cells = mapOf("a" to cell(0, 0)))
        val replaced = full.withDockDrop("new", 0, replace = true, context)
        assertEquals(listOf("new", "d2", "d3", "d4", "d5"), replaced.grid.dock)
        assertEquals(setOf("a", "d1"), replaced.grid.pinned.toSet())
        val cells = ClassicPlacement.resolve(4, replaced.grid.pinned, replaced.grid.cells, none, 5)
        assertEquals(2, cells.values.toSet().size)
    }

    @Test
    fun reorderingInsideTheDockMovesTheIconToTheSlot() {
        val s = home(dock = listOf("d1", "d2", "d3", "d4"))
        assertEquals(listOf("d2", "d3", "d1", "d4"), s.withDockDrop("d1", 2, replace = true, context).grid.dock)
        assertEquals(listOf("d4", "d1", "d2", "d3"), s.withDockDrop("d4", 0, replace = true, context).grid.dock)
        assertEquals(s, s.withDockDrop("d2", 1, replace = true, context))
    }

    // endregion

    @Test
    fun rowsAreNormalizedIntoTheirRange() {
        assertEquals(GridLayoutState.MIN_ROWS, GridLayoutState(rows = 0).normalized().rows)
        assertEquals(GridLayoutState.MAX_ROWS, GridLayoutState(rows = 99).normalized().rows)
        assertEquals(5, GridLayoutState().rows)
    }

    @Test
    fun cellsOnImpossiblePagesAreDroppedOnNormalize() {
        val grid = GridLayoutState(
            pinned = listOf("a", "b"),
            cells = mapOf("a" to cell(0, 0, 3), "b" to cell(0, 0, ClassicPlacement.MAX_PAGE + 1)),
        ).normalized()
        assertEquals(setOf("a"), grid.cells.keys)
    }
}
