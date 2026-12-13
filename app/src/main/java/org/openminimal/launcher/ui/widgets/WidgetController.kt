package org.openminimal.launcher.ui.widgets

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.RestoredWidgetPlaceholder
import org.openminimal.launcher.data.WidgetResizePlan
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LauncherHaptics
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.InternalWidgets
import org.openminimal.launcher.widget.PickerEntry
import org.openminimal.launcher.widget.SpanBounds
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetEdge
import org.openminimal.launcher.widget.WidgetEvent
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetGridSpec
import org.openminimal.launcher.widget.WidgetHomeState
import org.openminimal.launcher.widget.WidgetItem
import org.openminimal.launcher.widget.WidgetPickerModel
import org.openminimal.launcher.widget.WidgetPreviewSizing
import org.openminimal.launcher.widget.WidgetRuntime
import org.openminimal.launcher.widget.WidgetSizing
import org.openminimal.launcher.widget.WidgetSpan
import org.openminimal.launcher.widget.WidgetViewHost

enum class WidgetDragPhase {
    IDLE,

    /** Long-press triggered; widget is lifted in place waiting for drag motion or release to resize. */
    LIFTED,

    /** Finger moved past slop; widget body follows the finger across cells and pages. */
    DRAGGING,

    /** Finger lifted; widget glides smoothly to its drop target (or back to origin). */
    SETTLING,
}

/** A snapped widget rect and the icon positions it would produce. */
internal data class WidgetDropHover(
    val rect: CellRect,
    val centerWindow: Offset,
    val otherWidgets: List<CellRect>,
    val moves: Map<String, GridCell>,
)

/**
 * The single object a home screen talks to for widgets. It owns picker visibility, which widget is being
 * edited, drag-and-drop state and the resize preview, and forwards every change to the process-wide coordinator.
 *
 * Create it with [rememberWidgetController]. Read [state] for what to draw, collect [events] for
 * messages, and use [editing] / [dragging] to switch off competing gestures such as the swipe-up drawer.
 */
