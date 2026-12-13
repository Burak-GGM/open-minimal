package org.openminimal.launcher.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerMotionTest {
    @Test fun navigationBeforeCompositionSnapsWithoutRequiringAFrameClock() = runBlocking {
        val motion = DrawerMotion(this)
        motion.settle(true)
        yield()
        assertEquals(1f, motion.progress.value, 0f)
    }

    @Test fun settlingUsesTheAttachedCompositionFrameClock() = runBlocking {
        var time = 0L
        val frames = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                time += 16_666_667L
                return onFrame(time)
            }
        }
        val motion = DrawerMotion(this)
        motion.attach(CoroutineScope(coroutineContext + frames), false)
        motion.settle(true)
        yield()
        assertEquals(1f, motion.progress.value, 0f)
        motion.detach()
    }

    @Test fun draggingAcrossCommitThresholdFiresCallbackOncePerCrossing() = runBlocking {
        val motion = DrawerMotion(this)
        motion.distancePx = 1000f
        motion.commitDistancePx = 100f
        var crossed = 0
        motion.onCommitThresholdCrossed = { crossed++ }

        motion.begin()
        motion.dragBy(-50f)
        assertEquals(0, crossed)
        motion.dragBy(-60f)
        assertEquals(1, crossed)
        motion.dragBy(-100f)
        assertEquals(1, crossed)
        // Pulling back below threshold resets the latch so crossing again fires once.
        motion.dragBy(150f)
        assertEquals(1, crossed)
        motion.dragBy(-80f)
        assertEquals(2, crossed)
    }
}
