package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutMetricsTest {
    @Test
    fun densityScalesSpacingOnly() {
        val compact = LauncherSettings(density = Density.COMPACT).metrics(400f)
        val spacious = LauncherSettings(density = Density.SPACIOUS).metrics(400f)
        assertTrue(compact.spacingDp < spacious.spacingDp)
        assertEquals(compact.iconDp, spacious.iconDp, 0f)
    }

    @Test
    fun iconAndTextScalesAreApplied() {
        val base = LauncherSettings().metrics(400f)
        val big = LauncherSettings(iconScale = 1.5f, textScale = 1.5f).metrics(400f)
        assertEquals(base.iconDp * 1.5f, big.iconDp, 0.001f)
        assertEquals(base.gridLabelSp * 1.5f, big.gridLabelSp, 0.001f)
        assertEquals(base.listLabelSp * 1.5f, big.listLabelSp, 0.001f)
    }

    @Test
    fun requestedColumnsAreHonoredWhenTheyFit() {
        assertEquals(4, LauncherSettings().metrics(400f).columns)
    }

    @Test
    fun columnsAreCappedWhenCellsWouldBeTooNarrow() {
        val settings = LauncherSettings(iconScale = 1.5f, grid = GridLayoutState(columns = 6))
        val metrics = settings.metrics(360f)
        assertTrue("got ${metrics.columns}", metrics.columns < 6)
        assertTrue(metrics.columns >= 2)
    }
}
