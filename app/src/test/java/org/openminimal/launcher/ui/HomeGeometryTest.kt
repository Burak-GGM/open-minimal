package org.openminimal.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.ui.home.DockTarget
import org.openminimal.launcher.ui.home.HomeGeometry
import org.openminimal.launcher.ui.home.ScreenEdge

class HomeGeometryTest {
    // A 400 x 500 page: 4 columns, 5 rows, 0 gap -> 100 x 100 cells.
    private fun cell(x: Float, y: Float, rtl: Boolean = false, page: Int = 0) =
        HomeGeometry.cellAt(x, y, 400f, 500f, 4, 5, 0f, rtl, page)

    @Test
    fun cellAtFindsTheCellUnderThePoint() {
        assertEquals(GridCell(0, 0, 2), cell(1f, 1f, page = 2))
        assertEquals(GridCell(3, 4, 0), cell(399f, 499f))
        assertEquals(GridCell(1, 2, 0), cell(150f, 250f))
    }

    @Test
    fun cellAtMirrorsInRtlSoCellsCountFromTheStartEdge() {
        assertEquals(GridCell(0, 0, 0), cell(399f, 1f, rtl = true))
        assertEquals(GridCell(3, 0, 0), cell(1f, 1f, rtl = true))
    }

    @Test
    fun cellAtIsNullOutsideThePage() {
        assertNull(cell(-1f, 10f))
        assertNull(cell(10f, -1f))
        assertNull(cell(400f, 10f))
        assertNull(cell(10f, 500f))
        assertNull(HomeGeometry.cellAt(10f, 10f, 0f, 500f, 4, 5, 0f, false, 0))
    }

    @Test
    fun gapsBelongToTheNearestCellSoTheTargetDoesNotFlicker() {
        // 4 columns, 12 gap: width 396 -> step 102, cell 90. x=95 lies in the gap after column 0.
        val cell = HomeGeometry.cellAt(95f, 10f, 396f, 500f, 4, 5, 12f, false, 0)
        assertEquals(GridCell(0, 0, 0), cell)
        assertEquals(GridCell(1, 0, 0), HomeGeometry.cellAt(103f, 10f, 396f, 500f, 4, 5, 12f, false, 0))
    }

    @Test
    fun cellLeftAndTopAgreeWithCellAt() {
        for (rtl in listOf(false, true)) {
            for (x in 0 until 4) {
                val c = GridCell(x, 2, 0)
                val left = HomeGeometry.cellLeft(c, 396f, 4, 12f, rtl)
                val top = HomeGeometry.cellTop(c, 500f, 5, 12f)
                assertEquals(c, HomeGeometry.cellAt(left + 45f, top + 40f, 396f, 500f, 4, 5, 12f, rtl, 0))
            }
        }
    }

    @Test
    fun dockWithRoomTargetsTheGapNearestTheFinger() {
        // 3 icons on a 300 wide row: boundaries at 0, 100, 200, 300.
        fun at(x: Float, rtl: Boolean = false) = HomeGeometry.dockTarget(x, 0f, 300f, 3, 5, rtl, reorder = false)
        assertEquals(DockTarget(0, false), at(20f))
        assertEquals(DockTarget(1, false), at(120f))
        assertEquals(DockTarget(3, false), at(290f))
        assertEquals(DockTarget(0, false), at(290f, rtl = true))
    }

    @Test
    fun fullDockOrReorderTargetsTheSlotUnderTheFinger() {
        assertEquals(DockTarget(2, true), HomeGeometry.dockTarget(250f, 0f, 500f, 5, 5, false, reorder = false))
        assertEquals(DockTarget(1, true), HomeGeometry.dockTarget(120f, 0f, 300f, 3, 5, false, reorder = true))
        assertEquals(DockTarget(4, true), HomeGeometry.dockTarget(50f, 0f, 500f, 5, 5, true, reorder = false))
    }

    @Test
    fun emptyDockAlwaysTakesIndexZero() {
        assertEquals(DockTarget(0, false), HomeGeometry.dockTarget(10f, 0f, 300f, 0, 5, false, reorder = false))
    }

    @Test
    fun dockBoundaryMirrorsInRtl() {
        assertEquals(100f, HomeGeometry.dockBoundary(1, 300f, 3, false), 0.001f)
        assertEquals(200f, HomeGeometry.dockBoundary(1, 300f, 3, true), 0.001f)
    }

