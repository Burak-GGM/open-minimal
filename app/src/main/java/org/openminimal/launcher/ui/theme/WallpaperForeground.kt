package org.openminimal.launcher.ui.theme

import android.app.WallpaperColors
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow

/** Foreground polarity for chrome drawn directly over the live wallpaper. */
enum class WallpaperForeground {
    /** Light glyphs/text (white) for dark or mid-tone wallpapers. */
    LIGHT,

    /** Dark glyphs/text for bright/light wallpapers. */
    DARK,
}

/**
 * Pure mirror of Android's [WallpaperColors.HINT_SUPPORTS_DARK_TEXT] and
 * [WallpaperColors.HINT_SUPPORTS_DARK_THEME] bit flags so foreground selection can be unit-tested
 * without Android framework stubs.
 */
object WallpaperColorHints {
    const val SUPPORTS_DARK_TEXT = 1 shl 0
    const val SUPPORTS_DARK_THEME = 1 shl 1
}

/**
 * Chooses foreground polarity for home-screen elements over the wallpaper, matching Pixel Launcher's
 * wallpaper color hint policy (Launcher3 `WallpaperColorHints`):
 * - [WallpaperColorHints.SUPPORTS_DARK_TEXT] alone -> [WallpaperForeground.DARK] (light wallpaper).
 * - [WallpaperColorHints.SUPPORTS_DARK_THEME] alone or zero hints -> [WallpaperForeground.LIGHT]
 *   (dark or mid-tone wallpaper where dark text would disappear).
 * - Both hints set (ambiguous/dual wallpaper) or `null` (unavailable) -> follows [darkTheme].
 */
fun resolveWallpaperForeground(colorHints: Int?, darkTheme: Boolean): WallpaperForeground {
    if (colorHints == null) {
        return if (darkTheme) WallpaperForeground.LIGHT else WallpaperForeground.DARK
    }
    val supportsDarkText = (colorHints and WallpaperColorHints.SUPPORTS_DARK_TEXT) != 0
    val supportsDarkTheme = (colorHints and WallpaperColorHints.SUPPORTS_DARK_THEME) != 0
    return when {
        supportsDarkText && !supportsDarkTheme -> WallpaperForeground.DARK
        !supportsDarkText -> WallpaperForeground.LIGHT
        else -> if (darkTheme) WallpaperForeground.LIGHT else WallpaperForeground.DARK
    }
}

/**
 * Whether system status and navigation bars should use dark icons (`isAppearanceLight*Bars`).
 * On home (and a sheer drawer over the wallpaper), this follows [wallpaperForeground]; on opaque
 * surfaces (settings, onboarding, opaque drawer) it follows [darkTheme].
 */
fun useLightSystemBars(
    onHome: Boolean,
    drawerOpen: Boolean,
    drawerOnWallpaper: Boolean,
    darkTheme: Boolean,
    wallpaperForeground: WallpaperForeground,
): Boolean = when {
    onHome || (drawerOpen && drawerOnWallpaper) -> wallpaperForeground == WallpaperForeground.DARK
    else -> !darkTheme
}

/**
 * Text shadow for raw wallpaper labels. Keeps a shadow on both light and dark wallpapers so labels
 * stay legible over busy photos: dark shadow under light text, soft light halo under dark text.
 * Omitted when [hasBackingPill] is true (Contrast boost) so text inside the opaque pill stays sharp.
 */
fun wallpaperLabelShadow(
    textColor: Color,
    enabled: Boolean,
    hasBackingPill: Boolean = false,
): Shadow? {
    if (!enabled || hasBackingPill) return null
    return if (relativeLuminance(textColor) > 0.35f) {
        Shadow(Color(0x99000000), Offset(0f, 2f), 6f)
    } else {
        Shadow(Color(0xCCFFFFFF), Offset(0f, 1f), 6f)
    }
}

/**
 * Extracts [WallpaperColorHints] from Android [WallpaperColors]. Uses `colorHints` on API 31+ and
 * falls back to primary swatch relative luminance on API 29-30.
 */
internal fun extractWallpaperColorHints(colors: WallpaperColors?): Int? {
    if (colors == null) return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        colors.colorHints
    } else {
        val primary = Color(colors.primaryColor.toArgb())
        if (relativeLuminance(primary) > 0.5f) {
            WallpaperColorHints.SUPPORTS_DARK_TEXT
        } else {
            WallpaperColorHints.SUPPORTS_DARK_THEME
        }
    }
}
