package org.openminimal.launcher.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.ui.components.LauncherHaptic

class HomeDragStateTest {
    private val first = AppEntry(key = "a/.Main", packageName = "a", label = "A")
    private val other = AppEntry(key = "b/.Main", packageName = "b", label = "B")
    private val commits = mutableListOf<GridCell?>()
    private val actions = mutableListOf<DragAction>()
    private val reflows = mutableListOf<Map<String, GridCell>>()
    private val folderActions = mutableListOf<FolderDropAction?>()

    private fun state(actionRemovesItem: Boolean = true) = HomeDragState(
        commit = { _, _, _, cell, _, folder, reflow -> commits += cell; folderActions += folder; reflows += reflow; true },
        commitAction = { _, _, action -> actions += action; actionRemovesItem },
    ).apply { look = DragLook(80f, 100f, 48f, 12f, true) }

    private fun HomeDragState.hold(item: AppEntry = first, origin: DragOrigin = DragOrigin.HOME) =
        begin(item, origin, finger = Offset(110f, 110f), center = Offset(100f, 100f))

    private val cell = DropHover(GridCell(1, 2, 0), Offset(300f, 400f))

    @Test
    fun aDropOnTheOutlinedCellCommitsAndSettlesOntoThePages() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        assertTrue(drag.finish(committed = true))
        assertEquals(listOf(GridCell(1, 2, 0)), commits)
        assertEquals(DragPhase.SETTLING, drag.phase)
        assertEquals(cell.center, drag.settleCenter)
        assertTrue(drag.settleOnPages)
        assertEquals(GridCell(1, 2, 0), drag.landedCell)
        drag.settled()
        assertEquals(DragPhase.IDLE, drag.phase)
        assertNull(drag.app)
    }

    @Test
    fun theIconsThatMadeRoomMoveWithTheDrop() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        drag.cellReflow = mapOf("b/.Main" to GridCell(2, 2, 0))
        assertTrue(drag.finish(committed = true))
        assertEquals(listOf(mapOf("b/.Main" to GridCell(2, 2, 0))), reflows)
    }

    @Test
    fun aDropOnAnIconsCentreMakesAFolderAndMovesNothing() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        drag.cellFolderAction = FolderDropAction.CreateFolder("b/.Main")
        drag.cellReflow = mapOf("b/.Main" to GridCell(2, 2, 0))
        assertTrue(drag.finish(committed = true))
        assertEquals(listOf<FolderDropAction?>(FolderDropAction.CreateFolder("b/.Main")), folderActions)
        assertEquals(listOf(emptyMap<String, GridCell>()), reflows)
        // A folder drop does not keep a reflow preview alive.
        assertNull(drag.landedCell)
    }

    @Test
    fun aNewDragForgetsTheLastReflow() {
        val drag = state()
        drag.hold()
        drag.cellReflow = mapOf("b/.Main" to GridCell(2, 2, 0))
        drag.cancel()
        drag.hold(other)
        assertNull(drag.cellReflow)
    }

    @Test
    fun aPointerCancelStillLandsWhereTheOutlineWas() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        assertTrue(drag.finish(committed = true, pointerCancelled = true))
        assertEquals(listOf(GridCell(1, 2, 0)), commits)
    }

    @Test
    fun aPointerCancelNeverTriggersRemoveOrUninstall() {
        val drag = state()
        drag.hold()
        drag.actionHover = DropHover(DragAction.REMOVE, Offset(10f, 10f))
        assertFalse(drag.finish(committed = true, pointerCancelled = true))
        assertTrue(actions.isEmpty())
        // It flies back to where it was picked up.
        assertEquals(Offset(100f, 100f), drag.settleCenter)
    }

    @Test
    fun cancelFliesBackWithoutCommitting() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        drag.cancel()
        assertTrue(commits.isEmpty())
        assertEquals(DragPhase.SETTLING, drag.phase)
        assertEquals(Offset(100f, 100f), drag.settleCenter)
        assertNull(drag.landedCell)
    }

    @Test
    fun removeTargetTakesPriorityOverTheCellAndVanishes() {
        val drag = state()
        drag.hold()
        drag.cellHover = cell
        drag.actionHover = DropHover(DragAction.REMOVE, Offset(10f, 10f))
        assertTrue(drag.finish(committed = true))
        assertEquals(listOf(DragAction.REMOVE), actions)
        assertTrue(commits.isEmpty())
        assertTrue(drag.settleVanish)
        assertEquals(Offset(10f, 10f), drag.settleCenter)
    }

    @Test
    fun uninstallLeavesTheIconInPlaceWhileTheSystemAsks() {
        val drag = state(actionRemovesItem = false)
        drag.hold()
        drag.actionHover = DropHover(DragAction.UNINSTALL, Offset(10f, 10f))
        assertFalse(drag.finish(committed = true))
        assertEquals(listOf(DragAction.UNINSTALL), actions)
        assertFalse(drag.settleVanish)
        assertEquals(Offset(100f, 100f), drag.settleCenter)
    }

    @Test
    fun aNewHoldDuringTheSettleIsNotRefused() {
        val drag = state()
        drag.hold()
        drag.finish(committed = true)
        assertEquals(DragPhase.SETTLING, drag.phase)
        drag.hold(other)
        assertEquals(DragPhase.DRAGGING, drag.phase)
        assertEquals(other, drag.app)
        // The old settle ending late must not end the new drag.
        drag.settled()
        assertEquals(DragPhase.DRAGGING, drag.phase)
    }

    @Test
    fun resetForgetsADragInAnyPhase() {
        val drag = state()
        drag.hold()
        drag.actionHover = DropHover(DragAction.REMOVE, Offset.Zero)
        drag.reset()
        assertEquals(DragPhase.IDLE, drag.phase)
        assertNull(drag.actionHover)
        drag.hold()
        drag.finish(committed = false)
        drag.reset()
        assertEquals(DragPhase.IDLE, drag.phase)
    }

    @Test
    fun aHoldWithoutTheGridLookDoesNotStart() {
        val drag = state().apply { look = null }
        drag.hold()
        assertEquals(DragPhase.IDLE, drag.phase)
    }

    @Test
    fun aDrawerIconWithNowhereToLandDisappearsAtOnce() {
        val drag = state()
        drag.hold(origin = DragOrigin.DRAWER)
        assertFalse(drag.finish(committed = true))
        assertEquals(DragPhase.IDLE, drag.phase)
    }
    @Test
    fun aFolderAppDroppedNowhereAfterItsFolderClosedFliesBackIntoTheFolderIcon() {
        val drag = state()
        drag.begin(first, DragOrigin.FOLDER, finger = Offset(110f, 110f), center = Offset(100f, 100f), originFolderId = "f1")
        val icon = FolderAnchor(Rect(500f, 600f, 556f, 656f), onPages = true)
        drag.markLeftFolderBounds(icon)
        assertTrue(drag.activeOnHome)
        assertFalse(drag.finish(committed = true))
        assertEquals(DragPhase.SETTLING, drag.phase)
        assertEquals(icon.bounds.center, drag.settleCenter)
        assertTrue(drag.settleAtIcon)
        assertTrue(drag.settleOnPages)
        assertEquals(FolderDropAction.AddToFolder("f1"), drag.settleIntoFolder)
        drag.settled()
        assertFalse(drag.settleAtIcon)
        assertNull(drag.folderReturn)
    }

    @Test
    fun aFolderAppDroppedInsideItsOpenFolderReordersAndSettlesOnTheCell() {
        val reorders = mutableListOf<Triple<String, String, Int>>()
        val drag = HomeDragState(
            commit = { _, _, _, _, _, _, _ -> true },
            commitFolderReorder = { folder, app, index -> reorders += Triple(folder, app, index); true },
        ).apply { look = DragLook(80f, 100f, 48f, 12f, true) }
        drag.begin(first, DragOrigin.FOLDER, finger = Offset(110f, 110f), center = Offset(100f, 100f), originFolderId = "f1")
        drag.folderReorderHover = DropHover(2, Offset(250f, 120f))
        assertTrue(drag.finish(committed = true))
        assertEquals(listOf(Triple("f1", first.key, 2)), reorders)
        assertEquals(Offset(250f, 120f), drag.settleCenter)
        assertFalse(drag.settleAtIcon)
    }

    @Test
    fun dropFinishEmitsConfirmFolderCreateAndInvalidDropHaptics() {
        val events = mutableListOf<LauncherHaptic>()
        val drag = state().apply { onHaptic = events::add }

        // Valid grid drop -> DROP_CONFIRM.
        drag.hold()
        drag.cellHover = cell
        assertTrue(drag.finish(committed = true))
        drag.settled()

        // Folder creation drop -> FOLDER_CREATE.
        drag.hold()
        drag.cellHover = cell
        drag.cellFolderAction = FolderDropAction.CreateFolder("b/.Main")
        assertTrue(drag.finish(committed = true))
        drag.settled()

        // Committed drop with no valid target -> INVALID_DROP.
        drag.hold()
        assertFalse(drag.finish(committed = true))
        drag.settled()

        // Abandoned drag (Back / pause) -> silent.
        drag.hold()
        drag.cancel()
        drag.settled()

        assertEquals(
            listOf(LauncherHaptic.DROP_CONFIRM, LauncherHaptic.FOLDER_CREATE, LauncherHaptic.INVALID_DROP),
            events,
        )
    }

    @Test
    fun lockedLayoutRefusesHomeAndFolderDragsWithInvalidDropHaptic() {
        val events = mutableListOf<LauncherHaptic>()
        var blockedCount = 0
        val drag = state().apply {
            locked = true
            onBlocked = { blockedCount++ }
            onHaptic = events::add
        }

        drag.hold(origin = DragOrigin.HOME)
        assertEquals(DragPhase.IDLE, drag.phase)

        drag.beginFolder(
            folder = HomeFolder("f1", "Apps", listOf(first.key, other.key)),
            apps = listOf(first, other),
            origin = DragOrigin.DOCK,
            finger = Offset(110f, 110f),
            center = Offset(100f, 100f),
        )
        assertEquals(DragPhase.IDLE, drag.phase)

        assertEquals(2, blockedCount)
        assertEquals(listOf(LauncherHaptic.INVALID_DROP, LauncherHaptic.INVALID_DROP), events)
    }

    @Test
    fun lockedLayoutRefusesVerticalFavoriteDragWithInvalidDropHaptic() {
        val events = mutableListOf<LauncherHaptic>()
        var blockedCount = 0
        val drag = VerticalFavoriteDrag().apply {
            locked = true
            onBlocked = { blockedCount++ }
            onHaptic = events::add
        }

        drag.start(
            key = first.key,
            order = listOf(first.key, other.key),
            appKeys = listOf(first.key),
            finger = Offset(50f, 50f),
            container = null,
        )

        assertFalse(drag.active)
        assertEquals(1, blockedCount)
        assertEquals(listOf(LauncherHaptic.INVALID_DROP), events)
    }
}

