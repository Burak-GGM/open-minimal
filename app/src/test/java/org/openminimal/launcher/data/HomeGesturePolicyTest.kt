package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGesturePolicyTest {
    private fun tap(
        action: DoubleTapAction,
        busy: Boolean = false,
        connected: Boolean = false,
        explained: Boolean = false,
    ) = HomeGesturePolicy.doubleTap(action, busy, connected, explained)

    @Test
    fun doubleTapRunsTheChosenAction() {
        assertEquals(HomeGestureResult.NOTHING, tap(DoubleTapAction.NONE))
        assertEquals(HomeGestureResult.OPEN_DRAWER, tap(DoubleTapAction.OPEN_DRAWER))
        assertEquals(HomeGestureResult.OPEN_SETTINGS, tap(DoubleTapAction.OPEN_SETTINGS))
        assertEquals(HomeGestureResult.OPEN_NOTIFICATIONS, tap(DoubleTapAction.OPEN_NOTIFICATIONS))
    }

    @Test
    fun busyHomeIgnoresEveryDoubleTap() {
        DoubleTapAction.entries.forEach {
            assertEquals(HomeGestureResult.NOTHING, tap(it, busy = true, connected = true))
        }
    }

    @Test
    fun lockScreenNeedsTheServiceAndExplainsOnlyOnce() {
        assertEquals(HomeGestureResult.LOCK_SCREEN, tap(DoubleTapAction.LOCK_SCREEN, connected = true))
        assertEquals(HomeGestureResult.LOCK_SCREEN, tap(DoubleTapAction.LOCK_SCREEN, connected = true, explained = true))
        assertEquals(HomeGestureResult.EXPLAIN_LOCK_ACCESS, tap(DoubleTapAction.LOCK_SCREEN))
        // After the one-time sheet the gesture stays quiet instead of nagging.
        assertEquals(HomeGestureResult.NOTHING, tap(DoubleTapAction.LOCK_SCREEN, explained = true))
    }

    @Test
    fun otherActionsNeverAskForLockAccess() {
        DoubleTapAction.entries.filter { it != DoubleTapAction.LOCK_SCREEN }.forEach {
            assertTrue(tap(it) != HomeGestureResult.EXPLAIN_LOCK_ACCESS)
        }
    }

    @Test
    fun swipeDownMapsEachAction() {
        assertEquals(HomeGestureResult.NOTHING, HomeGesturePolicy.swipeDown(SwipeDownAction.NONE))
        assertEquals(HomeGestureResult.OPEN_NOTIFICATIONS, HomeGesturePolicy.swipeDown(SwipeDownAction.OPEN_NOTIFICATIONS))
        assertEquals(HomeGestureResult.OPEN_SEARCH, HomeGesturePolicy.swipeDown(SwipeDownAction.OPEN_SEARCH))
    }

    @Test
    fun horizontalSwipeMapsEachActionAndStaysQuietWhenHomeIsBusy() {
        assertEquals(HomeGestureResult.NOTHING, HomeGesturePolicy.horizontalSwipe(HorizontalSwipeAction.NONE, homeBusy = false))
        assertEquals(HomeGestureResult.OPEN_DRAWER, HomeGesturePolicy.horizontalSwipe(HorizontalSwipeAction.OPEN_DRAWER, homeBusy = false))
        assertEquals(HomeGestureResult.OPEN_SEARCH, HomeGesturePolicy.horizontalSwipe(HorizontalSwipeAction.OPEN_SEARCH, homeBusy = false))
        assertEquals(HomeGestureResult.OPEN_NOTIFICATIONS, HomeGesturePolicy.horizontalSwipe(HorizontalSwipeAction.OPEN_NOTIFICATIONS, homeBusy = false))
        assertEquals(HomeGestureResult.OPEN_SETTINGS, HomeGesturePolicy.horizontalSwipe(HorizontalSwipeAction.OPEN_SETTINGS, homeBusy = false))
        HorizontalSwipeAction.entries.forEach {
            assertEquals(HomeGestureResult.NOTHING, HomeGesturePolicy.horizontalSwipe(it, homeBusy = true))
        }
    }

    @Test
    fun detectsTheAccessibilityServiceInTheEnabledSetting() {
        val cls = "org.openminimal.launcher.system.LauncherAccessibilityService"
        val pkg = "org.openminimal.launcher.dev"
        val full = "com.other/com.other.Service:$pkg/$cls"
        assertTrue(HomeGesturePolicy.isServiceEnabledInSetting(full, pkg, cls))
        assertTrue(HomeGesturePolicy.isServiceEnabledInSetting("$pkg/$cls", pkg, cls))
        assertFalse(HomeGesturePolicy.isServiceEnabledInSetting("com.other/com.other.Service", pkg, cls))
        assertFalse(HomeGesturePolicy.isServiceEnabledInSetting("org.openminimal.launcher/$cls", pkg, cls))
        assertFalse(HomeGesturePolicy.isServiceEnabledInSetting(null, pkg, cls))
        assertFalse(HomeGesturePolicy.isServiceEnabledInSetting("", pkg, cls))
    }
}
