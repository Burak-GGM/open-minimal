package org.openminimal.launcher.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperForegroundTest {

    @Test
    fun lightWallpaperHintSwitchesForegroundDarkInBothThemes() {
        val lightWallpaper = WallpaperColorHints.SUPPORTS_DARK_TEXT
        assertEquals(WallpaperForeground.DARK, resolveWallpaperForeground(lightWallpaper, darkTheme = true))
        assertEquals(WallpaperForeground.DARK, resolveWallpaperForeground(lightWallpaper, darkTheme = false))
    }

    @Test
    fun darkWallpaperHintAndZeroHintsKeepForegroundLightInBothThemes() {
        val darkWallpaper = WallpaperColorHints.SUPPORTS_DARK_THEME
        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(darkWallpaper, darkTheme = true))
        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(darkWallpaper, darkTheme = false))

        // Mid-tone/colorful wallpapers emit 0 (neither hint); Pixel keeps white foreground + shadow.
        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(0, darkTheme = true))
        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(0, darkTheme = false))
    }

    @Test
    fun ambiguousOrMissingHintsFallBackToThemePolarity() {
        val both = WallpaperColorHints.SUPPORTS_DARK_TEXT or WallpaperColorHints.SUPPORTS_DARK_THEME
        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(both, darkTheme = true))
        assertEquals(WallpaperForeground.DARK, resolveWallpaperForeground(both, darkTheme = false))

        assertEquals(WallpaperForeground.LIGHT, resolveWallpaperForeground(null, darkTheme = true))
        assertEquals(WallpaperForeground.DARK, resolveWallpaperForeground(null, darkTheme = false))
    }

    @Test
    fun systemBarsFollowWallpaperOnHomeAndThemeOnOpaqueScreens() {
        // Dark theme + light wallpaper -> light system bars (dark icons) on home, dark bars in settings/drawer.
        assertTrue(
            useLightSystemBars(
                onHome = true,
                drawerOpen = false,
                drawerOnWallpaper = false,
                darkTheme = true,
                wallpaperForeground = WallpaperForeground.DARK,
            ),
        )
        assertFalse(
            useLightSystemBars(
                onHome = false,
                drawerOpen = false,
                drawerOnWallpaper = false,
                darkTheme = true,
                wallpaperForeground = WallpaperForeground.DARK,
            ),
        )
        assertFalse(
            useLightSystemBars(
                onHome = false,
                drawerOpen = true,
                drawerOnWallpaper = false,
                darkTheme = true,
                wallpaperForeground = WallpaperForeground.DARK,
            ),
        )
        // Sheer drawer over wallpaper still follows the wallpaper polarity.
        assertTrue(
            useLightSystemBars(
                onHome = false,
                drawerOpen = true,
                drawerOnWallpaper = true,
                darkTheme = true,
                wallpaperForeground = WallpaperForeground.DARK,
            ),
        )

        // Light theme + dark wallpaper -> dark system bars (light icons) on home, light bars in settings.
        assertFalse(
            useLightSystemBars(
                onHome = true,
                drawerOpen = false,
                drawerOnWallpaper = false,
                darkTheme = false,
                wallpaperForeground = WallpaperForeground.LIGHT,
            ),
        )
        assertTrue(
            useLightSystemBars(
                onHome = false,
                drawerOpen = false,
                drawerOnWallpaper = false,
                darkTheme = false,
                wallpaperForeground = WallpaperForeground.LIGHT,
            ),
        )
    }

    @Test
    fun labelShadowStaysActiveOnBothLightAndDarkWallpapers() {
        val shadowForLightText = wallpaperLabelShadow(Color.White, enabled = true)
        assertNotNull(shadowForLightText)
        assertTrue(relativeLuminance(shadowForLightText!!.color) < 0.1f)

        val shadowForDarkText = wallpaperLabelShadow(Color(0xFF111114), enabled = true)
        assertNotNull(shadowForDarkText)
        assertTrue(relativeLuminance(shadowForDarkText!!.color) > 0.8f)

        assertNull(wallpaperLabelShadow(Color.White, enabled = false))
        assertNull(wallpaperLabelShadow(Color(0xFF111114), enabled = false))
        assertNull(wallpaperLabelShadow(Color.White, enabled = true, hasBackingPill = true))
        assertNull(wallpaperLabelShadow(Color(0xFF111114), enabled = true, hasBackingPill = true))
    }
}
