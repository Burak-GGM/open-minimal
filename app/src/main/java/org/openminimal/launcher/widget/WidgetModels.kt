package org.openminimal.launcher.widget

import org.openminimal.launcher.data.RestoredWidgetSetup

/**
 * A cell-aligned rectangle on one home [page]. Columns and rows come from the layout; [x] counts from
 * the start edge and [y] from the top of the page. Rects on different pages never overlap.
 */
data class CellRect(val x: Int, val y: Int, val spanX: Int, val spanY: Int, val page: Int = 0) {
    val right: Int get() = x + spanX
    val bottom: Int get() = y + spanY

    fun overlaps(other: CellRect): Boolean =
        page == other.page && x < other.right && other.x < right && y < other.bottom && other.y < bottom

    /** Page-agnostic cell test; callers that hold several pages compare [page] themselves. */
    fun contains(cellX: Int, cellY: Int): Boolean = cellX in x until right && cellY in y until bottom

    fun covers(page: Int, cellX: Int, cellY: Int): Boolean = this.page == page && contains(cellX, cellY)
}

/** A widget the user placed. The [appWidgetId] belongs to this launcher's own host id. */
data class WidgetPlacement(
    val appWidgetId: Int,
    /** `ComponentName.flattenToString()` of the provider. */
    val provider: String,
    val rect: CellRect,
)

enum class WidgetOperation { ADD, RECONFIGURE }

enum class WidgetStage { BIND, CONFIGURE, PIN_BIND, PIN_ACCEPTED }

/**
 * A bind or configure flow that has been started and not yet settled. It is persisted before any
 * system UI is launched, so a process death in the middle of the flow can never leak or orphan an id.
 */
data class PendingWidget(
    val operation: WidgetOperation,
    val appWidgetId: Int,
    val provider: String,
    val stage: WidgetStage,
    /**
     * True when this flow allocated [appWidgetId]. Cancelling deletes only ids the flow owns; a
     * reconfigure of a placed widget never owns its id.
     */
    val ownsId: Boolean,
    /** Where an [WidgetOperation.ADD] lands. Re-validated against the grid when the flow completes. */
    val target: CellRect,
    /** Column count the target was computed for. */
    val columns: Int,
    /** True when cancelling the configure step still keeps the widget (provider supplies a default). */
    val keepOnConfigureCancel: Boolean = false,
    /** Rows per page the target was computed for. */
    val rows: Int = WidgetGrid.MAX_ROWS,
    /** The restore row to settle when this specific bind completes. */
    val restoreEntryId: Int? = null,
)

/** Everything persisted about widgets. */
data class WidgetStoreSnapshot(
    val placements: List<WidgetPlacement> = emptyList(),
    val pending: PendingWidget? = null,
    /** Ids this launcher allocated and still has to delete from its host. */
    val doomed: Set<Int> = emptySet(),
    /** False until this launcher has stored anything, so an empty store never triggers orphan cleanup. */
    val initialized: Boolean = false,
    /** Pending restored third-party widgets awaiting bind consent/setup, persisted across process death. */
    val restoredSetup: RestoredWidgetSetup = RestoredWidgetSetup(),
    /**
     * Lowest entry id no restore has handed out yet. Only ever grows, so an id held by the UI
     * (a selected placeholder) never names a different entry after another restore.
     */
    val nextRestoredEntryId: Int = 1,
) {
    fun placement(appWidgetId: Int): WidgetPlacement? = placements.firstOrNull { it.appWidgetId == appWidgetId }
}

/** Grid the widgets are laid on. Sizes are in dp. Spacing is the gap between neighbouring cells. */
data class WidgetGridSpec(
    val columns: Int,
    val cellWidthDp: Float,
    val cellHeightDp: Float,
    val spacingDp: Float = 0f,
    /** Rows on one page. Defaults to the legacy unbounded-ish limit so older callers keep working. */
    val rows: Int = WidgetGrid.MAX_ROWS,
) {
    fun widthDp(spanX: Int): Float = spanX * cellWidthDp + (spanX - 1).coerceAtLeast(0) * spacingDp
    fun heightDp(spanY: Int): Float = spanY * cellHeightDp + (spanY - 1).coerceAtLeast(0) * spacingDp
}

/** Sizing constraints of a provider, all in dp (the platform reports pixels; convert before building this). */
data class ProviderSizing(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val minResizeWidthDp: Float = 0f,
    val minResizeHeightDp: Float = 0f,
    /** 0 means "no maximum declared". Only reported on API 31+. */
    val maxResizeWidthDp: Float = 0f,
    val maxResizeHeightDp: Float = 0f,
    /** 0 means "not declared". Only reported on API 31+. */
    val targetCellWidth: Int = 0,
    val targetCellHeight: Int = 0,
    val resizeHorizontal: Boolean = false,
    val resizeVertical: Boolean = false,
)

/** What this launcher needs to know about an installed or bound provider, free of Android types. */
data class WidgetProviderSnapshot(
    val provider: String,
    val label: String,
    val sizing: ProviderSizing,
    /** True when the provider declares a configuration activity. */
    val hasConfigure: Boolean,
    /** API 31+ `configuration_optional`: the widget works with its default configuration. */
    val configurationOptional: Boolean,
    /** API 31+ `reconfigurable`: the configuration activity can be started again after placement. */
    val reconfigurable: Boolean,
)

/** Whether a stored placement can currently be drawn. */
enum class WidgetAvailability { AVAILABLE, PROVIDER_MISSING }

/** A placement joined with live provider information, ready to render. */
data class WidgetItem(
    val placement: WidgetPlacement,
    val availability: WidgetAvailability,
    val label: String?,
    val sizing: ProviderSizing?,
    val canReconfigure: Boolean,
    /** Non-null for widgets the launcher draws itself; they have no host id and no provider. */
    val internal: InternalWidget? = null,
)

/** What the UI observes. */
data class WidgetHomeState(
    val loaded: Boolean = false,
    val items: List<WidgetItem> = emptyList(),
    /** True while a bind or configure flow is waiting on system UI. */
    val busy: Boolean = false,
    internal val restoredSetup: RestoredWidgetSetup = RestoredWidgetSetup(),
) {
    val rects: List<CellRect> get() = items.map { it.placement.rect }
}

/** One-shot results the host UI turns into snackbars. */
enum class WidgetEvent(val messageRes: Int) {
    ADDED(org.openminimal.launcher.R.string.widget_event_added),
    NO_ROOM(org.openminimal.launcher.R.string.widget_event_no_room),
    PROVIDER_MISSING(org.openminimal.launcher.R.string.widget_event_provider_missing),
    BIND_DENIED(org.openminimal.launcher.R.string.widget_event_bind_denied),
    CONFIGURE_CANCELLED(org.openminimal.launcher.R.string.widget_event_configure_cancelled),
    LAUNCH_FAILED(org.openminimal.launcher.R.string.widget_event_launch_failed),
    BUSY(org.openminimal.launcher.R.string.widget_event_busy),
    REMOVED(org.openminimal.launcher.R.string.widget_event_removed),
    MOVE_FAILED(org.openminimal.launcher.R.string.widget_event_move_failed),
    ALREADY_PLACED(org.openminimal.launcher.R.string.widget_event_already_placed),
}
