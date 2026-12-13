package org.openminimal.launcher.ui.components

import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.SpanBounds
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGridSpec

/** Whether an item in an ordered list (dock, vertical favorites, folder) can step earlier or later. */
internal data class ListMoveAvailability(
    val canMoveEarlier: Boolean,
    val canMoveLater: Boolean,
)

/** Which visual single-cell step directions exist for a classic home grid item. */
internal data class GridStepAvailability(
    val canLeft: Boolean,
    val canRight: Boolean,
    val canUp: Boolean,
    val canDown: Boolean,
)

/** Which non-drag resize and move accessibility actions can currently change a classic widget. */
internal data class WidgetActionAvailability(
    val canWider: Boolean,
    val canNarrower: Boolean,
    val canTaller: Boolean,
    val canShorter: Boolean,
    val canMoveLeft: Boolean,
    val canMoveRight: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** Which height resize actions can currently change a vertical widget. */
internal data class VerticalWidgetResizeAvailability(
    val canTaller: Boolean,
    val canShorter: Boolean,
)

/** Pure accessibility helpers kept outside composables so they can be unit-tested directly. */
internal object AccessibilitySemantics {
    /** Joins non-blank state parts (e.g. "Collapsed" + "3 notifications"), returning null when none apply. */
    fun combineStateDescriptions(vararg parts: String?): String? {
        val nonBlank = parts.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        return if (nonBlank.isEmpty()) null else nonBlank.joinToString(", ")
    }

    fun listMoveAvailability(index: Int, count: Int): ListMoveAvailability = ListMoveAvailability(
        canMoveEarlier = index > 0 && index < count,
        canMoveLater = index in 0 until count - 1,
    )

    fun gridStepAvailability(
        cell: GridCell,
        columns: Int,
        rows: Int,
        rtl: Boolean,
        blocked: Collection<CellRect>,
    ): GridStepAvailability {
        val leftDx = if (rtl) 1 else -1
        return GridStepAvailability(
            canLeft = hasUnblockedStep(cell, leftDx, 0, columns, rows, blocked),
            canRight = hasUnblockedStep(cell, -leftDx, 0, columns, rows, blocked),
            canUp = hasUnblockedStep(cell, 0, -1, columns, rows, blocked),
            canDown = hasUnblockedStep(cell, 0, 1, columns, rows, blocked),
        )
    }

    private fun hasUnblockedStep(
        from: GridCell,
        dx: Int,
        dy: Int,
        columns: Int,
        rows: Int,
        blocked: Collection<CellRect>,
    ): Boolean {
        var x = from.x + dx
        var y = from.y + dy
        while (x in 0 until columns && y in 0 until rows) {
            if (!ClassicPlacement.isBlocked(blocked, GridCell(x, y, from.page))) return true
            x += dx
            y += dy
        }
        return false
    }

    fun widgetActionAvailability(
        rect: CellRect,
        bounds: SpanBounds,
        grid: WidgetGridSpec,
        rtl: Boolean,
    ): WidgetActionAvailability {
        val leftDx = if (rtl) 1 else -1
        return WidgetActionAvailability(
            canWider = rect.spanX < bounds.maxX && rect.spanX < grid.columns,
            canNarrower = rect.spanX > bounds.minX && rect.spanX > 1,
            canTaller = rect.spanY < bounds.maxY && rect.spanY < grid.rows,
            canShorter = rect.spanY > bounds.minY && rect.spanY > 1,
            canMoveLeft = rect.x + leftDx >= 0 && rect.x + leftDx + rect.spanX <= grid.columns,
            canMoveRight = rect.x - leftDx >= 0 && rect.x - leftDx + rect.spanX <= grid.columns,
            canMoveUp = rect.y > 0,
            canMoveDown = rect.y + rect.spanY < grid.rows,
        )
    }

    fun verticalWidgetResizeAvailability(
        spanY: Int,
        bounds: IntRange = 1..VerticalWidgets.MAX_UNITS,
    ): VerticalWidgetResizeAvailability {
        val clamped = spanY.coerceIn(bounds.first, bounds.last)
        return VerticalWidgetResizeAvailability(
            canTaller = clamped < bounds.last,
            canShorter = clamped > bounds.first,
        )
    }
}
