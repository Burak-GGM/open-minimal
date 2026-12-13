package org.openminimal.launcher.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurPolicyTest {
    private fun available(
        sdk: Int = 31,
        requested: Boolean = true,
        reduced: Boolean = false,
        lowRam: Boolean = false,
        systemEnabled: Boolean = true,
        powerSave: Boolean = false,
    ) = blurAvailable(sdk, requested, reduced, lowRam, systemEnabled, powerSave)

    @Test
    fun platformAndUserGatesApplyToAllBlurPaths() {
        assertTrue(available())
        assertTrue(available(sdk = 37))
        assertFalse(available(sdk = 29))
        assertFalse(available(sdk = 30))
        assertFalse(available(requested = false))
        assertFalse(available(reduced = true))
        assertFalse(available(lowRam = true))
        assertFalse(available(systemEnabled = false))
        assertFalse(available(powerSave = true))
        assertTrue(available()) // system re-enabling blur restores it without changing settings
    }

    @Test
    fun blurPreservesConstantColorAndDoesNotMutateSource() {
        val pixels = IntArray(15) { 0xFF123456.toInt() }
        val before = pixels.copyOf()
        assertArrayEquals(before, blurPixels(pixels, 5, 3, 2))
        assertArrayEquals(before, pixels)
    }

    @Test
    fun blurSoftensEdgesWithClampedBoundsAndOpaquePixels() {
        val pixels = intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), -1, -1, -1)
        val blurred = blurPixels(pixels, 5, 1, 1)
        assertTrue((blurred[1] and 255) in 1..254)
        assertTrue((blurred[2] and 255) in 1..254)
        assertTrue(blurred.all { (it ushr 24) == 255 })
        assertTrue((blurred.first() and 255) < (blurred.last() and 255))
        assertArrayEquals(pixels, blurPixels(pixels, 5, 1, 0))
    }
}
