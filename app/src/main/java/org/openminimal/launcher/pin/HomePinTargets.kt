package org.openminimal.launcher.pin

import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridContext
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec
import org.openminimal.launcher.widget.WidgetPlacement

/**
 * The home geometry a pin request is placed with. [PinItemActivity] runs over another app, without the home's
 * composition, so the home writes what it last drew here (the launcher process outlives its activities); the
 * fallbacks only matter on a cold process whose home never drew.
 */
object HomePinTargets {
    /** Columns, rows per page and widget rects of the Classic grid as last drawn. */
    @Volatile
    var classicContext: GridContext? = null

    /** The Classic grid's widget cell geometry as last drawn. */
    @Volatile
    var classicWidgetGrid: WidgetGridSpec? = null

    /** Width of the Vertical home's widget area as last drawn. */
    @Volatile
    var verticalWidgetWidthDp: Float? = null

    /** [classicWidgetGrid], or an estimate from the screen size: the page width over the columns, 70% of the height over the rows. */
    fun classicWidgetGrid(settings: LauncherSettings, screenWidthDp: Float, screenHeightDp: Float): WidgetGridSpec =
        classicWidgetGrid ?: run {
            val columns = classicContext?.columns ?: settings.grid.columns
            val rows = classicContext?.rows ?: settings.grid.rows
            WidgetGridSpec(
                columns = columns,
                cellWidthDp = (screenWidthDp - FALLBACK_SIDE_DP * 2) / columns,
                cellHeightDp = screenHeightDp * FALLBACK_HEIGHT_FRACTION / rows,
                rows = rows,
            )
        }

    fun verticalWidgetGrid(screenWidthDp: Float): WidgetGridSpec =
        VerticalWidgets.grid(verticalWidgetWidthDp ?: (screenWidthDp - FALLBACK_SIDE_DP * 2))

    /** Where the Classic grid's icons sit, so a pinned widget never lands on one. */
    fun classicIconRects(settings: LauncherSettings, columns: Int, rows: Int, widgets: List<WidgetPlacement>): List<CellRect> {
        val blocked = widgets.map { it.rect }.filter { !VerticalWidgets.isVertical(it) && WidgetGrid.inBounds(it, columns, rows) }
        return ClassicPlacement.resolve(columns, settings.grid.pinned, settings.grid.cells, blocked, rows)
            .values.map { CellRect(it.x, it.y, 1, 1, it.page) }
    }

    /** Keeps the effective column count from the last layout, using current widget positions. */
    fun classicContext(settings: LauncherSettings, widgetRects: List<CellRect>): GridContext {
        val columns = classicContext?.columns?.coerceAtMost(settings.grid.columns) ?: settings.grid.columns
        val rows = settings.grid.rows
        return GridContext(
            columns,
            rows,
            widgetRects.filter { !VerticalWidgets.isVertical(it) && WidgetGrid.inBounds(it, columns, rows) },
        )
    }

    private const val FALLBACK_SIDE_DP = 16f
    private const val FALLBACK_HEIGHT_FRACTION = 0.7f
}
