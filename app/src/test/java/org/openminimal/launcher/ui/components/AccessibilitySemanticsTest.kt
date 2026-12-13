package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.SpanBounds
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGridSpec

class AccessibilitySemanticsTest {
    @Test
    fun combineStateDescriptionsJoinsOnlyNonBlankParts() {
        assertNull(AccessibilitySemantics.combineStateDescriptions())
        assertNull(AccessibilitySemantics.combineStateDescriptions(null, "", "   "))
        assertEquals("Collapsed", AccessibilitySemantics.combineStateDescriptions("Collapsed", null))
        assertEquals(
            "Collapsed, 3 notifications",
            AccessibilitySemantics.combineStateDescriptions("Collapsed", "3 notifications"),
        )
        assertEquals(
            "Expanded, 1 notification",
            AccessibilitySemantics.combineStateDescriptions("  Expanded ", "", "1 notification"),
        )
    }

    @Test
    fun listMoveAvailabilityRespectsBoundsAndMissingItems() {
        assertEquals(ListMoveAvailability(false, false), AccessibilitySemantics.listMoveAvailability(-1, 3))
        assertEquals(ListMoveAvailability(false, false), AccessibilitySemantics.listMoveAvailability(0, 0))
        assertEquals(ListMoveAvailability(false, false), AccessibilitySemantics.listMoveAvailability(0, 1))
        assertEquals(ListMoveAvailability(false, true), AccessibilitySemantics.listMoveAvailability(0, 3))
        assertEquals(ListMoveAvailability(true, true), AccessibilitySemantics.listMoveAvailability(1, 3))
        assertEquals(ListMoveAvailability(true, false), AccessibilitySemantics.listMoveAvailability(2, 3))
        assertEquals(ListMoveAvailability(false, false), AccessibilitySemantics.listMoveAvailability(3, 3))
    }

    @Test
    fun gridStepAvailabilityHandlesEdgesAndRtlDirection() {
        val topStart = GridCell(x = 0, y = 0, page = 0)
        val ltr = AccessibilitySemantics.gridStepAvailability(topStart, columns = 4, rows = 5, rtl = false, blocked = emptyList())
        assertEquals(GridStepAvailability(canLeft = false, canRight = true, canUp = false, canDown = true), ltr)

        // In RTL, column 0 is on the visual right edge, so moving left goes to x = 1.
        val rtl = AccessibilitySemantics.gridStepAvailability(topStart, columns = 4, rows = 5, rtl = true, blocked = emptyList())
        assertEquals(GridStepAvailability(canLeft = true, canRight = false, canUp = false, canDown = true), rtl)

        val bottomEnd = GridCell(x = 3, y = 4, page = 0)
        assertEquals(
            GridStepAvailability(canLeft = true, canRight = false, canUp = true, canDown = false),
            AccessibilitySemantics.gridStepAvailability(bottomEnd, columns = 4, rows = 5, rtl = false, blocked = emptyList()),
        )
    }

    @Test
    fun gridStepAvailabilitySkipsWidgetsUnlessWholeDirectionIsBlocked() {
        val center = GridCell(x = 1, y = 1, page = 0)
        val blocked = listOf(
            // Blocks x=0 on row 1 completely -> no cell to the left.
            CellRect(page = 0, x = 0, y = 1, spanX = 1, spanY = 1),
            // Blocks x=2 on row 1, leaving x=3 free -> step right can jump over it.
            CellRect(page = 0, x = 2, y = 1, spanX = 1, spanY = 1),
            // Widget on another page must not block page 0.
            CellRect(page = 1, x = 1, y = 0, spanX = 1, spanY = 1),
        )
        val result = AccessibilitySemantics.gridStepAvailability(center, columns = 4, rows = 3, rtl = false, blocked = blocked)
        assertFalse(result.canLeft)
        assertTrue(result.canRight)
        assertTrue(result.canUp)
        assertTrue(result.canDown)
    }

    @Test
    fun widgetActionAvailabilityRespectsSpanBoundsGridEdgesAndRtl() {
        val grid = WidgetGridSpec(columns = 4, cellWidthDp = 80f, cellHeightDp = 90f, spacingDp = 8f, rows = 5)

        val fixedAtStart = AccessibilitySemantics.widgetActionAvailability(
            rect = CellRect(page = 0, x = 0, y = 0, spanX = 2, spanY = 2),
            bounds = SpanBounds.fixed(2, 2),
            grid = grid,
            rtl = false,
        )
        assertFalse(fixedAtStart.canWider)
        assertFalse(fixedAtStart.canNarrower)
        assertFalse(fixedAtStart.canTaller)
        assertFalse(fixedAtStart.canShorter)
        assertFalse(fixedAtStart.canMoveLeft)
        assertTrue(fixedAtStart.canMoveRight)
        assertFalse(fixedAtStart.canMoveUp)
        assertTrue(fixedAtStart.canMoveDown)

        // Same rect at x = 0 in RTL sits on the visual right edge.
        val rtlAtStart = AccessibilitySemantics.widgetActionAvailability(
            rect = CellRect(page = 0, x = 0, y = 3, spanX = 2, spanY = 2),
            bounds = SpanBounds(minX = 1, minY = 1, maxX = 4, maxY = 4),
            grid = grid,
            rtl = true,
        )
        assertTrue(rtlAtStart.canWider)
        assertTrue(rtlAtStart.canNarrower)
        assertTrue(rtlAtStart.canTaller)
        assertTrue(rtlAtStart.canShorter)
        assertTrue(rtlAtStart.canMoveLeft)
        assertFalse(rtlAtStart.canMoveRight)
        assertTrue(rtlAtStart.canMoveUp)
        assertFalse(rtlAtStart.canMoveDown)

        // Full-width widget cannot grow wider or move horizontally.
        val fullWidth = AccessibilitySemantics.widgetActionAvailability(
            rect = CellRect(page = 0, x = 0, y = 1, spanX = 4, spanY = 1),
            bounds = SpanBounds(minX = 2, minY = 1, maxX = 6, maxY = 3),
            grid = grid,
            rtl = false,
        )
        assertFalse(fullWidth.canWider)
        assertTrue(fullWidth.canNarrower)
        assertTrue(fullWidth.canTaller)
        assertFalse(fullWidth.canShorter)
        assertFalse(fullWidth.canMoveLeft)
        assertFalse(fullWidth.canMoveRight)
        assertTrue(fullWidth.canMoveUp)
        assertTrue(fullWidth.canMoveDown)
    }

    @Test
    fun verticalWidgetResizeAvailabilityClampsAtMinAndMaxSpan() {
        val atMin = AccessibilitySemantics.verticalWidgetResizeAvailability(1)
        assertTrue(atMin.canTaller)
        assertFalse(atMin.canShorter)

        val atMax = AccessibilitySemantics.verticalWidgetResizeAvailability(VerticalWidgets.MAX_UNITS)
        assertFalse(atMax.canTaller)
        assertTrue(atMax.canShorter)

        val mid = AccessibilitySemantics.verticalWidgetResizeAvailability(2)
        assertTrue(mid.canTaller)
        assertTrue(mid.canShorter)
    }
}
