package org.openminimal.launcher.data

import kotlin.math.ceil
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.InternalWidgets

/**
 * The first-run Classic grid. Picking the grid layout starts as close to a stock Pixel / Lawnchair home
 * as possible: 4 x 5 cells, four dock icons (phone, messages, browser, camera when installed), the
 * search pill below the dock, page dots above it, labels on, the "At a Glance" date on the first row
 * and a few common apps just above the dock. Everything stays editable afterwards.
 */
object StockHome {
    const val DOCK_SIZE = 4

    /**
     * Pixel (Launcher3's "Large Phone" profile) gives home icons a 56 dp box, and an adaptive icon fills
     * `ICON_VISIBLE_AREA_FACTOR` (0.92) of it, so it looks 51.5 dp wide. Our icons fill their box, so the
     * Pixel look is a 51.5 dp icon; the grid's base icon is 54 dp.
     */
    const val PIXEL_ICON_SCALE = 56f * 0.92f / 54f

    /** The widget the stock home seeds on page 1, row 0. */
    val glance = InternalWidget.AT_A_GLANCE

    /** Where the glance widget goes on a fresh grid of [columns]. */
    fun glanceRect(columns: Int): CellRect = InternalWidgets.topRect(glance, columns)

    /**
     * Seeds a never-configured Classic grid in [current] from [starters] (phone, messages, browser,
     * camera first, then a few extras). The first [DOCK_SIZE] fill the dock; the rest sit in reading
     * order on the last rows of page 1 so they land just above the dock, clear of the glance row.
     */
    fun seedGrid(current: LauncherSettings, starters: List<String>): LauncherSettings {
        // A hidden dock must not swallow the first four picks. Respect changes made in Advanced setup.
        val dockSize = if (current.appearance.showDock) minOf(DOCK_SIZE, current.effectiveDockMaxIcons()) else 0
        val dock = starters.take(dockSize)
        val home = starters.drop(dockSize)
        val cells = homeCells(home, current.grid.columns, current.grid.rows)
        return current.copy(
            iconScale = if (current.style == LauncherStyle.ANDROID && current.iconScale == 1f) PIXEL_ICON_SCALE else current.iconScale,
            grid = current.grid.copy(
                dock = dock,
                pinned = home,
                cells = cells,
                configured = true,
            ),
        )
    }

    /** Cells for [apps]: reading order, anchored to the bottom rows of page 1 and never on the glance row. */
    fun homeCells(apps: List<String>, columns: Int, rows: Int): Map<String, GridCell> {
        if (apps.isEmpty()) return emptyMap()
        val usedRows = ceil(apps.size / columns.toFloat()).toInt()
        val firstRow = (rows - usedRows).coerceAtLeast(1)
        return apps.withIndex()
            .filter { (i, _) -> firstRow + i / columns < rows }
            .associate { (i, key) -> key to GridCell(i % columns, firstRow + i / columns, 0) }
    }
}
