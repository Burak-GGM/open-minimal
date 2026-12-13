/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (CellLayout.java). See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.home

import org.openminimal.launcher.data.GridCell

/** Where a held icon would land on the dock: a gap between icons, or the slot of an icon it replaces. */
data class DockTarget(val index: Int, val replace: Boolean)

/** Which screen edge the finger is in, in visual terms; page direction follows the layout direction. */
enum class ScreenEdge { NONE, LEFT, RIGHT }

/**
 * Pure hit-testing for the paged home, in plain pixels so it is unit-testable. All coordinates are
 * relative to the area being tested unless the parameter says otherwise.
 */
object HomeGeometry {
    /**
     * The cell under ([x], [y]) on a page of [width] x [height] with [columns] x [rows] cells and [gap]
     * between them, or null outside the page. Cells count from the start edge, so [rtl] mirrors x. The
     * gaps belong to the nearest cell, which keeps the target from flickering while the finger crosses them.
     */
    fun cellAt(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        columns: Int,
        rows: Int,
        gap: Float,
        rtl: Boolean,
        page: Int,
    ): GridCell? {
        if (columns < 1 || rows < 1 || width <= 0f || height <= 0f) return null
        if (x < 0f || x >= width || y < 0f || y >= height) return null
        val stepX = (width + gap) / columns
        val stepY = (height + gap) / rows
        val fromStart = if (rtl) width - x else x
        return GridCell(
            (fromStart / stepX).toInt().coerceIn(0, columns - 1),
            (y / stepY).toInt().coerceIn(0, rows - 1),
            page,
        )
    }

    /** Left edge of [cell]'s column, in pixels from the page's left side, in both directions. */
    fun cellLeft(cell: GridCell, width: Float, columns: Int, gap: Float, rtl: Boolean): Float {
        val stepX = (width + gap) / columns
        val cellWidth = stepX - gap
        val fromStart = cell.x * stepX
        return if (rtl) width - fromStart - cellWidth else fromStart
    }

    /** Top edge of [cell]'s row. */
    fun cellTop(cell: GridCell, height: Float, rows: Int, gap: Float): Float = cell.y * ((height + gap) / rows)

    /**
     * What the finger at [x] means on a dock row that starts at [left] and is [width] wide and holds [count]
     * equally wide icons. A dock that has room takes a drop between icons; a full dock, and moving an icon
     * that is already on the dock ([reorder]), target the slot under the finger.
     */
    fun dockTarget(
        x: Float,
        left: Float,
        width: Float,
        count: Int,
        capacity: Int,
        rtl: Boolean,
        reorder: Boolean,
    ): DockTarget {
        if (count <= 0 || width <= 0f) return DockTarget(0, replace = false)
        val raw = ((x - left) / width).coerceIn(0f, 1f)
        val fraction = if (rtl) 1f - raw else raw
        if (reorder || count >= capacity) {
            return DockTarget((fraction * count).toInt().coerceIn(0, count - 1), replace = true)
        }
        return DockTarget(Math.round(fraction * count).coerceIn(0, count), replace = false)
    }

    /**
     * Returns the dock slot index (`0 until count`) if [x] lies within the center [centerFraction] of an
     * existing dock slot (for folder creation or dropping into a folder), or null near gaps/edges.
     */
    fun dockItemCenterAt(
        x: Float,
        left: Float,
        width: Float,
        count: Int,
        rtl: Boolean,
        centerFraction: Float = 0.56f,
    ): Int? {
        if (count <= 0 || width <= 0f || x < left || x > left + width) return null
        val raw = (x - left) / width
        val fraction = if (rtl) 1f - raw else raw
        val pos = fraction * count
        val slot = pos.toInt().coerceIn(0, count - 1)
        val distanceFromCenter = kotlin.math.abs(pos - (slot + 0.5f))
        return if (distanceFromCenter <= centerFraction / 2f) slot else null
    }

    /** Position of the boundary before slot [index] on a dock row, from the row's left edge. */
    fun dockBoundary(index: Int, width: Float, count: Int, rtl: Boolean): Float {
        if (count <= 0) return width / 2f
        val fromStart = width * index / count
        return if (rtl) width - fromStart else fromStart
    }

    /** Vertical side-dock counterpart to [dockTarget], top to bottom along [top]..[top]+[height]. */
    fun verticalDockTarget(
        y: Float,
        top: Float,
        height: Float,
        count: Int,
        capacity: Int,
        reorder: Boolean,
    ): DockTarget = dockTarget(y, top, height, count, capacity, rtl = false, reorder = reorder)

