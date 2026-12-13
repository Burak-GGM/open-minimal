package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {
    private val info = DiagnosticsInfo(
        versionName = "0.1.0-alpha.1", versionCode = 100, isDevBuild = false,
        androidRelease = "16", sdkInt = 36, deviceModel = "Google Pixel 9",
        layout = LayoutMode.VERTICAL, style = LauncherStyle.GLASS, gridColumns = 5, gridRows = 6,
    )

    @Test fun textListsVersionsDeviceLayoutStyleAndGridSize() {
        assertEquals(
            """
            OpenMinimal diagnostics
            App version: 0.1.0-alpha.1 (100)
            Android: 16 (API 36)
            Device: Google Pixel 9
            Layout: vertical
            Style: glass
            Grid size: 5 x 6
            """.trimIndent(),
            Diagnostics.text(info),
        )
    }

    @Test fun devBuildIsMarked() {
        val text = Diagnostics.text(info.copy(versionName = "0.1.0-alpha.1-dev", isDevBuild = true))
        assertTrue(text, "App version: 0.1.0-alpha.1 · Dev (100)" in text)
    }

    @Test fun textNeverContainsAppsOrUserContent() {
        val settings = LauncherSettings(
            hiddenApps = listOf("com.secret.bank/.Main"),
            appOverrides = mapOf("com.secret.mail/.Main" to AppOverride(label = "My private label")),
            grid = GridLayoutState(pinned = listOf("com.secret.photos/.Main"), dock = listOf("com.secret.chat/.Main")),
            vertical = VerticalLayoutState(favorites = listOf("com.secret.notes/.Main")),
            search = SearchSettings(webSearchCustomUrl = "https://private.example/?q=%s"),
        )
        val text = Diagnostics.from(settings, "1.0", 1, false, "16", 36, "Pixel")
        assertFalse(text, "secret" in text || "private" in text.lowercase() || "com." in text)
        assertEquals(7, text.lines().size)
    }

    @Test fun fromReadsLayoutStyleAndGridFromSettings() {
        val settings = LauncherSettings(
            layoutMode = LayoutMode.GRID, style = LauncherStyle.VIVID,
            grid = GridLayoutState(columns = 6, rows = 7),
        )
        val text = Diagnostics.from(settings, "1.0", 3, false, "15", 35, "Pixel")
        assertTrue("Layout: grid" in text && "Style: vivid" in text && "Grid size: 6 x 7" in text)
    }

    @Test fun versionLabelAndDeviceName() {
        assertEquals("0.1.0", AboutInfo.versionLabel("0.1.0", false, "Dev"))
        assertEquals("0.1.0 · Dev", AboutInfo.versionLabel("0.1.0-dev", true, "Dev"))
        assertTrue(AboutInfo.isDevBuild("org.openminimal.launcher.dev"))
        assertFalse(AboutInfo.isDevBuild("org.openminimal.launcher"))
        assertEquals("Google Pixel 9", AboutInfo.deviceModel("Google", "Pixel 9"))
        assertEquals("Pixel 9", AboutInfo.deviceModel("Pixel", "Pixel 9"))
        assertEquals("unknown", AboutInfo.deviceModel("", ""))
    }
}
