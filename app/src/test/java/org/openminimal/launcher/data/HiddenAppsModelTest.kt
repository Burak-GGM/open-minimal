package org.openminimal.launcher.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenAppsModelTest {
    private fun app(pkg: String, label: String) = AppEntry(key = "$pkg/.Main", packageName = pkg, label = label)
    private val apps = listOf(app("a", "Camera"), app("b", "Calendar"), app("c", "Maps"))

    @Test
    fun searchMatchesLabelsIgnoringCase() {
        assertEquals(apps, HiddenAppsModel.candidates(apps, "  ", Locale.ROOT))
        assertEquals(listOf("Camera", "Calendar"), HiddenAppsModel.candidates(apps, "CA", Locale.ROOT).map { it.label })
        assertEquals(emptyList<AppEntry>(), HiddenAppsModel.candidates(apps, "zz", Locale.ROOT))
    }

    @Test
    fun hideAllHidesEveryCheckedAppAndTakesThemOffTheHome() {
        val start = LauncherSettings().let { it.copy(grid = it.grid.copy(pinned = listOf("a/.Main"), dock = listOf("b/.Main"))) }
        val hidden = HiddenAppsModel.hideAll(start, listOf("a/.Main", "b/.Main"))
        assertEquals(setOf("a/.Main", "b/.Main"), hidden.hiddenApps.toSet())
        assertFalse("a/.Main" in hidden.grid.pinned)
        assertFalse("b/.Main" in hidden.grid.dock)
        // Hiding again changes nothing.
        assertEquals(hidden, HiddenAppsModel.hideAll(hidden, listOf("a/.Main")))
    }

    @Test
    fun theDrawerSectionShowsOnlyWhenEnabledAndNotSearching() {
        val on = LauncherSettings()
        assertTrue(on.drawerHiddenSection)
        assertTrue(HiddenAppsModel.showDrawerSection(on, ""))
        assertFalse(HiddenAppsModel.showDrawerSection(on, "cam"))
        assertFalse(HiddenAppsModel.showDrawerSection(on.copy(drawerHiddenSection = false), ""))
    }

    @Test fun mediaMetadataUsesThePersonalPackageOnly() {
        val hidden = listOf("music/.Activity", "music/.Other", "work/.Main#10", "bad")
        assertEquals(setOf("music"), HiddenAppsModel.hiddenPlayers(hidden))
    }
}