    /** Vertical side-dock counterpart to [dockItemCenterAt], top to bottom. */
    fun verticalDockItemCenterAt(
        y: Float,
        top: Float,
        height: Float,
        count: Int,
        centerFraction: Float = 0.56f,
    ): Int? = dockItemCenterAt(y, top, height, count, rtl = false, centerFraction = centerFraction)

    /** Vertical side-dock counterpart to [dockBoundary], from the bar's top edge. */
    fun verticalDockBoundary(index: Int, height: Float, count: Int): Float =
        dockBoundary(index, height, count, rtl = false)

    /** The edge zone the finger is in, [edgePx] wide on each side of a window [width] pixels wide. */
    fun edge(x: Float, width: Float, edgePx: Float): ScreenEdge = when {
        x <= edgePx -> ScreenEdge.LEFT
        x >= width - edgePx -> ScreenEdge.RIGHT
        else -> ScreenEdge.NONE
    }

    /** Page offset a held icon flips by in [edge]; the first page is at the start edge, so RTL swaps sides. */
    fun pageStep(edge: ScreenEdge, rtl: Boolean): Int = when (edge) {
        ScreenEdge.NONE -> 0
        ScreenEdge.LEFT -> if (rtl) 1 else -1
        ScreenEdge.RIGHT -> if (rtl) -1 else 1
    }

    /**
     * Page a held widget would land on. While an edge-triggered page turn animates, the finger is
     * already over the page being turned to, so a release then must resolve against that page.
     */
    fun widgetDropPage(currentPage: Int, targetPage: Int, scrolling: Boolean): Int =
        if (scrolling) targetPage else currentPage

    /**
     * Like [cellAt], but a point beside the page (the peeking neighbours or the edge zone that turns pages)
     * maps to the nearest column, so a held icon at the screen edge still has a cell. Above or below the page
     * there is no cell.
     */
    fun cellNear(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        columns: Int,
        rows: Int,
        gap: Float,
        rtl: Boolean,
        page: Int,
    ): GridCell? {
        if (width < 1f) return null
        return cellAt(x.coerceIn(0f, width - 0.5f), y, width, height, columns, rows, gap, rtl, page)
    }

    /** Where a point drawn at [visual] sits on a page scaled by [scale] around [pivot], on one axis. */
    fun unscale(visual: Float, pivot: Float, scale: Float): Float =
        if (scale <= 0f) visual else pivot + (visual - pivot) / scale

    /**
     * Horizontal shift for a page [distance] pages from the one in view (negative before it, fractional while
     * swiping) when every page is drawn [scale] times its [width] around its own centre: it pulls neighbours in
     * so they sit [gap] pixels from the centred card and peek in at the sides. [distance] is in visual order, so
     * RTL passes it negated.
     */
    fun springPageShift(distance: Float, width: Float, scale: Float, gap: Float): Float =
        -distance * (width * (1f - scale) - gap)

    /**
     * How far from the centre of the icon at a cell a held icon's centre may be and still reorder there
     * (Launcher3's `CellLayout.getReorderRadius` for an icon that can take a folder): the circle that fits in
     * the cell, its spacing included, around the icon's centre. Outside it (the cell's corners and label area)
     * nothing new starts. [iconX], [iconY] is the icon's centre; the cell is [left], [top], [width] x [height].
     */
    fun reorderRadius(iconX: Float, iconY: Float, left: Float, top: Float, width: Float, height: Float, gap: Float): Float =
        minOf(
            iconX - (left - gap / 2f),
            iconY - (top - gap / 2f),
            left + width + gap / 2f - iconX,
            top + height + gap / 2f - iconY,
        ).coerceAtLeast(0f)

    /**
     * How close a held icon's centre must come to another icon's centre to make a folder with it: halfway
     * between the [reorderRadius] and the visible radius of the [iconPx] icon, as in Launcher3's
     * `CellLayout.getFolderCreationRadius`, but never less than [FOLDER_ZONE] of the icon, so a drop anywhere
     * on the icon's artwork makes a folder (phone feedback: hitting the exact centre was too hard).
     */
    fun folderCreationRadius(reorderRadius: Float, iconPx: Float): Float =
        maxOf((reorderRadius + ICON_VISIBLE_AREA_FACTOR * iconPx / 2f) / 2f, FOLDER_ZONE * iconPx / 2f)

    /** The part of an icon that means "folder" when another icon is held over it. */
    const val FOLDER_ZONE = 0.94f

    /** The part of an icon's box its artwork fills, Launcher3's `IconNormalizer.ICON_VISIBLE_AREA_FACTOR`. */
    const val ICON_VISIBLE_AREA_FACTOR = 0.92f
}
