package org.openminimal.launcher.data

import org.junit.Assert.*
import org.junit.Test

class HomePresetTest {
    private val catalog = PresetCatalog.entries
    private val grid = catalog.first { it.layout == LayoutMode.GRID }
    private val list = catalog.first { it.layout == LayoutMode.VERTICAL }

    @Test fun allPreviewsHaveDistinctEntriesAndReapplyingIsIdempotent() {
        assertTrue(catalog.size >= 8)
        assertEquals(catalog.size, catalog.map { it.id }.distinct().size)
        assertEquals(catalog.size, catalog.map { it.preview }.distinct().size)
        assertEquals(HomeBackdrop.entries.size, HomeBackdrop.entries.map { it.id }.distinct().size)
        for (preset in catalog) {
            val applied = preset.applyTo(LauncherSettings(onboardingCompleted = true), true).normalized()
            assertEquals(preset.backdrop, applied.homeBackdrop)
            assertEquals(applied, preset.applyTo(applied, true))
            assertEquals(listOf(preset.id), catalog.filter { it.matches(applied) }.map { it.id })
        }
    }

    @Test fun onboardingKeepsStarterSelectionOpenUntilFinish() {
        for (preset in catalog) {
            val setup = preset.applyTo(LauncherSettings(), true)
            assertFalse(setup.onboardingCompleted)
            assertFalse(setup.vertical.configured)
            assertFalse(setup.grid.configured)
            val finished = OnboardingSelection.finish(setup, listOf("phone"), listOf("other"))
            assertTrue(finished.onboardingCompleted)
            assertTrue(preset.matches(finished))
            assertEquals(listOf("phone"), if (preset.layout == LayoutMode.GRID) finished.grid.dock else finished.vertical.favorites)
        }
    }

    @Test fun layoutChangesSeedOnceAndLeaveExistingAppCellsAndFavoritesAlone() {
        val original = LauncherSettings(
            onboardingCompleted = true,
            grid = GridLayoutState(columns = 5, rows = 6, configured = true, dock = listOf("mail"),
                pinned = listOf("notes"), cells = mapOf("notes" to GridCell(4, 5, 1))),
        )
        val seeded = list.applyTo(original, true)
        assertEquals(listOf("mail", "notes"), seeded.vertical.favorites)
        val edited = seeded.copy(vertical = seeded.vertical.copy(favorites = listOf("camera")))
        for (preset in catalog) {
            val changed = preset.applyTo(edited, true)
            assertEquals(original.grid, changed.grid.copy(showLabels = original.grid.showLabels))
            assertEquals(listOf("camera"), changed.vertical.favorites)
        }
    }

    @Test fun lockedLayoutRefusesSwitchAndDoesNotPartiallyApply() {
        val locked = LauncherSettings(layoutMode = LayoutMode.GRID, onboardingCompleted = true, lockHomeLayout = true)
        assertEquals(locked, list.applyTo(locked, true))
        assertEquals(grid.backdrop, grid.applyTo(locked, true).homeBackdrop)
    }

    @Test fun preservingWallpaperKeepsDimAndSensitivePreferencesAndSupportsUndo() {
        val original = LauncherSettings(onboardingCompleted = true, contrastBoost = true, reduceMotion = true,
            offlineMode = true, reduceTransparency = true, hiddenApps = listOf("private"),
            appearance = AppearanceSettings(showNotificationDots = true, showNotificationPreviews = true, dockMaxIcons = 6),
            wallpaperDim = .2f, homeBackdrop = HomeBackdrop.BLOOM)
        val changed = list.applyTo(original, false)
        assertEquals(original.homeBackdrop, changed.homeBackdrop)
        assertEquals(original.wallpaperDim, changed.wallpaperDim, 0f)
        assertTrue(changed.reduceMotion && changed.reduceTransparency && changed.contrastBoost && changed.offlineMode)
        assertTrue(changed.appearance.showNotificationDots && changed.appearance.showNotificationPreviews)
        assertEquals(original.appearance.dockMaxIcons, changed.appearance.dockMaxIcons)
        assertEquals(original.hiddenApps, changed.hiddenApps)
        val undo = UndoTracker()
        assertEquals(original, undo.consume(undo.recordIfChanged(original, changed))?.settings)
        assertNull(HomeBackdrop.find("unknown"))
        assertNull(HomeBackdrop.find(null))
    }

    @Test fun storeIsNeverOfferedAsAStarterApp() {
        val store = AppEntry("store", "launcher", "Store", isPresetStore = true)
        val app = AppEntry("notes", "notes", "Notes")
        assertEquals(listOf(app), OnboardingSelection.available(LauncherSettings(), listOf(store, app)))
    }

    @Test fun darkPresetsApplyDarkThemeModeAndLightPresetsApplyLightThemeMode() {
        val expected = mapOf(
            "classic" to ThemeMode.LIGHT,
            "glass" to ThemeMode.DARK,
            "dusk" to ThemeMode.DARK,
            "bloom" to ThemeMode.DARK,
            "graphite" to ThemeMode.DARK,
            "sand" to ThemeMode.LIGHT,
            "carbon" to ThemeMode.DARK,
            "amber" to ThemeMode.DARK,
        )
        assertEquals(expected.keys, catalog.map { it.id }.toSet())
        for (preset in catalog) {
            val applied = preset.applyTo(LauncherSettings(onboardingCompleted = true, themeMode = ThemeMode.SYSTEM), true)
            assertEquals("Unexpected themeMode for ${preset.id}", expected.getValue(preset.id), applied.themeMode)
        }
    }
}
