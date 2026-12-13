package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPreviewSizingTest {
    private val grid = WidgetGridSpec(columns = 4, cellWidthDp = 80f, cellHeightDp = 100f, spacingDp = 8f, rows = 5)

    @Test
    fun previewIsLaidOutAtTheWidgetsOwnSize() {
        assertEquals(WidgetSizeDp(344f, 208f), WidgetPreviewSizing.layoutSize(WidgetSpan(4, 2), grid))
        assertEquals(WidgetSizeDp(80f, 100f), WidgetPreviewSizing.layoutSize(WidgetSpan(1, 1), grid))
    }

    @Test
    fun fitScaleShrinksToTheTighterSideAndNeverEnlarges() {
        // Width bound: 344 wide into 300.
        assertEquals(300f / 344f, WidgetPreviewSizing.fitScale(344f, 208f, 300f, 220f), 1e-6f)
        // Height bound: a tall 2 x 5 widget into a 220dp-high box.
        assertEquals(220f / 532f, WidgetPreviewSizing.fitScale(168f, 532f, 300f, 220f), 1e-6f)
        // Already fits: drawn at its real size, not blown up.
        assertEquals(1f, WidgetPreviewSizing.fitScale(80f, 100f, 300f, 220f), 0f)
    }

    @Test
    fun fitScaleKeepsTheAspectRatio() {
        val scale = WidgetPreviewSizing.fitScale(344f, 208f, 300f, 220f)
        assertEquals(344f / 208f, (344f * scale) / (208f * scale), 1e-4f)
    }

    @Test
    fun fitScaleHandlesDegenerateSizes() {
        assertEquals(1f, WidgetPreviewSizing.fitScale(0f, 100f, 300f, 220f), 0f)
        assertEquals(0f, WidgetPreviewSizing.fitScale(100f, 100f, 0f, 220f), 0f)
    }

    @Test
    fun rasterSizeFitsTheBoxWithTheImagesAspectRatio() {
        // A wide 1000 x 500 preview into a 600 x 600 box keeps 2:1.
        assertEquals(600 to 300, WidgetPreviewSizing.rasterSize(1000, 500, 600, 600, 256))
        // Small images are not enlarged.
        assertEquals(120 to 80, WidgetPreviewSizing.rasterSize(120, 80, 600, 600, 256))
    }

    @Test
    fun rasterSizeFallsBackForDrawablesWithoutIntrinsicSize() {
        assertEquals(256 to 256, WidgetPreviewSizing.rasterSize(-1, -1, 600, 600, 256))
        assertEquals(100 to 100, WidgetPreviewSizing.rasterSize(0, 0, 100, 400, 256))
        assertEquals(1 to 1, WidgetPreviewSizing.rasterSize(10, 10, 0, 0, 256))
    }

    @Test
    fun grabOffsetScalesTheHoldPointUpToTheFullWidget() {
        // Held 20px right of the centre of a half-size preview: 40px right on the full ghost.
        assertEquals(40f to -10f, WidgetPreviewSizing.grabOffset(20f, -5f, 0.5f, 400f, 200f))
    }

    @Test
    fun grabOffsetStaysOnTheGhost() {
        assertEquals(200f to -100f, WidgetPreviewSizing.grabOffset(500f, -500f, 0.5f, 400f, 200f))
        // A broken scale is treated as unscaled rather than dividing by zero.
        assertEquals(10f to 10f, WidgetPreviewSizing.grabOffset(10f, 10f, 0f, 400f, 200f))
    }
}
