package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.SpanBounds
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetEdge
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec

class ClassicPlacementTest {
    private val none = emptyList<CellRect>()
    private fun cell(x: Int, y: Int) = GridCell(x, y)

    // region resolve

    @Test
    fun oldSavedOrderFlowsRowMajorAroundWidgets() {
        val widget = CellRect(1, 0, 2, 1)
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b", "c", "d", "e"), emptyMap(), listOf(widget))
        assertEquals(
            mapOf("a" to cell(0, 0), "b" to cell(3, 0), "c" to cell(0, 1), "d" to cell(1, 1), "e" to cell(2, 1)),
            resolved,
        )
    }

    @Test
    fun storedCellsKeepGapsAndDoNotReflow() {
        val stored = mapOf("a" to cell(0, 0), "b" to cell(3, 2))
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b"), stored, none)
        assertEquals(stored, resolved)
    }

    @Test
    fun newPinTakesFirstFreeCellIncludingGaps() {
        val stored = mapOf("a" to cell(0, 0), "b" to cell(2, 0))
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b", "new"), stored, none)
        assertEquals(cell(1, 0), resolved["new"])
    }

    @Test
    fun widgetOverStoredCellMovesIconAndReturnsWhenWidgetIsGone() {
        val stored = mapOf("a" to cell(1, 0), "b" to cell(0, 0))
        val widget = listOf(CellRect(1, 0, 1, 1))
        val withWidget = ClassicPlacement.resolve(4, listOf("a", "b"), stored, widget)
        assertEquals(cell(0, 0), withWidget["b"])
        assertEquals(cell(2, 0), withWidget["a"])
        assertEquals(stored, ClassicPlacement.resolve(4, listOf("a", "b"), stored, none))
    }

    @Test
    fun resolvedCellsNeverTouchWidgetsOrEachOther() {
        val widgets = listOf(CellRect(0, 0, 2, 2), CellRect(3, 1, 1, 3))
        val stored = mapOf("a" to cell(0, 0), "b" to cell(0, 0), "c" to cell(3, 2), "d" to cell(9, 0))
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b", "c", "d", "e", "f"), stored, widgets)
        assertEquals(6, resolved.values.toSet().size)
        assertTrue(resolved.values.none { ClassicPlacement.isBlocked(widgets, it) })
        assertTrue(resolved.values.all { it.x in 0..3 })
    }

    @Test
    fun narrowerGridRelocatesOverflowingColumnsWithoutLosingIcons() {
        val stored = mapOf("a" to cell(0, 0), "b" to cell(4, 0))
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b"), stored, none)
        assertEquals(cell(0, 0), resolved["a"])
        assertEquals(cell(1, 0), resolved["b"])
    }

    @Test
    fun fullGridLeavesOverflowPinnedWithoutAnInvalidOrOverlappingCell() {
        val pinned = (0..640).map { "app$it" }
        val resolved = ClassicPlacement.resolve(4, pinned, emptyMap(), none, rows = 5)
        assertEquals(640, resolved.size)
        assertNull(resolved[pinned.last()])
        assertEquals(640, resolved.values.toSet().size)
        assertTrue(resolved.values.all { ClassicPlacement.isLandable(it, 4, none, 5) })
        assertEquals(32, ClassicPlacement.pageCount(resolved, none))
    }

    @Test
    fun widgetFilledGridAndInvalidDimensionsHaveNoIconCells() {
        val blocked = (0..ClassicPlacement.MAX_PAGE).map { CellRect(0, 0, 4, 5, it) }
        assertTrue(ClassicPlacement.resolve(4, listOf("a"), emptyMap(), blocked, 5).isEmpty())
        assertTrue(ClassicPlacement.resolve(4, listOf("a"), emptyMap(), none, 0).isEmpty())
        assertTrue(ClassicPlacement.resolve(4, listOf("a"), emptyMap(), none, -1).isEmpty())
    }

    @Test
    fun invalidStoredPageIsRelocatedAndSearchWrapsToEarlierFreePages() {
        val stored = mapOf("a" to GridCell(0, 0, 100), "b" to GridCell(0, 0, 31))
        val resolved = ClassicPlacement.resolve(1, listOf("a", "b"), stored, none, 1)
        assertEquals(GridCell(0, 0, 0), resolved["a"])
        assertEquals(GridCell(0, 0, 31), resolved["b"])
    }

