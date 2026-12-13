package org.openminimal.launcher.ui.home

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class VerticalRemoveTargetTest {
    @Test
    fun twoPaneMovesThePillOverTheFavoritesList() {
        // Phone landscape: the overlay spans 0..772 px, the favorites list pane sits at 341..756.
        val list = Rect(341f, 40f, 756f, 400f)
        val shift = removeTargetShift(list, overlayLeft = 0f, overlayWidth = 772f)
        assertEquals(list.center.x, 772f / 2f + shift, 0.001f)
    }

    @Test
    fun overlayOffsetInRootIsAccountedFor() {
        // The overlay starts after a 48 px inset; the list is centred in the overlay, so the pill stays put.
        val list = Rect(148f, 0f, 548f, 300f)
        assertEquals(0f, removeTargetShift(list, overlayLeft = 48f, overlayWidth = 600f), 0.001f)
    }

    @Test
    fun withoutAListThePillStaysCentred() {
        assertEquals(0f, removeTargetShift(null, overlayLeft = 0f, overlayWidth = 772f), 0f)
        assertEquals(0f, removeTargetShift(Rect.Zero, overlayLeft = 0f, overlayWidth = 772f), 0f)
    }
}
