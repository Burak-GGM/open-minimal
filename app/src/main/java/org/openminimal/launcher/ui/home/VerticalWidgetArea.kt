package org.openminimal.launcher.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.NativeWidgetData
import org.openminimal.launcher.data.RestoredWidgetPlaceholder
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AccessibilitySemantics
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface
import org.openminimal.launcher.ui.widgets.ResolvedRestoredProvider
import org.openminimal.launcher.ui.widgets.RestoredWidgetPlaceholderCard
import org.openminimal.launcher.ui.widgets.WidgetController
import org.openminimal.launcher.ui.widgets.WidgetFrame
import org.openminimal.launcher.ui.widgets.matchProviderApp
import org.openminimal.launcher.ui.widgets.restoredPlaceholderAppName
import org.openminimal.launcher.ui.widgets.restoredPlaceholderLabel
import org.openminimal.launcher.ui.widgets.exitWidgetEditOnTap
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetAvailability
import org.openminimal.launcher.widget.WidgetGridSpec
import org.openminimal.launcher.widget.WidgetHomeState
import org.openminimal.launcher.widget.WidgetItem
import org.openminimal.launcher.widget.WidgetSizeDp

/** The widgets of the vertical home's widget area, top to bottom. See [VerticalWidgets]. */
internal val WidgetController.verticalState: StateFlow<WidgetHomeState>
    get() = runtimeForPicker().coordinator.verticalState

/** Tells the controller the picker adds into the vertical area, one column [widthDp] wide. */
internal fun WidgetController.useVerticalArea(widthDp: Float): WidgetGridSpec {
    val spec = VerticalWidgets.grid(widthDp)
    if (grid != spec) grid = spec
    org.openminimal.launcher.pin.HomePinTargets.verticalWidgetWidthDp = widthDp
    currentPage = VerticalWidgets.PAGE
    iconRects = emptyList()
    return spec
}

/** Moves a widget of the area up ([delta] -1) or down (1) by one place. */
internal fun WidgetController.moveVertical(order: List<Int>, appWidgetId: Int, delta: Int) {
    if (lockRefuses()) return
    val next = VerticalWidgets.move(order, appWidgetId, delta)
    if (next == order) return
    val runtime = runtimeForPicker()
    runtime.scope.launch { runtime.coordinator.restackVertical(next) }
}

/** Makes a widget of the area [delta] rows taller (positive) or shorter, within safe home bounds. */
internal fun WidgetController.resizeVertical(order: List<Int>, item: WidgetItem, delta: Int) {
    if (lockRefuses()) return
    val id = item.placement.appWidgetId
    val bounds = VerticalWidgets.homeSpanBounds(item.sizing, item.internal)
    val current = item.placement.rect.spanY.coerceIn(bounds.first, bounds.last)
    val target = (current + delta).coerceIn(bounds.first, bounds.last)
    if (target == current && item.placement.rect.spanY == current) return
    val runtime = runtimeForPicker()
    runtime.scope.launch { runtime.coordinator.restackVertical(order, mapOf(id to target)) }
}

private sealed interface VerticalWidgetSlot {
    val sortY: Int
    val tieBreaker: Int
    val slotKey: String

    data class Real(val item: WidgetItem, val realIndex: Int) : VerticalWidgetSlot {
        override val sortY: Int get() = item.placement.rect.y
        override val tieBreaker: Int get() = 0
        override val slotKey: String get() = "w:${item.placement.appWidgetId}"
    }

    data class Placeholder(val placeholder: RestoredWidgetPlaceholder) : VerticalWidgetSlot {
        override val sortY: Int get() = placeholder.rect.y
        override val tieBreaker: Int get() = 1
        override val slotKey: String get() = "p:${placeholder.id}"
    }
}

