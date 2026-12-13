package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets

internal sealed interface ClassicPageEdit {
    data object Add : ClassicPageEdit
    data class Move(val from: Int, val to: Int) : ClassicPageEdit
    data class Remove(val page: Int) : ClassicPageEdit
}

/** The saved Classic pages, including pages kept empty on purpose and items outside the viewport. */
internal class ClassicPages(
    cells: Map<String, GridCell>,
    widgetsAndPlaceholders: Collection<CellRect>,
    private val keptPages: Set<Int>,
) {
    private val widgetPages = widgetsAndPlaceholders.mapNotNullTo(mutableSetOf()) { rect ->
        rect.page.takeUnless { VerticalWidgets.isVertical(rect) }
    }
    private val occupiedPages = cells.values.mapTo(widgetPages.toMutableSet()) { it.page }
    val count = 1 + maxOf(occupiedPages.maxOrNull() ?: 0, keptPages.maxOrNull() ?: 0)
    val canAdd: Boolean get() = count < VerticalWidgets.PAGE

    fun isEmpty(page: Int): Boolean = page !in occupiedPages

    fun canRemove(page: Int): Boolean = count > 1 && page in 0 until count && isEmpty(page)

    fun canMove(from: Int, to: Int): Boolean {
        if (from !in 0 until count || to !in 0 until count || from == to) return false
        // Some old layouts can have icons on the last index, which is reserved for Vertical widgets.
        // Moving that index is safe only when the page becoming last has no widgets.
        return when {
            to == VerticalWidgets.PAGE -> from !in widgetPages
            from == VerticalWidgets.PAGE -> (from - 1) !in widgetPages
            else -> true
        }
    }

    fun plan(edit: ClassicPageEdit): ClassicPlacement.PageRemap? = when (edit) {
        ClassicPageEdit.Add -> if (canAdd) ClassicPlacement.renumberPages(0 until count, addedPage = count) else null
        is ClassicPageEdit.Move -> if (canMove(edit.from, edit.to)) {
            val order = (0 until count).toMutableList()
            order.add(edit.to, order.removeAt(edit.from))
            val keepLast = order.lastIndex.takeIf { isEmpty(order.last()) }
            ClassicPlacement.renumberPages(order, keepPage = keepLast)
        } else null
        is ClassicPageEdit.Remove -> if (canRemove(edit.page)) {
            val last = (occupiedPages + keptPages).filterNot { it == edit.page }.maxOrNull() ?: 0
            val order = (0..last).filterNot { it == edit.page }.ifEmpty { listOf(if (edit.page == 0) 1 else 0) }
            ClassicPlacement.renumberPages(order)
        } else null
    }
}
