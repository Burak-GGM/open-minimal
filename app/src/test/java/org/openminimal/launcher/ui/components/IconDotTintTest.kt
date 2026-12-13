package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconDotTintTest {
    private val red = 0xFFE53935.toInt()
    private val blue = 0xFF1E88E5.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val grey = 0xFF808080.toInt()
    private val transparent = 0x00FF0000

    private fun image(size: Int, pick: (x: Int, y: Int) -> Int) = IntArray(size * size) { pick(it % size, it / size) }

    @Test
    fun picksTheDominantHueOverWhiteBackground() {
        // A mostly white tile with a large red mark and a small blue one: red wins.
        val pixels = image(48) { x, y -> when { y < 24 && x < 36 -> red; y > 40 && x < 8 -> blue; else -> white } }
        assertEquals(red, IconDotTint.dominantColor(pixels, 48, 48))
    }

    @Test
    fun greyOrTransparentIconsKeepTheStyleDot() {
        assertNull(IconDotTint.dominantColor(image(48) { _, _ -> grey }, 48, 48))
        assertNull(IconDotTint.dominantColor(image(48) { _, _ -> transparent }, 48, 48))
        assertNull(IconDotTint.dominantColor(IntArray(0), 0, 0))
        assertNull(IconDotTint.dominantColor(IntArray(3), 2, 2))
    }

    @Test
    fun contentColorReadsOnTheDot() {
        assertEquals(0xFF000000.toInt(), IconDotTint.contentColorFor(0xFFFFEB3B.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), IconDotTint.contentColorFor(0xFF1A237E.toInt()))
    }

    @Test
    fun hsvMatchesThePlatform() {
        val hsv = FloatArray(3)
        IconDotTint.rgbToHsv(0xFFFF0000.toInt(), hsv)
        assertEquals(0f, hsv[0], 0.01f)
        assertEquals(1f, hsv[1], 0.01f)
        IconDotTint.rgbToHsv(0xFF0000FF.toInt(), hsv)
        assertEquals(240f, hsv[0], 0.01f)
        IconDotTint.rgbToHsv(0xFFFF00FF.toInt(), hsv)
        assertEquals(300f, hsv[0], 0.01f)
        IconDotTint.rgbToHsv(grey, hsv)
        assertEquals(0f, hsv[1], 0.01f)
        assertEquals(0.5f, hsv[2], 0.01f)
    }
}
