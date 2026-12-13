package org.openminimal.launcher.widget

import kotlin.math.abs
import kotlin.math.roundToInt

/** Which edge of a widget a resize handle moves. */
enum class WidgetEdge { LEFT, TOP, RIGHT, BOTTOM }

/** Inclusive span limits of one widget, in cells. */
data class SpanBounds(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int) {
    companion object {
        fun fixed(spanX: Int, spanY: Int) = SpanBounds(spanX, spanY, spanX, spanY)
    }
}

/**
 * Pure placement rules for cell-based widgets. Widgets never overlap each other and never leave the
 * column range. Icons are not placed here: they flow around the cells widgets occupy
 * ([iconSlots]), so a widget can never sit on top of an icon.
 */
object WidgetGrid {
    /**
     * Upper bound on rows a widget may reach when no page height is given, so a runaway move cannot
     * push content out of reach. A paged home passes its real row count instead.
     */
    const val MAX_ROWS = 24

    /** Pages are indexed from 0; anything at or past this is treated as corrupt. */
    const val MAX_PAGES = 32

    fun inBounds(rect: CellRect, columns: Int, rows: Int = MAX_ROWS): Boolean =
        rect.x >= 0 && rect.y >= 0 && rect.spanX >= 1 && rect.spanY >= 1 && rect.page in 0 until MAX_PAGES &&
            rect.right <= columns && rect.bottom <= rows

    fun isFree(rect: CellRect, occupied: Collection<CellRect>): Boolean = occupied.none { it.overlaps(rect) }

    fun canPlace(rect: CellRect, columns: Int, occupied: Collection<CellRect>, rows: Int = MAX_ROWS): Boolean =
        inBounds(rect, columns, rows) && isFree(rect, occupied)

    /**
     * First free spot on [page] scanning rows top to bottom, then left to right, starting at
     * [startRow]. Returns null when nothing fits.
     */
    fun firstFit(
        columns: Int,
        spanX: Int,
        spanY: Int,
        occupied: Collection<CellRect>,
        startRow: Int = 0,
        rows: Int = MAX_ROWS,
        page: Int = 0,
    ): CellRect? {
        if (spanX < 1 || spanY < 1 || spanX > columns) return null
        for (y in startRow.coerceAtLeast(0)..(rows - spanY)) {
            for (x in 0..(columns - spanX)) {
                val candidate = CellRect(x, y, spanX, spanY, page)
                if (isFree(candidate, occupied)) return candidate
            }
        }
        return null
    }

    /**
     * First free spot on [startPage], then on each later page up to [maxPages] pages in total. A page
     * with nothing on it always fits any span that fits the page, so this only returns null for a span
     * larger than a page or when every allowed page is full.
     */
    fun firstFitFrom(
        columns: Int,
        rows: Int,
        spanX: Int,
        spanY: Int,
        occupied: Collection<CellRect>,
        startPage: Int,
        maxPages: Int = MAX_PAGES,
    ): CellRect? {
        for (page in startPage.coerceAtLeast(0) until maxPages.coerceAtMost(MAX_PAGES)) {
            firstFit(columns, spanX, spanY, occupied, rows = rows, page = page)?.let { return it }
        }
        return null
    }

    /**
     * Where a widget a backup recorded at [saved] goes now: exactly there when the cells are free and on a page
     * the home still has, otherwise the first free spot from that page on (then from the first page, when the
     * saved one is gone). [span] is the saved size already limited to what the provider allows.
     */
    fun restoredTarget(
        saved: CellRect,
        span: WidgetSpan,
        columns: Int,
        rows: Int,
        occupied: Collection<CellRect>,
        maxPages: Int,
    ): CellRect? {
        val exact = CellRect(saved.x, saved.y, span.spanX, span.spanY, saved.page)
        if (saved.page < maxPages && canPlace(exact, columns, occupied, rows)) return exact
        val from = saved.page.takeIf { it in 0 until maxPages } ?: 0
        return firstFitFrom(columns, rows, span.spanX, span.spanY, occupied, from, maxPages)
            ?: firstFitFrom(columns, rows, span.spanX, span.spanY, occupied, 0, maxPages)
    }

    /** Moves [rect] by whole cells on its own page. Returns the original when the target is blocked or out of bounds. */
    fun move(rect: CellRect, dx: Int, dy: Int, columns: Int, others: Collection<CellRect>, rows: Int = MAX_ROWS): CellRect {
        val moved = rect.copy(x = rect.x + dx, y = rect.y + dy)
        return if (moved != rect && canPlace(moved, columns, others, rows)) moved else rect
    }

