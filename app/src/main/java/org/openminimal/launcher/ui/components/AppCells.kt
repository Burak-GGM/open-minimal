package org.openminimal.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick as semanticClick
import androidx.compose.ui.semantics.onLongClick as semanticLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.wallpaperLabelShadow

@Immutable
data class MenuAction(
    val label: String,
    val icon: ImageVector? = null,
    val group: MenuActionGroup = MenuActionGroup.PLACEMENT,
    val destructive: Boolean = false,
    val subject: AppEntry? = null,
    /** When true, exposed only as a TalkBack custom action and omitted from the visual popup menu. */
    val accessibilityOnly: Boolean = false,
    val onClick: () -> Unit,
) {
    constructor(label: String, onClick: () -> Unit) : this(label = label, icon = null, onClick = onClick)
}

/**
 * A cell's long-press actions, built the first time something needs them: a hold, or accessibility asking for
 * custom actions. A flung drawer composes several cells a frame and almost never opens their menus, so building
 * eight actions (with their string lookups and placement checks) for each was work thrown away.
 *
 * Stable: the lists are computed once per instance and never change, and equality is identity. Callers
 * `remember` an instance keyed on what [build] reads, exactly as they would remember a built list.
 */
@Stable
class MenuActions(
    /** Whether the popup has visible rows, when the caller knows without building them (apps always have App info). */
    private val knownHasVisual: Boolean? = null,
    build: () -> List<MenuAction>,
) {
    private var builder: (() -> List<MenuAction>)? = build
    private var built: ImmutableList<MenuAction>? = null
    private var builtVisual: ImmutableList<MenuAction>? = null

    /** Every action, including the TalkBack-only ones. */
    val all: ImmutableList<MenuAction>
        get() = built ?: builder!!().toImmutableList().also { built = it; builder = null }

    /** The rows the popup shows. */
    val visual: ImmutableList<MenuAction>
        get() = builtVisual ?: all.filterNot { it.accessibilityOnly }.toImmutableList().also { builtVisual = it }

    val hasVisual: Boolean get() = knownHasVisual ?: visual.isNotEmpty()

    companion object {
        /** Wraps actions that are already built. */
        fun of(actions: List<MenuAction>): MenuActions = MenuActions { actions }
    }
}

/** Text colors for content that sits on the wallpaper rather than on a surface. */
@Composable
fun wallpaperTextStyle(base: TextStyle, color: Color): TextStyle {
    val tokens = LocalStyleTokens.current
    val withFont = if (base.fontFamily == null) base.copy(fontFamily = tokens.fontFamily) else base
    val shadow = wallpaperLabelShadow(
        textColor = color,
        enabled = tokens.labelShadow,
        hasBackingPill = tokens.labelBacking != null,
    )
    return withFont.copy(color = color, shadow = shadow)
}

/**
 * Draws a subtle opaque backing pill behind raw wallpaper text when Contrast boost is enabled.
 * Returns the modifier unchanged when Contrast boost is off.
 */
@Composable
fun Modifier.wallpaperLabelPill(
    horizontalPadding: Dp = 6.dp,
    verticalPadding: Dp = 2.dp,
    corner: Dp = 8.dp,
): Modifier {
    val tokens = LocalStyleTokens.current
    val backing = tokens.labelBacking ?: return this
    val shape = RoundedCornerShape(corner)
    return this
        .clip(shape)
        .background(backing, shape)
        .let { m -> tokens.labelBackingBorder?.let { m.border(1.dp, it, shape) } ?: m }
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
}

