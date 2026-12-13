package org.openminimal.launcher.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NetworkGateTest {
    @Test
    fun onlineByDefault() {
        assertTrue(LauncherSettings().networkGate().isNetworkAllowed())
        assertTrue(LauncherSettings().webSearchAllowed)
    }

    @Test
    fun offlineModeBlocksGuardedWork() = runBlocking {
        val gate = LauncherSettings(offlineMode = true).networkGate()
        var ran = false
        try {
            gate.guarded { ran = true }
            fail("expected OfflineModeException")
        } catch (expected: OfflineModeException) {
            // expected
        }
        assertFalse(ran)
    }

    @Test
    fun guardedWorkRunsWhenOnline() = runBlocking {
        assertEquals(42, LauncherSettings().networkGate().guarded { 42 })
    }

    @Test
    fun offlineModeOverridesWebSearchHandoff() {
        assertFalse(LauncherSettings(offlineMode = true, webSearchHandoff = true).webSearchAllowed)
        assertFalse(LauncherSettings(offlineMode = false, webSearchHandoff = false).webSearchAllowed)
    }
}
