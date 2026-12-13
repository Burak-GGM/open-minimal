package org.openminimal.launcher.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingSelectionTest {
    private fun app(pkg: String, label: String) = AppEntry(key = "$pkg/.Main", packageName = pkg, label = label)
    private val phone = app("phone", "Phone")
    private val camera = app("camera", "Camera")
    private val maps = app("maps", "Maps")
    private val installed = listOf(camera, maps, phone)

    @Test fun defaultsAreTheSuggestionInItsOrderLimitedToInstalledApps() {
        val suggested = listOf(phone.key, "gone/.Main", camera.key, phone.key)
        assertEquals(listOf(phone.key, camera.key), OnboardingSelection.defaults(suggested, installed))
    }

    @Test fun untouchedSelectionFollowsTheDefaults() {
        val defaults = listOf(phone.key, camera.key)
        assertEquals(defaults, OnboardingSelection.resolve(null, defaults, installed))
    }

    @Test fun customSelectionKeepsOrderDropsMissingAppsAndMayBeEmpty() {
        val defaults = listOf(phone.key)
        assertEquals(listOf(maps.key, phone.key), OnboardingSelection.resolve(listOf(maps.key, "gone/.Main", phone.key, maps.key), defaults, installed))
        assertEquals(emptyList<String>(), OnboardingSelection.resolve(emptyList(), defaults, installed))
    }

    @Test fun toggleUnchecksOrAppendsSoEarlierPicksKeepTheirDockSlots() {
        val start = listOf(phone.key, camera.key)
        assertEquals(listOf(phone.key), OnboardingSelection.toggle(start, camera.key))
        assertEquals(listOf(phone.key, camera.key, maps.key), OnboardingSelection.toggle(start, maps.key))
    }

    @Test fun pickerSearchMatchesLabelsAndSkipsPinnedShortcuts() {
        val shortcut = AppEntry(key = PinnedShortcutKey.encode("pkg", "id", null), packageName = "pkg", label = "Camera shortcut")
        val rows = OnboardingSelection.candidates(installed + shortcut, "CAM", Locale.ROOT)
        assertEquals(listOf(camera), rows)
        assertEquals(installed, OnboardingSelection.candidates(installed, "", Locale.ROOT))
    }

    @Test fun shortcutsAreNeverSelected() {
        val shortcut = AppEntry(key = PinnedShortcutKey.encode("pkg", "id", null), packageName = "pkg", label = "S")
        assertEquals(listOf(phone.key), OnboardingSelection.defaults(listOf(shortcut.key, phone.key), installed + shortcut))
    }

    @Test fun firstSetupKeepsAdvancedChoicesAndNeverHidesAppsInADisabledDock() {
        val settings = LauncherSettings(
            grid = GridLayoutState(columns = 5, showLabels = false),
            appearance = AppearanceSettings(showDock = false, searchBarPosition = SearchBarPosition.HIDDEN),
        )
        val result = OnboardingSelection.finish(settings, null, listOf(phone.key, camera.key))
        assertTrue(result.onboardingCompleted)
        assertTrue(result.grid.dock.isEmpty())
        assertEquals(listOf(phone.key, camera.key), result.grid.pinned)
        assertEquals(5, result.grid.columns)
        assertFalse(result.grid.showLabels)
        assertEquals(settings.appearance, result.appearance)
    }

    @Test fun repeatedSetupKeepsBothLayoutsAndRespectsRemovedApps() {
        for (layout in LayoutMode.entries) {
            val current = LauncherSettings(
                layoutMode = layout,
                grid = GridLayoutState(configured = true, dock = listOf(camera.key)),
                vertical = VerticalLayoutState(configured = true, favorites = listOf(camera.key)),
            )
            val result = OnboardingSelection.finish(current, null, listOf(phone.key))
            assertEquals(current.copy(onboardingCompleted = true), result)
            assertEquals(listOf(maps, phone), OnboardingSelection.available(current, installed))
            val added = OnboardingSelection.finish(current, listOf(phone.key), emptyList())
            assertEquals(listOf(camera.key, phone.key), if (layout == LayoutMode.GRID) added.grid.dock else added.vertical.favorites)
        }
    }

    @Test fun emptyCustomChoiceDoesNotRepopulateFavoritesAndPrivateAppsStayOutOfPicker() {
        val s = LauncherSettings(layoutMode = LayoutMode.VERTICAL, hiddenApps = listOf(phone.key))
        val apps = installed + camera.copy(key = "work", profileSerial = 22)
        assertEquals(listOf(camera, maps), OnboardingSelection.available(s, apps))
        val result = OnboardingSelection.finish(s, emptyList(), listOf(camera.key))
        assertTrue(result.vertical.configured)
        assertTrue(result.vertical.favorites.isEmpty())
        assertTrue(OnboardingSelection.finish(s.copy(lockHomeLayout = true), listOf(maps.key), emptyList()).vertical.favorites.isEmpty())
    }
}
