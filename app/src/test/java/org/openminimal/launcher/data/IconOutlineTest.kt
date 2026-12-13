package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class IconOutlineTest {
    @Test fun squircleFillsBoxAndFollowsTheSymmetricSuperellipse() {
        val points = samples(IconOutline.forShape(ResolvedIconShape.SQUIRCLE))
        assertFillsBox(points)
        for ((x, y) in points) {
            assertEquals(1f, (2f * x - 1f).pow(4) + (2f * y - 1f).pow(4), 0.0015f)
            assertTrue(points.any { (a, b) -> near(a, 1f - x) && near(b, y) })
            assertTrue(points.any { (a, b) -> near(a, y) && near(b, x) })
        }
    }

    @Test fun teardropOnlyTouchesTheBottomRightCornerAndMorphRoundsIt() {
        val shape = ResolvedIconShape.TEARDROP
        val points = samples(IconOutline.forShape(shape))
        assertFillsBox(points)
        assertTrue(points.any { (x, y) -> near(x, 1f) && near(y, 1f) })
        assertTrue(points.none { (x, y) -> (near(x, 0f) || near(y, 0f)) && (near(x, 1f) || near(y, 1f)) })
        val rounded = IconOutline.roundedPanel(280f, 160f, 28f)
        assertEquals(IconOutline.forShape(shape), IconOutline.morph(shape, rounded, 0f))
        val panel = samples(IconOutline.morph(shape, rounded, 1f))
        assertFillsBox(panel)
        assertTrue(panel.none { (x, y) -> near(x, 1f) && near(y, 1f) })
    }

    private fun assertFillsBox(points: List<Pair<Float, Float>>) {
        assertEquals(0f, points.minOf { it.first }, 0.0001f)
        assertEquals(1f, points.maxOf { it.first }, 0.0001f)
        assertEquals(0f, points.minOf { it.second }, 0.0001f)
        assertEquals(1f, points.maxOf { it.second }, 0.0001f)
    }

    private fun samples(curves: List<IconCurve>): List<Pair<Float, Float>> = buildList {
        var x = 0.5f
        var y = 0f
        for (curve in curves) {
            for (step in 0..8) {
                val t = step / 8f
                val u = 1f - t
                fun sample(start: Float, a: Float, b: Float, end: Float) =
                    u.pow(3) * start + 3f * u * u * t * a + 3f * u * t * t * b + t.pow(3) * end
                add(sample(x, curve.control1X, curve.control2X, curve.endX) to
                    sample(y, curve.control1Y, curve.control2Y, curve.endY))
            }
            x = curve.endX
            y = curve.endY
        }
    }

    private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.0001f
}
