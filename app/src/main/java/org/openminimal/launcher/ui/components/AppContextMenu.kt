/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (popup/ArrowPopup.java, popup/PopupContainerWithArrow.java,
 * notification/NotificationItemView.java and the popup dimens). See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import org.openminimal.launcher.R
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppNotificationPreviews
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.asImageBitmap
import org.openminimal.launcher.data.AppShortcutItem
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.theme.frostedPanel
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/** Visual grouping for app context menu actions; dividers are placed between groups. */
enum class MenuActionGroup {
    PLACEMENT,
    REORDER,
    MANAGE,
    DESTRUCTIVE,
}

/**
 * The app popup, drawn like Pixel Launcher's arrow popup: rounded cards of rows anchored to the icon by a small
 * arrow, above the icon when there is room and below it otherwise, with the arrow [ARROW_CENTER_OFFSET] in from
 * the card edge so the card's icons line up with the app's (start-aligned when it fits, end-aligned otherwise)
 * and kept [POPUP_MARGIN] inside the screen. The app's shortcuts sit in a separate card next to the icon, and
 * when there are more than [COLLAPSE_THRESHOLD] rows in all, the actions collapse to one row of icon buttons.
 * No header and no dividers. While the finger that opened it is still down it is not [focusable], so it neither
 * takes focus nor touches. Sizes and timings follow Launcher3's `ArrowPopup` and popup dimens.
 */
