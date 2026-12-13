package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSynthesisRequestTest {
    private val mono = IconRenderRequest(treatment = ResolvedIconTreatment.MONOCHROME)

    @Test
    fun synthesisAppliesOnlyToThemedIconsAndFollowsTheSwitch() {
        assertTrue(mono.synthesizesMonochrome)
        assertFalse(mono.copy(synthesizeMonochrome = false).synthesizesMonochrome)
        assertFalse(IconRenderRequest(treatment = ResolvedIconTreatment.NATIVE).synthesizesMonochrome)
    }

    @Test
    fun cacheKeySeparatesThemedIconsWithAndWithoutSynthesis() {
        assertNotEquals(mono.cacheKey("a/.A", 1), mono.copy(synthesizeMonochrome = false).cacheKey("a/.A", 1))
        // Other treatments never render differently for the switch, so they share their cache entries.
        val native = IconRenderRequest(treatment = ResolvedIconTreatment.NATIVE)
        assertEquals(native.cacheKey("a/.A", 1), native.copy(synthesizeMonochrome = false).cacheKey("a/.A", 1))
    }
}
