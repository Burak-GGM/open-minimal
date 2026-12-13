package org.openminimal.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openminimal.launcher.data.LayoutMode

class SettingsPageTest {
    @Test
    fun classicGridOffersTheDockAndSharedCategoriesInOrder() {
        assertEquals(
            listOf(
                SettingsPage.PRESET_STORE,
                SettingsPage.HOME_SCREEN,
                SettingsPage.DOCK,
                SettingsPage.DRAWER,
                SettingsPage.FOLDERS,
                SettingsPage.ICONS_AND_STYLE,
                SettingsPage.WIDGETS,
                SettingsPage.SEARCH,
                SettingsPage.GESTURES,
                SettingsPage.FOCUS,
                SettingsPage.BACKUP,
                SettingsPage.ABOUT,
            ),
            SettingsPage.categories(LayoutMode.GRID),
        )
    }

    @Test
    fun verticalListOmitsTheDockAndKeepsTheSharedCategories() {
        assertEquals(
            SettingsPage.categories(LayoutMode.GRID) - SettingsPage.DOCK,
            SettingsPage.categories(LayoutMode.VERTICAL),
        )
        assertEquals(SettingsPage.HOME_SCREEN, SettingsPage.DOCK.forLayout(LayoutMode.VERTICAL))
        assertEquals(SettingsPage.DOCK, SettingsPage.DOCK.forLayout(LayoutMode.GRID))
    }

    @Test
    fun backFromSubpagesReturnsToTheirCategory() {
        assertEquals(SettingsPage.DRAWER, SettingsPage.HIDDEN_APPS.parent)
        assertEquals(SettingsPage.DRAWER, SettingsPage.CUSTOMIZED_APPS.parent)
        assertEquals(SettingsPage.ABOUT, SettingsPage.ABOUT_LICENSES.parent)
        for (page in listOf(SettingsPage.ICONS, SettingsPage.FONTS_AND_COLORS, SettingsPage.STYLE_PRESETS, SettingsPage.ACCESSIBILITY)) {
            assertEquals(SettingsPage.ICONS_AND_STYLE, page.parent)
        }
        for (page in SettingsPage.categories(LayoutMode.GRID)) {
            assertEquals(SettingsPage.ROOT, page.parent)
        }
        assertNull(SettingsPage.ROOT.parent)
    }
}
