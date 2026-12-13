/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License, Version 2.0 (DeviceProfile.java, InvariantDeviceProfile.java,
 * res/xml/device_profiles.xml). See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.data

import kotlin.math.floor

/** Android window size class bucket along one axis (compact < 600 dp, medium 600–839 dp, expanded >= 840 dp). */
enum class WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        const val MEDIUM_MIN_DP = 600f
        const val EXPANDED_MIN_DP = 840f

        fun fromDp(dp: Float): WindowSizeClass = when {
            dp >= EXPANDED_MIN_DP -> EXPANDED
            dp >= MEDIUM_MIN_DP -> MEDIUM
            else -> COMPACT
        }
    }
}

/**
 * Where the Classic Grid dock (hotseat) sits on screen, matching Launcher3's `DeviceProfile`:
 * - [HORIZONTAL]: phone portrait, full workspace-aligned bar.
 * - [VERTICAL_SIDE]: phone landscape (`isVerticalBarLayout`), vertical bar on the trailing edge.
 * - [CENTERED_BAR]: tablet / unfolded foldable (`sw >= 600dp`), centered horizontal bar whose icons match workspace size.
 */
enum class DockPlacement {
    HORIZONTAL,
    VERTICAL_SIDE,
    CENTERED_BAR,
}

/** Activity orientation policy result, kept free of Android framework constants so it is pure JVM unit-testable. */
enum class ScreenOrientationLock {
    /** Follow system auto-rotate / sensor policy (`SCREEN_ORIENTATION_UNSPECIFIED`). */
    UNLOCKED,
    /** Lock to natural portrait orientation (`SCREEN_ORIENTATION_NOSENSOR`). */
    PORTRAIT_LOCKED,
}

/**
 * Pure orientation policy matching Pixel Launcher / Lawnchair (B6 & G22):
 * - Compact screens (`smallestWidthDp < 600`) lock to portrait unless [allowPhoneRotation] is enabled.
 * - Large screens (`smallestWidthDp >= 600`, tablets and unfolded foldables) always allow rotation.
 */
object OrientationPolicy {
    /** Android `sw600dp` large-screen / tablet / unfolded-foldable threshold. */
    const val LARGE_SCREEN_MIN_DP = 600

