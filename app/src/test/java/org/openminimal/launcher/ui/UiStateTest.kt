package org.openminimal.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LauncherSettings

class UiStateTest {
    private fun app(pkg: String, label: String = pkg) =
        AppEntry(key = "$pkg/.Main", packageName = pkg, label = label, originalLabel = label)

    @Test
    fun editableAppFindsVisibleHiddenFocusHiddenAppsAndPinnedShortcuts() {
        val visible = app("com.visible")
        val hidden = app("com.hidden")
        val distracting = app("com.distracting")
        val shortcut = AppEntry(
            key = "shortcut:com.visible/s1",
            packageName = "com.visible",
            label = "Compose",
            originalLabel = "Compose",
        )
        val state = UiState(
            settings = LauncherSettings(),
            apps = listOf(visible),
            hiddenApps = listOf(hidden),
            appsLoaded = true,
            allApps = listOf(visible, hidden, distracting),
            shortcuts = mapOf(shortcut.key to shortcut),
            focusActive = true,
        )

        assertEquals(visible, state.editableApp(visible.key))
        assertEquals(hidden, state.editableApp(hidden.key))
        assertEquals(distracting, state.editableApp(distracting.key))
        assertEquals(shortcut, state.editableApp(shortcut.key))
        assertNull(state.editableApp("com.missing/.Main"))
    }
}
