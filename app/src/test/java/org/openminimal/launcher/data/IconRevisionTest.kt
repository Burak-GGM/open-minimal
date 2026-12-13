package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IconRevisionTest {
    @Test
    fun prefersThePackageUpdateTime() {
        assertEquals(500L, IconRevision.of(500L, 900L))
    }

    @Test
    fun workOnlyAppsFallBackToTheApkModificationTime() {
        assertEquals(900L, IconRevision.of(null, 900L))
        assertEquals(900L, IconRevision.of(0L, 900L))
    }

    @Test
    fun unreadableApkGivesZeroNotNegative() {
        assertEquals(0L, IconRevision.of(null, 0L))
        assertEquals(0L, IconRevision.of(null, -1L))
    }
}
