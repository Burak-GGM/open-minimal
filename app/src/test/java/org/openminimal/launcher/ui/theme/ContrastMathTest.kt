package org.openminimal.launcher.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastMathTest {

    @Test
    fun relativeLuminanceMatchesWcagReferenceValues() {
        assertEquals(0f, relativeLuminance(Color.Black), 0.0001f)
        assertEquals(1f, relativeLuminance(Color.White), 0.0001f)
        assertEquals(0.2126f, relativeLuminance(Color.Red), 0.0005f)
        assertEquals(0.7152f, relativeLuminance(Color.Green), 0.0005f)
        assertEquals(0.0722f, relativeLuminance(Color.Blue), 0.0005f)
        // Low-intensity sRGB linear segment (channel <= 0.04045): 10/255 = 0.0392156 -> / 12.92 = 0.003035.
        assertEquals(0.003035f, relativeLuminance(Color(0xFF0A0A0A)), 0.0002f)
    }

    @Test
    fun contrastRatioMatchesKnownWcagPairs() {
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.01f)
        assertEquals(21f, contrastRatio(Color.White, Color.Black), 0.01f)
        assertEquals(1f, contrastRatio(Color(0xFF4F46E5), Color(0xFF4F46E5)), 0.001f)
        // #767676 on #FFFFFF is the textbook WCAG AA boundary (~4.54:1).
        assertEquals(4.54f, contrastRatio(Color(0xFF767676), Color.White), 0.05f)
        // Translucent foreground over background lowers effective contrast compared to opaque.
        assertTrue(
            contrastRatio(Color.White.copy(alpha = 0.5f), Color.Black) <
                contrastRatio(Color.White, Color.Black),
        )
    }

    @Test
    fun boostContrastPreservesAlreadyCompliantColorsAndPushesLowContrastOnesToAaa() {
        // Already >= 7:1: untouched.
        val highContrast = Color(0xFF111114)
        assertEquals(highContrast, boostContrast(highContrast, Color.White, WCAG_AAA_CONTRAST))

        // Muted gray on dark surface gets pushed lighter until >= 7:1.
        val darkSurface = Color(0xFF141218)
        val mutedOnDark = Color(0xFF77727D)
        assertTrue(contrastRatio(mutedOnDark, darkSurface) < WCAG_AAA_CONTRAST)
        val boostedOnDark = boostContrast(mutedOnDark, darkSurface, WCAG_AAA_CONTRAST)
        assertTrue(contrastRatio(boostedOnDark, darkSurface) >= WCAG_AAA_CONTRAST)
        assertTrue(relativeLuminance(boostedOnDark) > relativeLuminance(mutedOnDark))

        // Muted violet on light surface gets pushed darker until >= 7:1 while keeping its violet tint.
        val lightSurface = Color(0xFFFEF7FF)
        val violet = Color(0xFF7C3AED)
        assertTrue(contrastRatio(violet, lightSurface) < WCAG_AAA_CONTRAST)
        val boostedViolet = boostContrast(violet, lightSurface, WCAG_AAA_CONTRAST)
        assertTrue(contrastRatio(boostedViolet, lightSurface) >= WCAG_AAA_CONTRAST)
        assertTrue("Violet hue should remain blue-dominant over green", boostedViolet.blue > boostedViolet.green)

        // Wrong-side foreground (dark gray on black) flips to the light side and reaches >= 7:1.
        val wrongSide = boostContrast(Color(0xFF222222), Color.Black, WCAG_AAA_CONTRAST)
        assertTrue(contrastRatio(wrongSide, Color.Black) >= WCAG_AAA_CONTRAST)
    }

    @Test
    fun boostContrastAgainstAllSatisfiesEveryBackground() {
        val darkSurfaces = listOf(Color(0xFF0A0A0B), Color(0xFF1B1B1E), Color(0xFF36343B))
        val boosted = boostContrastAgainstAll(Color(0xFF888890), darkSurfaces, WCAG_AAA_CONTRAST)
        for (surface in darkSurfaces) {
            assertTrue(
                "Expected >= 7:1 against $surface, got ${contrastRatio(boosted, surface)}",
                contrastRatio(boosted, surface) >= WCAG_AAA_CONTRAST,
            )
        }
    }

    @Test
    fun boostSurfacePairHandlesMidToneBackgroundWhereNeitherPureWhiteNorBlackReaches7To1() {
        // #7C3AED has luminance ~0.134: contrast with White is ~5.71 and with Black is ~3.68.
        val midViolet = Color(0xFF7C3AED)
        assertTrue(contrastRatio(Color.White, midViolet) < WCAG_AAA_CONTRAST)
        assertTrue(contrastRatio(Color.Black, midViolet) < WCAG_AAA_CONTRAST)

        val (fg, bg) = boostSurfacePair(Color.White, midViolet, preferDarkBackground = true, minRatio = WCAG_AAA_CONTRAST)
        assertTrue(
            "Expected >= 7:1 after surface pair boost, got ${contrastRatio(fg, bg)}",
            contrastRatio(fg, bg) >= WCAG_AAA_CONTRAST,
        )
    }
}
