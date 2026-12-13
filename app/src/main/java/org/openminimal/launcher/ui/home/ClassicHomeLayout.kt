package org.openminimal.launcher.ui.home

import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LayoutMetrics

/**
 * The home's side inset. Our cells are separated by a gap, so the inset is Launcher3's edge plus half a gap: the
 * cell pitch, every cell centre and the dock's edge then match Launcher3's at the default density.
 */
internal const val CLASSIC_HOME_INSET_DP = LauncherDeviceProfile.PHONE_HOME_INSET_DP

/** Launcher3's `workspace_page_indicator_height`. */
internal const val CLASSIC_PAGE_INDICATOR_HEIGHT_DP = 24f
internal const val CLASSIC_DOCK_PAGE_GAP_DP = 16f
internal const val CLASSIC_DOCK_SEARCH_GAP_DP = 30f
internal const val CLASSIC_DOCK_SEARCH_BOTTOM_INSET_DP = 30f

internal fun classicGridGapDp(widthDp: Float, metrics: LayoutMetrics): Float =
    minOf(metrics.spacingDp / 2f, widthDp / (metrics.columns * 2))

/** Extend the equal dock slots by half a grid gap on each side so their centers line up with the cells. */
internal fun classicDockInsetDp(gridGapDp: Float): Float = CLASSIC_HOME_INSET_DP - gridGapDp / 2f

/** Fit a square icon inside its slot, leaving the same 2 dp padding per side as a grid cell. */
internal fun classicDockIconDp(gridIconDp: Float, scale: Float, slotWidthDp: Float): Float =
    (gridIconDp * scale).coerceAtMost((slotWidthDp - 4f).coerceAtLeast(1f))
