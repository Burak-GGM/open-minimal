package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect

/** Placement across horizontal home pages: flow, legacy migration, page moves, trailing page trimming. */
class HomePagesTest {
    private val none = emptyList<CellRect>()
    private fun cell(x: Int, y: Int, page: Int = 0) = GridCell(x, y, page)
    private fun keys(count: Int) = (1..count).map { "k$it" }

    // region flow and migration

    @Test
    fun unpositionedIconsFillPageAfterPageInPinnedOrder() {
        // 4 columns x 2 rows = 8 cells per page.
        val resolved = ClassicPlacement.resolve(4, keys(10), emptyMap(), none, rows = 2)
        assertEquals(cell(0, 0, 0), resolved["k1"])
        assertEquals(cell(3, 1, 0), resolved["k8"])
        assertEquals(cell(0, 0, 1), resolved["k9"])
        assertEquals(cell(1, 0, 1), resolved["k10"])
        assertEquals(2, ClassicPlacement.pageCount(resolved, none))
    }

    @Test
    fun legacyTallPageWrapsOntoConsecutivePagesInTheSameReadingOrder() {
        // Before pages the grid scrolled: rows 0..6 on one page. With 5 rows per page they spill deterministically.
        val legacy = mapOf("a" to cell(0, 0), "b" to cell(2, 4), "c" to cell(1, 5), "d" to cell(3, 7), "e" to cell(0, 12))
        val resolved = ClassicPlacement.resolve(4, legacy.keys.toList(), legacy, none, rows = 5)
        assertEquals(cell(0, 0, 0), resolved["a"])
        assertEquals(cell(2, 4, 0), resolved["b"])
        assertEquals(cell(1, 0, 1), resolved["c"])
        assertEquals(cell(3, 2, 1), resolved["d"])
        assertEquals(cell(0, 2, 2), resolved["e"])
        // Reading order is unchanged by the wrap.
        assertEquals(listOf("a", "b", "c", "d", "e"), ClassicPlacement.visualOrder(legacy.keys.reversed(), resolved))
    }

    @Test
    fun resolveIsDeterministicAndNeverStacksIcons() {
        val stored = mapOf("a" to cell(0, 9), "b" to cell(0, 9), "c" to cell(5, 1))
        val first = ClassicPlacement.resolve(4, listOf("a", "b", "c", "d"), stored, none, rows = 5)
        assertEquals(first, ClassicPlacement.resolve(4, listOf("a", "b", "c", "d"), stored, none, rows = 5))
        assertEquals(4, first.values.toSet().size)
    }

    @Test
    fun loweringTheRowCountMovesOverflowToTheNextPage() {
        val stored = mapOf("a" to cell(0, 4), "b" to cell(1, 3))
        val rows5 = ClassicPlacement.resolve(4, listOf("a", "b"), stored, none, rows = 5)
        assertEquals(cell(0, 4, 0), rows5["a"])
        val rows3 = ClassicPlacement.resolve(4, listOf("a", "b"), stored, none, rows = 3)
        assertEquals(cell(0, 1, 1), rows3["a"])
        assertEquals(cell(1, 0, 1), rows3["b"])
    }

    @Test
    fun widgetsOnlyBlockTheirOwnPage() {
        val widget = listOf(CellRect(0, 0, 4, 1, page = 1))
        val stored = mapOf("a" to cell(0, 0, 0), "b" to cell(0, 0, 1))
        val resolved = ClassicPlacement.resolve(4, listOf("a", "b"), stored, widget, rows = 5)
        assertEquals(cell(0, 0, 0), resolved["a"])
        assertEquals(cell(0, 1, 1), resolved["b"]) // pushed below the widget, still on page 1
        assertTrue(ClassicPlacement.isBlocked(widget, cell(2, 0, 1)))
        assertFalse(ClassicPlacement.isBlocked(widget, cell(2, 0, 0)))
    }

    // endregion

    // region page count

