package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetPlacement

/** A widget placement that can be carried between devices without its device-local host ID. */
data class WidgetBackupMetadata(
    /** Provider component with the profile serial suffix used by the widget host, or a built-in widget key. */
    val provider: String,
    val x: Int,
    val y: Int,
    val spanX: Int,
    val spanY: Int,
    val page: Int = 0,
    val label: String? = null,
) {
    val rect: CellRect get() = CellRect(x, y, spanX, spanY, page)
    val isVertical: Boolean get() = page == VerticalWidgets.PAGE

    companion object {
        fun fromPlacement(placement: WidgetPlacement, label: String? = null): WidgetBackupMetadata = WidgetBackupMetadata(
            provider = placement.provider,
            x = placement.rect.x,
            y = placement.rect.y,
            spanX = placement.rect.spanX,
            spanY = placement.rect.spanY,
            page = placement.rect.page,
            label = label,
        )
    }
}

data class WidgetPlacementAction(val widget: WidgetBackupMetadata, val canMoveExisting: Boolean)

/** Match exact positions first so an existing instance is never offered for two placements. */
internal fun appWidgetsToPlace(
    saved: List<WidgetBackupMetadata>,
    existing: List<WidgetPlacement>,
): List<WidgetPlacementAction> {
    val unused = existing.filterNot { InternalWidget.isInternalId(it.appWidgetId) }
        .associateBy { it.provider to it.rect }
        .toMutableMap()
    val missing = saved.filter { widget ->
        InternalWidget.fromProvider(widget.provider) == null && unused.remove(widget.provider to widget.rect) == null
    }
    val reusable = unused.values.groupingBy { it.provider to VerticalWidgets.isVertical(it) }.eachCount().toMutableMap()
    return missing.map { widget ->
        val key = widget.provider to widget.isVertical
        val count = reusable[key] ?: 0
        if (count > 0) reusable[key] = count - 1
        WidgetPlacementAction(widget, canMoveExisting = count > 0)
    }
}

/** Where one widget a backup recorded stands on this device. */
enum class RestoredWidgetStatus {
    /** Nothing of this provider is on the home: Android cannot rebind the old id, so the user sets it up with one tap. */
    NEEDS_SETUP,
    /** An instance of the provider is already there; the user moves or resizes it. */
    MOVE_EXISTING,
    /** A widget of this provider was added since the restore. */
    SET_UP,
}

data class RestoredWidgetRow(
    val action: WidgetPlacementAction,
    val status: RestoredWidgetStatus,
    /** The entry's stable id, so Settings dismisses exactly this row even when two entries look alike. */
    val entryId: Int = 0,
)

/**
 * The third-party widgets a restore could not bring back (Android forbids silently rebinding another host's
 * `appWidgetId`) and how far the user has got. The status is derived from the widgets on the home instead of
 * from the outcome of each flow, so adding one through the picker, or finishing a flow after the process died,
 * settles a row all the same: a provider that has more widgets than it had at the restore has set up that many
 * of its rows, in the order they are listed.
 */