    /**
     * Moves one [edge] by [deltaCells] (positive grows outward from the widget centre on the
     * right/bottom edges and toward the left/top on those edges, i.e. positive always means "bigger").
     * The result is the largest change not exceeding the request that stays inside [bounds], the
     * column range and clear of [others]. A fully blocked request returns [rect] unchanged.
     */
    fun resize(
        rect: CellRect,
        edge: WidgetEdge,
        deltaCells: Int,
        bounds: SpanBounds,
        columns: Int,
        others: Collection<CellRect>,
        rows: Int = MAX_ROWS,
        canReflow: (CellRect) -> Boolean = { true },
    ): CellRect {
        val horizontal = edge == WidgetEdge.LEFT || edge == WidgetEdge.RIGHT
        val span = if (horizontal) rect.spanX else rect.spanY
        val minSpan = if (horizontal) bounds.minX else bounds.minY
        val maxSpan = if (horizontal) bounds.maxX else bounds.maxY
        val space = when (edge) {
            WidgetEdge.LEFT -> rect.x
            WidgetEdge.RIGHT -> columns - rect.right
            WidgetEdge.TOP -> rect.y
            WidgetEdge.BOTTOM -> rows - rect.bottom
        }
        var delta = deltaCells.coerceIn(minOf(0, minSpan - span), maxOf(0, minOf(maxSpan - span, space)))
        val step = if (delta > 0) -1 else 1
        while (delta != 0) {
            val candidate = applyEdge(rect, edge, delta)
            if (candidate.spanX in bounds.minX..bounds.maxX &&
                candidate.spanY in bounds.minY..bounds.maxY &&
                canPlace(candidate, columns, others, rows) && canReflow(candidate)
            ) {
                return candidate
            }
            // Walk toward zero until a legal size is found, so a drag past the limit still snaps to it.
            delta += step
        }
        return rect
    }

    private fun applyEdge(rect: CellRect, edge: WidgetEdge, grow: Int): CellRect = when (edge) {
        WidgetEdge.RIGHT -> rect.copy(spanX = rect.spanX + grow)
        WidgetEdge.BOTTOM -> rect.copy(spanY = rect.spanY + grow)
        WidgetEdge.LEFT -> rect.copy(x = rect.x - grow, spanX = rect.spanX + grow)
        WidgetEdge.TOP -> rect.copy(y = rect.y - grow, spanY = rect.spanY + grow)
    }

    /**
     * Re-fits placements after the grid changed (columns, rows). Placements keep their page and order.
     * A rect that starts below the page is wrapped onto the following pages (`y / rows` pages down), one
     * that only overhangs is pulled up, and a widget that no longer fits is narrowed to the new width
     * (respecting its minimum) and, if still blocked, moved to the first free spot on its page or a
     * later one. Widgets that cannot be placed at all (wider or taller than a page) are returned in
     * `dropped` so the caller can keep them out of the visible grid instead of overlapping others.
     */
    fun reflow(
        columns: Int,
        placements: List<WidgetPlacement>,
        rows: Int = MAX_ROWS,
        boundsOf: (WidgetPlacement) -> SpanBounds,
    ): Reflow {
        val kept = ArrayList<WidgetPlacement>(placements.size)
        val dropped = ArrayList<WidgetPlacement>()
        // Page, then row-major order keeps the visual order stable.
        for (p in placements.sortedWith(compareBy({ it.rect.page }, { it.rect.y }, { it.rect.x }))) {
            val rect = wrapRows(p.rect, rows)
            val occupied = kept.map { it.rect }
            if (canPlace(rect, columns, occupied, rows)) {
                kept += if (rect == p.rect) p else p.copy(rect = rect)
                continue
            }
            val bounds = boundsOf(p)
            val narrowed = rect.copy(spanX = rect.spanX.coerceAtMost(columns).coerceAtLeast(1))
            val fitted = narrowed.copy(spanX = narrowed.spanX.coerceAtLeast(minOf(bounds.minX, columns)))
            val spot = if (canPlace(fitted, columns, occupied, rows)) {
                fitted
            } else {
                firstFitFrom(columns, rows, fitted.spanX, fitted.spanY, occupied, rect.page, maxPages = VerticalWidgets.PAGE)
            }
            if (spot != null) kept += p.copy(rect = spot) else dropped += p
        }
        return Reflow(kept, dropped)
    }

    /** Brings a rect that is taller or lower than [rows] back onto a page; see [reflow]. */
    internal fun wrapRows(rect: CellRect, rows: Int): CellRect {
        if (rows < 1) return rect
        var r = rect
        if (r.y >= rows) r = r.copy(page = (r.page + r.y / rows).coerceAtMost(VerticalWidgets.PAGE - 1), y = r.y % rows)
        if (r.spanY > rows) r = r.copy(spanY = rows)
        if (r.bottom > rows) r = r.copy(y = rows - r.spanY)
        return r
    }

    data class Reflow(val placements: List<WidgetPlacement>, val dropped: List<WidgetPlacement>)

    /** One grid cell. */
    data class Cell(val x: Int, val y: Int)