@Composable
fun AppContextMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<MenuAction>,
    modifier: Modifier = Modifier,
    headerApp: AppEntry? = null,
    @Suppress("UNUSED_PARAMETER") headerContent: (@Composable () -> Unit)? = null,
    focusable: Boolean = true,
) {
    val visibleActions = actions.filterNot { it.accessibilityOnly }
    if (visibleActions.isEmpty()) return
    val tokens = LocalStyleTokens.current
    val reduceMotion = LocalReduceMotion.current
    val app = headerApp ?: visibleActions.firstNotNullOfOrNull { it.subject }
    val shortcutRepo = LocalAppShortcutRepository.current
    val onShortcutLaunch = LocalOnShortcutLaunch.current
    val shortcutDrag = LocalShortcutDrag.current
    // While a shortcut is dragged out the popup stays composed, invisible, because its window owns the gesture.
    var draggingOut by remember { mutableStateOf(false) }
    val shortcuts by produceState<List<AppShortcutItem>>(emptyList(), expanded, app?.key, shortcutRepo) {
        value = if (expanded && app != null && shortcutRepo != null) shortcutRepo.loadShortcuts(app) else emptyList()
    }
    // Opt-in: null unless the user turned notification previews on and the app has notifications.
    val notifications = rememberNotificationPreviews(app)
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = expanded
    if (!visibility.currentState && !visibility.targetState) return

    val density = LocalDensity.current
    val popupWidth = popupWidthFor(density.fontScale)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val marginPx = with(density) { POPUP_MARGIN.roundToPx() }
    val arrowOffsetPx = with(density) { ARROW_CENTER_OFFSET.roundToPx() }
    var placement by remember { mutableStateOf(PopupPlacement(below = false, caretX = 0)) }
    val positionProvider = remember(marginPx, arrowOffsetPx) {
        AnchoredPopupPosition(marginPx, arrowOffsetPx) { placement = it }
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = focusable),
    ) {
        val caretFraction = placement.caretX
        val origin = placement.origin(density, caretFraction, popupWidth)
        AnimatedVisibility(
            visibleState = visibility,
            enter = if (reduceMotion) fadeIn(tween(0)) else popupEnter(origin),
            exit = if (reduceMotion) fadeOut(tween(0)) else popupExit(origin),
        ) {
            val container = frostedContainerColor(tokens.menuContainer)
            val popupCorner = tokens.menuCorner.coerceIn(10.dp, POPUP_CORNER)
            val shape = RoundedCornerShape(popupCorner)
            val border = tokens.menuBorder
            val caretFill = caretFillColor(container, tokens.menuContainer)
            val caret = @Composable { up: Boolean ->
                Canvas(
                    Modifier
                        .width(popupWidth)
                        .height(ARROW_HEIGHT)
                        // The arrow tucks under the card by Launcher3's 1dp so no seam shows.
                        .offset(y = if (up) ARROW_OVERLAP else -ARROW_OVERLAP),
                ) {
                    val half = ARROW_WIDTH.toPx() / 2f
                    val tip = ARROW_TIP_RADIUS.toPx()
                    val inset = popupCorner.toPx() / 2f
                    val x = caretFraction.toFloat().coerceIn(half + inset, size.width - half - inset)
                    val base = if (up) size.height else 0f
                    val point = if (up) 0f else size.height
                    // A triangle whose point is rounded off, like Launcher3's RoundedArrowDrawable.
                    val slope = tip / size.height
                    val path = Path().apply {
                        moveTo(x - half, base)
                        lineTo(x - half * slope, point + (base - point) * slope)
                        quadraticTo(x, point, x + half * slope, point + (base - point) * slope)
                        lineTo(x + half, base)
                        close()
                    }
                    drawPath(path, caretFill)
                }
            }
            val elevation = if (tokens.menuShadowElevation > 0.dp) POPUP_ELEVATION else 0.dp
            val cardModifier = Modifier
                .width(popupWidth)
                .shadow(elevation, shape, clip = false)
                .frostedPanel(shape, tokens.menuContainer)
                .clip(shape)
                .background(container)
                .let { if (border != null) it.border(tokens.borderWidth, border, shape) else it }
            val collapse = shortcuts.size + visibleActions.size > COLLAPSE_THRESHOLD &&
                visibleActions.all { it.icon != null }
            val pinLabel = stringResource(R.string.action_add_to_home)
            val shortcutCard = @Composable {
                if (shortcuts.isNotEmpty()) {
                    Column(cardModifier) {
                        shortcuts.forEach { shortcut ->
                            val launch = rememberLaunchAnchor()
                            PopupRow(
                                label = shortcut.label,
                                modifier = launch.targetModifier.then(
                                    if (shortcutDrag == null) Modifier else Modifier
                                        .semantics {
                                            customActions = listOf(CustomAccessibilityAction(pinLabel) {
                                                val pinned = shortcutDrag.pinToHome(shortcut)
                                                if (pinned) onDismissRequest()
                                                pinned
                                            })
                                        }
                                        .dragShortcutOut(
                                            shortcut,
                                            shortcutDrag,
                                            onStart = { draggingOut = true },
                                            onEnd = {
                                                draggingOut = false
                                                onDismissRequest()
                                            },
                                        ),
                                ),
                                iconSize = SHORTCUT_ICON_SIZE,
                                iconStart = SHORTCUT_ICON_START,
                                leading = {
                                    val bitmap = shortcut.icon
                                    if (bitmap != null) {
                                        Image(bitmap, contentDescription = null, modifier = launch.contentModifier.size(SHORTCUT_ICON_SIZE).clip(CircleShape))
                                    } else {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = launch.contentModifier.size(SYSTEM_ICON_SIZE))
                                    }
                                },
                                destructive = false,
                            ) {
                                val source = launch.capture()
                                onDismissRequest()
                                onShortcutLaunch(shortcut, source)
                            }
                        }
                    }
                }
            }
            val actionCard = @Composable {
                if (collapse) {
                    Row(
                        cardModifier.height(ROW_HEIGHT).padding(horizontal = ICON_ROW_PADDING),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        visibleActions.forEach { action ->
                            PopupIconButton(action) {
                                onDismissRequest()
                                action.onClick()
                            }
                        }
                    }
                } else {
                    Column(cardModifier) {
                        visibleActions.forEach { action ->
                            PopupRow(
                                label = action.label,
                                iconSize = SYSTEM_ICON_SIZE,
                                iconStart = SYSTEM_ICON_START,
                                leading = action.icon?.let { vector -> { Icon(vector, contentDescription = null, modifier = Modifier.size(SYSTEM_ICON_SIZE)) } },
                                destructive = action.destructive,
                            ) {
                                onDismissRequest()
                                action.onClick()
                            }
                        }
                    }
                }
            }
            val notificationCard = @Composable {
                if (app != null && notifications != null) {
                    PopupNotificationCard(app, notifications, cardModifier, onDismissRequest)
                }
            }
            // Nearest the icon first, as Launcher3's PopupContainerWithArrow adds them: notifications, shortcuts,
            // then the system actions. Above the icon the order is reversed so the same card touches the arrow.
            val cards = buildList {
                if (app != null && notifications != null) add(notificationCard)
                if (shortcuts.isNotEmpty()) add(shortcutCard)
                add(actionCard)
            }
            val windowHeightDp = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
            val maxPopupHeight = (windowHeightDp - POPUP_MARGIN * 2).coerceAtLeast(ROW_HEIGHT)
            Column(
                modifier
                    .heightIn(max = maxPopupHeight)
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer { alpha = if (draggingOut) 0f else 1f },
                verticalArrangement = Arrangement.spacedBy(CARD_GAP),
            ) {
                if (placement.below) {
                    Column {
                        caret(true)
                        cards.first()()
                    }
                    cards.drop(1).forEach { it() }
                } else {
                    cards.drop(1).asReversed().forEach { it() }
                    Column {
                        cards.first()()
                        caret(false)
                    }
                }
            }
        }
    }
}

