package org.openminimal.launcher.widget

import java.io.IOException
import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.WidgetBackupMetadata
import org.openminimal.launcher.data.WidgetPlacementAction
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class InternalWidgetRestore(
    val previousRects: Map<InternalWidget, CellRect?> = emptyMap(),
    val missedPositions: Set<InternalWidget> = emptySet(),
)

internal data class BackupWidgetRestore(
    val previousRects: Map<InternalWidget, CellRect?> = emptyMap(),
    val missedPositions: Set<InternalWidget> = emptySet(),
    val restoredSetup: RestoredWidgetSetup = RestoredWidgetSetup(),
    val previousRestoredSetup: RestoredWidgetSetup = RestoredWidgetSetup(),
)

/**
 * The widget protocol: add (allocate, bind, configure, place), reconfigure, remove, resize, and the
 * cleanup that keeps this launcher's host free of leaked ids.
 *
 * Rules the protocol enforces:
 * - A flow is written to [WidgetStore] before any system UI starts, and only ids a flow allocated
 *   ([PendingWidget.ownsId]) are ever deleted when it is cancelled.
 * - An id is moved into the store's `doomed` set in the same write that drops its placement or
 *   pending record, and only deleted from the host afterwards. A crash between the two steps is
 *   finished by [reconcile].
 * - Only ids this launcher's host holds are ever inspected or deleted. Other apps' hosts and
 *   `deleteAllHosts` are never involved.
 *
 * All entry points serialize on one mutex in call order, so an activity result delivered right
 * before `onResume` is always processed before the reconcile that follows it.
 */