class DropTargetGeometryTest {
    private val remove = Rect(100f, 50f, 300f, 100f)
    private val uninstall = Rect(340f, 50f, 560f, 100f)

    @Test
    fun theStripAboveAPillCountsButNotBelowIt() {
        assertEquals(DragAction.REMOVE, DropTargetGeometry.targetAt(Offset(200f, 0f), remove, null, 20f)?.target)
        assertEquals(DragAction.REMOVE, DropTargetGeometry.targetAt(Offset(200f, 100f), remove, null, 20f)?.target)
        assertNull(DropTargetGeometry.targetAt(Offset(200f, 101f), remove, null, 20f))
        assertNull(DropTargetGeometry.targetAt(Offset(500f, 60f), remove, null, 20f))
    }

    @Test
    fun twoPillsSplitHalfwayBetweenThem() {
        assertEquals(DragAction.REMOVE, DropTargetGeometry.targetAt(Offset(319f, 60f), remove, uninstall, 20f)?.target)
        assertEquals(DragAction.UNINSTALL, DropTargetGeometry.targetAt(Offset(321f, 60f), remove, uninstall, 20f)?.target)
        assertEquals(uninstall.center, DropTargetGeometry.targetAt(Offset(570f, 60f), remove, uninstall, 20f)?.center)
        assertNull(DropTargetGeometry.targetAt(Offset(600f, 60f), remove, uninstall, 20f))
    }

    @Test
    fun noPillsNoTarget() {
        assertNull(DropTargetGeometry.targetAt(Offset(0f, 0f), null, null, 20f))
    }
}
