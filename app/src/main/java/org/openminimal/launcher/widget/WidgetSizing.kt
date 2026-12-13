package org.openminimal.launcher.widget

import kotlin.math.ceil
import kotlin.math.floor

/** Default cell span of a widget. */
data class WidgetSpan(val spanX: Int, val spanY: Int)

/**
 * Turns provider sizing metadata into cell spans.
 *
 * API 31+ providers may declare `targetCellWidth/Height` (used instead of `minWidth/minHeight`) and
 * `maxResizeWidth/Height`. On API 29-30 those fields do not exist, so the span derives from
 * `minWidth/minHeight` measured against this launcher's actual cell size, which is the only
 * consistent unit available. Android's legacy "70n - 30" rule is deliberately not used because this
 * grid's cells are not 70dp.
 */
object WidgetSizing {
    const val API_TARGET_CELLS = 31

    // Float noise must not turn an exact fit (e.g. 2 cells = 160dp) into a third cell.
    private const val EPSILON = 0.01f

    /** Cells needed to cover [dp], rounding up. */
    fun cellsCovering(dp: Float, cellDp: Float, spacingDp: Float): Int {
        if (dp <= 0f || cellDp <= 0f) return 1
        return ceil(((dp + spacingDp) / (cellDp + spacingDp)) - EPSILON).toInt().coerceAtLeast(1)
    }

    /** Cells that fit inside [dp], rounding down. */
    fun cellsWithin(dp: Float, cellDp: Float, spacingDp: Float): Int {
        if (dp <= 0f || cellDp <= 0f) return 1
        return floor(((dp + spacingDp) / (cellDp + spacingDp)) + EPSILON).toInt().coerceAtLeast(1)
    }

    fun defaultSpan(sizing: ProviderSizing, grid: WidgetGridSpec, sdkInt: Int): WidgetSpan {
        val useTarget = sdkInt >= API_TARGET_CELLS && sizing.targetCellWidth > 0 && sizing.targetCellHeight > 0
        val x = if (useTarget) sizing.targetCellWidth else cellsCovering(sizing.minWidthDp, grid.cellWidthDp, grid.spacingDp)
        val y = if (useTarget) sizing.targetCellHeight else cellsCovering(sizing.minHeightDp, grid.cellHeightDp, grid.spacingDp)
        return WidgetSpan(
            spanX = x.coerceIn(1, grid.columns.coerceAtLeast(1)),
            spanY = y.coerceIn(1, grid.rows.coerceAtLeast(1)),
        )
    }

    /**
     * Span limits for resizing. An axis the provider does not allow resizing on is pinned to the
     * default span. Minimums never exceed the default and maximums never fall below it, so a provider
     * with inconsistent metadata still gets a usable range.
     */
    fun bounds(sizing: ProviderSizing, grid: WidgetGridSpec, sdkInt: Int): SpanBounds {
        val default = defaultSpan(sizing, grid, sdkInt)
        val columns = grid.columns.coerceAtLeast(1)
        val rows = grid.rows.coerceAtLeast(1)

        val minX = if (!sizing.resizeHorizontal) default.spanX else {
            val dp = if (sizing.minResizeWidthDp > 0f) sizing.minResizeWidthDp else sizing.minWidthDp
            cellsCovering(dp, grid.cellWidthDp, grid.spacingDp).coerceIn(1, default.spanX)
        }
        val minY = if (!sizing.resizeVertical) default.spanY else {
            val dp = if (sizing.minResizeHeightDp > 0f) sizing.minResizeHeightDp else sizing.minHeightDp
            cellsCovering(dp, grid.cellHeightDp, grid.spacingDp).coerceIn(1, default.spanY)
        }
        val maxX = if (!sizing.resizeHorizontal) default.spanX else {
            val declared = if (sdkInt >= API_TARGET_CELLS && sizing.maxResizeWidthDp > 0f) {
                cellsWithin(sizing.maxResizeWidthDp, grid.cellWidthDp, grid.spacingDp)
            } else {
                columns
            }
            declared.coerceIn(default.spanX, columns)
        }
        val maxY = if (!sizing.resizeVertical) default.spanY else {
            val declared = if (sdkInt >= API_TARGET_CELLS && sizing.maxResizeHeightDp > 0f) {
                cellsWithin(sizing.maxResizeHeightDp, grid.cellHeightDp, grid.spacingDp)
            } else {
                rows
            }
            declared.coerceIn(default.spanY, rows)
        }
        return SpanBounds(minX, minY, maxX, maxY)
    }

    /**
     * Bounds for a stored span. The stored span itself is always inside the result so a widget placed
     * under an older grid or older provider metadata can still be resized from where it is.
     */
    fun boundsFor(current: CellRect, sizing: ProviderSizing, grid: WidgetGridSpec, sdkInt: Int): SpanBounds {
        val b = bounds(sizing, grid, sdkInt)
        return SpanBounds(
            minX = if (sizing.resizeHorizontal) minOf(b.minX, current.spanX) else current.spanX,
            minY = if (sizing.resizeVertical) minOf(b.minY, current.spanY) else current.spanY,
            maxX = if (sizing.resizeHorizontal) maxOf(b.maxX, current.spanX) else current.spanX,
            maxY = if (sizing.resizeVertical) maxOf(b.maxY, current.spanY) else current.spanY,
        )
    }

    /**
     * Sizes reported to a provider through `OPTION_APPWIDGET_SIZES`. A launcher that rotates would
     * report both orientations; this grid reports the current one, which is also what the widget is
     * drawn at.
     */
    fun reportedSizesDp(grid: WidgetGridSpec, rect: CellRect): List<Pair<Float, Float>> =
        listOf(grid.widthDp(rect.spanX) to grid.heightDp(rect.spanY))
}
