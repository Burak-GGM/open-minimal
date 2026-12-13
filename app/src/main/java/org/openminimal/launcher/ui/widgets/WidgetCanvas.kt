package org.openminimal.launcher.ui.widgets

import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.RestoredWidgetPlaceholder
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.ui.components.AccessibilitySemantics
import org.openminimal.launcher.ui.home.SETTLE_MILLIS
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.widget.AtAGlanceSettings
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.WidgetAvailability
import org.openminimal.launcher.widget.WidgetEdge
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec
import org.openminimal.launcher.widget.WidgetItem
import org.openminimal.launcher.widget.WidgetSizeDp

private fun WidgetGridSpec.x(rect: CellRect): Dp = ((cellWidthDp + spacingDp) * rect.x).dp
private fun WidgetGridSpec.y(rect: CellRect): Dp = ((cellHeightDp + spacingDp) * rect.y).dp

private const val WIDGET_LIFT_SCALE = 0.03f
private const val WIDGET_LIFT_ELEVATION_DP = 8f
private const val RESIZE_FRAME_MILLIS = 150
private const val WIDGET_GHOST_Z = 10f

/** Smallest touch target Android accessibility guidance allows. */
private const val MIN_TOUCH_TARGET_DP = 48f

/**
 * Keeps the widget layer in step with the home grid: tells the controller which grid the pages draw with,
 * re-fits stored widgets when it changes (columns or rows) and lets Back leave edit or drag mode. Compose it
 * once next to the pages, not once per page.
 */
@Composable
fun WidgetGridSync(controller: WidgetController, grid: WidgetGridSpec) {
    val state by controller.state.collectAsStateWithLifecycle()
    SideEffect { controller.grid = grid }
    LaunchedEffect(grid, state.loaded, state.rects) { if (state.loaded) controller.fit(grid) }
    BackHandler(enabled = controller.dragging) { controller.cancelDrag() }
    BackHandler(enabled = controller.editing) { controller.clearSelection() }
}

/**
 * Draws the widgets of one home [page] at their cell positions as real `AppWidgetHostView`s.
 *
 * Place it in the same box as that page's icon grid, with [grid] using the same column count, row count
 * and cell size as the icons. It fills its parent and has no pointer handling of its own, so touches
 * outside widgets reach whatever sits beneath it. Cells widgets occupy must be left empty by the icon grid.
 */
