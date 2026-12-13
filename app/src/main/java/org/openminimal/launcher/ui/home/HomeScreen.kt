package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.buildAppActions
import org.openminimal.launcher.ui.components.rememberAppActions
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.HomeFolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.DockPlacement
import org.openminimal.launcher.data.DoubleTapAction
import org.openminimal.launcher.data.HomeBar
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.SwipeDownAction
import org.openminimal.launcher.data.SwipeUpAction
import org.openminimal.launcher.data.effectiveDockMaxIcons
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.settings.AtAGlanceCustomizeSheet
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.AppContextMenu
import org.openminimal.launcher.ui.components.AppTarget
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.FolderIcon
import org.openminimal.launcher.ui.components.folderUnreadStateDescription
import org.openminimal.launcher.ui.components.FolderMenuHeader
import org.openminimal.launcher.ui.components.FolderPreviewRing
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.SearchPill
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.components.rememberVoiceSearch
import org.openminimal.launcher.ui.components.editModeOutline
import org.openminimal.launcher.ui.components.rememberFolderActions
import org.openminimal.launcher.ui.components.onVerticalSwipes
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.customize.CustomizeOptions
import org.openminimal.launcher.ui.customize.CustomizeSheet
import org.openminimal.launcher.ui.customize.HomeElement
import org.openminimal.launcher.ui.customize.elementCustomizeActionRes
import org.openminimal.launcher.ui.customize.elementLabelRes
import org.openminimal.launcher.ui.theme.frostedPanel
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.WallpaperForeground
import org.openminimal.launcher.ui.theme.backdropBlurEnabled
import org.openminimal.launcher.ui.theme.homeSurface
import org.openminimal.launcher.ui.widgets.WidgetController
import org.openminimal.launcher.ui.widgets.WidgetDragGhost
import org.openminimal.launcher.ui.widgets.WidgetEventsEffect
import org.openminimal.launcher.ui.widgets.exitWidgetEditOnTap
import org.openminimal.launcher.ui.widgets.rememberWidgetController

