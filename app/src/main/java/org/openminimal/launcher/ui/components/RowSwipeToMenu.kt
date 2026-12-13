package org.openminimal.launcher.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Geometry and feel of the Niagara-style inward horizontal swipe that opens an app row's popup menu.
 * Plain numbers so direction lock, damping, and threshold rules stay pure and unit-tested.
 */
@Immutable
data class RowSwipeSpec(
    /** Raw inward travel from touch-down before the popup opens. */
    val triggerDp: Float = 40f,
    /** Asymptotic ceiling on how far the row shifts visually under the finger. */
    val maxTranslationDp: Float = 56f,
    /** Required `inward / |dy|` ratio once past touch slop so vertical scrolling still wins. */
    val horizontalRatio: Float = 1.8f,
    /** Spring stiffness when the row settles back to rest. */
    val settleStiffness: Float = 700f,
    /** Near-critical damping so the row returns briskly without wobbling. */
    val settleDamping: Float = 0.85f,
) {
    /**
     * Rubber-band curve mapping raw inward travel past lock ([excessPx] >= 0) into a visual shift in
     * `[0, maxTranslationPx)`. Starts at slope 1 with zero jump at lock, then resists smoothly.
     */
    fun dampedTranslation(excessPx: Float, maxTranslationPx: Float): Float {
        if (excessPx <= 0f || maxTranslationPx <= 0f) return 0f
        return maxTranslationPx * (excessPx / (excessPx + maxTranslationPx))
    }

    companion object {
        val Default = RowSwipeSpec()
    }
}

enum class RowSwipePhase {
    /** Within touch slop: neither locked nor rejected yet. */
    PENDING,
    /** Locked as an inward horizontal swipe: consuming pointer moves and shifting the row. */
    ACTIVE,
    /** Crossed the trigger threshold: popup opened and row returns to rest. */
    TRIGGERED,
    /** Vertical scroll, outward swipe, multi-touch, or another gesture claimed the pointer. */
    CANCELLED,
}

data class RowSwipeUpdate(
    val phase: RowSwipePhase,
    /** Signed visual shift in pixels (`+` in LTR, `-` in RTL); `0f` outside [RowSwipePhase.ACTIVE]. */
    val translationPx: Float,
    /** Progress toward [RowSwipeSpec.triggerDp] in `0f..1f`. */
    val progress: Float,
    /** True on the single step that transitions into [RowSwipePhase.TRIGGERED]. */
    val justTriggered: Boolean,
)

/**
 * Pure state machine for a single touch gesture on an app row.
 *
 * Waits until pointer travel exceeds [touchSlopPx], then locks horizontally only when movement is inward
 * (`+x` in LTR, `-x` in RTL) and steeper than [spec.horizontalRatio] relative to vertical drift. Any
 * vertical scroll, outward swipe, or already-consumed event cancels the gesture so scrolling and
 * long-press dragging win without interference.
 */