/**
 * Launcher3's open: the card grows from half size to 102% in 200 ms (emphasized decelerate), settles to 100% in
 * another 200 ms, and fades in over the first 83 ms, all around the arrow's point.
 */
private fun popupEnter(origin: TransformOrigin) =
    fadeIn(tween(POPUP_FADE_MILLIS, easing = LinearEasing)) + scaleIn(
        keyframes {
            durationMillis = POPUP_OPEN_MILLIS + POPUP_OVERSHOOT_MILLIS
            POPUP_START_SCALE at 0 using EmphasizedDecelerate
            POPUP_OVERSHOOT_SCALE at POPUP_OPEN_MILLIS using OvershootSettle
            1f at POPUP_OPEN_MILLIS + POPUP_OVERSHOOT_MILLIS
        },
        initialScale = POPUP_START_SCALE,
        transformOrigin = origin,
    )

/** Launcher3's close: back to half size in 233 ms (emphasized accelerate), fading over its last 83 ms. */
private fun popupExit(origin: TransformOrigin) =
    fadeOut(tween(POPUP_FADE_MILLIS, delayMillis = POPUP_CLOSE_FADE_DELAY_MILLIS, easing = LinearEasing)) + scaleOut(
        tween(POPUP_CLOSE_MILLIS, easing = EmphasizedAccelerate),
        targetScale = POPUP_START_SCALE,
        transformOrigin = origin,
    )

/**
 * Holding a shortcut row and moving lifts the shortcut out of the popup into a home drag that pins it where it
 * is dropped, as Launcher3's `PopupContainerWithArrow` hands a `DeepShortcutView` to the drag controller. The
 * popup's window keeps the gesture, so every position is passed on through [ShortcutDragSource.screenToRoot].
 */
@Composable
private fun Modifier.dragShortcutOut(
    shortcut: AppShortcutItem,
    source: ShortcutDragSource,
    onStart: () -> Unit,
    onEnd: () -> Unit,
): Modifier {
    val haptics = LocalLauncherHaptics.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val started by rememberUpdatedState(onStart)
    val ended by rememberUpdatedState(onEnd)
    return onPlaced { coordinates = it }.pointerInput(shortcut, source) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var last = down.position
            // A lift or a move before the long-press timeout is a tap or a scroll, not a hold.
            val endedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    last = change.position
                    if ((last - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (endedBeforeHold == true) return@awaitEachGesture
            val drag = source.dragOf(shortcut) ?: return@awaitEachGesture
            fun root(position: Offset): Offset =
                coordinates?.takeIf { it.isAttached }?.let { source.screenToRoot(it.localToScreen(position)) } ?: position
            haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
            val hold = root(last)
            var dragging = false
            var released = false
            var cancelled = false
            try {
                while (true) {
                    // Claim the gesture before the row's click sees it.
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                        cancelled = true
                        break
                    }
                    if (!change.pressed) {
                        if (change.isConsumed) cancelled = true else released = true
                        change.consume()
                        break
                    }
                    change.consume()
                    val position = root(change.position)
                    if (!dragging && (position - hold).getDistance() >= viewConfiguration.touchSlop) {
                        dragging = true
                        drag.start(hold, hold)
                        started()
                    }
                    if (dragging) drag.move(position)
                }
            } finally {
                if (dragging) {
                    drag.finish(released || cancelled, cancelled)
                    ended()
                }
            }
        }
    }
}

