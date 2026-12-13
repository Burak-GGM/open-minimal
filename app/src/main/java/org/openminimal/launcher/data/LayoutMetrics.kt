package org.openminimal.launcher.data

import kotlin.math.floor

/** Density and size decisions derived from settings, in plain numbers so they are unit-testable. */
data class LayoutMetrics(
    val iconDp: Float,
    val gridLabelSp: Float,
    val listLabelSp: Float,
    val spacingDp: Float,
    val rowPaddingDp: Float,
    val columns: Int,
)

fun Density.factor(): Float = when (this) {
    Density.COMPACT -> 0.8f
    Density.COMFORTABLE -> 1f
    Density.SPACIOUS -> 1.25f
}

/** @param availableWidthDp width of the area holding the grid, used to cap columns at large text/icon sizes. */
fun LauncherSettings.metrics(availableWidthDp: Float): LayoutMetrics {
    val factor = density.factor()
    val icon = BASE_ICON_DP * iconScale
    val minCellWidth = maxOf(icon + 20f, MIN_CELL_DP * textScale)
    val fitting = floor(availableWidthDp / minCellWidth).toInt().coerceAtLeast(2)
    return LayoutMetrics(
        iconDp = icon,
        gridLabelSp = 12.5f * textScale,
        listLabelSp = 16f * textScale,
        spacingDp = 12f * factor,
        rowPaddingDp = 10f * factor,
        columns = grid.columns.coerceAtMost(fitting),
    )
}

/** Metrics for the all-apps drawer grid, supporting 3–7 columns while still reflowing at large text scales. */
fun LauncherSettings.drawerMetrics(availableWidthDp: Float): LayoutMetrics {
    val factor = density.factor()
    val rawIcon = BASE_ICON_DP * appearance.drawerIconScale
    val minCellWidth = maxOf(MIN_DRAWER_CELL_DP, MIN_DRAWER_CELL_DP * textScale)
    val fitting = floor(availableWidthDp / minCellWidth).toInt().coerceAtLeast(2)
    val effectiveColumns = drawer.columns
        .coerceIn(DrawerSettings.MIN_COLUMNS, DrawerSettings.MAX_COLUMNS)
        .coerceAtMost(fitting)
    val cellWidth = availableWidthDp / effectiveColumns
    val fittedIcon = rawIcon.coerceAtMost((cellWidth - 8f).coerceAtLeast(MIN_DRAWER_ICON_DP))
    return LayoutMetrics(
        iconDp = fittedIcon,
        gridLabelSp = 12.5f * textScale,
        listLabelSp = 16f * textScale,
        spacingDp = 12f * factor,
        rowPaddingDp = 10f * factor,
        columns = effectiveColumns,
    )
}

/** Give old defaults the new grid size and retain the size of explicitly customized legacy docks. */
internal fun migrateDockIconScale(oldScale: Float?, gridScale: Float): Float {
    if (oldScale == null || !oldScale.isFinite() || oldScale == 1f) return 1f
    val range = LauncherSettings.MIN_ICON_SCALE..LauncherSettings.MAX_ICON_SCALE
    val previousSize = 48.6f * oldScale.coerceIn(range)
    return (previousSize / (BASE_ICON_DP * gridScale.coerceIn(range))).coerceIn(range)
}

private const val BASE_ICON_DP = 54f
private const val MIN_CELL_DP = 68f
private const val MIN_DRAWER_CELL_DP = 44f
private const val MIN_DRAWER_ICON_DP = 28f
