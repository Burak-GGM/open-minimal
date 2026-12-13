package org.openminimal.launcher.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class CaretFillColorTest {
    private val tint = Color(0xFF204060).copy(alpha = 0.3f)

    @Test
    fun keepsTheCardFillWhenItIsPainted() {
        val container = Color.Black.copy(alpha = 0.95f)
        assertEquals(container, caretFillColor(container, tint))
    }

    @Test
    fun fallsBackToTheTintWhenGlassSuppressesTheCardFill() {
        val fill = caretFillColor(Color.Transparent, tint)
        assertEquals(0.55f, fill.alpha, 0.01f)
        assertEquals(tint.red, fill.red, 0.001f)
    }

    @Test
    fun neverLowersAnAlreadyStrongerTint() {
        val strong = tint.copy(alpha = 0.8f)
        assertEquals(0.8f, caretFillColor(Color.Transparent, strong).alpha, 0.01f)
    }
}