@Composable
fun HomeScreen(state: UiState, vm: LauncherViewModel, snackbarHost: SnackbarHostState) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    var menuAnchor by remember(vm.homeResetToken, settings.layoutMode) { mutableStateOf<Offset?>(null) }
    var editorOpen by remember(vm.homeResetToken) { mutableStateOf(false) }
    val classic = settings.layoutMode == LayoutMode.GRID
    val verticalListState = key(vm.homeResetToken, settings.layoutMode) { rememberLazyListState() }
    val verticalScrolled = !classic && verticalListState.canScrollBackward
    val dim = if (tokens.wallpaperForeground == WallpaperForeground.DARK) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
    // Both layouts host widgets: the grid on its pages, the vertical list in the area above its favorites.
    val resources = androidx.compose.ui.platform.LocalResources.current
    val widgets = rememberWidgetController {
        snackbarHost.currentSnackbarData?.dismiss()
        snackbarHost.showSnackbar(
            message = resources.getString(R.string.widget_event_removed),
            actionLabel = resources.getString(R.string.action_undo),
            duration = SnackbarDuration.Short,
        ) == SnackbarResult.ActionPerformed
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(vm.homeResetToken) {
        vm.verticalFavoriteDrag.cancel()
        widgets.hidePicker()
        widgets.cancelDrag()
        widgets.clearSelection()
    }
    LaunchedEffect(vm.widgetPickerPackage, widgets) {
        val packageName = vm.widgetPickerPackage ?: return@LaunchedEffect
        widgets.showPicker(packageName)
        vm.consumeWidgetPickerPackage()
    }
    WidgetEventsEffect(widgets) { event ->
        scope.launch {
            snackbarHost.currentSnackbarData?.dismiss()
            snackbarHost.showSnackbar(resources.getString(event.messageRes))
        }
    }
    val currentWidgets by rememberUpdatedState(widgets)
    val currentOpenFolderId by rememberUpdatedState(vm.openFolderId)
    val gestures = settings.gestures
    val currentGestures by rememberUpdatedState(gestures)
    val homeSettings = stringResource(R.string.home_settings_menu)
    val allApps = stringResource(R.string.action_open_all_apps)
    val enterEditModeLabel = stringResource(R.string.inplace_action_enter_edit_mode)
    val exitEditModeLabel = stringResource(R.string.inplace_action_exit_edit_mode)
    val homeOptions = stringResource(R.string.action_home_options)
    val locked = settings.lockHomeLayout
    SideEffect {
        vm.homeDrag.locked = locked
        vm.homeDrag.onBlocked = vm::showLayoutLocked
        vm.verticalFavoriteDrag.locked = locked
        vm.verticalFavoriteDrag.onBlocked = vm::showLayoutLocked
    }
    LaunchedEffect(locked) {
        if (locked) {
            editorOpen = false
            vm.exitHomeEditMode()
            vm.homeDrag.cancel()
            vm.verticalFavoriteDrag.cancel()
            widgets.cancelDrag()
            widgets.clearSelection()
        }
    }
    val homeMenuPosition = LocalWindowInfo.current.containerSize.let { Offset(it.width / 2f, it.height / 2f) }
    val editMode = vm.homeEditMode
    val customizeElement = vm.customizeElement
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalLauncherHaptics.current
    val layoutElements = remember(settings.layoutMode) { CustomizeOptions.elementsFor(settings.layoutMode) }
    val elementActions = layoutElements.map { element ->
        val actionLabel = stringResource(elementCustomizeActionRes(element))
        CustomAccessibilityAction(actionLabel) { vm.openCustomizeSheet(element); true }
    }
    val handleSwipeUp = remember(vm) {
        {
            when (currentGestures.swipeUp) {
                SwipeUpAction.OPEN_DRAWER -> vm.openDrawer()
                SwipeUpAction.OPEN_SEARCH -> vm.openDrawer(focusSearch = true)
            }
        }
    }
    val handleSwipeDown: (() -> Unit)? = if (gestures.swipeDown == SwipeDownAction.NONE) {
        null
    } else {
        remember(vm) { { vm.onHomeSwipeDown(currentGestures.swipeDown) } }
    }
    // Compose delivers a double-tap here only when no icon, widget or folder consumed it: empty space only.
    val handleDoubleTap: ((Offset) -> Unit)? = if (gestures.doubleTap == DoubleTapAction.NONE) {
        null
    } else {
        {
            val busy = vm.homeEditMode || vm.customizeElement != null || currentWidgets.editing ||
                currentWidgets.dragging || currentOpenFolderId != null || vm.homeDrag.active
            vm.onHomeDoubleTap(currentGestures.doubleTap, busy)
        }
    }
    SideEffect {
        widgets.onSwipeUp = handleSwipeUp.takeIf { classic }
        widgets.onSwipeDown = handleSwipeDown
        widgets.swipesAllowed = { !verticalScrolled && currentOpenFolderId == null && !vm.homeDrag.active && !vm.verticalFavoriteDrag.active }
        widgets.onConfigureAtAGlance = vm::openAtAGlanceSheet
        widgets.onConfigureFocus = { vm.openSettings(org.openminimal.launcher.ui.SettingsPage.FOCUS) }
        widgets.layoutLocked = locked
        widgets.onLayoutBlocked = vm::showLayoutLocked
    }

    // Read inside graphicsLayer so edit-mode transitions never recompose the entire HomeScreen every frame.
    val homeScale = animateFloatAsState(
        targetValue = when {
            customizeElement != null -> 0.62f
            editMode -> 0.86f
            else -> 1f
        },
        animationSpec = tween(if (reduceMotion) 0 else 220),
        label = "home-edit-scale",
    )
    val homePivotY = animateFloatAsState(
        targetValue = when {
            customizeElement != null -> 0.05f
            editMode -> 0.20f
            else -> 0.5f
        },
        animationSpec = tween(if (reduceMotion) 0 else 220),
        label = "home-edit-pivot",
    )

    val editingGridWidget = classic && widgets.editing
    BackHandler(enabled = verticalScrolled) { verticalListState.requestScrollToItem(0) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tokens.scrimTop, tokens.scrimBottom)))
            .background(dim.copy(alpha = settings.wallpaperDim))
            .semantics {
                if (currentOpenFolderId != null) return@semantics
                customActions = buildList {
                    if (editMode) {
                        add(CustomAccessibilityAction(exitEditModeLabel) { vm.exitHomeEditMode(); true })
                    } else {
                        // Edit mode rearranges the home, so the lock leaves only the menu, which keeps Settings.
                        if (!locked) add(CustomAccessibilityAction(enterEditModeLabel) { vm.enterHomeEditMode(); true })
                        add(CustomAccessibilityAction(homeOptions) { menuAnchor = homeMenuPosition; true })
                    }
                    if (!locked) addAll(elementActions)
                    add(CustomAccessibilityAction(homeSettings) { vm.openSettings(); true })
                    add(CustomAccessibilityAction(allApps) { vm.openDrawer(); true })
                }
            }
            .pointerInput(vm.homeResetToken, settings.layoutMode, gestures.doubleTap != DoubleTapAction.NONE, editMode, editingGridWidget) {
                detectTapGestures(
                    onTap = { currentWidgets.clearSelection() },
                    onDoubleTap = handleDoubleTap.takeUnless { editingGridWidget },
                    onLongPress = {
                        if (!editMode && vm.customizeElement == null && !currentWidgets.editing && !currentWidgets.dragging && currentOpenFolderId == null && !vm.homeDrag.active && !vm.verticalFavoriteDrag.active && !vm.drawerMotion.dragging) {
                            haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                            menuAnchor = it
                        }
                    },
                )
            }
            .onVerticalSwipes(
                thresholdDp = SWIPE_UP_DISTANCE,
                enabled = !verticalScrolled && !editMode && customizeElement == null && !widgets.editing && !widgets.dragging && vm.openFolderId == null && !vm.homeDrag.active && !vm.verticalFavoriteDrag.active,
                onSwipeUp = handleSwipeUp.takeIf { classic },
                onSwipeDown = handleSwipeDown,
                onUpDragStarted = if (classic) vm::beginDrawerSwipe else null,
                onUpDragDelta = if (classic) vm.drawerMotion::dragBy else null,
                onUpDragStopped = if (classic) vm::finishDrawerSwipe else null,
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = homeScale.value
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, homePivotY.value)
                },
        ) {
            when (settings.layoutMode) {
                LayoutMode.GRID -> GridHome(state, vm, widgets, editMode = editMode, activeEditElement = customizeElement)
                LayoutMode.VERTICAL -> VerticalHome(
                    state,
                    vm,
                    widgets,
                    listState = verticalListState,
                    onEditFavorites = { if (locked) vm.showLayoutLocked() else editorOpen = true },
                    editMode = editMode,
                    activeEditElement = customizeElement,
                    onCustomizeElement = vm::openCustomizeSheet,
                )
            }
        }
        AnimatedVisibility(
            visible = editMode && customizeElement == null,
            enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
            exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            HomeEditModeBar(
                settings = settings,
                elements = layoutElements,
                activeElement = customizeElement,
                onSelectElement = vm::openCustomizeSheet,
                onDone = vm::exitHomeEditMode,
            )
        }
        menuAnchor?.let { anchor ->
            Box(Modifier.absoluteOffset { IntOffset(anchor.x.roundToInt(), anchor.y.roundToInt()) }.size(1.dp)) {
                HomeOptions(
                    grid = settings.layoutMode == LayoutMode.GRID,
                    locked = locked,
                    onDismiss = { menuAnchor = null },
                    onCustomize = {
                        widgets.clearSelection()
                        vm.enterHomeEditMode()
                    },
                    onSettings = { vm.openSettings() },
                    focusToggleLabel = if (settings.focus.showHomeToggle) {
                        if (state.focusActive) R.string.focus_turn_off else R.string.focus_turn_on
                    } else null,
                    onFocusToggle = vm::toggleFocus,
                    onWallpaper = vm::chooseWallpaper,
                    onEditFavorites = { editorOpen = true },
                    onWidgets = {
                        // A hidden widget area would swallow the new widget, so adding one shows the area again.
                        if (settings.layoutMode == LayoutMode.VERTICAL && !settings.vertical.showWidgets) {
                            vm.update { it.copy(vertical = it.vertical.copy(showWidgets = true)) }
                        }
                        widgets.showPicker()
                    },
                )
            }
        }
    }
    BackHandler(enabled = editMode && customizeElement == null) { vm.exitHomeEditMode() }
    if (editorOpen) FavoritesEditorSheet(state, vm, onDismiss = { editorOpen = false })
    customizeElement?.let { activeElement ->
        CustomizeSheet(
            element = activeElement,
            state = state,
            vm = vm,
            onMoreSettings = { vm.openMoreSettingsFromSheet(activeElement) },
            onDismiss = vm::closeCustomizeSheet,
        )
    }
    if (vm.atAGlanceSheetOpen) {
        AtAGlanceCustomizeSheet(
            settings = settings,
            vm = vm,
            onMoreSettings = {
                vm.closeAtAGlanceSheet()
                vm.openSettings(SettingsPage.WIDGETS)
            },
            onDismiss = vm::closeAtAGlanceSheet,
        )
    }
}

