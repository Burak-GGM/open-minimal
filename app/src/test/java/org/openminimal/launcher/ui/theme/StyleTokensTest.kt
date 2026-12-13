package org.openminimal.launcher.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.IconShape
import org.openminimal.launcher.data.IconTreatment
import org.openminimal.launcher.data.LabelColor
import org.openminimal.launcher.data.LauncherFont
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.ResolvedIconShape
import org.openminimal.launcher.data.ResolvedIconTreatment
import org.openminimal.launcher.data.SearchBarCorner
import org.openminimal.launcher.data.SurfaceStyle

class StyleTokensTest {
    @Test fun framelessGlassPreservesShapesAndPanelsAndDoesNotAffectVivid() {
        val off = AppearanceSettings(glassIconFrame = false, iconShape = IconShape.CIRCLE)
        val glass = styleTokens(LauncherStyle.GLASS, dark = true, appearance = off)
        val framed = styleTokens(LauncherStyle.GLASS, dark = true, appearance = off.copy(glassIconFrame = true))
        assertEquals(IconTile.NONE, glass.iconTile)
        assertEquals(IconTile.GLASS, framed.iconTile)
        assertEquals(framed.iconShape, glass.iconShape)
        assertEquals(framed.container, glass.container)
        assertEquals(framed.homeDockSurface.corner, glass.homeDockSurface.corner)
        assertEquals(IconTile.RING, styleTokens(LauncherStyle.VIVID, dark = true, appearance = off).iconTile)
    }


    @Test
    fun androidDefaultsFeelLikeStockAndroid() {
        val tokens = styleTokens(LauncherStyle.ANDROID, dark = false)
        assertEquals(ResolvedIconTreatment.NATIVE, tokens.iconTreatment)
        assertEquals(ResolvedIconShape.SYSTEM, tokens.iconShape)
        assertEquals(IconTile.NONE, tokens.iconTile)
        assertEquals(FontFamily.Default, tokens.fontFamily)
        assertEquals(tokens.onWallpaper, tokens.homeLabelColor)
        assertTrue(tokens.labelShadow)
        assertFalse(tokens.homeTextOnly)

        assertEquals(Color.Transparent, tokens.homeDockSurface.container)
        assertNull(tokens.homeDockSurface.border)
        assertFalse(tokens.homeDockSurface.hasBackground)
        assertTrue(tokens.homeDockSurface.onWallpaper)

        assertTrue(tokens.homeSearchSurface.hasBackground)
        assertFalse(tokens.homeSearchSurface.onWallpaper)
        assertEquals(tokens.container, tokens.homeSearchSurface.container)
        assertEquals(28.dp, tokens.homeSearchSurface.corner)
    }

    @Test
    fun glassAndVividKeepDefaultFramingAndDockChrome() {
        val glass = styleTokens(LauncherStyle.GLASS, dark = true)
        assertEquals(ResolvedIconTreatment.STYLED, glass.iconTreatment)
        assertEquals(IconTile.GLASS, glass.iconTile)
        assertEquals(ResolvedIconShape.SQUIRCLE, glass.iconShape)
        assertTrue(glass.homeDockSurface.hasBackground)

        val vivid = styleTokens(LauncherStyle.VIVID, dark = true)
        assertEquals(ResolvedIconTreatment.STYLED, vivid.iconTreatment)
        assertEquals(IconTile.RING, vivid.iconTile)
        assertEquals(ResolvedIconShape.CIRCLE, vivid.iconShape)
        assertTrue(vivid.homeDockSurface.hasBackground)
    }

    @Test
    fun teardropOverrideAppliesInEveryStyle() {
        for (style in LauncherStyle.entries) {
            val tokens = styleTokens(style, dark = false, appearance = AppearanceSettings(iconShape = IconShape.TEARDROP))
            assertEquals(ResolvedIconShape.TEARDROP, tokens.iconShape)
        }
    }

    @Test
    fun nativeAndMonochromeOverridesStripArtificialTileFraming() {
        for (style in LauncherStyle.entries) {
            val nativeTokens = styleTokens(style, dark = true, appearance = AppearanceSettings(iconTreatment = IconTreatment.NATIVE))
            assertEquals(ResolvedIconTreatment.NATIVE, nativeTokens.iconTreatment)
            assertEquals(IconTile.NONE, nativeTokens.iconTile)
            assertEquals(ResolvedIconShape.SYSTEM, nativeTokens.iconShape)
            val custom = AppearanceSettings(iconTreatment = IconTreatment.NATIVE, iconShape = IconShape.SQUARE)
            assertEquals(ResolvedIconShape.SQUARE, custom.resolveIconShape(style))

            val monoTokens = styleTokens(style, dark = true, appearance = AppearanceSettings(iconTreatment = IconTreatment.MONOCHROME))
            assertEquals(ResolvedIconTreatment.MONOCHROME, monoTokens.iconTreatment)
            assertEquals(IconTile.NONE, monoTokens.iconTile)
        }
    }

