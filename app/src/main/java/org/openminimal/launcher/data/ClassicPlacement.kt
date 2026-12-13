package org.openminimal.launcher.data

import kotlin.math.abs
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.SpanBounds
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetEdge
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec

/**
 * One cell of the classic home grid. [page] is the horizontal home page, [x] counts from the start edge
 * (the right edge in RTL) and [y] from the top of the page, so the same triple describes a widget rect
 * cell and an icon cell in both directions.
 */
data class GridCell(val x: Int, val y: Int, val page: Int = 0)

/** Where a held icon lands on the home and the icons that move out of its way, from [ClassicPlacement.makeRoom]. */
data class RoomPlan(val cell: GridCell, val moves: Map<String, GridCell>)

internal data class WidgetResizePlan(val rect: CellRect, val moves: Map<String, GridCell>)

/**
 * Pure placement rules for app icons on the paged classic home.
 *
 * Every page is a fixed `columns x rows` grid shared by icons and widgets. Each pinned app may have a
 * stored cell. Cells that are missing (apps pinned before positions existed, or pinned from a menu) are
 * filled in pinned order at the first free spot, scanning page after page, which is exactly how the older
 * saved order flowed. Vacated cells stay empty, so gaps persist. Widgets own the cells they cover: an
 * icon is never drawn there. When a widget temporarily covers a stored icon cell after a grid change,
 * the icon is shown at the next free cell. Direct widget moves store their icon reflow explicitly.
 *
 * Data saved before pages existed holds cells with a row beyond the page height. Those are wrapped
 * deterministically (`page += y / rows`, `y %= rows`), so an old tall single page becomes consecutive
 * pages in the same reading order. The same rule re-flows icons when the user lowers the row count.
 *
 * Every function takes the widget rects that are currently on screen as [blocked]; callers filter them
 * with the widget grid's `inBounds` so both sides agree on which widgets exist. [rows] is the page height;
 * the default means "no page height", which keeps everything on one tall page.
 */
object ClassicPlacement {
    /** Stored cells beyond these are treated as corrupt data and dropped. */
    const val MAX_COLUMN = 63
    const val MAX_ROW = 999
    const val MAX_PAGE = WidgetGrid.MAX_PAGES - 1

    /** Page height used when none is given. */
    const val UNBOUNDED_ROWS = Int.MAX_VALUE

    fun isBlocked(blocked: Collection<CellRect>, cell: GridCell): Boolean =
        blocked.any { it.covers(cell.page, cell.x, cell.y) }

    /** True when an icon may be dropped on [cell]: inside the page and not under a widget. */
    fun isLandable(cell: GridCell, columns: Int, blocked: Collection<CellRect>, maxRows: Int): Boolean =
        cell.x in 0 until columns && cell.y in 0 until maxRows && cell.page in 0..MAX_PAGE && !isBlocked(blocked, cell)

    /** Wraps a cell whose row is below the page onto the following pages; see the class comment. */
    fun wrap(cell: GridCell, rows: Int): GridCell =
        if (rows < 1 || cell.y < rows) cell
        else cell.copy(page = (cell.page + cell.y / rows).coerceAtMost(MAX_PAGE), y = cell.y % rows)

    /**
     * The cell every key in [pinned] is drawn at. Valid stored cells win; icons whose stored cell is
     * unusable (under a widget, past the last column, shared with an earlier icon) and icons with no
     * stored cell take the first free cell in pinned order.
     */
    fun resolve(
        columns: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        rows: Int = UNBOUNDED_ROWS,
    ): Map<String, GridCell> {
        if (columns < 1 || rows < 1) return emptyMap()
        val wrapped = HashMap<String, GridCell>(stored.size)
        for ((key, cell) in stored) wrapped[key] = wrap(cell, rows)
        val taken = HashSet<GridCell>()
        val kept = HashMap<String, GridCell>()
        for (key in pinned) {
            val cell = wrapped[key] ?: continue
            if (key !in kept && isLandable(cell, columns, blocked, rows) && taken.add(cell)) {
                kept[key] = cell
            }
        }
        val result = LinkedHashMap<String, GridCell>(pinned.size)
        for (key in pinned) {
            if (key in result) continue
            val hint = wrapped[key]
            val cell = kept[key]
                ?: firstFree(columns, rows, hint?.page ?: 0, hint?.y ?: 0, taken, blocked)?.also { taken += it }
                ?: continue // Full: keep the key pinned, without inventing an invalid or overlapping cell.
            result[key] = cell
        }
        return result
    }