data class RestoredWidgetSetup(
    val actions: List<WidgetPlacementAction> = emptyList(),
    /** Widgets per (provider, vertical home) when the backup was restored or last settled. */
    internal val baseline: Map<Pair<String, Boolean>, Int> = emptyMap(),
    /** Stable per-row ids so placeholders keep identity across moves and sibling dismissals. */
    internal val entryIds: List<Int> = actions.indices.map { it + 1 },
    /**
     * Built-in widgets (At a Glance, ...) whose saved position was unavailable when the backup was restored.
     * Lives with the set so Settings can keep its note across restarts, and Undo brings the previous note back.
     */
    val builtInMissed: Int = 0,
) {
    /** The first id a later restore may hand out without clashing with this set (see [WidgetStoreSnapshot]). */
    internal val nextFreeEntryId: Int get() = (entryIds.maxOrNull() ?: 0) + 1

    fun entryId(index: Int): Int = entryIds.getOrElse(index) { index + 1 }

    fun indexOfEntryId(entryId: Int): Int = actions.indices.firstOrNull { entryId(it) == entryId } ?: -1

    internal fun actionForSetup(entryId: Int): WidgetPlacementAction? =
        actions.getOrNull(indexOfEntryId(entryId))?.takeUnless { it.canMoveExisting }

    fun rows(current: List<WidgetPlacement>): List<RestoredWidgetRow> {
        val hosted = current.filterNot { InternalWidget.isInternalId(it.appWidgetId) }
        val now = countByKey(hosted)
        val remainingSetUps = baseline.keys.plus(now.keys).associateWith { key ->
            ((now[key] ?: 0) - (baseline[key] ?: 0)).coerceAtLeast(0)
        }.toMutableMap()
        val statuses = Array(actions.size) { index ->
            if (actions[index].canMoveExisting) RestoredWidgetStatus.MOVE_EXISTING else RestoredWidgetStatus.NEEDS_SETUP
        }
        val available = hosted.toMutableList()

        // Match exact rects first, then same origin (e.g. provider clamped span on this device), so setting up
        // one of two placeholders for the same provider replaces that placeholder rather than an earlier one.
        fun settleMatching(predicate: (WidgetBackupMetadata, WidgetPlacement) -> Boolean) {
            for (index in actions.indices) {
                if (statuses[index] != RestoredWidgetStatus.NEEDS_SETUP) continue
                val widget = actions[index].widget
                val key = widget.provider to widget.isVertical
                val left = remainingSetUps[key] ?: 0
                if (left <= 0) continue
                val match = available.indexOfFirst { predicate(widget, it) }
                if (match >= 0) {
                    available.removeAt(match)
                    remainingSetUps[key] = left - 1
                    statuses[index] = RestoredWidgetStatus.SET_UP
                }
            }
        }

        settleMatching { widget, placement -> placement.provider == widget.provider && placement.rect == widget.rect }
        settleMatching { widget, placement ->
            placement.provider == widget.provider &&
                placement.rect.page == widget.page &&
                placement.rect.x == widget.x &&
                placement.rect.y == widget.y
        }
        // Any widget added at another spot (or through the picker) settles the earliest waiting row.
        for (index in actions.indices) {
            if (statuses[index] != RestoredWidgetStatus.NEEDS_SETUP) continue
            val widget = actions[index].widget
            val key = widget.provider to widget.isVertical
            val left = remainingSetUps[key] ?: 0
            if (left > 0) {
                remainingSetUps[key] = left - 1
                statuses[index] = RestoredWidgetStatus.SET_UP
            }
        }
        return actions.mapIndexed { index, action -> RestoredWidgetRow(action, statuses[index], entryId(index)) }
    }

    /** Rows still waiting for the user: the count the restore message and the list header show. */
    fun pendingCount(current: List<WidgetPlacement>): Int = rows(current).count { it.status != RestoredWidgetStatus.SET_UP }

    /** A setup can land in a different cell; credit that instance to the entry the user picked. */
    internal fun settleEntry(entryId: Int, placement: WidgetPlacement): RestoredWidgetSetup {
        val widget = actionForSetup(entryId)?.widget ?: return this
        if (widget.provider != placement.provider || widget.isVertical != VerticalWidgets.isVertical(placement)) return this
        return dismissedById(entryId).adjustBaseline(widget.provider, widget.isVertical, +1)
    }

    /**
     * Prunes rows already satisfied by [current] (`SET_UP`) and advances [baseline] for any remaining
     * rows of the same `(provider, isVertical)` key so settled entries stay gone across restarts and
     * subsequent removals without resurrecting as placeholders.
     */
    fun settle(current: List<WidgetPlacement>): RestoredWidgetSetup {
        if (actions.isEmpty()) return this
        val evaluated = rows(current)
        if (evaluated.none { it.status == RestoredWidgetStatus.SET_UP }) return this
        val keptActions = ArrayList<WidgetPlacementAction>(actions.size)
        val keptEntryIds = ArrayList<Int>(actions.size)
        val settledByKey = HashMap<Pair<String, Boolean>, Int>()
        evaluated.forEachIndexed { index, row ->
            if (row.status == RestoredWidgetStatus.SET_UP) {
                val key = row.action.widget.provider to row.action.widget.isVertical
                settledByKey[key] = (settledByKey[key] ?: 0) + 1
            } else {
                keptActions += row.action
                keptEntryIds += entryId(index)
            }
        }
        if (keptActions.isEmpty()) return RestoredWidgetSetup(builtInMissed = builtInMissed)
        val remainingKeys = keptActions.mapTo(HashSet()) { it.widget.provider to it.widget.isVertical }
        val nextBaseline = buildMap {
            for (key in remainingKeys) {
                val count = (baseline[key] ?: 0) + (settledByKey[key] ?: 0)
                if (count > 0) put(key, count)
            }
        }
        return RestoredWidgetSetup(actions = keptActions, baseline = nextBaseline, entryIds = keptEntryIds, builtInMissed = builtInMissed)
    }

    /**
     * Lowers [baseline] to match [current] after hosted widgets are removed so a remaining placeholder
     * of that provider still settles the next time the user sets it up.
     */
    fun clampBaseline(current: List<WidgetPlacement>): RestoredWidgetSetup {
        if (baseline.isEmpty()) return this
        val now = countByKey(current)
        var changed = false
        val next = buildMap {
            for ((key, count) in baseline) {
                val clamped = minOf(count, now[key] ?: 0)
                if (clamped != count) changed = true
                if (clamped > 0) put(key, clamped)
            }
        }
        return if (changed) copy(baseline = next) else this
    }

    /** Adjusts the baseline for `(provider, vertical)` by [delta] when an undone widget removal comes back. */
    fun adjustBaseline(provider: String, vertical: Boolean, delta: Int): RestoredWidgetSetup {
        if (delta == 0) return this
        val key = provider to vertical
        if (actions.none { it.widget.provider == provider && it.widget.isVertical == vertical }) return this
        val current = baseline[key] ?: 0
        val updated = (current + delta).coerceAtLeast(0)
        if (updated == current) return this
        val next = baseline.toMutableMap()
        if (updated == 0) next.remove(key) else next[key] = updated
        return copy(baseline = next)
    }

    /** Stops listing [action] (the user does not want that widget back). */
    fun dismissed(action: WidgetPlacementAction): RestoredWidgetSetup = dismissedAt(actions.indexOf(action))

    /** Stops listing the entry with stable [entryId]. */
    fun dismissedById(entryId: Int): RestoredWidgetSetup = dismissedAt(indexOfEntryId(entryId))

    private fun dismissedAt(index: Int): RestoredWidgetSetup {
        if (index !in actions.indices) return this
        val nextActions = actions.toMutableList().apply { removeAt(index) }
        if (nextActions.isEmpty()) return RestoredWidgetSetup(builtInMissed = builtInMissed)
        val nextIds = actions.indices.filter { it != index }.map { entryId(it) }
        val remainingKeys = nextActions.mapTo(HashSet()) { it.widget.provider to it.widget.isVertical }
        val nextBaseline = baseline.filterKeys { it in remainingKeys }
        return copy(actions = nextActions, baseline = nextBaseline, entryIds = nextIds)
    }

    /** Moves [action] to [rect], keeping its stable entry id so drag/settle continuity stays intact. */
    fun moved(action: WidgetPlacementAction, rect: CellRect): RestoredWidgetSetup = movedAt(actions.indexOf(action), rect)

    /** Moves the entry with stable [entryId] to [rect]. */
    fun movedById(entryId: Int, rect: CellRect): RestoredWidgetSetup = movedAt(indexOfEntryId(entryId), rect)

    private fun movedAt(index: Int, rect: CellRect): RestoredWidgetSetup {
        if (index !in actions.indices) return this
        val action = actions[index]
        val updated = action.copy(
            widget = action.widget.copy(x = rect.x, y = rect.y, spanX = rect.spanX, spanY = rect.spanY, page = rect.page),
        )
        if (updated == action) return this
        return copy(actions = actions.toMutableList().apply { set(index, updated) })
    }

    /** Updates saved Classic positions with the workspace page order, leaving Vertical entries untouched. */
    fun remapClassicPages(remap: (Int) -> Int): RestoredWidgetSetup {
        var changed = false
        val mapped = actions.map { action ->
            if (action.widget.isVertical) {
                action
            } else {
                val nextPage = remap(action.widget.page)
                // Legacy Classic icons may use the last index. It must not turn a Classic restore action into a Vertical one.
                if (nextPage == action.widget.page || nextPage == VerticalWidgets.PAGE) {
                    action
                } else {
                    changed = true
                    action.copy(widget = action.widget.copy(page = nextPage))
                }
            }
        }
        return if (changed) copy(actions = mapped) else this
    }

    companion object {
        /**
         * Taken at the moment of the restore, before the user adds anything. Entry ids count up from
         * [firstEntryId], which the caller keeps above every id an earlier restore handed out, so a stale
         * id held by the UI can never name a different entry of this set.
         */
        fun of(saved: List<WidgetBackupMetadata>, existing: List<WidgetPlacement>, firstEntryId: Int = 1): RestoredWidgetSetup {
            val pending = appWidgetsToPlace(saved, existing)
            if (pending.isEmpty()) return RestoredWidgetSetup()
            val pendingKeys = pending.mapTo(HashSet()) { it.widget.provider to it.widget.isVertical }
            return RestoredWidgetSetup(
                actions = pending,
                baseline = countByKey(existing).filterKeys { it in pendingKeys },
                entryIds = pending.indices.map { firstEntryId + it },
            )
        }

        private fun countByKey(placements: List<WidgetPlacement>): Map<Pair<String, Boolean>, Int> =
            placements.filterNot { InternalWidget.isInternalId(it.appWidgetId) }
                .groupingBy { it.provider to VerticalWidgets.isVertical(it) }.eachCount()
    }
}
