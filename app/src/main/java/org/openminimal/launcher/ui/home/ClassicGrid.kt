/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (Workspace.java drag-over modes, celllayout/ReorderPreviewAnimation.kt).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.rememberAppActions
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.TransformOrigin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.input.pointer.pointerInput
import org.openminimal.launcher.ui.components.AppContextMenu
import kotlin.math.roundToInt
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.ClassicPages
import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.hasForcedFolderLabel
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.ReorderSolver
import org.openminimal.launcher.data.RestoredWidgetPlaceholders
import org.openminimal.launcher.data.RoomPlan
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AccessibilitySemantics
import org.openminimal.launcher.ui.components.GridStepAvailability
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.GridAppCell
import org.openminimal.launcher.ui.components.GridFolderCell
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.MenuActionGroup
import org.openminimal.launcher.ui.components.editModeOutline
import org.openminimal.launcher.ui.components.rememberFolderActions
import org.openminimal.launcher.ui.customize.HomeElement
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.widgets.WidgetCanvas
import org.openminimal.launcher.ui.widgets.WidgetController
import org.openminimal.launcher.ui.widgets.WidgetDragPhase
import org.openminimal.launcher.ui.widgets.WidgetDropHover
import org.openminimal.launcher.ui.widgets.WidgetGridSync
import org.openminimal.launcher.ui.widgets.WidgetPicker
import org.openminimal.launcher.ui.widgets.exitWidgetEditOnTap
import org.openminimal.launcher.ui.widgets.rememberRestoredProviders
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec

/** How close to the screen edge a held icon must be to start turning the page, and how long it must stay. */
private val EDGE_ZONE = 48.dp
private const val EDGE_DWELL_MILLIS = 500L

/**
 * Spring-loaded pages while an icon is held: each page shrinks to [SPRING_SCALE] around a point
 * [SPRING_PIVOT_Y] down the page into a translucent card, and its neighbours peek in [SPRING_PEEK_GAP] away.
 */
private const val SPRING_SCALE = 0.8f
private const val SPRING_PIVOT_Y = 0.62f
private val SPRING_PEEK_GAP = 10.dp
private val SPRING_CARD_CORNER = 28.dp
internal const val FOLDER_DWELL_MILLIS = 100L

/**
 * Launcher3's reorder timing (`Workspace.REORDER_TIMEOUT`, `CellLayout.REORDER_ANIMATION_DURATION`,
 * `ReorderPreviewAnimation`): over an occupied cell the icons in the way first lean toward where they would go
 * for [REORDER_TIMEOUT_MILLIS], then move there in [REORDER_MILLIS] and rock gently, [REORDER_WOBBLE_MILLIS] each
 * way, to show they only moved for now. The lean is [REORDER_LEAN] of the icon size.
 */
private const val REORDER_TIMEOUT_MILLIS = 650
private const val REORDER_MILLIS = 150
private const val REORDER_WOBBLE_MILLIS = 300
private const val REORDER_LEAN = 0.12f

/** An item placed on a Classic Grid page or dock slot: either a single app or a folder. */
sealed interface HomeSlotItem {
    val key: String

    data class App(val app: AppEntry) : HomeSlotItem {
        override val key: String get() = app.key
    }

    data class Folder(val folder: HomeFolder, val apps: ImmutableList<AppEntry>) : HomeSlotItem {
        override val key: String get() = folder.key
    }
}

internal fun resolveHomeSlots(keys: List<String>, state: UiState): ImmutableList<HomeSlotItem> =
    keys.mapNotNull { key ->
        val folderId = HomeFolder.idFromKey(key)
        if (folderId != null) {
            val folder = state.settings.grid.folders[folderId] ?: return@mapNotNull null
            val resolved = state.resolve(folder.apps)
            // Focus can temporarily leave one visible app without changing the saved folder.
            if (resolved.isEmpty()) null else HomeSlotItem.Folder(
                folder.copy(apps = folder.apps.toImmutableList()).withDefaults(state.settings.appearance.defaultFolderAppearance),
                resolved,
            )
        } else {
            state.app(key)?.let { HomeSlotItem.App(it) }
        }
    }.toImmutableList()

/** What the held icon or widget is over, recomputed on every move; held in a [androidx.compose.runtime.State] so no recomposition is needed. */
private data class DropInputs(
    val columns: Int,
    val rows: Int,
    val gapPx: Float,
    val rtl: Boolean,
    val layout: Map<String, GridCell>,
    val blocked: List<CellRect>,
    val iconPx: Float,
    val labelBlockPx: Float,
)

/**
 * What a held icon is over on the pages: the cell, the icon already there (not the held one), whether the held
 * icon is within that icon's folder-creation radius ("make a folder") or its reorder radius ("make room"; outside
 * both nothing new starts), and the way the icons in the way would be pushed.
 */
private data class GridHover(
    val cell: GridCell,
    val occupant: String?,
    val inCentre: Boolean,
    val inReorder: Boolean,
    val push: ReorderSolver.Direction,
)

/**
 * The reorder plan of the last occupied cell the held icon reached. Launcher3 decides once per cell, from the
 * side the icon came in, so moving about inside the cell never changes which way the icons go.
 */
private class ReorderMemory {
    var key: Any? = null
    var plan: RoomPlan? = null
}

/**
 * The classic home: horizontally swiped pages of a fixed `columns x rows` grid shared by icons and
 * widgets, with the page dots under them. Holding an item at the screen edge turns the page.
 * Icons preview the reorder as an item hovers over them, and keep their new cells when it lands.
 */
