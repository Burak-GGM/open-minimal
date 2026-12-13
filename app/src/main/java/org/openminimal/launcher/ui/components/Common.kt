package org.openminimal.launcher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.homeSurface
import org.openminimal.launcher.ui.theme.frostedPanel

enum class SwipeDirection { UP, DOWN }

/**
 * Decides whether a touch gesture is a vertical home swipe (up or down). Pure so the rules are unit-testable.
 *
 * Children that scroll consume pointer changes even when they have nothing to scroll, so consumption
 * alone cannot tell "list scrolled" from "blank area dragged". The nested-scroll signals can:
 * a gesture is blocked once content actually moved, or once something other than a scrollable
 * (for example the A-Z scrubber) consumed it.
 */
class VerticalSwipeTracker(private val thresholdPx: Float, private val upwardThresholdPx: Float = thresholdPx) {
    private var contentScrolled = false
    private var sawNestedScroll = false
    private var consumedByChild = false
    private var fired = false

    fun reset() {
        contentScrolled = false
        sawNestedScroll = false
        consumedByChild = false
        fired = false
    }

    /** A descendant scrollable dispatched a scroll; [consumedY] is how much of it actually moved content. */
    fun onNestedScroll(consumedY: Float) {
        sawNestedScroll = true
        if (consumedY != 0f) contentScrolled = true
    }

    /**
     * Reports pointer movement since the touch began. Returns [SwipeDirection.UP] or [SwipeDirection.DOWN]
     * at most once per gesture when this becomes a vertical swipe that no child owns.
     */
    fun onMove(totalDx: Float, totalDy: Float, consumed: Boolean): SwipeDirection? {
        if (consumed) consumedByChild = true
        if (fired || contentScrolled) return null
        if (consumedByChild && !sawNestedScroll) return null
        if (abs(totalDy) <= 2 * abs(totalDx)) return null
        return when {
            -totalDy > upwardThresholdPx -> {
                fired = true
                SwipeDirection.UP
            }
            totalDy > thresholdPx -> {
                fired = true
                SwipeDirection.DOWN
            }
            else -> null
        }
    }
}

/**
 * Calls [onSwipeUp] or [onSwipeDown] for vertical swipes that start anywhere in this node,
 * including blank space, the search pill and lists with nothing to scroll. It never consumes events,
 * and a drag that scrolls content or belongs to a non-scrolling child such as the scrubber does not count.
 */
@Composable
fun Modifier.onVerticalSwipes(
    thresholdDp: Dp,
    enabled: Boolean,
    onSwipeUp: (() -> Unit)? = null,
    onSwipeDown: (() -> Unit)? = null,
    onUpDragStarted: (() -> Unit)? = null,
    onUpDragDelta: ((Float) -> Unit)? = null,
    onUpDragStopped: ((velocityY: Float, cancelled: Boolean) -> Unit)? = null,
): Modifier {
    val thresholdPx = with(LocalDensity.current) { thresholdDp.toPx() }
    val touchSlop = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
    val tracker = remember(thresholdPx, touchSlop, onUpDragStarted != null) {
        VerticalSwipeTracker(thresholdPx, if (onUpDragStarted != null) touchSlop else thresholdPx)
    }
    val startDrag by rememberUpdatedState(onUpDragStarted)
    val dragDelta by rememberUpdatedState(onUpDragDelta)
    val stopDrag by rememberUpdatedState(onUpDragStopped)
    val currentUp by rememberUpdatedState(onSwipeUp)
    val currentDown by rememberUpdatedState(onSwipeDown)
    val connection = remember(tracker) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) tracker.onNestedScroll(consumed.y)
                return Offset.Zero
            }
        }
    }
    val active = enabled && (onSwipeUp != null || onSwipeDown != null)
    return nestedScroll(connection).pointerInput(tracker, active) {
        if (!active) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            tracker.reset()
            val velocity = androidx.compose.ui.input.pointer.util.VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            var released = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    if (event.changes.size > 1) break
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    velocity.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) { released = true; break }
                    val offset = change.position - down.position
                    val moved = change.position != change.previousPosition
                    if (dragging) {
                        dragDelta?.invoke(change.position.y - change.previousPosition.y)
                        change.consume()
                    } else {
                        when (tracker.onMove(offset.x, offset.y, change.isConsumed && moved)) {
                            SwipeDirection.UP -> if (startDrag != null) {
                                startDrag?.invoke()
                                dragging = true
                                dragDelta?.invoke(offset.y)
                                change.consume()
                            } else currentUp?.invoke()
                            SwipeDirection.DOWN -> currentDown?.invoke()
                            null -> Unit
                        }
                    }
                }
            } finally {
                if (dragging) stopDrag?.invoke(velocity.calculateVelocity().y, !released)
            }
        }
    }
}

