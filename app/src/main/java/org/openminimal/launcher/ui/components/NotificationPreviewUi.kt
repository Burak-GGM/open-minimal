package org.openminimal.launcher.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.openminimal.launcher.R
import org.openminimal.launcher.data.NotificationAge
import kotlin.math.abs

/** Wall-clock time, refreshed each minute while a preview that shows an age is on screen. */
@Composable
internal fun rememberMinuteClock(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - value % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** `now`, `5m`, `3h`, `2d`, localized. */
@Composable
internal fun notificationAgeLabel(postTime: Long, now: Long): String = when (val age = NotificationAge.of(postTime, now)) {
    NotificationAge.Now -> stringResource(R.string.notification_age_now)
    is NotificationAge.Minutes -> stringResource(R.string.notification_age_minutes, age.value)
    is NotificationAge.Hours -> stringResource(R.string.notification_age_hours, age.value)
    is NotificationAge.Days -> stringResource(R.string.notification_age_days, age.value)
}

/**
 * Swipe sideways to dismiss, like a notification in the shade: past [DISMISS_FRACTION] of the width, or flung,
 * the content slides out and [onDismiss] runs; otherwise it springs back. Horizontal only, so the list still
 * scrolls under a vertical drag. Null [onDismiss] (an ongoing notification) leaves the content in place.
 * Callers key it by the notification so the next one starts in place after a dismissal.
 */
@Composable
internal fun Modifier.swipeToDismissNotification(
    onDismiss: (() -> Unit)?,
    reduceMotion: Boolean,
): Modifier {
    val offset = remember { mutableFloatStateOf(0f) }
    val widthPx = remember { floatArrayOf(0f) }
    val flingPx = with(LocalDensity.current) { DISMISS_FLING_VELOCITY.toPx() }
    val state = rememberDraggableState { delta -> offset.floatValue += delta }
    val dismiss by rememberUpdatedState(onDismiss)
    if (onDismiss == null) return this
    suspend fun settle(target: Float, millis: Int) {
        if (reduceMotion) offset.floatValue = target
        else animate(offset.floatValue, target, animationSpec = tween(millis)) { value, _ -> offset.floatValue = value }
    }
    return this
        .onSizeChanged { widthPx[0] = it.width.toFloat() }
        .draggable(
            state = state,
            orientation = Orientation.Horizontal,
            onDragStopped = { velocity ->
                val width = widthPx[0].coerceAtLeast(1f)
                val current = offset.floatValue
                if (abs(current) > width * DISMISS_FRACTION || abs(velocity) > flingPx) {
                    settle(if (current + velocity * 0.1f < 0f) -width else width, 160)
                    dismiss?.invoke()
                } else {
                    settle(0f, 180)
                }
            },
        )
        .graphicsLayer {
            val value = offset.floatValue
            translationX = value
            val width = widthPx[0]
            alpha = if (width <= 0f) 1f else (1f - abs(value) / width).coerceIn(0f, 1f)
        }
}

private const val DISMISS_FRACTION = 0.4f
private val DISMISS_FLING_VELOCITY = 1200.dp