/**
 * Wraps [content] in a tap/long-press target. Long-press opens [actions]; the same actions are also
 * exposed as accessibility custom actions so no feature depends on the gesture.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTarget(
    onClick: (AppLaunchSource?) -> Unit,
    actions: MenuActions,
    modifier: Modifier = Modifier,
    headerApp: AppEntry? = null,
    headerContent: (@Composable () -> Unit)? = null,
    longClickLabel: String? = null,
    drag: AppDrag? = null,
    swipeToMenu: Boolean = false,
    accessibilityLabel: String? = headerApp?.label,
    announceNotifications: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    val unread = rememberNotificationCount(headerApp, enabled = announceNotifications)
    val unreadDescription = if (unread > 0) {
        pluralStringResource(R.plurals.vertical_notifications_count, unread, unread)
    } else null
    val launch = if (headerApp != null) rememberLaunchAnchor() else null
    val click = { onClick(launch?.capture()) }
    var menuOpen by remember { mutableStateOf(false) }
    // The popup opens while the finger is still down, so it must not take focus or touches until the finger lifts.
    var menuFocusable by remember { mutableStateOf(true) }
    // A cell that was never long-pressed (nearly all of a flung drawer) never composes its popup menu.
    var menuMounted by remember { mutableStateOf(false) }
    val showOptionsLabel = longClickLabel ?: stringResource(R.string.action_show_app_options)
    fun openMenu(focusable: Boolean) {
        if (!actions.hasVisual) return
        menuFocusable = focusable
        menuMounted = true
        menuOpen = true
    }
    val interaction = if (drag == null) {
        val hasMenu = actions.hasVisual
        Modifier.combinedClickable(
            role = Role.Button,
            onClick = click,
            onLongClick = if (hasMenu) ({ openMenu(focusable = true) }) else null,
            onLongClickLabel = if (hasMenu) showOptionsLabel else null,
        )
    } else Modifier.reorderableApp(
        drag = drag,
        onTap = click,
        hold = HoldCallbacks(
            onHold = { openMenu(focusable = false) },
            onDragStart = { menuOpen = false },
            onRelease = { menuFocusable = true },
            onOptions = { openMenu(focusable = true) },
        ),
        optionsLabel = showOptionsLabel,
        menuOpen = menuOpen,
    )
    val swipe = if (swipeToMenu && actions.hasVisual) {
        rememberRowSwipeController(
            menuOpen = menuOpen,
            onOpen = ::openMenu,
            onRelease = { menuFocusable = true },
            onCancel = { menuOpen = false },
        )
    } else null
    Box(
        modifier
            .then(launch?.targetModifier ?: Modifier)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                if (accessibilityLabel != null) contentDescription = accessibilityLabel
                if (unreadDescription != null) stateDescription = unreadDescription
                // Runs only when semantics are read (accessibility), so the actions are not built for a fling.
                val all = actions.all
                if (all.isNotEmpty()) {
                    customActions = all.map { action -> CustomAccessibilityAction(action.label) { action.onClick(); true } }
                }
            }
            .then(interaction)
            .then(swipe?.pointerModifier ?: Modifier),
    ) {
        if (swipe != null && swipe.showIndicator) {
            RowSwipeHint(
                alpha = swipe::indicatorAlpha,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }
        val translateModifier = if (swipe != null) {
            Modifier.graphicsLayer { translationX = swipe.translationPx }
        } else Modifier
        val contentModifier = launch?.contentModifier ?: Modifier
        if (accessibilityLabel == null) {
            if (swipe != null) {
                Box(translateModifier, propagateMinConstraints = true) { content(contentModifier) }
            } else {
                content(contentModifier)
            }
        } else {
            Box(translateModifier.clearAndSetSemantics {}, propagateMinConstraints = true) { content(contentModifier) }
        }
        if (menuMounted) {
            val visual = actions.visual
            if (visual.isNotEmpty()) {
                AppContextMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    actions = visual,
                    headerApp = headerApp,
                    headerContent = headerContent,
                    focusable = menuFocusable,
                )
            }
        }
    }
}

@Composable
fun GridAppCell(
    app: AppEntry,
    iconSize: androidx.compose.ui.unit.Dp,
    labelSp: Float,
    showLabel: Boolean,
    contentColor: Color,
    onWallpaper: Boolean,
    onClick: (AppLaunchSource?) -> Unit,
    actions: MenuActions,
    modifier: Modifier = Modifier,
    drag: AppDrag? = null,
    fillHeight: Boolean = false,
    folderPreview: Boolean = false,
    reduceMotion: Boolean = false,
    labelLines: Int = 2,
    labelAlpha: (() -> Float)? = null,
) {
    AppTarget(
        onClick = onClick,
        actions = actions,
        modifier = modifier,
        headerApp = app,
        drag = drag,
    ) {
        GridAppCellContent(
            app = app,
            iconSize = iconSize,
            labelSp = labelSp,
            showLabel = showLabel,
            contentColor = contentColor,
            onWallpaper = onWallpaper,
            fillHeight = fillHeight,
            launchModifier = it,
            folderPreview = folderPreview,
            reduceMotion = reduceMotion,
            labelLines = labelLines,
            labelAlpha = labelAlpha,
        )
    }
}

/**
 * The picture of a grid icon: the icon with its label under it. With [fillHeight] the pair is centred in
 * the cell it is given, as on the paged home where a cell's height follows the screen. The dragged copy
 * of an icon draws the same content, so the two always match.
 */