private val SWIPE_UP_DISTANCE = 80.dp

@Composable
private fun GridHome(
    state: UiState,
    vm: LauncherViewModel,
    widgets: WidgetController,
    editMode: Boolean,
    activeEditElement: HomeElement?,
) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    val grid = settings.grid
    val pinnedItems = remember(grid.pinned, grid.folders, state.apps, state.shortcuts) { resolveHomeSlots(grid.pinned, state) }
    val appearance = settings.appearance
    val dockItems = remember(grid.dock, grid.folders, state.apps, state.shortcuts, appearance.dockMaxIcons) {
        resolveHomeSlots(grid.dock, state).take(settings.effectiveDockMaxIcons()).toImmutableList()
    }
    val topBars = appearance.topHomeBars()
    val bottomBars = appearance.bottomHomeBars()
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalLauncherHaptics.current
    val customizeSearchLabel = stringResource(R.string.inplace_action_customize_search)
    val voice = rememberVoiceSearch(vm::searchByVoice).takeUnless { editMode }
    val smallestWidthDp = rememberSmallestWidthDp()
    // How open the folder is (0 to 1); the home behind it blurs by it when the style asks for blur.
    val folderProgress = remember { Animatable(0f) }
    val folderBackdrop = FolderBackdrop.of(tokens.style, tokens.dark, backdropBlurEnabled())

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val radius = folderBackdrop.blurDp.dp.toPx() * folderProgress.value
                    renderEffect = if (radius >= 1f) BlurEffect(radius, radius, TileMode.Decal) else null
                }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .then(if (vm.openFolderId != null) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
        ) {
            val density = LocalDensity.current
            val profile = LauncherDeviceProfile.resolve(
                windowWidthDp = maxWidth.value,
                windowHeightDp = maxHeight.value,
                smallestWidthDp = smallestWidthDp,
                settings = settings,
                dockCount = dockItems.size,
                fontScale = density.fontScale,
                dockOnWallpaper = tokens.homeDockSurface.onWallpaper,
            )
            var gridIconDp by remember(profile.workspaceIconDp) { mutableFloatStateOf(profile.workspaceIconDp) }
            val homePadding = Modifier.padding(horizontal = profile.workspaceHorizontalInsetDp.dp)
            val renderSearch: @Composable () -> Unit = {
                SearchPill(
                    onSearch = if (editMode) ({ vm.openCustomizeSheet(HomeElement.SEARCH) }) else ({ vm.openDrawer(focusSearch = true) }),
                    onOpenDrawer = if (editMode) ({ vm.openCustomizeSheet(HomeElement.SEARCH) }) else ({ vm.openDrawer() }),
                    onLongClick = if (editMode) null else ({ vm.openCustomizeSheet(HomeElement.SEARCH) }),
                    longClickLabel = customizeSearchLabel,
                    customizeActionLabel = customizeSearchLabel,
                    onVoice = voice,
                    modifier = homePadding
                        .widthIn(max = profile.searchBarMaxWidthDp.dp)
                        // While a widget is selected, the first tap here only leaves that mode.
                        .exitWidgetEditOnTap(widgets)
                        .editModeOutline(
                            active = editMode,
                            corner = tokens.homeSearchSurface.corner,
                            selected = activeEditElement == HomeElement.SEARCH,
                        ),
                )
            }
            if (profile.dockPlacement == DockPlacement.VERTICAL_SIDE) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(profile.topPaddingDp.dp))
                        if (appearance.searchBarPosition == SearchBarPosition.TOP) {
                            renderSearch()
                            Spacer(Modifier.height(4.dp))
                        }
                        ClassicGrid(
                            state = state,
                            vm = vm,
                            widgets = widgets,
                            items = pinnedItems,
                            profile = profile,
                            modifier = Modifier.weight(1f).fillMaxWidth().then(homePadding),
                            editMode = editMode,
                            activeEditElement = activeEditElement,
                            onEditGrid = { vm.openCustomizeSheet(HomeElement.GRID) },
                            onGridIconSize = { gridIconDp = it },
                        )
                        if (appearance.searchBarPosition == SearchBarPosition.BOTTOM) {
                            Spacer(Modifier.height(4.dp))
                            renderSearch()
                        }
                        Spacer(Modifier.height(profile.bottomPaddingDp.dp))
                    }
                    if (appearance.showDock) {
                        Dock(
                            dock = dockItems,
                            gridIconDp = gridIconDp,
                            slotExtentDp = profile.dockBarHeightDp / dockItems.size.coerceAtLeast(1),
                            profile = profile,
                            vertical = true,
                            state = state,
                            vm = vm,
                            reduceMotion = reduceMotion,
                            editMode = editMode,
                            widgets = widgets,
                            selectedForEdit = activeEditElement == HomeElement.DOCK,
                            onCustomizeDock = { vm.openCustomizeSheet(HomeElement.DOCK) },
                            modifier = Modifier
                                .padding(end = 8.dp, top = 8.dp, bottom = 8.dp)
                                .width(profile.dockBarWidthDp.dp)
                                .fillMaxHeight(),
                        )
                    }
                }
            } else {
                val centeredDock = profile.dockPlacement == DockPlacement.CENTERED_BAR
                val dockInset = classicDockInsetDp(profile.gridGapDp).dp
                val dockWidthDp = if (centeredDock) {
                    (profile.dockBarWidthDp - 32f).coerceAtLeast(1f)
                } else {
                    with(density) { (constraints.maxWidth - 2 * dockInset.roundToPx()).coerceAtLeast(0).toDp().value }
                }
                val renderBar: @Composable (HomeBar) -> Unit = { bar ->
                    when (bar) {
                        HomeBar.DOCK -> Dock(
                            dock = dockItems,
                            gridIconDp = gridIconDp,
                            slotExtentDp = dockWidthDp / dockItems.size.coerceAtLeast(1),
                            profile = profile,
                            vertical = false,
                            state = state,
                            vm = vm,
                            reduceMotion = reduceMotion,
                            editMode = editMode,
                            widgets = widgets,
                            selectedForEdit = activeEditElement == HomeElement.DOCK,
                            onCustomizeDock = { vm.openCustomizeSheet(HomeElement.DOCK) },
                            modifier = if (centeredDock) {
                                Modifier.width(profile.dockBarWidthDp.dp)
                            } else {
                                Modifier.fillMaxWidth().padding(horizontal = dockInset)
                            },
                        )
                        HomeBar.SEARCH -> renderSearch()
                    }
                }
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(profile.topPaddingDp.dp))
                    topBars.forEach { bar ->
                        renderBar(bar)
                        Spacer(Modifier.height(8.dp))
                    }
                    ClassicGrid(
                        state = state,
                        vm = vm,
                        widgets = widgets,
                        items = pinnedItems,
                        profile = profile,
                        modifier = Modifier.weight(1f).fillMaxWidth().then(homePadding),
                        editMode = editMode,
                        activeEditElement = activeEditElement,
                        onEditGrid = { vm.openCustomizeSheet(HomeElement.GRID) },
                        onGridIconSize = { gridIconDp = it },
                    )
                    if (HomeBar.DOCK in bottomBars && profile.dockPageGapDp > 0f) {
                        Spacer(Modifier.height(profile.dockPageGapDp.dp))
                    }
                    bottomBars.forEachIndexed { index, bar ->
                        if (index > 0 && profile.dockSearchGapDp > 0f) Spacer(Modifier.height(profile.dockSearchGapDp.dp))
                        renderBar(bar)
                    }
                    Spacer(Modifier.height(profile.bottomPaddingDp.dp))
                }
            }
        }
        FolderOverlayHost(state, vm, folderProgress, folderBackdrop, reduceMotion)
        HomeDropTargets(vm.homeDrag, widgets, reduceMotion, Modifier.align(Alignment.TopCenter))
        HomeDragGhost(
            vm.homeDrag,
            reduceMotion,
            remember(settings.grid.folders, settings.appearance.defaultFolderAppearance) {
                settings.grid.folders.mapValues { (_, folder) -> folder.withDefaults(settings.appearance.defaultFolderAppearance) }
            },
        )
        WidgetDragGhost(widgets, reduceMotion)
    }
}

