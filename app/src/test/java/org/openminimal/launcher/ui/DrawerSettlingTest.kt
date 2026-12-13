package org.openminimal.launcher.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerSettlingTest {
    @Test fun slowReleaseUsesMidpoint() {
        assertFalse(DrawerSettling.shouldOpen(0.49f, 0f))
        assertTrue(DrawerSettling.shouldOpen(0.5f, 0f))
    }
    @Test fun upwardFlingOpensEvenNearClosed() {
        assertTrue(DrawerSettling.shouldOpen(0.1f, -2f))
    }
    @Test fun downwardFlingClosesEvenNearOpen() {
        assertFalse(DrawerSettling.shouldOpen(0.9f, 2f))
    }
    @Test fun smallVelocityDoesNotOverrideFingerPosition() {
        assertFalse(DrawerSettling.shouldOpen(0.2f, -0.5f))
        assertTrue(DrawerSettling.shouldOpen(0.8f, 0.5f))
    }
}