    private fun firstFree(
        columns: Int,
        rows: Int,
        startPage: Int,
        startRow: Int,
        taken: Set<GridCell>,
        blocked: Collection<CellRect>,
    ): GridCell? {
        if (columns < 1 || rows < 1) return null
        val firstPage = startPage.coerceIn(0, MAX_PAGE)
        val firstRow = startRow.coerceIn(0, minOf(MAX_ROW, rows - 1))
        // Scan from the hint, then wrap to fill earlier gaps before declaring the grid full.
        for (page in firstPage..MAX_PAGE) {
            for (y in (if (page == firstPage) firstRow else 0) until rows) {
                for (x in 0 until columns) {
                    val cell = GridCell(x, y, page)
                    if (cell !in taken && !isBlocked(blocked, cell)) return cell
                }
            }
        }
        for (page in 0..firstPage) {
            for (y in 0 until (if (page == firstPage) firstRow else rows)) {
                for (x in 0 until columns) {
                    val cell = GridCell(x, y, page)
                    if (cell !in taken && !isBlocked(blocked, cell)) return cell
                }
            }
        }
        return null
    }

    /** First free cell on [page] only, scanning row-major, or null when the page is full. */
    fun firstFreeOnPage(
        columns: Int,
        rows: Int,
        page: Int,
        taken: Collection<GridCell>,
        blocked: Collection<CellRect>,
    ): GridCell? {
        if (page !in 0..MAX_PAGE) return null
        for (y in 0 until rows) for (x in 0 until columns) {
            val cell = GridCell(x, y, page)
            if (cell !in taken && !isBlocked(blocked, cell)) return cell
        }
        return null
    }

    /**
     * Pages the home needs: the highest page that holds an icon or a widget, plus one, and never fewer
     * than one. Trailing pages with nothing on them therefore disappear on their own; page 0 always stays.
     */
    fun pageCount(resolved: Map<String, GridCell>, blocked: Collection<CellRect>, ignoring: String? = null): Int =
        1 + maxOf(
            0,
            resolved.entries.maxOfOrNull { if (it.key == ignoring) 0 else it.value.page } ?: 0,
            blocked.maxOfOrNull { it.page } ?: 0,
        )

    /** Renumbers pages as a unit, so every item on a page follows the same mapping. */
    class PageRemap internal constructor(
        val remap: Map<Int, Int>,
        val addedPage: Int? = null,
        private val keepPage: Int? = null,
    ) {
        val pageCount: Int get() = remap.size + if (addedPage == null) 0 else 1

        fun page(page: Int): Int = remap[page] ?: page

        /** If an empty page was removed, follows the next page or the last surviving page. */
        fun follow(page: Int): Int = (remap[page] ?: remap.keys.count { it < page }).coerceIn(0, pageCount - 1)

        fun cells(cells: Map<String, GridCell>): Map<String, GridCell> =
            cells.mapValues { (_, cell) -> cell.copy(page = page(cell.page)) }

        fun rect(rect: CellRect): CellRect =
            if (VerticalWidgets.isVertical(rect)) rect else rect.copy(page = page(rect.page))

        internal fun applyTo(grid: GridLayoutState, resolved: Map<String, GridCell>): GridLayoutState {
            val cells = cells(resolved)
            val kept = grid.keptPages.mapNotNullTo(mutableSetOf(), remap::get)
            addedPage?.let(kept::add)
            keepPage?.let(kept::add)
            return grid.copy(
                cells = cells,
                pinned = visualOrder(grid.pinned, cells),
                keptPages = kept,
                defaultPage = follow(grid.defaultPage.coerceAtMost(remap.keys.max())),
                configured = true,
            )
        }
    }

