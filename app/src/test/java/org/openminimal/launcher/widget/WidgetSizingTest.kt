package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizingTest {
    private val grid = WidgetGridSpec(columns = 4, cellWidthDp = 80f, cellHeightDp = 100f, spacingDp = 0f)

    @Test
    fun legacyUsesMinSizeAgainstOwnCellSize() {
        val s = ProviderSizing(minWidthDp = 250f, minHeightDp = 110f)
        assertEquals(WidgetSpan(4, 2), WidgetSizing.defaultSpan(s, grid, sdkInt = 29))
    }

    @Test
    fun exactFitDoesNotRoundUp() {
        val s = ProviderSizing(minWidthDp = 160f, minHeightDp = 100f)
        assertEquals(WidgetSpan(2, 1), WidgetSizing.defaultSpan(s, grid, 30))
    }

    @Test
    fun spacingIsPartOfTheSpan() {
        val spaced = grid.copy(spacingDp = 10f)
        // 2 cells = 80+10+80 = 170dp
        assertEquals(WidgetSpan(2, 1), WidgetSizing.defaultSpan(ProviderSizing(170f, 100f), spaced, 30))
        assertEquals(WidgetSpan(3, 1), WidgetSizing.defaultSpan(ProviderSizing(171f, 100f), spaced, 30))
    }

    @Test
    fun targetCellsWinOnApi31AndAreIgnoredBefore() {
        val s = ProviderSizing(minWidthDp = 40f, minHeightDp = 40f, targetCellWidth = 3, targetCellHeight = 2)
        assertEquals(WidgetSpan(3, 2), WidgetSizing.defaultSpan(s, grid, 31))
        assertEquals(WidgetSpan(1, 1), WidgetSizing.defaultSpan(s, grid, 30))
    }

    @Test
    fun defaultSpanNeverExceedsColumns() {
        val s = ProviderSizing(minWidthDp = 1000f, minHeightDp = 100f)
        assertEquals(4, WidgetSizing.defaultSpan(s, grid, 30).spanX)
    }

    @Test
    fun nonResizableIsPinnedToDefault() {
        val s = ProviderSizing(minWidthDp = 160f, minHeightDp = 200f)
        assertEquals(SpanBounds.fixed(2, 2), WidgetSizing.bounds(s, grid, 30))
    }

    @Test
    fun resizableRangeUsesMinResizeAndColumns() {
        val s = ProviderSizing(
            minWidthDp = 240f, minHeightDp = 200f, minResizeWidthDp = 80f, minResizeHeightDp = 100f,
            resizeHorizontal = true, resizeVertical = true,
        )
        val b = WidgetSizing.bounds(s, grid, 29)
        assertEquals(SpanBounds(1, 1, 4, WidgetGrid.MAX_ROWS), b)
    }

    @Test
    fun maxResizeOnlyOnApi31() {
        val s = ProviderSizing(
            minWidthDp = 80f, minHeightDp = 100f, maxResizeWidthDp = 240f, maxResizeHeightDp = 300f,
            resizeHorizontal = true, resizeVertical = true,
        )
        assertEquals(SpanBounds(1, 1, 3, 3), WidgetSizing.bounds(s, grid, 31))
        assertEquals(4, WidgetSizing.bounds(s, grid, 30).maxX)
    }

    @Test
    fun inconsistentMetadataStillYieldsUsableRange() {
        // min resize larger than default, max smaller than default.
        val s = ProviderSizing(
            minWidthDp = 160f, minHeightDp = 100f, minResizeWidthDp = 400f, maxResizeWidthDp = 80f,
            resizeHorizontal = true,
        )
        val b = WidgetSizing.bounds(s, grid, 31)
        assertEquals(2, b.minX)
        assertEquals(2, b.maxX)
    }

    @Test
    fun storedSpanAlwaysInsideItsOwnBounds() {
        val s = ProviderSizing(minWidthDp = 80f, minHeightDp = 100f, maxResizeWidthDp = 160f, resizeHorizontal = true)
        val b = WidgetSizing.boundsFor(CellRect(0, 0, 3, 2), s, grid, 31)
        assertEquals(SpanBounds(1, 2, 3, 2), b)
    }

    @Test
    fun fixedAxesKeepTheStoredSpansWhenProviderDefaultsChange() {
        val s = ProviderSizing(minWidthDp = 80f, minHeightDp = 100f)
        val b = WidgetSizing.boundsFor(CellRect(0, 0, 3, 2), s, grid, 30)
        assertEquals(SpanBounds.fixed(3, 2), b)
    }

    @Test
    fun reportedSizeMatchesDrawnSize() {
        val g = grid.copy(spacingDp = 10f)
        assertEquals(listOf(170f to 210f), WidgetSizing.reportedSizesDp(g, CellRect(0, 0, 2, 2)))
    }
}
