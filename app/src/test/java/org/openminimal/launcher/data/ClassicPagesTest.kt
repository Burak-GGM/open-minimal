package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets

class ClassicPagesTest {
    private val folder = HomeFolder("f", "Work", listOf("mail", "docs"))
    private val cells = mapOf("app" to GridCell(2, 0, 0), folder.key to GridCell(1, 3, 2))
    private val widget = CellRect(0, 0, 2, 1, 2)
    private val saved = WidgetBackupMetadata("weather/.Widget", 0, 1, 2, 2, page = 2)
    private val vertical = saved.copy(page = VerticalWidgets.PAGE)
    private val setup = RestoredWidgetSetup.of(listOf(saved, vertical), emptyList())
    private val grid = GridLayoutState(
        pinned = cells.keys.toList(),
        dock = listOf("phone"),
        folders = mapOf(folder.id to folder),
        defaultPage = 2,
        keptPages = setOf(1),
    )

    @Test
    fun movingAPageCarriesItsItemsAndHomeMarkerTogether() {
        val pages = ClassicPages(cells, listOf(widget, saved.rect), grid.keptPages)
        val move = requireNotNull(pages.plan(ClassicPageEdit.Move(2, 0)))
        val movedGrid = move.applyTo(grid, cells)
        val restored = setup.remapClassicPages(move::page)

        assertEquals(mapOf(0 to 1, 1 to 2, 2 to 0), move.remap)
        assertEquals(GridCell(2, 0, 1), movedGrid.cells["app"])
        assertEquals(GridCell(1, 3, 0), movedGrid.cells[folder.key])
        assertEquals(listOf(folder.key, "app"), movedGrid.pinned)
        assertEquals(grid.folders, movedGrid.folders)
        assertEquals(grid.dock, movedGrid.dock)
        assertEquals(0, movedGrid.defaultPage)
        assertEquals(setOf(2), movedGrid.keptPages)
        assertEquals(widget.copy(page = 0), move.rect(widget))
        assertEquals(saved.copy(page = 0), restored.actions[0].widget)
        assertEquals(setup.entryId(0), restored.entryId(0))
        assertEquals(vertical, restored.actions[1].widget)
    }

    @Test
    fun movingPastTheHomePagePreservesItsIdentity() {
        val pages = ClassicPages(cells, listOf(widget), grid.keptPages)
        val move = requireNotNull(pages.plan(ClassicPageEdit.Move(0, 2)))

        assertEquals(1, move.applyTo(grid, cells).defaultPage)
        assertEquals(1, move.applyTo(grid.copy(defaultPage = 15), cells).defaultPage)
    }

    @Test
    fun undoRestoresAnIconOnItsRemappedPage() {
        val before = LauncherSettings(grid = grid.copy(cells = cells - "app"))
        val after = before.withoutPlacement(folder.key, Placement.GRID_HOME)
        val move = requireNotNull(ClassicPages(after.grid.cells, listOf(widget), grid.keptPages).plan(ClassicPageEdit.Move(2, 0)))
        val tracker = UndoTracker()
        val token = requireNotNull(tracker.recordIfChanged(before, after, previousWidgetRects = mapOf(1 to widget)))

        tracker.remapClassicPages(token, move, GridContext(4, 5, listOf(widget)))

        val undo = requireNotNull(tracker.consume(token))
        assertEquals(1, undo.settings.grid.cells["app"]?.page)
        assertEquals(0, undo.settings.grid.cells[folder.key]?.page)
        assertEquals(0, undo.settings.grid.defaultPage)
        assertEquals(0, undo.widgetRects?.get(1)?.page)
    }

    @Test
    fun backupUndoKeepsTheOriginalWorkspacePageOrder() {
        val before = LauncherSettings(grid = grid.copy(cells = cells))
        val move = requireNotNull(ClassicPages(cells, listOf(widget), grid.keptPages).plan(ClassicPageEdit.Move(2, 0)))
        val tracker = UndoTracker()
        val token = tracker.record(before, previousRestoredWidgetSetup = setup)

        tracker.remapClassicPages(token, move, GridContext(4, 5, listOf(widget)))

        assertEquals(before, tracker.consume(token)?.settings)
    }