    /**
     * Launcher3's `stripEmptyScreens`: removes unused pages while retaining the ones added in the overview.
     * Widgets outside the current grid bounds still count, since they may reappear when the grid grows.
     */
    fun compactPages(
        resolved: Map<String, GridCell>,
        widgets: Collection<CellRect>,
        keptPages: Set<Int> = emptySet(),
    ): PageRemap? {
        val used = sortedSetOf<Int>()
        resolved.values.mapTo(used) { it.page }
        widgets.filterNot(VerticalWidgets::isVertical).mapTo(used) { it.page }
        used += keptPages
        if (used.isEmpty() || used.size == used.last() + 1) return null
        return renumberPages(used)
    }

    internal fun renumberPages(order: Iterable<Int>, addedPage: Int? = null, keepPage: Int? = null): PageRemap =
        PageRemap(order.withIndex().associate { (index, page) -> page to index }, addedPage, keepPage)

    /**
     * Makes room at [target] while an icon is held over it, the way Pixel Launcher does: the icons in the way
     * are pushed along [direction] (away from the finger) up to the nearest gap, or the other ways round, or
     * moved to the nearest free cell; widgets never move. See [ReorderSolver]. [layout] is every icon's resolved
     * cell; [held]'s own cell counts as free because it is leaving.
     *
     * Returns where the held icon lands and the icons that move there and where to (no moves when [target] is
     * already free), or null when [target] cannot be landed on or its page has no free cell at all.
     */
    fun makeRoom(
        layout: Map<String, GridCell>,
        held: String?,
        target: GridCell,
        columns: Int,
        rows: Int,
        blocked: Collection<CellRect>,
        direction: ReorderSolver.Direction = ReorderSolver.Direction(1, 0),
    ): RoomPlan? {
        if (rows == UNBOUNDED_ROWS || !isLandable(target, columns, blocked, rows)) return null
        val items = HashMap<String, ReorderSolver.Area>()
        for ((key, cell) in layout) {
            if (key != held && cell.page == target.page) items[key] = ReorderSolver.Area(cell.x, cell.y)
        }
        val fixed = blocked.filter { it.page == target.page }.map { ReorderSolver.Area(it.x, it.y, it.spanX, it.spanY) }
        val solution = ReorderSolver.solve(columns, rows, items, fixed, target.x, target.y, direction = direction)
            ?: return null
        return RoomPlan(
            GridCell(solution.cell.x, solution.cell.y, target.page),
            solution.moves.mapValues { GridCell(it.value.x, it.value.y, target.page) },
        )
    }

    /**
     * Opens the entire target rectangle in one reorder. When a widget changes pages and the
     * destination is too full, the extra displaced icons use space on its old page.
     */
    fun makeRoomForWidget(
        layout: Map<String, GridCell>,
        from: CellRect,
        target: CellRect,
        columns: Int,
        rows: Int,
        otherWidgets: Collection<CellRect>,
    ): Map<String, GridCell>? {
        if (rows == UNBOUNDED_ROWS || VerticalWidgets.isVertical(from) || VerticalWidgets.isVertical(target) ||
            !WidgetGrid.canPlace(target, columns, otherWidgets, rows)
        ) return null
        val covered = layout.entries.filter { (_, cell) -> target.covers(cell.page, cell.x, cell.y) }
        if (covered.isEmpty()) return emptyMap()

        val fixed = otherWidgets.filter { it.page == target.page }
        val items = layout.filterValues { it.page == target.page }
            .mapValuesTo(LinkedHashMap()) { (_, cell) -> ReorderSolver.Area(cell.x, cell.y) }
        val capacity = columns * rows - fixed.sumOf { it.spanX * it.spanY } - target.spanX * target.spanY
        val overflow = (items.size - capacity).coerceAtLeast(0)
        if (overflow > 0 && (from.page == target.page || overflow > covered.size)) return null
        val moves = LinkedHashMap<String, GridCell>()
        if (overflow > 0) {
            val occupied = layout.values.toHashSet()
            val displaced = covered.sortedWith(compareBy({ it.value.y }, { it.value.x }, { it.key }))
            for ((key, _) in displaced.take(overflow)) {
                val free = firstFreeOnPage(columns, rows, from.page, occupied, otherWidgets) ?: return null
                moves[key] = free
                occupied += free
                items.remove(key)
            }
        }

        val direction = ReorderSolver.pushDirection(
            (target.x - from.x) + (target.spanX - from.spanX) / 2f,
            (target.y - from.y) + (target.spanY - from.spanY) / 2f,
        )
        val solution = ReorderSolver.solve(
            columns, rows, items, fixed.map { ReorderSolver.Area(it.x, it.y, it.spanX, it.spanY) },
            target.x, target.y, target.spanX, target.spanY, direction, allowFallback = false,
        ) ?: return null
        moves.putAll(solution.moves.mapValues { (_, area) -> GridCell(area.x, area.y, target.page) })
        return moves
    }