@Composable
private fun PopupRow(
    label: String,
    iconSize: Dp,
    iconStart: Dp,
    leading: (@Composable () -> Unit)?,
    destructive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val textColor = if (destructive) scheme.error else tokens.onContainer
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = iconStart, end = ROW_PADDING_END, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            CompositionLocalProvider(LocalContentColor provides textColor.copy(alpha = 0.9f)) { leading() }
        }
        // Text starts at the same place in both cards, whatever the icon size.
        Spacer(Modifier.width(TEXT_START - iconStart - if (leading != null) iconSize else 0.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = ROW_TEXT_SIZE),
            color = textColor,
            // Localized labels need a second line at large font scales; the row already grows with it.
            maxLines = if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Launcher3's notification card in the popup (NotificationItemView): a "Notifications" header with the count,
 * then the app's newest notifications with their sender's picture, title and text. Tap opens one, a sideways
 * swipe dismisses it; the card goes when the last one does.
 */
@Composable
private fun PopupNotificationCard(
    app: AppEntry,
    notifications: AppNotificationPreviews,
    modifier: Modifier,
    onDismissRequest: () -> Unit,
) {
    val config = LocalNotificationPreviews.current
    val tokens = LocalStyleTokens.current
    val reduceMotion = LocalReduceMotion.current
    val now = rememberMinuteClock()
    val dismissLabel = stringResource(R.string.notification_preview_dismiss)
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = SYSTEM_ICON_START, end = ROW_PADDING_END, top = 12.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.notification_card_title),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.onContainer.copy(alpha = 0.78f),
                modifier = Modifier.weight(1f),
            )
            Text(
                notifications.total.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.onContainer.copy(alpha = 0.6f),
            )
        }
        notifications.items.forEach { preview ->
            key(preview.key) {
                val launch = rememberLaunchAnchor()
                val age = notificationAgeLabel(preview.postTime, now)
                val dismiss = if (preview.isClearable) ({ config.dismiss(preview) }) else null
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(launch.targetModifier)
                        .swipeToDismissNotification(dismiss, reduceMotion)
                        .clickable(role = Role.Button) {
                            val source = launch.capture()
                            onDismissRequest()
                            config.open(app, preview, source)
                        }
                        .semantics {
                            if (dismiss != null) {
                                customActions = listOf(CustomAccessibilityAction(dismissLabel) { dismiss(); true })
                            }
                        }
                        .padding(start = SHORTCUT_ICON_START, end = ROW_PADDING_END, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val picture = preview.largeIcon
                    val pictureModifier = launch.contentModifier.padding(top = 2.dp).size(SHORTCUT_ICON_SIZE).clip(CircleShape)
                    if (picture != null) {
                        val image = remember(picture) { picture.asImageBitmap() }
                        Image(image, contentDescription = null, modifier = pictureModifier)
                    } else {
                        AppIcon(app, SHORTCUT_ICON_SIZE, modifier = launch.contentModifier.padding(top = 2.dp), showNotificationDot = false)
                    }
                    Spacer(Modifier.width(TEXT_START - SHORTCUT_ICON_START - SHORTCUT_ICON_SIZE))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                preview.title.ifBlank { app.label },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = ROW_TEXT_SIZE, fontWeight = FontWeight.Medium),
                                color = tokens.onContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                " · $age",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.onContainer.copy(alpha = 0.6f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (preview.text.isNotBlank()) {
                            Text(
                                preview.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.onContainer.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (notifications.total > notifications.items.size) {
            Text(
                stringResource(R.string.notification_more, notifications.total - notifications.items.size),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onContainer.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = TEXT_START, end = ROW_PADDING_END, bottom = 10.dp),
            )
        } else {
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** One action in the collapsed row: an icon-only button with Launcher3's 48dp touch size and its label for TalkBack. */
@Composable
private fun RowScope.PopupIconButton(action: MenuAction, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val tint = if (action.destructive) scheme.error else tokens.onContainer.copy(alpha = 0.9f)
    Box(
        Modifier
            .weight(1f)
            .height(ICON_BUTTON_TOUCH)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center,
    ) {
        action.icon?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(SYSTEM_ICON_SIZE)) }
    }
}

/** Which side of the icon the popup opened on and where (px from the popup's left edge) its caret points. */
internal data class PopupPlacement(val below: Boolean, val caretX: Int) {
    fun origin(density: androidx.compose.ui.unit.Density, caretX: Int, popupWidth: Dp = POPUP_WIDTH): TransformOrigin {
        val width = with(density) { popupWidth.toPx() }
        return TransformOrigin((caretX / width).coerceIn(0f, 1f), if (below) 0f else 1f)
    }
}

/** Pure placement of the popup next to its anchor, unit-testable without a window. */
internal object PopupGeometry {
    /**
     * Top-left of a [popupWidth] x [popupHeight] popup for an anchor, and its [PopupPlacement], as Launcher3's
     * `ArrowPopup.orientAboutObject` does it: the arrow sits [arrowOffset] in from the card's start edge
     * ([rtl]: its end edge first) and points at the anchor's centre; the other alignment is used when the first
     * does not fit, and the popup is clamped [margin] inside the window when neither does. It opens above the
     * anchor when there is room, else below, else on the side with more room.
     */
    fun place(
        anchorLeft: Int,
        anchorTop: Int,
        anchorRight: Int,
        anchorBottom: Int,
        windowWidth: Int,
        windowHeight: Int,
        popupWidth: Int,
        popupHeight: Int,
        margin: Int,
        arrowOffset: Int = popupWidth / 2,
        rtl: Boolean = false,
    ): Pair<IntOffset, PopupPlacement> {
        val centre = (anchorLeft + anchorRight) / 2
        val maxX = (windowWidth - popupWidth - margin).coerceAtLeast(margin)
        val startAligned = centre - arrowOffset
        val endAligned = centre + arrowOffset - popupWidth
        val fitsStart = startAligned >= margin && startAligned <= maxX
        val fitsEnd = endAligned >= margin && endAligned <= maxX
        val x = when {
            !rtl && fitsStart -> startAligned
            fitsEnd -> endAligned
            fitsStart -> startAligned
            else -> (if (rtl) endAligned else startAligned).coerceIn(margin, maxX)
        }
        val roomAbove = anchorTop - margin
        val roomBelow = windowHeight - margin - anchorBottom
        val below = when {
            popupHeight <= roomAbove -> false
            popupHeight <= roomBelow -> true
            else -> roomBelow > roomAbove
        }
        val rawY = if (below) anchorBottom else anchorTop - popupHeight
        val maxY = (windowHeight - popupHeight - margin).coerceAtLeast(margin)
        val y = rawY.coerceIn(margin, maxY)
        return IntOffset(x, y) to PopupPlacement(below, centre - x)
    }
}

private class AnchoredPopupPosition(
    private val margin: Int,
    private val arrowOffset: Int,
    private val onPlaced: (PopupPlacement) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val (offset, placement) = PopupGeometry.place(
            anchorBounds.left, anchorBounds.top, anchorBounds.right, anchorBounds.bottom,
            windowSize.width, windowSize.height, popupContentSize.width, popupContentSize.height, margin,
            arrowOffset, layoutDirection == LayoutDirection.Rtl,
        )
        onPlaced(placement)
        return offset
    }
}

// Launcher3 popup dimens (res/values/dimens.xml) and ArrowPopup timings.
private val POPUP_MARGIN = 8.dp
private val POPUP_WIDTH = 216.dp
private val POPUP_WIDTH_LARGE_FONT = 260.dp
private const val LARGE_FONT_SCALE = 1.3f

/** Launcher3's 216 dp card, widened once text is scaled up so labels are not squeezed to an ellipsis. */
internal fun popupWidthFor(fontScale: Float): Dp = if (fontScale >= LARGE_FONT_SCALE) POPUP_WIDTH_LARGE_FONT else POPUP_WIDTH
private val POPUP_CORNER = 26.dp
private val POPUP_ELEVATION = 2.dp
private val ROW_HEIGHT = 52.dp
private val ROW_TEXT_SIZE = 14.sp
private val ROW_PADDING_END = 14.dp
private val TEXT_START = 54.dp
private val SHORTCUT_ICON_SIZE = 32.dp
private val SHORTCUT_ICON_START = 10.dp
private val SYSTEM_ICON_SIZE = 20.dp
private val SYSTEM_ICON_START = 16.dp
private val ICON_BUTTON_TOUCH = 48.dp
private val ICON_ROW_PADDING = 4.dp
private val ARROW_WIDTH = 12.dp
private val ARROW_HEIGHT = 10.dp
private val ARROW_OVERLAP = 1.dp
private val ARROW_TIP_RADIUS = 2.dp
private val ARROW_CENTER_OFFSET = 26.dp
private val CARD_GAP = 2.dp
private const val COLLAPSE_THRESHOLD = 6
private const val POPUP_START_SCALE = 0.5f
private const val POPUP_OVERSHOOT_SCALE = 1.02f
private const val POPUP_OPEN_MILLIS = 200
private const val POPUP_OVERSHOOT_MILLIS = 200
private const val POPUP_FADE_MILLIS = 83
private const val POPUP_CLOSE_MILLIS = 233
private const val POPUP_CLOSE_FADE_DELAY_MILLIS = 150
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private val OvershootSettle = CubicBezierEasing(0.3f, 0f, 0.33f, 1f)

/**
 * Lightweight 24dp Material-style vector icons not included in material-icons-core,
 * avoiding a dependency on material-icons-extended.
 */
object LauncherIcons {
    private val strokeColor = SolidColor(Color.Black)

    val RemoveCircle: ImageVector by lazy {
        vector("RemoveCircle") {
            strokedPath {
                circle(12f, 12f, 9f)
                moveTo(8f, 12f)
                lineTo(16f, 12f)
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        vector("VisibilityOff") {
            strokedPath {
                moveTo(2.5f, 12f)
                quadTo(12f, 5.2f, 21.5f, 12f)
                moveTo(2.5f, 12f)
                quadTo(12f, 18.8f, 21.5f, 12f)
                circle(12f, 12f, 2.7f)
                moveTo(4f, 4f)
                lineTo(20f, 20f)
            }
        }
    }

    val LayoutGrid: ImageVector by lazy {
        vector("LayoutGrid") {
            strokedPath {
                roundedRect(3.5f, 3.5f, 10.2f, 10.2f, 1.8f)
                roundedRect(13.8f, 3.5f, 20.5f, 10.2f, 1.8f)
                roundedRect(3.5f, 13.8f, 10.2f, 20.5f, 1.8f)
                roundedRect(13.8f, 13.8f, 20.5f, 20.5f, 1.8f)
            }
        }
    }

    val StylePalette: ImageVector by lazy {
        vector("StylePalette") {
            strokedPath {
                circle(12f, 8.6f, 4.4f)
                circle(8.6f, 14.6f, 4.4f)
                circle(15.4f, 14.6f, 4.4f)
            }
        }
    }

    val DisplayText: ImageVector by lazy {
        vector("DisplayText") {
            strokedPath {
                moveTo(3.5f, 6f)
                lineTo(14.5f, 6f)
                moveTo(9f, 6f)
                lineTo(9f, 19f)
                moveTo(14f, 11.5f)
                lineTo(20.5f, 11.5f)
                moveTo(17.25f, 11.5f)
                lineTo(17.25f, 19f)
            }
        }
    }

    val AppsGrid: ImageVector by lazy {
        vector("AppsGrid") {
            path(fill = strokeColor) {
                val coords = floatArrayOf(6f, 12f, 18f)
                for (y in coords) {
                    for (x in coords) {
                        circle(x, y, 1.65f)
                    }
                }
            }
        }
    }

    val Accessibility: ImageVector by lazy {
        vector("Accessibility") {
            strokedPath {
                circle(12f, 12f, 9.2f)
                moveTo(7.5f, 10.6f)
                lineTo(16.5f, 10.6f)
                moveTo(12f, 10.6f)
                lineTo(12f, 14.2f)
                moveTo(12f, 14.2f)
                lineTo(9.6f, 18f)
                moveTo(12f, 14.2f)
                lineTo(14.4f, 18f)
            }
            path(fill = strokeColor) {
                circle(12f, 7.6f, 1.35f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        vector("Folder") {
            strokedPath {
                moveTo(3.5f, 6.5f)
                quadTo(3.5f, 5f, 5f, 5f)
                lineTo(9.4f, 5f)
                lineTo(11.3f, 7f)
                lineTo(19f, 7f)
                quadTo(20.5f, 7f, 20.5f, 8.5f)
                lineTo(20.5f, 17.5f)
                quadTo(20.5f, 19f, 19f, 19f)
                lineTo(5f, 19f)
                quadTo(3.5f, 19f, 3.5f, 17.5f)
                close()
            }
        }
    }

    val EditPencil: ImageVector by lazy {
        vector("EditPencil") {
            strokedPath {
                moveTo(4f, 20f)
                lineTo(8.2f, 19.1f)
                lineTo(18.6f, 8.7f)
                quadTo(19.6f, 7.7f, 18.6f, 6.7f)
                lineTo(17.3f, 5.4f)
                quadTo(16.3f, 4.4f, 15.3f, 5.4f)
                lineTo(4.9f, 15.8f)
                close()
                moveTo(13.6f, 7.1f)
                lineTo(16.9f, 10.4f)
            }
        }
    }

    /** Focus options: an hourglass, so it never reads as "App info". */
    val Hourglass: ImageVector by lazy {
        vector("Hourglass") {
            strokedPath {
                moveTo(6f, 3.5f)
                lineTo(18f, 3.5f)
                moveTo(6f, 20.5f)
                lineTo(18f, 20.5f)
                moveTo(7.5f, 3.5f)
                quadTo(7.5f, 9f, 12f, 12f)
                quadTo(16.5f, 9f, 16.5f, 3.5f)
                moveTo(7.5f, 20.5f)
                quadTo(7.5f, 15f, 12f, 12f)
                quadTo(16.5f, 15f, 16.5f, 20.5f)
            }
        }
    }

    val MoveOut: ImageVector by lazy {
        vector("MoveOut") {
            strokedPath {
                moveTo(14f, 5f)
                lineTo(19f, 5f)
                lineTo(19f, 10f)
                moveTo(19f, 5f)
                lineTo(11f, 13f)
                moveTo(11f, 6.5f)
                lineTo(6.5f, 6.5f)
                quadTo(5f, 6.5f, 5f, 8f)
                lineTo(5f, 17.5f)
                quadTo(5f, 19f, 6.5f, 19f)
                lineTo(16f, 19f)
                quadTo(17.5f, 19f, 17.5f, 17.5f)
                lineTo(17.5f, 13f)
            }
        }
    }

    private fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.strokedPath(block: PathBuilder.() -> Unit) {
        path(
            stroke = strokeColor,
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundedRect(left: Float, top: Float, right: Float, bottom: Float, r: Float) {
        moveTo(left + r, top)
        lineTo(right - r, top)
        quadTo(right, top, right, top + r)
        lineTo(right, bottom - r)
        quadTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadTo(left, bottom, left, bottom - r)
        lineTo(left, top + r)
        quadTo(left, top, left + r, top)
        close()
    }
}

/**
 * The caret is a plain Canvas, so it never gets the glass backdrop the card paints through `frostedPanel`.
 * When the card fill is suppressed for glass ([container] is transparent) the caret falls back to the tint at
 * the same minimum alpha `frostedPanel` lays over the backdrop, so it joins the card instead of vanishing.
 */
internal fun caretFillColor(container: Color, tint: Color): Color =
    if (container.alpha == 0f) tint.copy(alpha = maxOf(tint.alpha, GLASS_CARET_MIN_ALPHA)) else container

private const val GLASS_CARET_MIN_ALPHA = 0.55f