@Composable
fun GridAppCellContent(
    app: AppEntry,
    iconSize: androidx.compose.ui.unit.Dp,
    labelSp: Float,
    showLabel: Boolean,
    contentColor: Color,
    onWallpaper: Boolean,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    folderPreview: Boolean = false,
    reduceMotion: Boolean = false,
    labelLines: Int = 2,
    /** Read while drawing, so a label can fade (an open folder's) without recomposing the cell. */
    labelAlpha: (() -> Float)? = null,
    launchModifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val base = TextStyle(fontSize = labelSp.sp, fontWeight = tokens.labelWeight, textAlign = TextAlign.Center, lineHeight = (labelSp * 1.2f).sp)
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
            .padding(vertical = if (fillHeight && labelLines == 1) 2.dp else 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (fillHeight) Arrangement.Center else Arrangement.Top,
    ) {
        // "Text only" home cells (set in appearance) drop the icon and always keep the label.
        val textOnly = tokens.homeTextOnly && onWallpaper
        if (!textOnly) {
            // The folder-drop ring (an animation, a coroutine and a layer) joins a cell the first time a drag
            // offers it as a folder, then stays for its exit animation. Drawer cells, never folder targets,
            // and home cells no drag has hovered never compose it.
            val ringUsed = remember { booleanArrayOf(false) }
            if (folderPreview) ringUsed[0] = true
            Box(modifier, contentAlignment = Alignment.Center) {
                if (ringUsed[0]) FolderPreviewRing(iconSize, active = folderPreview, reduceMotion = reduceMotion)
                AppIcon(app, iconSize, modifier = launchModifier)
            }
        }
        if (showLabel || textOnly) {
            Text(
                text = app.label,
                style = if (onWallpaper) wallpaperTextStyle(base, contentColor) else base.copy(color = contentColor),
                maxLines = labelLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = if (onWallpaper && tokens.labelBacking != null) 4.dp else 6.dp)
                    .let { m -> labelAlpha?.let { a -> m.graphicsLayer { alpha = a() } } ?: m }
                    .let { m -> if (onWallpaper) m.wallpaperLabelPill() else m }
                    .then(if (textOnly) launchModifier else Modifier),
            )
        }
    }
}

/**
 * Callbacks of a hold-and-drag. Positions are the finger in root (window) pixels, which stay valid while
 * the pressed icon scrolls or its page changes; [start] also gets the pressed item's centre. [finish]
 * gets `committed = false` when the drag is abandoned, and `pointerCancelled = true` when the system took
 * the gesture away (ACTION_CANCEL) rather than the finger lifting.
 */
class AppDrag(
    val start: (finger: Offset, itemCenter: Offset) -> Unit,
    val move: (finger: Offset) -> Unit,
    val finish: (committed: Boolean, pointerCancelled: Boolean) -> Unit,
)

/** What a hold does around the drag itself: the popup opens on the hold and closes as soon as the drag starts. */
private class HoldCallbacks(
    val onHold: () -> Unit,
    val onDragStart: () -> Unit,
    val onRelease: () -> Unit,
    /** The accessibility long-click, which has no gesture to hand off. */
    val onOptions: () -> Unit,
)

/**
 * One uninterrupted gesture, as on Pixel Launcher: press, hold (the icon lifts, the popup opens and a haptic
 * plays), then moving past touch slop closes the popup and carries the icon. Before the hold, scrolling
 * ancestors keep the gesture; after it this node owns the pointer until it lifts.
 */
