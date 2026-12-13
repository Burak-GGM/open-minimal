package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.ReorderSolver.Direction
import org.openminimal.launcher.ui.home.HomeGeometry
import org.openminimal.launcher.widget.CellRect

class MakeRoomTest {
    // 3 columns x 2 rows.
    private fun room(
        layout: Map<String, GridCell>,
        target: GridCell,
        held: String? = null,
        blocked: List<CellRect> = emptyList(),
        direction: Direction = Direction(1, 0),
    ) = ClassicPlacement.makeRoom(layout, held, target, 3, 2, blocked, direction)

    @Test
    fun aFreeTargetNeedsNoMoves() {
        assertEquals(RoomPlan(GridCell(1, 0), emptyMap()), room(mapOf("a" to GridCell(0, 0)), GridCell(1, 0)))
    }

    @Test
    fun iconsArePushedAlongTheRowAwayFromTheFinger() {
        val layout = mapOf("a" to GridCell(0, 0), "b" to GridCell(1, 0))
        assertEquals(mapOf("a" to GridCell(1, 0), "b" to GridCell(2, 0)), room(layout, GridCell(0, 0))?.moves)
    }

    @Test
    fun aFullRowPushesDownItsColumnInsteadOfWrapping() {
        val layout = mapOf("a" to GridCell(0, 0), "b" to GridCell(1, 0), "c" to GridCell(2, 0))
        assertEquals(mapOf("a" to GridCell(0, 1)), room(layout, GridCell(0, 0))?.moves)
    }

    @Test
    fun theHeldIconsOwnCellIsFree() {
        val layout = mapOf("a" to GridCell(0, 0), "b" to GridCell(1, 0), "held" to GridCell(2, 0))
        assertEquals(
            mapOf("a" to GridCell(1, 0), "b" to GridCell(2, 0)),
            room(layout, GridCell(0, 0), held = "held")?.moves,
        )
    }

    @Test
    fun iconsOnOtherPagesNeverMoveOrBlock() {
        val layout = mapOf("a" to GridCell(0, 0, page = 1), "b" to GridCell(1, 0), "c" to GridCell(1, 0, page = 1))
        assertEquals(
            RoomPlan(GridCell(0, 0, page = 1), mapOf("a" to GridCell(0, 1, page = 1))),
            room(layout, GridCell(0, 0, page = 1), direction = Direction(0, 1)),
        )
    }

    @Test
    fun widgetsStayPut() {
        val layout = mapOf("a" to GridCell(0, 0), "b" to GridCell(1, 0))
        // A widget fills column 2, so pushing right fails and the row is pushed down instead.
        val widget = CellRect(2, 0, 1, 2, 0)
        val plan = room(layout, GridCell(0, 0), blocked = listOf(widget))
        assertEquals(mapOf("a" to GridCell(0, 1)), plan?.moves)
    }

    @Test
    fun aFullPageRefusesAndOtherPagesDoNotCount() {
        val full = (0 until 2).flatMap { y -> (0 until 3).map { x -> "i$x$y" to GridCell(x, y) } }.toMap() +
            ("other" to GridCell(0, 0, page = 1))
        assertNull(room(full, GridCell(1, 1)))
        assertNull(room(emptyMap(), GridCell(1, 0), blocked = listOf(CellRect(1, 0, 1, 1, 0))))
    }

    @Test
    fun aWholeIconIsAFolderTargetEvenWithATightReorderRadius() {
        // 100 px icon, 10 px reorder radius: Launcher3's halfway radius would be 28 px, the floor keeps 47 px.
        assertEquals(47f, HomeGeometry.folderCreationRadius(10f, 100f), 0.001f)
    }

    @Test
    fun reorderRadiusIsTheCircleInsideTheCellAroundTheIcon() {
        // 100 x 120 cell at (0, 0) with 10 px gaps; the icon centre sits 50 px in and 40 px down.
        val radius = HomeGeometry.reorderRadius(50f, 40f, 0f, 0f, 100f, 120f, 10f)
        assertEquals(45f, radius, 0.001f)
    }

    @Test
    fun folderRadiusLiesBetweenTheIconAndTheReorderRadius() {
        val folder = HomeGeometry.folderCreationRadius(45f, 60f)
        // (45 + 0.92 * 30) / 2
        assertEquals(36.3f, folder, 0.001f)
        assertTrue(folder < 45f && folder > 0.92f * 30f)
    }
}