    @Test
    fun pageCountFollowsTheLastPageWithContentAndNeverDropsBelowOne() {
        assertEquals(1, ClassicPlacement.pageCount(emptyMap(), none))
        assertEquals(3, ClassicPlacement.pageCount(mapOf("a" to cell(0, 0, 2)), none))
        assertEquals(4, ClassicPlacement.pageCount(mapOf("a" to cell(0, 0, 1)), listOf(CellRect(0, 0, 1, 1, page = 3))))
    }

    @Test
    fun emptyingTheLastPageRemovesItButEmptyMiddlePagesStay() {
        val withThree = mapOf("a" to cell(0, 0, 0), "b" to cell(0, 0, 2))
        assertEquals(3, ClassicPlacement.pageCount(withThree, none))
        // b leaves page 2: the trailing page is gone, nothing else changes.
        assertEquals(1, ClassicPlacement.pageCount(withThree, none, ignoring = "b"))
        // c on page 2 and nothing on page 1: page 1 stays as an empty page between the two.
        assertEquals(3, ClassicPlacement.pageCount(mapOf("a" to cell(0, 0), "c" to cell(1, 1, 2)), none))
    }

    // endregion

    // region drop, place and page moves

    @Test
    fun dropOnAnotherPageMovesTheIcon() {
        val stored = mapOf("a" to cell(0, 0, 0), "b" to cell(2, 2, 1))
        val moved = ClassicPlacement.drop(4, listOf("a", "b"), stored, none, "a", cell(1, 1, 1), 5)!!
        assertEquals(cell(1, 1, 1), moved["a"])
        assertEquals(cell(2, 2, 1), moved["b"])
    }

    @Test
    fun dropOntoAnIconOnAnotherPageSwapsAcrossPages() {
        val stored = mapOf("a" to cell(0, 0, 0), "b" to cell(2, 2, 1))
        val moved = ClassicPlacement.drop(4, listOf("a", "b"), stored, none, "a", cell(2, 2, 1), 5)!!
        assertEquals(cell(2, 2, 1), moved["a"])
        assertEquals(cell(0, 0, 0), moved["b"])
    }

    @Test
    fun dropOnANewPageBeyondTheLastCreatesIt() {
        val stored = mapOf("a" to cell(0, 0, 0), "b" to cell(1, 0, 0))
        val moved = ClassicPlacement.drop(4, listOf("a", "b"), stored, none, "a", cell(2, 3, 1), 5)!!
        assertEquals(2, ClassicPlacement.pageCount(moved, none))
        assertEquals(1, ClassicPlacement.pageCount(moved, none, ignoring = "a"))
    }

    @Test
    fun dropRejectsPagesPastTheLimitAndRowsPastThePage() {
        val stored = mapOf("a" to cell(0, 0))
        assertNull(ClassicPlacement.drop(4, listOf("a"), stored, none, "a", cell(0, 0, ClassicPlacement.MAX_PAGE + 1), 5))
        assertNull(ClassicPlacement.drop(4, listOf("a"), stored, none, "a", cell(0, 5, 0), 5))
        assertNotNull(ClassicPlacement.drop(4, listOf("a"), stored, none, "a", cell(0, 4, ClassicPlacement.MAX_PAGE), 5))
    }

    @Test
    fun placeTakesOnlyAVacantCellForAnAppThatIsNotPinned() {
        val stored = mapOf("a" to cell(0, 0, 0))
        val placed = ClassicPlacement.place(4, listOf("a"), stored, none, "new", cell(1, 0, 0), 5)!!
        assertEquals(cell(1, 0, 0), placed["new"])
        assertEquals(cell(0, 0, 0), placed["a"])
        assertNull(ClassicPlacement.place(4, listOf("a"), stored, none, "new", cell(0, 0, 0), 5))
        assertNull(ClassicPlacement.place(4, listOf("a"), stored, listOf(CellRect(1, 0, 1, 1)), "new", cell(1, 0, 0), 5))
    }