class RowSwipeTracker(
    private val touchSlopPx: Float,
    private val triggerPx: Float,
    private val maxTranslationPx: Float,
    private val rtl: Boolean = false,
    private val spec: RowSwipeSpec = RowSwipeSpec.Default,
) {
    private val effectiveTriggerPx: Float = maxOf(triggerPx, touchSlopPx + 1f)
    private var phase: RowSwipePhase = RowSwipePhase.PENDING
    private var lockInwardPx: Float = 0f

    val currentPhase: RowSwipePhase get() = phase

    fun reset() {
        phase = RowSwipePhase.PENDING
        lockInwardPx = 0f
    }

    fun cancel(): RowSwipeUpdate {
        if (phase != RowSwipePhase.TRIGGERED) phase = RowSwipePhase.CANCELLED
        return RowSwipeUpdate(phase, translationPx = 0f, progress = 0f, justTriggered = false)
    }

    /**
     * Feeds cumulative displacement (`totalDx`, `totalDy`) from touch-down, and whether another handler
     * already consumed this pointer change (for example long-press drag on `Initial` pass).
     */
    fun onMove(totalDx: Float, totalDy: Float, consumed: Boolean): RowSwipeUpdate {
        when (phase) {
            RowSwipePhase.CANCELLED -> return RowSwipeUpdate(phase, 0f, 0f, false)
            RowSwipePhase.TRIGGERED -> return RowSwipeUpdate(phase, 0f, 1f, false)
            RowSwipePhase.PENDING -> {
                if (consumed) return cancel()
                val distance = sqrt(totalDx * totalDx + totalDy * totalDy)
                if (distance <= touchSlopPx) {
                    return RowSwipeUpdate(RowSwipePhase.PENDING, 0f, 0f, false)
                }
                val inward = if (rtl) -totalDx else totalDx
                val vertical = abs(totalDy)
                if (inward <= 0f || inward < vertical * spec.horizontalRatio) {
                    return cancel()
                }
                phase = RowSwipePhase.ACTIVE
                lockInwardPx = inward
                return evaluateActive(inward)
            }
            RowSwipePhase.ACTIVE -> {
                if (consumed) return cancel()
                val inward = if (rtl) -totalDx else totalDx
                return evaluateActive(inward)
            }
        }
    }

    private fun evaluateActive(inward: Float): RowSwipeUpdate {
        if (inward >= effectiveTriggerPx) {
            phase = RowSwipePhase.TRIGGERED
            return RowSwipeUpdate(RowSwipePhase.TRIGGERED, translationPx = 0f, progress = 1f, justTriggered = true)
        }
        val excess = (inward - lockInwardPx).coerceAtLeast(0f)
        val damped = spec.dampedTranslation(excess, maxTranslationPx)
        val signed = if (rtl) -damped else damped
        val span = (effectiveTriggerPx - lockInwardPx).coerceAtLeast(1f)
        val progress = (excess / span).coerceIn(0f, 1f)
        return RowSwipeUpdate(RowSwipePhase.ACTIVE, translationPx = signed, progress = progress, justTriggered = false)
    }
}

/**
 * Coordinates the swipe-to-menu pointer handler and its draw-phase translation so [AppTarget] keeps
 * untranslated hit-testing coordinates and anchors [AppContextMenu] at the row's resting bounds.
 */
@Stable
internal class RowSwipeController(
    val pointerModifier: Modifier,
    private val offset: FloatState,
    private val peakTranslationPx: Float,
    private val isActive: () -> Boolean,
) {
    /** Read inside `graphicsLayer` so dragging and springing back never recompose the row. */
    val translationPx: Float get() = offset.floatValue

    /** True only while a swipe is actively shifting or settling the row (false at rest and under Reduce motion). */
    val showIndicator: Boolean get() = isActive()

    /** Subtle chevron opacity in lockstep with the row's visual shift, read inside `graphicsLayer`. */
    fun indicatorAlpha(): Float = ((abs(offset.floatValue) / peakTranslationPx).coerceIn(0f, 1f)) * INDICATOR_MAX_ALPHA
}

