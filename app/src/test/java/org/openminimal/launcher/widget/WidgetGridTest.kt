package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGridTest {
    private fun r(x: Int, y: Int, w: Int, h: Int) = CellRect(x, y, w, h)

    @Test
    fun overlapIsAreaBased() {
        assertTrue(r(0, 0, 2, 2).overlaps(r(1, 1, 2, 2)))
        assertFalse(r(0, 0, 2, 2).overlaps(r(2, 0, 2, 2))) // touching edges
        assertFalse(r(0, 0, 2, 2).overlaps(r(0, 2, 1, 1)))
    }

    @Test
    fun boundsRejectColumnOverflowAndNegatives() {
        assertTrue(WidgetGrid.inBounds(r(2, 0, 2, 1), 4))
        assertFalse(WidgetGrid.inBounds(r(3, 0, 2, 1), 4))
        assertFalse(WidgetGrid.inBounds(r(-1, 0, 1, 1), 4))
        assertFalse(WidgetGrid.inBounds(r(0, WidgetGrid.MAX_ROWS, 1, 1), 4))
    }

    @Test
    fun firstFitScansRowMajorAndSkipsOccupied() {
        val occupied = listOf(r(0, 0, 2, 2))
        assertEquals(r(2, 0, 2, 2), WidgetGrid.firstFit(4, 2, 2, occupied))
        assertEquals(r(0, 2, 3, 1), WidgetGrid.firstFit(4, 3, 1, occupied))
    }

    @Test
    fun firstFitNullWhenWiderThanGrid() {
        assertNull(WidgetGrid.firstFit(4, 5, 1, emptyList()))
    }

    @Test
    fun firstFitHonoursStartRow() {
        assertEquals(r(0, 3, 1, 1), WidgetGrid.firstFit(4, 1, 1, emptyList(), startRow = 3))
    }

    @Test
    fun moveBlockedByOtherWidgetOrEdgeStays() {
        val other = listOf(r(2, 0, 2, 2))
        assertEquals(r(0, 0, 2, 2), WidgetGrid.move(r(0, 0, 2, 2), 1, 0, 4, other))
        assertEquals(r(0, 0, 2, 2), WidgetGrid.move(r(0, 0, 2, 2), -1, 0, 4, emptyList()))
        assertEquals(r(0, 1, 2, 2), WidgetGrid.move(r(0, 0, 2, 2), 0, 1, 4, other))
    }

    @Test
    fun resizeGrowsWithinBounds() {
        val b = SpanBounds(1, 1, 3, 3)
        assertEquals(r(0, 0, 3, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.RIGHT, 1, b, 4, emptyList()))
    }

    @Test
    fun resizeClampsToMaxAndColumns() {
        val b = SpanBounds(1, 1, 3, 3)
        assertEquals(r(0, 0, 3, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.RIGHT, 5, b, 4, emptyList()))
        // Column limit wins over the span maximum.
        assertEquals(r(2, 0, 2, 2), WidgetGrid.resize(r(2, 0, 2, 2), WidgetEdge.RIGHT, 1, SpanBounds(1, 1, 4, 4), 4, emptyList()))
    }

    @Test
    fun resizeStopsAtNeighbour() {
        val other = listOf(r(3, 0, 1, 2))
        assertEquals(r(0, 0, 3, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.RIGHT, 2, SpanBounds(1, 1, 4, 4), 4, other))
    }

    @Test
    fun shrinkStopsAtMinimum() {
        val b = SpanBounds(2, 1, 4, 4)
        assertEquals(r(0, 0, 2, 2), WidgetGrid.resize(r(0, 0, 3, 2), WidgetEdge.RIGHT, -3, b, 4, emptyList()))
        // Already at the minimum: unchanged.
        assertEquals(r(0, 0, 2, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.RIGHT, -1, b, 4, emptyList()))
    }

    @Test
    fun leftAndTopEdgesMoveTheOrigin() {
        val b = SpanBounds(1, 1, 4, 4)
        assertEquals(r(1, 2, 3, 2), WidgetGrid.resize(r(2, 2, 2, 2), WidgetEdge.LEFT, 1, b, 4, emptyList()))
        assertEquals(r(0, 1, 2, 3), WidgetGrid.resize(r(0, 2, 2, 2), WidgetEdge.TOP, 1, b, 4, emptyList()))
        assertEquals(r(1, 0, 1, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.LEFT, -1, b, 4, emptyList()))
    }

    @Test
    fun leftEdgeCannotCrossGridStart() {
        assertEquals(r(0, 0, 2, 2), WidgetGrid.resize(r(0, 0, 2, 2), WidgetEdge.LEFT, 1, SpanBounds(1, 1, 4, 4), 4, emptyList()))
    }

    @Test
    fun iconSlotsSkipWidgetCells() {
        val slots = WidgetGrid.iconSlots(3, listOf(r(1, 0, 2, 2)), 4)
        assertEquals(
            listOf(WidgetGrid.Cell(0, 0), WidgetGrid.Cell(0, 1), WidgetGrid.Cell(0, 2), WidgetGrid.Cell(1, 2)),
            slots,
        )
        assertTrue(slots.none { c -> r(1, 0, 2, 2).contains(c.x, c.y) })
    }

    @Test
    fun gridFlowMarksCoveredCellsAsNull() {
        // 3 columns, widget covers (1..2, 0..1); 4 icons.
        val flow = WidgetGrid.gridFlow(3, listOf(r(1, 0, 2, 2)), 4)
        assertEquals(listOf(0, null, null, 1, null, null, 2, 3, null), flow)
    }

    @Test
    fun gridFlowKeepsRowsForWidgetsBelowTheLastIcon() {
        val flow = WidgetGrid.gridFlow(2, listOf(r(0, 2, 2, 1)), 1)
        assertEquals(listOf(0, null, null, null, null, null), flow)
    }

    @Test
    fun reflowNarrowsAndRepositionsAfterColumnsShrink() {
        val wide = WidgetPlacement(1, "a/b", r(0, 0, 4, 2))
        val side = WidgetPlacement(2, "a/c", r(2, 2, 2, 1))
        val result = WidgetGrid.reflow(3, listOf(wide, side)) { SpanBounds(1, 1, 4, 4) }
        assertTrue(result.dropped.isEmpty())
        val rects = result.placements.map { it.rect }
        assertTrue(rects.all { WidgetGrid.inBounds(it, 3) })
        assertTrue(rects.indices.all { i -> rects.indices.all { j -> i == j || !rects[i].overlaps(rects[j]) } })
        assertEquals(3, result.placements.first { it.appWidgetId == 1 }.rect.spanX)
    }

    @Test
    fun dragRoundsToNearestCell() {
        assertEquals(0, WidgetGrid.dragToCells(40f, 100f))
        assertEquals(1, WidgetGrid.dragToCells(60f, 100f))
        assertEquals(-2, WidgetGrid.dragToCells(-180f, 100f))
        assertEquals(0, WidgetGrid.dragToCells(500f, 0f))
    }

    // region pages

    @Test
    fun rectsOnDifferentPagesNeverOverlap() {
        assertFalse(CellRect(0, 0, 2, 2, page = 0).overlaps(CellRect(0, 0, 2, 2, page = 1)))
        assertTrue(CellRect(0, 0, 2, 2, page = 1).overlaps(CellRect(1, 1, 2, 2, page = 1)))
        assertTrue(CellRect(0, 0, 2, 2, page = 1).covers(1, 1, 1))
        assertFalse(CellRect(0, 0, 2, 2, page = 1).covers(0, 1, 1))
    }

    @Test
    fun boundsUseThePageHeightAndPageRange() {
        assertTrue(WidgetGrid.inBounds(r(0, 3, 2, 2), 4, rows = 5))
        assertFalse(WidgetGrid.inBounds(r(0, 4, 2, 2), 4, rows = 5))
        assertFalse(WidgetGrid.inBounds(CellRect(0, 0, 1, 1, page = WidgetGrid.MAX_PAGES), 4, rows = 5))
    }

    @Test
    fun firstFitFromSpillsToTheNextPageWhenTheFirstIsFull() {
        val full = listOf(CellRect(0, 0, 4, 5, page = 0))
        val fit = WidgetGrid.firstFitFrom(4, 5, 2, 2, full, startPage = 0)
        assertEquals(CellRect(0, 0, 2, 2, page = 1), fit)
        assertNull(WidgetGrid.firstFitFrom(4, 5, 2, 2, full, startPage = 0, maxPages = 1))
        assertNull(WidgetGrid.firstFitFrom(4, 5, 2, 6, emptyList(), startPage = 0)) // taller than a page
    }

    @Test
    fun movingAndResizingStayInsideThePage() {
        val widget = CellRect(0, 3, 2, 2, page = 1) // touches the bottom of a 5-row page
        assertEquals(widget, WidgetGrid.move(widget, 0, 1, 4, emptyList(), rows = 5))
        assertEquals(widget.copy(y = 2), WidgetGrid.move(widget, 0, -1, 4, emptyList(), rows = 5))
        assertEquals(widget, WidgetGrid.resize(widget, WidgetEdge.BOTTOM, 1, SpanBounds(1, 1, 4, 9), 4, emptyList(), rows = 5))
        val grown = WidgetGrid.resize(widget, WidgetEdge.TOP, 3, SpanBounds(1, 1, 4, 9), 4, emptyList(), rows = 5)
        assertEquals(CellRect(0, 0, 2, 5, page = 1), grown)
    }

    @Test
    fun otherPagesAreNoObstacle() {
        val widget = CellRect(0, 2, 2, 2, page = 1)
        val otherPage = listOf(CellRect(0, 3, 4, 1, page = 0))
        assertEquals(widget.copy(y = 3), WidgetGrid.move(widget, 0, 1, 4, otherPage, rows = 5))
        val samePage = listOf(CellRect(0, 4, 4, 1, page = 1))
        assertEquals(widget, WidgetGrid.move(widget, 0, 1, 4, samePage, rows = 5))
    }

    @Test
    fun reflowWrapsTallLegacyRectsOntoFollowingPages() {
        val legacy = WidgetPlacement(1, "p/c", CellRect(0, 7, 2, 2)) // row 7 of one tall page
        val result = WidgetGrid.reflow(4, listOf(legacy), rows = 5) { SpanBounds.fixed(2, 2) }
        assertTrue(result.dropped.isEmpty())
        assertEquals(CellRect(0, 2, 2, 2, page = 1), result.placements.single().rect)
    }

    @Test
    fun reflowPullsOverhangingRectsUpAndKeepsPages() {
        val p = WidgetPlacement(1, "p/c", CellRect(0, 3, 2, 3, page = 2))
        val result = WidgetGrid.reflow(4, listOf(p), rows = 5) { SpanBounds.fixed(2, 3) }
        assertEquals(CellRect(0, 2, 2, 3, page = 2), result.placements.single().rect)
    }

    @Test
    fun reflowSpillsACollidingWidgetToTheNextPage() {
        val a = WidgetPlacement(1, "p/c", CellRect(0, 0, 4, 5))
        val b = WidgetPlacement(2, "p/c", CellRect(0, 0, 2, 2))
        val result = WidgetGrid.reflow(4, listOf(a, b), rows = 5) { SpanBounds.fixed(it.rect.spanX, it.rect.spanY) }
        assertEquals(listOf(CellRect(0, 0, 4, 5), CellRect(0, 0, 2, 2, page = 1)), result.placements.map { it.rect })
    }

    @Test
    fun classicReflowCannotSpillOrWrapIntoTheVerticalWidgetArea() {
        val lastClassic = VerticalWidgets.PAGE - 1
        val full = WidgetPlacement(1, "p/c", CellRect(0, 0, 2, 2, page = lastClassic))
        val wraps = WidgetPlacement(2, "p/c", CellRect(0, 2, 1, 1, page = lastClassic))
        val result = WidgetGrid.reflow(2, listOf(full, wraps), rows = 2) { SpanBounds.fixed(it.rect.spanX, it.rect.spanY) }
        assertEquals(listOf(full), result.placements)
        assertEquals(listOf(wraps), result.dropped)
    }

    // endregion

    // region body drag drop target

    @Test
    fun dropTargetSnapsWidgetSpanToNearestFreeCells() {
        // 4x5 grid on 400x500 page (100x100 cells, 0 gap).
        // 4x2 widget dragged to row 2 (center y = 300).
        assertEquals(
            CellRect(0, 2, 4, 2, page = 0),
            WidgetGrid.dropTarget(200f, 300f, 400f, 500f, 4, 5, 0f, 4, 2, page = 0, rtl = false, occupied = emptyList()),
        )
        // Slight offset past midpoint snaps to next row.
        assertEquals(
            CellRect(0, 1, 4, 2, page = 0),
            WidgetGrid.dropTarget(200f, 160f, 400f, 500f, 4, 5, 0f, 4, 2, page = 0, rtl = false, occupied = emptyList()),
        )
        // Clamps cleanly at bottom edge for a 2-row widget on a 5-row page.
        assertEquals(
            CellRect(0, 3, 4, 2, page = 0),
            WidgetGrid.dropTarget(200f, 490f, 400f, 500f, 4, 5, 0f, 4, 2, page = 0, rtl = false, occupied = emptyList()),
        )
    }

    @Test
    fun dropTargetRejectsOccupiedCellsAndOutOfBoundsCenters() {
        val icon = listOf(CellRect(1, 2, 1, 1, page = 0))
        assertNull(
            WidgetGrid.dropTarget(150f, 250f, 400f, 500f, 4, 5, 0f, 2, 2, page = 0, rtl = false, occupied = icon),
        )
        // Same coordinates on page 1 are free.
        assertEquals(
            CellRect(1, 2, 2, 2, page = 1),
            WidgetGrid.dropTarget(200f, 300f, 400f, 500f, 4, 5, 0f, 2, 2, page = 1, rtl = false, occupied = icon),
        )
        // Outside pager (e.g. dragged down over dock) returns null.
        assertNull(
            WidgetGrid.dropTarget(200f, 520f, 400f, 500f, 4, 5, 0f, 2, 2, page = 0, rtl = false, occupied = emptyList()),
        )
        assertNull(
            WidgetGrid.dropTarget(-10f, 200f, 400f, 500f, 4, 5, 0f, 2, 2, page = 0, rtl = false, occupied = emptyList()),
        )
    }

    @Test
    fun dropTargetAndRectCenterRoundTripInLtrAndRtlWithGaps() {
        val width = 396f
        val height = 492f
        val gap = 12f
        for (rtl in listOf(false, true)) {
            for (spanX in 1..4) {
                for (spanY in 1..2) {
                    for (x in 0..(4 - spanX)) {
                        for (y in 0..(5 - spanY)) {
                            val rect = CellRect(x, y, spanX, spanY, page = 1)
                            val (cx, cy) = WidgetGrid.rectCenterPx(rect, width, height, 4, 5, gap, rtl)
                            assertEquals(
                                "rtl=$rtl rect=$rect",
                                rect,
                                WidgetGrid.dropTarget(cx, cy, width, height, 4, 5, gap, spanX, spanY, 1, rtl, emptyList()),
                            )
                        }
                    }
                }
            }
        }
    }

    // endregion

    // region restoredTarget

    @Test
    fun restoredTargetUsesTheSavedCellsWhenFree() {
        val saved = CellRect(1, 2, 2, 1, page = 1)
        assertEquals(saved, WidgetGrid.restoredTarget(saved, WidgetSpan(2, 1), 4, 5, listOf(r(0, 0, 4, 1)), maxPages = 3))
    }

    @Test
    fun restoredTargetFallsBackFromTheSavedPageWhenTaken() {
        val saved = CellRect(0, 0, 2, 1, page = 1)
        val taken = listOf(CellRect(0, 0, 2, 1, page = 1))
        assertEquals(CellRect(2, 0, 2, 1, page = 1), WidgetGrid.restoredTarget(saved, WidgetSpan(2, 1), 4, 5, taken, maxPages = 3))
    }

    @Test
    fun restoredTargetUsesTheSavedSpanNotTheOriginalOne() {
        val saved = CellRect(0, 0, 4, 2)
        assertEquals(CellRect(0, 0, 3, 1), WidgetGrid.restoredTarget(saved, WidgetSpan(3, 1), 4, 5, emptyList(), maxPages = 1))
    }

    @Test
    fun restoredTargetStartsOverWhenTheSavedPageIsGone() {
        val saved = CellRect(0, 0, 2, 1, page = 5)
        assertEquals(CellRect(0, 0, 2, 1), WidgetGrid.restoredTarget(saved, WidgetSpan(2, 1), 4, 5, emptyList(), maxPages = 2))
    }

    @Test
    fun restoredTargetIsNullWhenEveryPageIsFull() {
        val full = listOf(CellRect(0, 0, 4, 5, page = 0))
        assertNull(WidgetGrid.restoredTarget(CellRect(0, 0, 2, 1), WidgetSpan(2, 1), 4, 5, full, maxPages = 1))
    }

    @Test
    fun restoredTargetNeverStraysOutOfBounds() {
        val saved = CellRect(3, 0, 2, 1) // the saved grid was wider
        val target = WidgetGrid.restoredTarget(saved, WidgetSpan(2, 1), 4, 5, emptyList(), maxPages = 1)
        assertEquals(CellRect(0, 0, 2, 1), target)
    }

    // endregion
}