    @Test
    fun surfaceOverridesAffectOnlyHomeDockAndSearchNotDialogsOrCards() {
        for (style in LauncherStyle.entries) {
            val base = styleTokens(style, dark = true)
            val transparentBoth = styleTokens(
                style = style,
                dark = true,
                appearance = AppearanceSettings(
                    dockSurface = SurfaceStyle.TRANSPARENT,
                    searchSurface = SurfaceStyle.TRANSPARENT,
                ),
            )
            val solidBoth = styleTokens(
                style = style,
                dark = true,
                appearance = AppearanceSettings(
                    dockSurface = SurfaceStyle.SOLID,
                    searchSurface = SurfaceStyle.SOLID,
                ),
            )

            // Dock transparent has no fill or border; search transparent has no fill and an outline.
            assertEquals(Color.Transparent, transparentBoth.homeDockSurface.container)
            assertNull(transparentBoth.homeDockSurface.border)
            assertFalse(transparentBoth.homeDockSurface.hasBackground)
            assertEquals(Color.Transparent, transparentBoth.homeSearchSurface.container)
            assertTrue(transparentBoth.homeSearchSurface.border != null)
            assertTrue(transparentBoth.homeSearchSurface.onWallpaper)

            // Solid surfaces are fully opaque.
            assertEquals(1f, solidBoth.homeDockSurface.container.alpha, 0f)
            assertEquals(1f, solidBoth.homeSearchSurface.container.alpha, 0f)
            assertFalse(solidBoth.homeDockSurface.onWallpaper)
            assertFalse(solidBoth.homeSearchSurface.onWallpaper)

            // Dialogs, menus, settings cards, and sheet backdrops remain identical.
            assertEquals(base.menuContainer, transparentBoth.menuContainer)
            assertEquals(base.menuBorder, transparentBoth.menuBorder)
            assertEquals(base.settingsCardContainer, transparentBoth.settingsCardContainer)
            assertEquals(base.settingsCardBorder, transparentBoth.settingsCardBorder)
            assertEquals(base.sheetColorFallback, transparentBoth.sheetColorFallback)

            assertEquals(base.menuContainer, solidBoth.menuContainer)
            assertEquals(base.settingsCardContainer, solidBoth.settingsCardContainer)
        }
    }