@Stable
class WidgetController internal constructor(
    private val activity: Activity,
    private val runtime: WidgetRuntime,
    private val uiScope: CoroutineScope,
    private val showRemovalUndo: suspend () -> Boolean,
) {
    private val coordinator = runtime.coordinator
    private val viewHost = WidgetViewHost(activity) { runtime.scope.launch { coordinator.reconcile() } }

    val state: StateFlow<WidgetHomeState> get() = coordinator.state

    /** Results to show the user (snackbar). Buffered until the first collector arrives. */
    val events get() = coordinator.events

    /** True while the picker is open. */
    var pickerVisible by mutableStateOf(false)
        private set

    /** The widget currently in resize/move mode. */
    var selectedId by mutableStateOf<Int?>(null)
        private set

    /** The restored vertical placeholder currently showing its inline remove bar, if any. */
    internal var selectedPlaceholderId by mutableStateOf<Int?>(null)
        private set

    /** The frame and displaced icons while a handle is dragged or its new span is being saved. */
    internal var resizePreview by mutableStateOf<WidgetResizePlan?>(null)
        private set
    internal var savingResize by mutableStateOf(false)
        private set
    private var resizeRequest: Pair<WidgetEdge, Int>? = null

    /** True while a widget or vertical placeholder is selected. Callers should suspend root gestures (long-press sheet, swipe-up). */
    val editing: Boolean get() = selectedId != null || selectedPlaceholderId != null

    /**
     * Read on lift and commit, since a pending gesture can outlive a settings change.
     * Taps and the provider's settings do not need the layout to be unlocked.
     */
    var layoutLocked by mutableStateOf(false)
    var onLayoutBlocked: (() -> Unit)? = null

    internal fun lockRefuses(): Boolean {
        if (!layoutLocked) return false
        haptics.perform(LauncherHaptic.INVALID_DROP)
        onLayoutBlocked?.invoke()
        return true
    }

    // region body drag

    var dragPhase by mutableStateOf(WidgetDragPhase.IDLE)
        private set
    var draggedWidgetId by mutableStateOf<Int?>(null)
        private set
    var draggedOriginalRect by mutableStateOf<CellRect?>(null)
        private set

    /** Cells the held widget takes: its own span, or the default span of one dragged out of the picker. */
    internal var draggedSpan by mutableStateOf<WidgetSpan?>(null)
        private set

    /** The picker entry being dragged onto the grid; null while dragging a placed widget or placeholder. */
    internal var pickerDragEntry by mutableStateOf<PickerEntry?>(null)
        private set

    /** The restored widget placeholder currently being dragged; null for placed widgets and picker drags. */
    internal var draggedPlaceholder by mutableStateOf<RestoredWidgetPlaceholder?>(null)
        private set
    var draggedLabel by mutableStateOf<String?>(null)
        private set
    var draggedWidthDp by mutableFloatStateOf(0f)
        private set
    var draggedHeightDp by mutableFloatStateOf(0f)
        private set
    var draggedSnapshot by mutableStateOf<Bitmap?>(null)
        private set
    var dragPointer by mutableStateOf(Offset.Zero)
        private set
    var dragGrab by mutableStateOf(Offset.Zero)
        private set
    var dragOriginCenter by mutableStateOf(Offset.Zero)
        private set
    internal var dragPagesPivot by mutableStateOf(Offset.Zero)
    internal var dragPagesScale by mutableFloatStateOf(1f)
    var dragSettleCenter by mutableStateOf<Offset?>(null)
        private set
    var dragSettlingTargetPage by mutableStateOf<Int?>(null)
        private set
    internal var findDropHover: () -> WidgetDropHover? = { null }
    internal var overRemoveTarget: () -> Boolean = { false }
    internal var persistIconCells: suspend (Map<String, GridCell>) -> Boolean = { false }
    internal var dismissPlaceholder: (RestoredWidgetPlaceholder) -> Unit = {}
    internal var haptics: LauncherHaptics = LauncherHaptics.NoOp

    internal val dragDropHover: WidgetDropHover? get() = if (activelyDragging) findDropHover() else null
    internal var settlingDrop by mutableStateOf<WidgetDropHover?>(null)
        private set

    /** True while a widget is lifted, being dragged, or settling. */
    val dragging: Boolean get() = dragPhase != WidgetDragPhase.IDLE

    /** True only while the finger is actively dragging a widget body across the grid. */
    val activelyDragging: Boolean get() = dragPhase == WidgetDragPhase.DRAGGING

    /** True while a widget from the picker is held: the picker stays composed, hidden, because its window owns the gesture. */
    val pickerDragging: Boolean get() = pickerDragEntry != null && dragPhase != WidgetDragPhase.IDLE

    /** True for the widget currently held as a floating ghost. */
    fun isHolding(appWidgetId: Int): Boolean = dragPhase != WidgetDragPhase.IDLE && draggedWidgetId == appWidgetId

    /** True for the restored widget placeholder currently held as a floating ghost. */
    internal fun isHoldingPlaceholder(placeholderId: Int): Boolean =
        dragPhase != WidgetDragPhase.IDLE && draggedPlaceholder?.id == placeholderId

    // endregion

    // region home swipe forwarding

    /** Vertical home swipes intercepted over non-scrollable widgets are forwarded here. */
    internal var onSwipeUp by mutableStateOf<(() -> Unit)?>(null)
    internal var onSwipeDown by mutableStateOf<(() -> Unit)?>(null)
    internal var swipesAllowed: () -> Boolean = { true }
    internal var onConfigureAtAGlance: (() -> Unit)? = null
    internal var onConfigureFocus: (() -> Unit)? = null

    // endregion

    /** Latest grid the canvas drew with. The picker adds widgets against it. */
    internal var grid by mutableStateOf<WidgetGridSpec?>(null)

    /** The home page the user is looking at: the picker adds a widget here first. */
    internal var currentPage = 0

    /** One-cell rects of the icons (plus active placeholders) on every page, so a new widget never lands on them. */
    internal var iconRects: List<CellRect> = emptyList()
    internal var classicIconCells: Map<String, GridCell> = emptyMap()
    internal var placeholderRects: List<CellRect> = emptyList()

    /** Whether a widget on [page] may move one page in the direction of the sign of the second argument. */
    internal var pageMoveAllowed: (page: Int, delta: Int) -> Boolean = { _, _ -> false }

    /** True when the widget with [appWidgetId] can go one page back ([delta] -1) or forward (1). */
    fun canMovePage(appWidgetId: Int, delta: Int): Boolean {
        val page = item(appWidgetId)?.placement?.rect?.page ?: return false
        return pageMoveAllowed(page, delta)
    }

    /** Moves a widget to the adjacent page at its first free spot. Reports no room when that page is full. */
    fun movePage(appWidgetId: Int, delta: Int) {
        if (lockRefuses()) return
        val spec = grid ?: return
        val rect = item(appWidgetId)?.placement?.rect ?: return
        if (!pageMoveAllowed(rect.page, delta)) return
        clearSelection()
        val icons = iconRects
        runtime.scope.launch { coordinator.moveToPage(appWidgetId, rect.page + delta, spec, icons) }
    }

    /** When set, the picker shows only this package's widgets (the app popup's Widgets action). */
    var pickerPackage by mutableStateOf<String?>(null)
        private set

    fun showPicker(packageName: String? = null) {
        clearSelection()
        pickerPackage = packageName
        pickerVisible = true
    }

    fun hidePicker() {
        pickerVisible = false
        pickerPackage = null
    }

    fun select(appWidgetId: Int) {
        if (lockRefuses()) return
        cancelResize()
        pickerVisible = false
        selectedPlaceholderId = null
        selectedId = appWidgetId
    }

    internal fun selectPlaceholder(placeholderId: Int) {
        if (lockRefuses()) return
        cancelResize()
        pickerVisible = false
        selectedId = null
        selectedPlaceholderId = placeholderId
    }

    fun clearSelection() {
        selectedId = null
        selectedPlaceholderId = null
        cancelResize()
    }

    /** Adds the provider at its default size on the first free cell. System bind and configure screens follow as needed. */
    fun add(entry: PickerEntry) {
        if (lockRefuses()) {
            hidePicker()
            return
        }
        val spec = grid ?: return
        pickerVisible = false
        val page = currentPage
        val icons = iconRects
        val kind = entry.internal
        runtime.scope.launch {
            if (kind != null) coordinator.addInternal(kind, spec, page, icons, WidgetGrid.MAX_PAGES)
            else coordinator.add(entry.provider, spec, page, icons, WidgetGrid.MAX_PAGES)
        }
    }

    fun remove(appWidgetId: Int) {
        if (lockRefuses()) return
        if (selectedId == appWidgetId) clearSelection()
        if (draggedWidgetId == appWidgetId) clearDrag()
        uiScope.launch {
            coordinator.removeWithUndo(appWidgetId, showRemovalUndo) { rect, occupied ->
                val spec = grid ?: return@removeWithUndo null
                val blocked = occupied + iconRects
                if (WidgetGrid.canPlace(rect, spec.columns, blocked, spec.rows)) rect
                else WidgetGrid.firstFitFrom(
                    spec.columns, spec.rows, rect.spanX, rect.spanY, blocked, 0, VerticalWidgets.PAGE,
                )
            }
        }
    }

    fun reconfigure(appWidgetId: Int) {
        clearSelection()
        when (InternalWidget.fromId(appWidgetId)) {
            InternalWidget.AT_A_GLANCE -> {
                onConfigureAtAGlance?.invoke()
                return
            }
            InternalWidget.SCREEN_TIME -> {
                onConfigureFocus?.invoke()
                return
            }
            else -> Unit
        }
        runtime.scope.launch { coordinator.reconfigure(appWidgetId) }
    }

    // region body drag lifecycle

    internal fun liftWidget(appWidgetId: Int, fingerWindow: Offset, centerWindow: Offset, snapshot: Bitmap?) {
        if (lockRefuses()) return
        if (dragPhase != WidgetDragPhase.IDLE || savingResize) return
        val spec = grid ?: return
        val target = item(appWidgetId) ?: return
        clearSelection()
        pickerVisible = false
        val rect = target.placement.rect
        draggedWidgetId = appWidgetId
        pickerDragEntry = null
        draggedPlaceholder = null
        draggedOriginalRect = rect
        draggedSpan = WidgetSpan(rect.spanX, rect.spanY)
        draggedLabel = target.label ?: target.internal?.let { activity.getString(org.openminimal.launcher.data.NativeWidgetData.labelRes(it)) }
        draggedWidthDp = spec.widthDp(rect.spanX)
        draggedHeightDp = spec.heightDp(rect.spanY)
        draggedSnapshot = snapshot
        dragPointer = fingerWindow
        dragGrab = fingerWindow - centerWindow
        dragOriginCenter = centerWindow
        dragSettleCenter = null
        dragPhase = WidgetDragPhase.LIFTED
    }

    internal fun startDraggingWidget(appWidgetId: Int, fingerWindow: Offset) {
        if (dragPhase != WidgetDragPhase.LIFTED || draggedWidgetId != appWidgetId) return
        dragPointer = fingerWindow
        dragPhase = WidgetDragPhase.DRAGGING
    }

    internal fun moveDraggedWidget(appWidgetId: Int, fingerWindow: Offset) {
        if (dragPhase != WidgetDragPhase.DRAGGING || draggedWidgetId != appWidgetId) return
        dragPointer = fingerWindow
    }

    internal fun releaseWithoutMoving(appWidgetId: Int) {
        if (draggedWidgetId != appWidgetId) return
        clearDrag()
        select(appWidgetId)
    }

    internal fun dropDraggedWidget(appWidgetId: Int) {
        if (dragPhase != WidgetDragPhase.DRAGGING || draggedWidgetId != appWidgetId) return
        if (lockRefuses()) {
            clearDrag()
            return
        }
        if (overRemoveTarget()) {
            haptics.perform(LauncherHaptic.DROP_CONFIRM)
            remove(appWidgetId)
            return
        }
        val hover = dragDropHover
        val spec = grid
        val original = draggedOriginalRect
        if (hover == null || spec == null || original == null) {
            haptics.perform(LauncherHaptic.INVALID_DROP)
            settleAtOrigin()
            return
        }
        dragPhase = WidgetDragPhase.SETTLING
        dragSettlingTargetPage = hover.rect.page
        if (hover.rect == original) {
            haptics.perform(LauncherHaptic.DROP_CONFIRM)
            dragSettleCenter = hover.centerWindow
            return
        }

        settlingDrop = hover
        val persist = persistIconCells
        val iconCells = classicIconCells + hover.moves
        runtime.scope.launch {
            var moved = false
            try {
                moved = coordinator.placeWithIconReflow(appWidgetId, original, hover.rect, spec, hover.otherWidgets) {
                    persist(iconCells)
                }
            } finally {
                if (settlingDrop === hover) {
                    if (moved) {
                        haptics.perform(LauncherHaptic.DROP_CONFIRM)
                        dragSettleCenter = hover.centerWindow
                    } else {
                        haptics.perform(LauncherHaptic.INVALID_DROP)
                        settleAtOrigin()
                    }
                }
            }
        }
    }

    /**
     * Lifts [entry] out of the picker into a drag on the Classic grid, as Launcher3's `PendingItemDragHelper`
     * starts a drag from a `WidgetCell`. The ghost has the widget's real size at its default span; the finger
     * keeps its place on it relative to the preview, which was drawn at [previewScale]. Positions are in this
     * activity's window. Returns false when a drag cannot start (one is running or the grid is unknown).
     */
    internal fun startPickerDrag(
        entry: PickerEntry,
        fingerWindow: Offset,
        previewCenterWindow: Offset,
        previewScale: Float,
        snapshot: Bitmap?,
    ): Boolean {
        if (lockRefuses()) {
            hidePicker()
            return false
        }
        if (dragPhase != WidgetDragPhase.IDLE || savingResize || !pickerVisible) return false
        val spec = grid ?: return false
        clearSelection()
        val span = WidgetPickerModel.spanOf(entry, spec, Build.VERSION.SDK_INT)
        val density = activity.resources.displayMetrics.density
        draggedWidgetId = null
        draggedPlaceholder = null
        draggedOriginalRect = null
        pickerDragEntry = entry
        draggedSpan = span
        draggedLabel = entry.label
        draggedWidthDp = spec.widthDp(span.spanX)
        draggedHeightDp = spec.heightDp(span.spanY)
        draggedSnapshot = snapshot
        val fromCentre = fingerWindow - previewCenterWindow
        val (grabX, grabY) = WidgetPreviewSizing.grabOffset(
            fromCentre.x, fromCentre.y, previewScale, draggedWidthDp * density, draggedHeightDp * density,
        )
        val grab = Offset(grabX, grabY)
        dragPointer = fingerWindow
        dragGrab = grab
        dragOriginCenter = fingerWindow - grab
        dragSettleCenter = null
        dragPhase = WidgetDragPhase.DRAGGING
        return true
    }

    internal fun movePickerDrag(fingerWindow: Offset) {
        if (dragPhase == WidgetDragPhase.DRAGGING && pickerDragEntry != null) dragPointer = fingerWindow
    }

    /**
     * Ends a picker drag where the finger is. Over Remove, off the grid or on a spot with no room it is
     * dropped without a trace (no id was allocated yet). Otherwise the icons make room, the widget id is
     * allocated, bound (through the system screen when needed) and configured, and the widget lands on the
     * drop cells; a cancelled bind or configure frees the id again (see [WidgetCoordinator.addAt]).
     */
    internal fun dropPickerDrag() {
        val entry = pickerDragEntry ?: return
        if (dragPhase != WidgetDragPhase.DRAGGING) return
        if (lockRefuses()) {
            clearDrag()
            return
        }
        val overRemove = overRemoveTarget()
        val hover = if (overRemove) null else dragDropHover
        val spec = grid
        hidePicker()
        if (hover == null || spec == null) {
            haptics.perform(if (overRemove) LauncherHaptic.DROP_CONFIRM else LauncherHaptic.INVALID_DROP)
            clearDrag()
            return
        }
        dragPhase = WidgetDragPhase.SETTLING
        dragSettlingTargetPage = hover.rect.page
        settlingDrop = hover
        val persist = persistIconCells
        val iconCells = classicIconCells + hover.moves
        val kind = entry.internal
        runtime.scope.launch {
            var started = false
            try {
                started = if (kind != null) {
                    coordinator.addInternalAt(kind, hover.rect, spec, hover.otherWidgets) { persist(iconCells) }
                } else {
                    coordinator.addAt(entry.provider, hover.rect, spec, hover.otherWidgets) { persist(iconCells) }
                }
            } finally {
                if (settlingDrop === hover) {
                    if (started) {
                        haptics.perform(LauncherHaptic.DROP_CONFIRM)
                        dragSettleCenter = hover.centerWindow
                    } else {
                        haptics.perform(LauncherHaptic.INVALID_DROP)
                        clearDrag()
                    }
                }
            }
        }
    }

    /** The picker's gesture ended without a drop (it was cancelled, or the picker went away). */
    internal fun cancelPickerDrag() {
        if (pickerDragEntry == null || dragPhase != WidgetDragPhase.DRAGGING) return
        clearDrag()
        hidePicker()
    }

    /** Lifts a restored widget placeholder into the shared widget drag lifecycle. */
    internal fun liftPlaceholder(
        placeholder: RestoredWidgetPlaceholder,
        label: String,
        fingerWindow: Offset,
        centerWindow: Offset,
    ) {
        if (lockRefuses()) return
        if (dragPhase != WidgetDragPhase.IDLE || savingResize) return
        val spec = grid ?: return
        clearSelection()
        pickerVisible = false
        val rect = placeholder.rect
        draggedWidgetId = null
        pickerDragEntry = null
        draggedPlaceholder = placeholder
        draggedOriginalRect = rect
        draggedSpan = WidgetSpan(rect.spanX, rect.spanY)
        draggedLabel = label
        draggedWidthDp = spec.widthDp(rect.spanX)
        draggedHeightDp = spec.heightDp(rect.spanY)
        draggedSnapshot = null
        dragPointer = fingerWindow
        dragGrab = fingerWindow - centerWindow
        dragOriginCenter = centerWindow
        dragSettleCenter = null
        dragPhase = WidgetDragPhase.LIFTED
    }

    internal fun startDraggingPlaceholder(placeholderId: Int, fingerWindow: Offset) {
        if (dragPhase != WidgetDragPhase.LIFTED || draggedPlaceholder?.id != placeholderId) return
        dragPointer = fingerWindow
        dragPhase = WidgetDragPhase.DRAGGING
    }

    internal fun moveDraggedPlaceholder(placeholderId: Int, fingerWindow: Offset) {
        if (dragPhase != WidgetDragPhase.DRAGGING || draggedPlaceholder?.id != placeholderId) return
        dragPointer = fingerWindow
    }

    /** Releasing a lifted placeholder without moving cancels the lift (placeholders are not resizable). */
    internal fun releasePlaceholderWithoutMoving(placeholderId: Int) {
        if (draggedPlaceholder?.id != placeholderId) return
        clearDrag()
    }

    internal fun dropDraggedPlaceholder(placeholderId: Int) {
        val placeholder = draggedPlaceholder ?: return
        if (dragPhase != WidgetDragPhase.DRAGGING || placeholder.id != placeholderId) return
        if (lockRefuses()) {
            clearDrag()
            return
        }
        if (overRemoveTarget()) {
            haptics.perform(LauncherHaptic.DROP_CONFIRM)
            clearDrag()
            dismissPlaceholder(placeholder)
            return
        }
        val hover = dragDropHover
        val spec = grid
        val original = draggedOriginalRect
        if (hover == null || spec == null || original == null) {
            haptics.perform(LauncherHaptic.INVALID_DROP)
            settleAtOrigin()
            return
        }
        dragPhase = WidgetDragPhase.SETTLING
        dragSettlingTargetPage = hover.rect.page
        if (hover.rect == original) {
            haptics.perform(LauncherHaptic.DROP_CONFIRM)
            dragSettleCenter = hover.centerWindow
            return
        }
        settlingDrop = hover
        val persist = persistIconCells
        val iconCells = classicIconCells + hover.moves
        runtime.scope.launch {
            var moved = false
            try {
                moved = if (hover.moves.isEmpty()) {
                    coordinator.moveRestoredWidget(placeholder.id, hover.rect)
                } else {
                    coordinator.moveRestoredWidgetWithIconReflow(placeholder.id, hover.rect) {
                        persist(iconCells)
                    }
                }
            } finally {
                if (settlingDrop === hover) {
                    if (moved) {
                        haptics.perform(LauncherHaptic.DROP_CONFIRM)
                        dragSettleCenter = hover.centerWindow
                    } else {
                        haptics.perform(LauncherHaptic.INVALID_DROP)
                        settleAtOrigin()
                    }
                }
            }
        }
    }

    internal fun canMovePlaceholderPage(placeholder: RestoredWidgetPlaceholder, delta: Int): Boolean =
        pageMoveAllowed(placeholder.rect.page, delta)

    internal fun movePlaceholderStep(placeholder: RestoredWidgetPlaceholder, dx: Int, dy: Int) {
        if (lockRefuses()) return
        val spec = grid ?: return
        val rect = placeholder.rect
        val moved = rect.copy(x = rect.x + dx, y = rect.y + dy)
        if (moved == rect || dragging || savingResize) return
        val obstacles = allClassicObstacles(spec, excludePlaceholderRect = rect)
        val layout = classicIconCells
        val reflow = ClassicPlacement.makeRoomForWidget(layout, rect, moved, spec.columns, spec.rows, obstacles) ?: return
        val persist = persistIconCells
        runtime.scope.launch {
            if (reflow.isEmpty()) {
                coordinator.moveRestoredWidget(placeholder.id, moved)
            } else {
                coordinator.moveRestoredWidgetWithIconReflow(placeholder.id, moved) { persist(layout + reflow) }
            }
        }
    }

    internal fun movePlaceholderPage(placeholder: RestoredWidgetPlaceholder, delta: Int) {
        if (lockRefuses()) return
        val spec = grid ?: return
        val rect = placeholder.rect
        if (!pageMoveAllowed(rect.page, delta) || dragging || savingResize) return
        val targetPage = rect.page + delta
        val obstacles = allClassicObstacles(spec, excludePlaceholderRect = rect) +
            classicIconCells.values.map { CellRect(it.x, it.y, 1, 1, it.page) }
        val spot = WidgetGrid.firstFit(spec.columns, rect.spanX, rect.spanY, obstacles, rows = spec.rows, page = targetPage)
            ?: return
        runtime.scope.launch { coordinator.moveRestoredWidget(placeholder.id, spot) }
    }

    private fun allClassicObstacles(spec: WidgetGridSpec, excludePlaceholderRect: CellRect): List<CellRect> {
        val real = state.value.items.map { it.placement.rect }.filter { WidgetGrid.inBounds(it, spec.columns, spec.rows) }
        var removedOne = false
        val otherPlaceholders = placeholderRects.filter {
            if (!removedOne && it == excludePlaceholderRect) {
                removedOne = true
                false
            } else {
                true
            }
        }
        return real + otherPlaceholders
    }

    /** Turns a position on the screen into this activity's window, which the drag works in. */
    internal fun screenToWindow(screen: Offset): Offset {
        val origin = IntArray(2)
        activity.window.decorView.getLocationOnScreen(origin)
        return screen - Offset(origin[0].toFloat(), origin[1].toFloat())
    }

    private fun settleAtOrigin() {
        settlingDrop = null
        if (draggedOriginalRect?.page == currentPage) {
            dragSettleCenter = dragOriginCenter
            dragSettlingTargetPage = null
            dragPhase = WidgetDragPhase.SETTLING
        } else {
            clearDrag()
        }
    }

    fun cancelDrag() {
        if (dragPhase == WidgetDragPhase.IDLE) return
        if (pickerDragEntry != null) {
            // A widget from the picker has no origin on the grid to fly back to.
            if (dragPhase == WidgetDragPhase.DRAGGING) cancelPickerDrag()
            return
        }
        if (dragPhase == WidgetDragPhase.DRAGGING) settleAtOrigin() else clearDrag()
    }

    internal fun settledDrag() {
        clearDrag()
    }

    internal fun clearDrag() {
        dragPhase = WidgetDragPhase.IDLE
        draggedWidgetId = null
        draggedOriginalRect = null
        draggedSpan = null
        pickerDragEntry = null
        draggedPlaceholder = null
        draggedLabel = null
        draggedWidthDp = 0f
        draggedHeightDp = 0f
        draggedSnapshot = null
        dragPointer = Offset.Zero
        dragGrab = Offset.Zero
        dragOriginCenter = Offset.Zero
        dragSettleCenter = null
        dragSettlingTargetPage = null
        settlingDrop = null
    }

    // endregion

    // region geometry

    internal fun boundsOf(item: WidgetItem, spec: WidgetGridSpec): SpanBounds {
        val rect = item.placement.rect
        item.internal?.let { kind ->
            val b = InternalWidgets.bounds(kind, spec)
            return SpanBounds(minOf(b.minX, rect.spanX), minOf(b.minY, rect.spanY), maxOf(b.maxX, rect.spanX), maxOf(b.maxY, rect.spanY))
        }
        val sizing = item.sizing ?: return SpanBounds.fixed(rect.spanX, rect.spanY)
        return WidgetSizing.boundsFor(rect, sizing, spec, Build.VERSION.SDK_INT)
    }

    private fun item(appWidgetId: Int): WidgetItem? = state.value.items.firstOrNull { it.placement.appWidgetId == appWidgetId }

    private fun othersOf(appWidgetId: Int, spec: WidgetGridSpec): List<CellRect> =
        state.value.items.filter { it.placement.appWidgetId != appWidgetId }
            .map { it.placement.rect }.filter { WidgetGrid.inBounds(it, spec.columns, spec.rows) }

    private fun resizePlan(item: WidgetItem, spec: WidgetGridSpec, edge: WidgetEdge, delta: Int): WidgetResizePlan =
        ClassicPlacement.resizeWidget(
            classicIconCells, item.placement.rect, edge, delta, boundsOf(item, spec), spec,
            othersOf(item.placement.appWidgetId, spec) + placeholderRects,
        )

    /** True when a handle crosses into a different legal span. */
    internal fun updateResize(appWidgetId: Int, edge: WidgetEdge, delta: Int): Boolean {
        if (lockRefuses()) return false
        if (selectedId != appWidgetId || savingResize || resizeRequest == (edge to delta)) return false
        val spec = grid ?: return false
        val item = item(appWidgetId) ?: return false
        val before = resizePreview?.rect ?: item.placement.rect
        resizeRequest = edge to delta
        val plan = resizePlan(item, spec, edge, delta)
        resizePreview = plan
        return before != plan.rect
    }

    internal fun finishResize(appWidgetId: Int) {
        val (edge, delta) = resizeRequest ?: return
        cancelResize()
        if (selectedId != appWidgetId || savingResize || lockRefuses()) return
        val spec = grid ?: return
        val item = item(appWidgetId) ?: return
        commitResize(item, spec, resizePlan(item, spec, edge, delta))
    }

    internal fun cancelResize() {
        resizeRequest = null
        if (!savingResize) resizePreview = null
    }

    private fun commitResize(item: WidgetItem, spec: WidgetGridSpec, plan: WidgetResizePlan) {
        val (id, _, from) = item.placement
        if (plan.rect == from) return
        val persist = persistIconCells
        val iconCells = classicIconCells + plan.moves
        val others = othersOf(id, spec)
        resizePreview = plan
        savingResize = true
        runtime.scope.launch {
            try {
                coordinator.placeWithIconReflow(id, from, plan.rect, spec, others) { persist(iconCells) }
            } finally {
                savingResize = false
                cancelResize()
            }
        }
    }

    /**
     * One-cell resize without dragging, for accessibility actions. Growing tries the right
     * (or bottom) edge first and falls back to the left (or top) edge when the right is blocked.
     */
    fun resizeStep(appWidgetId: Int, horizontal: Boolean, grow: Boolean) {
        if (lockRefuses()) return
        if (savingResize || dragging || resizeRequest != null) return
        val spec = grid ?: return
        val item = item(appWidgetId) ?: return
        if (selectedId != null && selectedId != appWidgetId) clearSelection()
        val rect = item.placement.rect
        val primary = if (horizontal) WidgetEdge.RIGHT else WidgetEdge.BOTTOM
        val fallback = if (horizontal) WidgetEdge.LEFT else WidgetEdge.TOP
        val delta = if (grow) 1 else -1
        val result = resizePlan(item, spec, primary, delta)
        commitResize(item, spec, if (result.rect == rect) resizePlan(item, spec, fallback, delta) else result)
    }

    /** One-cell move using the same icon reflow as a drag. */
    fun moveStep(appWidgetId: Int, dx: Int, dy: Int) {
        if (lockRefuses()) return
        val spec = grid ?: return
        val rect = item(appWidgetId)?.placement?.rect ?: return
        val moved = rect.copy(x = rect.x + dx, y = rect.y + dy)
        if (moved == rect || dragging || savingResize) return
        val others = othersOf(appWidgetId, spec)
        val layout = classicIconCells
        val reflow = ClassicPlacement.makeRoomForWidget(layout, rect, moved, spec.columns, spec.rows, others + placeholderRects) ?: return
        val persist = persistIconCells
        runtime.scope.launch {
            coordinator.placeWithIconReflow(appWidgetId, rect, moved, spec, others) { persist(layout + reflow) }
        }
    }

    // endregion

    /** Re-fits stored widgets to a changed grid (for example a new column count). */
    internal fun fit(spec: WidgetGridSpec) {
        runtime.scope.launch { coordinator.fitToGrid(spec) }
    }

    internal fun runtimeForPicker(): WidgetRuntime = runtime

    internal fun createView(context: Context, appWidgetId: Int): AppWidgetHostView? = viewHost.create(context, appWidgetId)

    internal fun onStart() = viewHost.listen()

    internal fun onStop() {
        viewHost.stop()
        clearDrag()
        clearSelection()
    }

    internal fun onResume() {
        runtime.attach(activity)
        runtime.scope.launch { coordinator.reconcile() }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Creates the widget controller for the current activity and ties the widget host to its lifecycle:
 * the host listens between `onStart` and `onStop`, and every resume reconciles stored widgets with the system.
 */
@Composable
fun rememberWidgetController(showRemovalUndo: suspend () -> Boolean): WidgetController {
    val context = LocalContext.current
    val activity = remember(context) { requireNotNull(context.findActivity()) { "Widgets need an Activity context" } }
    val runtime = remember(activity) { WidgetRuntime.get(activity) }
    val uiScope = rememberCoroutineScope()
    val currentShowRemovalUndo by rememberUpdatedState(showRemovalUndo)
    val haptics = LocalLauncherHaptics.current
    val controller = remember(activity) { WidgetController(activity, runtime, uiScope) { currentShowRemovalUndo() } }
    SideEffect { controller.haptics = haptics }
    LifecycleStartEffect(controller) {
        controller.onStart()
        onStopOrDispose { controller.onStop() }
    }
    LifecycleResumeEffect(controller) {
        controller.onResume()
        onPauseOrDispose { }
    }
    return controller
}

/** Delivers one-shot widget results, typically to a snackbar. */
@Composable
fun WidgetEventsEffect(controller: WidgetController, onEvent: (WidgetEvent) -> Unit) {
    val current by rememberUpdatedState(onEvent)
    LaunchedEffect(controller) { controller.events.collect { current(it) } }
}