    /** Finds the largest allowed resize that has room for the rest of the page. */
    internal fun resizeWidget(
        layout: Map<String, GridCell>,
        from: CellRect,
        edge: WidgetEdge,
        deltaCells: Int,
        bounds: SpanBounds,
        grid: WidgetGridSpec,
        otherWidgets: List<CellRect>,
    ): WidgetResizePlan {
        var moves: Map<String, GridCell> = emptyMap()
        val rect = WidgetGrid.resize(from, edge, deltaCells, bounds, grid.columns, otherWidgets, grid.rows) { candidate ->
            val reflow = makeRoomForWidget(layout, from, candidate, grid.columns, grid.rows, otherWidgets)
                ?: return@resize false
            moves = reflow
            true
        }
        return WidgetResizePlan(rect, moves)
    }

    /**
     * Drops [key] on [target] and returns every icon's cell (so the caller persists a complete
     * picture), or null when nothing changes: the target is not landable or is where the icon
     * already is. An icon already on the target swaps into the vacated cell.
     */
    fun drop(
        columns: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        key: String,
        target: GridCell,
        maxRows: Int,
    ): Map<String, GridCell>? {
        val current = resolve(columns, pinned, stored, blocked, maxRows)
        val from = current[key] ?: return null
        if (target == from || !isLandable(target, columns, blocked, maxRows)) return null
        val result = LinkedHashMap(current)
        current.entries.firstOrNull { it.key != key && it.value == target }?.let { result[it.key] = from }
        result[key] = target
        return result
    }

    /**
     * Places [key], which is not on the home grid yet (it comes from the drawer or the dock), on the
     * vacant cell [target]. Null when the cell is taken by an icon or widget or cannot be landed on.
     * [pinned] must not contain [key]. The result holds every other icon's cell plus [key]'s.
     */
    fun place(
        columns: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        key: String,
        target: GridCell,
        maxRows: Int,
    ): Map<String, GridCell>? {
        if (!isLandable(target, columns, blocked, maxRows)) return null
        val current = resolve(columns, pinned.filter { it != key }, stored, blocked, maxRows)
        if (current.values.any { it == target }) return null
        return LinkedHashMap(current).also { it[key] = target }
    }

    /**
     * Moves [key] to the nearest landable cell in direction ([dx], [dy]) in logical coordinates on its
     * own page, jumping over widgets. This backs the non-drag move actions. Null when there is nowhere
     * to go.
     */
    fun step(
        columns: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        key: String,
        dx: Int,
        dy: Int,
        rows: Int,
    ): Map<String, GridCell>? {
        if (dx == 0 && dy == 0) return null
        val current = resolve(columns, pinned, stored, blocked, rows)
        val from = current[key] ?: return null
        var x = from.x + dx
        var y = from.y + dy
        while (x in 0 until columns && y in 0 until rows) {
            val cell = GridCell(x, y, from.page)
            if (!isBlocked(blocked, cell)) return drop(columns, pinned, stored, blocked, key, cell, rows)
            x += dx
            y += dy
        }
        return null
    }

