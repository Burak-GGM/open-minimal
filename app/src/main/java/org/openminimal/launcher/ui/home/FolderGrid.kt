/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (folder/FolderGridOrganizer.java, folder/Folder.java).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.home

/**
 * The open folder's grid, Launcher3's `FolderGridOrganizer`: the panel grows with its content up to
 * [MAX_COLUMNS] x [MAX_ROWS] per page, and pages hold that many items each. Pure, so the panel's size, the
 * cell under a held icon and the live reorder can be tested without a device.
 */
object FolderGrid {
    const val MAX_COLUMNS = 4
    const val MAX_ROWS = 4

    /** Launcher3 `Folder.REORDER_DELAY`: how long a held icon rests over a cell before the others make room. */
    const val REORDER_DELAY_MILLIS = 250L

    /** Launcher3 `Folder.ON_EXIT_CLOSE_DELAY`: how long a held icon may be outside the panel before it closes. */
    const val EXIT_CLOSE_DELAY_MILLIS = 400L

    /** How long a held icon rests at the panel's side before the folder turns the page. */
    const val PAGE_FLIP_DELAY_MILLIS = 500L

    data class Size(val columns: Int, val rows: Int) {
        val perPage: Int get() = columns * rows
    }

    /** Where item [index] sits: its page and its column and row there, counted from the start edge. */
    data class Position(val page: Int, val column: Int, val row: Int)

    /**
     * Launcher3's `calculateGridSize` from an empty grid: grow the columns first while they do not outnumber
     * the rows (or the rows are full), else the rows, until [count] items fit; a full page uses the whole grid.
     * 2 items are 2x1, 3-4 are 2x2, 5-6 3x2, 7-9 3x3, 10-12 4x3 and 13 or more 4x4.
     */
    fun size(count: Int, maxColumns: Int = MAX_COLUMNS, maxRows: Int = MAX_ROWS): Size {
        val maxX = maxColumns.coerceAtLeast(1)
        val maxY = maxRows.coerceAtLeast(1)
        if (count >= maxX * maxY) return Size(maxX, maxY)
        var x = 0
        var y = 0
        while (true) {
            val oldX = x
            val oldY = y
            if (x * y < count) {
                if ((x <= y || y == maxY) && x < maxX) x++ else if (y < maxY) y++
                if (y == 0) y++
            } else if ((y - 1) * x >= count && y >= x) {
                y = (y - 1).coerceAtLeast(0)
            } else if ((x - 1) * y >= count) {
                x = (x - 1).coerceAtLeast(0)
            }
            if (x == oldX && y == oldY) break
        }
        return Size(x.coerceAtLeast(1), y.coerceAtLeast(1))
    }

    fun pageCount(count: Int, size: Size): Int = if (count <= 0) 1 else (count + size.perPage - 1) / size.perPage

    fun position(index: Int, size: Size): Position {
        val page = index / size.perPage
        val inPage = index % size.perPage
        return Position(page, inPage % size.columns, inPage / size.columns)
    }

    /** How many of [count] items sit on [page]. */
    fun itemsOnPage(count: Int, size: Size, page: Int): Int =
        (count - page * size.perPage).coerceIn(0, size.perPage)

    /**
     * The folder index a held icon centred at ([x], [y]) on [page] would take, in pixels from the page's top
     * left. Cells past the last item mean "at the end", as in Launcher3; null when outside the page's grid.
     */
    fun slotAt(
        x: Float,
        y: Float,
        cellWidth: Float,
        cellHeight: Float,
        size: Size,
        page: Int,
        count: Int,
        rtl: Boolean,
    ): Int? {
        if (cellWidth <= 0f || cellHeight <= 0f || count <= 0) return null
        val width = cellWidth * size.columns
        val height = cellHeight * size.rows
        if (x < 0f || x >= width || y < 0f || y >= height) return null
        val onPage = itemsOnPage(count, size, page)
        if (onPage == 0) return null
        val fromStart = if (rtl) width - x else x
        val column = (fromStart / cellWidth).toInt().coerceIn(0, size.columns - 1)
        val row = (y / cellHeight).toInt().coerceIn(0, size.rows - 1)
        return page * size.perPage + (row * size.columns + column).coerceAtMost(onPage - 1)
    }

    /** [keys] with [held] moved to [target], the order the folder shows while the held icon rests there. */
    fun <T> reordered(keys: List<T>, held: T, target: Int?): List<T> {
        val from = keys.indexOf(held)
        if (target == null || from < 0) return keys
        val to = target.coerceIn(0, keys.lastIndex)
        if (to == from) return keys
        return keys.toMutableList().apply {
            removeAt(from)
            add(to, held)
        }
    }