    @Test
    fun dockItemCenterAtTargetsMiddleOfSlotOnly() {
        // 3 slots on 300px: centers at 50, 150, 250; gaps at 0, 100, 200, 300.
        assertEquals(0, HomeGeometry.dockItemCenterAt(50f, 0f, 300f, 3, rtl = false))
        assertEquals(1, HomeGeometry.dockItemCenterAt(150f, 0f, 300f, 3, rtl = false))
        assertEquals(2, HomeGeometry.dockItemCenterAt(250f, 0f, 300f, 3, rtl = false))
        assertNull(HomeGeometry.dockItemCenterAt(100f, 0f, 300f, 3, rtl = false))
        assertNull(HomeGeometry.dockItemCenterAt(5f, 0f, 300f, 3, rtl = false))
        assertEquals(2, HomeGeometry.dockItemCenterAt(50f, 0f, 300f, 3, rtl = true))
        assertNull(HomeGeometry.dockItemCenterAt(-1f, 0f, 300f, 3, rtl = false))
    }

    @Test
    fun verticalSideDockHitTestingRunsTopToBottom() {
        // 4 slots on a 400px tall vertical bar: centers at 50, 150, 250, 350.
        assertEquals(DockTarget(0, false), HomeGeometry.verticalDockTarget(20f, 0f, 400f, 4, 5, reorder = false))
        assertEquals(DockTarget(2, false), HomeGeometry.verticalDockTarget(210f, 0f, 400f, 4, 5, reorder = false))
        assertEquals(DockTarget(3, true), HomeGeometry.verticalDockTarget(350f, 0f, 400f, 4, 4, reorder = false))
        assertEquals(1, HomeGeometry.verticalDockItemCenterAt(150f, 0f, 400f, 4))
        assertNull(HomeGeometry.verticalDockItemCenterAt(100f, 0f, 400f, 4))
        assertEquals(200f, HomeGeometry.verticalDockBoundary(2, 400f, 4), 0.001f)
    }

    @Test
    fun edgeZonesAndPageDirection() {
        assertEquals(ScreenEdge.LEFT, HomeGeometry.edge(10f, 1000f, 36f))
        assertEquals(ScreenEdge.RIGHT, HomeGeometry.edge(990f, 1000f, 36f))
        assertEquals(ScreenEdge.NONE, HomeGeometry.edge(500f, 1000f, 36f))
        assertEquals(-1, HomeGeometry.pageStep(ScreenEdge.LEFT, rtl = false))
        assertEquals(1, HomeGeometry.pageStep(ScreenEdge.RIGHT, rtl = false))
        assertEquals(1, HomeGeometry.pageStep(ScreenEdge.LEFT, rtl = true))
        assertEquals(-1, HomeGeometry.pageStep(ScreenEdge.RIGHT, rtl = true))
        assertEquals(0, HomeGeometry.pageStep(ScreenEdge.NONE, rtl = false))
    }

    @Test fun widgetDropDuringPageTurnResolvesAgainstTheTargetPage() {
        assertEquals(1, HomeGeometry.widgetDropPage(currentPage = 1, targetPage = 1, scrolling = false))
        assertEquals(2, HomeGeometry.widgetDropPage(currentPage = 1, targetPage = 2, scrolling = true))
        assertEquals(0, HomeGeometry.widgetDropPage(currentPage = 1, targetPage = 0, scrolling = true))
    }
}

class HomeGeometrySpringTest {
    @Test
    fun cellNearClampsPointsBesideThePageToTheNearestColumn() {
        assertEquals(GridCell(3, 1, 2), HomeGeometry.cellNear(430f, 150f, 400f, 500f, 4, 5, 0f, false, 2))
        assertEquals(GridCell(0, 1, 0), HomeGeometry.cellNear(-20f, 150f, 400f, 500f, 4, 5, 0f, false, 0))
        assertEquals(GridCell(0, 1, 0), HomeGeometry.cellNear(430f, 150f, 400f, 500f, 4, 5, 0f, true, 0))
        assertNull(HomeGeometry.cellNear(200f, 520f, 400f, 500f, 4, 5, 0f, false, 0))
    }

    @Test
    fun unscaleUndoesAScaleAroundThePivot() {
        // Drawn at 0.8 around 200: a point drawn at 120 is at 100 on the full-size page.
        assertEquals(100f, HomeGeometry.unscale(120f, 200f, 0.8f), 0.001f)
        assertEquals(200f, HomeGeometry.unscale(200f, 200f, 0.8f), 0.001f)
        assertEquals(50f, HomeGeometry.unscale(50f, 200f, 1f), 0.001f)
    }

    @Test
    fun springPageShiftPullsNeighboursNextToTheCard() {
        // 400 wide at 0.8 leaves 40 each side; with a 10 gap the next page's card starts 10 after this one's.
        val shift = HomeGeometry.springPageShift(1f, 400f, 0.8f, 10f)
        assertEquals(-70f, shift, 0.001f)
        val nextCardLeft = 400f + shift + 40f
        assertEquals(360f + 10f, nextCardLeft, 0.001f)
        assertEquals(0f, HomeGeometry.springPageShift(0f, 400f, 0.8f, 10f), 0.001f)
        assertEquals(0f, HomeGeometry.springPageShift(1f, 400f, 1f, 0f), 0.001f)
    }
}