    @Test
    fun explicitlyAddedPagesSurviveCompactionAndCanBeRemoved() {
        val pages = ClassicPages(cells, listOf(widget), grid.keptPages)
        val add = requireNotNull(pages.plan(ClassicPageEdit.Add))
        val added = add.applyTo(grid, cells)
        assertEquals(3, add.addedPage)
        assertEquals(setOf(1, 3), added.keptPages)
        assertNull(ClassicPlacement.compactPages(added.cells, listOf(widget), added.keptPages))

        val withBlank = ClassicPages(added.cells, listOf(widget), added.keptPages)
        val remove = requireNotNull(withBlank.plan(ClassicPageEdit.Remove(1)))
        val removed = remove.applyTo(added.copy(defaultPage = 1), added.cells)
        assertEquals(1, removed.defaultPage)
        assertEquals(setOf(2), removed.keptPages)
        assertEquals(GridCell(1, 3, 1), removed.cells[folder.key])
        assertEquals(1, remove.rect(widget).page)
    }

    @Test
    fun cannotRemoveOccupiedPagesOrTheLastPage() {
        val plain = ClassicPages(emptyMap(), emptyList(), emptySet())
        assertNull(plain.plan(ClassicPageEdit.Remove(0)))

        val occupied = ClassicPages(emptyMap(), listOf(widget, saved.rect.copy(page = 1)), emptySet())
        assertNull(occupied.plan(ClassicPageEdit.Remove(1)))
        assertNull(occupied.plan(ClassicPageEdit.Remove(2)))

        val blank = ClassicPages(emptyMap(), emptyList(), setOf(2))
        val remove = requireNotNull(blank.plan(ClassicPageEdit.Remove(2)))
        assertEquals(1, remove.pageCount)
        assertEquals(0, remove.follow(2))
    }

    @Test
    fun rearrangingAnEmptyGapToTheEndKeepsItAsAPage() {
        val plainGrid = grid.copy(keptPages = emptySet())
        val pages = ClassicPages(cells, listOf(widget), plainGrid.keptPages)
        val move = requireNotNull(pages.plan(ClassicPageEdit.Move(1, 2)))

        assertEquals(setOf(2), move.applyTo(plainGrid, cells).keptPages)
    }

    @Test
    fun movingAnEmptyPageToTheLegacyLastPageKeepsItAcrossNormalization() {
        val last = VerticalWidgets.PAGE
        val legacyCells = cells + ("legacy" to GridCell(0, 0, last))
        val legacyGrid = grid.copy(pinned = legacyCells.keys.toList(), keptPages = emptySet(), defaultPage = 1)
        val pages = ClassicPages(legacyCells, listOf(widget), legacyGrid.keptPages)
        val move = requireNotNull(pages.plan(ClassicPageEdit.Move(1, last)))
        val moved = move.applyTo(legacyGrid, legacyCells).normalized()

        assertEquals(last - 1, moved.cells["legacy"]?.page)
        assertEquals(last, moved.defaultPage)
        assertEquals(setOf(last), moved.keptPages)
        assertEquals(last + 1, ClassicPages(moved.cells, listOf(move.rect(widget)), moved.keptPages).count)
    }

    @Test
    fun aClassicWidgetCannotMoveOntoTheReservedVerticalPage() {
        val legacyCells = cells + ("last" to GridCell(0, 0, VerticalWidgets.PAGE))
        val pages = ClassicPages(legacyCells, listOf(widget), emptySet())

        assertFalse(pages.canMove(2, VerticalWidgets.PAGE))
        assertNull(pages.plan(ClassicPageEdit.Move(2, VerticalWidgets.PAGE)))
        assertNull(pages.plan(ClassicPageEdit.Add))
        // Restore rows that were not visible might still have saved Classic coordinates on that page.
        val remap = setup.remapClassicPages { VerticalWidgets.PAGE }
        assertEquals(saved, remap.actions[0].widget)
    }
}
