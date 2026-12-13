package org.openminimal.launcher.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.VerticalTextAlignment

class FolderPopupPlacementTest {
    private val row = Rect(0f, 400f, 1000f, 500f)

    private fun place(
        anchor: Rect = row,
        height: Int = 300,
        alignment: VerticalTextAlignment = VerticalTextAlignment.START,
        rtl: Boolean = false,
    ) = FolderPopupPlacement.topLeft(
        anchor, cardWidth = 600, cardHeight = height, containerWidth = 1000, containerHeight = 2000,
        margin = 20f, gap = 10f, inset = 50f, alignment = alignment, rtl = rtl,
    )

    @Test
    fun cardOpensBelowItsRowWhenItFits() {
        assertEquals(IntOffset(50, 510), place())
    }

    @Test
    fun cardFlipsAboveARowNearTheBottom() {
        assertEquals(IntOffset(50, 1490), place(Rect(0f, 1800f, 1000f, 1900f), height = 300))
    }

    @Test
    fun tallCardTakesTheRoomierSideAndStaysOnScreen() {
        // 1800 tall: neither side fits; more room below a row near the top, clamped to the bottom margin.
        assertEquals(180, place(Rect(0f, 100f, 1000f, 200f), height = 1800).y)
        assertEquals(20, place(Rect(0f, 1700f, 1000f, 1800f), height = 1800).y)
    }

    @Test
    fun horizontalAlignmentFollowsTheNamesAndMirrorsInRtl() {
        assertEquals(50, place().x)
        assertEquals(350, place(rtl = true).x)
        assertEquals(350, place(alignment = VerticalTextAlignment.END).x)
        assertEquals(50, place(alignment = VerticalTextAlignment.END, rtl = true).x)
        assertEquals(200, place(alignment = VerticalTextAlignment.CENTER).x)
        // A narrow row near the edge still keeps the card inside the margins.
        assertEquals(380, place(Rect(600f, 400f, 1000f, 500f), alignment = VerticalTextAlignment.CENTER).x)
    }

    @Test
    fun widthIsTheRowLessItsInsetCappedAndInsideMargins() {
        assertEquals(340, FolderPopupPlacement.width(anchorWidth = 1000f, containerWidth = 1000, inset = 50f, maxWidth = 340f, margin = 20f))
        assertEquals(250, FolderPopupPlacement.width(anchorWidth = 300f, containerWidth = 1000, inset = 50f, maxWidth = 340f, margin = 20f))
        assertEquals(160, FolderPopupPlacement.width(anchorWidth = 1000f, containerWidth = 200, inset = 50f, maxWidth = 340f, margin = 20f))
    }
}

class VerticalFolderAppDragTest {
    private class Box(private val bounds: Rect) : LayoutCoordinates {
        override val size = IntSize(bounds.width.toInt(), bounds.height.toInt())
        override val providedAlignmentLines: Set<AlignmentLine> = emptySet()
        override val parentLayoutCoordinates: LayoutCoordinates? = null
        override val parentCoordinates: LayoutCoordinates? = null
        override val isAttached = true
        override fun windowToLocal(relativeToWindow: Offset) = relativeToWindow - bounds.topLeft
        override fun localToWindow(relativeToLocal: Offset) = relativeToLocal + bounds.topLeft
        override fun localToRoot(relativeToLocal: Offset) = relativeToLocal + bounds.topLeft
        override fun localPositionOf(sourceCoordinates: LayoutCoordinates, relativeToSource: Offset) =
            sourceCoordinates.localToRoot(relativeToSource) - bounds.topLeft
        override fun localBoundingBoxOf(sourceCoordinates: LayoutCoordinates, clipBounds: Boolean) =
            Rect(localPositionOf(sourceCoordinates, Offset.Zero), sourceCoordinates.size.let { androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) })
        override fun get(alignmentLine: AlignmentLine) = AlignmentLine.Unspecified
    }

    private val folder = "folder:f1"
    private val apps = listOf("a/.A", "b/.B", "c/.C")
    private val order = listOf("top/.T", folder, "end/.E")

    /** Favorites in a 1000 px wide strip, 100 px per row; the folder's apps listed inline below its header. */
    private fun drag(inline: Boolean) = VerticalFavoriteDrag().apply {
        viewport = Box(Rect(0f, 0f, 1000f, 2000f))
        removeSlack = 24f
        groupingLane = 96f
        rows["top/.T"] = Box(Rect(0f, 0f, 1000f, 100f))
        rows[folder] = Box(Rect(0f, 100f, 1000f, if (inline) 500f else 200f))
        rows["end/.E"] = Box(Rect(0f, if (inline) 500f else 200f, 1000f, if (inline) 600f else 300f))
        groupHeaderHeights[folder] = 100
        apps.forEachIndexed { index, app ->
            val top = if (inline) 200f + index * 100f else 1000f + index * 100f
            childRows[app] = Box(Rect(40f, top, 1000f, top + 100f))
        }
        if (!inline) popupBounds = Rect(40f, 950f, 1000f, 1300f)
    }

    private fun VerticalFavoriteDrag.hold(finger: Offset) =
        start(apps[0], order, listOf(apps[0]), finger, container = null, folder = folder, folderApps = apps)

    @Test
    fun inlineFolderAppReordersWhileOverItsFolder() {
        val drag = drag(inline = true)
        drag.hold(Offset(500f, 250f))
        drag.move(apps[0], Offset(500f, 470f))
        assertEquals(FavoriteDrop.Reorder(apps[2]), drag.destination)
        assertEquals(-100f, drag.childShift(apps[1]))
        assertEquals(-100f, drag.childShift(apps[2]))
        assertEquals(0f, drag.shift(2))
        // Below the folder it leaves it, before the next favorite.
        drag.move(apps[0], Offset(500f, 515f))
        assertEquals(FavoriteDrop.MoveOut("end/.E", after = false), drag.destination)
        assertEquals(0f, drag.childShift(apps[1]))
    }

    @Test
    fun popupFolderAppReordersOnTheCardAndLeavesItForGood() {
        val drag = drag(inline = false)
        drag.hold(Offset(500f, 1050f))
        assertTrue(drag.overPopup)
        drag.move(apps[0], Offset(500f, 1160f))
        assertEquals(FavoriteDrop.Reorder(apps[1]), drag.destination)
        assertEquals(0f, drag.edgeScroll(56f, 10f))

        drag.move(apps[0], Offset(500f, 50f))
        assertTrue(drag.leftPopup)
        assertFalse(drag.overPopup)
        assertEquals(FavoriteDrop.MoveOut("top/.T", after = false), drag.destination)
        // Back over the faded card, the favorites underneath decide.
        drag.move(apps[0], Offset(500f, 1160f))
        assertEquals(FavoriteDrop.MoveOut("end/.E", after = true), drag.destination)

        assertEquals(FavoriteDrop.MoveOut("end/.E", after = true), drag.finish(apps[0], commit = true))
        assertFalse(drag.leftPopup)
    }

    @Test
    fun popupFolderAppStaysPutOverItsOwnRow() {
        val drag = drag(inline = false)
        drag.hold(Offset(500f, 1050f))
        drag.move(apps[0], Offset(500f, 150f))
        assertNull(drag.destination)
    }
}