    /**
     * The panel's top left for a panel [width] x [height] opened from an icon centred at ([anchorX], [anchorY]),
     * Launcher3's `Folder.centerAboutIcon`: centred on the icon, then kept inside the bounds [left], [top],
     * [right], [bottom]; a panel larger than the bounds is centred on them. Without an anchor it is centred.
     */
    fun panelOrigin(
        anchorX: Float?,
        anchorY: Float?,
        width: Float,
        height: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Pair<Float, Float> {
        val x = place(anchorX, width, left, right)
        val y = place(anchorY, height, top, bottom)
        return x to y
    }

    private fun place(anchor: Float?, extent: Float, start: Float, end: Float): Float {
        val available = end - start
        if (anchor == null || extent >= available) return start + (available - extent) / 2f
        return (anchor - extent / 2f).coerceIn(start, end - extent)
    }

    /** Fitted dimensions for an open folder panel, guaranteed not to exceed [availableWidth] x [availableHeight]. */
    data class FittedPanel(
        val grid: Size,
        val cellWidth: Float,
        val cellHeight: Float,
        val iconSize: Float,
        val width: Float,
        val height: Float,
    )

    /**
     * Sizes the folder grid and cells so the panel always stays within [availableWidth] x [availableHeight]
     * (including short phone landscape viewports), capping rows first and then tightening cell/icon height if needed.
     */
    fun fitPanel(
        count: Int,
        maxColumns: Int,
        maxRows: Int,
        wantCellWidth: Float,
        wantCellHeight: Float,
        wantIconSize: Float,
        labelBlock: Float,
        pad: Float,
        footer: Float,
        availableWidth: Float,
        availableHeight: Float,
    ): FittedPanel {
        val availW = availableWidth.coerceAtLeast(1f)
        val availH = availableHeight.coerceAtLeast(1f)
        val grid = size(count, maxColumns = maxColumns, maxRows = maxRows)
        val cellW = minOf(wantCellWidth, ((availW - 2f * pad) / grid.columns).coerceAtLeast(1f)).coerceAtLeast(1f)
        val maxCellH = ((availH - pad - footer) / grid.rows).coerceAtLeast(1f)
        val cellH = minOf(wantCellHeight, maxCellH).coerceAtLeast(1f)
        val fittedIcon = wantIconSize
            .coerceAtMost((cellW - 8f).coerceAtLeast(1f))
            .coerceAtMost((cellH - labelBlock - 6f).coerceAtLeast(minOf(wantIconSize, cellH * 0.5f)))
            .coerceAtLeast(1f)
        return FittedPanel(
            grid = grid,
            cellWidth = cellW,
            cellHeight = cellH,
            iconSize = fittedIcon,
            width = cellW * grid.columns + 2f * pad,
            height = cellH * grid.rows + pad + footer,
        )
    }
}

/**
 * The folder's open and close motion, after Launcher3's `FolderAnimationManager`: the panel is revealed from a
 * square the size of the folder icon (in the icon's shape) to its full rounded rectangle while it scales up
 * from the icon and moves from the icon to its place; the apps shown in the icon's preview travel from their
 * places in the preview to their cells. Pure, in pixels of one coordinate space, so it can be tested.
 */
object FolderMotion {
    /** How the panel is drawn at a progress: scale about its centre, then this translation. */
    data class PanelTransform(val scale: Float, val translationX: Float, val translationY: Float)

    /** One preview item's own scale (about its icon's centre) and translation, inside the panel's transform. */
    data class ItemTransform(val scale: Float, val translationX: Float, val translationY: Float)

    /** The side of the square the reveal starts from, in panel pixels: it maps onto the folder icon. */
    fun startSide(panelWidth: Float, panelHeight: Float): Float = minOf(panelWidth, panelHeight)

    /**
     * The panel at [progress] (0 at the icon, 1 open), for a panel at [panelLeft], [panelTop] sized [panelWidth]
     * x [panelHeight] opened from an icon [iconSize] wide centred at ([iconX], [iconY]).
     */
    fun panel(
        progress: Float,
        iconX: Float,
        iconY: Float,
        iconSize: Float,
        panelLeft: Float,
        panelTop: Float,
        panelWidth: Float,
        panelHeight: Float,
    ): PanelTransform {
        val p = progress.coerceIn(0f, 1f)
        val side = startSide(panelWidth, panelHeight).coerceAtLeast(1f)
        val startScale = iconSize / side
        val scale = startScale + (1f - startScale) * p
        val centreX = panelLeft + panelWidth / 2f
        val centreY = panelTop + panelHeight / 2f
        return PanelTransform(scale, (iconX - centreX) * (1f - p), (iconY - centreY) * (1f - p))
    }

    /**
     * The reveal's size at [progress]: from the start square to the whole panel, and its corner from the icon's
     * ([iconCornerFraction] of the square's side) to the panel's [panelCorner].
     */
    fun reveal(
        progress: Float,
        panelWidth: Float,
        panelHeight: Float,
        iconCornerFraction: Float,
        panelCorner: Float,
    ): Triple<Float, Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        val side = startSide(panelWidth, panelHeight)
        val width = side + (panelWidth - side) * p
        val height = side + (panelHeight - side) * p
        val corner = side * iconCornerFraction + (panelCorner - side * iconCornerFraction) * p
        return Triple(width, height, corner)
    }

    /**
     * A preview item at [progress]: its icon is drawn [iconSize] wide centred at ([cellIconX], [cellIconY]) in
     * the open panel; in the folder icon it was [previewSize] wide centred at ([previewX], [previewY]). Returns
     * the item's own transform, applied inside [panel] (whose centre is ([panelCentreX], [panelCentreY])), that
     * puts its icon on the straight path between the two at the matching size.
     */
    fun item(
        progress: Float,
        panel: PanelTransform,
        panelCentreX: Float,
        panelCentreY: Float,
        cellIconX: Float,
        cellIconY: Float,
        iconSize: Float,
        previewX: Float,
        previewY: Float,
        previewSize: Float,
    ): ItemTransform {
        val p = progress.coerceIn(0f, 1f)
        val wantX = previewX + (cellIconX - previewX) * p
        val wantY = previewY + (cellIconY - previewY) * p
        val wantSize = previewSize + (iconSize - previewSize) * p
        val s = panel.scale.coerceAtLeast(0.001f)
        // The panel maps a point q to centre + (q - centre) * s + translation; solve for the item's shift.
        val dx = (wantX - panelCentreX - panel.translationX) / s + panelCentreX - cellIconX
        val dy = (wantY - panelCentreY - panel.translationY) / s + panelCentreY - cellIconY
        return ItemTransform(wantSize / (iconSize.coerceAtLeast(0.001f) * s), dx, dy)
    }
}