    /**
     * Cells for [count] icons in row-major order, skipping every cell a widget occupies. This is the
     * single source of truth that keeps icons and widgets from overlapping.
     */
    fun iconSlots(columns: Int, occupied: Collection<CellRect>, count: Int, startRow: Int = 0): List<Cell> {
        if (columns < 1 || count <= 0) return emptyList()
        val slots = ArrayList<Cell>(count)
        var y = startRow.coerceAtLeast(0)
        while (slots.size < count) {
            for (x in 0 until columns) {
                if (slots.size == count) break
                if (occupied.none { it.contains(x, y) }) slots += Cell(x, y)
            }
            y++
        }
        return slots
    }

    /**
     * Row-major cell list for a plain (non-lazy) icon grid: each entry is the index of the icon drawn
     * there, or null for a cell a widget covers. Ends after the last icon and the last widget row.
     */
    fun gridFlow(columns: Int, occupied: Collection<CellRect>, iconCount: Int): List<Int?> {
        val slots = iconSlots(columns, occupied, iconCount)
        val rows = rowCount(slots, occupied)
        val byCell = slots.withIndex().associate { (i, c) -> c to i }
        return List(rows * columns) { n -> byCell[Cell(n % columns, n / columns)] }
    }

    /** Number of grid rows the content needs: the last icon row or widget row, whichever is lower. */
    fun rowCount(slots: List<Cell>, occupied: Collection<CellRect>): Int =
        maxOf(slots.maxOfOrNull { it.y + 1 } ?: 0, occupied.maxOfOrNull { it.bottom } ?: 0)

    /** Converts a pointer drag distance into whole cells, rounding to the nearest cell. */
    fun dragToCells(dragPx: Float, cellPlusSpacingPx: Float): Int {
        if (cellPlusSpacingPx <= 0f) return 0
        val cells = abs(dragPx) / cellPlusSpacingPx
        val rounded = (cells + 0.5f).toInt()
        return if (dragPx < 0) -rounded else rounded
    }

    /**
     * Computes the snapped [CellRect] for dragging a widget of size [spanX] x [spanY] whose visual
     * centre sits at ([centerX], [centerY]) in pager-local pixels on [page].
     *
     * Returns null when the centre lies outside the page bounds or the snapped cells overlap any
     * rectangle in [occupied] (other widgets and icons).
     */
    fun dropTarget(
        centerX: Float,
        centerY: Float,
        pagerWidthPx: Float,
        pagerHeightPx: Float,
        columns: Int,
        rows: Int,
        gapPx: Float,
        spanX: Int,
        spanY: Int,
        page: Int,
        rtl: Boolean,
        occupied: Collection<CellRect>,
    ): CellRect? {
        if (columns < 1 || rows < 1 || spanX < 1 || spanY < 1 || spanX > columns || spanY > rows) return null
        if (pagerWidthPx <= 0f || pagerHeightPx <= 0f || page !in 0 until MAX_PAGES) return null
        if (centerX < 0f || centerX > pagerWidthPx || centerY < 0f || centerY > pagerHeightPx) return null
        val stepX = (pagerWidthPx + gapPx) / columns
        val stepY = (pagerHeightPx + gapPx) / rows
        if (stepX <= 0f || stepY <= 0f) return null
        val widgetW = spanX * stepX - gapPx
        val widgetH = spanY * stepY - gapPx
        val startEdgePx = (if (rtl) pagerWidthPx - centerX else centerX) - widgetW / 2f
        val topEdgePx = centerY - widgetH / 2f
        val col = (startEdgePx / stepX).roundToInt().coerceIn(0, columns - spanX)
        val row = (topEdgePx / stepY).roundToInt().coerceIn(0, rows - spanY)
        val candidate = CellRect(col, row, spanX, spanY, page)
        return if (canPlace(candidate, columns, occupied, rows)) candidate else null
    }

    /** Visual centre (x, y) of [rect] in pager-local pixels, matching [dropTarget] in both LTR and RTL. */
    fun rectCenterPx(
        rect: CellRect,
        pagerWidthPx: Float,
        pagerHeightPx: Float,
        columns: Int,
        rows: Int,
        gapPx: Float,
        rtl: Boolean,
    ): Pair<Float, Float> {
        if (columns < 1 || rows < 1 || pagerWidthPx <= 0f || pagerHeightPx <= 0f) return 0f to 0f
        val stepX = (pagerWidthPx + gapPx) / columns
        val stepY = (pagerHeightPx + gapPx) / rows
        val widgetW = rect.spanX * stepX - gapPx
        val widgetH = rect.spanY * stepY - gapPx
        val startEdge = rect.x * stepX
        val left = if (rtl) pagerWidthPx - startEdge - widgetW else startEdge
        val top = rect.y * stepY
        return (left + widgetW / 2f) to (top + widgetH / 2f)
    }
}