class WidgetCoordinator(
    private val store: WidgetStore,
    private val platform: WidgetPlatform,
) {
    private val lock = Mutex()
    private val _state = MutableStateFlow(WidgetHomeState())
    private val eventChannel = Channel<WidgetEvent>(Channel.BUFFERED)

    /** True while system UI launched by this process may still deliver a result. Guarded by [lock]. */
    private var awaitingSystemUi = false

    // Keep host bindings and their current page through Undo. The persisted doomed entry cleans up after process death.
    private val undoableRemovals = mutableMapOf<Int, CellRect>()

    private val _verticalState = MutableStateFlow(WidgetHomeState())

    /** Classic grid widgets only. Widgets of the vertical home's widget area are in [verticalState]. */
    val state: StateFlow<WidgetHomeState> = _state.asStateFlow()

    /** Widgets of the vertical home's widget area, top to bottom. See [VerticalWidgets]. */
    val verticalState: StateFlow<WidgetHomeState> = _verticalState.asStateFlow()

    /** Buffered until collected, so a result handled before the UI exists is not lost. */
    val events: Flow<WidgetEvent> = eventChannel.receiveAsFlow()

    // region add

    /**
     * Adds [provider] on the first free spot of [page], or of a later page when it is full (at most
     * [maxPages] pages in total). [occupiedExtra] are cells the widget layer cannot see but must stay
     * clear, such as the icons already on those pages.
     */
    suspend fun add(
        provider: String,
        grid: WidgetGridSpec,
        page: Int = 0,
        occupiedExtra: Collection<CellRect> = emptyList(),
        maxPages: Int = 1,
    ) = locked {
        settleStale()
        val snapshot = store.read()
        if (snapshot.pending != null) return@locked emit(WidgetEvent.BUSY)
        val info = platform.provider(provider) ?: return@locked emit(WidgetEvent.PROVIDER_MISSING)

        val vertical = page == VerticalWidgets.PAGE
        val defaultSpan = WidgetSizing.defaultSpan(info.sizing, grid, platform.sdkInt)
        val span = if (vertical) {
            val minRows = WidgetSizing.cellsCovering(info.sizing.minHeightDp, VerticalWidgets.UNIT_DP, 0f)
            defaultSpan.copy(spanX = 1, spanY = VerticalWidgets.clampHomeSpan(maxOf(defaultSpan.spanY, minRows), info.sizing))
        } else {
            defaultSpan
        }
        // The last page is reserved for the vertical home, so a full Classic grid can never spill onto it.
        val lastPage = if (vertical) WidgetGrid.MAX_PAGES else maxPages.coerceAtMost(VerticalWidgets.PAGE)
        val target = WidgetGrid.firstFitFrom(
            grid.columns, grid.rows, span.spanX, span.spanY,
            snapshot.placements.map { it.rect } + occupiedExtra, page, lastPage,
        ) ?: return@locked emit(WidgetEvent.NO_ROOM)

        startAdd(provider, target, grid)
    }

    /**
     * Brings back a third-party widget a backup recorded at [saved]. Android never lets another host's id be
     * rebound silently, so this is the ordinary add: a fresh id, the system bind-consent screen when needed,
     * then the widget's own configure screen. It goes to the saved cells when they are free (and on a page that
     * exists), else to the first free spot, like [add]. [occupiedExtra] are the icon cells the widget layer cannot see.
     */
    internal suspend fun addRestored(
        provider: String,
        saved: CellRect,
        grid: WidgetGridSpec,
        occupiedExtra: Collection<CellRect> = emptyList(),
        maxPages: Int = 1,
        restoreEntryId: Int? = null,
    ) = locked {
        settleStale()
        val snapshot = store.read()
        if (snapshot.pending != null) return@locked emit(WidgetEvent.BUSY)
        if (restoreEntryId != null) {
            val widget = snapshot.restoredSetup.actionForSetup(restoreEntryId)?.widget
            if (widget == null || widget.provider != provider || widget.rect != saved) return@locked
        }
        val info = platform.provider(provider) ?: return@locked emit(WidgetEvent.PROVIDER_MISSING)

        val vertical = VerticalWidgets.isVertical(saved)
        val span = if (vertical) {
            WidgetSpan(1, VerticalWidgets.clampHomeSpan(saved.spanY, info.sizing))
        } else {
            // The provider on this device may allow other sizes than the one the backup came from.
            val bounds = WidgetSizing.bounds(info.sizing, grid, platform.sdkInt)
            WidgetSpan(saved.spanX.coerceIn(bounds.minX, bounds.maxX), saved.spanY.coerceIn(bounds.minY, bounds.maxY))
        }
        val lastPage = if (vertical) WidgetGrid.MAX_PAGES else maxPages.coerceAtMost(VerticalWidgets.PAGE)
        val target = WidgetGrid.restoredTarget(
            saved, span, grid.columns, grid.rows, snapshot.placements.map { it.rect } + occupiedExtra,
            maxPages = lastPage,
        )?.takeIf { vertical == VerticalWidgets.isVertical(it) } ?: return@locked emit(WidgetEvent.NO_ROOM)

        startAdd(provider, target, grid, restoreEntryId)
    }

    /**
     * Adds [provider] at exactly [target], for a widget dragged out of the picker (Launcher3's
     * `Workspace.onDropExternal` with a `PendingAddWidgetInfo`). [expectedOtherWidgets] are the Classic widget
     * rects the drop and its icon reflow were computed against; when they changed meanwhile the drop is
     * refused. [persistIcons] moves the icons out of the target first, as Launcher3 commits its reorder on
     * drop: the icons stay where they went even when the bind or configure screen is cancelled, and only
     * the widget id is freed. Returns true once the icons are saved and the bind/configure flow started.
     */
    internal suspend fun addAt(
        provider: String,
        target: CellRect,
        grid: WidgetGridSpec,
        expectedOtherWidgets: List<CellRect>,
        persistIcons: suspend () -> Boolean,
    ): Boolean {
        var started = false
        locked {
            settleStale()
            val snapshot = store.read()
            if (snapshot.pending != null) return@locked emit(WidgetEvent.BUSY)
            platform.provider(provider) ?: return@locked emit(WidgetEvent.PROVIDER_MISSING)
            if (!exactTargetFree(snapshot, target, grid, expectedOtherWidgets)) return@locked emit(WidgetEvent.NO_ROOM)
            if (!persistIconsOrReport(persistIcons)) return@locked
            started = true
            startAdd(provider, target, grid)
        }
        return started
    }

    /** [addAt] for a launcher-drawn widget: no id, no system screen, placed at once. */
    internal suspend fun addInternalAt(
        kind: InternalWidget,
        target: CellRect,
        grid: WidgetGridSpec,
        expectedOtherWidgets: List<CellRect>,
        persistIcons: suspend () -> Boolean,
    ): Boolean {
        var placed = false
        locked {
            val snapshot = store.read()
            if (snapshot.placement(kind.id) != null) return@locked emit(WidgetEvent.ALREADY_PLACED)
            if (!exactTargetFree(snapshot, target, grid, expectedOtherWidgets)) return@locked emit(WidgetEvent.NO_ROOM)
            if (!persistIconsOrReport(persistIcons)) return@locked
            store.update { it.copy(placements = it.placements + WidgetPlacement(kind.id, kind.provider, target)) }
            placed = true
            emit(WidgetEvent.ADDED)
        }
        return placed
    }

    /** True when [target] is a Classic rect that still fits beside the same widgets the drop was computed against. */
    private fun exactTargetFree(
        snapshot: WidgetStoreSnapshot,
        target: CellRect,
        grid: WidgetGridSpec,
        expectedOtherWidgets: List<CellRect>,
    ): Boolean {
        if (VerticalWidgets.isVertical(target)) return false
        val others = snapshot.placements
            .filterNot(VerticalWidgets::isVertical)
            .map { it.rect }
            .filter { WidgetGrid.inBounds(it, grid.columns, grid.rows) }
        return others == expectedOtherWidgets && WidgetGrid.canPlace(target, grid.columns, others, grid.rows)
    }

    private suspend fun persistIconsOrReport(persistIcons: suspend () -> Boolean): Boolean {
        val saved = try {
            withContext(NonCancellable) { persistIcons() }
        } catch (e: IOException) {
            false
        }
        if (!saved) emit(WidgetEvent.MOVE_FAILED)
        return saved
    }

    /** Allocates an id for [target], records the pending flow, then binds (with consent when needed) and configures. */
    private suspend fun startAdd(provider: String, target: CellRect, grid: WidgetGridSpec, restoreEntryId: Int? = null) {
        val id = try {
            platform.allocateId()
        } catch (e: RuntimeException) {
            return emit(WidgetEvent.LAUNCH_FAILED)
        }
        val pending = PendingWidget(
            operation = WidgetOperation.ADD,
            appWidgetId = id,
            provider = provider,
            stage = WidgetStage.BIND,
            ownsId = true,
            target = target,
            columns = grid.columns,
            rows = grid.rows,
            restoreEntryId = restoreEntryId,
        )
        try {
            store.update { it.copy(pending = pending) }
        } catch (e: Exception) {
            // Nothing recorded the id, so nothing else would ever free it.
            deleteQuietly(id)
            return emit(WidgetEvent.LAUNCH_FAILED)
        }
        val size = WidgetSizeDp(grid.widthDp(target.spanX), grid.heightDp(target.spanY))
        if (platform.tryBind(id, provider, size)) {
            afterBound(pending)
        } else if (platform.launchBindConsent(id, provider, size)) {
            awaitingSystemUi = true
        } else {
            cancel(pending, WidgetEvent.LAUNCH_FAILED)
        }
    }

    /** How [startPinned] went: bound at once, waiting on the system bind screen, or refused (an event says why). */
    sealed interface PinStart {
        data class Bound(val appWidgetId: Int) : PinStart
        data class NeedsConsent(val appWidgetId: Int, val size: WidgetSizeDp) : PinStart
        data object Failed : PinStart
    }

    /**
     * First half of a pin request (`AppWidgetManager.requestPinAppWidget`), as Launcher3's `AddItemActivity`
     * handles it: the target is chosen exactly like [add] does, then an id is allocated, recorded as the pending
     * flow (so [reconcile] neither orphans nor leaks it) and bound without UI when Android allows. The caller
     * accepts the request with the id, after the bind screen when [PinStart.NeedsConsent], and calls [finishPinned].
     * There is no configure step: the requesting app sets its widget up itself.
     */
    suspend fun startPinned(
        provider: String,
        grid: WidgetGridSpec,
        page: Int = 0,
        occupiedExtra: Collection<CellRect> = emptyList(),
        maxPages: Int = 1,
    ): PinStart {
        var result: PinStart = PinStart.Failed
        locked {
            settleStale()
            val snapshot = store.read()
            if (snapshot.pending != null) return@locked emit(WidgetEvent.BUSY)
            val info = platform.provider(provider) ?: return@locked emit(WidgetEvent.PROVIDER_MISSING)
            val vertical = page == VerticalWidgets.PAGE
            val defaultSpan = WidgetSizing.defaultSpan(info.sizing, grid, platform.sdkInt)
            val span = if (vertical) defaultSpan.copy(spanX = 1, spanY = VerticalWidgets.clampHomeSpan(defaultSpan.spanY, info.sizing)) else defaultSpan
            val lastPage = if (vertical) WidgetGrid.MAX_PAGES else maxPages.coerceAtMost(VerticalWidgets.PAGE)
            val target = WidgetGrid.firstFitFrom(
                grid.columns, grid.rows, span.spanX, span.spanY,
                snapshot.placements.map { it.rect } + occupiedExtra, page, lastPage,
            ) ?: return@locked emit(WidgetEvent.NO_ROOM)
            val id = try {
                platform.allocateId()
            } catch (e: RuntimeException) {
                return@locked emit(WidgetEvent.LAUNCH_FAILED)
            }
            val pending = PendingWidget(
                operation = WidgetOperation.ADD,
                appWidgetId = id,
                provider = provider,
                stage = WidgetStage.PIN_BIND,
                ownsId = true,
                target = target,
                columns = grid.columns,
                rows = grid.rows,
            )
            try {
                store.update { it.copy(pending = pending) }
            } catch (e: Exception) {
                deleteQuietly(id)
                return@locked emit(WidgetEvent.LAUNCH_FAILED)
            }
            val size = WidgetSizeDp(grid.widthDp(target.spanX), grid.heightDp(target.spanY))
            // Both paths still need the caller to accept the request before reconciliation can settle it.
            awaitingSystemUi = true
            result = if (platform.tryBind(id, provider, size)) {
                PinStart.Bound(id)
            } else {
                PinStart.NeedsConsent(id, size)
            }
        }
        return result
    }

    /** Second half of a pin request: places the bound widget, or frees the id when the request was not accepted. */
    suspend fun finishPinned(appWidgetId: Int, accept: (() -> Boolean)? = null): Boolean {
        var accepted = false
        locked {
            val pending = store.read().pending
            if (pending == null || pending.appWidgetId != appWidgetId || pending.stage != WidgetStage.PIN_BIND) return@locked
            awaitingSystemUi = false
            val bound = accept != null && platform.boundProvider(appWidgetId) != null
            accepted = bound && accept.invoke()
            if (accepted) {
                val confirmed = pending.copy(stage = WidgetStage.PIN_ACCEPTED)
                store.update { it.copy(pending = confirmed) }
                finalizeAdd(confirmed)
            } else {
                cancel(pending, if (accept != null && !bound) WidgetEvent.BIND_DENIED else null)
            }
        }
        return accepted
    }

    /**
     * Adds a launcher-drawn widget at its default size on the first free spot, like [add] but without
     * a host id or any system screen. One instance per kind; a second add reports [WidgetEvent.ALREADY_PLACED].
     */
    suspend fun addInternal(
        kind: InternalWidget,
        grid: WidgetGridSpec,
        page: Int = 0,
        occupiedExtra: Collection<CellRect> = emptyList(),
        maxPages: Int = 1,
    ) = locked {
        val snapshot = store.read()
        if (snapshot.placement(kind.id) != null) return@locked emit(WidgetEvent.ALREADY_PLACED)
        val vertical = page == VerticalWidgets.PAGE
        if (!kind.supportsLayout(vertical)) return@locked emit(WidgetEvent.NO_ROOM)
        if (vertical) {
            val spanY = VerticalWidgets.clampSpan(InternalWidgets.defaultVerticalSpan(kind))
            val existingVertical = VerticalWidgets.ordered(snapshot.placements)
            if (!VerticalWidgets.hasRoomFor(existingVertical, spanY)) return@locked emit(WidgetEvent.NO_ROOM)
            val nextY = existingVertical.sumOf { it.rect.spanY }
            val added = WidgetPlacement(kind.id, kind.provider, CellRect(0, nextY, 1, spanY, VerticalWidgets.PAGE))
            store.update { s ->
                val classic = s.placements.filterNot(VerticalWidgets::isVertical)
                val packed = VerticalWidgets.restack(s.placements + added)
                s.copy(placements = classic + packed)
            }
            emit(WidgetEvent.ADDED)
            return@locked
        }
        val span = InternalWidgets.defaultSpan(kind, grid)
        val target = WidgetGrid.firstFitFrom(
            grid.columns, grid.rows, span.spanX, span.spanY,
            snapshot.placements.map { it.rect } + occupiedExtra, page, maxPages.coerceAtMost(VerticalWidgets.PAGE),
        ) ?: return@locked emit(WidgetEvent.NO_ROOM)
        store.update { it.copy(placements = it.placements + WidgetPlacement(kind.id, kind.provider, target)) }
        emit(WidgetEvent.ADDED)
    }

    /**
     * Places [kind] at exactly [rect] unless it already exists or the rect is taken. Used to seed a
     * fresh home; never emits events, because nothing the user did produced it.
     */
    suspend fun seedInternal(kind: InternalWidget, rect: CellRect, columns: Int, rows: Int) = locked {
        val snapshot = store.read()
        if (snapshot.placement(kind.id) != null) return@locked
        if (!WidgetGrid.canPlace(rect, columns, snapshot.placements.map { it.rect }, rows)) return@locked
        store.update { it.copy(placements = it.placements + WidgetPlacement(kind.id, kind.provider, rect)) }
    }

    /** Result of the system bind-consent screen. [resultId] is the id echoed in the result, if any. */
    suspend fun onBindResult(resultOk: Boolean, resultId: Int?) = locked {
        val pending = store.read().pending
        if (pending == null || pending.stage != WidgetStage.BIND || !matches(pending, resultId)) return@locked
        awaitingSystemUi = false
        if (resultOk && platform.boundProvider(pending.appWidgetId) != null) {
            afterBound(pending)
        } else {
            cancel(pending, WidgetEvent.BIND_DENIED)
        }
    }

    /** Result of the provider's configuration activity. */
    suspend fun onConfigureResult(resultOk: Boolean, resultId: Int?) = locked {
        val pending = store.read().pending
        if (pending == null || pending.stage != WidgetStage.CONFIGURE || !matches(pending, resultId)) return@locked
        awaitingSystemUi = false
        settle(pending, WidgetFlow.onConfigureResult(pending, resultOk), WidgetEvent.CONFIGURE_CANCELLED)
    }

    private fun matches(pending: PendingWidget, resultId: Int?) = resultId == null || resultId == pending.appWidgetId

    private suspend fun afterBound(pending: PendingWidget) {
        val info = platform.boundProvider(pending.appWidgetId) ?: platform.provider(pending.provider)
            ?: return cancel(pending, WidgetEvent.PROVIDER_MISSING)
        val plan = WidgetFlow.configPlan(info, platform.sdkInt)
        if (plan == WidgetFlow.ConfigPlan.SKIP) return finalizeAdd(pending)
        val configuring = pending.copy(
            stage = WidgetStage.CONFIGURE,
            keepOnConfigureCancel = plan == WidgetFlow.ConfigPlan.OPTIONAL,
        )
        store.update { it.copy(pending = configuring) }
        if (platform.launchConfigure(configuring.appWidgetId)) {
            awaitingSystemUi = true
        } else if (configuring.keepOnConfigureCancel) {
            finalizeAdd(configuring)
        } else {
            cancel(configuring, WidgetEvent.LAUNCH_FAILED)
        }
    }

    private suspend fun settle(pending: PendingWidget, outcome: WidgetFlow.Outcome, discardEvent: WidgetEvent?) {
        when (outcome) {
            WidgetFlow.Outcome.PLACE -> finalizeAdd(pending)
            WidgetFlow.Outcome.DISCARD -> cancel(pending, discardEvent)
            WidgetFlow.Outcome.KEEP_EXISTING -> {
                store.update { it.copy(pending = null) }
                publish()
            }
        }
    }

    /** Commits the placement and clears the pending record in one write. */
    private suspend fun finalizeAdd(pending: PendingWidget) {
        val snapshot = store.read()
        val occupied = snapshot.placements.map { it.rect }
        // The grid may have changed while system UI was open; re-validate rather than trust the old target.
        val rect = pending.target.takeIf { WidgetGrid.canPlace(it, pending.columns, occupied, pending.rows) }
            ?: WidgetGrid.firstFitFrom(
                pending.columns, pending.rows, pending.target.spanX, pending.target.spanY, occupied, pending.target.page,
                maxPages = if (VerticalWidgets.isVertical(pending.target)) WidgetGrid.MAX_PAGES else VerticalWidgets.PAGE,
            )
            ?: return emit(WidgetEvent.NO_ROOM) // Retain the bound id and pending target for a later retry.
        val commit: (WidgetStoreSnapshot) -> WidgetStoreSnapshot = {
            val added = WidgetPlacement(pending.appWidgetId, pending.provider, rect)
            val nextPlacements = it.placements.filterNot { p -> p.appWidgetId == added.appWidgetId } + added
            val restored = pending.restoreEntryId?.let { id -> it.restoredSetup.settleEntry(id, added) }
                ?: it.restoredSetup
            it.copy(
                placements = nextPlacements,
                pending = null,
                restoredSetup = restored.settle(nextPlacements),
            )
        }
        // Retry one transient disk failure. On a second failure leave the durable pending flow
        // intact; stale settlement retries placement, never deletes a configured widget.
        try {
            try {
                store.update(commit)
            } catch (_: IOException) {
                store.update(commit)
            }
        } catch (_: IOException) {
            emit(WidgetEvent.LAUNCH_FAILED)
            return
        }
        emit(WidgetEvent.ADDED)
        publish()
    }

    /** Drops the flow. Deletes the id only if the flow allocated it. */
    private suspend fun cancel(pending: PendingWidget, event: WidgetEvent?) {
        store.update {
            it.copy(pending = null, doomed = if (pending.ownsId) it.doomed + pending.appWidgetId else it.doomed)
        }
        if (pending.ownsId) releaseDoomed(setOf(pending.appWidgetId))
        event?.let(::emit)
        publish()
    }

    /**
     * A pending record with no system UI waiting for it can never receive its result (the process died
     * and the user left the screen). Settle it so ids and the busy flag do not stay stuck.
     */
    private suspend fun settleStale() {
        if (awaitingSystemUi) return
        val pending = store.read().pending ?: return
        settle(pending, WidgetFlow.onStale(pending), discardEvent = null)
    }

    // endregion

    /** Keeps widget moves out of the shortcut placement transaction and includes any pending add's cell. */
    internal suspend fun <T> withPinPlacementWidgets(block: suspend (List<CellRect>) -> T): T = lock.withLock {
        val snapshot = store.read()
        val reserved = snapshot.pending?.takeIf { it.operation == WidgetOperation.ADD }?.target
        block(snapshot.placements.map { it.rect } + listOfNotNull(reserved))
    }

    // region placed widgets

    /** Starts the provider's configuration activity for an already placed widget. Never touches its id on cancel. */
    suspend fun reconfigure(appWidgetId: Int) = locked {
        settleStale()
        val snapshot = store.read()
        if (snapshot.pending != null) return@locked emit(WidgetEvent.BUSY)
        val placement = snapshot.placement(appWidgetId) ?: return@locked
        if (InternalWidget.isInternalId(appWidgetId)) return@locked
        val info = platform.boundProvider(appWidgetId) ?: return@locked emit(WidgetEvent.PROVIDER_MISSING)
        if (!WidgetFlow.canReconfigure(info, platform.sdkInt)) return@locked
        val pending = PendingWidget(
            operation = WidgetOperation.RECONFIGURE,
            appWidgetId = appWidgetId,
            provider = placement.provider,
            stage = WidgetStage.CONFIGURE,
            ownsId = false,
            target = placement.rect,
            columns = placement.rect.right,
            rows = placement.rect.bottom,
        )
        store.update { it.copy(pending = pending) }
        if (platform.launchConfigure(appWidgetId)) {
            awaitingSystemUi = true
            publish()
        } else {
            store.update { it.copy(pending = null) }
            emit(WidgetEvent.LAUNCH_FAILED)
            publish()
        }
    }

    suspend fun remove(appWidgetId: Int) = locked {
        val snapshot = store.read()
        val existing = snapshot.placement(appWidgetId) ?: return@locked
        val wasVertical = VerticalWidgets.isVertical(existing)
        if (InternalWidget.isInternalId(appWidgetId)) {
            // Nothing was allocated from the host, so there is nothing to release.
            store.update {
                val remaining = it.placements.filterNot { p -> p.appWidgetId == appWidgetId }
                val nextPlacements = if (wasVertical) {
                    remaining.filterNot(VerticalWidgets::isVertical) + VerticalWidgets.restack(remaining)
                } else remaining
                it.copy(placements = nextPlacements)
            }
            emit(WidgetEvent.REMOVED)
            return@locked
        }
        store.update {
            val remaining = it.placements.filterNot { p -> p.appWidgetId == appWidgetId }
            val nextPlacements = if (wasVertical) {
                remaining.filterNot(VerticalWidgets::isVertical) + VerticalWidgets.restack(remaining)
            } else remaining
            it.copy(
                // Close the gap so the next widget added to the area lands at the bottom of the stack.
                placements = nextPlacements,
                doomed = it.doomed + appWidgetId,
                restoredSetup = it.restoredSetup.clampBaseline(nextPlacements),
            )
        }
        releaseDoomed(setOf(appWidgetId))
        emit(WidgetEvent.REMOVED)
        publish()
    }

    /**
     * Removes either a Classic-grid or Vertical-area widget with Undo support. Hosted widget ids stay
     * reserved in [undoableRemovals] while the Undo prompt is open and are released once it expires.
     */
    internal suspend fun removeWithUndo(
        appWidgetId: Int,
        awaitUndo: suspend () -> Boolean,
        restoreTarget: (CellRect, List<CellRect>) -> CellRect?,
    ) {
        val placement = lock.withLock { store.read().placement(appWidgetId) } ?: return
        if (VerticalWidgets.isVertical(placement)) {
            removeVerticalWithUndo(appWidgetId, awaitUndo)
        } else {
            removeClassicWithUndo(appWidgetId, awaitUndo, restoreTarget)
        }
    }

    internal suspend fun removeVerticalWithUndo(
        appWidgetId: Int,
        awaitUndo: suspend () -> Boolean,
    ) {
        var removed: WidgetPlacement? = null
        var previousIndex = 0
        var baselineWasClamped = false
        val hosted = !InternalWidget.isInternalId(appWidgetId)
        try {
            withContext(NonCancellable) {
                locked {
                    val snapshot = store.read()
                    val placement = snapshot.placement(appWidgetId) ?: return@locked
                    if (!VerticalWidgets.isVertical(placement)) return@locked
                    val orderedBefore = VerticalWidgets.ordered(snapshot.placements)
                    previousIndex = orderedBefore.indexOfFirst { it.appWidgetId == appWidgetId }.coerceAtLeast(0)
                    store.update {
                        val remaining = it.placements.filterNot { p -> p.appWidgetId == appWidgetId }
                        val nextPlacements = remaining.filterNot(VerticalWidgets::isVertical) + VerticalWidgets.restack(remaining)
                        val clamped = it.restoredSetup.clampBaseline(nextPlacements)
                        baselineWasClamped = clamped != it.restoredSetup
                        it.copy(
                            placements = nextPlacements,
                            doomed = if (hosted) it.doomed + appWidgetId else it.doomed,
                            restoredSetup = clamped,
                        )
                    }
                    undoableRemovals[appWidgetId] = placement.rect
                    removed = placement
                }
            }
            val placement = removed ?: return
            if (!awaitUndo()) return
            locked {
                val snapshot = store.read()
                if (snapshot.placement(appWidgetId) != null) return@locked
                if (hosted && platform.hostIds()?.contains(appWidgetId) == false) {
                    return@locked emit(WidgetEvent.PROVIDER_MISSING)
                }
                val currentVertical = VerticalWidgets.ordered(snapshot.placements)
                if (!VerticalWidgets.hasRoomFor(currentVertical, placement.rect.spanY)) {
                    return@locked emit(WidgetEvent.NO_ROOM)
                }
                val nextOrder = currentVertical.map { it.appWidgetId }.toMutableList().apply {
                    add(previousIndex.coerceIn(0, size), appWidgetId)
                }
                store.update {
                    val nextRestored = if (baselineWasClamped) {
                        it.restoredSetup.adjustBaseline(placement.provider, vertical = true, delta = +1)
                    } else {
                        it.restoredSetup
                    }
                    val packed = VerticalWidgets.restack(it.placements + placement, order = nextOrder)
                    it.copy(
                        placements = it.placements.filterNot(VerticalWidgets::isVertical) + packed,
                        doomed = it.doomed - appWidgetId,
                        restoredSetup = nextRestored,
                    )
                }
            }
        } finally {
            if (removed != null) {
                withContext(NonCancellable) {
                    locked {
                        undoableRemovals -= appWidgetId
                        if (appWidgetId in store.read().doomed) releaseDoomed(setOf(appWidgetId))
                    }
                }
            }
        }
    }

    internal suspend fun removeClassicWithUndo(
        appWidgetId: Int,
        awaitUndo: suspend () -> Boolean,
        restoreTarget: (CellRect, List<CellRect>) -> CellRect?,
    ) {
        var removed: WidgetPlacement? = null
        var baselineWasClamped = false
        val hosted = !InternalWidget.isInternalId(appWidgetId)
        try {
            withContext(NonCancellable) {
                locked {
                    val placement = store.read().placement(appWidgetId) ?: return@locked
                    if (VerticalWidgets.isVertical(placement)) return@locked
                    store.update {
                        val nextPlacements = it.placements.filterNot { p -> p.appWidgetId == appWidgetId }
                        val clamped = it.restoredSetup.clampBaseline(nextPlacements)
                        baselineWasClamped = clamped != it.restoredSetup
                        it.copy(
                            placements = nextPlacements,
                            doomed = if (hosted) it.doomed + appWidgetId else it.doomed,
                            restoredSetup = clamped,
                        )
                    }
                    undoableRemovals[appWidgetId] = placement.rect
                    removed = placement
                }
            }
            val placement = removed ?: return
            if (!awaitUndo()) return
            locked {
                val snapshot = store.read()
                if (snapshot.placement(appWidgetId) != null) return@locked
                if (hosted && platform.hostIds()?.contains(appWidgetId) == false) {
                    return@locked emit(WidgetEvent.PROVIDER_MISSING)
                }
                val occupied = snapshot.placements.map { it.rect } +
                    listOfNotNull(snapshot.pending?.takeIf { it.operation == WidgetOperation.ADD }?.target)
                val oldRect = undoableRemovals[appWidgetId] ?: placement.rect
                val target = restoreTarget(oldRect, occupied) ?: return@locked emit(WidgetEvent.NO_ROOM)
                store.update {
                    val nextRestored = if (baselineWasClamped) {
                        it.restoredSetup.adjustBaseline(placement.provider, VerticalWidgets.isVertical(placement), +1)
                    } else {
                        it.restoredSetup
                    }
                    it.copy(
                        placements = it.placements + placement.copy(rect = target),
                        doomed = it.doomed - appWidgetId,
                        restoredSetup = nextRestored,
                    )
                }
            }
        } finally {
            if (removed != null) {
                withContext(NonCancellable) {
                    locked {
                        undoableRemovals -= appWidgetId
                        if (appWidgetId in store.read().doomed) releaseDoomed(setOf(appWidgetId))
                    }
                }
            }
        }
    }

    /**
     * Stores a new rect for a placed widget. Rejected silently when it collides or leaves its page, and
     * a widget never changes page here: see [moveToPage].
     */
    suspend fun setRect(appWidgetId: Int, rect: CellRect, columns: Int, rows: Int = WidgetGrid.MAX_ROWS) = locked {
        val snapshot = store.read()
        val current = snapshot.placement(appWidgetId) ?: return@locked
        if (current.rect == rect || rect.page != current.rect.page) return@locked
        if (VerticalWidgets.isVertical(current)) return@locked // the vertical area resizes through restackVertical
        val others = snapshot.placements.filterNot { it.appWidgetId == appWidgetId }.map { it.rect }
        if (!WidgetGrid.canPlace(rect, columns, others, rows)) return@locked
        store.update { s ->
            s.copy(placements = s.placements.map { if (it.appWidgetId == appWidgetId) it.copy(rect = rect) else it })
        }
        publish()
    }

    /**
     * Moves a placed widget to an exact [rect] on any valid page, rejecting collisions with other
     * widgets or [occupiedExtra] (icons). Used by direct widget body drag-and-drop across cells and pages.
     */
    suspend fun placeAt(
        appWidgetId: Int,
        rect: CellRect,
        columns: Int,
        rows: Int = WidgetGrid.MAX_ROWS,
        occupiedExtra: Collection<CellRect> = emptyList(),
    ) = locked {
        val snapshot = store.read()
        val current = snapshot.placement(appWidgetId) ?: return@locked
        if (current.rect == rect) return@locked
        // Widgets never cross between the Classic grid and the vertical area.
        if (VerticalWidgets.isVertical(current) || VerticalWidgets.isVertical(rect)) return@locked
        val others = snapshot.placements.filterNot { it.appWidgetId == appWidgetId }.map { it.rect } + occupiedExtra
        if (!WidgetGrid.canPlace(rect, columns, others, rows)) return@locked
        store.update { s ->
            s.copy(placements = s.placements.map { if (it.appWidgetId == appWidgetId) it.copy(rect = rect) else it })
        }
        publish()
    }

    /**
     * Commits a Classic grid placement and its icon reflow. The widget write stays unpublished until the
     * settings write succeeds. A stale or failed settings write restores the previous widget rect.
     */
    internal suspend fun placeWithIconReflow(
        appWidgetId: Int,
        from: CellRect,
        target: CellRect,
        grid: WidgetGridSpec,
        expectedOtherWidgets: List<CellRect>,
        persistIcons: suspend () -> Boolean,
    ): Boolean = lock.withLock {
        val snapshot = store.read()
        val current = snapshot.placement(appWidgetId) ?: return@withLock false
        val others = snapshot.placements
            .filter { it.appWidgetId != appWidgetId && !VerticalWidgets.isVertical(it) }
            .map { it.rect }
            .filter { WidgetGrid.inBounds(it, grid.columns, grid.rows) }
        val changesSize = target.spanX != from.spanX || target.spanY != from.spanY
        if (current.rect != from || VerticalWidgets.isVertical(from) || VerticalWidgets.isVertical(target) ||
            (changesSize && target.page != from.page) ||
            others != expectedOtherWidgets || !WidgetGrid.canPlace(target, grid.columns, others, grid.rows)
        ) return@withLock false

        currentCoroutineContext().ensureActive()
        // Once either file changes, finish the other write or roll back even if the caller goes away.
        withContext(NonCancellable) {
            try {
                writeRect(appWidgetId, target)
                var accepted = false
                try {
                    accepted = persistIcons()
                    if (!accepted) emit(WidgetEvent.MOVE_FAILED)
                    accepted
                } finally {
                    if (!accepted) writeRect(appWidgetId, from)
                }
            } catch (e: IOException) {
                emit(WidgetEvent.MOVE_FAILED)
                false
            } finally {
                publishSafely()
            }
        }
    }

    /**
     * [plan] sees every Classic widget and returns the new page order or null. The widget write stays unpublished until
     * [persistIcons] has saved the icons to match. A refused or failed icon write puts every rect back. Does nothing
     * while a widget is being added, because its reserved page would shift under the flow.
     */
    internal suspend fun remapClassicPages(
        plan: suspend (List<CellRect>, List<WidgetPlacement>, RestoredWidgetSetup) -> ClassicPlacement.PageRemap?,
        persistIcons: suspend (ClassicPlacement.PageRemap) -> Boolean,
    ): ClassicPlacement.PageRemap? = lock.withLock {
        val snapshot = store.read()
        if (snapshot.pending != null) return@withLock null
        val classic = snapshot.placements.filterNot(VerticalWidgets::isVertical)
        val remap = plan(classic.map { it.rect }, snapshot.placements, snapshot.restoredSetup) ?: return@withLock null
        val original = classic.associate { it.appWidgetId to it.rect }
        val originalRestored = snapshot.restoredSetup
        val rects = original.mapValues { (_, rect) -> remap.rect(rect) }
        val restored = originalRestored.remapClassicPages(remap::page)
        val writesWidgets = rects != original || restored != originalRestored
        currentCoroutineContext().ensureActive()
        // Once either file changes, finish the other write or roll back even if the caller goes away.
        withContext(NonCancellable) {
            try {
                if (writesWidgets) writeRemappedPages(rects, restored)
                var accepted = false
                try {
                    accepted = persistIcons(remap)
                    if (accepted) undoableRemovals.replaceAll { _, rect -> remap.rect(rect) }
                } finally {
                    if (writesWidgets && !accepted) writeRemappedPages(original, originalRestored)
                }
                remap.takeIf { accepted }
            } catch (e: IOException) {
                emit(WidgetEvent.MOVE_FAILED)
                null
            } finally {
                if (writesWidgets) publishSafely()
            }
        }
    }

    private suspend fun writeRemappedPages(rects: Map<Int, CellRect>, restoredSetup: RestoredWidgetSetup) {
        store.update { snapshot ->
            snapshot.copy(
                placements = snapshot.placements.map { rects[it.appWidgetId]?.let { rect -> it.copy(rect = rect) } ?: it },
                restoredSetup = restoredSetup,
            )
        }
    }

    private suspend fun writeRect(appWidgetId: Int, rect: CellRect) {
        store.update { snapshot ->
            snapshot.copy(placements = snapshot.placements.map { if (it.appWidgetId == appWidgetId) it.copy(rect = rect) else it })
        }
    }

    /**
     * Moves a placed widget to [page] at its first free spot, keeping its size. [occupiedExtra] are the
     * icon cells that must stay clear. Does nothing and reports no room when the page cannot take it.
     */
    suspend fun moveToPage(
        appWidgetId: Int,
        page: Int,
        grid: WidgetGridSpec,
        occupiedExtra: Collection<CellRect> = emptyList(),
    ) = locked {
        val snapshot = store.read()
        val current = snapshot.placement(appWidgetId) ?: return@locked
        if (page !in 0 until VerticalWidgets.PAGE || page == current.rect.page || VerticalWidgets.isVertical(current)) return@locked
        val others = snapshot.placements.filterNot { it.appWidgetId == appWidgetId }.map { it.rect } + occupiedExtra
        val spot = WidgetGrid.firstFit(
            grid.columns, current.rect.spanX, current.rect.spanY, others, rows = grid.rows, page = page,
        ) ?: return@locked emit(WidgetEvent.NO_ROOM)
        store.update { s ->
            s.copy(placements = s.placements.map { if (it.appWidgetId == appWidgetId) it.copy(rect = spot) else it })
        }
        publish()
    }

    /**
     * Reorders and resizes the widgets of the vertical home's widget area: [order] lists widget ids top
     * to bottom and [spans] gives new heights in rows. The result is packed into a contiguous stack.
     * A change that would overflow [VerticalWidgets.MAX_STACK_ROWS] is rejected as a whole.
     */
    suspend fun restackVertical(order: List<Int>, spans: Map<Int, Int> = emptyMap()) = locked {
        val snapshot = store.read()
        val current = VerticalWidgets.ordered(snapshot.placements)
        if (current.isEmpty()) return@locked
        val next = VerticalWidgets.restack(snapshot.placements, order, spans)
        if (next == current || next.sumOf { it.rect.spanY } > VerticalWidgets.MAX_STACK_ROWS) return@locked
        store.update { it.copy(placements = it.placements.filterNot(VerticalWidgets::isVertical) + next) }
        publish()
    }

    /**
     * Re-fits stored placements to [grid] (for example after the user changed the column count).
     * Keep placements that cannot fit so a temporary grid change never deletes a widget.
     */
    suspend fun fitToGrid(grid: WidgetGridSpec) = locked {
        val snapshot = store.read()
        val classic = snapshot.placements.filterNot(VerticalWidgets::isVertical)
        if (classic.isEmpty()) return@locked
        val reflow = WidgetGrid.reflow(grid.columns, classic, grid.rows) { placement ->
            val kind = InternalWidget.fromId(placement.appWidgetId)
            if (kind != null) {
                val b = InternalWidgets.bounds(kind, grid)
                val r = placement.rect
                return@reflow SpanBounds(minOf(b.minX, r.spanX), minOf(b.minY, r.spanY), maxOf(b.maxX, r.spanX), maxOf(b.maxY, r.spanY))
            }
            val sizing = platform.boundProvider(placement.appWidgetId)?.sizing
            if (sizing == null) SpanBounds.fixed(placement.rect.spanX, placement.rect.spanY)
            else WidgetSizing.boundsFor(placement.rect, sizing, grid, platform.sdkInt)
        }
        if (reflow.dropped.isNotEmpty() || reflow.placements.toSet() == classic.toSet()) return@locked
        store.update { it.copy(placements = reflow.placements + it.placements.filter(VerticalWidgets::isVertical)) }
        publish()
    }

    /**
     * Puts widgets back to [rects] (by host id), for undoing a grid change that narrowed or moved them.
     * Only widgets that still exist are touched. The result is applied as a whole and only when every
     * widget fits [columns] x [rows] without overlap, so a stale snapshot can never corrupt the layout.
     */
    suspend fun restoreRects(rects: Map<Int, CellRect>, columns: Int, rows: Int) = locked {
        val snapshot = store.read()
        val restored = snapshot.placements.map { rects[it.appWidgetId]?.let { rect -> it.copy(rect = rect) } ?: it }
        if (restored == snapshot.placements) return@locked
        // The vertical area has its own geometry and is neither restored nor checked against the Classic grid.
        val classic = restored.filterNot(VerticalWidgets::isVertical)
        val valid = classic.withIndex().all { (i, p) ->
            WidgetGrid.inBounds(p.rect, columns, rows) &&
                classic.withIndex().none { (j, q) -> i != j && p.rect.overlaps(q.rect) }
        }
        if (!valid) return@locked
        store.update { it.copy(placements = restored) }
    }

    /**
     * Recreates or moves built-in widgets without touching app widget bindings. Undo passes null for
     * a widget added by restore and disables relocation so an old rect is only used if available.
     */
    internal suspend fun restoreInternalPlacements(
        targets: Map<InternalWidget, CellRect?>,
        columns: Int,
        rows: Int,
        relocateIfBlocked: Boolean = true,
    ): InternalWidgetRestore {
        if (targets.isEmpty()) return InternalWidgetRestore()
        var result = InternalWidgetRestore()
        locked {
            val snapshot = store.read()
            val computed = computeInternalPlacements(snapshot, targets, columns, rows, relocateIfBlocked)
            if (computed.previous.isNotEmpty()) store.update { it.copy(placements = computed.placements) }
            result = InternalWidgetRestore(computed.previous, computed.missed)
        }
        return result
    }

    /**
     * Atomically applies a backup restore to [WidgetStore]: restores built-in placements and replaces
     * the persisted pending third-party [RestoredWidgetSetup], returning the prior setup for Undo.
     */
    internal suspend fun applyBackupRestore(
        builtInTargets: Map<InternalWidget, CellRect?>,
        savedWidgets: List<WidgetBackupMetadata>,
        columns: Int,
        rows: Int,
    ): BackupWidgetRestore {
        var result = BackupWidgetRestore()
        locked {
            val snapshot = store.read()
            val computed = computeInternalPlacements(snapshot, builtInTargets, columns, rows, relocateIfBlocked = true)
            // Ids continue after every earlier restore (and the live set), never restarting at 1.
            val firstId = maxOf(snapshot.nextRestoredEntryId, snapshot.restoredSetup.nextFreeEntryId)
            val nextSetup = (
                if (savedWidgets.isEmpty()) RestoredWidgetSetup()
                else RestoredWidgetSetup.of(savedWidgets, computed.placements, firstId)
                ).copy(builtInMissed = computed.missed.size)
            val nextId = maxOf(firstId, nextSetup.nextFreeEntryId)
            if (computed.previous.isNotEmpty() || nextSetup != snapshot.restoredSetup || nextId != snapshot.nextRestoredEntryId) {
                store.update { it.copy(placements = computed.placements, restoredSetup = nextSetup, nextRestoredEntryId = nextId) }
            }
            result = BackupWidgetRestore(
                previousRects = computed.previous,
                missedPositions = computed.missed,
                restoredSetup = nextSetup,
                previousRestoredSetup = snapshot.restoredSetup,
            )
        }
        return result
    }

    /**
     * Atomically undoes a backup restore: restores built-in placements without relocation and puts
     * [previousRestoredSetup] back as the persisted pending set.
     */
    internal suspend fun undoBackupRestore(
        internalTargets: Map<InternalWidget, CellRect?>,
        previousRestoredSetup: RestoredWidgetSetup,
        columns: Int,
        rows: Int,
    ): InternalWidgetRestore {
        var result = InternalWidgetRestore()
        locked {
            val snapshot = store.read()
            val computed = computeInternalPlacements(snapshot, internalTargets, columns, rows, relocateIfBlocked = false)
            if (computed.previous.isNotEmpty() || previousRestoredSetup != snapshot.restoredSetup) {
                store.update { it.copy(placements = computed.placements, restoredSetup = previousRestoredSetup) }
            }
            result = InternalWidgetRestore(computed.previous, computed.missed)
        }
        return result
    }

    private data class ComputedInternalPlacements(
        val placements: List<WidgetPlacement>,
        val previous: Map<InternalWidget, CellRect?>,
        val missed: Set<InternalWidget>,
    )

    private fun computeInternalPlacements(
        snapshot: WidgetStoreSnapshot,
        targets: Map<InternalWidget, CellRect?>,
        columns: Int,
        rows: Int,
        relocateIfBlocked: Boolean,
    ): ComputedInternalPlacements {
        if (targets.isEmpty()) return ComputedInternalPlacements(snapshot.placements, emptyMap(), emptySet())
        val previous = mutableMapOf<InternalWidget, CellRect?>()
        val missed = mutableSetOf<InternalWidget>()
        val placements = snapshot.placements.toMutableList()
        val reserved = snapshot.pending?.takeIf { it.operation == WidgetOperation.ADD }?.target
        for ((kind, desired) in targets) {
            val current = placements.firstOrNull { it.appWidgetId == kind.id }
            val occupied = placements.filter { it.appWidgetId != kind.id }.map { it.rect } + listOfNotNull(reserved)
            val target = when {
                desired == null -> null
                VerticalWidgets.isVertical(desired) -> if (!kind.supportsLayout(vertical = true)) null else {
                    val spanY = VerticalWidgets.clampHomeSpan(desired.spanY, internal = kind)
                    val othersVertical = VerticalWidgets.ordered(placements.filter { it.appWidgetId != kind.id })
                    if (VerticalWidgets.hasRoomFor(othersVertical, spanY)) {
                        CellRect(0, desired.y.coerceAtLeast(0), 1, spanY, VerticalWidgets.PAGE)
                    } else null
                }
                !kind.supportsLayout(vertical = false) -> null
                WidgetGrid.canPlace(desired, columns, occupied, rows) -> desired
                relocateIfBlocked -> WidgetGrid.firstFitFrom(
                    columns, rows, desired.spanX.coerceIn(1, columns), desired.spanY.coerceIn(1, rows),
                    occupied, desired.page, maxPages = VerticalWidgets.PAGE,
                )
                else -> null
            }
            if (target != desired) missed += kind
            if ((desired != null && target == null) || target == current?.rect) continue

            previous[kind] = current?.rect
            placements.removeAll { it.appWidgetId == kind.id }
            if (target != null) placements += WidgetPlacement(kind.id, kind.provider, target)
        }
        val touchedVertical = previous.any { (kind, prev) ->
            (prev != null && VerticalWidgets.isVertical(prev)) ||
                (targets[kind]?.let(VerticalWidgets::isVertical) == true)
        }
        val finalPlacements = if (touchedVertical) {
            placements.filterNot(VerticalWidgets::isVertical) + VerticalWidgets.restack(placements)
        } else {
            placements
        }
        return ComputedInternalPlacements(finalPlacements, previous, missed)
    }

    /** Persists a move of a Classic restored-widget placeholder identified by [entryId]. */
    internal suspend fun moveRestoredWidget(entryId: Int, target: CellRect): Boolean = lock.withLock {
        val snapshot = store.read()
        if (VerticalWidgets.isVertical(target) || target.page !in 0 until VerticalWidgets.PAGE) return@withLock false
        val updated = snapshot.restoredSetup.movedById(entryId, target)
        if (updated == snapshot.restoredSetup) return@withLock snapshot.restoredSetup.indexOfEntryId(entryId) >= 0
        try {
            store.update { it.copy(restoredSetup = updated) }
            publishSafely()
            true
        } catch (_: IOException) {
            emit(WidgetEvent.MOVE_FAILED)
            publishSafely()
            false
        }
    }

    /**
     * Persists a placeholder move together with its icon reflow. Rolls the placeholder rect back
     * if [persistIcons] fails or rejects the write, matching [placeWithIconReflow].
     */
    internal suspend fun moveRestoredWidgetWithIconReflow(
        entryId: Int,
        target: CellRect,
        persistIcons: suspend () -> Boolean,
    ): Boolean = lock.withLock {
        val snapshot = store.read()
        if (VerticalWidgets.isVertical(target) || target.page !in 0 until VerticalWidgets.PAGE) return@withLock false
        val original = snapshot.restoredSetup
        val updated = original.movedById(entryId, target)
        if (updated == original) return@withLock false
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable) {
            try {
                store.update { it.copy(restoredSetup = updated) }
                var accepted = false
                try {
                    accepted = persistIcons()
                    if (!accepted) emit(WidgetEvent.MOVE_FAILED)
                    accepted
                } finally {
                    if (!accepted) store.update { it.copy(restoredSetup = original) }
                }
            } catch (_: IOException) {
                emit(WidgetEvent.MOVE_FAILED)
                false
            } finally {
                publishSafely()
            }
        }
    }

    /** Removes a dismissed restored-widget entry by its stable [entryId] from [WidgetStore]. */
    internal suspend fun dismissRestoredWidgetById(entryId: Int) = locked {
        if (store.read().restoredSetup.indexOfEntryId(entryId) >= 0) {
            store.update { it.copy(restoredSetup = it.restoredSetup.dismissedById(entryId)) }
        }
    }

    // endregion

    // region lifecycle

    /**
     * Brings records and host back in line. Call on every resume and when providers change:
     * settles abandoned flows, finishes interrupted deletions, drops placements the system removed
     * and frees ids nothing references.
     */
    suspend fun reconcile() = locked {
        settleStale()
        var snapshot = store.read()
        val toRelease = snapshot.doomed - undoableRemovals.keys
        if (toRelease.isNotEmpty()) {
            releaseDoomed(toRelease)
            snapshot = store.read()
        }
        val hostIds = platform.hostIds()
        if (hostIds != null) {
            val plan = WidgetReconciler.plan(snapshot, hostIds)
            plan.orphans.forEach(::deleteQuietly)
            if (plan.dropPlacements.isNotEmpty()) {
                store.update { s ->
                    val remaining = s.placements.filterNot { it.appWidgetId in plan.dropPlacements }
                    s.copy(
                        placements = remaining,
                        restoredSetup = s.restoredSetup.clampBaseline(remaining),
                    )
                }
            }
        }
        publish()
    }

    /** Re-reads live provider information without touching stored records. */
    suspend fun refresh() = locked { publish() }

    // endregion

    private suspend fun releaseDoomed(ids: Set<Int>) {
        val released = ids.filter { deleteQuietly(it) }.toSet()
        if (released.isNotEmpty()) store.update { it.copy(doomed = it.doomed - released) }
    }

    /** True when the host no longer holds [id]. A failure leaves it in `doomed` to retry. */
    private fun deleteQuietly(id: Int): Boolean = try {
        platform.deleteId(id)
        true
    } catch (e: RuntimeException) {
        false
    }

    private suspend fun publish() {
        val snapshot = store.read()
        val items = snapshot.placements.map { placement ->
            val kind = InternalWidget.fromId(placement.appWidgetId)
            if (kind != null) {
                return@map WidgetItem(
                    placement = placement,
                    availability = WidgetAvailability.AVAILABLE,
                    label = null,
                    sizing = InternalWidgets.sizing(kind),
                    canReconfigure = kind == InternalWidget.AT_A_GLANCE || kind == InternalWidget.SCREEN_TIME,
                    internal = kind,
                )
            }
            val info = platform.boundProvider(placement.appWidgetId)
            WidgetItem(
                placement = placement,
                availability = if (info == null) WidgetAvailability.PROVIDER_MISSING else WidgetAvailability.AVAILABLE,
                label = info?.label,
                sizing = info?.sizing,
                canReconfigure = info != null && WidgetFlow.canReconfigure(info, platform.sdkInt),
            )
        }
        val busy = snapshot.pending != null
        val (vertical, classic) = items.partition { VerticalWidgets.isVertical(it.placement) }
        _state.value = WidgetHomeState(loaded = true, items = classic, busy = busy, restoredSetup = snapshot.restoredSetup)
        _verticalState.value = WidgetHomeState(
            loaded = true,
            items = vertical.sortedBy { it.placement.rect.y },
            busy = busy,
        )
    }

    private fun emit(event: WidgetEvent) {
        eventChannel.trySend(event)
    }

    private suspend inline fun locked(crossinline block: suspend () -> Unit) {
        lock.withLock {
            try {
                block()
            } finally {
                publishSafely()
            }
        }
    }

    private suspend fun publishSafely() {
        try {
            publish()
        } catch (e: RuntimeException) {
            // Observers keep the last good state; the next entry point republishes.
        }
    }
}
