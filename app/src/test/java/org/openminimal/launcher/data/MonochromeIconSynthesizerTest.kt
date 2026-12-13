package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonochromeIconSynthesizerTest {
    private val tint = 0xFF1A73E8.toInt()
    private val tintRgb = tint and 0x00FFFFFF

    private fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF
    private fun rgbOf(argb: Int): Int = argb and 0x00FFFFFF

    @Test
    fun emptyOrTransparentInputStaysTransparent() {
        val transparent = IntArray(16) { 0x00000000 }
        assertFalse(MonochromeIconSynthesizer.hasVisiblePixels(transparent))
        val out = MonochromeIconSynthesizer.toMonochromePixels(transparent, 4, 4, tint)
        assertTrue(out.all { it == 0 })
        assertEquals(0, MonochromeIconSynthesizer.toMonochromePixels(transparent, 0, 4, tint).size)
    }

    @Test
    fun flatWhiteGlyphOnTransparentPreservesSilhouetteAndAppliesTint() {
        // 4x4 grid with a 2x2 white glyph in the center and transparent border.
        val pixels = IntArray(16) { 0x00000000 }
        for (y in 1..2) for (x in 1..2) pixels[y * 4 + x] = 0xFFFFFFFF.toInt()

        assertTrue(MonochromeIconSynthesizer.hasVisiblePixels(pixels))
        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 4, 4, tint)

        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val p = out[y * 4 + x]
                if (x in 1..2 && y in 1..2) {
                    assertEquals(255, alphaOf(p))
                    assertEquals(tintRgb, rgbOf(p))
                } else {
                    assertEquals(0, alphaOf(p))
                }
            }
        }
    }

    @Test
    fun flatBlackGlyphOnTransparentDoesNotVanish() {
        // 4x4 grid with a 2x2 solid black glyph + one anti-aliased semi-transparent edge pixel.
        val pixels = IntArray(16) { 0x00000000 }
        for (y in 1..2) for (x in 1..2) pixels[y * 4 + x] = 0xFF000000.toInt()
        pixels[1] = 0x80000000.toInt()

        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 4, 4, tint)
        assertEquals(255, alphaOf(out[5]))
        assertEquals(tintRgb, rgbOf(out[5]))
        assertEquals(0x80, alphaOf(out[1]))
        assertEquals(tintRgb, rgbOf(out[1]))
        assertEquals(0, alphaOf(out[0]))
    }

    @Test
    fun fullBleedDarkBackgroundWithWhiteSymbolExtractsWhiteSymbol() {
        val darkBlue = 0xFF102080.toInt()
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(16) { darkBlue }
        for (y in 1..2) for (x in 1..2) pixels[y * 4 + x] = white

        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 4, 4, tint)
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val p = out[y * 4 + x]
                if (x in 1..2 && y in 1..2) {
                    assertEquals(255, alphaOf(p))
                    assertEquals(tintRgb, rgbOf(p))
                } else {
                    assertEquals(0, alphaOf(p))
                }
            }
        }
    }

    @Test
    fun fullBleedWhiteBackgroundWithDarkSymbolExtractsDarkSymbol() {
        val white = 0xFFFFFFFF.toInt()
        val charcoal = 0xFF202020.toInt()
        val pixels = IntArray(16) { white }
        for (y in 1..2) for (x in 1..2) pixels[y * 4 + x] = charcoal

        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 4, 4, tint)
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val p = out[y * 4 + x]
                if (x in 1..2 && y in 1..2) {
                    assertEquals(255, alphaOf(p))
                    assertEquals(tintRgb, rgbOf(p))
                } else {
                    assertEquals(0, alphaOf(p))
                }
            }
        }
    }

    @Test
    fun multiToneIsolatedGraphicExtractsHighContrastSymbol() {
        // 5x5 grid: transparent outer ring, medium-dark 3x3 badge, single white center dot.
        val badge = 0xFF2E7D32.toInt()
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(25) { 0x00000000 }
        for (y in 1..3) for (x in 1..3) pixels[y * 5 + x] = badge
        pixels[2 * 5 + 2] = white

        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 5, 5, tint)
        assertEquals(0, alphaOf(out[0]))
        assertEquals(0, alphaOf(out[1 * 5 + 1]))
        assertEquals(255, alphaOf(out[2 * 5 + 2]))
        assertEquals(tintRgb, rgbOf(out[2 * 5 + 2]))
    }

    @Test
    fun uniformFullBleedColorDoesNotThrowOrDivideByZero() {
        val pixels = IntArray(16) { 0xFF4080C0.toInt() }
        val out = MonochromeIconSynthesizer.toMonochromePixels(pixels, 4, 4, tint)
        assertEquals(16, out.size)
        assertTrue(out.all { it == 0 })
    }
}