@Composable
internal fun ClassicGrid(
    state: UiState,
    vm: LauncherViewModel,
    widgets: WidgetController,
    items: ImmutableList<HomeSlotItem>,
    profile: LauncherDeviceProfile,
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    activeEditElement: HomeElement? = null,
    onEditGrid: () -> Unit = {},
    onGridIconSize: (Float) -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val activity = androidx.activity.compose.LocalActivity.current
    val widgetState by widgets.state.collectAsStateWithLifecycle()
    val verticalWidgetState by widgets.verticalState.collectAsStateWithLifecycle()
    val drag = vm.homeDrag
    BoxWithConstraints(modifier.clipToBounds()) {
        val settings = state.settings
        val density = LocalDensity.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val columns = profile.columns
        val rows = profile.rows
        val gap = minOf(profile.gridGapDp, maxWidth.value / (columns * 2))
        val indicatorHeight = profile.pageIndicatorHeightDp
        val pageHeight = (maxHeight.value - indicatorHeight).coerceAtLeast(rows.toFloat())
        val cellWidth = ((maxWidth.value - gap * (columns - 1)) / columns).coerceAtLeast(1f)
        val cellHeight = ((pageHeight - gap * (rows - 1)) / rows).coerceAtLeast(1f)
        val labelHeightFull = with(density) { (profile.gridLabelSp * 2.4f).sp.toDp().value }
        val labelHeightSingle = with(density) { (profile.gridLabelSp * 1.35f).sp.toDp().value }
        val icons = LauncherDeviceProfile.fitWorkspaceIconDp(
            preferredIconDp = profile.preferredIconDp,
            cellWidthDp = cellWidth,
            cellHeightDp = cellHeight,
            showLabels = settings.grid.showLabels || settings.grid.hasForcedFolderLabel(settings.grid.pinned),
            labelHeightFullDp = labelHeightFull,
            labelHeightSingleDp = labelHeightSingle,
        )
        val labelLines = if (cellHeight < LauncherDeviceProfile.COMPACT_CELL_HEIGHT_DP) 1 else 2
        val grid = WidgetGridSpec(columns, cellWidth, cellHeight, gap, rows)
        val gapPx = with(density) { gap.dp.toPx() }

        // Widgets that WidgetCanvas draws; the same bounds rule keeps icons and widgets in agreement.
        val realBlocked = remember(widgetState.items, columns, rows) {
            widgetState.rects.filter { WidgetGrid.inBounds(it, columns, rows) }
        }
        val keys = remember(items) { items.map { it.key } }
        val stored = settings.grid.cells
        val pinned = settings.grid.pinned
        val allWidgetPlacements = remember(widgetState.items, verticalWidgetState.items) {
            (widgetState.items + verticalWidgetState.items).map { it.placement }
        }
        val restoredSetup = widgetState.restoredSetup
        val classicPlaceholders = remember(restoredSetup, allWidgetPlacements, columns, rows, pinned, stored) {
            RestoredWidgetPlaceholders.classicPlaceholders(
                setup = restoredSetup,
                currentPlacements = allWidgetPlacements,
                columns = columns,
                rows = rows,
                pinnedKeys = pinned,
                storedIconCells = stored,
            )
        }
        val resolvedProviders = rememberRestoredProviders(
            placeholders = classicPlaceholders,
            allApps = state.allApps,
            refreshKey = widgetState to vm.widgetProviderRevision,
        )
        val appsByPackageProfile = remember(state.allApps) {
            state.allApps.filterNot { it.isShortcut }.associateBy { it.packageName to it.profileSerial }
        }
        val placeholderRects = remember(classicPlaceholders) { classicPlaceholders.map { it.rect } }
        val blocked = remember(realBlocked, placeholderRects) { realBlocked + placeholderRects }
        val layout = remember(columns, rows, keys, stored, blocked) {
            ClassicPlacement.resolve(columns, keys, stored, blocked, rows)
        }
        // Focus may hide an icon temporarily; its page still exists and cannot be removed as empty.
        val savedLayout = remember(columns, rows, pinned, keys, stored, blocked, layout) {
            if (pinned == keys) layout else ClassicPlacement.resolve(columns, pinned, stored, blocked, rows)
        }
        val savedWidgetRects = remember(widgetState.items, placeholderRects) { widgetState.rects + placeholderRects }
        val pages = remember(savedLayout, savedWidgetRects, settings.grid.keptPages) {
            ClassicPages(savedLayout, savedWidgetRects, settings.grid.keptPages)
        }
        val realPages = pages.count
        // While an icon or widget is held, one empty page waits after the last one, unless it is that page's only content.
        val heldKey = drag.app?.key ?: drag.folder?.key
        val draggedWidgetId = widgets.draggedWidgetId
        val widgetRects by rememberUpdatedState(remember(widgetState.items, columns, rows) {
            widgetState.items.filter { WidgetGrid.inBounds(it.placement.rect, columns, rows) }.map { it.placement }
        })
        val currentPlaceholders by rememberUpdatedState(classicPlaceholders)
        // Real widgets only: WidgetCoordinator verifies expectedOtherWidgets against its persisted placements.
        val otherRealWidgets by remember {
            derivedStateOf {
                widgetRects.filter { it.appWidgetId != widgets.draggedWidgetId }.map { it.rect }
            }
        }
        val otherWidgets by remember {
            derivedStateOf {
                otherRealWidgets + currentPlaceholders
                    .filter { it.id != widgets.draggedPlaceholder?.id }
                    .map { it.rect }
            }
        }
        val spare = when {
            realPages >= VerticalWidgets.PAGE || pages.isEmpty(realPages - 1) -> false
            drag.activeOnHome -> realPages - 1 in settings.grid.keptPages ||
                ClassicPlacement.pageCount(savedLayout, savedWidgetRects, ignoring = heldKey) == realPages
            // A widget from the picker or a restored placeholder gets a spare page to land on, like a placed widget.
            widgets.activelyDragging && (draggedWidgetId != null || widgets.pickerDragEntry != null || widgets.draggedPlaceholder != null) -> {
                realPages - 1 in settings.grid.keptPages ||
                    ClassicPlacement.pageCount(savedLayout, otherWidgets) == realPages
            }
            widgets.dragPhase == WidgetDragPhase.SETTLING &&
                (widgets.dragSettlingTargetPage ?: -1) >= realPages &&
                realPages < VerticalWidgets.PAGE -> true
            else -> false
        }
        val pageTotal = realPages + if (spare) 1 else 0
        val pageTotalState by rememberUpdatedState(pageTotal)
        // The page Home returns to, which is also the one the grid opens on; trimmed to the pages there are.
        val defaultPage = settings.grid.defaultPage.coerceIn(0, realPages - 1)
        val pagerState = rememberPagerState(initialPage = defaultPage) { pageTotalState }
        val pagesLoaded = state.appsLoaded && widgetState.loaded
        var openedDefaultPage by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(pagesLoaded) {
            if (pagesLoaded && !openedDefaultPage) {
                openedDefaultPage = true
                pagerState.requestScrollToPage(defaultPage)
            }
        }
        val reduceMotion = LocalReduceMotion.current
        WallpaperOffsetEffect(
            pager = pagerState,
            pageCount = realPages,
            enabled = settings.grid.scrollsWallpaper(settings.style) && !reduceMotion,
        )

        // Spring-loaded mode: 0 at rest, 1 while an item is dragged. Reduced motion snaps it and keeps the pages
        // full size, so only the cards and the drop targets show.
        val spring = remember { Animatable(0f) }
        val currentReduceMotion by rememberUpdatedState(reduceMotion)
        val springScale = remember { { if (currentReduceMotion) 1f else 1f - (1f - SPRING_SCALE) * spring.value } }
        val springLoaded = drag.activeOnHome || widgets.activelyDragging
        LaunchedEffect(springLoaded, reduceMotion) {
            val target = if (springLoaded) 1f else 0f
            if (reduceMotion) {
                spring.snapTo(target)
            } else {
                spring.animateTo(target, tween(SETTLE_MILLIS, easing = FastOutSlowInEasing))
            }
        }
        LaunchedEffect(drag, widgets) {
            snapshotFlow { springScale() }.collect {
                drag.pagesScale = it
                widgets.dragPagesScale = it
            }
        }

        val pageLoad = remember(layout, blocked) {
            val load = HashMap<Int, Int>()
            layout.values.forEach { load.merge(it.page, 1, Int::plus) }
            blocked.forEach { load.merge(it.page, 1, Int::plus) }
            load
        }
        // A page can always move toward an existing page; a new one only opens for a page that holds something else.
        val canMovePage = remember(realPages, pageLoad) {
            { page: Int, delta: Int ->
                val target = page + delta
                when {
                    target < 0 || target >= WidgetGrid.MAX_PAGES -> false
                    target < realPages -> true
                    else -> (pageLoad[page] ?: 0) > 1
                }
            }
        }
        SideEffect {
            onGridIconSize(icons)
            vm.reportGridGeometry(columns, rows, blocked)
            // Pin requests are confirmed over other apps, away from this composition; they place with this geometry.
            org.openminimal.launcher.pin.HomePinTargets.classicContext = org.openminimal.launcher.data.GridContext(columns, rows, blocked)
            org.openminimal.launcher.pin.HomePinTargets.classicWidgetGrid = grid
            widgets.iconRects = layout.values.map { CellRect(it.x, it.y, 1, 1, it.page) } + placeholderRects
            widgets.classicIconCells = layout
            widgets.placeholderRects = placeholderRects
            widgets.pageMoveAllowed = { page, delta -> page + delta < VerticalWidgets.PAGE && canMovePage(page, delta) }
            widgets.persistIconCells = { vm.persistWidgetIconCells(settings.grid, it) }
            widgets.dismissPlaceholder = { placeholder -> vm.dismissRestoredWidgetById(placeholder.id) }
            drag.look = DragLook(cellWidth, cellHeight, icons, profile.gridLabelSp, settings.grid.showLabels)
        }
        WidgetGridSync(widgets, grid)
        LaunchedEffect(pagerState, widgets) {
            snapshotFlow { pagerState.currentPage to pagerState.isScrollInProgress }.collect { (page, scrolling) ->
                widgets.currentPage = page
                if (scrolling) widgets.clearSelection()
            }
        }

        // Home pressed while already home: back to the default page, animated.
        val currentDefaultPage by rememberUpdatedState(defaultPage)
        LaunchedEffect(vm.homeResetToken) {
            val target = currentDefaultPage
            if (vm.homeResetToken != 0 && pagerState.currentPage != target) {
                if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
            }
        }
        // Launcher3's stripEmptyScreens: once a drag is over, the empty pages between used ones collapse. The pager
        // stays on the page it showed, whose number may have changed.
        val holding = drag.phase != DragPhase.IDLE || widgets.dragging
        val currentColumns by rememberUpdatedState(columns)
        val currentRows by rememberUpdatedState(rows)
        var wasHolding by remember { mutableStateOf(false) }
        LaunchedEffect(holding) {
            if (holding) {
                wasHolding = true
                return@LaunchedEffect
            }
            if (!wasHolding) return@LaunchedEffect
            wasHolding = false
            val pageBeforeCompaction = pagerState.currentPage
            val compaction = vm.compactHomePages(currentColumns, currentRows) ?: return@LaunchedEffect
            pagerState.requestScrollToPage(compaction.follow(pageBeforeCompaction))
        }
        LaunchedEffect(pageTotal) {
            if (pagerState.currentPage >= pageTotal) pagerState.scrollToPage(pageTotal - 1)
        }
        BackHandler(enabled = drag.active) { drag.cancel() }
        // Every way out of the home ends a held icon: the launcher pausing or Home being pressed flies it back,
        // and leaving composition (a layout switch) forgets it so no later hold is refused.
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { drag.cancel() }
        LaunchedEffect(vm.homeResetToken) { if (vm.homeResetToken != 0) drag.cancel() }
        DisposableEffect(drag) {
            onDispose {
                drag.reset()
                drag.look = null
            }
        }

        // The cell under the held item's centre, or null when it is over a widget, off the page or between pages.
        var pagerBounds by remember { mutableStateOf(Rect.Zero) }
        var pagerBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
        val iconPx = with(density) { icons.dp.toPx() }
        // A cell's icon sits above its centre by half the label block under it.
        val labelBlockPx = if (settings.grid.showLabels) with(density) { 6.dp.toPx() + (profile.gridLabelSp * 1.2f).sp.toPx() } else 0f
        val inputs by rememberUpdatedState(
            DropInputs(columns, rows, gapPx, rtl, layout, blocked, iconPx, labelBlockPx),
        )
        val hovered by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val activeKey = drag.app?.key ?: drag.folder?.key
                val bounds = pagerBounds
                if (activeKey == null || !drag.activeOnHome || bounds.isEmpty || drag.actionHover != null) {
                    return@derivedStateOf null
                }
                val now = inputs
                val centre = drag.pointer - drag.grab
                // The pages are drawn scaled down, so map the held icon back onto the full-size page. While an
                // edge page turn animates the icon is already over the page being turned to.
                val scale = drag.pagesScale
                val x = HomeGeometry.unscale(centre.x - bounds.left, bounds.width / 2f, scale)
                val y = HomeGeometry.unscale(centre.y - bounds.top, bounds.height * SPRING_PIVOT_Y, scale)
                val cell = HomeGeometry.cellNear(
                    x, y, bounds.width, bounds.height, now.columns, now.rows, now.gapPx, now.rtl,
                    HomeGeometry.widgetDropPage(pagerState.currentPage, pagerState.targetPage, pagerState.isScrollInProgress),
                ) ?: return@derivedStateOf null
                if (!ClassicPlacement.isLandable(cell, now.columns, now.blocked, now.rows)) return@derivedStateOf null
                val occupant = now.layout.entries.firstOrNull { it.value == cell && it.key != activeKey }?.key
                // Distances run between icon centres: a cell's icon sits above the cell centre by half its label.
                val w = (bounds.width + now.gapPx) / now.columns - now.gapPx
                val h = (bounds.height + now.gapPx) / now.rows - now.gapPx
                val left = HomeGeometry.cellLeft(cell, bounds.width, now.columns, now.gapPx, now.rtl)
                val top = HomeGeometry.cellTop(cell, bounds.height, now.rows, now.gapPx)
                val iconX = left + w / 2f
                val iconY = top + h / 2f - now.labelBlockPx / 2f
                val dx = iconX - x
                val dy = iconY - (y - now.labelBlockPx / 2f)
                val distance = kotlin.math.hypot(dx, dy)
                val reorderRadius = HomeGeometry.reorderRadius(iconX, iconY, left, top, w, h, now.gapPx)
                GridHover(
                    cell = cell,
                    occupant = occupant,
                    inCentre = occupant != null && distance <= HomeGeometry.folderCreationRadius(reorderRadius, now.iconPx),
                    inReorder = distance < reorderRadius,
                    push = ReorderSolver.pushDirection(if (now.rtl) -dx else dx, dy),
                )
            }
        }
        val haptics = LocalLauncherHaptics.current
        val folderIntent by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val hover = hovered ?: return@derivedStateOf null
                val occupant = hover.occupant ?: return@derivedStateOf null
                val heldApp = drag.app ?: return@derivedStateOf null
                if (!hover.inCentre) return@derivedStateOf null
                if (HomeFolder.isFolderKey(occupant)) {
                    // Back onto its own folder, an app dragged out of it simply returns there (the drop changes nothing).
                    val fId = HomeFolder.idFromKey(occupant) ?: return@derivedStateOf null
                    FolderDropAction.AddToFolder(fId)
                } else {
                    FolderDropAction.CreateFolder(occupant)
                }
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { folderIntent }.collect {
                drag.cellFolderAction = it
                if (it != null) haptics.perform(LauncherHaptic.DRAG_STEP)
            }
        }
        // Where the held icon would land and the icons that move out of its way, or null when the page is full
        // and the drop is refused. Over an occupied cell the plan is made once, when the icon first reaches the
        // cell's reorder radius, and kept while the icon stays in that cell or wanders into its corners.
        val reorderMemory = remember { ReorderMemory() }
        val plan by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val hover = hovered ?: return@derivedStateOf null
                if (hover.occupant == null || folderIntent != null) {
                    if (folderIntent == null) reorderMemory.key = null
                    return@derivedStateOf RoomPlan(hover.cell, emptyMap())
                }
                val now = inputs
                val heldKey = drag.app?.key ?: drag.folder?.key
                val key = Triple(hover.cell, heldKey, now)
                if (reorderMemory.key == key) return@derivedStateOf reorderMemory.plan
                if (!hover.inReorder) {
                    // A corner of a new cell starts nothing: the last plan on this page stands.
                    val last = reorderMemory.plan
                    if (reorderMemory.key != null && last != null && last.cell.page == hover.cell.page) {
                        return@derivedStateOf last
                    }
                }
                val made = ClassicPlacement.makeRoom(now.layout, heldKey, hover.cell, now.columns, now.rows, now.blocked, hover.push)
                reorderMemory.key = key
                reorderMemory.plan = made
                made
            }
        }
        LaunchedEffect(drag.phase) { if (drag.phase == DragPhase.IDLE) reorderMemory.key = null }
        val dropTarget by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val cell = plan?.cell ?: return@derivedStateOf null
                val now = inputs
                val bounds = pagerBounds
                val left = bounds.left + HomeGeometry.cellLeft(cell, bounds.width, now.columns, now.gapPx, now.rtl)
                val top = bounds.top + HomeGeometry.cellTop(cell, bounds.height, now.rows, now.gapPx)
                val w = (bounds.width + now.gapPx) / now.columns - now.gapPx
                val h = (bounds.height + now.gapPx) / now.rows - now.gapPx
                DropHover(cell, Offset(left + w / 2f, top + h / 2f))
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { dropTarget to plan }.collect { (target, made) ->
                drag.cellHover = target
                drag.cellReflow = if (target == null) null else made?.moves
            }
        }
        // The other icons lean toward where they would go, and only move after Launcher3's reorder timeout, so
        // sweeping across the page does not shuffle it; a drop before then still reorders. A full page refuses
        // with a shake and a reject haptic instead.
        var reflowPreview by remember { mutableStateOf<Map<String, GridCell>>(emptyMap()) }
        var reorderHint by remember { mutableStateOf<Map<String, GridCell>>(emptyMap()) }
        var shakeCell by remember { mutableStateOf<GridCell?>(null) }
        val hoverCandidate by remember {
            derivedStateOf {
                val hover = hovered?.takeIf { it.occupant != null && folderIntent == null } ?: return@derivedStateOf null
                (plan?.cell ?: hover.cell) to plan?.moves
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { drag.phase to hoverCandidate }.collectLatest { (phase, candidate) ->
                when (phase) {
                    DragPhase.DRAGGING -> {
                        shakeCell = null
                        if (candidate == null) {
                            reorderHint = emptyMap()
                            reflowPreview = emptyMap()
                            return@collectLatest
                        }
                        val moves = candidate.second
                        reorderHint = moves.orEmpty().filter { reflowPreview[it.key] != it.value }
                        delay(REORDER_TIMEOUT_MILLIS.toLong())
                        reorderHint = emptyMap()
                        if (moves == null) {
                            reflowPreview = emptyMap()
                            shakeCell = candidate.first
                            haptics.perform(LauncherHaptic.INVALID_DROP)
                        } else {
                            reflowPreview = moves
                        }
                    }
                    // Only a drop that landed keeps the preview; one that flies back lets the icons slide home.
                    DragPhase.SETTLING -> {
                        shakeCell = null
                        reorderHint = emptyMap()
                        if (drag.landedCell == null) reflowPreview = emptyMap()
                    }
                    DragPhase.IDLE -> {
                        shakeCell = null
                        reorderHint = emptyMap()
                        reflowPreview = emptyMap()
                    }
                }
            }
        }

        val widgetDropRect by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val span = widgets.draggedSpan
                val bounds = pagerBoundsInWindow
                if (span == null || !widgets.activelyDragging || bounds.isEmpty || widgets.overRemoveTarget()) {
                    return@derivedStateOf null
                }
                val now = inputs
                val centre = widgets.dragPointer - widgets.dragGrab
                val scale = springScale()
                WidgetGrid.dropTarget(
                    centerX = HomeGeometry.unscale(centre.x - bounds.left, bounds.width / 2f, scale),
                    centerY = HomeGeometry.unscale(centre.y - bounds.top, bounds.height * SPRING_PIVOT_Y, scale),
                    pagerWidthPx = bounds.width,
                    pagerHeightPx = bounds.height,
                    columns = now.columns,
                    rows = now.rows,
                    gapPx = now.gapPx,
                    spanX = span.spanX,
                    spanY = span.spanY,
                    page = HomeGeometry.widgetDropPage(
                        pagerState.currentPage, pagerState.targetPage, pagerState.isScrollInProgress,
                    ),
                    rtl = now.rtl,
                    occupied = otherWidgets,
                )
            }
        }
        val widgetDropHover by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                val rect = widgetDropRect ?: return@derivedStateOf null
                // A widget from the picker comes from nowhere on the grid: it pushes icons as if it started there.
                val original = widgets.draggedOriginalRect ?: rect
                val now = inputs
                val bounds = pagerBoundsInWindow
                val shiftedIcons = ClassicPlacement.makeRoomForWidget(
                    now.layout, original, rect, now.columns, now.rows, otherWidgets,
                ) ?: return@derivedStateOf null
                val (cx, cy) = WidgetGrid.rectCenterPx(
                    rect, bounds.width, bounds.height, now.columns, now.rows, now.gapPx, now.rtl,
                )
                WidgetDropHover(rect, Offset(bounds.left + cx, bounds.top + cy), otherRealWidgets, shiftedIcons)
            }
        }
        DisposableEffect(widgets) {
            widgets.findDropHover = { widgetDropHover }
            onDispose {
                widgets.findDropHover = { null }
                widgets.persistIconCells = { false }
                widgets.dismissPlaceholder = {}
                widgets.classicIconCells = emptyMap()
                widgets.placeholderRects = emptyList()
                widgets.clearDrag()
                widgets.clearSelection()
            }
        }
        var reorderedWidgetRect by remember { mutableStateOf<CellRect?>(null) }
        LaunchedEffect(widgets) {
            snapshotFlow { widgetDropRect to widgetDropHover?.moves }.collectLatest { (rect, moves) ->
                reorderedWidgetRect = null
                if (rect != null && !moves.isNullOrEmpty()) {
                    delay(REORDER_TIMEOUT_MILLIS.toLong())
                    reorderedWidgetRect = rect
                }
            }
        }
        val widgetReordered = widgetDropRect != null && widgetDropRect == reorderedWidgetRect
        val widgetDragMoves = widgetDropHover?.moves.orEmpty()
        val settledWidgetMoves = widgets.settlingDrop?.moves.orEmpty()
        val widgetIconCells = widgets.resizePreview?.moves ?: widgets.settlingDrop?.moves
            ?: if (widgetReordered) widgetDragMoves else emptyMap()
        val widgetHints = if (widgetReordered) emptyMap() else widgetDragMoves
        val byPage = remember(layout, items, settledWidgetMoves) {
            // Until the drop, keep each icon composed on its original page so it can animate back.
            items.filter { it.key in layout }.groupBy { settledWidgetMoves[it.key]?.page ?: layout.getValue(it.key).page }
        }

        // Holding an icon or widget at the screen edge turns the page after a short dwell, again each dwell.
        val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
        val edgePx = with(density) { EDGE_ZONE.toPx() }
        val peekGapPx = with(density) { SPRING_PEEK_GAP.toPx() }
        val cardCornerPx = with(density) { SPRING_CARD_CORNER.toPx() }
        val cardStroke = remember(density) { Stroke(with(density) { 1.dp.toPx() }) }
        val edge by remember {
            derivedStateOf(structuralEqualityPolicy()) {
                when {
                    drag.activeOnHome -> HomeGeometry.edge(drag.pointer.x, windowWidth, edgePx)
                    widgets.activelyDragging && !widgets.overRemoveTarget() ->
                        HomeGeometry.edge(widgets.dragPointer.x, windowWidth, edgePx)
                    else -> ScreenEdge.NONE
                }
            }
        }
        LaunchedEffect(edge, rtl) {
            if (edge == ScreenEdge.NONE) return@LaunchedEffect
            val step = HomeGeometry.pageStep(edge, rtl)
            while (true) {
                delay(EDGE_DWELL_MILLIS)
                val target = pagerState.currentPage + step
                if (target !in 0 until pagerState.pageCount) break
                haptics.perform(LauncherHaptic.PAGE_SNAP)
                if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
            }
        }

        if (editMode && activeEditElement == null && !settings.lockHomeLayout && pagesLoaded) {
            val previewItems = remember(items, savedLayout) {
                items.mapNotNull { item -> savedLayout[item.key]?.let { item to it } }
            }
            val previewWidgets = remember(widgetState.items, classicPlaceholders, columns, rows) {
                buildList {
                    widgetState.items.forEach { item ->
                        val rect = item.placement.rect
                        if (WidgetGrid.inBounds(rect, columns, rows)) add(OverviewWidget(rect, item.label))
                    }
                    classicPlaceholders.forEach { placeholder ->
                        add(OverviewWidget(placeholder.rect, RestoredWidgetPlaceholders.fallbackLabel(placeholder.widget), placeholder = true))
                    }
                }
            }
            ClassicPageOverview(
                pages = pages,
                initialPage = pagerState.currentPage.coerceIn(0, realPages - 1),
                defaultPage = defaultPage,
                columns = columns,
                rows = rows,
                items = previewItems,
                widgets = previewWidgets,
                onSetHome = vm::setDefaultPage,
                onOpen = { page ->
                    pagerState.requestScrollToPage(page)
                    vm.exitHomeEditMode()
                },
                onEdit = { edit ->
                    val shownPage = pagerState.currentPage
                    vm.editHomePages(edit, settings.grid, columns, rows)?.also { remap ->
                        pagerState.requestScrollToPage(remap.follow(shownPage))
                    }
                },
            )
            return@BoxWithConstraints
        }

        Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pageHeight.dp)
                    .onGloballyPositioned {
                        val bounds = it.boundsInRoot()
                        pagerBounds = bounds
                        val windowBounds = it.boundsInWindow()
                        pagerBoundsInWindow = windowBounds
                        widgets.dragPagesPivot = Offset(windowBounds.center.x, windowBounds.top + windowBounds.height * SPRING_PIVOT_Y)
                        drag.pagesPivot = Offset(bounds.center.x, bounds.top + bounds.height * SPRING_PIVOT_Y)
                    },
                userScrollEnabled = !widgets.dragging && drag.phase == DragPhase.IDLE && vm.openFolderId == null,
                // While an icon or widget is held every page stays composed, so the pressed gesture outlives a page flip.
                beyondViewportPageCount = if (drag.phase == DragPhase.IDLE && !widgets.dragging) 1 else pageTotal,
                key = { it },
            ) { page ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = spring.value
                            if (p == 0f) return@graphicsLayer
                            val scale = springScale()
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, SPRING_PIVOT_Y)
                            val distance = page - (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            val shift = HomeGeometry.springPageShift(
                                if (rtl) -distance else distance, size.width, scale, peekGapPx * p,
                            )
                            translationX = if (rtl) -shift else shift
                        }
                        .drawBehind {
                            val p = spring.value
                            if (p == 0f) return@drawBehind
                            // The page card; the neighbour an edge dwell is about to turn to brightens.
                            val towards = page == pagerState.currentPage + HomeGeometry.pageStep(edge, rtl) &&
                                edge != ScreenEdge.NONE
                            val corner = CornerRadius(cardCornerPx / springScale())
                            drawRoundRect(
                                tokens.onWallpaper.copy(alpha = (if (towards) 0.22f else 0.12f) * p),
                                cornerRadius = corner,
                            )
                            drawRoundRect(
                                tokens.onWallpaper.copy(alpha = 0.32f * p),
                                cornerRadius = corner,
                                style = cardStroke,
                            )
                        }
                        .padding(horizontal = if (editMode) 2.dp else 0.dp)
                        .editModeOutline(
                            active = editMode,
                            selected = activeEditElement == HomeElement.GRID,
                        ),
                ) {
                    WidgetCanvas(
                        widgets, grid, page, gridIconDp = icons, reduceMotion = reduceMotion,
                        onOpenCalendar = vm::openCalendar,
                        modifier = Modifier.zIndex(if (widgets.editing) 1f else 0f),
                        atAGlanceSettings = settings.atAGlance,
                        hasCalendarPermission = vm.hasCalendarPermission,
                        placeholders = classicPlaceholders,
                        resolvedProviders = resolvedProviders,
                        appsByPackageProfile = appsByPackageProfile,
                        onTapPlaceholder = { placeholder -> activity?.let { vm.setUpRestoredWidget(placeholder.id, it) } },
                        onDismissPlaceholder = { placeholder -> vm.dismissRestoredWidgetById(placeholder.id) },
                    )
                    val target = dropTarget?.target
                    if (target != null && target.page == page && folderIntent == null) {
                        Box(
                            Modifier
                                .offset(((cellWidth + gap) * target.x).dp, ((cellHeight + gap) * target.y).dp)
                                .size(cellWidth.dp, cellHeight.dp)
                                .padding(4.dp)
                                .background(tokens.onWallpaper.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                                .border(1.5.dp, tokens.onWallpaper.copy(alpha = 0.75f), RoundedCornerShape(18.dp)),
                        )
                    }
                    byPage[page].orEmpty().forEach { item ->
                        key(item.key) {
                            val storedCell = layout.getValue(item.key)
                            val widgetDestination = widgetIconCells[item.key]
                            val cell = settledWidgetMoves[item.key]?.takeIf { it.page != storedCell.page } ?: storedCell
                            val showFolderRing by remember(cell) {
                                derivedStateOf(structuralEqualityPolicy()) { folderIntent != null && hovered?.cell == cell }
                            }
                            val destination = widgetDestination ?: reflowPreview[item.key] ?: cell
                            val destinationPx = with(density) {
                                val pageWidth = (cellWidth + gap) * columns - gap
                                Offset(
                                    ((cellWidth + gap) * destination.x + (destination.page - cell.page) * pageWidth).dp.toPx(),
                                    ((cellHeight + gap) * destination.y).dp.toPx(),
                                )
                            }
                            // Animate the grid position itself so committing the new cell preserves the animation.
                            // Read inside graphicsLayer so animating icons never recompose per frame.
                            val iconPosition = animateOffsetAsState(
                                destinationPx, tween(if (reduceMotion) 0 else REORDER_MILLIS), label = "home icon position",
                            )
                            val cellPx = with(density) {
                                Offset(((cellWidth + gap) * cell.x).dp.toPx(), ((cellHeight + gap) * cell.y).dp.toPx())
                            }
                            val shake = remember(cell) { Animatable(0f) }
                            val widgetMove = widgetDestination?.takeIf {
                                widgets.activelyDragging && it.page == cell.page
                            }
                            val makeRoomTo = widgetMove ?: reflowPreview[item.key]
                            // Launcher3's reorder preview: lean toward the new cell while waiting, then rock
                            // there until the drop, pointing back to where the icon came from.
                            val hintTo = widgetHints[item.key] ?: reorderHint[item.key]
                            val rocking = widgetMove != null || makeRoomTo != null && drag.phase == DragPhase.DRAGGING
                            val bounce = remember(cell) { Animatable(Offset.Zero, Offset.VectorConverter) }
                            LaunchedEffect(bounce, hintTo, makeRoomTo, rocking, reduceMotion) {
                                val towards = hintTo ?: makeRoomTo.takeIf { rocking }
                                if (towards == null || reduceMotion) {
                                    if (bounce.value != Offset.Zero) {
                                        if (reduceMotion) bounce.snapTo(Offset.Zero)
                                        else bounce.animateTo(Offset.Zero, tween(REORDER_MILLIS, easing = LinearOutSlowInEasing))
                                    }
                                    return@LaunchedEffect
                                }
                                val lean = with(density) {
                                    val dx = ((towards.page - cell.page) * columns + towards.x - cell.x) *
                                        (cellWidth + gap) * (if (rtl) -1 else 1)
                                    val dy = (towards.y - cell.y) * (cellHeight + gap)
                                    val length = kotlin.math.hypot(dx, dy).coerceAtLeast(0.001f)
                                    val magnitude = icons.dp.toPx() * REORDER_LEAN
                                    Offset(dx / length * magnitude, dy / length * magnitude)
                                }
                                if (hintTo != null) {
                                    bounce.animateTo(lean, tween(REORDER_TIMEOUT_MILLIS, easing = FastOutSlowInEasing))
                                } else {
                                    while (true) {
                                        bounce.animateTo(-lean, tween(REORDER_WOBBLE_MILLIS, easing = FastOutSlowInEasing))
                                        bounce.animateTo(lean, tween(REORDER_WOBBLE_MILLIS, easing = FastOutSlowInEasing))
                                    }
                                }
                            }
                            val shaking = shakeCell == cell
                            LaunchedEffect(shake, shaking) {
                                if (shake.value != 0f) shake.snapTo(0f)
                                if (!shaking || reduceMotion) return@LaunchedEffect
                                val amplitude = with(density) { 4.dp.toPx() }
                                for (step in floatArrayOf(1f, -1f, 0.6f, -0.6f, 0f)) {
                                    shake.animateTo(amplitude * step, tween(45))
                                }
                            }
                            val itemModifier = Modifier
                                .offset(((cellWidth + gap) * cell.x).dp, ((cellHeight + gap) * cell.y).dp)
                                .size(cellWidth.dp, cellHeight.dp)
                                .exitWidgetEditOnTap(widgets)
                                .graphicsLayer {
                                    alpha = if (drag.isHolding(item.key)) 0f else 1f
                                    val pos = iconPosition.value
                                    translationX = (pos.x - cellPx.x) * (if (rtl) -1 else 1) + shake.value + bounce.value.x
                                    translationY = pos.y - cellPx.y + bounce.value.y
                                }
                            val canPrevious = canMovePage(cell.page, -1)
                            val canNext = canMovePage(cell.page, 1)
                            val steps = AccessibilitySemantics.gridStepAvailability(cell, columns, rows, rtl, blocked)
                            // Built when first needed (a hold or TalkBack), and the same instance across the
                            // recompositions a drag causes, so unchanged cells skip.
                            val moveActions = remember(item, vm, rtl, steps, canPrevious, canNext) {
                                { resources: Resources ->
                                    gridMoveActions(resources, item.key, (item as? HomeSlotItem.App)?.app, vm, rtl, steps, canPrevious, canNext)
                                }
                            }
                            when (item) {
                                is HomeSlotItem.App -> GridAppCell(
                                    app = item.app,
                                    iconSize = icons.dp,
                                    labelSp = profile.gridLabelSp,
                                    showLabel = settings.grid.showLabels,
                                    contentColor = tokens.homeLabelColor,
                                    onWallpaper = true,
                                    onClick = { if (widgets.editing) widgets.clearSelection() else vm.launch(item.app, it) },
                                    actions = rememberAppActions(item.app, state, vm, null, extra = moveActions),
                                    drag = if (widgets.editing || widgets.dragging) null else remember(item.app, drag) {
                                        drag.dragOf(item.app, DragOrigin.HOME)
                                    },
                                    fillHeight = true,
                                    folderPreview = showFolderRing,
                                    reduceMotion = reduceMotion,
                                    labelLines = labelLines,
                                    modifier = itemModifier,
                                )
                                is HomeSlotItem.Folder -> {
                                    val iconBounds = remember { FolderIconBounds() }
                                    GridFolderCell(
                                    folder = item.folder,
                                    apps = item.apps,
                                    iconSize = icons.dp,
                                    labelSp = profile.gridLabelSp,
                                    showLabel = settings.grid.showLabels,
                                    contentColor = tokens.homeLabelColor,
                                    onWallpaper = true,
                                    onClick = {
                                        if (widgets.editing) {
                                            widgets.clearSelection()
                                        } else {
                                            vm.openFolder(item.folder.id, FolderAnchor(iconBounds.bounds, onPages = true))
                                        }
                                    },
                                    actions = rememberFolderActions(
                                        item.folder,
                                        state,
                                        vm,
                                        homeSlot = Placement.GRID_HOME,
                                        anchor = remember(iconBounds) { { FolderAnchor(iconBounds.bounds, onPages = true) } },
                                        extra = moveActions,
                                    ),
                                    drag = if (widgets.editing || widgets.dragging) null else remember(item.folder, item.apps, drag) {
                                        drag.dragOfFolder(item.folder, item.apps, DragOrigin.HOME)
                                    },
                                    fillHeight = true,
                                    folderPreview = showFolderRing,
                                    reduceMotion = reduceMotion,
                                    labelLines = labelLines,
                                    modifier = itemModifier,
                                    iconModifier = Modifier
                                        .onPlaced(iconBounds::attach)
                                        // The open folder's panel shows these apps; the icon comes back as it closes.
                                        .graphicsLayer { alpha = if (vm.coveredFolderId == item.folder.id) 0f else 1f },
                                    )
                                }
                            }
                        }
                    }
                    if (editMode) {
                        val customizeGridLabel = stringResource(R.string.inplace_action_customize_grid)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = customizeGridLabel,
                                    onClick = onEditGrid,
                                )
                                .semantics { contentDescription = customizeGridLabel },
                        )
                    }
                }
            }
            PageIndicator(
                pagerState = pagerState,
                count = pageTotal,
                spare = spare,
                defaultPage = defaultPage.takeIf { realPages > 1 },
                onSetDefaultPage = vm::setDefaultPage,
                // Choosing the home page changes the layout, so the lock leaves the dots without their menu.
                locked = settings.lockHomeLayout,
                color = tokens.onWallpaper,
                rtl = rtl,
                editMode = editMode,
                selected = activeEditElement == HomeElement.GRID,
                onEditClick = onEditGrid,
                modifier = Modifier.fillMaxWidth().height(indicatorHeight.dp),
            )
        }
        WidgetPicker(widgets, grid, state.settings.drawer.showPrivateSpace, dragToGrid = true)
    }
}