    /**
     * Moves [key] by [offset] cells in reading order across pages (negative is earlier), skipping
     * widgets and stopping at the first and last landable cell of the existing pages. An icon already
     * there swaps.
     */
    fun shift(
        columns: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        key: String,
        offset: Int,
        rows: Int,
    ): Map<String, GridCell>? {
        if (offset == 0 || columns < 1 || rows < 1) return null
        val current = resolve(columns, pinned, stored, blocked, rows)
        val from = current[key] ?: return null
        val pageSize = rows * columns
        val pages = pageCount(current, blocked)
        val direction = if (offset > 0) 1 else -1
        var index = from.page * pageSize + from.y * columns + from.x
        var remaining = abs(offset)
        var target: GridCell? = null
        while (remaining > 0) {
            index += direction
            if (index < 0 || index >= pages * pageSize) break
            val within = index % pageSize
            val cell = GridCell(within % columns, within / columns, index / pageSize)
            if (isBlocked(blocked, cell)) continue
            target = cell
            remaining--
        }
        return target?.let { drop(columns, pinned, stored, blocked, key, it, rows) }
    }

    /**
     * Moves [key] to the page [delta] away, keeping its row and column when that cell is free there and
     * otherwise taking the page's first free cell. Moving past the last page opens a new one, unless
     * the icon is alone on the last page (that would only swap one empty page for another). Null when
     * there is no such page or it has no room.
     */
    fun movePage(
        columns: Int,
        rows: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
        key: String,
        delta: Int,
        keptPages: Set<Int> = emptySet(),
    ): Map<String, GridCell>? {
        if (delta == 0) return null
        val current = resolve(columns, pinned, stored, blocked, rows)
        val from = current[key] ?: return null
        val page = from.page + delta
        val lastOtherPage = maxOf(pageCount(current, blocked, ignoring = key) - 1, keptPages.maxOrNull() ?: 0)
        if (page !in 0..MAX_PAGE || page > lastOtherPage + 1) return null
        val others = current.filterKeys { it != key }.values
        val same = from.copy(page = page)
        val target = same.takeIf { it !in others && !isBlocked(blocked, it) && it.y < rows && it.x < columns }
            ?: firstFreeOnPage(columns, rows, page, others, blocked)
            ?: return null
        return LinkedHashMap(current).also { it[key] = target }
    }

    /** [pinned] in reading order of [cells] (page, then row, then column); keys without a cell keep their order at the end. */
    fun visualOrder(pinned: List<String>, cells: Map<String, GridCell>): List<String> =
        pinned.sortedWith(
            compareBy({ cells[it]?.page ?: Int.MAX_VALUE }, { cells[it]?.y ?: Int.MAX_VALUE }, { cells[it]?.x ?: Int.MAX_VALUE }),
        )

    // region persistence codec

    private const val ENTRY_SEPARATOR = "\n"

    /**
     * One `p<page>:<x>:<y>:<key>` line per icon. App keys never contain a newline and the key is read
     * last. Lines of the older `x:y:key` format (before pages) are still read, as page 0.
     */
    internal fun encode(cells: Map<String, GridCell>): String =
        cells.entries.joinToString(ENTRY_SEPARATOR) { "p${it.value.page}:${it.value.x}:${it.value.y}:${it.key}" }

    internal fun decode(value: String?): Map<String, GridCell> {
        if (value.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, GridCell>()
        for (rawLine in value.split(ENTRY_SEPARATOR)) {
            var line = rawLine
            var page = 0
            if (line.startsWith("p")) {
                val end = line.indexOf(':')
                page = (if (end > 1) line.substring(1, end).toIntOrNull() else null) ?: continue
                line = line.substring(end + 1)
            }
            val first = line.indexOf(':')
            val second = if (first < 0) -1 else line.indexOf(':', first + 1)
            if (second < 0) continue
            val x = line.substring(0, first).toIntOrNull() ?: continue
            val y = line.substring(first + 1, second).toIntOrNull() ?: continue
            val key = line.substring(second + 1)
            if (key.isEmpty() || x !in 0..MAX_COLUMN || y !in 0..MAX_ROW || page !in 0..MAX_PAGE) continue
            result[key] = GridCell(x, y, page)
        }
        return result
    }

    // endregion
}