@Composable
private fun Dock(
    dock: ImmutableList<HomeSlotItem>,
    gridIconDp: Float,
    slotExtentDp: Float,
    profile: LauncherDeviceProfile,
    vertical: Boolean,
    state: UiState,
    vm: LauncherViewModel,
    reduceMotion: Boolean,
    editMode: Boolean,
    widgets: WidgetController,
    selectedForEdit: Boolean,
    onCustomizeDock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val appearance = state.settings.appearance
    val effectiveScale = if (profile.hotseatIconMatchesWorkspace) 1f else appearance.dockIconScale
    val rawDockIconDp = classicDockIconDp(gridIconDp, effectiveScale, slotExtentDp)
    val dockIcon = (if (vertical) rawDockIconDp.coerceAtMost((profile.dockBarWidthDp - 12f).coerceAtLeast(1f)) else rawDockIconDp).dp
    val surface = tokens.homeDockSurface
    val drag = vm.homeDrag
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val haptics = LocalLauncherHaptics.current
    val showLabels = appearance.showDockLabels && (!vertical || slotExtentDp >= dockIcon.value + 24f)
    val centeredBar = profile.dockPlacement == DockPlacement.CENTERED_BAR
    val barInnerHorizontalPad = if (centeredBar) 16.dp else 0.dp

    var outer by remember { mutableStateOf(Rect.Zero) }
    var inner by remember { mutableStateOf(Rect.Zero) }
    val keys by rememberUpdatedState(dock.map { it.key })
    val reach = with(density) { DOCK_REACH.toPx() }
    val dockIconPx = with(density) { dockIcon.toPx() }
    val maxDock = state.settings.effectiveDockMaxIcons()

    fun inDockZone(centre: Offset): Boolean = if (vertical) {
        centre.x in (outer.left - reach)..(outer.right + reach) && centre.y in outer.top..outer.bottom
    } else {
        centre.x in outer.left..outer.right && centre.y in (outer.top - reach)..(outer.bottom + reach)
    }

    val centerSlot by remember(vertical) {
        derivedStateOf {
            val heldApp = drag.app
            if (heldApp == null || !drag.activeOnHome || outer.isEmpty || inner.isEmpty || keys.isEmpty()) {
                return@derivedStateOf null
            }
            val centre = drag.pointer - drag.grab
            if (!inDockZone(centre)) return@derivedStateOf null
            // The same rule as the pages: the inner part of a dock icon means "folder".
            if (vertical) {
                val slotHeight = inner.height / keys.size
                val fraction = (dockIconPx * HomeGeometry.FOLDER_ZONE / slotHeight).coerceAtMost(0.86f)
                HomeGeometry.verticalDockItemCenterAt(centre.y, inner.top, inner.height, keys.size, centerFraction = fraction)
            } else {
                val slotWidth = inner.width / keys.size
                val fraction = (dockIconPx * HomeGeometry.FOLDER_ZONE / slotWidth).coerceAtMost(0.86f)
                HomeGeometry.dockItemCenterAt(centre.x, inner.left, inner.width, keys.size, rtl, centerFraction = fraction)
            }
        }
    }
    val dwellCandidate by remember {
        derivedStateOf {
            val slot = centerSlot ?: return@derivedStateOf null
            val heldApp = drag.app ?: return@derivedStateOf null
            val itemKey = keys.getOrNull(slot) ?: return@derivedStateOf null
            if (itemKey == heldApp.key || HomeFolder.isFolderKey(itemKey)) null
            else "dock:$slot:$itemKey"
        }
    }
    var dwellTriggeredFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(dwellCandidate) {
        dwellTriggeredFor = null
        if (dwellCandidate != null) {
            delay(FOLDER_DWELL_MILLIS)
            dwellTriggeredFor = dwellCandidate
            haptics.perform(LauncherHaptic.DRAG_STEP)
        }
    }
    val dockFolderIntent by remember {
        derivedStateOf {
            val slot = centerSlot ?: return@derivedStateOf null
            val heldApp = drag.app ?: return@derivedStateOf null
            val itemKey = keys.getOrNull(slot) ?: return@derivedStateOf null
            if (itemKey == heldApp.key) return@derivedStateOf null
            if (HomeFolder.isFolderKey(itemKey)) {
                // Back onto its own folder, an app dragged out of it simply returns there (the drop changes nothing).
                val fId = HomeFolder.idFromKey(itemKey) ?: return@derivedStateOf null
                FolderDropAction.AddToFolder(fId)
            } else if (dwellCandidate != null && dwellTriggeredFor == dwellCandidate) {
                FolderDropAction.CreateFolder(itemKey)
            } else {
                null
            }
        }
    }

    // Where the held item would land: between dock items, on a slot it replaces, or creating/adding to a folder.
    val target by remember(vertical) {
        derivedStateOf {
            val activeKey = drag.app?.key ?: drag.folder?.key
            if (activeKey == null || !drag.activeOnHome || outer.isEmpty || inner.isEmpty) return@derivedStateOf null
            val centre = drag.pointer - drag.grab
            if (!inDockZone(centre)) return@derivedStateOf null
            val count = keys.size
            val intent = dockFolderIntent
            val folderSlot = centerSlot
            if (intent != null && folderSlot != null && count > 0) {
                val centerOffset = if (vertical) {
                    Offset(inner.center.x, inner.top + inner.height * (folderSlot + 0.5f) / count)
                } else {
                    val visual = if (rtl) count - 1 - folderSlot else folderSlot
                    Offset(inner.left + inner.width * (visual + 0.5f) / count, inner.center.y)
                }
                return@derivedStateOf DropHover(DockTarget(folderSlot, replace = true), centerOffset)
            }
            val slot = if (vertical) {
                HomeGeometry.verticalDockTarget(centre.y, inner.top, inner.height, count, maxDock, reorder = activeKey in keys)
            } else {
                HomeGeometry.dockTarget(centre.x, inner.left, inner.width, count, maxDock, rtl, reorder = activeKey in keys)
            }
            // Don't replace a folder with its own app when dragging out of that dock folder.
            if (drag.origin == DragOrigin.FOLDER && slot.replace && drag.originFolderId != null &&
                keys.getOrNull(slot.index) == HomeFolder.keyFor(drag.originFolderId!!)
            ) {
                return@derivedStateOf null
            }
            val centerOffset = if (vertical) {
                val y = if (slot.replace && count > 0) {
                    inner.top + inner.height * (slot.index + 0.5f) / count
                } else {
                    inner.top + HomeGeometry.verticalDockBoundary(slot.index, inner.height, count)
                }
                Offset(inner.center.x, y)
            } else {
                val x = if (slot.replace && count > 0) {
                    val visual = if (rtl) count - 1 - slot.index else slot.index
                    inner.left + inner.width * (visual + 0.5f) / count
                } else {
                    inner.left + HomeGeometry.dockBoundary(slot.index, inner.width, count, rtl)
                }
                Offset(x, inner.center.y)
            }
            DropHover(slot, centerOffset)
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { target }.collect { drag.dockHover = it } }
    LaunchedEffect(Unit) { snapshotFlow { dockFolderIntent }.collect { drag.dockFolderAction = it } }

    val showSurface = dock.isNotEmpty() || drag.activeOnHome || editMode
    val customizeDockLabel = stringResource(R.string.inplace_action_customize_dock)
    val dockOutlineCorner = (appearance.dockCornerRadiusDp?.dp ?: surface.corner)
    val itemTouchMaxWidth = if (showLabels) maxOf(60.dp, dockIcon + 14.dp) else maxOf(48.dp, dockIcon + 4.dp)

    val containerModifier = Modifier
        .fillMaxSize()
        // While a widget is selected, the first tap or drag on the dock only leaves that mode.
        .exitWidgetEditOnTap(widgets)
        .let { if (showSurface) it.homeSurface(surface) else it }
        .editModeOutline(active = editMode, corner = dockOutlineCorner, selected = selectedForEdit)
        .semantics {
            customActions = listOf(CustomAccessibilityAction(customizeDockLabel) { onCustomizeDock(); true })
        }
        .pointerInput(editMode) {
            if (!editMode) {
                detectTapGestures(
                    onLongPress = {
                        if (!drag.active && vm.openFolderId == null) onCustomizeDock()
                    },
                )
            }
        }
        .padding(horizontal = barInnerHorizontalPad)
        .onGloballyPositioned { inner = it.boundsInRoot() }
        .drawBehind {
            if (dockFolderIntent != null) return@drawBehind
            val hover = target?.target ?: return@drawBehind
            val count = keys.size
            val colour = surface.content.copy(alpha = 0.85f)
            if (count == 0) {
                drawRoundRect(colour, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(2.dp.toPx()))
            } else if (vertical) {
                if (hover.replace) {
                    val slot = size.height / count
                    drawRoundRect(
                        colour,
                        topLeft = Offset(0f, slot * hover.index),
                        size = Size(size.width, slot),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(2.dp.toPx()),
                    )
                } else {
                    val y = HomeGeometry.verticalDockBoundary(hover.index, size.height, count)
                    drawLine(
                        colour,
                        Offset(size.width * 0.15f, y),
                        Offset(size.width * 0.85f, y),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            } else if (hover.replace) {
                val slot = size.width / count
                val visual = if (rtl) count - 1 - hover.index else hover.index
                drawRoundRect(
                    colour,
                    topLeft = Offset(slot * visual, 0f),
                    size = Size(slot, size.height),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(2.dp.toPx()),
                )
            } else {
                val x = HomeGeometry.dockBoundary(hover.index, size.width, count, rtl)
                drawLine(
                    colour,
                    Offset(x, size.height * 0.15f),
                    Offset(x, size.height * 0.85f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

    @Composable
    fun DockSlot(index: Int, item: HomeSlotItem, slotModifier: Modifier) {
        val showFolderRing = dockFolderIntent != null && target?.target?.index == index
        Box(slotModifier, contentAlignment = Alignment.Center) {
            when (item) {
                is HomeSlotItem.App -> {
                    val app = item.app
                    AppTarget(
                        onClick = { vm.launch(app, it) },
                        actions = rememberAppActions(app, state, vm, Placement.GRID_DOCK),
                        headerApp = app,
                        drag = remember(app, drag) { drag.dragOf(app, DragOrigin.DOCK) },
                        modifier = (if (vertical) Modifier.fillMaxSize() else Modifier.widthIn(min = 48.dp, max = itemTouchMaxWidth).fillMaxHeight())
                            .graphicsLayer { alpha = if (drag.isHolding(app.key)) 0f else 1f },
                    ) {
                        Column(
                            Modifier.fillMaxSize().heightIn(min = 48.dp).padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                FolderPreviewRing(dockIcon, active = showFolderRing, reduceMotion = reduceMotion)
                                AppIcon(app, dockIcon, modifier = it)
                            }
                            if (showLabels) {
                                val label = TextStyle(fontSize = profile.gridLabelSp.sp, fontFamily = tokens.fontFamily)
                                Text(
                                    app.label,
                                    style = if (surface.onWallpaper) wallpaperTextStyle(label, surface.content) else label.copy(color = surface.content),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (surface.onWallpaper) Modifier.wallpaperLabelPill(horizontalPadding = 5.dp, verticalPadding = 1.dp) else Modifier,
                                )
                            }
                        }
                    }
                }
                is HomeSlotItem.Folder -> {
                    val folder = item.folder
                    val iconBounds = remember { FolderIconBounds() }
                    val folderDescription = pluralStringResource(
                        R.plurals.folder_content_description,
                        item.apps.size,
                        folder.name,
                        item.apps.size,
                    )
                    val folderUnreadState = folderUnreadStateDescription(item.apps)
                    AppTarget(
                        onClick = { vm.openFolder(folder.id, FolderAnchor(iconBounds.bounds, onPages = false, onSideDock = vertical)) },
                        actions = rememberFolderActions(
                            folder,
                            state,
                            vm,
                            Placement.GRID_DOCK,
                            anchor = remember(iconBounds, vertical) {
                                { FolderAnchor(iconBounds.bounds, onPages = false, onSideDock = vertical) }
                            },
                        ),
                        accessibilityLabel = folderDescription,
                        headerContent = { FolderMenuHeader(folder, item.apps) },
                        longClickLabel = stringResource(R.string.folder_options_label),
                        drag = remember(folder, item.apps, drag) { drag.dragOfFolder(folder, item.apps, DragOrigin.DOCK) },
                        modifier = (if (vertical) Modifier.fillMaxSize() else Modifier.widthIn(min = 48.dp, max = itemTouchMaxWidth).fillMaxHeight())
                            .graphicsLayer { alpha = if (drag.isHolding(folder.key)) 0f else 1f }
                            .semantics {
                                folderUnreadState?.let { stateDescription = it }
                            },
                    ) {
                        Column(
                            Modifier.fillMaxSize().heightIn(min = 48.dp).padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                Modifier
                                    .onPlaced(iconBounds::attach)
                                    // The open folder's panel shows these apps; the icon comes back as it closes.
                                    .graphicsLayer { alpha = if (vm.coveredFolderId == folder.id) 0f else 1f },
                                contentAlignment = Alignment.Center,
                            ) {
                                FolderPreviewRing(dockIcon, active = showFolderRing, reduceMotion = reduceMotion, color = folder.appearance.color)
                                FolderIcon(item.apps, dockIcon, showNotificationDot = true, appearance = folder.appearance)
                            }
                            if (folder.appearance.label.isVisible(showLabels)) {
                                val label = TextStyle(fontSize = profile.gridLabelSp.sp, fontFamily = tokens.fontFamily)
                                Text(
                                    folder.name,
                                    style = if (surface.onWallpaper) wallpaperTextStyle(label, surface.content) else label.copy(color = surface.content),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (surface.onWallpaper) Modifier.wallpaperLabelPill(horizontalPadding = 5.dp, verticalPadding = 1.dp) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val outerModifier = if (vertical) {
        modifier.onGloballyPositioned { outer = it.boundsInRoot() }
    } else {
        modifier.height(profile.dockBarHeightDp.dp).onGloballyPositioned { outer = it.boundsInRoot() }
    }
    Box(outerModifier) {
        if (vertical) {
            Column(containerModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                dock.forEachIndexed { index, item ->
                    key(item.key) { DockSlot(index, item, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        } else {
            Row(containerModifier, verticalAlignment = Alignment.CenterVertically) {
                dock.forEachIndexed { index, item ->
                    key(item.key) { DockSlot(index, item, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        if (editMode) {
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = customizeDockLabel,
                        onClick = onCustomizeDock,
                    )
                    .semantics { contentDescription = customizeDockLabel },
            )
        }
    }
}

/** How far above or below the dock a held icon's centre may be and still target it. */
private val DOCK_REACH = 12.dp

@Composable
private fun HomeOptions(
    grid: Boolean,
    /** Lawnchair's layout lock: Customize, adding widgets and editing favorites rearrange the home, so they are left out. */
    locked: Boolean,
    onDismiss: () -> Unit,
    onCustomize: () -> Unit,
    onSettings: () -> Unit,
    focusToggleLabel: Int? = null,
    onFocusToggle: () -> Unit = {},
    onWallpaper: () -> Unit,
    onEditFavorites: () -> Unit,
    onWidgets: () -> Unit,
) {
    // The stock-launcher trio first, in the stock order; the launcher's own extras follow. Drawn with the app
    // popup, so it opens at the touch point, stays inside the screen margin and matches the app menus.
    val items = buildList {
        add(MenuAction(stringResource(R.string.home_menu_wallpapers), LauncherIcons.StylePalette, onClick = onWallpaper))
        if (!locked) {
            if (grid) {
                add(MenuAction(stringResource(R.string.widget_picker_title), LauncherIcons.LayoutGrid, onClick = onWidgets))
            } else {
                add(MenuAction(stringResource(R.string.vertical_add_widget), LauncherIcons.LayoutGrid, onClick = onWidgets))
                add(MenuAction(stringResource(R.string.action_edit_favorites), Icons.Filled.Star, onClick = onEditFavorites))
            }
        }
        add(MenuAction(stringResource(R.string.home_settings_menu), Icons.Filled.Settings, onClick = onSettings))
        if (!locked) add(MenuAction(stringResource(R.string.inplace_menu_customize), LauncherIcons.EditPencil, onClick = onCustomize))
        focusToggleLabel?.let { add(MenuAction(stringResource(it), LauncherIcons.Hourglass, onClick = onFocusToggle)) }
    }
    AppContextMenu(expanded = true, onDismissRequest = onDismiss, actions = items)
}

@Composable
private fun HomeEditModeBar(
    settings: org.openminimal.launcher.data.LauncherSettings,
    elements: List<HomeElement>,
    activeElement: HomeElement?,
    onSelectElement: (HomeElement) -> Unit,
    onDone: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.menuCorner)
    val chipShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp))
    Surface(
        modifier = Modifier
            .widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .frostedPanel(shape, tokens.menuContainer),
        shape = shape,
        color = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
        shadowElevation = tokens.menuShadowElevation,
        border = tokens.menuBorder?.let { BorderStroke(tokens.borderWidth, it) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                elements.forEach { element ->
                    val name = stringResource(elementLabelRes(element))
                    val visible = CustomizeOptions.isVisible(element, settings)
                    val label = if (visible) name else stringResource(R.string.inplace_element_hidden_suffix, name)
                    val selected = activeElement == element
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectElement(element) },
                        shape = chipShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.iconBadgeContainer,
                            selectedLabelColor = tokens.iconBadgeContent,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = tokens.dividerColor,
                            selectedBorderColor = tokens.colorScheme.primary,
                        ),
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = tokens.fontFamily),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
            Button(
                onClick = onDone,
                shape = chipShape,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(R.string.inplace_done),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = tokens.fontFamily,
                    ),
                )
            }
        }
    }
}

fun layoutName(mode: LayoutMode): Int = when (mode) {
    LayoutMode.GRID -> R.string.layout_grid
    LayoutMode.VERTICAL -> R.string.layout_vertical
}
