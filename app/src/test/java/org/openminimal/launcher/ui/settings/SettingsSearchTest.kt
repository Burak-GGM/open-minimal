package org.openminimal.launcher.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.R
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.ui.SettingsPage

class SettingsSearchTest {
    private fun englishTitles(resId: Int): String = when (resId) {
        R.string.store_title -> "Preset Store"
        R.string.settings_home_screen -> "Home screen"
        R.string.settings_dock -> "Dock"
        R.string.settings_drawer -> "App drawer"
        R.string.settings_folders -> "Folders"
        R.string.settings_icons_and_style -> "Icons & style"
        R.string.settings_widgets -> "Widgets"
        R.string.settings_search -> "Search"
        R.string.settings_gestures -> "Gestures"
        R.string.focus_title -> "Focus"
        R.string.settings_icons -> "Icons"
        R.string.settings_fonts_and_colors -> "Fonts and colors"
        R.string.settings_style_presets -> "Style presets"
        R.string.settings_section_accessibility -> "Accessibility"
        R.string.hidden_apps_title -> "Hidden apps"
        R.string.customized_apps_title -> "Renamed & customized apps"
        R.string.settings_section_backup_restore -> "Back up & restore"
        R.string.settings_section_about -> "About"
        else -> ""
    }

    private fun turkishTitles(resId: Int): String = when (resId) {
        R.string.store_title -> "Preset Mağazası"
        R.string.settings_home_screen -> "Ana ekran"
        R.string.settings_dock -> "Dock"
        R.string.settings_drawer -> "Uygulama çekmecesi"
        R.string.settings_folders -> "Klasörler"
        R.string.settings_icons_and_style -> "Simgeler ve stil"
        R.string.settings_widgets -> "Widget'lar"
        R.string.settings_search -> "Arama"
        R.string.settings_gestures -> "Hareketler"
        R.string.focus_title -> "Odak"
        R.string.settings_icons -> "Simgeler"
        R.string.settings_fonts_and_colors -> "Yazı tipleri ve renkler"
        R.string.settings_style_presets -> "Stil şablonları"
        R.string.settings_section_accessibility -> "Erişilebilirlik"
        R.string.hidden_apps_title -> "Gizli uygulamalar"
        R.string.customized_apps_title -> "Yeniden adlandırılan ve özelleştirilen uygulamalar"
        R.string.settings_section_backup_restore -> "Yedekle ve geri yükle"
        R.string.settings_section_about -> "Hakkında"
        else -> ""
    }

    @Test
    fun presetStoreCanBeFoundInBothLayoutsAndLanguages() {
        for (layout in LayoutMode.entries) {
            val en = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "preset store", layout, ::englishTitles)
            val tr = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "mağaza", layout, ::turkishTitles)
            assertEquals(SettingsPage.PRESET_STORE, en.first().page)
            assertEquals(SettingsPage.PRESET_STORE, tr.first().page)
        }
    }

    @Test
    fun englishAndTurkishQueriesFindExpectedSettingsPagesAndRankTitlesFirst() {
        val enBackup = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "backup", LayoutMode.GRID, ::englishTitles)
        assertTrue(enBackup.isNotEmpty())
        assertEquals(SettingsPage.BACKUP, enBackup.first().page)

        val enGlass = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "glass", LayoutMode.VERTICAL, ::englishTitles)
        assertTrue(enGlass.any { it.page == SettingsPage.ICONS_AND_STYLE || it.page == SettingsPage.STYLE_PRESETS })

        val trFocus = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "odak", LayoutMode.VERTICAL, ::turkishTitles)
        assertEquals(SettingsPage.FOCUS, trFocus.first().page)

        val trIcons = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "simge", LayoutMode.GRID, ::turkishTitles)
        assertTrue(trIcons.take(2).map { it.page }.containsAll(listOf(SettingsPage.ICONS_AND_STYLE, SettingsPage.ICONS)))

        // Turkish dotted capital I matches ASCII/TR keywords consistently via AppSearch folding.
        val trIkon = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "İkon", LayoutMode.GRID, ::turkishTitles)
        assertTrue(trIkon.any { it.page == SettingsPage.ICONS })

        val trClock = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "saat", LayoutMode.VERTICAL, ::turkishTitles)
        assertTrue(trClock.any { it.page == SettingsPage.WIDGETS })

        val trBackup = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "yedek", LayoutMode.GRID, ::turkishTitles)
        assertEquals(SettingsPage.BACKUP, trBackup.first().page)
    }

    @Test
    fun blankAndUnmatchedQueriesReturnEmptyAndDockIsExcludedInVerticalMode() {
        assertTrue(filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "   ", LayoutMode.GRID, ::englishTitles).isEmpty())
        assertTrue(filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "zzzznotfound", LayoutMode.GRID, ::englishTitles).isEmpty())

        val gridDock = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "dock", LayoutMode.GRID, ::englishTitles)
        assertEquals(SettingsPage.DOCK, gridDock.first().page)
        assertTrue(gridDock.any { it.page == SettingsPage.DOCK })

        val verticalDock = filterSettingsEntries(SETTINGS_SEARCH_CATALOG, "dock", LayoutMode.VERTICAL, ::englishTitles)
        assertFalse(verticalDock.any { it.page == SettingsPage.DOCK })
    }
}
