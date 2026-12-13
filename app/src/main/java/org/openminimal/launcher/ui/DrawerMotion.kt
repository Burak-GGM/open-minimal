package org.openminimal.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One progress value for both the finger and settling; read only from placement/layer blocks. */
@Stable
class DrawerMotion(private val fallbackScope: CoroutineScope) {
    val progress = Animatable(0f)
    val visible = derivedStateOf { progress.value > 0f }
    var distancePx by mutableFloatStateOf(1f)
    var commitDistancePx by mutableFloatStateOf(1f)
    var reduceMotion by mutableStateOf(false)
    /** Fires once when a drag crosses the open/close commit threshold (tactile detent). */
    var onCommitThresholdCrossed: () -> Unit = {}
    private var animationScope: CoroutineScope? = null
    private var target = 0f
    private var startedOpen = false
    private var crossedThreshold = false
    private var animation: Job? = null
    var dragging by mutableStateOf(false)
        private set

    /** A composition scope supplies the frame clock required by Animatable.animateTo. */
    fun attach(scope: CoroutineScope, open: Boolean) {
        animationScope = scope
        if (!dragging && progress.value != (if (open) 1f else 0f)) settle(open)
    }

    fun detach() {
        animation?.cancel()
        dragging = false
        animationScope = null
    }

    fun begin() {
        animation?.cancel()
        dragging = true
        target = progress.value
        startedOpen = target >= 0.5f
        crossedThreshold = false
    }

    fun dragBy(deltaY: Float) {
        target = (target - deltaY / distancePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val travel = (commitDistancePx / distancePx.coerceAtLeast(1f)).coerceAtMost(0.5f)
        val crossed = if (startedOpen) target <= 1f - travel else target >= travel
        if (crossed && !crossedThreshold) {
            crossedThreshold = true
            onCommitThresholdCrossed()
        } else if (!crossed && crossedThreshold) {
            crossedThreshold = false
        }
        // Undispatched snap executes before the next pointer delta; there is no queued frame backlog.
        animation = (animationScope ?: fallbackScope).launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(target) }
    }

    fun shouldOpen(velocityY: Float): Boolean {
        val travel = (commitDistancePx / distancePx.coerceAtLeast(1f)).coerceAtMost(0.5f)
        return DrawerSettling.shouldOpen(
            target,
            velocityY / (commitDistancePx * 5).coerceAtLeast(1f),
            threshold = if (startedOpen) 1f - travel else travel,
        )
    }

    /** A home window that stops drawing must not replay its closing animation on return. */
    fun finishClosing() {
        animation?.cancel()
        dragging = false
        target = 0f
        animation = fallbackScope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(0f) }
    }

    fun settle(open: Boolean, velocityY: Float = 0f) {
        val destination = if (open) 1f else 0f
        if (!dragging && target == destination && (animation?.isActive == true || progress.value == destination)) return
        animation?.cancel()
        dragging = false
        target = destination
        val renderer = animationScope
        animation = (renderer ?: fallbackScope).launch {
            if (renderer == null) progress.snapTo(target)
            else progress.animateTo(
                destination,
                tween(
                    durationMillis = if (reduceMotion) 100 else if (open) 260 else 210,
                    easing = if (open || reduceMotion) LinearOutSlowInEasing else FastOutLinearInEasing,
                ),
                -velocityY / distancePx.coerceAtLeast(1f),
            )
        }
    }
}

internal object DrawerSettling {
    /** Velocity is normalized to drawer distances per second; slow releases use the provided position threshold. */
    fun shouldOpen(progress: Float, velocity: Float, threshold: Float = 0.5f): Boolean = when {
        velocity < -1f -> true
        velocity > 1f -> false
        else -> progress >= threshold
    }
}