@Composable
internal fun rememberRowSwipeController(
    menuOpen: Boolean,
    onOpen: (focusable: Boolean) -> Unit,
    onRelease: () -> Unit,
    onCancel: () -> Unit,
    spec: RowSwipeSpec = RowSwipeSpec.Default,
): RowSwipeController {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalLauncherHaptics.current
    val scope = rememberCoroutineScope()
    val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)
    val isMenuOpen by rememberUpdatedState(menuOpen)
    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnCancel by rememberUpdatedState(onCancel)

    val offset = remember { mutableFloatStateOf(0f) }
    val active = remember { mutableStateOf(false) }
    val settleJob = remember { arrayOfNulls<Job>(1) }

    val triggerPx = with(density) { spec.triggerDp.dp.toPx() }
    val maxTranslationPx = with(density) { spec.maxTranslationDp.dp.toPx() }
    val touchSlopPx = viewConfiguration.touchSlop
    val peakTranslationPx = remember(triggerPx, touchSlopPx, maxTranslationPx, spec) {
        spec.dampedTranslation((triggerPx - touchSlopPx).coerceAtLeast(1f), maxTranslationPx).coerceAtLeast(1f)
    }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion && (offset.floatValue != 0f || active.value)) {
            settleJob[0]?.cancel()
            settleJob[0] = null
            offset.floatValue = 0f
            active.value = false
        }
    }

    return remember(rtl, triggerPx, maxTranslationPx, touchSlopPx, spec, haptics, viewConfiguration, scope, offset, peakTranslationPx) {
        fun snapTo(value: Float) {
            settleJob[0]?.cancel()
            settleJob[0] = null
            active.value = true
            offset.floatValue = value
        }

        fun springBack() {
            settleJob[0]?.cancel()
            if (offset.floatValue == 0f || reduceMotion) {
                settleJob[0] = null
                offset.floatValue = 0f
                active.value = false
                return
            }
            settleJob[0] = scope.launch {
                try {
                    animate(
                        initialValue = offset.floatValue,
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = spec.settleDamping, stiffness = spec.settleStiffness),
                    ) { value, _ -> offset.floatValue = value }
                } finally {
                    if (offset.floatValue == 0f) active.value = false
                }
            }
        }

        val pointerModifier = Modifier.pointerInput(rtl, triggerPx, maxTranslationPx, touchSlopPx, spec) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                if (isMenuOpen) return@awaitEachGesture
                val tracker = RowSwipeTracker(
                    touchSlopPx = touchSlopPx,
                    triggerPx = triggerPx,
                    maxTranslationPx = maxTranslationPx,
                    rtl = rtl,
                    spec = spec,
                )
                var triggered = false
                var released = false
                var sprangBack = false
                fun ensureSpringBack() {
                    if (!sprangBack) {
                        sprangBack = true
                        springBack()
                    }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        // A second finger before triggering cancels the swipe; once open, wait for the first finger to lift.
                        if (event.changes.size > 1 && !triggered) {
                            tracker.cancel()
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (tracker.currentPhase == RowSwipePhase.ACTIVE && !change.isConsumed) {
                                val delta = change.position - down.position
                                val finalUpdate = tracker.onMove(delta.x, delta.y, consumed = false)
                                change.consume()
                                if (finalUpdate.justTriggered) {
                                    triggered = true
                                    released = true
                                    haptics.perform(LauncherHaptic.SWIPE_MENU_OPEN)
                                    currentOnOpen(true)
                                }
                                break
                            }
                            if (triggered) {
                                if (!change.isConsumed) released = true
                                change.consume()
                            }
                            break
                        }
                        if (triggered) {
                            change.consume()
                            continue
                        }
                        // If the finger stayed inside touch slop past the long-press timeout (or a menu already opened),
                        // long-press / favorite drag owns this gesture — never hijack subsequent horizontal movement.
                        if (tracker.currentPhase == RowSwipePhase.PENDING &&
                            (isMenuOpen || change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis)
                        ) {
                            tracker.cancel()
                            break
                        }
                        val delta = change.position - down.position
                        val update = tracker.onMove(delta.x, delta.y, consumed = change.isConsumed)
                        when (update.phase) {
                            RowSwipePhase.PENDING -> Unit
                            RowSwipePhase.CANCELLED -> break
                            RowSwipePhase.ACTIVE -> {
                                change.consume()
                                if (!reduceMotion) snapTo(update.translationPx)
                            }
                            RowSwipePhase.TRIGGERED -> {
                                change.consume()
                                if (update.justTriggered) {
                                    triggered = true
                                    haptics.perform(LauncherHaptic.SWIPE_MENU_OPEN)
                                    currentOnOpen(false)
                                    ensureSpringBack()
                                }
                            }
                        }
                    }
                } finally {
                    ensureSpringBack()
                    if (triggered) {
                        if (released) currentOnRelease() else currentOnCancel()
                    }
                }
            }
        }

        RowSwipeController(
            pointerModifier = pointerModifier,
            offset = offset,
            peakTranslationPx = peakTranslationPx,
            isActive = { active.value },
        )
    }
}

/** Subtle chevron uncovered at the start edge while an app row is being swiped inward. */
@Composable
internal fun RowSwipeHint(alpha: () -> Float, modifier: Modifier = Modifier) {
    val color = LocalStyleTokens.current.homeLabelColor
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = color,
        modifier = modifier
            .padding(start = 4.dp)
            .size(16.dp)
            .clearAndSetSemantics {}
            .graphicsLayer { this.alpha = alpha() },
    )
}

private const val INDICATOR_MAX_ALPHA = 0.85f