    @Test
    fun movePageKeepsTheCellWhenFreeAndOtherwiseTakesTheFirstFreeOne() {
        val stored = mapOf("a" to cell(2, 1, 0), "b" to cell(2, 1, 1), "c" to cell(0, 0, 1))
        val next = ClassicPlacement.movePage(4, 5, listOf("a", "b", "c"), stored, none, "a", 1)!!
        assertEquals(cell(1, 0, 1), next["a"]) // (2,1) is taken on page 1 -> first free cell
        val free = ClassicPlacement.movePage(4, 5, listOf("a", "c"), mapOf("a" to cell(3, 3, 0), "c" to cell(0, 0, 1)), none, "a", 1)!!
        assertEquals(cell(3, 3, 1), free["a"])
    }

    @Test
    fun movePageHonoursTheFirstPageTheLastPageAndAnEmptyTrailingPage() {
        val stored = mapOf("a" to cell(0, 0, 0), "b" to cell(0, 0, 1))
        val pinned = listOf("a", "b")
        assertNull(ClassicPlacement.movePage(4, 5, pinned, stored, none, "a", -1))
        // b is alone on the last page, so it may not open another one.
        assertNull(ClassicPlacement.movePage(4, 5, pinned, stored, none, "b", 1))
        // With company on its page it may.
        val withC = ClassicPlacement.movePage(4, 5, pinned + "c", stored + ("c" to cell(1, 0, 1)), none, "b", 1)!!
        assertEquals(cell(0, 0, 2), withC["b"])
        assertEquals(3, ClassicPlacement.pageCount(withC, none))
    }

    @Test
    fun movePageReturnsNullWhenTheTargetPageIsFull() {
        val pinned = listOf("a") + (0 until 6).map { "f$it" }
        val stored = mapOf("a" to cell(0, 0, 0)) + (0 until 6).associate { "f$it" to cell(it % 3, it / 3, 1) }
        assertNull(ClassicPlacement.movePage(3, 2, pinned, stored, none, "a", 1))
    }

    @Test
    fun shiftCrossesPageBoundariesInReadingOrder() {
        val stored = mapOf("a" to cell(3, 1, 0), "b" to cell(0, 0, 1))
        val forward = ClassicPlacement.shift(4, listOf("a", "b"), stored, none, "a", 1, 2)!!
        assertEquals(cell(0, 0, 1), forward["a"]) // swaps with b, which is first on page 1
        assertEquals(cell(3, 1, 0), forward["b"])
        val back = ClassicPlacement.shift(4, listOf("a"), mapOf("a" to cell(0, 0, 1)), none, "a", -1, 2)
        assertEquals(cell(3, 1, 0), back!!["a"])
        // Past the last existing page there is nowhere to go.
        assertNull(ClassicPlacement.shift(4, listOf("a"), mapOf("a" to cell(3, 1, 0)), none, "a", 1, 2))
    }

    @Test
    fun stepNeverLeavesItsPage() {
        val stored = mapOf("a" to cell(3, 0, 1))
        assertNull(ClassicPlacement.step(4, listOf("a"), stored, none, "a", 1, 0, 5))
        assertEquals(cell(2, 0, 1), ClassicPlacement.step(4, listOf("a"), stored, none, "a", -1, 0, 5)!!["a"])
    }

    // endregion

    // region codec

    @Test
    fun codecKeepsThePageAndStillReadsTheFormatFromBeforePages() {
        val cells = mapOf("pkg/.A" to cell(0, 0, 0), "pkg.two/Main\$Inner" to cell(5, 12, 3))
        assertEquals(cells, ClassicPlacement.decode(ClassicPlacement.encode(cells)))
        val legacy = ClassicPlacement.decode("1:2:old/.Key\n0:7:other.pkg/.Act")
        assertEquals(mapOf("old/.Key" to cell(1, 2, 0), "other.pkg/.Act" to cell(0, 7, 0)), legacy)
    }

    @Test
    fun codecDropsCorruptPages() {
        val decoded = ClassicPlacement.decode("p-1:0:0:neg\npx:0:0:bad\np99:0:0:far\np2:1:1:ok\np3:1\np:0:0:none")
        assertEquals(mapOf("ok" to cell(1, 1, 2)), decoded)
    }

    // endregion
}
