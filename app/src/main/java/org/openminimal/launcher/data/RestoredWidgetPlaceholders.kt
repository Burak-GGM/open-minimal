package org.openminimal.launcher.data

import androidx.compose.runtime.Immutable
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetPlacement

/**
 * A restored third-party widget shown directly on the home screen as a pending placeholder card
 * (modelled on Launcher3's `PendingAppWidgetHostView`) until the user taps it to grant bind
 * consent and configure it, or removes it to dismiss the restore entry.
 */
@Immutable
internal data class RestoredWidgetPlaceholder(
    /** Stable per-entry id within the active [RestoredWidgetSetup], distinct from host widget ids. */
    val id: Int,
    val action: WidgetPlacementAction,
) {
    val widget: WidgetBackupMetadata get() = action.widget
    val rect: CellRect get() = action.widget.rect
    val provider: String get() = action.widget.provider
}

/**
 * Pure placement and collision rules deciding which restored widget rows appear as home-screen
 * placeholder cards and which stay in Settings only.
 */
internal object RestoredWidgetPlaceholders {

    /**
     * Resolves Classic grid placeholders from [setup].
     *
     * A row becomes a home placeholder only when:
     * - its status is [RestoredWidgetStatus.NEEDS_SETUP] (not already set up or reusing an existing instance),
     * - it belongs to a Classic page (`0 until VerticalWidgets.PAGE`),
     * - its saved [CellRect] fits inside `[columns] x [rows]`, and
     * - none of its cells overlap an in-bounds real widget, a valid stored icon cell for a currently
     *   pinned item, or an earlier accepted placeholder.
     *
     * Rows whose original cells are occupied or out of bounds are omitted here and remain available as
     * Settings setup cards.
     */
    fun classicPlaceholders(
        setup: RestoredWidgetSetup,
        currentPlacements: List<WidgetPlacement>,
        columns: Int,
        rows: Int,
        pinnedKeys: Collection<String>,
        storedIconCells: Map<String, GridCell>,
    ): List<RestoredWidgetPlaceholder> {
        if (columns < 1 || rows < 1 || setup.actions.isEmpty()) return emptyList()
        val statusRows = setup.rows(currentPlacements)
        val realWidgets = currentPlacements
            .filterNot(VerticalWidgets::isVertical)
            .map { it.rect }
            .filter { WidgetGrid.inBounds(it, columns, rows) }
        val occupiedIcons = occupiedStoredIconRects(columns, rows, pinnedKeys, storedIconCells, realWidgets)
        val occupied = ArrayList<CellRect>(realWidgets.size + occupiedIcons.size + statusRows.size)
        occupied += realWidgets
        occupied += occupiedIcons
        val placed = ArrayList<RestoredWidgetPlaceholder>()
        statusRows.forEachIndexed { index, row ->
            if (row.status != RestoredWidgetStatus.NEEDS_SETUP) return@forEachIndexed
            val widget = row.action.widget
            if (widget.isVertical) return@forEachIndexed
            val rect = widget.rect
            if (rect.page !in 0 until VerticalWidgets.PAGE) return@forEachIndexed
            if (!WidgetGrid.canPlace(rect, columns, occupied, rows)) return@forEachIndexed
            occupied += rect
            placed += RestoredWidgetPlaceholder(id = setup.entryId(index), action = row.action)
        }
        return placed
    }

    /**
     * Resolves placeholders for the Vertical home's widget area, ordered by their saved vertical row (`y`).
     *
     * Only [RestoredWidgetStatus.NEEDS_SETUP] vertical entries that fit within [VerticalWidgets.MAX_STACK_ROWS]
     * alongside existing vertical widgets and earlier accepted placeholders are returned; overflowing rows stay
     * in Settings only.
     */
    fun verticalPlaceholders(
        setup: RestoredWidgetSetup,
        currentPlacements: List<WidgetPlacement>,
    ): List<RestoredWidgetPlaceholder> {
        if (setup.actions.isEmpty()) return emptyList()
        val statusRows = setup.rows(currentPlacements)
        var usedRows = VerticalWidgets.ordered(currentPlacements).sumOf { VerticalWidgets.clampSpan(it.rect.spanY) }
        val candidates = statusRows.mapIndexedNotNull { index, row ->
            if (row.status == RestoredWidgetStatus.NEEDS_SETUP && row.action.widget.isVertical) {
                index to row.action
            } else {
                null
            }
        }.sortedBy { it.second.widget.y }
        val placed = ArrayList<RestoredWidgetPlaceholder>()
        for ((index, action) in candidates) {
            val spanY = VerticalWidgets.clampSpan(action.widget.spanY)
            if (usedRows + spanY > VerticalWidgets.MAX_STACK_ROWS) continue
            usedRows += spanY
            placed += RestoredWidgetPlaceholder(id = setup.entryId(index), action = action)
        }
        return placed
    }

    /** Extracts `(packageName, profileSerial)` from a widget provider key for matching installed apps. */
    fun providerPackageAndSerial(provider: String): Pair<String, Long?>? {
        val decoded = AppProfileKey.decode(provider) ?: return null
        val pkg = decoded.component.substringBefore('/').takeIf { it.isNotEmpty() } ?: return null
        return pkg to decoded.serial
    }

    /** Human-readable fallback label when the provider is not installed or declares no label. */
    fun fallbackLabel(widget: WidgetBackupMetadata): String {
        val stored = widget.label?.trim()?.takeIf { it.isNotEmpty() }
        if (stored != null) return stored
        val component = AppProfileKey.decode(widget.provider)?.component ?: widget.provider
        val cls = component.substringAfter('/', missingDelimiterValue = "").removePrefix(".")
        return cls.substringAfterLast('.').takeIf { it.isNotEmpty() } ?: component
    }

    private fun occupiedStoredIconRects(
        columns: Int,
        rows: Int,
        pinnedKeys: Collection<String>,
        storedIconCells: Map<String, GridCell>,
        realWidgets: List<CellRect>,
    ): List<CellRect> {
        val seen = HashSet<GridCell>()
        val result = ArrayList<CellRect>()
        for (key in pinnedKeys) {
            val raw = storedIconCells[key] ?: continue
            val wrapped = ClassicPlacement.wrap(raw, rows)
            if (ClassicPlacement.isLandable(wrapped, columns, realWidgets, rows) && seen.add(wrapped)) {
                result += CellRect(wrapped.x, wrapped.y, 1, 1, wrapped.page)
            }
        }
        return result
    }
}