/** Dots under the pages; the page being left and the one being reached trade size and strength as you swipe. */
@Composable
private fun PageIndicator(
    pagerState: PagerState,
    count: Int,
    spare: Boolean,
    /** The page Home returns to; drawn as a small house. Null when there is only one page. */
    defaultPage: Int?,
    onSetDefaultPage: (Int) -> Unit,
    locked: Boolean,
    color: Color,
    rtl: Boolean,
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    selected: Boolean = false,
    onEditClick: (() -> Unit)? = null,
) {
    val description = stringResource(R.string.home_page_indicator, pagerState.currentPage + 1, count)
    val customizeIndicatorLabel = stringResource(R.string.inplace_action_customize_page_indicator)
    val haptics = LocalLauncherHaptics.current
    val previousPage = stringResource(R.string.accessibility_previous_page)
    val nextPage = stringResource(R.string.accessibility_next_page)
    val setDefault = stringResource(R.string.home_page_set_default)
    val page = pagerState.currentPage
    // Holding the dots offers to make the page on screen the home page. There is no button for it on the home.
    var menuAnchor by remember { mutableStateOf<Offset?>(null) }
    Box(
        modifier
            .pointerInput(editMode, count, locked) {
                if (!editMode && !locked && count > 1) {
                    detectTapGestures(
                        onLongPress = { offset ->
                            haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                            menuAnchor = offset
                        },
                    )
                }
            }
            .semantics {
                contentDescription = description
                customActions = buildList {
                    if (editMode && onEditClick != null) {
                        add(CustomAccessibilityAction(customizeIndicatorLabel) { onEditClick(); true })
                    }
                    if (page > 0) {
                        add(CustomAccessibilityAction(previousPage) { pagerState.requestScrollToPage(page - 1); true })
                    }
                    if (page < count - 1) {
                        add(CustomAccessibilityAction(nextPage) { pagerState.requestScrollToPage(page + 1); true })
                    }
                    if (!editMode && !locked && defaultPage != null && page != defaultPage && (!spare || page < count - 1)) {
                        add(CustomAccessibilityAction(setDefault) { onSetDefaultPage(page); true })
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val tokens = LocalStyleTokens.current
        val pillWidth = ((maxOf(count, 1) * 14) + 20).coerceAtLeast(56).dp
        val pillShape = RoundedCornerShape(999.dp)
        Box(
            Modifier
                .widthIn(min = pillWidth)
                .height(18.dp)
                .let { m ->
                    val backing = tokens.labelBacking
                    if (backing != null && count >= 2) {
                        m.background(backing, pillShape)
                            .let { inner -> tokens.labelBackingBorder?.let { inner.border(1.dp, it, pillShape) } ?: inner }
                    } else {
                        m
                    }
                }
                .editModeOutline(active = editMode, corner = 999.dp, selected = selected)
                .let { m ->
                    if (editMode && onEditClick != null) {
                        m.clickable(
                            role = Role.Button,
                            onClickLabel = customizeIndicatorLabel,
                            onClick = onEditClick,
                        )
                    } else {
                        m
                    }
                }
                .drawBehind {
                    if (count < 2) return@drawBehind
                    val dot = 3.dp.toPx()
                    val pitch = 14.dp.toPx()
                    val start = (size.width - pitch * (count - 1)) / 2f
                    val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                    for (page in 0 until count) {
                        val x = start + pitch * (if (rtl) count - 1 - page else page)
                        val nearness = (1f - abs(page - position)).coerceIn(0f, 1f)
                        val alpha = 0.4f + 0.55f * nearness
                        val radius = dot * (1f + 0.35f * nearness)
                        val centre = Offset(x, size.height / 2f)
                        if (page == defaultPage) {
                            drawHomeMarker(color.copy(alpha = alpha), centre, radius * 1.5f)
                        } else if (spare && page == count - 1) {
                            drawCircle(color.copy(alpha = alpha), radius, centre, style = Stroke(1.5.dp.toPx()))
                        } else {
                            drawCircle(color.copy(alpha = alpha), radius, centre)
                        }
                    }
                },
        )
        menuAnchor?.let { anchor ->
            val isDefault = pagerState.currentPage == defaultPage
            Box(Modifier.matchParentSize()) {
                Box(Modifier.absoluteOffset { IntOffset(anchor.x.roundToInt(), anchor.y.roundToInt()) }.size(1.dp)) {
                    AppContextMenu(
                        expanded = true,
                        onDismissRequest = { menuAnchor = null },
                        actions = listOf(
                            MenuAction(
                                label = stringResource(if (isDefault) R.string.home_page_is_default else R.string.home_page_set_default),
                                icon = Icons.Filled.Home,
                                group = MenuActionGroup.MANAGE,
                            ) { if (!isDefault) onSetDefaultPage(pagerState.currentPage) },
                        ),
                    )
                }
            }
        }
    }
}

/** A small house in place of a page dot: the page Home returns to. [radius] is half its width. */
private fun DrawScope.drawHomeMarker(color: Color, centre: Offset, radius: Float) {
    val roofTop = centre.y - radius
    val eaves = centre.y - radius * 0.1f
    val floor = centre.y + radius * 0.85f
    val body = radius * 0.7f
    val path = Path().apply {
        moveTo(centre.x, roofTop)
        lineTo(centre.x + radius, eaves)
        lineTo(centre.x + body, eaves)
        lineTo(centre.x + body, floor)
        lineTo(centre.x - body, floor)
        lineTo(centre.x - body, eaves)
        lineTo(centre.x - radius, eaves)
        close()
    }
    drawPath(path, color)
}

/** Accessibility custom actions that move a home item one cell or one page, omitted from the visual popup. */
private fun gridMoveActions(
    resources: Resources,
    key: String,
    subject: AppEntry?,
    vm: LauncherViewModel,
    rtl: Boolean,
    steps: GridStepAvailability,
    canPrevious: Boolean,
    canNext: Boolean,
): List<MenuAction> {
    // Cells count from the start edge, so visual left is the next cell in RTL.
    val left = if (rtl) 1 else -1
    return buildList {
        if (steps.canLeft) {
            add(
                MenuAction(
                    label = resources.getString(R.string.grid_icon_move_left),
                    icon = if (rtl) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.stepGridIcon(key, left, 0) },
            )
        }
        if (steps.canRight) {
            add(
                MenuAction(
                    label = resources.getString(R.string.grid_icon_move_right),
                    icon = if (rtl) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.stepGridIcon(key, -left, 0) },
            )
        }
        if (steps.canUp) {
            add(
                MenuAction(
                    label = resources.getString(R.string.grid_icon_move_up),
                    icon = Icons.Filled.KeyboardArrowUp,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.stepGridIcon(key, 0, -1) },
            )
        }
        if (steps.canDown) {
            add(
                MenuAction(
                    label = resources.getString(R.string.grid_icon_move_down),
                    icon = Icons.Filled.KeyboardArrowDown,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.stepGridIcon(key, 0, 1) },
            )
        }
        if (canPrevious) {
            add(
                MenuAction(
                    label = resources.getString(R.string.home_move_to_previous_page),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.moveGridIconPage(key, -1) },
            )
        }
        if (canNext) {
            add(
                MenuAction(
                    label = resources.getString(R.string.home_move_to_next_page),
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    group = MenuActionGroup.REORDER,
                    subject = subject,
                    accessibilityOnly = true,
                ) { vm.moveGridIconPage(key, 1) },
            )
        }
    }
}