    // endregion

    // region drop

    @Test
    fun dropOnVacantCellMovesIconAndLeavesGap() {
        val result = ClassicPlacement.drop(4, listOf("a", "b"), emptyMap(), none, "a", cell(3, 5), maxRows = 9)!!
        assertEquals(cell(3, 5), result["a"])
        assertEquals(cell(1, 0), result["b"])
    }

    @Test
    fun dropIntoEmptyLandingRowIsAllowed() {
        val result = ClassicPlacement.drop(4, listOf("a"), emptyMap(), none, "a", cell(2, 8), maxRows = 9)
        assertEquals(cell(2, 8), result!!["a"])
    }

    @Test
    fun dropOnIconSwaps() {
        val stored = mapOf("a" to cell(0, 0), "b" to cell(2, 3))
        val result = ClassicPlacement.drop(4, listOf("a", "b"), stored, none, "a", cell(2, 3), 9)!!
        assertEquals(cell(2, 3), result["a"])
        assertEquals(cell(0, 0), result["b"])
    }

    @Test
    fun dropOnWidgetOutOfGridOrOnSelfChangesNothing() {
        val widgets = listOf(CellRect(2, 1, 2, 2))
        val pinned = listOf("a", "b")
        val stored = mapOf("a" to cell(0, 0), "b" to cell(1, 0))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "a", cell(3, 2), 9))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "a", cell(4, 0), 9))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "a", cell(-1, 0), 9))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "a", cell(0, 9), 9))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "a", cell(0, 0), 9))
        assertNull(ClassicPlacement.drop(4, pinned, stored, widgets, "missing", cell(0, 1), 9))
    }

    @Test
    fun dropMaterializesFlowedIconsSoNothingElseShifts() {
        val pinned = listOf("a", "b", "c")
        val flowed = ClassicPlacement.resolve(4, pinned, emptyMap(), none)
        val result = ClassicPlacement.drop(4, pinned, emptyMap(), none, "a", cell(3, 3), 9)!!
        assertEquals(flowed["b"], result["b"])
        assertEquals(flowed["c"], result["c"])
    }

    @Test
    fun widgetReflowUsesVacatedCellsOnAFullPageAndSurvivesWidgetRemoval() {
        val from = CellRect(0, 0, 2, 1)
        val target = CellRect(1, 1, 2, 1)
        val otherWidget = CellRect(2, 0, 1, 1)
        val pinned = listOf("app", "folder", "second", "otherPage")
        val layout = ClassicPlacement.resolve(
            3, pinned, mapOf("otherPage" to GridCell(0, 0, 1)), listOf(from, otherWidget), 2,
        )
        val moves = ClassicPlacement.makeRoomForWidget(layout, from, target, 3, 2, listOf(otherWidget))!!
        val saved = layout + moves
        assertEquals(pinned.size, saved.values.toSet().size)
        assertTrue(saved.values.none { ClassicPlacement.isBlocked(listOf(target, otherWidget), it) })
        assertEquals(layout["otherPage"], saved["otherPage"])
        assertEquals(saved, ClassicPlacement.resolve(3, pinned, saved, listOf(target, otherWidget), 2))
        assertEquals(saved, ClassicPlacement.resolve(3, pinned, saved, listOf(otherWidget), 2))
    }

    @Test
    fun widgetMoveToFullPageRehomesDisplacedIconsAndRejectsOtherWidgets() {
        val from = CellRect(0, 0, 2, 1)
        val target = from.copy(page = 1)
        val layout = mapOf("left" to GridCell(0, 0, 1), "right" to GridCell(1, 0, 1))
        val moves = ClassicPlacement.makeRoomForWidget(layout, from, target, 2, 1, none)
        assertEquals(mapOf("left" to cell(0, 0), "right" to cell(1, 0)), moves)
        assertNull(ClassicPlacement.makeRoomForWidget(layout, from, target, 2, 1, listOf(CellRect(1, 0, 1, 1, 1))))
        assertNull(ClassicPlacement.makeRoomForWidget(layout, from, target.copy(page = VerticalWidgets.PAGE), 2, 1, none))
    }

    @Test
    fun widgetMoveAcrossPagesUsesLocalSpaceBeforeSpillingIcons() {
        val from = CellRect(1, 0, 2, 1)
        val target = from.copy(x = 0, page = 1)
        val layout = mapOf(
            "first" to GridCell(0, 0, 1), "second" to GridCell(1, 0, 1), "neighbor" to GridCell(2, 0, 1),
            "originalPage" to cell(0, 0),
        )
        assertEquals(
            mapOf("first" to cell(1, 0), "second" to GridCell(2, 0, 1), "neighbor" to GridCell(3, 0, 1)),
            ClassicPlacement.makeRoomForWidget(layout, from, target, 4, 1, none),
        )
    }

    @Test
    fun widgetDragPushesBothRowsOfAnIconClusterAwayFromItsApproach() {
        val from = CellRect(0, 0, 2, 2)
        val target = from.copy(x = 1)
        val layout = mapOf(
            "top" to cell(2, 0), "topNeighbor" to cell(3, 0),
            "bottom" to cell(2, 1), "bottomNeighbor" to cell(3, 1),
            "otherPage" to GridCell(2, 0, 1),
        )
        val moves = ClassicPlacement.makeRoomForWidget(layout, from, target, 5, 2, none)
        assertEquals(
            mapOf(
                "top" to cell(3, 0), "topNeighbor" to cell(4, 0),
                "bottom" to cell(3, 1), "bottomNeighbor" to cell(4, 1),
            ),
            moves,
        )
        assertEquals(emptyMap<String, GridCell>(), ClassicPlacement.makeRoomForWidget(layout, from, from, 5, 2, none))
    }

    @Test
    fun widgetResizeSnapsToLargestSpanWithRoomForAllIcons() {
        val from = CellRect(0, 0, 1, 1)
        val layout = mapOf("nearest" to cell(1, 0), "neighbor" to cell(2, 0))
        val grid = WidgetGridSpec(4, 80f, 80f, rows = 1)
        val bounds = SpanBounds(1, 1, 4, 1)
        val delta = WidgetGrid.dragToCells(210f, 80f)
        val plan = ClassicPlacement.resizeWidget(layout, from, WidgetEdge.RIGHT, delta, bounds, grid, none)

        assertEquals(from.copy(spanX = 2), plan.rect)
        assertEquals(mapOf("nearest" to cell(2, 0), "neighbor" to cell(3, 0)), plan.moves)
        assertNull(ClassicPlacement.makeRoomForWidget(layout, from, from.copy(spanX = 3), 4, 1, none))
        assertEquals(
            WidgetResizePlan(from, emptyMap()),
            ClassicPlacement.resizeWidget(layout, from, WidgetEdge.RIGHT, 0, bounds, grid, none),
        )
    }

    @Test
    fun growingFromStartKeepsTheOppositeEdgeAndPushesInLogicalDirection() {
        val from = CellRect(2, 0, 2, 1)
        val layout = mapOf("covered" to cell(1, 0), "unaffected" to cell(4, 0))
        val plan = ClassicPlacement.resizeWidget(
            layout, from, WidgetEdge.LEFT, Int.MAX_VALUE, SpanBounds(1, 1, 3, 1),
            WidgetGridSpec(5, 80f, 80f, rows = 1), none,
        )
        assertEquals(CellRect(1, 0, 3, 1), plan.rect)
        assertEquals(mapOf("covered" to cell(0, 0)), plan.moves)
    }

    // endregion

    // region step and shift

    @Test
    fun stepMovesOneCellAndJumpsOverWidgets() {
        val widgets = listOf(CellRect(1, 0, 1, 1))
        val stored = mapOf("a" to cell(0, 0))
        assertEquals(cell(2, 0), ClassicPlacement.step(4, listOf("a"), stored, widgets, "a", 1, 0, 5)!!["a"])
        assertEquals(cell(0, 1), ClassicPlacement.step(4, listOf("a"), stored, widgets, "a", 0, 1, 5)!!["a"])
        assertNull(ClassicPlacement.step(4, listOf("a"), stored, widgets, "a", -1, 0, 5))
        assertNull(ClassicPlacement.step(4, listOf("a"), stored, widgets, "a", 0, -1, 5))
    }

    @Test
    fun stepStopsAtTheLastRowOfThePage() {
        val stored = mapOf("a" to cell(0, 3))
        val last = ClassicPlacement.step(4, listOf("a"), stored, none, "a", 0, 1, 5)!!
        assertEquals(cell(0, 4), last["a"])
        assertNull(ClassicPlacement.step(4, listOf("a"), last, none, "a", 0, 1, 5))
    }

    @Test
    fun stepOntoAnIconSwaps() {
        val stored = mapOf("a" to cell(0, 0), "b" to cell(1, 0))
        val result = ClassicPlacement.step(4, listOf("a", "b"), stored, none, "a", 1, 0, 5)!!
        assertEquals(cell(1, 0), result["a"])
        assertEquals(cell(0, 0), result["b"])
    }

    @Test
    fun shiftFollowsReadingOrderAndSkipsWidgets() {
        val widgets = listOf(CellRect(0, 1, 1, 1))
        val stored = mapOf("a" to cell(3, 0))
        assertEquals(cell(1, 1), ClassicPlacement.shift(4, listOf("a"), stored, widgets, "a", 1, 5)!!["a"])
        val back = ClassicPlacement.shift(4, listOf("a"), mapOf("a" to cell(1, 1)), widgets, "a", -1, 5)!!
        assertEquals(cell(3, 0), back["a"])
        assertNull(ClassicPlacement.shift(4, listOf("a"), mapOf("a" to cell(0, 0)), none, "a", -1, 5))
    }

    // endregion

    // region visual order and codec

    @Test
    fun visualOrderReadsRowsThenColumns() {
        val cells = mapOf("a" to cell(3, 0), "b" to cell(0, 1), "c" to cell(0, 0))
        assertEquals(listOf("c", "a", "b", "x"), ClassicPlacement.visualOrder(listOf("a", "b", "x", "c"), cells))
    }

    @Test
    fun codecRoundTripsAndSurvivesGarbage() {
        val cells = mapOf("pkg/.A" to cell(0, 0), "pkg.two/pkg.two.Main\$Inner" to cell(5, 12))
        assertEquals(cells, ClassicPlacement.decode(ClassicPlacement.encode(cells)))
        assertEquals(emptyMap<String, GridCell>(), ClassicPlacement.decode(null))
        assertEquals(emptyMap<String, GridCell>(), ClassicPlacement.decode(""))
        val decoded = ClassicPlacement.decode("bad\n1:x:k\n-1:0:neg\n2:3:\n99999:0:wide\n1:2:ok:with:colons")
        assertEquals(mapOf("ok:with:colons" to cell(1, 2)), decoded)
    }

    // endregion

    // region settings integration

    private val pinned = listOf("a", "b", "c")
    private fun settings() = LauncherSettings(grid = GridLayoutState(pinned = pinned, configured = true))

    @Test
    fun droppingStoresEveryCellAndFollowsReadingOrder() {
        val moved = settings().withGridIconDropped("a", cell(3, 4), 4, none, 9)
        assertEquals(setOf("a", "b", "c"), moved.grid.cells.keys)
        assertEquals(listOf("b", "c", "a"), moved.grid.pinned)
        assertEquals(cell(3, 4), moved.grid.cells["a"])
    }

    @Test
    fun refusedDropLeavesSettingsUntouched() {
        val s = settings()
        assertEquals(s, s.withGridIconDropped("a", cell(0, 0), 4, none, 9))
        assertEquals(s, s.withGridIconDropped("a", cell(1, 1), 4, listOf(CellRect(1, 1, 1, 1)), 9))
    }

    @Test
    fun unpinningAnAppDropsItsCellOnNormalize() {
        val moved = settings().withGridIconDropped("a", cell(3, 4), 4, none, 9)
        val removed = moved.withoutPlacement("a", Placement.GRID_HOME).normalized()
        assertFalse("a" in removed.grid.cells)
        assertEquals(setOf("b", "c"), removed.grid.cells.keys)
    }

    @Test
    fun oldSavedOrderWithoutCellsStillRendersInOrder() {
        val s = settings().normalized()
        assertTrue(s.grid.cells.isEmpty())
        val resolved = ClassicPlacement.resolve(4, s.grid.pinned, s.grid.cells, none)
        assertEquals(listOf(cell(0, 0), cell(1, 0), cell(2, 0)), resolved.values.toList())
    }

    @Test
    fun cellsSurviveRestart() = runBlocking {
        val dir = Files.createTempDirectory("classic-cells").toFile()
        val file = File(dir, "settings.preferences_pb")
        val job = Job()
        try {
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            val repo = SettingsRepository(store)
            repo.update { settings().withGridIconDropped("b", cell(2, 7), 4, none, 9) }
            val restored = repo.settings.first()
            assertEquals(cell(2, 7), restored.grid.cells["b"])
            assertNotNull(restored.grid.cells["a"])
            assertEquals(listOf("a", "c", "b"), restored.grid.pinned)
        } finally {
            job.cancelAndJoin()
            dir.deleteRecursively()
        }
    }

    // endregion

    // region page compaction

    @Test
    fun contiguousPagesNeedNoCompaction() {
        val cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(0, 0, 1))
        assertNull(ClassicPlacement.compactPages(cells, none))
        assertNull(ClassicPlacement.compactPages(emptyMap(), none))
    }

    @Test
    fun emptyMiddlePageCollapsesAndLaterPagesShiftDown() {
        val cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(1, 0, 2), "c" to GridCell(2, 1, 3))
        val compaction = ClassicPlacement.compactPages(cells, none)!!
        assertEquals(mapOf(0 to 0, 2 to 1, 3 to 2), compaction.remap)
        assertEquals(3, compaction.pageCount)
        assertEquals(
            mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(1, 0, 1), "c" to GridCell(2, 1, 2)),
            compaction.cells(cells),
        )
    }

    @Test
    fun emptyFirstPageCollapsesToo() {
        val cells = mapOf("a" to GridCell(0, 0, 1))
        val compaction = ClassicPlacement.compactPages(cells, none)!!
        assertEquals(1, compaction.pageCount)
        assertEquals(0, compaction.page(1))
    }

    @Test
    fun aPageHoldingOnlyAWidgetIsNotEmpty() {
        val cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(0, 0, 3))
        val widget = CellRect(0, 0, 4, 2, page = 1)
        val compaction = ClassicPlacement.compactPages(cells, listOf(widget))!!
        assertEquals(mapOf(0 to 0, 1 to 1, 3 to 2), compaction.remap)
        assertEquals(CellRect(0, 0, 4, 2, page = 1), compaction.rect(widget))
        assertEquals(CellRect(0, 0, 4, 2, page = 2), compaction.rect(CellRect(0, 0, 4, 2, page = 3)))
    }

    @Test
    fun theVerticalWidgetPageNeverCountsAsAClassicPage() {
        val cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(0, 0, 2))
        val vertical = CellRect(0, 0, 1, 2, page = VerticalWidgets.PAGE)
        val compaction = ClassicPlacement.compactPages(cells, listOf(vertical))!!
        assertEquals(mapOf(0 to 0, 2 to 1), compaction.remap)
        assertEquals(VerticalWidgets.PAGE, compaction.page(VerticalWidgets.PAGE))
    }

    @Test
    fun defaultPageFollowsItsPageOrTheNextOneWhenItWentAway() {
        val cells = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(0, 0, 3), "c" to GridCell(0, 0, 5))
        val compaction = ClassicPlacement.compactPages(cells, none)!!
        assertEquals(0, compaction.follow(0))
        assertEquals(1, compaction.follow(3))
        assertEquals(2, compaction.follow(5))
        // An empty page 1 or 2 points at the page that followed it.
        assertEquals(1, compaction.follow(1))
        assertEquals(1, compaction.follow(2))
        // Beyond the last page, the last page.
        assertEquals(2, compaction.follow(9))
    }

    // endregion
}
