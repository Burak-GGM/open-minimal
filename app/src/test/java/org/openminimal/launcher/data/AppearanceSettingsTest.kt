package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceSettingsTest {

    @Test
    fun blurDefaultsFollowGlassButExplicitOverridesSurviveStyles() {
        val defaults = AppearanceSettings()
        for (style in LauncherStyle.entries) {
            assertEquals(style == LauncherStyle.GLASS, defaults.blurRequested(style))
            assertTrue(defaults.copy(blurEnabled = true).blurRequested(style))
            assertFalse(defaults.copy(blurEnabled = false).blurRequested(style))
        }
        assertEquals(BlurStrength.MEDIUM, defaults.blurStrength)
        assertEquals(listOf(12, 18, 24), BlurStrength.entries.map { it.radiusDp })
    }

    @Test
    fun defaultsMatchStockAndroidExpectations() {
        val defaults = AppearanceSettings()
        assertEquals(IconTreatment.STYLE, defaults.iconTreatment)
        assertEquals(IconShape.STYLE, defaults.iconShape)
        assertEquals(SurfaceStyle.STYLE, defaults.dockSurface)
        assertEquals(SurfaceStyle.STYLE, defaults.searchSurface)
        assertTrue(defaults.showDock)
        assertFalse(defaults.showDockLabels)
        assertEquals(DockPosition.BOTTOM, defaults.dockPosition)
        assertEquals(BottomBarOrder.DOCK_ABOVE_SEARCH, defaults.bottomBarOrder)
        assertEquals(AppearanceSettings.DEFAULT_DOCK_MAX_ICONS, defaults.dockMaxIcons)
        assertEquals(5, defaults.dockMaxIcons)
        assertEquals(5, LauncherSettings().effectiveDockMaxIcons())
        assertTrue(defaults.barsShareEdge)
        assertEquals(SearchBarPosition.BOTTOM, defaults.searchBarPosition)
        assertEquals(SearchBarCorner.STYLE, defaults.searchBarCorner)
        assertTrue(defaults.showSearchBar)
        assertEquals(1f, defaults.drawerIconScale, 0f)
        assertTrue(defaults.showDrawerLabels)
        assertEquals(LabelColor.AUTO, defaults.labelColor)
        assertTrue(defaults.labelShadow)
        assertFalse(defaults.homeTextOnly)
        assertEquals(LauncherFont.SYSTEM, defaults.font)
        assertEquals(AccentColor.STYLE, defaults.accentColor)
        assertNull(defaults.dockBackgroundOpacity)
        assertNull(defaults.dockCornerRadiusDp)
        assertEquals(1f, defaults.dockIconScale, 0f)
        assertFalse(defaults.isCustomized)

        assertEquals(ResolvedIconTreatment.NATIVE, defaults.resolveIconTreatment(LauncherStyle.ANDROID))
        assertEquals(ResolvedIconShape.SYSTEM, defaults.resolveIconShape(LauncherStyle.ANDROID))
    }

    @Test
    fun gestureAndGeneralDefaultsMatchStockBehavior() {
        val settings = LauncherSettings()
        assertFalse(settings.hideStatusBar)
        assertEquals(DoubleTapAction.NONE, settings.gestures.doubleTap)
        assertEquals(SwipeDownAction.NONE, settings.gestures.swipeDown)
        assertEquals(SwipeUpAction.OPEN_DRAWER, settings.gestures.swipeUp)
        assertEquals(HorizontalSwipeAction.NONE, settings.gestures.verticalSwipeLeft)
        assertEquals(HorizontalSwipeAction.NONE, settings.gestures.verticalSwipeRight)
        assertFalse(settings.gestures.isCustomized)
        assertEquals(8, AccentColor.SWATCHES.size)
    }

    @Test
    fun showSearchBarCompatibilityTracksSearchBarPosition() {
        assertTrue(AppearanceSettings(searchBarPosition = SearchBarPosition.BOTTOM).showSearchBar)
        assertTrue(AppearanceSettings(searchBarPosition = SearchBarPosition.TOP).showSearchBar)
        assertFalse(AppearanceSettings(searchBarPosition = SearchBarPosition.HIDDEN).showSearchBar)
    }

    @Test
    fun styleDefaultResolvesPerBaseStyle() {
        val defaults = AppearanceSettings()
        assertEquals(ResolvedIconTreatment.MONOCHROME, defaults.resolveIconTreatment(LauncherStyle.MINIMAL))
        assertEquals(ResolvedIconTreatment.STYLED, defaults.resolveIconTreatment(LauncherStyle.GLASS))
        assertEquals(ResolvedIconTreatment.STYLED, defaults.resolveIconTreatment(LauncherStyle.VIVID))

        assertEquals(ResolvedIconShape.ROUNDED_SQUARE, defaults.resolveIconShape(LauncherStyle.MINIMAL))
        assertEquals(ResolvedIconShape.SQUIRCLE, defaults.resolveIconShape(LauncherStyle.GLASS))
        assertEquals(ResolvedIconShape.CIRCLE, defaults.resolveIconShape(LauncherStyle.VIVID))
    }

    @Test
    fun explicitOverridesPersistAcrossEveryBaseStyle() {
        val custom = AppearanceSettings(
            iconTreatment = IconTreatment.MONOCHROME,
            iconShape = IconShape.SQUARE,
            dockSurface = SurfaceStyle.SOLID,
            searchSurface = SurfaceStyle.TRANSPARENT,
            showDock = false,
            showDockLabels = true,
            searchBarPosition = SearchBarPosition.HIDDEN,
            searchBarCorner = SearchBarCorner.SQUARE,
            drawerIconScale = 1.2f,
            showDrawerLabels = false,
            labelColor = LabelColor.ACCENT,
            labelShadow = false,
            homeTextOnly = true,
            font = LauncherFont.MONOSPACE,
            accentColor = AccentColor.TEAL,
            dockBackgroundOpacity = 0.4f,
            dockCornerRadiusDp = 12,
            dockIconScale = 0.85f,
        )
        assertTrue(custom.isCustomized)
        assertFalse(custom.showSearchBar)
        for (style in LauncherStyle.entries) {
            assertEquals(ResolvedIconTreatment.MONOCHROME, custom.resolveIconTreatment(style))
            assertEquals(ResolvedIconShape.SQUARE, custom.resolveIconShape(style))
        }
    }

    @Test
    fun normalizationClampsOutOfRangeAppearanceValues() {
        val clamped = AppearanceSettings(
            dockMaxIcons = 99,
            drawerIconScale = 3f,
            dockIconScale = 0.2f,
            dockBackgroundOpacity = 1.8f,
            dockCornerRadiusDp = 99,
        ).normalized()
        assertEquals(AppearanceSettings.MAX_DOCK_MAX_ICONS, clamped.dockMaxIcons)
        assertEquals(LauncherSettings.MAX_ICON_SCALE, clamped.drawerIconScale, 0f)
        assertEquals(LauncherSettings.MIN_ICON_SCALE, clamped.dockIconScale, 0f)
        assertEquals(1f, clamped.dockBackgroundOpacity!!, 0f)
        assertEquals(AppearanceSettings.MAX_DOCK_CORNER_DP, clamped.dockCornerRadiusDp)

        val lowClamped = AppearanceSettings(
            dockMaxIcons = 1,
            dockBackgroundOpacity = -0.4f,
            dockCornerRadiusDp = -5,
        ).normalized()
        assertEquals(AppearanceSettings.MIN_DOCK_MAX_ICONS, lowClamped.dockMaxIcons)
        assertEquals(0f, lowClamped.dockBackgroundOpacity!!, 0f)
        assertEquals(AppearanceSettings.MIN_DOCK_CORNER_DP, lowClamped.dockCornerRadiusDp)
    }

    @Test
    fun homeBarOrderingCoversPositionVisibilityAndSwap() {
        val defaultBars = AppearanceSettings()
        assertEquals(emptyList<HomeBar>(), defaultBars.topHomeBars())
        assertEquals(listOf(HomeBar.DOCK, HomeBar.SEARCH), defaultBars.bottomHomeBars())
        assertTrue(defaultBars.barsShareEdge)

        val searchAboveDock = AppearanceSettings(bottomBarOrder = BottomBarOrder.SEARCH_ABOVE_DOCK)
        assertEquals(emptyList<HomeBar>(), searchAboveDock.topHomeBars())
        assertEquals(listOf(HomeBar.SEARCH, HomeBar.DOCK), searchAboveDock.bottomHomeBars())

        val dockTopSearchBottom = AppearanceSettings(
            dockPosition = DockPosition.TOP,
            searchBarPosition = SearchBarPosition.BOTTOM,
        )
        assertEquals(listOf(HomeBar.DOCK), dockTopSearchBottom.topHomeBars())
        assertEquals(listOf(HomeBar.SEARCH), dockTopSearchBottom.bottomHomeBars())
        assertFalse(dockTopSearchBottom.barsShareEdge)

        val bothTopSwapped = AppearanceSettings(
            dockPosition = DockPosition.TOP,
            searchBarPosition = SearchBarPosition.TOP,
            bottomBarOrder = BottomBarOrder.SEARCH_ABOVE_DOCK,
        )
        assertEquals(listOf(HomeBar.SEARCH, HomeBar.DOCK), bothTopSwapped.topHomeBars())
        assertEquals(emptyList<HomeBar>(), bothTopSwapped.bottomHomeBars())
        assertTrue(bothTopSwapped.barsShareEdge)

        val bothHidden = AppearanceSettings(showDock = false, searchBarPosition = SearchBarPosition.HIDDEN)
        assertEquals(emptyList<HomeBar>(), bothHidden.topHomeBars())
        assertEquals(emptyList<HomeBar>(), bothHidden.bottomHomeBars())
        assertFalse(bothHidden.barsShareEdge)
    }

    @Test
    fun nativeOverrideWorksAcrossAllStyles() {
        val native = AppearanceSettings(iconTreatment = IconTreatment.NATIVE, iconShape = IconShape.SYSTEM)
        for (style in LauncherStyle.entries) {
            assertEquals(ResolvedIconTreatment.NATIVE, native.resolveIconTreatment(style))
            assertEquals(ResolvedIconShape.SYSTEM, native.resolveIconShape(style))
        }
    }

    @Test
    fun iconRenderRequestCacheKeyReflectsRelevantParameters() {
        val nativeKey = IconRenderRequest(ResolvedIconTreatment.NATIVE, ResolvedIconShape.SYSTEM, 1, 2).cacheKey("a/.A", 1)
        val nativeDifferentPalette = IconRenderRequest(ResolvedIconTreatment.NATIVE, ResolvedIconShape.SYSTEM, 9, 8).cacheKey("a/.A", 1)
        assertEquals(nativeKey, nativeDifferentPalette)

        val circleKey = IconRenderRequest(ResolvedIconTreatment.NATIVE, ResolvedIconShape.CIRCLE, 1, 2).cacheKey("a/.A", 1)
        assertNotEquals(nativeKey, circleKey)

        val monoLight = IconRenderRequest(ResolvedIconTreatment.MONOCHROME, ResolvedIconShape.SYSTEM, 0xFF111111.toInt(), 0xFFFFFFFF.toInt()).cacheKey("a/.A", 1)
        val monoDark = IconRenderRequest(ResolvedIconTreatment.MONOCHROME, ResolvedIconShape.SYSTEM, 0xFF222222.toInt(), 0xFFEEEEEE.toInt()).cacheKey("a/.A", 1)
        assertNotEquals(monoLight, monoDark)
        assertNotEquals(nativeKey, monoLight)
    }
}
