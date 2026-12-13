package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import org.openminimal.launcher.data.Density
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.metrics

class ClassicDockLayoutTest {
    @Test
    fun equalDockSlotsAlignWithGappedGridColumnsInBothDirections() {
        for (rtl in listOf(false, true)) {
            for (density in Density.entries) {
                for (columns in 3..6) {
                    val screenWidth = 540f
                    val gridWidth = screenWidth - 2f * CLASSIC_HOME_INSET_DP
                    val settings = LauncherSettings(density = density, grid = GridLayoutState(columns = columns))
                    val gap = classicGridGapDp(gridWidth, settings.metrics(gridWidth))
                    val dockInset = classicDockInsetDp(gap)
                    val dockWidth = screenWidth - 2f * dockInset
                    val gridCellWidth = (gridWidth + gap) / columns - gap
                    for (index in 0 until columns) {
                        val cellLeft = HomeGeometry.cellLeft(GridCell(index, 0), gridWidth, columns, gap, rtl)
                        val gridCenter = CLASSIC_HOME_INSET_DP + cellLeft + gridCellWidth / 2f
                        val boundary = HomeGeometry.dockBoundary(index, dockWidth, columns, rtl)
                        val nextBoundary = HomeGeometry.dockBoundary(index + 1, dockWidth, columns, rtl)
                        assertEquals(gridCenter, dockInset + (boundary + nextBoundary) / 2f, 0.001f)
                        assertEquals(index, HomeGeometry.dockItemCenterAt(gridCenter, dockInset, dockWidth, columns, rtl))
                    }
                }
            }
        }
    }

    @Test
    fun sparseDockSpreadsAcrossTheSameWidth() {
        val inset = classicDockInsetDp(gridGapDp = 6f)
        val width = 400f - 2f * inset
        val leftCenter = inset + width / 6f
        val middleCenter = 200f
        val rightCenter = 400f - leftCenter
        assertEquals(0, HomeGeometry.dockItemCenterAt(leftCenter, inset, width, count = 3, rtl = false))
        assertEquals(1, HomeGeometry.dockItemCenterAt(middleCenter, inset, width, count = 3, rtl = false))
        assertEquals(2, HomeGeometry.dockItemCenterAt(rightCenter, inset, width, count = 3, rtl = false))
        assertEquals(0, HomeGeometry.dockItemCenterAt(rightCenter, inset, width, count = 3, rtl = true))
    }

    @Test
    fun dockIconUsesTheFittedGridSizeAndClampsToNarrowSlots() {
        assertEquals(56f, classicDockIconDp(gridIconDp = 56f, scale = 1f, slotWidthDp = 88f), 0.001f)
        assertEquals(43.2f, classicDockIconDp(gridIconDp = 36f, scale = 1.2f, slotWidthDp = 70f), 0.001f)
        assertEquals(42f, classicDockIconDp(gridIconDp = 56f, scale = 1f, slotWidthDp = 46f), 0.001f)
    }

    @Test
    fun cellCentresMatchLauncher3OnA412dpPhoneAtTheDefaultDensity() {
        val screenWidth = 412f
        val gridWidth = screenWidth - 2f * CLASSIC_HOME_INSET_DP
        val settings = LauncherSettings(grid = GridLayoutState(columns = 4))
        val gap = classicGridGapDp(gridWidth, settings.metrics(gridWidth))
        val cellWidth = (gridWidth + gap) / 4 - gap
        // Launcher3: 8dp margin + 10.77dp cell layout padding per side, no border space.
        val pitch = (screenWidth - 2f * 18.77f) / 4
        for (index in 0 until 4) {
            val ours = CLASSIC_HOME_INSET_DP + HomeGeometry.cellLeft(GridCell(index, 0), gridWidth, 4, gap, false) + cellWidth / 2f
            assertEquals(18.77f + pitch * (index + 0.5f), ours, 0.01f)
        }
        assertEquals(18.77f, classicDockInsetDp(gap), 0.001f)
    }
}