@Composable
internal fun WidgetCanvas(
    controller: WidgetController,
    grid: WidgetGridSpec,
    page: Int,
    gridIconDp: Float,
    reduceMotion: Boolean,
    onOpenCalendar: (AppLaunchSource?) -> Unit,
    modifier: Modifier = Modifier,
    atAGlanceSettings: AtAGlanceSettings = AtAGlanceSettings(),
    hasCalendarPermission: Boolean = false,
    placeholders: List<RestoredWidgetPlaceholder> = emptyList(),
    resolvedProviders: Map<String, ResolvedRestoredProvider> = emptyMap(),
    appsByPackageProfile: Map<Pair<String, Long?>, AppEntry> = emptyMap(),
    onTapPlaceholder: (RestoredWidgetPlaceholder) -> Unit = {},
    onDismissPlaceholder: (RestoredWidgetPlaceholder) -> Unit = {},
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val dropPreview = controller.dragDropHover?.rect?.takeIf { controller.activelyDragging && it.page == page }
    val visibleItems = state.items.filter {
        it.placement.rect.page == page && WidgetGrid.inBounds(it.placement.rect, grid.columns, grid.rows)
    }
    val visiblePlaceholders = placeholders.filter {
        it.rect.page == page && WidgetGrid.inBounds(it.rect, grid.columns, grid.rows)
    }
    if (visibleItems.isEmpty() && visiblePlaceholders.isEmpty() && dropPreview == null) return

    Box(modifier.fillMaxSize()) {
        if (dropPreview != null) {
            Box(
                Modifier
                    .offset(grid.x(dropPreview), grid.y(dropPreview))
                    .size(grid.widthDp(dropPreview.spanX).dp, grid.heightDp(dropPreview.spanY).dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
            )
        }
        visibleItems.forEach { item ->
            key(item.placement.appWidgetId) {
                WidgetCell(item, grid, controller, gridIconDp, onOpenCalendar, atAGlanceSettings, hasCalendarPermission)
            }
        }
        visiblePlaceholders.forEach { placeholder ->
            key("restored-${placeholder.id}") {
                RestoredPlaceholderCell(
                    placeholder = placeholder,
                    resolved = resolvedProviders[placeholder.provider],
                    appEntry = matchProviderApp(placeholder.provider, appsByPackageProfile),
                    grid = grid,
                    controller = controller,
                    onTap = { onTapPlaceholder(placeholder) },
                    onDismiss = { onDismissPlaceholder(placeholder) },
                )
            }
        }
        val selected = visibleItems.firstOrNull { it.placement.appWidgetId == controller.selectedId }
        if (selected != null) {
            key(selected.placement.appWidgetId) { ResizeFrame(selected, grid, controller, reduceMotion) }
        }
    }
}

/**
 * Floating copy of the lifted/dragged widget, drawn above the pager so it follows the finger
 * across pages with lift scale + shadow and glides smoothly to its drop target on release.
 */
@Composable
fun WidgetDragGhost(controller: WidgetController, reduceMotion: Boolean) {
    if (!controller.dragging) return
    val density = LocalDensity.current
    val tokens = LocalStyleTokens.current
    var rootOriginWindow by remember { mutableStateOf(Offset.Zero) }
    val settle = remember { Animatable(0f) }
    LaunchedEffect(controller.dragPhase, controller.dragSettleCenter) {
        if (controller.dragPhase == WidgetDragPhase.SETTLING && controller.dragSettleCenter != null) {
            settle.snapTo(0f)
            settle.animateTo(1f, tween(if (reduceMotion) 0 else SETTLE_MILLIS))
            controller.settledDrag()
        } else {
            settle.snapTo(0f)
        }
    }
    val widthDp = controller.draggedWidthDp.coerceAtLeast(1f)
    val heightDp = controller.draggedHeightDp.coerceAtLeast(1f)
    val widthPx = with(density) { widthDp.dp.roundToPx() }
    val heightPx = with(density) { heightDp.dp.roundToPx() }
    val liftPx = with(density) { WIDGET_LIFT_ELEVATION_DP.dp.toPx() }
    val bitmap = controller.draggedSnapshot
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val shape = RoundedCornerShape(16.dp)
    val label = controller.draggedLabel ?: stringResource(R.string.widget_default_label)

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(WIDGET_GHOST_Z)
            .onGloballyPositioned { rootOriginWindow = it.positionInWindow() },
    ) {
        Box(
            Modifier
                .size(widthDp.dp, heightDp.dp)
                .offset {
                    val held = if (controller.dragPhase == WidgetDragPhase.LIFTED) {
                        controller.dragOriginCenter
                    } else {
                        controller.dragPointer - controller.dragGrab
                    }
                    val pivot = controller.dragPagesPivot
                    val to = controller.dragSettleCenter?.let { pivot + (it - pivot) * controller.dragPagesScale }
                    val centre = if (to == null) held else held + (to - held) * settle.value
                    IntOffset(
                        (centre.x - rootOriginWindow.x - widthPx / 2f).roundToInt(),
                        (centre.y - rootOriginWindow.y - heightPx / 2f).roundToInt(),
                    )
                }
                .graphicsLayer {
                    val lift = 1f - settle.value
                    val scale = if (reduceMotion) 1f else {
                        (1f + WIDGET_LIFT_SCALE) * lift + controller.dragPagesScale * settle.value
                    }
                    scaleX = scale
                    scaleY = scale
                    shadowElevation = liftPx * lift
                    this.shape = shape
                    clip = false
                },
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    // A picker preview may not have the widget's exact aspect ratio; a widget's own snapshot always does.
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(tokens.container.copy(alpha = 0.25f))
                        .border(1.dp, tokens.onContainer.copy(alpha = 0.22f), shape),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(tokens.container.copy(alpha = 0.92f))
                        .border(1.dp, tokens.onContainer.copy(alpha = 0.30f), shape)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = tokens.onContainer,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetCell(
    item: WidgetItem,
    grid: WidgetGridSpec,
    controller: WidgetController,
    gridIconDp: Float,
    onOpenCalendar: (AppLaunchSource?) -> Unit,
    atAGlanceSettings: AtAGlanceSettings,
    hasCalendarPermission: Boolean,
) {
    val rect = item.placement.rect
    val id = item.placement.appWidgetId
    val selected = controller.selectedId == id
    val holding = controller.isHolding(id)
    val context = LocalContext.current
    val view = remember(id, item.availability) {
        if (item.internal == null && item.availability == WidgetAvailability.AVAILABLE) {
            controller.createView(context, id)
        } else null
    }
    val label = item.label
        ?: if (item.internal != null) stringResource(R.string.widget_at_a_glance_label) else stringResource(R.string.widget_default_label)
    val description = stringResource(R.string.widget_cell_description, label, rect.spanX, rect.spanY)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val actions = widgetActions(item, grid, controller, rtl)

    Box(
        Modifier
            .offset(grid.x(rect), grid.y(rect))
            .size(grid.widthDp(rect.spanX).dp, grid.heightDp(rect.spanY).dp)
            .graphicsLayer { alpha = if (holding) 0f else 1f }
            .semantics {
                contentDescription = description
                customActions = actions
            }
            .zIndex(if (selected) 1f else 0f),
    ) {
        if (item.internal == InternalWidget.AT_A_GLANCE) {
            val iconStart = ((grid.cellWidthDp - gridIconDp) / 2).coerceAtLeast(0f).dp
            AtAGlanceWidget(
                id = id,
                controller = controller,
                startPadding = iconStart,
                settings = atAGlanceSettings,
                hasCalendarPermission = hasCalendarPermission,
                onOpenCalendar = onOpenCalendar,
            )
        } else if (view != null) {
            HostedWidget(view, item, grid, controller)
        } else {
            UnavailableWidget(Modifier.widgetTouch(onTap = {}, controller, id))
        }
        if (selected || holding) {
            EditBody(controller, id) {
                (view as? LauncherAppWidgetHostView)?.captureSnapshot()
            }
        } else if (controller.editing) {
            // Another widget is being edited: a tap here only leaves that mode, it never reaches this widget.
            Box(Modifier.fillMaxSize().exitWidgetEditOnTap(controller))
        }
        if (selected && item.canReconfigure) {
            WidgetActionBar(item, controller)
        }
    }
}

@Composable
private fun HostedWidget(view: AppWidgetHostView, item: WidgetItem, grid: WidgetGridSpec, controller: WidgetController) {
    val id = item.placement.appWidgetId
    val size = WidgetSizeDp(grid.widthDp(item.placement.rect.spanX), grid.heightDp(item.placement.rect.spanY))
    val swipeUp = controller.onSwipeUp
    val swipeDown = controller.onSwipeDown
    val haptics = LocalLauncherHaptics.current
    AndroidView(
        factory = { ctx -> WidgetFrame(ctx).also { it.attachHost(view) } },
        update = { frame ->
            frame.attachHost(view)
            frame.host()?.let { host ->
                host.onSwipeUp = swipeUp
                host.onSwipeDown = swipeDown
                host.swipesEnabled = { !controller.editing && !controller.dragging && controller.swipesAllowed() }
                host.longPressEnabled = { !controller.editing && !controller.dragging && controller.swipesAllowed() }
                host.onLongPressHaptic = { if (!controller.layoutLocked) haptics.perform(LauncherHaptic.LONG_PRESS_LIFT) }
                host.onLongPressLift = { finger, center, snapshot ->
                    controller.liftWidget(id, finger, center, snapshot)
                }
                host.onDragStart = { finger -> controller.startDraggingWidget(id, finger) }
                host.onDragMove = { finger -> controller.moveDraggedWidget(id, finger) }
                host.onDragDrop = { finger ->
                    controller.moveDraggedWidget(id, finger)
                    controller.dropDraggedWidget(id)
                }
                host.onDragCancel = { controller.cancelDrag() }
                host.onLongPressReleaseWithoutMove = { controller.releaseWithoutMoving(id) }
            }
            frame.reportSize(size)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Shown in the same draggable cell when the provider is temporarily unavailable. */
@Composable
private fun UnavailableWidget(modifier: Modifier) {
    val tokens = LocalStyleTokens.current
    Column(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(tokens.containerCorner))
            .background(tokens.container)
            .padding(12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.widget_unavailable_title), color = tokens.onContainer, style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.widget_unavailable_body), color = tokens.onContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
    }
}

/** Keeps the body available for dragging while the frame owns the resize handles. */
@Composable
private fun EditBody(
    controller: WidgetController,
    id: Int,
    captureSnapshot: () -> Bitmap?,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .onPlaced { coordinates = it }
            .pointerInput(controller, id) {
                detectDragGestures(
                    orientationLock = null,
                    onDragStart = { down, trigger, _ ->
                        val coords = coordinates?.takeIf { it.isAttached } ?: return@detectDragGestures
                        val centre = coords.localToWindow(Offset(size.width / 2f, size.height / 2f))
                        controller.liftWidget(id, coords.localToWindow(down.position), centre, captureSnapshot())
                        controller.startDraggingWidget(id, coords.localToWindow(trigger.position))
                    },
                    onDrag = { change, _ ->
                        coordinates?.takeIf { it.isAttached }?.let {
                            controller.moveDraggedWidget(id, it.localToWindow(change.position))
                        }
                    },
                    onDragEnd = { up ->
                        coordinates?.takeIf { it.isAttached }?.let {
                            controller.moveDraggedWidget(id, it.localToWindow(up.position))
                        }
                        controller.dropDraggedWidget(id)
                    },
                    onDragCancel = { if (controller.isHolding(id)) controller.cancelDrag() },
                    shouldAwaitTouchSlop = { true },
                )
            }
            // Block taps on the provider while the editing frame is visible.
            .pointerInput(Unit) { detectTapGestures { } },
    )
}

@Composable
private fun ResizeFrame(
    item: WidgetItem,
    grid: WidgetGridSpec,
    controller: WidgetController,
    reduceMotion: Boolean,
) {
    val id = item.placement.appWidgetId
    val rect = controller.resizePreview?.rect ?: item.placement.rect
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val stepX = with(density) { (grid.cellWidthDp + grid.spacingDp).dp.toPx() }
    val stepY = with(density) { (grid.cellHeightDp + grid.spacingDp).dp.toPx() }
    val bounds = controller.boundsOf(item, grid)
    val horizontal = bounds.minX < bounds.maxX
    val vertical = bounds.minY < bounds.maxY
    val motion = tween<Dp>(if (reduceMotion) 0 else RESIZE_FRAME_MILLIS)
    val x by animateDpAsState(grid.x(rect), motion, label = "widget frame x")
    val y by animateDpAsState(grid.y(rect), motion, label = "widget frame y")
    val width by animateDpAsState(grid.widthDp(rect.spanX).dp, motion, label = "widget frame width")
    val height by animateDpAsState(grid.heightDp(rect.spanY).dp, motion, label = "widget frame height")
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .zIndex(2f)
            .offset { IntOffset(x.roundToPx(), y.roundToPx()) }
            .size(width, height)
            .drawBehind {
                val radius = 4.dp.toPx()
                // Inset the line by a dot radius so dots stay visible at the pager edges.
                val left = radius
                val right = size.width - radius
                val top = radius
                val bottom = size.height - radius
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(1.5.dp.toPx()),
                )
                if (horizontal) {
                    drawCircle(accent, radius, Offset(left, center.y))
                    drawCircle(accent, radius, Offset(right, center.y))
                }
                if (vertical) {
                    drawCircle(accent, radius, Offset(center.x, top))
                    drawCircle(accent, radius, Offset(center.x, bottom))
                }
            },
    ) {
        // "End" is the layout's trailing side, so the handle that grows toward it mirrors in RTL.
        if (horizontal) {
            EdgeHandle(WidgetEdge.RIGHT, Alignment.CenterEnd, controller, id, stepX, rtl, stringResource(R.string.widget_handle_end))
            EdgeHandle(WidgetEdge.LEFT, Alignment.CenterStart, controller, id, stepX, rtl, stringResource(R.string.widget_handle_start))
        }
        if (vertical) {
            EdgeHandle(WidgetEdge.TOP, Alignment.TopCenter, controller, id, stepY, rtl, stringResource(R.string.widget_handle_top))
            EdgeHandle(WidgetEdge.BOTTOM, Alignment.BottomCenter, controller, id, stepY, rtl, stringResource(R.string.widget_handle_bottom))
        }
    }
}

@Composable
private fun BoxScope.EdgeHandle(
    edge: WidgetEdge,
    alignment: Alignment,
    controller: WidgetController,
    id: Int,
    stepPx: Float,
    rtl: Boolean,
    label: String,
) {
    val horizontal = edge == WidgetEdge.LEFT || edge == WidgetEdge.RIGHT
    // Positive drag along this sign always means "bigger" for the edge.
    val growSign = when (edge) {
        WidgetEdge.RIGHT -> if (rtl) -1f else 1f
        WidgetEdge.LEFT -> if (rtl) 1f else -1f
        WidgetEdge.BOTTOM -> 1f
        WidgetEdge.TOP -> -1f
    }
    val haptics = LocalLauncherHaptics.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        Modifier
            .align(alignment)
            .size(48.dp)
            .semantics { contentDescription = label }
            .onPlaced { coordinates = it }
            .pointerInput(edge, id, stepPx, rtl, haptics) {
                // A moving frame changes the handle's local origin while the finger stays in place.
                fun inWindow(position: Offset): Offset =
                    coordinates?.takeIf { it.isAttached }?.localToWindow(position) ?: position
                var start = Offset.Zero
                detectDragGestures(
                    orientationLock = if (horizontal) Orientation.Horizontal else Orientation.Vertical,
                    onDragStart = { down, _, _ -> start = inWindow(down.position) },
                    onDrag = { change, _ ->
                        val distance = inWindow(change.position) - start
                        val pixels = if (horizontal) distance.x else distance.y
                        if (controller.updateResize(id, edge, WidgetGrid.dragToCells(pixels * growSign, stepPx))) {
                            haptics.perform(LauncherHaptic.WIDGET_RESIZE_STEP)
                        }
                    },
                    onDragEnd = { controller.finishResize(id) },
                    onDragCancel = { controller.cancelResize() },
                    shouldAwaitTouchSlop = { true },
                )
            },
    )
}

