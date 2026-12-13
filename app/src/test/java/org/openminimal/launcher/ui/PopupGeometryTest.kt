package org.openminimal.launcher.ui.components

import androidx.compose.ui.unit.IntOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupGeometryTest {
    // A 1000 x 2000 window, a 600 x 400 popup, 20 px margin.
    private fun place(left: Int, top: Int, right: Int, bottom: Int) =
        PopupGeometry.place(left, top, right, bottom, 1000, 2000, 600, 400, 20)

    @Test
    fun opensBelowTheIconCentredOnItWhenThereIsRoom() {
        val (offset, placement) = place(400, 300, 600, 500)
        assertTrue(placement.below)
        assertEquals(IntOffset(200, 500), offset)
        assertEquals(300, placement.caretX)
    }

    @Test
    fun opensAboveWhenTheIconIsNearTheBottom() {
        val (offset, placement) = place(400, 1700, 600, 1900)
        assertFalse(placement.below)
        assertEquals(1300, offset.y)
    }

    @Test
    fun staysInsideTheScreenMarginAndPointsTheCaretAtTheIcon() {
        val (right, rightPlacement) = place(880, 300, 1000, 500)
        assertEquals(1000 - 600 - 20, right.x)
        assertEquals(940 - 380, rightPlacement.caretX)
        val (left, _) = place(0, 300, 100, 500)
        assertEquals(20, left.x)
    }

    // Launcher3 alignment: the arrow 52 px in from the card edge points at the icon centre.
    private fun placeArrow(left: Int, top: Int, right: Int, bottom: Int, rtl: Boolean = false) =
        PopupGeometry.place(left, top, right, bottom, 1000, 2000, 432, 400, 20, arrowOffset = 52, rtl = rtl)

    @Test
    fun opensAboveTheIconWhenThereIsRoom() {
        val (offset, placement) = placeArrow(400, 1000, 500, 1100)
        assertFalse(placement.below)
        assertEquals(600, offset.y)
    }

    @Test
    fun startAlignsSoTheArrowSitsOverTheIcon() {
        val (offset, placement) = placeArrow(400, 1000, 500, 1100)
        assertEquals(450 - 52, offset.x)
        assertEquals(52, placement.caretX)
    }

    @Test
    fun endAlignsWhenTheStartAlignedCardWouldLeaveTheScreen() {
        val (offset, placement) = placeArrow(800, 1000, 900, 1100)
        assertEquals(850 + 52 - 432, offset.x)
        assertEquals(432 - 52, placement.caretX)
    }

    @Test
    fun rtlPrefersEndAlignment() {
        val (offset, _) = placeArrow(400, 1000, 500, 1100, rtl = true)
        assertEquals(450 + 52 - 432, offset.x)
    }

    @Test
    fun withRoomOnNeitherSideItOpensWhereThereIsMore() {
        val tall = PopupGeometry.place(400, 900, 500, 1000, 1000, 2000, 432, 1500, 20, arrowOffset = 52)
        assertTrue(tall.second.below)
        // Clamped vertically inside the window margins so the popup never overflows off screen.
        assertTrue(tall.first.y >= 20)
        assertTrue(tall.first.y + 1500 <= 2000 - 20)
    }

    @Test
    fun shortLandscapeWindowKeepsPopupInsideVerticalMargins() {
        // Landscape phone window (2200 x 900 px) with a 700 px tall popup anchored in the middle.
        val (offset, _) = PopupGeometry.place(
            anchorLeft = 1000,
            anchorTop = 400,
            anchorRight = 1120,
            anchorBottom = 520,
            windowWidth = 2200,
            windowHeight = 900,
            popupWidth = 432,
            popupHeight = 700,
            margin = 20,
            arrowOffset = 52,
        )
        assertTrue("top ${offset.y} >= 20", offset.y >= 20)
        assertTrue("bottom ${offset.y + 700} <= 880", offset.y + 700 <= 880)
    }

    @Test
    fun popupWidensOnlyForLargeFontScales() {
        assertEquals(216f, popupWidthFor(1f).value, 0.001f)
        assertEquals(216f, popupWidthFor(1.15f).value, 0.001f)
        assertEquals(260f, popupWidthFor(1.3f).value, 0.001f)
        assertEquals(260f, popupWidthFor(2f).value, 0.001f)
    }
}
