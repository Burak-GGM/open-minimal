package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openminimal.launcher.data.ReorderSolver.Area
import org.openminimal.launcher.data.ReorderSolver.Direction

class ReorderSolverTest {
    private val right = Direction(1, 0)
    private val left = Direction(-1, 0)
    private val down = Direction(0, 1)

    private fun solve(
        items: Map<String, Area>,
        x: Int,
        y: Int,
        direction: Direction = right,
        fixed: List<Area> = emptyList(),
        columns: Int = 4,
        rows: Int = 5,
        spanX: Int = 1,
        spanY: Int = 1,
    ) = ReorderSolver.solve(columns, rows, items, fixed, x, y, spanX, spanY, direction)

    @Test
    fun aFreeTargetMovesNothing() {
        val result = solve(mapOf("a" to Area(0, 0)), 2, 0)
        assertEquals(Area(2, 0), result?.cell)
        assertEquals(emptyMap<String, Area>(), result?.moves)
    }

    @Test
    fun itemsArePushedAwayFromTheFingerUpToTheFirstGap() {
        val items = mapOf("a" to Area(0, 0), "b" to Area(1, 0), "c" to Area(3, 0))
        // a and b are a chain; the gap at (2,0) absorbs the push and c never moves.
        assertEquals(mapOf("a" to Area(1, 0), "b" to Area(2, 0)), solve(items, 0, 0, right)?.moves)
    }

    @Test
    fun aPushThatLeavesThePageTriesTheOppositeWay() {
        val items = mapOf("b" to Area(2, 0), "c" to Area(3, 0))
        assertEquals(mapOf("b" to Area(1, 0)), solve(items, 2, 0, right)?.moves)
    }

    @Test
    fun aFullRowPushesAcrossInsteadOfWrappingToTheNextRow() {
        val row = (0 until 4).associate { "r$it" to Area(it, 0) }
        // Right and left both run off the page, so the item under the drop is pushed down its column.
        assertEquals(mapOf("r1" to Area(1, 1)), solve(row, 1, 0, right)?.moves)
    }

    @Test
    fun aPushTakesTheWholeTouchingColumnWithIt() {
        val items = mapOf("a" to Area(1, 0), "b" to Area(1, 1), "c" to Area(0, 0), "d" to Area(2, 0))
        // Pushing right takes d, which touches a's leading edge, along; b and c stay.
        assertEquals(mapOf("a" to Area(2, 0), "d" to Area(3, 0)), solve(items, 1, 0, right)?.moves)
        // Pushing down moves the column a, b as one.
        assertEquals(mapOf("a" to Area(1, 1), "b" to Area(1, 2)), solve(items, 1, 0, down)?.moves)
    }

    @Test
    fun widgetsAreNeverPushed() {
        val items = mapOf("b" to Area(1, 0), "c" to Area(2, 0))
        val widget = Area(3, 0, 1, 2)
        // Pushing right would push c into the widget, so the push goes left into the free cell instead.
        assertEquals(mapOf("b" to Area(0, 0)), solve(items, 1, 0, right, fixed = listOf(widget))?.moves)
    }

    @Test
    fun whenNoPushWorksAnItemJumpsToTheNearestFreeCell() {
        // 2 x 2: the held item came from (1,1), which is the only free cell.
        val items = mapOf("a" to Area(0, 0), "b" to Area(1, 0), "c" to Area(0, 1))
        assertEquals(mapOf("a" to Area(1, 1)), solve(items, 0, 0, right, columns = 2, rows = 2)?.moves)
    }

    @Test
    fun aFullPageHasNoSolution() {
        val full = (0 until 2).flatMap { y -> (0 until 2).map { x -> "i$x$y" to Area(x, y) } }.toMap()
        assertNull(solve(full, 0, 0, columns = 2, rows = 2))
    }

    @Test
    fun targetsOnWidgetsOrOffThePageHaveNoSolution() {
        assertNull(solve(emptyMap(), 1, 1, fixed = listOf(Area(0, 0, 2, 2))))
        assertNull(solve(emptyMap(), 4, 0))
        assertNull(solve(emptyMap(), 3, 0, spanX = 2))
    }

    @Test
    fun whenNothingCanMoveTheHeldItemTakesTheNearestFreeCell() {
        // A 2-wide item fills the top row; a widget sits under its left half, so it cannot move anywhere.
        val items = mapOf("wide" to Area(0, 0, 2, 1))
        val result = solve(items, 0, 0, fixed = listOf(Area(0, 1)), columns = 2, rows = 2)
        assertEquals(Area(1, 1), result?.cell)
        assertEquals(emptyMap<String, Area>(), result?.moves)
    }

    @Test
    fun aWideTargetPushesEveryItemUnderIt() {
        val items = mapOf("a" to Area(0, 1), "b" to Area(1, 1))
        assertEquals(
            mapOf("a" to Area(0, 2), "b" to Area(1, 2)),
            solve(items, 0, 1, down, spanX = 2)?.moves,
        )
    }

    @Test
    fun theResultDoesNotDependOnInputOrder() {
        val pairs = listOf("a" to Area(0, 0), "b" to Area(1, 0), "c" to Area(0, 1), "d" to Area(2, 1))
        val forward = solve(pairs.toMap(), 0, 0, left, columns = 3, rows = 2)
        val backward = solve(pairs.reversed().toMap(), 0, 0, left, columns = 3, rows = 2)
        assertEquals(forward, backward)
    }

    @Test
    fun pushDirectionLocksToAnAxisUnlessNearlyDiagonal() {
        assertEquals(Direction(1, 0), ReorderSolver.pushDirection(10f, 2f))
        assertEquals(Direction(-1, 0), ReorderSolver.pushDirection(-10f, -3f))
        assertEquals(Direction(0, 1), ReorderSolver.pushDirection(1f, 10f))
        assertEquals(Direction(1, -1), ReorderSolver.pushDirection(10f, -10f))
        assertEquals(Direction(1, 0), ReorderSolver.pushDirection(0f, 0f))
    }
}
