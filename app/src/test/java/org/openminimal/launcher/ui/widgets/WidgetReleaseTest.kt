package org.openminimal.launcher.ui.widgets

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetReleaseTest {
    @Test
    fun genuineLiftIsClaimed() {
        val lift = pointerChange()
        assertTrue(lift.consumeWidgetRelease())
        assertTrue(lift.isConsumed)
    }

    @Test
    fun consumedLiftAndLostPointerCannotFinishWidgetGesture() {
        val cancelled = pointerChange().apply { consume() }
        assertFalse(cancelled.consumeWidgetRelease())
        assertFalse(pointerChange(pressed = true).consumeWidgetRelease())
        assertFalse(null.consumeWidgetRelease())
    }

    private fun pointerChange(pressed: Boolean = false) = PointerInputChange(
        id = PointerId(1),
        uptimeMillis = 2L,
        position = Offset.Zero,
        pressed = pressed,
        pressure = 1f,
        previousUptimeMillis = 1L,
        previousPosition = Offset.Zero,
        previousPressed = true,
        isInitiallyConsumed = false,
    )
}