/**
 * The widget area above the favorites: real app widgets (and restored widget placeholders waiting
 * for setup) stacked top to bottom, each as wide as the list. Long-press a widget to reorder,
 * resize its height, open its settings or remove it; tap a placeholder to set it up or long-press
 * it to dismiss it. It draws nothing and takes no space while empty.
 */
@Composable
internal fun VerticalWidgetArea(
    controller: WidgetController,
    widthDp: Float,
    state: UiState,
    vm: LauncherViewModel,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    placeholders: List<RestoredWidgetPlaceholder> = emptyList(),
    resolvedProviders: Map<String, ResolvedRestoredProvider> = emptyMap(),
    appsByPackageProfile: Map<Pair<String, Long?>, AppEntry> = emptyMap(),
    onTapPlaceholder: (RestoredWidgetPlaceholder) -> Unit = {},
    onDismissPlaceholder: (RestoredWidgetPlaceholder) -> Unit = {},
) {
    val widgetState by controller.verticalState.collectAsStateWithLifecycle()
    BackHandler(enabled = controller.editing) { controller.clearSelection() }
    val items = widgetState.items
    if (items.isEmpty() && placeholders.isEmpty()) return
    val order = remember(items) { items.map { it.placement.appWidgetId } }
    val slots = remember(items, placeholders) {
        buildList {
            items.forEachIndexed { index, item -> add(VerticalWidgetSlot.Real(item, index)) }
            placeholders.forEach { add(VerticalWidgetSlot.Placeholder(it)) }
        }.sortedWith(compareBy<VerticalWidgetSlot> { it.sortY }.thenBy { it.tieBreaker })
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (slots.size == 1) {
            when (val slot = slots.first()) {
                is VerticalWidgetSlot.Real -> key(slot.item.placement.appWidgetId) {
                    VerticalWidgetRow(slot.item, slot.realIndex, order, controller, widthDp, state, vm, onOpenSearch, horizontalCarousel = false)
                }
                is VerticalWidgetSlot.Placeholder -> key("restored-${slot.placeholder.id}") {
                    VerticalPlaceholderRow(
                        placeholder = slot.placeholder,
                        resolved = resolvedProviders[slot.placeholder.provider],
                        appEntry = matchProviderApp(slot.placeholder.provider, appsByPackageProfile),
                        controller = controller,
                        onTap = { onTapPlaceholder(slot.placeholder) },
                        onDismiss = { onDismissPlaceholder(slot.placeholder) },
                    )
                }
            }
        } else if (slots.size > 1) {
            // Multiple widgets share one sleek horizontal carousel (Smart Stack) so favorites never get pushed off-screen.
            val pagerState = rememberPagerState(pageCount = { slots.size })
            val tokens = LocalStyleTokens.current
            val reduceMotion = LocalReduceMotion.current
            val scope = rememberCoroutineScope()
            val slotKeys = remember(slots) { slots.map { it.slotKey } }
            var previousSlotKeys by remember { mutableStateOf(slotKeys) }
            val selectedSlotIndex = remember(slots, controller.selectedId, controller.selectedPlaceholderId) {
                slots.indexOfFirst { slot ->
                    when (slot) {
                        is VerticalWidgetSlot.Real -> slot.item.placement.appWidgetId == controller.selectedId
                        is VerticalWidgetSlot.Placeholder -> slot.placeholder.id == controller.selectedPlaceholderId
                    }
                }
            }
            // Keep the pager locked onto the widget being reordered or edited.
            LaunchedEffect(selectedSlotIndex) {
                if (selectedSlotIndex in 0 until slots.size && selectedSlotIndex != pagerState.currentPage) {
                    if (reduceMotion) pagerState.scrollToPage(selectedSlotIndex)
                    else pagerState.animateScrollToPage(selectedSlotIndex)
                }
            }
            // Newly added widget scrolls smoothly into view so the user sees it immediately.
            LaunchedEffect(slotKeys) {
                val addedKey = slotKeys.firstOrNull { it !in previousSlotKeys }
                previousSlotKeys = slotKeys
                if (addedKey != null && selectedSlotIndex < 0) {
                    val idx = slotKeys.indexOf(addedKey)
                    if (idx in 0 until slots.size && idx != pagerState.currentPage) {
                        if (reduceMotion) pagerState.scrollToPage(idx)
                        else pagerState.animateScrollToPage(idx)
                    }
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(tween(if (reduceMotion) 0 else 200)),
                pageSpacing = 10.dp,
                userScrollEnabled = !controller.editing,
                verticalAlignment = Alignment.Top,
            ) { page ->
                when (val slot = slots[page]) {
                    is VerticalWidgetSlot.Real -> key(slot.item.placement.appWidgetId) {
                        VerticalWidgetRow(slot.item, slot.realIndex, order, controller, widthDp, state, vm, onOpenSearch, horizontalCarousel = true)
                    }
                    is VerticalWidgetSlot.Placeholder -> key("restored-${slot.placeholder.id}") {
                        VerticalPlaceholderRow(
                            placeholder = slot.placeholder,
                            resolved = resolvedProviders[slot.placeholder.provider],
                            appEntry = matchProviderApp(slot.placeholder.provider, appsByPackageProfile),
                            controller = controller,
                            onTap = { onTapPlaceholder(slot.placeholder) },
                            onDismiss = { onDismissPlaceholder(slot.placeholder) },
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(slots.size) { idx ->
                    val current = idx == pagerState.currentPage
                    val dotWidth by animateDpAsState(if (current) 16.dp else 5.dp, tween(if (reduceMotion) 0 else 160), label = "stack-dot")
                    Box(
                        Modifier
                            .heightIn(min = 24.dp)
                            .widthIn(min = 20.dp)
                            .clickable(role = Role.Tab) {
                                scope.launch {
                                    if (reduceMotion) pagerState.scrollToPage(idx)
                                    else pagerState.animateScrollToPage(idx)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(dotWidth)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(tokens.onWallpaper.copy(alpha = if (current) 0.90f else 0.32f)),
                        )
                    }
                }
            }
        }
    }
}

/** Outside the area hit target so the edit overlay cannot steal the add action. */
@Composable
internal fun VerticalAddWidgetButton(onAddWidget: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.containerCorner.coerceIn(14.dp, 24.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(tokens.onWallpaper.copy(alpha = 0.10f), shape)
            .border(1.dp, tokens.onWallpaper.copy(alpha = 0.25f), shape)
            .clickable(role = Role.Button, onClick = onAddWidget)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = tokens.onWallpaper)
        Text(
            stringResource(R.string.vertical_add_widget),
            color = tokens.onWallpaper,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun VerticalPlaceholderRow(
    placeholder: RestoredWidgetPlaceholder,
    resolved: ResolvedRestoredProvider?,
    appEntry: AppEntry?,
    controller: WidgetController,
    onTap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val selected = controller.selectedPlaceholderId == placeholder.id
    val heightDp = VerticalWidgets.heightDp(placeholder.rect.spanY)
    val loading = resolved == null
    val installed = resolved?.installed == true
    val label = restoredPlaceholderLabel(placeholder, resolved)
    val description = stringResource(
        if (!loading && !installed) R.string.widget_restored_vertical_missing_description
        else R.string.widget_restored_vertical_description,
        label,
        restoredPlaceholderAppName(placeholder, appEntry, label),
    )
    val setUpAction = stringResource(R.string.widget_restored_set_up_action)
    val remove = stringResource(R.string.widget_action_remove)
    val done = stringResource(R.string.widget_action_done)
    val tokens = LocalStyleTokens.current
    val corner = tokens.containerCorner.coerceAtMost(24.dp)
    val shape = RoundedCornerShape(corner)
    val haptics = LocalLauncherHaptics.current

    Column(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            role = Role.Button
            if (installed && !selected) {
                onClick(label = setUpAction) { onTap(); true }
            } else if (!installed) {
                disabled()
            }
            customActions = if (controller.layoutLocked) emptyList() else buildList {
                if (selected) {
                    add(CustomAccessibilityAction(done) { controller.clearSelection(); true })
                }
                add(CustomAccessibilityAction(remove) { controller.clearSelection(); onDismiss(); true })
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .pointerInput(placeholder.id, installed, selected) {
                    detectTapGestures(
                        onTap = {
                            if (selected || controller.editing) {
                                controller.clearSelection()
                            } else if (installed) {
                                onTap()
                            }
                        },
                        onLongPress = {
                            if (!controller.editing) {
                                if (!controller.layoutLocked) haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                                controller.selectPlaceholder(placeholder.id)
                            }
                        },
                    )
                },
        ) {
            RestoredWidgetPlaceholderCard(
                label = label,
                installed = installed,
                loading = loading,
                appEntry = appEntry,
                fallbackIcon = resolved?.fallbackIcon,
            )
        }
        if (selected) {
            val barShape = RoundedCornerShape(tokens.menuCorner)
            Row(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .clip(barShape)
                    .background(tokens.menuContainer)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIcon(
                    Icons.Filled.Delete,
                    remove,
                    MaterialTheme.colorScheme.error,
                    enabled = true,
                    onClick = {
                        controller.clearSelection()
                        onDismiss()
                    },
                )
                BarIcon(
                    Icons.Filled.Done,
                    done,
                    MaterialTheme.colorScheme.primary,
                    enabled = true,
                    onClick = controller::clearSelection,
                )
            }
        }
    }
}

@Composable
private fun VerticalWidgetRow(
    item: WidgetItem,
    index: Int,
    order: List<Int>,
    controller: WidgetController,
    widthDp: Float,
    state: UiState,
    vm: LauncherViewModel,
    onOpenSearch: () -> Unit,
    horizontalCarousel: Boolean,
) {
    val id = item.placement.appWidgetId
    val selected = controller.selectedId == id
    val bounds = remember(item.sizing, item.internal) { VerticalWidgets.homeSpanBounds(item.sizing, item.internal) }
    val safeSpanY = item.placement.rect.spanY.coerceIn(bounds.first, bounds.last)
    val heightDp = VerticalWidgets.heightDp(safeSpanY)
    val tokens = LocalStyleTokens.current
    val shape = when {
        tokens.contrastBoost -> RoundedCornerShape(tokens.containerCorner.coerceIn(10.dp, 24.dp))
        item.internal != null -> when (tokens.style) {
            LauncherStyle.MINIMAL -> RoundedCornerShape(8.dp)
            LauncherStyle.ANDROID, LauncherStyle.GLASS -> RoundedCornerShape(24.dp)
            LauncherStyle.VIVID -> RoundedCornerShape(22.dp)
        }
        else -> RoundedCornerShape(tokens.homeSearchSurface.corner.coerceIn(10.dp, 24.dp))
    }
    val label = item.label
        ?: item.internal?.let { stringResource(NativeWidgetData.labelRes(it)) }
        ?: stringResource(R.string.widget_default_label)
    val movePrev = stringResource(if (horizontalCarousel) R.string.widget_action_move_left else R.string.widget_action_move_up)
    val moveNext = stringResource(if (horizontalCarousel) R.string.widget_action_move_right else R.string.widget_action_move_down)
    val taller = stringResource(R.string.widget_action_taller)
    val shorter = stringResource(R.string.widget_action_shorter)
    val settings = stringResource(R.string.widget_action_settings)
    val remove = stringResource(R.string.widget_action_remove)
    val edit = stringResource(R.string.widget_action_edit)
    val done = stringResource(R.string.widget_action_done)
    val resize = AccessibilitySemantics.verticalWidgetResizeAvailability(safeSpanY, bounds)
    Column(
        Modifier.semantics {
            contentDescription = label
            // Under the layout lock only the provider's own settings remain among these.
            customActions = if (controller.layoutLocked) {
                if (item.canReconfigure) listOf(CustomAccessibilityAction(settings) { controller.reconfigure(id); true }) else emptyList()
            } else buildList {
                if (selected) {
                    add(CustomAccessibilityAction(done) { controller.clearSelection(); true })
                } else {
                    add(CustomAccessibilityAction(edit) { controller.select(id); true })
                }
                if (index > 0) add(CustomAccessibilityAction(movePrev) { controller.moveVertical(order, id, -1); true })
                if (index < order.lastIndex) add(CustomAccessibilityAction(moveNext) { controller.moveVertical(order, id, 1); true })
                if (resize.canTaller) add(CustomAccessibilityAction(taller) { controller.resizeVertical(order, item, 1); true })
                if (resize.canShorter) add(CustomAccessibilityAction(shorter) { controller.resizeVertical(order, item, -1); true })
                if (item.canReconfigure) add(CustomAccessibilityAction(settings) { controller.reconfigure(id); true })
                add(CustomAccessibilityAction(remove) { controller.remove(id); true })
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
                .clip(shape)
                .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        ) {
            val internalKind = item.internal
            when {
                internalKind != null -> NativeVerticalWidget(
                    kind = internalKind,
                    item = item,
                    state = state,
                    vm = vm,
                    controller = controller,
                    onOpenSearch = onOpenSearch,
                )
                item.availability == WidgetAvailability.AVAILABLE -> HostedVerticalWidget(item, controller, widthDp, heightDp)
                else -> UnavailableVerticalWidget(onRemove = { controller.remove(id) })
            }
            // While editing, the widget never receives touches, so dragging a control never presses a button in it.
            if (selected) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
            } else if (controller.editing) {
                // Another widget is selected: a tap on this one only leaves that mode (Launcher3 resize mode).
                Box(Modifier.fillMaxSize().exitWidgetEditOnTap(controller))
            }
        }
        if (selected) {
            val haptics = LocalLauncherHaptics.current
            VerticalWidgetEditBar(
                horizontalCarousel = horizontalCarousel,
                canMoveUp = index > 0,
                canMoveDown = index < order.lastIndex,
                canTaller = resize.canTaller,
                canShorter = resize.canShorter,
                canReconfigure = item.canReconfigure,
                onMoveUp = {
                    haptics.perform(LauncherHaptic.DRAG_STEP)
                    controller.moveVertical(order, id, -1)
                },
                onMoveDown = {
                    haptics.perform(LauncherHaptic.DRAG_STEP)
                    controller.moveVertical(order, id, 1)
                },
                onTaller = {
                    haptics.perform(LauncherHaptic.WIDGET_RESIZE_STEP)
                    controller.resizeVertical(order, item, 1)
                },
                onShorter = {
                    haptics.perform(LauncherHaptic.WIDGET_RESIZE_STEP)
                    controller.resizeVertical(order, item, -1)
                },
                onSettings = { controller.reconfigure(id) },
                onRemove = { controller.remove(id) },
                onDone = controller::clearSelection,
            )
        }
    }
}

@Composable
private fun HostedVerticalWidget(item: WidgetItem, controller: WidgetController, widthDp: Float, heightDp: Float) {
    val context = LocalContext.current
    val id = item.placement.appWidgetId
    val view = remember(id, item.availability) { controller.createView(context, id) }
    if (view == null) {
        UnavailableVerticalWidget(onRemove = { controller.remove(id) })
        return
    }
    val size = WidgetSizeDp(widthDp, heightDp)
    val swipeUp = controller.onSwipeUp
    val swipeDown = controller.onSwipeDown
    val haptics = LocalLauncherHaptics.current
    AndroidView(
        factory = { ctx -> WidgetFrame(ctx).also { it.attachHost(view) } },
        update = { frame ->
            frame.attachHost(view)
            frame.host()?.let { host ->
                host.setPadding(0, 0, 0, 0)
                host.deferVerticalScrollToParent = true
                host.onSwipeUp = swipeUp
                host.onSwipeDown = swipeDown
                host.swipesEnabled = { !controller.editing && controller.swipesAllowed() }
                host.longPressEnabled = { !controller.editing }
                host.onLongPressHaptic = { if (!controller.layoutLocked) haptics.perform(LauncherHaptic.LONG_PRESS_LIFT) }
                // A long press opens the edit bar; there is no drag, widgets move with the arrows.
                host.onLongPressLift = { _, _, _ -> controller.select(id) }
                host.onDragStart = null
                host.onDragMove = null
                host.onDragDrop = null
                host.onDragCancel = null
                host.onLongPressReleaseWithoutMove = null
            }
            frame.reportSize(size)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Shown when the provider is gone. The widget stays so it returns with its app; Remove frees the row. */
@Composable
private fun UnavailableVerticalWidget(onRemove: () -> Unit) {
    val tokens = LocalStyleTokens.current
    Column(
        Modifier
            .fillMaxSize()
            .background(tokens.container)
            .padding(12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.widget_unavailable_title), color = tokens.onContainer, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.widget_unavailable_body),
            color = tokens.onContainer.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.widget_action_remove))
        }
    }
}

/** Reorder, height, settings, remove and done for the selected widget, directly under it. */
@Composable
private fun VerticalWidgetEditBar(
    horizontalCarousel: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canTaller: Boolean,
    canShorter: Boolean,
    canReconfigure: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTaller: () -> Unit,
    onShorter: () -> Unit,
    onSettings: () -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val movePrevLabel = stringResource(if (horizontalCarousel) R.string.widget_action_move_left else R.string.widget_action_move_up)
    val moveNextLabel = stringResource(if (horizontalCarousel) R.string.widget_action_move_right else R.string.widget_action_move_down)
    val prevIcon = if (horizontalCarousel) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.Filled.KeyboardArrowUp
    val nextIcon = if (horizontalCarousel) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown
    val taller = stringResource(R.string.widget_action_taller)
    val shorter = stringResource(R.string.widget_action_shorter)
    val settings = stringResource(R.string.widget_action_settings)
    val remove = stringResource(R.string.widget_action_remove)
    val done = stringResource(R.string.widget_action_done)
    val barCorner = tokens.homeSearchSurface.corner.coerceIn(16.dp, 24.dp)
    val barSurface = if (tokens.homeSearchSurface.hasBackground && !tokens.contrastBoost) {
        tokens.homeSearchSurface
    } else {
        SurfaceToken(tokens.menuContainer, tokens.onContainer, tokens.menuBorder, barCorner, onWallpaper = false)
    }
    val fg = barSurface.content
    Row(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .homeSurface(barSurface, corner = barCorner)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(prevIcon, movePrevLabel, fg, canMoveUp, onMoveUp)
        BarIcon(nextIcon, moveNextLabel, fg, canMoveDown, onMoveDown)
        BarSymbol("−", shorter, fg, canShorter, onShorter)
        BarSymbol("+", taller, fg, canTaller, onTaller)
        if (canReconfigure) BarIcon(Icons.Filled.Settings, settings, fg, true, onSettings)
        BarIcon(Icons.Filled.Delete, remove, MaterialTheme.colorScheme.error, true, onRemove)
        BarIcon(Icons.Filled.Done, done, if (barSurface.onWallpaper) fg else MaterialTheme.colorScheme.primary, true, onDone)
    }
}

@Composable
private fun BarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

@Composable
private fun BarSymbol(
    symbol: String,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).semantics { contentDescription = description },
    ) {
        Text(
            symbol,
            color = if (enabled) tint else tint.copy(alpha = 0.35f),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