/** Search entry point on the home screen. Opens the drawer with the keyboard up. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchPill(
    onSearch: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    customizeActionLabel: String? = null,
    /** When set, a microphone replaces the open-drawer arrow and starts voice search. */
    onVoice: (() -> Unit)? = null,
    /** Sleeker list-mode styling without the Classic Grid pull-up drawer arrow. */
    listStyle: Boolean = false,
) {
    val tokens = LocalStyleTokens.current
    val surface = tokens.homeSearchSurface
    val foreground = surface.content
    val endPad = if (listStyle && onVoice == null) 16.dp else 0.dp
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (listStyle) 46.dp else 52.dp)
            .homeSurface(surface)
            .let { m ->
                if (onLongClick != null && customizeActionLabel != null) {
                    m.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(customizeActionLabel) {
                                onLongClick()
                                true
                            },
                        )
                    }
                } else {
                    m
                }
            }
            .combinedClickable(
                role = Role.Button,
                onClick = onSearch,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
            )
            .padding(start = 16.dp, end = endPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val iconAlpha = if (tokens.contrastBoost) 1f else 0.78f
        val hintAlpha = if (tokens.contrastBoost) 1f else 0.72f
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = foreground.copy(alpha = iconAlpha),
            modifier = Modifier.size(if (listStyle) 20.dp else 22.dp),
        )
        Text(
            stringResource(R.string.search_apps),
            color = foreground.copy(alpha = hintAlpha),
            fontSize = if (listStyle) 15.sp else 16.sp,
            fontFamily = tokens.fontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onVoice != null) {
            IconButton(onClick = onVoice) {
                Icon(MicIcon, contentDescription = stringResource(R.string.action_voice_search), tint = foreground)
            }
        } else if (!listStyle) {
            IconButton(onClick = onOpenDrawer) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.action_open_all_apps), tint = foreground)
            }
        }
    }
}

/** Subtle outline and faint tint drawn around an editable element while Home Edit Mode is active. */
@Composable
fun Modifier.editModeOutline(
    active: Boolean,
    corner: Dp = LocalStyleTokens.current.settingsCardCorner,
    selected: Boolean = false,
): Modifier {
    if (!active) return this
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(corner)
    val borderColor = if (selected) {
        tokens.colorScheme.primary
    } else {
        tokens.onWallpaper.copy(alpha = if (tokens.dark) 0.45f else 0.38f)
    }
    val fillColor = if (selected) {
        tokens.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        tokens.onWallpaper.copy(alpha = 0.05f)
    }
    return this
        .clip(shape)
        .background(fillColor, shape)
        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
}

/** Rounded container used for cards, the dock and similar chrome. */
@Composable
fun Modifier.styledContainer(corner: Dp? = null): Modifier {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(corner ?: tokens.containerCorner)
    return this
        .clip(shape)
        .background(tokens.container, shape)
        .frostedPanel(shape, tokens.container)
        .let { m -> tokens.containerBorder?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
}

/**
 * Inline prompt shown when the favorites list is empty or short. Keeps a small list from looking
 * broken by saying what the space is for and offering the next step.
 */
@Composable
fun FavoritesCard(
    title: String,
    body: String,
    editLabel: String,
    onEdit: () -> Unit,
    contentColor: Color,
    modifier: Modifier = Modifier,
    suggestLabel: String? = null,
    onSuggest: () -> Unit = {},
) {
    val tokens = LocalStyleTokens.current
    Column(
        modifier.fillMaxWidth().styledContainer().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            title,
            color = contentColor,
            fontSize = 16.sp,
            style = TextStyle(fontWeight = tokens.labelWeight, fontFamily = tokens.fontFamily),
        )
        Text(body, color = contentColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.8f), fontSize = 13.sp, fontFamily = tokens.fontFamily)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onEdit) { Text(editLabel) }
            if (suggestLabel != null) TextButton(onClick = onSuggest) { Text(suggestLabel) }
        }
    }
}
