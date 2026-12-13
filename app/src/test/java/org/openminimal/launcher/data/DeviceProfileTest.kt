package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileTest {

    // region orientation policy (B6)

    @Test
    fun phonesStayPortraitByDefaultAndRotateWhenEnabled() {
        for (phoneSw in listOf(320, 360, 390, 412, 599)) {
            assertFalse("sw=$phoneSw is not a large screen", OrientationPolicy.isLargeScreen(phoneSw))
            assertFalse("sw=$phoneSw locked by default", OrientationPolicy.allowsRotation(phoneSw, allowPhoneRotation = false))
            assertEquals(ScreenOrientationLock.PORTRAIT_LOCKED, OrientationPolicy.lockFor(phoneSw, allowPhoneRotation = false))

            assertTrue("sw=$phoneSw rotates when enabled", OrientationPolicy.allowsRotation(phoneSw, allowPhoneRotation = true))
            assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(phoneSw, allowPhoneRotation = true))
        }
    }

    @Test
    fun tabletsAndUnfoldedFoldablesAlwaysAllowRotation() {
        for (largeSw in listOf(600, 674, 720, 800, 1024)) {
            assertTrue("sw=$largeSw is large screen", OrientationPolicy.isLargeScreen(largeSw))
            assertTrue("sw=$largeSw rotates even with phone toggle off", OrientationPolicy.allowsRotation(largeSw, allowPhoneRotation = false))
            assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(largeSw, allowPhoneRotation = false))
            assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(largeSw, allowPhoneRotation = true))
        }
    }

    @Test
    fun unfoldingAndRefoldingUpdatesOrientationPolicy() {
        // Folded cover screen (372dp) -> locked portrait by default
        assertEquals(ScreenOrientationLock.PORTRAIT_LOCKED, OrientationPolicy.lockFor(372, allowPhoneRotation = false))
        // Unfolded inner screen (674dp >= 600dp) -> immediately unlocked, never stuck in portrait
        assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(674, allowPhoneRotation = false))
        // Folded back -> portrait lock restored while user toggle is off
        assertEquals(ScreenOrientationLock.PORTRAIT_LOCKED, OrientationPolicy.lockFor(372, allowPhoneRotation = false))
        // With user toggle on, both folded and unfolded stay unlocked
        assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(372, allowPhoneRotation = true))
        assertEquals(ScreenOrientationLock.UNLOCKED, OrientationPolicy.lockFor(674, allowPhoneRotation = true))
    }

    @Test
    fun effectiveSmallestWidthFallsBackWhenUndefined() {
        assertEquals(412, OrientationPolicy.effectiveSmallestWidthDp(412, 915, 412))
        assertEquals(600, OrientationPolicy.effectiveSmallestWidthDp(0, 960, 600))
        assertEquals(390, OrientationPolicy.effectiveSmallestWidthDp(-1, 844, 390))
    }

    // endregion

    // region phone portrait & phone landscape

    @Test
    fun phonePortraitMatchesClassicHorizontalDockLayout() {
        val settings = LauncherSettings()
        val profile = LauncherDeviceProfile.resolve(
            windowWidthDp = 412f,
            windowHeightDp = 860f,
            smallestWidthDp = 412,
            settings = settings,
            dockCount = 4,
        )
        assertEquals(WindowSizeClass.COMPACT, profile.widthClass)
        assertFalse(profile.isTablet)
        assertFalse(profile.isLandscape)
        assertFalse(profile.isVerticalBarLayout)
        assertEquals(DockPlacement.HORIZONTAL, profile.dockPlacement)
        assertEquals(4, profile.columns)
        assertEquals(5, profile.rows)
        assertEquals(LauncherDeviceProfile.PHONE_HOME_INSET_DP, profile.workspaceHorizontalInsetDp, 0.001f)
        assertEquals(4, profile.drawerColumns)
        assertFalse(profile.verticalHomeTwoPane)
        assertFalse(profile.hotseatIconMatchesWorkspace)
        assertTrue(profile.workspaceIconDp in 28f..54f)
    }

    @Test
    fun phoneLandscapeMovesDockToSideAndKeepsSameGridDimensions() {
        val settings = LauncherSettings()
        val portrait = LauncherDeviceProfile.resolve(412f, 860f, 412, settings, dockCount = 4)
        val landscape = LauncherDeviceProfile.resolve(860f, 390f, 412, settings, dockCount = 4)

        assertFalse(landscape.isTablet)
        assertTrue(landscape.isLandscape)
        assertTrue(landscape.isVerticalBarLayout)
        assertEquals(DockPlacement.VERTICAL_SIDE, landscape.dockPlacement)

        // Same (columns, rows) model so placements are never rewritten by orientation.
        assertEquals(portrait.columns, landscape.columns)
        assertEquals(portrait.rows, landscape.rows)

        // Cell size recomputed from landscape bounds and icons fit inside shorter rows.
        assertTrue(landscape.cellWidthDp > landscape.cellHeightDp)
        assertTrue(landscape.workspaceIconDp >= LauncherDeviceProfile.MIN_ICON_DP)
        assertTrue(landscape.workspaceIconDp <= landscape.cellHeightDp)
        assertTrue(landscape.dockBarWidthDp >= 64f)
        assertTrue(landscape.dockIconDp <= landscape.dockBarWidthDp)

        // Drawer uses more columns in landscape; folder panel caps rows to fit short viewport.
        assertTrue(landscape.drawerColumns > portrait.drawerColumns)
        assertTrue(landscape.folderMaxRows <= 2)

        // Vertical layout uses two-pane with bounded column width in landscape.
        assertTrue(landscape.verticalHomeTwoPane)
        assertTrue(landscape.verticalHomeMaxColumnWidthDp <= LauncherDeviceProfile.VERTICAL_TWO_PANE_LIST_MAX_WIDTH_DP)
    }

    @Test
    fun narrowPhoneColumnCapIsInvariantAcrossOrientation() {
        val settings = LauncherSettings(iconScale = 1.5f, grid = GridLayoutState(columns = 6))
        val portrait = LauncherDeviceProfile.resolve(360f, 780f, 360, settings, dockCount = 4)
        val landscape = LauncherDeviceProfile.resolve(780f, 360f, 360, settings, dockCount = 4)
        assertEquals(portrait.columns, landscape.columns)
        assertTrue(portrait.columns < 6)
    }

    @Test
    fun workspaceColumnsReflectNarrowWindowsAndUserScale() {
        val settings = LauncherSettings(grid = GridLayoutState(columns = 6))
        assertEquals(6, LauncherDeviceProfile.workspaceColumns(520f, 520, settings))
        assertEquals(4, LauncherDeviceProfile.workspaceColumns(360f, 360, settings))
        assertEquals(3, LauncherDeviceProfile.workspaceColumns(360f, 360, settings.copy(iconScale = 1.4f)))
        assertEquals(3, LauncherDeviceProfile.workspaceColumns(360f, 360, settings.copy(textScale = 1.5f)))
        assertEquals(6, LauncherDeviceProfile.workspaceColumns(700f, 700, settings))
    }

    @Test
    fun dockReservesRoomForAnExplicitFolderLabel() {
        val folder = HomeFolder("f1", apps = listOf("a", "b"))
        val grid = GridLayoutState(dock = listOf(folder.key), folders = mapOf(folder.id to folder))
        val defaults = LauncherSettings(grid = grid, appearance = AppearanceSettings(showDockLabels = false))
        val forced = folder.copy(appearance = FolderAppearance(label = FolderLabel.SHOW))
        val withLabel = defaults.copy(grid = grid.copy(folders = mapOf(folder.id to forced)))
        val baseline = LauncherDeviceProfile.resolve(412f, 860f, 412, defaults)
        val labeled = LauncherDeviceProfile.resolve(412f, 860f, 412, withLabel)
        assertTrue(labeled.dockBarHeightDp > baseline.dockBarHeightDp)
    }

    // endregion

    // region 7-inch and 10-inch tablets

    @Test
    fun sevenInchTabletUsesLargerGridCenteredDockAndMatchedHotseatIcons() {
        val settings = LauncherSettings(
            appearance = AppearanceSettings(dockIconScale = 0.8f),
        )
        val portrait = LauncherDeviceProfile.resolve(600f, 920f, 600, settings, dockCount = 4)
        val landscape = LauncherDeviceProfile.resolve(920f, 560f, 600, settings, dockCount = 4)

        for (profile in listOf(portrait, landscape)) {
            assertTrue(profile.isTablet)
            assertFalse(profile.isLargeTablet)
            assertFalse(profile.isVerticalBarLayout)
            assertEquals(DockPlacement.CENTERED_BAR, profile.dockPlacement)
            assertTrue(profile.hotseatIconMatchesWorkspace)
            // Larger grid than phone's 4x5, invariant across orientation.
            assertEquals(5, profile.columns)
            assertEquals(5, profile.rows)
            // Centered dock bar is narrower than workspace for 4 icons; hotseat icon size matches workspace icon size.
            assertTrue(profile.dockBarWidthDp < profile.workspaceWidthDp)
            assertEquals(profile.workspaceIconDp, profile.dockIconDp, 0.001f)
            assertTrue(profile.drawerColumns >= 5)
        }
        assertTrue(landscape.drawerColumns > portrait.drawerColumns)
        assertFalse(portrait.verticalHomeTwoPane)
        assertEquals(LauncherDeviceProfile.VERTICAL_MAX_COLUMN_WIDTH_DP, portrait.verticalHomeMaxColumnWidthDp, 0.001f)
        assertTrue(landscape.verticalHomeTwoPane)
    }

    @Test
    fun tenInchTabletUsesSixColumnGridCenteredDockAndMatchedHotseatIcons() {
        val settings = LauncherSettings()
        val portrait = LauncherDeviceProfile.resolve(800f, 1230f, 800, settings, dockCount = 5)
        val landscape = LauncherDeviceProfile.resolve(1230f, 750f, 800, settings, dockCount = 5)

        for (profile in listOf(portrait, landscape)) {
            assertTrue(profile.isTablet)
            assertTrue(profile.isLargeTablet)
            assertEquals(DockPlacement.CENTERED_BAR, profile.dockPlacement)
            assertTrue(profile.hotseatIconMatchesWorkspace)
            assertEquals(6, profile.columns)
            assertEquals(5, profile.rows)
            assertEquals(profile.workspaceIconDp, profile.dockIconDp, 0.001f)
            assertTrue(profile.dockBarWidthDp < profile.workspaceWidthDp)
            assertTrue(profile.drawerColumns >= 6)
        }
        assertEquals(WindowSizeClass.EXPANDED, landscape.widthClass)
        assertTrue(landscape.workspaceWidthDp <= LauncherDeviceProfile.MAX_TABLET_WORKSPACE_WIDTH_DP)
        assertTrue(landscape.drawerColumns >= portrait.drawerColumns)
    }

    // endregion

    // region foldables (folded vs unfolded)

    @Test
    fun foldedVsUnfoldedFoldableAdaptsPresentationWithoutRewritingPlacements() {
        val settings = LauncherSettings()
        val folded = LauncherDeviceProfile.resolve(372f, 800f, 372, settings, dockCount = 4)
        val unfoldedPortrait = LauncherDeviceProfile.resolve(674f, 800f, 674, settings, dockCount = 4)
        val unfoldedLandscape = LauncherDeviceProfile.resolve(800f, 630f, 674, settings, dockCount = 4)

        assertFalse(folded.isTablet)
        assertEquals(DockPlacement.HORIZONTAL, folded.dockPlacement)
        assertEquals(4, folded.columns)
        assertEquals(5, folded.rows)

        assertTrue(unfoldedPortrait.isTablet)
        assertEquals(DockPlacement.CENTERED_BAR, unfoldedPortrait.dockPlacement)
        assertEquals(5, unfoldedPortrait.columns)
        assertEquals(5, unfoldedPortrait.rows)
        assertEquals(unfoldedPortrait.workspaceIconDp, unfoldedPortrait.dockIconDp, 0.001f)

        assertTrue(unfoldedLandscape.isTablet)
        assertEquals(DockPlacement.CENTERED_BAR, unfoldedLandscape.dockPlacement)
        assertEquals(unfoldedPortrait.columns, unfoldedLandscape.columns)
        assertEquals(unfoldedPortrait.rows, unfoldedLandscape.rows)
        assertEquals(unfoldedLandscape.workspaceIconDp, unfoldedLandscape.dockIconDp, 0.001f)

        // Existing (page, x, y) placements stay at the exact same coordinates when rotating or unfolding.
        val pinned = listOf("a/.A", "b/.B", "c/.C", "d/.D")
        val stored = mapOf(
            "a/.A" to GridCell(0, 0, 0),
            "b/.B" to GridCell(3, 1, 0),
            "c/.C" to GridCell(2, 4, 0),
            "d/.D" to GridCell(1, 2, 1),
        )
        val resolvedFolded = ClassicPlacement.resolve(folded.columns, pinned, stored, emptyList(), folded.rows)
        val resolvedUnfoldedP = ClassicPlacement.resolve(unfoldedPortrait.columns, pinned, stored, emptyList(), unfoldedPortrait.rows)
        val resolvedUnfoldedL = ClassicPlacement.resolve(unfoldedLandscape.columns, pinned, stored, emptyList(), unfoldedLandscape.rows)
        assertEquals(stored, resolvedFolded)
        assertEquals(stored, resolvedUnfoldedP)
        assertEquals(stored, resolvedUnfoldedL)
    }

    @Test
    fun rotatingAnyFormFactorPreservesResolvedPlacements() {
        val settings = LauncherSettings()
        val pairs = listOf(
            // Phone
            LauncherDeviceProfile.resolve(412f, 860f, 412, settings) to
                LauncherDeviceProfile.resolve(860f, 390f, 412, settings),
            // 7" tablet
            LauncherDeviceProfile.resolve(600f, 920f, 600, settings) to
                LauncherDeviceProfile.resolve(920f, 560f, 600, settings),
            // 10" tablet
            LauncherDeviceProfile.resolve(800f, 1230f, 800, settings) to
                LauncherDeviceProfile.resolve(1230f, 750f, 800, settings),
            // Unfolded foldable
            LauncherDeviceProfile.resolve(674f, 800f, 674, settings) to
                LauncherDeviceProfile.resolve(800f, 630f, 674, settings),
        )
        for ((portrait, landscape) in pairs) {
            assertEquals(portrait.columns, landscape.columns)
            assertEquals(portrait.rows, landscape.rows)
            val pinned = listOf("p/.1", "p/.2", "p/.3")
            val stored = mapOf(
                "p/.1" to GridCell(0, 0, 0),
                "p/.2" to GridCell(portrait.columns - 1, portrait.rows - 1, 0),
                "p/.3" to GridCell(1, 2, 1),
            )
            assertEquals(
                ClassicPlacement.resolve(portrait.columns, pinned, stored, emptyList(), portrait.rows),
                ClassicPlacement.resolve(landscape.columns, pinned, stored, emptyList(), landscape.rows),
            )
        }
    }

    // endregion
}