    @Test
    fun shapeOverrideUpdatesIconShapeAndCornerFraction() {
        val tokens = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = false,
            appearance = AppearanceSettings(iconShape = IconShape.ROUNDED_SQUARE),
        )
        assertEquals(ResolvedIconShape.ROUNDED_SQUARE, tokens.iconShape)
        assertEquals(ResolvedIconShape.ROUNDED_SQUARE.cornerFraction, tokens.iconCornerFraction, 0f)
    }

    @Test
    fun fontFamilyResolutionCoversEveryDeviceFontOption() {
        assertEquals(FontFamily.Default, LauncherFont.SYSTEM.toFontFamily())
        assertEquals(FontFamily.SansSerif, LauncherFont.SANS.toFontFamily())
        assertEquals(FontFamily.Serif, LauncherFont.SERIF.toFontFamily())
        assertEquals(FontFamily.Monospace, LauncherFont.MONOSPACE.toFontFamily())
        assertNotEquals(FontFamily.Default, LauncherFont.ROUNDED.toFontFamily())
        assertNotEquals(FontFamily.Default, LauncherFont.CONDENSED.toFontFamily())
        assertNotEquals(LauncherFont.ROUNDED.toFontFamily(), LauncherFont.CONDENSED.toFontFamily())

        val tokens = styleTokens(LauncherStyle.ANDROID, dark = true, appearance = AppearanceSettings(font = LauncherFont.SERIF))
        assertEquals(FontFamily.Serif, tokens.fontFamily)
    }

    @Test
    fun accentSwatchesAndWallpaperAccentApplyWithoutBreakingStyleSurfaces() {
        val glassBase = styleTokens(LauncherStyle.GLASS, dark = true)
        val tealGlass = styleTokens(
            style = LauncherStyle.GLASS,
            dark = true,
            appearance = AppearanceSettings(accentColor = AccentColor.TEAL),
        )
        assertNotEquals(glassBase.colorScheme.primary, tealGlass.colorScheme.primary)
        assertEquals(accentSwatchColor(AccentColor.TEAL, dark = true), tealGlass.colorScheme.primary)
        // Glass translucent card surface is preserved.
        assertEquals(glassBase.settingsCardContainer, tealGlass.settingsCardContainer)
        assertTrue(tealGlass.settingsCardContainer.alpha < 0.5f)

        val fakeDynamic = darkColorScheme(primary = Color(0xFF12AB34), primaryContainer = Color(0xFF0A4A18))
        val wallpaperGlass = styleTokens(
            style = LauncherStyle.GLASS,
            dark = true,
            dynamic = fakeDynamic,
            appearance = AppearanceSettings(accentColor = AccentColor.WALLPAPER),
        )
        assertEquals(Color(0xFF12AB34), wallpaperGlass.colorScheme.primary)
        assertEquals(Color(0xFF0A4A18), wallpaperGlass.monochromeIconBackground)
    }

    @Test
    fun labelColorShadowAndTextOnlyResolveCorrectly() {
        val accentTokens = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = false,
            appearance = AppearanceSettings(
                accentColor = AccentColor.ROSE,
                labelColor = LabelColor.ACCENT,
                labelShadow = false,
                homeTextOnly = true,
            ),
        )
        assertEquals(accentSwatchColor(AccentColor.ROSE, dark = false), accentTokens.homeLabelColor)
        assertFalse(accentTokens.labelShadow)
        assertTrue(accentTokens.homeTextOnly)

        val whiteTokens = styleTokens(LauncherStyle.ANDROID, dark = false, appearance = AppearanceSettings(labelColor = LabelColor.WHITE))
        assertEquals(Color.White, whiteTokens.homeLabelColor)

        val blackTokens = styleTokens(LauncherStyle.ANDROID, dark = true, appearance = AppearanceSettings(labelColor = LabelColor.BLACK))
        assertEquals(Color(0xFF111114), blackTokens.homeLabelColor)
    }

    @Test
    fun searchBarCornerOverridesResolveExactRadii() {
        val pill = styleTokens(LauncherStyle.MINIMAL, dark = true, appearance = AppearanceSettings(searchBarCorner = SearchBarCorner.PILL))
        val rounded = styleTokens(LauncherStyle.ANDROID, dark = true, appearance = AppearanceSettings(searchBarCorner = SearchBarCorner.ROUNDED))
        val square = styleTokens(LauncherStyle.ANDROID, dark = true, appearance = AppearanceSettings(searchBarCorner = SearchBarCorner.SQUARE))
        assertEquals(28.dp, pill.homeSearchSurface.corner)
        assertEquals(14.dp, rounded.homeSearchSurface.corner)
        assertEquals(4.dp, square.homeSearchSurface.corner)
    }

    @Test
    fun dockOpacityAndCornerRadiusOverridesWorkAndRespectReduceTransparency() {
        val translucent = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = true,
            appearance = AppearanceSettings(dockBackgroundOpacity = 0.6f, dockCornerRadiusDp = 16),
        )
        assertEquals(0.6f, translucent.homeDockSurface.container.alpha, 0.001f)
        assertEquals(16.dp, translucent.homeDockSurface.corner)
        assertFalse(translucent.homeDockSurface.onWallpaper)

        val zero = styleTokens(
            style = LauncherStyle.VIVID,
            dark = true,
            appearance = AppearanceSettings(dockBackgroundOpacity = 0f, dockCornerRadiusDp = 8),
        )
        assertEquals(Color.Transparent, zero.homeDockSurface.container)
        assertFalse(zero.homeDockSurface.hasBackground)
        assertTrue(zero.homeDockSurface.onWallpaper)
        assertEquals(8.dp, zero.homeDockSurface.corner)

        val reducedTransparency = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = true,
            opaque = true,
            appearance = AppearanceSettings(dockBackgroundOpacity = 0.4f, dockCornerRadiusDp = 20),
        )
        assertEquals(1f, reducedTransparency.homeDockSurface.container.alpha, 0f)
        assertEquals(20.dp, reducedTransparency.homeDockSurface.corner)
    }

    @Test
    fun wallpaperHintsDriveForegroundPolarityAcrossAllStyles() {
        val lightWallpaper = WallpaperColorHints.SUPPORTS_DARK_TEXT
        val darkWallpaper = WallpaperColorHints.SUPPORTS_DARK_THEME

        for (style in LauncherStyle.entries) {
            // Dark theme on a light wallpaper -> dark foreground for labels, At a Glance, page dots, transparent search.
            val darkThemeLightWall = styleTokens(
                style = style,
                dark = true,
                appearance = AppearanceSettings(searchSurface = SurfaceStyle.TRANSPARENT),
                wallpaperColorHints = lightWallpaper,
            )
            assertEquals(WallpaperForeground.DARK, darkThemeLightWall.wallpaperForeground)
            assertTrue("Expected dark onWallpaper for $style", relativeLuminance(darkThemeLightWall.onWallpaper) < 0.05f)
            assertEquals(darkThemeLightWall.onWallpaper, darkThemeLightWall.homeLabelColor)
            assertEquals(darkThemeLightWall.homeLabelColor, darkThemeLightWall.homeSearchSurface.content)

            // Light theme on a dark wallpaper -> light foreground.
            val lightThemeDarkWall = styleTokens(
                style = style,
                dark = false,
                appearance = AppearanceSettings(searchSurface = SurfaceStyle.TRANSPARENT),
                wallpaperColorHints = darkWallpaper,
            )
            assertEquals(WallpaperForeground.LIGHT, lightThemeDarkWall.wallpaperForeground)
            assertEquals(Color.White, lightThemeDarkWall.onWallpaper)
            assertEquals(Color.White, lightThemeDarkWall.homeLabelColor)
            assertEquals(Color.White, lightThemeDarkWall.homeSearchSurface.content)
        }

        // Translucent Glass dark search pill also switches its tint dark over a light wallpaper.
        val glassLightWall = styleTokens(
            style = LauncherStyle.GLASS,
            dark = true,
            wallpaperColorHints = lightWallpaper,
        )
        assertTrue(relativeLuminance(glassLightWall.homeSearchSurface.content) < 0.05f)
        assertTrue(glassLightWall.homeSearchSurface.onWallpaper)
    }

    @Test
    fun contrastBoostMakesSurfacesOpaqueStrengthensBordersAddsLabelPillAndMeets7To1ForEveryStyle() {
        val accents = listOf(AccentColor.STYLE, AccentColor.VIOLET, AccentColor.AMBER, AccentColor.TEAL)
        for (style in LauncherStyle.entries) {
            for (dark in listOf(false, true)) {
                for (accent in accents) {
                    val tokens = styleTokens(
                        style = style,
                        dark = dark,
                        appearance = AppearanceSettings(
                            accentColor = accent,
                            drawerBackgroundOpacity = 0f,
                            searchSurface = SurfaceStyle.TRANSPARENT,
                        ),
                        wallpaperColorHints = if (dark) WallpaperColorHints.SUPPORTS_DARK_TEXT else WallpaperColorHints.SUPPORTS_DARK_THEME,
                        contrastBoost = true,
                    )
                    val tag = "$style dark=$dark accent=$accent"
                    assertTrue(tag, tokens.opaque)
                    assertTrue(tag, tokens.contrastBoost)
                    assertTrue(tag, tokens.borderWidth > 1.dp)
                    assertFalse(tag, tokens.drawerOnWallpaper)
                    assertEquals(tag, 1f, tokens.defaultDrawerAlpha, 0f)

                    // All surfaces are opaque.
                    assertEquals(tag, 1f, tokens.container.alpha, 0f)
                    assertEquals(tag, 1f, tokens.menuContainer.alpha, 0f)
                    assertEquals(tag, 1f, tokens.settingsCardContainer.alpha, 0f)
                    assertEquals(tag, 1f, tokens.highlightCardContainer.alpha, 0f)
                    assertEquals(tag, 1f, tokens.sheetColorFallback.alpha, 0f)
                    assertEquals(tag, 1f, tokens.homeSearchSurface.container.alpha, 0f)
                    assertFalse(tag, tokens.homeSearchSurface.onWallpaper)

                    // Label backing pill is present and opaque.
                    val pill = tokens.labelBacking
                    assertTrue("Missing labelBacking for $tag", pill != null)
                    assertEquals(tag, 1f, pill!!.alpha, 0f)

                    // Borders are present and opaque across every style (including Android).
                    for (border in listOf(
                        tokens.containerBorder,
                        tokens.menuBorder,
                        tokens.settingsCardBorder,
                        tokens.highlightCardBorder,
                        tokens.labelBackingBorder,
                        tokens.homeSearchSurface.border,
                    )) {
                        assertTrue("Expected non-null border for $tag", border != null)
                        assertEquals(tag, 1f, border!!.alpha, 0f)
                    }

                    // Every text/surface pair meets WCAG AAA (>= 7:1).
                    val scheme = tokens.colorScheme
                    val pairs = listOf(
                        "onBackground/background" to (scheme.onBackground to scheme.background),
                        "onSurface/surface" to (scheme.onSurface to scheme.surface),
                        "onSurface/surfaceContainer" to (scheme.onSurface to scheme.surfaceContainer),
                        "onSurface/surfaceContainerHigh" to (scheme.onSurface to scheme.surfaceContainerHigh),
                        "onSurface/sheet" to (scheme.onSurface to tokens.sheetColorFallback),
                        "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                        "onSurfaceVariant/surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                        "onSurfaceVariant/surfaceContainerHigh" to (scheme.onSurfaceVariant to scheme.surfaceContainerHigh),
                        "primary/surface" to (scheme.primary to scheme.surface),
                        "primary/surfaceContainerHigh" to (scheme.primary to scheme.surfaceContainerHigh),
                        "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                        "secondary/surface" to (scheme.secondary to scheme.surface),
                        "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
                        "tertiary/surface" to (scheme.tertiary to scheme.surface),
                        "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
                        "error/surface" to (scheme.error to scheme.surface),
                        "error/menuContainer" to (scheme.error to tokens.menuContainer),
                        "onError/error" to (scheme.onError to scheme.error),
                        "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                        "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                        "onContainer/container" to (tokens.onContainer to tokens.container),
                        "onContainer/menuContainer" to (tokens.onContainer to tokens.menuContainer),
                        "onContainer/settingsCardContainer" to (tokens.onContainer to tokens.settingsCardContainer),
                        "onHighlightCard/highlightCardContainer" to (tokens.onHighlightCard to tokens.highlightCardContainer),
                        "iconBadge" to (tokens.iconBadgeContent to tokens.iconBadgeContainer),
                        "notificationDot" to (tokens.notificationDotContent to tokens.notificationDotContainer),
                        "monochromeIcon" to (tokens.monochromeIconForeground to tokens.monochromeIconBackground),
                        "drawerContent/sheet" to (tokens.drawerContentColor to tokens.sheetColorFallback),
                        "onWallpaper/labelBacking" to (tokens.onWallpaper to pill),
                        "homeLabel/labelBacking" to (tokens.homeLabelColor to pill),
                        "searchSurface" to (tokens.homeSearchSurface.content to tokens.homeSearchSurface.container),
                        "dockSurface" to (
                            tokens.homeDockSurface.content to
                                if (tokens.homeDockSurface.onWallpaper) pill else tokens.homeDockSurface.container
                            ),
                    )
                    for ((label, pair) in pairs) {
                        val ratio = contrastRatio(pair.first, pair.second)
                        assertTrue(
                            "$tag [$label]: expected contrast >= 7.0, got $ratio",
                            ratio >= WCAG_AAA_CONTRAST,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun minimalDefaultSearchSurfaceIsHairlineTransparentWhileOtherStylesKeepFills() {
        val minimalDark = styleTokens(
            style = LauncherStyle.MINIMAL,
            dark = true,
            wallpaperColorHints = WallpaperColorHints.SUPPORTS_DARK_THEME,
        )
        assertEquals(Color.Transparent, minimalDark.homeSearchSurface.container)
        assertTrue(minimalDark.homeSearchSurface.onWallpaper)
        assertTrue(minimalDark.homeSearchSurface.border != null)
        assertEquals(minimalDark.homeLabelColor, minimalDark.homeSearchSurface.content)

        val minimalOpaque = styleTokens(style = LauncherStyle.MINIMAL, dark = true, opaque = true)
        assertEquals(1f, minimalOpaque.homeSearchSurface.container.alpha, 0f)
        assertFalse(minimalOpaque.homeSearchSurface.onWallpaper)

        for (style in listOf(LauncherStyle.ANDROID, LauncherStyle.GLASS, LauncherStyle.VIVID)) {
            val tokens = styleTokens(style = style, dark = true)
            assertNotEquals("Expected non-transparent search fill for $style", Color.Transparent, tokens.homeSearchSurface.container)
        }
    }
}