@Composable
private fun Modifier.reorderableApp(
    drag: AppDrag,
    onTap: () -> Unit,
    hold: HoldCallbacks,
    optionsLabel: String,
    menuOpen: Boolean,
): Modifier {
    val currentDrag by rememberUpdatedState(drag)
    val tap by rememberUpdatedState(onTap)
    val currentHold by rememberUpdatedState(hold)
    val haptics = LocalLauncherHaptics.current
    // Read only when a hold starts or moves, so a plain holder: no snapshot write per placement.
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val lift = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)
    fun setLifted(lifted: Boolean) {
        // Reduce motion: no hold-lift scale; the haptic and the popup still mark the hold.
        if (reduceMotion) return
        scope.launch { lift.animateTo(if (lifted) HOLD_LIFT_SCALE else 1f, tween(HOLD_LIFT_MILLIS)) }
    }
    // The icon stays lifted while its popup is open and settles when the popup closes.
    val popupOpen by rememberUpdatedState(menuOpen)
    LaunchedEffect(menuOpen) { if (!menuOpen) lift.animateTo(1f, tween(HOLD_LIFT_MILLIS)) }
    return this
        .onPlaced { placed[0] = it }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            semanticClick { tap(); true }
            semanticLongClick(optionsLabel) { currentHold.onOptions(); true }
        }
        .onKeyEvent {
            if (it.key != Key.Enter && it.key != Key.DirectionCenter && it.key != Key.Spacebar) return@onKeyEvent false
            if (it.type == KeyEventType.KeyUp) tap()
            true
        }
        .focusable()
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var lastPosition = down.position
                val endedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent()
                        // A second finger means a pinch or an accident, not a hold.
                        if (event.changes.size > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            // A consumed release is a cancel the system sent, not a tap.
                            if (!change.isConsumed) {
                                change.consume()
                                tap()
                            }
                            break
                        }
                        lastPosition = change.position
                        // Only real movement ends the wait. A pager that is still settling consumes every move
                        // from the first pixel, and treating that as a scroll made holds right after a page
                        // swipe fail; a scroll that actually takes over moves the finger past slop anyway.
                        if ((lastPosition - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                    true
                }
                if (endedBeforeHold == true) return@awaitEachGesture
                haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                setLifted(true)
                currentHold.onHold()
                var dragging = false
                var released = false
                var cancelled = false
                // Local positions move with the item (a page can scroll under a still finger); root ones do not.
                fun root(position: Offset): Offset = placed[0]?.takeIf { it.isAttached }?.localToRoot(position) ?: position
                try {
                    while (true) {
                        // Claim held movement before an ancestor can start scrolling with it. Other fingers are
                        // ignored: a palm or a second touch must not drop or cancel what the first one holds.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            // Compose turns ACTION_CANCEL into an already consumed release.
                            if (change.isConsumed) cancelled = true else released = true
                            change.consume()
                            break
                        }
                        change.consume()
                        if (dragging) {
                            currentDrag.move(root(change.position))
                        } else if ((change.position - lastPosition).getDistance() >= viewConfiguration.touchSlop) {
                            dragging = true
                            currentHold.onDragStart()
                            val size = placed[0]?.size
                            val center = size?.let { root(Offset(it.width / 2f, it.height / 2f)) } ?: root(lastPosition)
                            // Pass the hold position (lastPosition) so grab = hold - center does not absorb the first move jump.
                            currentDrag.start(root(lastPosition), center)
                            currentDrag.move(root(change.position))
                        }
                    }
                } finally {
                    // Runs on lift, on cancel and when this node leaves composition mid-gesture.
                    if (dragging || !popupOpen) scope.launch { lift.snapTo(1f) }
                    if (dragging) {
                        currentDrag.finish(released || cancelled, cancelled)
                    } else if (released) {
                        currentHold.onRelease()
                    } else {
                        currentHold.onDragStart()
                    }
                }
            }
        }
        .graphicsLayer {
            scaleX = lift.value
            scaleY = lift.value
        }
}

private const val HOLD_LIFT_SCALE = 1.08f
private const val HOLD_LIFT_MILLIS = 110
