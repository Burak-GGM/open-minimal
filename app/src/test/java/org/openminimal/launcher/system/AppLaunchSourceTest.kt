package org.openminimal.launcher.system

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLaunchSourceTest {
    @Test
    fun roundsOutwardToKeepTheWholeIcon() {
        assertEquals(IntRect(-2, 8, 24, 49), roundLaunchBounds(Rect(-1.25f, 8.5f, 23.1f, 48.01f)))
    }

    @Test
    fun ignoresInvisibleOrUnpositionedContent() {
        assertNull(roundLaunchBounds(Rect.Zero))
        assertNull(roundLaunchBounds(Rect(2f, 3f, 2f, 9f)))
        assertNull(roundLaunchBounds(Rect(2f, 3f, Float.POSITIVE_INFINITY, 9f)))
    }
}