/**
 * Provider configuration stays available alongside the resize frame when the provider supports it.
 */
@Composable
private fun WidgetActionBar(item: WidgetItem, controller: WidgetController) {
    val tokens = LocalStyleTokens.current
    val id = item.placement.appWidgetId
    Popup(
        popupPositionProvider = remember { BelowOrAbove },
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(tokens.menuCorner))
                .background(tokens.menuContainer)
                .let { m -> tokens.menuBorder?.let { m.border(tokens.borderWidth, it, RoundedCornerShape(tokens.menuCorner)) } ?: m }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(stringResource(R.string.widget_action_settings), tokens.onContainer) { controller.reconfigure(id) }
        }
    }
}

@Composable
private fun BarButton(text: String, color: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp),
    ) {
        Text(text, color = color)
    }
}

/** Centers the bar under the widget, or above it when there is no room below, and keeps it on screen. */
private object BelowOrAbove : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.bottom
        val y = if (below + popupContentSize.height <= windowSize.height) below
        else (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/** Accessibility actions on the widget itself, available without entering edit mode (TalkBack fallback). */
@Composable
private fun widgetActions(
    item: WidgetItem,
    grid: WidgetGridSpec,
    controller: WidgetController,
    rtl: Boolean,
): List<CustomAccessibilityAction> {
    val id = item.placement.appWidgetId
    val left = if (rtl) 1 else -1
    val available = AccessibilitySemantics.widgetActionAvailability(
        rect = item.placement.rect,
        bounds = controller.boundsOf(item, grid),
        grid = grid,
        rtl = rtl,
    )
    val edit = stringResource(R.string.widget_action_edit)
    val done = stringResource(R.string.widget_action_done)
    val wider = stringResource(R.string.widget_action_wider)
    val narrower = stringResource(R.string.widget_action_narrower)
    val taller = stringResource(R.string.widget_action_taller)
    val shorter = stringResource(R.string.widget_action_shorter)
    val moveLeft = stringResource(R.string.widget_action_move_left)
    val moveRight = stringResource(R.string.widget_action_move_right)
    val moveUp = stringResource(R.string.widget_action_move_up)
    val moveDown = stringResource(R.string.widget_action_move_down)
    val settings = stringResource(R.string.widget_action_settings)
    val remove = stringResource(R.string.widget_action_remove)
    val previousPage = stringResource(R.string.home_move_to_previous_page)
    val nextPage = stringResource(R.string.home_move_to_next_page)
    // The layout lock leaves only the provider's own settings; every other action rearranges the home.
    if (controller.layoutLocked) {
        return if (item.canReconfigure) listOf(CustomAccessibilityAction(settings) { controller.reconfigure(id); true }) else emptyList()
    }
    return buildList {
        if (controller.selectedId == id) {
            add(CustomAccessibilityAction(done) { controller.clearSelection(); true })
        } else {
            add(CustomAccessibilityAction(edit) { controller.select(id); true })
        }
        if (available.canWider) add(CustomAccessibilityAction(wider) { controller.resizeStep(id, true, true); true })
        if (available.canNarrower) add(CustomAccessibilityAction(narrower) { controller.resizeStep(id, true, false); true })
        if (available.canTaller) add(CustomAccessibilityAction(taller) { controller.resizeStep(id, false, true); true })
        if (available.canShorter) add(CustomAccessibilityAction(shorter) { controller.resizeStep(id, false, false); true })
        if (available.canMoveLeft) add(CustomAccessibilityAction(moveLeft) { controller.moveStep(id, left, 0); true })
        if (available.canMoveRight) add(CustomAccessibilityAction(moveRight) { controller.moveStep(id, -left, 0); true })
        if (available.canMoveUp) add(CustomAccessibilityAction(moveUp) { controller.moveStep(id, 0, -1); true })
        if (available.canMoveDown) add(CustomAccessibilityAction(moveDown) { controller.moveStep(id, 0, 1); true })
        if (controller.canMovePage(id, -1)) add(CustomAccessibilityAction(previousPage) { controller.movePage(id, -1); true })
        if (controller.canMovePage(id, 1)) add(CustomAccessibilityAction(nextPage) { controller.movePage(id, 1); true })
        if (item.canReconfigure) add(CustomAccessibilityAction(settings) { controller.reconfigure(id); true })
        add(CustomAccessibilityAction(remove) { controller.remove(id); true })
    }
}

@Composable
private fun RestoredPlaceholderCell(
    placeholder: RestoredWidgetPlaceholder,
    resolved: ResolvedRestoredProvider?,
    appEntry: AppEntry?,
    grid: WidgetGridSpec,
    controller: WidgetController,
    onTap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val rect = placeholder.rect
    val holding = controller.isHoldingPlaceholder(placeholder.id)
    val loading = resolved == null
    val installed = resolved?.installed == true
    val label = restoredPlaceholderLabel(placeholder, resolved)
    val description = stringResource(
        if (!loading && !installed) R.string.widget_restored_missing_description else R.string.widget_restored_description,
        label,
        restoredPlaceholderAppName(placeholder, appEntry, label),
        rect.spanX,
        rect.spanY,
    )
    val setUpActionLabel = stringResource(R.string.widget_restored_set_up_action)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val actions = placeholderActions(placeholder, controller, rtl, onDismiss)

    // Very dense grids make a 1x1 card smaller than a finger. The touch box grows to the minimum target around
    // the unchanged visual, like Material's minimumInteractiveComponentSize, so the card itself does not change.
    val visualWidth = grid.widthDp(rect.spanX)
    val visualHeight = grid.heightDp(rect.spanY)
    val touchWidth = visualWidth.coerceAtLeast(MIN_TOUCH_TARGET_DP)
    val touchHeight = visualHeight.coerceAtLeast(MIN_TOUCH_TARGET_DP)

    Box(
        Modifier
            .offset(grid.x(rect) - ((touchWidth - visualWidth) / 2).dp, grid.y(rect) - ((touchHeight - visualHeight) / 2).dp)
            .size(touchWidth.dp, touchHeight.dp)
            .graphicsLayer { alpha = if (holding) 0f else 1f }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                if (installed) {
                    onClick(label = setUpActionLabel) { onTap(); true }
                } else {
                    disabled()
                }
                customActions = actions
            }
            .widgetCardTouch(
                key = "restored-${placeholder.id}",
                controller = controller,
                onTap = { if (installed) onTap() },
                onLift = { finger, center -> controller.liftPlaceholder(placeholder, label, finger, center) },
                onDragStart = { finger -> controller.startDraggingPlaceholder(placeholder.id, finger) },
                onDragMove = { finger -> controller.moveDraggedPlaceholder(placeholder.id, finger) },
                onDragDrop = { finger ->
                    controller.moveDraggedPlaceholder(placeholder.id, finger)
                    controller.dropDraggedPlaceholder(placeholder.id)
                },
                onDragCancel = { controller.cancelDrag() },
                onReleaseWithoutMove = { controller.releasePlaceholderWithoutMoving(placeholder.id) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        RestoredWidgetPlaceholderCard(
            label = label,
            installed = installed,
            loading = loading,
            appEntry = appEntry,
            fallbackIcon = resolved?.fallbackIcon,
            modifier = Modifier.size(visualWidth.dp, visualHeight.dp),
        )
    }
}

@Composable
private fun placeholderActions(
    placeholder: RestoredWidgetPlaceholder,
    controller: WidgetController,
    rtl: Boolean,
    onDismiss: () -> Unit,
): List<CustomAccessibilityAction> {
    val left = if (rtl) 1 else -1
    val moveLeft = stringResource(R.string.widget_action_move_left)
    val moveRight = stringResource(R.string.widget_action_move_right)
    val moveUp = stringResource(R.string.widget_action_move_up)
    val moveDown = stringResource(R.string.widget_action_move_down)
    val previousPage = stringResource(R.string.home_move_to_previous_page)
    val nextPage = stringResource(R.string.home_move_to_next_page)
    val remove = stringResource(R.string.widget_action_remove)
    // Under the layout lock a placeholder can only be set up; nothing here is a settings action.
    if (controller.layoutLocked) return emptyList()
    return buildList {
        add(CustomAccessibilityAction(moveLeft) { controller.movePlaceholderStep(placeholder, left, 0); true })
        add(CustomAccessibilityAction(moveRight) { controller.movePlaceholderStep(placeholder, -left, 0); true })
        add(CustomAccessibilityAction(moveUp) { controller.movePlaceholderStep(placeholder, 0, -1); true })
        add(CustomAccessibilityAction(moveDown) { controller.movePlaceholderStep(placeholder, 0, 1); true })
        if (controller.canMovePlaceholderPage(placeholder, -1)) {
            add(CustomAccessibilityAction(previousPage) { controller.movePlaceholderPage(placeholder, -1); true })
        }
        if (controller.canMovePlaceholderPage(placeholder, 1)) {
            add(CustomAccessibilityAction(nextPage) { controller.movePlaceholderPage(placeholder, 1); true })
        }
        add(CustomAccessibilityAction(remove) { onDismiss(); true })
    }
}
