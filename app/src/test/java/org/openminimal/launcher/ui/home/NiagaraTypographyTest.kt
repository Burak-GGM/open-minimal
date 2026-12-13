package org.openminimal.launcher.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.VerticalLayoutState
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.ui.theme.styleTokens

class NiagaraTypographyTest {

    @Test
    fun iconsOnMetricsStayUnchanged() {
        val baseSp = 16f
        assertEquals(24f, NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.FAVORITE, showIcons = true), 0.001f)
        assertEquals(24f * FOLDER_APP_TEXT_FACTOR, NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.FOLDER_APP, showIcons = true), 0.001f)
        assertEquals(20f, NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.BROWSE, showIcons = true), 0.001f)

        val favSpec = NiagaraMetrics.labelSpec(24f, NiagaraRowRole.FAVORITE, showIcons = true, baseWeight = FontWeight.Normal, contrastBoost = false)
        assertEquals(FontWeight.Light, favSpec.fontWeight)
        assertEquals(24f * 1.15f, favSpec.lineHeightSp, 0.001f)
        assertNull(favSpec.letterSpacingSp)

        val browseSpec = NiagaraMetrics.labelSpec(20f, NiagaraRowRole.BROWSE, showIcons = true, baseWeight = FontWeight.Normal, contrastBoost = false)
        assertEquals(FontWeight.Light, browseSpec.fontWeight)
        assertNull(browseSpec.letterSpacingSp)

        assertEquals(48f, NiagaraMetrics.minRowHeightDp(NiagaraRowRole.FAVORITE, showIcons = true), 0.001f)
        assertEquals(48f, NiagaraMetrics.minRowHeightDp(NiagaraRowRole.BROWSE, showIcons = true), 0.001f)
    }

    @Test
    fun iconsOffEstablishesHeroFavoriteVsBrowseTypographyHierarchy() {
        val baseSp = 16f
        val favSp = NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.FAVORITE, showIcons = false)
        val folderAppSp = NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.FOLDER_APP, showIcons = false)
        val browseSp = NiagaraMetrics.labelSp(baseSp, NiagaraRowRole.BROWSE, showIcons = false)

        assertTrue(favSp > folderAppSp)
        assertTrue(folderAppSp > browseSp)
        assertEquals(26f, favSp, 0.001f)
        assertEquals(19f, browseSp, 0.001f)

        // Minimal/Android baseWeight Normal: hero favorites stay Light while A-Z browse keeps Normal weight.
        val favSpec = NiagaraMetrics.labelSpec(favSp, NiagaraRowRole.FAVORITE, showIcons = false, baseWeight = FontWeight.Normal, contrastBoost = false)
        val browseSpec = NiagaraMetrics.labelSpec(browseSp, NiagaraRowRole.BROWSE, showIcons = false, baseWeight = FontWeight.Normal, contrastBoost = false)
        assertEquals(FontWeight.Light, favSpec.fontWeight)
        assertEquals(FontWeight.Normal, browseSpec.fontWeight)
        assertTrue(favSpec.letterSpacingSp!! < 0f)
        assertTrue(browseSpec.letterSpacingSp!! > 0f)
        assertTrue(favSpec.lineHeightSp > favSpec.fontSizeSp)
        assertTrue(browseSpec.lineHeightSp > browseSpec.fontSizeSp)

        // Contrast boost avoids Light strokes on all roles.
        val boostedFav = NiagaraMetrics.labelSpec(favSp, NiagaraRowRole.FAVORITE, showIcons = false, baseWeight = FontWeight.Normal, contrastBoost = true)
        assertEquals(FontWeight.Normal, boostedFav.fontWeight)

        // Styles with heavier base weights (Glass Medium, Vivid SemiBold) preserve them.
        val glassFav = NiagaraMetrics.labelSpec(favSp, NiagaraRowRole.FAVORITE, showIcons = false, baseWeight = FontWeight.Medium, contrastBoost = false)
        val vividBrowse = NiagaraMetrics.labelSpec(browseSp, NiagaraRowRole.BROWSE, showIcons = false, baseWeight = FontWeight.SemiBold, contrastBoost = false)
        assertEquals(FontWeight.Medium, glassFav.fontWeight)
        assertEquals(FontWeight.SemiBold, vividBrowse.fontWeight)
    }

    @Test
    fun iconsOffRowPitchAndFolderIconRulesKeepAlignmentConsistent() {
        assertEquals(52f, NiagaraMetrics.minRowHeightDp(NiagaraRowRole.FAVORITE, showIcons = false), 0.001f)
        assertEquals(48f, NiagaraMetrics.minRowHeightDp(NiagaraRowRole.FOLDER_APP, showIcons = false), 0.001f)
        assertEquals(48f, NiagaraMetrics.minRowHeightDp(NiagaraRowRole.BROWSE, showIcons = false), 0.001f)

        // Icons-on always shows folder icons.
        assertTrue(NiagaraMetrics.shouldShowFolderIcon(showIcons = true, folderLabel = FolderLabel.AUTO))
        assertTrue(NiagaraMetrics.shouldShowFolderIcon(showIcons = true, folderLabel = FolderLabel.SHOW))
        assertTrue(NiagaraMetrics.shouldShowFolderIcon(showIcons = true, folderLabel = FolderLabel.HIDE))

        // Icons-off only shows a folder icon when the label itself is hidden (so the row never vanishes).
        assertFalse(NiagaraMetrics.shouldShowFolderIcon(showIcons = false, folderLabel = FolderLabel.AUTO))
        assertFalse(NiagaraMetrics.shouldShowFolderIcon(showIcons = false, folderLabel = FolderLabel.SHOW))
        assertTrue(NiagaraMetrics.shouldShowFolderIcon(showIcons = false, folderLabel = FolderLabel.HIDE))
    }

    @Test
    fun inlineNotificationCountAndWallpaperAwareAccentColors() {
        assertEquals("1", NiagaraMetrics.formatInlineNotificationCount(1))
        assertEquals("99", NiagaraMetrics.formatInlineNotificationCount(99))
        assertEquals("99+", NiagaraMetrics.formatInlineNotificationCount(100))

        // Minimal dark theme on a bright wallpaper (WallpaperColors.HINT_SUPPORTS_DARK_TEXT = 1):
        // default monochrome primary is near-white, so the dot/header switches to wallpaper-aware dark ink.
        val minimalDarkOnLightWallpaper = styleTokens(
            style = LauncherStyle.MINIMAL,
            dark = true,
            wallpaperColorHints = 1,
        )
        assertEquals(
            minimalDarkOnLightWallpaper.homeLabelColor,
            NiagaraMetrics.textOnlyAccentColor(minimalDarkOnLightWallpaper, minimalDarkOnLightWallpaper.notificationDotContainer),
        )

        // Minimal with an explicit chromatic accent keeps that accent.
        val minimalTeal = styleTokens(
            style = LauncherStyle.MINIMAL,
            dark = true,
            appearance = AppearanceSettings(accentColor = AccentColor.TEAL),
            wallpaperColorHints = 1,
        )
        assertEquals(
            minimalTeal.notificationDotContainer,
            NiagaraMetrics.textOnlyAccentColor(minimalTeal, minimalTeal.notificationDotContainer),
        )

        // Contrast boost always uses homeLabelColor (guaranteed >= 7:1 against the label backing pill).
        val boosted = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = true,
            contrastBoost = true,
            wallpaperColorHints = 1,
        )
        assertEquals(
            boosted.homeLabelColor,
            NiagaraMetrics.textOnlyAccentColor(boosted, Color.Magenta),
        )
    }

    @Test
    fun effectiveTextAlignmentOnlyAppliesWhenIconsAreHidden() {
        val centered = VerticalLayoutState(
            showIcons = true,
            showIconsInMinimal = false,
            textAlignment = VerticalTextAlignment.CENTER,
        )
        assertEquals(VerticalTextAlignment.START, centered.effectiveTextAlignment(LauncherStyle.ANDROID))
        assertEquals(VerticalTextAlignment.CENTER, centered.effectiveTextAlignment(LauncherStyle.MINIMAL))

        val androidTextOnly = centered.copy(showIcons = false, textAlignment = VerticalTextAlignment.END)
        assertEquals(VerticalTextAlignment.END, androidTextOnly.effectiveTextAlignment(LauncherStyle.ANDROID))

        val minimalWithIcons = centered.copy(showIconsInMinimal = true, textAlignment = VerticalTextAlignment.END)
        assertEquals(VerticalTextAlignment.START, minimalWithIcons.effectiveTextAlignment(LauncherStyle.MINIMAL))
    }
}
