package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuActionsTest {
    private val info = MenuAction(label = "App info") {}
    private val hide = MenuAction(label = "Hide", accessibilityOnly = true) {}

    @Test
    fun actionsAreBuiltOnFirstUseAndOnlyOnce() {
        var builds = 0
        val actions = MenuActions { builds++; listOf(info, hide) }
        assertEquals("a cell scrolled past never builds its menu", 0, builds)
        assertEquals(listOf(info, hide), actions.all)
        assertEquals(listOf(info), actions.visual)
        assertEquals(listOf(info, hide), actions.all)
        assertEquals(1, builds)
    }

    @Test
    fun knownVisibilityDoesNotBuild() {
        var builds = 0
        val actions = MenuActions(knownHasVisual = true) { builds++; listOf(info) }
        assertTrue(actions.hasVisual)
        assertEquals(0, builds)
    }

    @Test
    fun visibilityIsDerivedWhenUnknown() {
        assertFalse(MenuActions.of(listOf(hide)).hasVisual)
        assertTrue(MenuActions.of(listOf(hide, info)).hasVisual)
        assertFalse(MenuActions.of(emptyList()).hasVisual)
    }
}