    /**
     * Resolves the effective smallest width in dp from a `Configuration`, falling back to
     * `min(screenWidthDp, screenHeightDp)` when `smallestScreenWidthDp` is undefined (`<= 0`).
     */
    fun effectiveSmallestWidthDp(
        smallestScreenWidthDp: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Int = if (smallestScreenWidthDp > 0) {
        smallestScreenWidthDp
    } else {
        minOf(screenWidthDp, screenHeightDp).coerceAtLeast(0)
    }

    fun isLargeScreen(smallestWidthDp: Int): Boolean = smallestWidthDp >= LARGE_SCREEN_MIN_DP

    fun allowsRotation(smallestWidthDp: Int, allowPhoneRotation: Boolean): Boolean =
        isLargeScreen(smallestWidthDp) || allowPhoneRotation

    fun lockFor(smallestWidthDp: Int, allowPhoneRotation: Boolean): ScreenOrientationLock =
        if (allowsRotation(smallestWidthDp, allowPhoneRotation)) {
            ScreenOrientationLock.UNLOCKED
        } else {
            ScreenOrientationLock.PORTRAIT_LOCKED
        }
}

/**
 * Resolved per-window presentation geometry adapted from Launcher3's `DeviceProfile` and `InvariantDeviceProfile`.
 *
 * Key invariants:
 * 1. Workspace `(columns, rows)` depend on the device's smallest width and settings — never on portrait vs. landscape —
 *    so rotating a phone, tablet, or unfolded foldable never rewrites or reflows `(page, x, y)` placements.
 * 2. Phone landscape (`!isTablet && isLandscape`) moves the dock to the side ([DockPlacement.VERTICAL_SIDE]).
 * 3. Tablets (`smallestWidthDp >= 600`) use a larger workspace grid (5x5 on 7"/unfolded, 6x5 on 10"+),
 *    a centered dock bar ([DockPlacement.CENTERED_BAR]), and hotseat icons the same size as workspace icons.
 * 4. All-apps drawer columns scale up on wide/landscape screens; folder grid rows cap to fit short screens.
 */
data class LauncherDeviceProfile(
    val windowWidthDp: Float,
    val windowHeightDp: Float,
    val smallestWidthDp: Int,
    val widthClass: WindowSizeClass,
    val heightClass: WindowSizeClass,
    val isTablet: Boolean,
    val isLargeTablet: Boolean,
    val isLandscape: Boolean,
    val isVerticalBarLayout: Boolean,
    val dockPlacement: DockPlacement,
    val columns: Int,
    val rows: Int,
    val preferredIconDp: Float,
    val workspaceHorizontalInsetDp: Float,
    val workspaceWidthDp: Float,
    val workspaceHeightDp: Float,
    val pageIndicatorHeightDp: Float,
    val gridGapDp: Float,
    val cellWidthDp: Float,
    val cellHeightDp: Float,
    val workspaceIconDp: Float,
    val gridLabelSp: Float,
    val listLabelSp: Float,
    val spacingDp: Float,
    val rowPaddingDp: Float,
    val hotseatIconMatchesWorkspace: Boolean,
    val dockIconDp: Float,
    val dockBarWidthDp: Float,
    val dockBarHeightDp: Float,
    val searchBarMaxWidthDp: Float,
    val topPaddingDp: Float,
    val bottomPaddingDp: Float,
    val dockPageGapDp: Float,
    val dockSearchGapDp: Float,
    val drawerColumns: Int,
    val drawerIconDp: Float,
    val folderMaxColumns: Int,
    val folderMaxRows: Int,
    val verticalHomeTwoPane: Boolean,
    val verticalHomeMaxColumnWidthDp: Float,
    val settingsMaxWidthDp: Float,
) {
    companion object {
        /** 10-inch tablet threshold matching Launcher3's large-tablet / Pixel Tablet `6x5` bucket. */
        const val LARGE_TABLET_MIN_DP = 720

        /** Launcher3 phone workspace edge: `dynamic_grid_left_right_margin` (8dp) + `cell_layout_padding` (10.77dp). */
        const val PHONE_WORKSPACE_EDGE_DP = 8f + 10.77f
        const val PHONE_DEFAULT_GRID_GAP_DP = 6f
        const val PHONE_HOME_INSET_DP = PHONE_WORKSPACE_EDGE_DP + PHONE_DEFAULT_GRID_GAP_DP / 2f

        const val PHONE_BASE_ICON_DP = 54f
        const val TABLET_COMPACT_BASE_ICON_DP = 58f
        const val TABLET_LARGE_BASE_ICON_DP = 60f

        const val MIN_ICON_DP = 28f
        const val MIN_CELL_DP = 68f
        const val MIN_DRAWER_CELL_DP = 44f
        const val MIN_DRAWER_ICON_DP = 28f
        const val MAX_ADAPTIVE_DRAWER_COLUMNS = 8

        const val MAX_TABLET_WORKSPACE_WIDTH_DP = 920f
        const val MAX_TABLET_SEARCH_WIDTH_DP = 560f
        const val VERTICAL_TWO_PANE_MIN_WIDTH_DP = 560f
        const val VERTICAL_MAX_COLUMN_WIDTH_DP = 600f
        const val VERTICAL_TWO_PANE_LIST_MAX_WIDTH_DP = 520f
        const val SETTINGS_MAX_WIDTH_DP = 640f

        private const val SEARCH_BAR_HEIGHT_DP = 52f
        private const val COMPACT_SEARCH_BAR_HEIGHT_DP = 48f
        private const val SIDE_DOCK_OUTER_PAD_DP = 8f

        /**
         * Resolves a [LauncherDeviceProfile] for a safe-area viewport of [windowWidthDp] x [windowHeightDp]
         * on a device with [smallestWidthDp].
         */
        fun resolve(
            windowWidthDp: Float,
            windowHeightDp: Float,
            smallestWidthDp: Int,
            settings: LauncherSettings,
            dockCount: Int = settings.grid.dock.size,
            fontScale: Float = 1f,
            dockOnWallpaper: Boolean = true,
        ): LauncherDeviceProfile {
            val width = windowWidthDp.coerceAtLeast(1f)
            val height = windowHeightDp.coerceAtLeast(1f)
            val sw = if (smallestWidthDp > 0) smallestWidthDp else minOf(width, height).toInt().coerceAtLeast(1)
            val safeFontScale = fontScale.coerceIn(0.5f, 2.5f)

            val isTablet = OrientationPolicy.isLargeScreen(sw)
            val isLargeTablet = sw >= LARGE_TABLET_MIN_DP
            val isLandscape = width > height
            val isVerticalBarLayout = !isTablet && isLandscape
            val widthClass = WindowSizeClass.fromDp(width)
            val heightClass = WindowSizeClass.fromDp(height)
            val dockPlacement = when {
                isVerticalBarLayout -> DockPlacement.VERTICAL_SIDE
                isTablet -> DockPlacement.CENTERED_BAR
                else -> DockPlacement.HORIZONTAL
            }

            val factor = settings.density.factor()
            val baseIconDp = when {
                isLargeTablet -> TABLET_LARGE_BASE_ICON_DP
                isTablet -> TABLET_COMPACT_BASE_ICON_DP
                else -> PHONE_BASE_ICON_DP
            }
            val preferredIconDp = baseIconDp * settings.iconScale
            val gridLabelSp = 12.5f * settings.textScale
            val listLabelSp = 16f * settings.textScale
            val spacingDp = 12f * factor
            val rowPaddingDp = 10f * factor

            // Columns and rows depend only on device smallest width and settings — never on orientation —
            // so rotating a device never rewrites or reflows (page, x, y) placements.
            val columns = workspaceColumns(width, sw, settings)
            val rows = if (isTablet) maxOf(settings.grid.rows, 5).coerceAtMost(GridLayoutState.MAX_ROWS)
                else settings.grid.rows

            val appearance = settings.appearance
            val topBars = appearance.topHomeBars()
            val bottomBars = appearance.bottomHomeBars()
            val effectiveDockSlots = dockCount.coerceIn(1, settings.effectiveDockMaxIcons())

            val labelHeightFull = gridLabelSp * 2.4f * safeFontScale
            val labelHeightSingle = gridLabelSp * 1.35f * safeFontScale
            val showWorkspaceLabels = settings.grid.showLabels || settings.grid.hasForcedFolderLabel(settings.grid.pinned)
            val forceDockLabel = settings.grid.hasForcedFolderLabel(settings.grid.dock)
            val dockLabelBlock = if (appearance.showDockLabels || forceDockLabel) gridLabelSp * 1.4f * safeFontScale else 0f
            val dockVerticalPad = if (dockOnWallpaper) 4f else rowPaddingDp + 2f

            val workspaceHorizontalInsetDp: Float
            val workspaceWidthDp: Float
            val workspaceHeightDp: Float
            val pageIndicatorHeightDp: Float
            val gridGapDp: Float
            val cellWidthDp: Float
            val cellHeightDp: Float
            val workspaceIconDp: Float
            val dockIconDp: Float
            val dockBarWidthDp: Float
            val dockBarHeightDp: Float
            val searchBarMaxWidthDp: Float
            val topPaddingDp: Float
            val bottomPaddingDp: Float
            val dockPageGapDp: Float
            val dockSearchGapDp: Float

            when (dockPlacement) {
                DockPlacement.HORIZONTAL -> {
                    workspaceHorizontalInsetDp = PHONE_HOME_INSET_DP
                    workspaceWidthDp = (width - 2f * workspaceHorizontalInsetDp).coerceAtLeast(1f)
                    gridGapDp = minOf(spacingDp / 2f, workspaceWidthDp / (columns * 2))
                    pageIndicatorHeightDp = 24f
                    topPaddingDp = 12f
                    dockPageGapDp = if (HomeBar.DOCK in bottomBars) 16f else 0f
                    dockSearchGapDp = if (bottomBars.size == 2) 30f else 0f
                    bottomPaddingDp = if (bottomBars.size == 2) 30f else 12f

                    val dockInset = PHONE_HOME_INSET_DP - gridGapDp / 2f
                    dockBarWidthDp = (width - 2f * dockInset).coerceAtLeast(1f)
                    val preferredDockIcon = preferredIconDp * appearance.dockIconScale
                    dockBarHeightDp = if (appearance.showDock) {
                        maxOf(48f, preferredDockIcon + dockLabelBlock) + 2f * dockVerticalPad
                    } else {
                        0f
                    }
                    val barsHeight = barStackHeight(topBars, dockBarHeightDp, SEARCH_BAR_HEIGHT_DP, 8f) +
                        barStackHeight(bottomBars, dockBarHeightDp, SEARCH_BAR_HEIGHT_DP, dockSearchGapDp)
                    workspaceHeightDp = (height - topPaddingDp - bottomPaddingDp - dockPageGapDp - pageIndicatorHeightDp - barsHeight)
                        .coerceAtLeast(rows.toFloat())
                    cellWidthDp = ((workspaceWidthDp - gridGapDp * (columns - 1)) / columns).coerceAtLeast(1f)
                    cellHeightDp = ((workspaceHeightDp - gridGapDp * (rows - 1)) / rows).coerceAtLeast(1f)
                    workspaceIconDp = fitWorkspaceIconDp(
                        preferredIconDp = preferredIconDp,
                        cellWidthDp = cellWidthDp,
                        cellHeightDp = cellHeightDp,
                        showLabels = showWorkspaceLabels,
                        labelHeightFullDp = labelHeightFull,
                        labelHeightSingleDp = labelHeightSingle,
                    )
                    val slotWidth = dockBarWidthDp / effectiveDockSlots
                    dockIconDp = (workspaceIconDp * appearance.dockIconScale)
                        .coerceAtMost((slotWidth - 4f).coerceAtLeast(1f))
                    searchBarMaxWidthDp = workspaceWidthDp
                }

                DockPlacement.VERTICAL_SIDE -> {
                    topPaddingDp = 6f
                    bottomPaddingDp = 6f
                    pageIndicatorHeightDp = 16f
                    dockPageGapDp = 0f
                    dockSearchGapDp = 0f

                    val searchReserve = if (appearance.showSearchBar) COMPACT_SEARCH_BAR_HEIGHT_DP + 6f else 0f
                    workspaceHeightDp = (height - topPaddingDp - bottomPaddingDp - searchReserve - pageIndicatorHeightDp)
                        .coerceAtLeast(rows.toFloat())
                    val verticalGap = minOf(spacingDp / 3f, 4f)
                    cellHeightDp = ((workspaceHeightDp - verticalGap * (rows - 1)) / rows).coerceAtLeast(1f)

                    // First estimate workspace icon from cell height so the side dock bar sizes proportionally.
                    val heightFittedIcon = fitWorkspaceIconDp(
                        preferredIconDp = preferredIconDp,
                        cellWidthDp = width / columns,
                        cellHeightDp = cellHeightDp,
                        showLabels = showWorkspaceLabels,
                        labelHeightFullDp = labelHeightFull,
                        labelHeightSingleDp = labelHeightSingle,
                    )
                    dockBarHeightDp = (height - 16f).coerceAtLeast(1f)
                    val sideSlotHeight = dockBarHeightDp / effectiveDockSlots
                    val sideIconLimit = if (forceDockLabel) {
                        (sideSlotHeight - 8f - dockLabelBlock).coerceAtLeast(1f)
                    } else {
                        (sideSlotHeight - 8f).coerceAtLeast(MIN_ICON_DP)
                    }
                    val rawSideDockIcon = (heightFittedIcon * appearance.dockIconScale)
                        .coerceAtMost(sideIconLimit)
                        .coerceAtMost(56f)
                    dockBarWidthDp = if (appearance.showDock) maxOf(64f, rawSideDockIcon + 20f) else 0f

                    workspaceHorizontalInsetDp = 16f
                    val dockOccupiedWidth = if (appearance.showDock) dockBarWidthDp + SIDE_DOCK_OUTER_PAD_DP else 0f
                    workspaceWidthDp = (width - dockOccupiedWidth - 2f * workspaceHorizontalInsetDp).coerceAtLeast(1f)
                    gridGapDp = minOf(spacingDp / 2f, workspaceWidthDp / (columns * 2), 6f)
                    cellWidthDp = ((workspaceWidthDp - gridGapDp * (columns - 1)) / columns).coerceAtLeast(1f)
                    workspaceIconDp = fitWorkspaceIconDp(
                        preferredIconDp = preferredIconDp,
                        cellWidthDp = cellWidthDp,
                        cellHeightDp = cellHeightDp,
                        showLabels = showWorkspaceLabels,
                        labelHeightFullDp = labelHeightFull,
                        labelHeightSingleDp = labelHeightSingle,
                    )
                    dockIconDp = (workspaceIconDp * appearance.dockIconScale)
                        .coerceAtMost(sideIconLimit)
                        .coerceAtMost((dockBarWidthDp - 12f).coerceAtLeast(MIN_ICON_DP))
                    searchBarMaxWidthDp = minOf(workspaceWidthDp, MAX_TABLET_SEARCH_WIDTH_DP)
                }

                DockPlacement.CENTERED_BAR -> {
                    val minSideInset = if (isLargeTablet) 40f else 28f
                    workspaceWidthDp = (width - 2f * minSideInset)
                        .coerceAtMost(MAX_TABLET_WORKSPACE_WIDTH_DP)
                        .coerceAtLeast(1f)
                    workspaceHorizontalInsetDp = ((width - workspaceWidthDp) / 2f).coerceAtLeast(minSideInset)
                    gridGapDp = minOf(spacingDp * 0.75f, workspaceWidthDp / (columns * 2))

                    topPaddingDp = if (isLandscape) 8f else 16f
                    pageIndicatorHeightDp = if (isLandscape) 20f else 24f
                    dockPageGapDp = if (HomeBar.DOCK in bottomBars) (if (isLandscape) 8f else 16f) else 0f
                    dockSearchGapDp = if (bottomBars.size == 2) (if (isLandscape) 10f else 20f) else 0f
                    bottomPaddingDp = if (isLandscape) 10f else 20f

                    dockBarHeightDp = if (appearance.showDock) {
                        maxOf(56f, preferredIconDp + dockLabelBlock) + 2f * dockVerticalPad
                    } else {
                        0f
                    }
                    val barsHeight = barStackHeight(topBars, dockBarHeightDp, SEARCH_BAR_HEIGHT_DP, 8f) +
                        barStackHeight(bottomBars, dockBarHeightDp, SEARCH_BAR_HEIGHT_DP, dockSearchGapDp)
                    workspaceHeightDp = (height - topPaddingDp - bottomPaddingDp - dockPageGapDp - pageIndicatorHeightDp - barsHeight)
                        .coerceAtLeast(rows.toFloat())
                    cellWidthDp = ((workspaceWidthDp - gridGapDp * (columns - 1)) / columns).coerceAtLeast(1f)
                    cellHeightDp = ((workspaceHeightDp - gridGapDp * (rows - 1)) / rows).coerceAtLeast(1f)
                    workspaceIconDp = fitWorkspaceIconDp(
                        preferredIconDp = preferredIconDp,
                        cellWidthDp = cellWidthDp,
                        cellHeightDp = cellHeightDp,
                        showLabels = showWorkspaceLabels,
                        labelHeightFullDp = labelHeightFull,
                        labelHeightSingleDp = labelHeightSingle,
                    )
                    // Launcher3 tablet rule: centered dock bar with hotseat icons the same size as workspace icons.
                    val barPadding = 16f
                    val slotPitch = (workspaceIconDp + 28f * factor).coerceAtLeast(workspaceIconDp + 16f)
                    val desiredBarWidth = effectiveDockSlots * slotPitch + 2f * barPadding
                    val minBarWidth = minOf(workspaceWidthDp, effectiveDockSlots * (workspaceIconDp + 8f) + 2f * barPadding)
                    dockBarWidthDp = desiredBarWidth.coerceIn(minBarWidth, workspaceWidthDp)
                    val slotWidth = ((dockBarWidthDp - 2f * barPadding) / effectiveDockSlots).coerceAtLeast(1f)
                    dockIconDp = workspaceIconDp.coerceAtMost((slotWidth - 4f).coerceAtLeast(1f))
                    searchBarMaxWidthDp = minOf(workspaceWidthDp, MAX_TABLET_SEARCH_WIDTH_DP)
                }
            }

            val drawerGridWidthDp = (width - 32f).coerceAtMost(MAX_TABLET_WORKSPACE_WIDTH_DP).coerceAtLeast(120f)
            val drawer = resolveDrawerGrid(drawerGridWidthDp, settings, isTablet)

            // Folder max rows adapt to short landscape screens using comfortable folder cell height so
            // open folders never cram or clip off screen (falling back to 5x2 pages in compact landscape).
            val folderAvailHeight = (height - 32f - 16f - 56f).coerceAtLeast(72f)
            val minFolderCellHeight = preferredIconDp + labelHeightSingle + 28f
            val folderMaxRows = floor(folderAvailHeight / minFolderCellHeight).toInt().coerceIn(1, 4)
            val folderMaxColumns = if (width >= 600f && folderMaxRows <= 2) 5 else 4

            val verticalTwoPane = isLandscape && width >= VERTICAL_TWO_PANE_MIN_WIDTH_DP
            val verticalMaxColumn = when {
                verticalTwoPane -> VERTICAL_TWO_PANE_LIST_MAX_WIDTH_DP
                width >= VERTICAL_MAX_COLUMN_WIDTH_DP -> VERTICAL_MAX_COLUMN_WIDTH_DP
                else -> width
            }

            return LauncherDeviceProfile(
                windowWidthDp = width,
                windowHeightDp = height,
                smallestWidthDp = sw,
                widthClass = widthClass,
                heightClass = heightClass,
                isTablet = isTablet,
                isLargeTablet = isLargeTablet,
                isLandscape = isLandscape,
                isVerticalBarLayout = isVerticalBarLayout,
                dockPlacement = dockPlacement,
                columns = columns,
                rows = rows,
                preferredIconDp = preferredIconDp,
                workspaceHorizontalInsetDp = workspaceHorizontalInsetDp,
                workspaceWidthDp = workspaceWidthDp,
                workspaceHeightDp = workspaceHeightDp,
                pageIndicatorHeightDp = pageIndicatorHeightDp,
                gridGapDp = gridGapDp,
                cellWidthDp = cellWidthDp,
                cellHeightDp = cellHeightDp,
                workspaceIconDp = workspaceIconDp,
                gridLabelSp = gridLabelSp,
                listLabelSp = listLabelSp,
                spacingDp = spacingDp,
                rowPaddingDp = rowPaddingDp,
                hotseatIconMatchesWorkspace = isTablet,
                dockIconDp = dockIconDp,
                dockBarWidthDp = dockBarWidthDp,
                dockBarHeightDp = dockBarHeightDp,
                searchBarMaxWidthDp = searchBarMaxWidthDp,
                topPaddingDp = topPaddingDp,
                bottomPaddingDp = bottomPaddingDp,
                dockPageGapDp = dockPageGapDp,
                dockSearchGapDp = dockSearchGapDp,
                drawerColumns = drawer.columns,
                drawerIconDp = drawer.iconDp,
                folderMaxColumns = folderMaxColumns,
                folderMaxRows = folderMaxRows,
                verticalHomeTwoPane = verticalTwoPane,
                verticalHomeMaxColumnWidthDp = verticalMaxColumn,
                settingsMaxWidthDp = SETTINGS_MAX_WIDTH_DP,
            )
        }

        internal fun workspaceColumns(widthDp: Float, smallestWidthDp: Int, settings: LauncherSettings): Int {
            if (OrientationPolicy.isLargeScreen(smallestWidthDp)) {
                val tabletBase = if (smallestWidthDp >= LARGE_TABLET_MIN_DP) 6 else 5
                return maxOf(settings.grid.columns, tabletBase).coerceAtMost(GridLayoutState.MAX_COLUMNS)
            }
            val portraitWidth = (minOf(widthDp, smallestWidthDp.toFloat()) - 2f * PHONE_HOME_INSET_DP).coerceAtLeast(120f)
            val preferredIconDp = PHONE_BASE_ICON_DP * settings.iconScale
            val minCellWidth = maxOf(preferredIconDp + 20f, MIN_CELL_DP * settings.textScale)
            val fitting = floor(portraitWidth / minCellWidth).toInt().coerceAtLeast(2)
            return settings.grid.columns.coerceAtMost(fitting)
        }

        /**
         * Adaptive all-apps drawer columns & icon size for [availableWidthDp]:
         * - Compact portrait widths honor the user's `drawer.columns` (3–7, capped if too narrow).
         * - Wide screens (phone landscape, tablets, unfolded foldables >= 540 dp) expand columns up to
         *   [MAX_ADAPTIVE_DRAWER_COLUMNS] so apps make good use of the wider viewport.
         */
        fun resolveDrawerGrid(
            availableWidthDp: Float,
            settings: LauncherSettings,
            isTablet: Boolean = false,
        ): LayoutMetrics {
            val width = availableWidthDp.coerceAtLeast(1f)
            val factor = settings.density.factor()
            val baseIcon = if (isTablet) TABLET_COMPACT_BASE_ICON_DP else PHONE_BASE_ICON_DP
            val rawIcon = baseIcon * settings.appearance.drawerIconScale
            val minCellWidth = maxOf(MIN_DRAWER_CELL_DP, MIN_DRAWER_CELL_DP * settings.textScale)
            val fitting = floor(width / minCellWidth).toInt().coerceAtLeast(2)
            val userCols = settings.drawer.columns.coerceIn(DrawerSettings.MIN_COLUMNS, DrawerSettings.MAX_COLUMNS)
            val effectiveColumns = if (width >= WIDE_DRAWER_MIN_WIDTH_DP) {
                val targetCellDp = 120f * settings.textScale.coerceAtLeast(1f)
                val adaptive = floor(width / targetCellDp).toInt().coerceIn(5, MAX_ADAPTIVE_DRAWER_COLUMNS)
                maxOf(userCols, adaptive).coerceAtMost(fitting)
            } else {
                userCols.coerceAtMost(fitting)
            }
            val cellWidth = width / effectiveColumns
            val fittedIcon = rawIcon.coerceAtMost((cellWidth - 8f).coerceAtLeast(MIN_DRAWER_ICON_DP))
            return LayoutMetrics(
                iconDp = fittedIcon,
                gridLabelSp = 12.5f * settings.textScale,
                listLabelSp = 16f * settings.textScale,
                spacingDp = 12f * factor,
                rowPaddingDp = 10f * factor,
                columns = effectiveColumns,
            )
        }

        /** Fits a workspace icon cleanly inside a single cell without clipping labels on short landscape rows. */
        internal fun fitWorkspaceIconDp(
            preferredIconDp: Float,
            cellWidthDp: Float,
            cellHeightDp: Float,
            showLabels: Boolean,
            labelHeightFullDp: Float,
            labelHeightSingleDp: Float,
        ): Float {
            val widthBound = (cellWidthDp - 4f).coerceAtLeast(1f)
            val labelSpace = when {
                !showLabels -> 0f
                cellHeightDp < COMPACT_CELL_HEIGHT_DP -> labelHeightSingleDp + 4f
                else -> labelHeightFullDp + 8f
            }
            val verticalPad = if (cellHeightDp < COMPACT_CELL_HEIGHT_DP) 4f else 12f
            val heightBound = (cellHeightDp - labelSpace - verticalPad).coerceAtLeast(MIN_ICON_DP)
            return preferredIconDp
                .coerceAtMost(widthBound)
                .coerceAtMost(heightBound)
                .coerceAtMost((cellHeightDp - 4f).coerceAtLeast(1f))
        }

        private fun barStackHeight(bars: List<HomeBar>, dockHeight: Float, searchHeight: Float, gapBetween: Float): Float {
            if (bars.isEmpty()) return 0f
            var total = 0f
            bars.forEachIndexed { index, bar ->
                if (index > 0) total += gapBetween
                total += when (bar) {
                    HomeBar.DOCK -> dockHeight
                    HomeBar.SEARCH -> searchHeight
                }
            }
            return total
        }

        private const val WIDE_DRAWER_MIN_WIDTH_DP = 540f
        internal const val COMPACT_CELL_HEIGHT_DP = 76f
    }
}
