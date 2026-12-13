package org.openminimal.launcher.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherHapticsTest {

    @Test
    fun api34UsesSemanticPlatformConstants() {
        assertEquals(HapticFeedbackType.LongPress, LauncherHapticPolicy.feedbackType(LauncherHaptic.LONG_PRESS_LIFT, 34))
        assertEquals(HapticFeedbackType.Confirm, LauncherHapticPolicy.feedbackType(LauncherHaptic.DROP_CONFIRM, 34))
        assertEquals(HapticFeedbackType.Confirm, LauncherHapticPolicy.feedbackType(LauncherHaptic.FOLDER_CREATE, 34))
        assertEquals(HapticFeedbackType.SegmentTick, LauncherHapticPolicy.feedbackType(LauncherHaptic.FOLDER_OPEN, 34))
        assertEquals(HapticFeedbackType.GestureEnd, LauncherHapticPolicy.feedbackType(LauncherHaptic.FOLDER_CLOSE, 34))
        assertEquals(HapticFeedbackType.SegmentTick, LauncherHapticPolicy.feedbackType(LauncherHaptic.PAGE_SNAP, 34))
        assertEquals(HapticFeedbackType.SegmentFrequentTick, LauncherHapticPolicy.feedbackType(LauncherHaptic.SCRUBBER_TICK, 34))
        assertEquals(HapticFeedbackType.GestureThresholdActivate, LauncherHapticPolicy.feedbackType(LauncherHaptic.SWIPE_MENU_OPEN, 34))
        assertEquals(HapticFeedbackType.SegmentTick, LauncherHapticPolicy.feedbackType(LauncherHaptic.WIDGET_RESIZE_STEP, 34))
        assertEquals(HapticFeedbackType.ToggleOn, LauncherHapticPolicy.feedbackType(LauncherHaptic.TOGGLE_ON, 34))
        assertEquals(HapticFeedbackType.ToggleOff, LauncherHapticPolicy.feedbackType(LauncherHaptic.TOGGLE_OFF, 34))
        assertEquals(HapticFeedbackType.Reject, LauncherHapticPolicy.feedbackType(LauncherHaptic.INVALID_DROP, 34))
        assertEquals(HapticFeedbackType.SegmentTick, LauncherHapticPolicy.feedbackType(LauncherHaptic.DRAG_STEP, 34))
    }

    @Test
    fun api30FallsBackFromApi34ConstantsWhileKeepingConfirmRejectAndGestureEnd() {
        assertEquals(HapticFeedbackType.Confirm, LauncherHapticPolicy.feedbackType(LauncherHaptic.DROP_CONFIRM, 30))
        assertEquals(HapticFeedbackType.Reject, LauncherHapticPolicy.feedbackType(LauncherHaptic.INVALID_DROP, 30))
        assertEquals(HapticFeedbackType.GestureEnd, LauncherHapticPolicy.feedbackType(LauncherHaptic.FOLDER_CLOSE, 30))
        assertEquals(HapticFeedbackType.ContextClick, LauncherHapticPolicy.feedbackType(LauncherHaptic.FOLDER_OPEN, 30))
        assertEquals(HapticFeedbackType.ContextClick, LauncherHapticPolicy.feedbackType(LauncherHaptic.SWIPE_MENU_OPEN, 30))
        assertEquals(HapticFeedbackType.ContextClick, LauncherHapticPolicy.feedbackType(LauncherHaptic.TOGGLE_ON, 30))
        assertEquals(HapticFeedbackType.ContextClick, LauncherHapticPolicy.feedbackType(LauncherHaptic.TOGGLE_OFF, 30))
        assertEquals(HapticFeedbackType.TextHandleMove, LauncherHapticPolicy.feedbackType(LauncherHaptic.SCRUBBER_TICK, 30))
        assertEquals(HapticFeedbackType.TextHandleMove, LauncherHapticPolicy.feedbackType(LauncherHaptic.WIDGET_RESIZE_STEP, 30))
        assertEquals(HapticFeedbackType.TextHandleMove, LauncherHapticPolicy.feedbackType(LauncherHaptic.PAGE_SNAP, 30))
        assertEquals(HapticFeedbackType.TextHandleMove, LauncherHapticPolicy.feedbackType(LauncherHaptic.DRAG_STEP, 30))
    }

    @Test
    fun api29UsesOnlyApi29SafeConstants() {
        val allowedApi29 = setOf(
            HapticFeedbackType.LongPress,
            HapticFeedbackType.ContextClick,
            HapticFeedbackType.TextHandleMove,
        )
        for (event in LauncherHaptic.entries) {
            val mapped = LauncherHapticPolicy.feedbackType(event, 29)
            assertTrue("Event $event mapped to unsupported API 29 type $mapped", mapped in allowedApi29)
        }
    }

    @Test
    fun disabledHapticsEmitNothingAndDoNotPoisonCooldown() {
        var now = 1_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = false, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        assertFalse(haptics.perform(LauncherHaptic.LONG_PRESS_LIFT))
        assertFalse(haptics.perform(LauncherHaptic.DROP_CONFIRM))
        assertFalse(haptics.performToggle(true))
        assertTrue(emitted.isEmpty())

        haptics.enabled = true
        assertTrue(haptics.perform(LauncherHaptic.LONG_PRESS_LIFT))
        assertEquals(listOf(HapticFeedbackType.LongPress), emitted)
    }

    @Test
    fun rateLimiterSuppressesBurstWithinIntervalAndAllowsAfter() {
        var now = 5_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        // Scrubber keeps a 40ms minimum interval matching ScrubberWave.TickLimiter.
        assertEquals(40L, LauncherHapticPolicy.minIntervalMs(LauncherHaptic.SCRUBBER_TICK))
        assertTrue(haptics.perform(LauncherHaptic.SCRUBBER_TICK))
        now += 39L
        assertFalse(haptics.perform(LauncherHaptic.SCRUBBER_TICK))
        now += 1L
        assertTrue(haptics.perform(LauncherHaptic.SCRUBBER_TICK))
        assertEquals(2, emitted.size)
    }

    @Test
    fun distinctOutcomeAfterDragStepIsNotSwallowed() {
        var now = 10_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        assertTrue(haptics.perform(LauncherHaptic.DRAG_STEP))
        now += 10L
        // A second drag step 10ms later is suppressed...
        assertFalse(haptics.perform(LauncherHaptic.DRAG_STEP))
        // ...but releasing to drop right after still gets its confirmation tick.
        assertTrue(haptics.perform(LauncherHaptic.DROP_CONFIRM))
        assertEquals(listOf(HapticFeedbackType.SegmentTick, HapticFeedbackType.Confirm), emitted)
    }

    @Test
    fun sharedConfirmGroupPreventsDoubleConfirmationBuzz() {
        var now = 20_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        assertTrue(haptics.perform(LauncherHaptic.FOLDER_CREATE))
        now += 20L
        assertFalse(haptics.perform(LauncherHaptic.DROP_CONFIRM))
        now += 60L
        assertTrue(haptics.perform(LauncherHaptic.DROP_CONFIRM))
        assertEquals(listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Confirm), emitted)
    }

    @Test
    fun invalidDropHasLongerCooldownAgainstRepeatedShakes() {
        var now = 30_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        assertTrue(haptics.perform(LauncherHaptic.INVALID_DROP))
        now += 249L
        assertFalse(haptics.perform(LauncherHaptic.INVALID_DROP))
        now += 1L
        assertTrue(haptics.perform(LauncherHaptic.INVALID_DROP))
        assertEquals(listOf(HapticFeedbackType.Reject, HapticFeedbackType.Reject), emitted)
    }

    @Test
    fun toggleHelperMapsOnAndOffAndSharesToggleCooldown() {
        var now = 40_000L
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, nowMs = { now }, sink = emitted::add)

        assertTrue(haptics.performToggle(true))
        now += 15L
        assertFalse(haptics.performToggle(false))
        now += 25L
        assertTrue(haptics.performToggle(false))
        assertEquals(listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff), emitted)
    }

    @Test
    fun backwardsClockJumpDoesNotLockOutFutureHaptics() {
        val emitted = mutableListOf<HapticFeedbackType>()
        val haptics = LauncherHaptics(initialEnabled = true, sdkInt = 36, sink = emitted::add)

        assertTrue(haptics.perform(LauncherHaptic.SCRUBBER_TICK, timeMs = 500L))
        assertTrue(haptics.perform(LauncherHaptic.SCRUBBER_TICK, timeMs = 100L))
        assertEquals(2, emitted.size)
    }
}
