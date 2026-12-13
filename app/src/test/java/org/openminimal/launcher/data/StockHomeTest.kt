package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect

class StockHomeTest {
    private val starters = listOf("phone", "messages", "browser", "camera", "photos", "mail", "maps", "calendar", "music", "settings")

    private fun fresh(style: LauncherStyle = LauncherStyle.ANDROID) = LauncherSettings(style = style)

    @Test
    fun freshInstallDefaultsMatchStockLauncher() {
        val s = StockHome.seedGrid(fresh(), starters)
        assertEquals(4, s.grid.columns)
        assertEquals(5, s.grid.rows)
        assertTrue(s.grid.showLabels)
        assertTrue(s.grid.configured)
        assertTrue(s.appearance.showDock)
        assertEquals(DockPosition.BOTTOM, s.appearance.dockPosition)
        assertEquals(SearchBarPosition.BOTTOM, s.appearance.searchBarPosition)
        assertEquals(listOf(HomeBar.DOCK, HomeBar.SEARCH), s.appearance.bottomHomeBars())
        assertTrue(s.appearance.topHomeBars().isEmpty())
    }

    @Test
    fun dockTakesTheFourEssentialsAndNoMore() {
        val s = StockHome.seedGrid(fresh(), starters)
        assertEquals(listOf("phone", "messages", "browser", "camera"), s.grid.dock)
        assertTrue(s.grid.dock.size <= s.effectiveDockMaxIcons())
    }

    @Test
    fun dockIsToppedUpFromExtrasWhenAnEssentialIsMissing() {
        val s = StockHome.seedGrid(fresh(), listOf("phone", "messages", "browser", "photos", "mail"))
        assertEquals(listOf("phone", "messages", "browser", "photos"), s.grid.dock)
        assertEquals(listOf("mail"), s.grid.pinned)
    }

    @Test
    fun extrasSitOnTheLastRowsOfPageOneClearOfTheGlanceRow() {
        val s = StockHome.seedGrid(fresh(), starters)
        assertEquals(starters.drop(4), s.grid.pinned)
        // Six extras on four columns take two rows, anchored to the bottom of the 5-row page.
        assertEquals(GridCell(0, 3, 0), s.grid.cells["photos"])
        assertEquals(GridCell(2, 3, 0), s.grid.cells["maps"])
        assertEquals(GridCell(3, 3, 0), s.grid.cells["calendar"])
        assertEquals(GridCell(0, 4, 0), s.grid.cells["music"])
        assertEquals(GridCell(1, 4, 0), s.grid.cells["settings"])
        assertTrue(s.grid.cells.values.none { it.y == 0 })
        assertEquals(s.grid.cells.size, s.grid.cells.values.toSet().size)
    }

    @Test
    fun glanceOccupiesTheWholeTopRowOfPageOne() {
        assertEquals(CellRect(0, 0, 4, 1, 0), StockHome.glanceRect(4))
        val s = StockHome.seedGrid(fresh(), starters)
        val glance = StockHome.glanceRect(s.grid.columns)
        assertTrue(s.grid.cells.values.none { glance.covers(it.page, it.x, it.y) })
    }

    @Test
    fun normalizationKeepsTheSeededLayout() {
        val s = StockHome.seedGrid(fresh(), starters)
        assertEquals(s.grid.cells, s.normalized().grid.cells)
        assertEquals(s.grid.dock, s.normalized().grid.dock)
    }

    @Test
    fun androidStyleUsesPixelIconSize() {
        assertEquals(StockHome.PIXEL_ICON_SCALE, StockHome.seedGrid(fresh(LauncherStyle.ANDROID), starters).iconScale, 0f)
        assertEquals(1f, StockHome.seedGrid(fresh(LauncherStyle.MINIMAL), starters).iconScale, 0f)
        assertEquals(51.52f, 54f * StockHome.PIXEL_ICON_SCALE, 0.01f)
    }

    @Test
    fun fewExtrasStillAvoidTheGlanceRowOnShortGrids() {
        val cells = StockHome.homeCells(List(30) { "a$it" }, 4, 5)
        assertTrue(cells.values.all { it.y in 1..4 })
        assertEquals(16, cells.size)
        assertTrue(StockHome.homeCells(emptyList(), 4, 5).isEmpty())
    }

    @Test
    fun noStartersLeavesAnEmptyButConfiguredGrid() {
        val s = StockHome.seedGrid(fresh(), emptyList())
        assertTrue(s.grid.configured)
        assertTrue(s.grid.dock.isEmpty())
        assertFalse(s.grid.pinned.isNotEmpty())
    }

    @Test
    fun triedLayoutsDuringOnboardingDoNotMarkAnythingConfigured() {
        val tried = fresh().withLayoutChoice(LayoutMode.VERTICAL).withLayoutChoice(LayoutMode.GRID)
        assertFalse(tried.grid.configured)
        assertFalse(tried.vertical.configured)
        assertEquals(LayoutMode.GRID, tried.layoutMode)
    }

    @Test
    fun layoutChoiceSeedsNormallyOnceOnboardingIsDone() {
        val done = fresh().copy(onboardingCompleted = true).withLayoutChoice(LayoutMode.VERTICAL)
        assertTrue(done.vertical.configured)
    }
}
