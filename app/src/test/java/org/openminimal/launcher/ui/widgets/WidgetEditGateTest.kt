package org.openminimal.launcher.ui.widgets

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetEditGateTest {
    @Test
    fun aPressIsSwallowedOnlyWhileAWidgetIsBeingEdited() {
        assertTrue(WidgetEditGate.swallows(editing = true))
        assertFalse(WidgetEditGate.swallows(editing = false))
    }

    @Test
    fun aCleanTapExitsButADragOnlyAbsorbs() {
        assertTrue(WidgetEditGate.exitsOnRelease(travelPx = 0f, slopPx = 8f))
        assertTrue(WidgetEditGate.exitsOnRelease(travelPx = 8f, slopPx = 8f))
        assertFalse(WidgetEditGate.exitsOnRelease(travelPx = 8.1f, slopPx = 8f))
        assertFalse(WidgetEditGate.exitsOnRelease(travelPx = Float.MAX_VALUE, slopPx = 8f))
        assertFalse(WidgetEditGate.exitsOnRelease(travelPx = 0f, slopPx = 8f, cancelled = true))
    }
}
