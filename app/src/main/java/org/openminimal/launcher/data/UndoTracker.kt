package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget

/** Snapshot held for single-level undo of a major or destructive launcher change. */
data class UndoSnapshot(
    val token: Long,
    val settings: LauncherSettings,
    val launchCounts: Map<String, Int>? = null,
    val presets: List<StylePreset>? = null,
    /** Widget rects (by host id) to restore with the settings, so undoing a grid change also widens widgets back. */
    val widgetRects: Map<Int, CellRect>? = null,
    /** Built-in widgets changed by backup restore; null values mark widgets that undo removes. */
    val restoredInternalWidgetRects: Map<InternalWidget, CellRect?>? = null,
    /** Pending restored-widget setup captured before a backup restore so Undo restores it. */
    val previousRestoredWidgetSetup: RestoredWidgetSetup? = null,
)

/**
 * Single-level undo slot for destructive or large launcher edits (applying a preset,
 * resetting a section, removing an app from home/dock/favorites, hiding an app, or restoring a backup).
 */
class UndoTracker {
    private var nextToken = 0L

    var current: UndoSnapshot? = null
        private set

    /** Records [previous] if [updated] actually differs, returning the undo token or null when unchanged. */
    fun recordIfChanged(
        previous: LauncherSettings,
        updated: LauncherSettings,
        previousLaunchCounts: Map<String, Int>? = null,
        previousPresets: List<StylePreset>? = null,
        previousWidgetRects: Map<Int, CellRect>? = null,
    ): Long? {
        if (previous == updated && previousLaunchCounts == null && previousPresets == null) return null
        val token = ++nextToken
        current = UndoSnapshot(
            token = token,
            settings = previous,
            launchCounts = previousLaunchCounts,
            presets = previousPresets,
            widgetRects = previousWidgetRects,
        )
        return token
    }

    /** Records [previous] unconditionally and returns its undo token. */
    fun record(
        previous: LauncherSettings,
        previousLaunchCounts: Map<String, Int>? = null,
        previousPresets: List<StylePreset>? = null,
        previousInternalWidgetRects: Map<InternalWidget, CellRect?>? = null,
        previousRestoredWidgetSetup: RestoredWidgetSetup? = null,
    ): Long {
        val token = ++nextToken
        current = UndoSnapshot(
            token = token,
            settings = previous,
            launchCounts = previousLaunchCounts,
            presets = previousPresets,
            restoredInternalWidgetRects = previousInternalWidgetRects,
            previousRestoredWidgetSetup = previousRestoredWidgetSetup,
        )
        return token
    }

    /** Consumes the snapshot matching [token] (or the latest snapshot when [token] is null). */
    fun consume(token: Long? = null): UndoSnapshot? {
        val snapshot = current ?: return null
        if (token != null && snapshot.token != token) return null
        current = null
        return snapshot
    }

    fun clear() {
        current = null
    }

    internal fun remapClassicPages(token: Long, remap: ClassicPlacement.PageRemap, context: GridContext) {
        val snapshot = current?.takeIf { it.token == token && it.previousRestoredWidgetSetup == null } ?: return
        val grid = snapshot.settings.grid
        val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
        current = snapshot.copy(
            settings = snapshot.settings.copy(grid = remap.applyTo(grid, resolved)),
            widgetRects = snapshot.widgetRects?.mapValues { (_, rect) -> remap.rect(rect) },
        )
    }

    internal fun forgetGalleryIcons(keys: (String) -> Boolean) {
        current = current?.let { snapshot ->
            snapshot.copy(settings = snapshot.settings.copy(
                appOverrides = snapshot.settings.appOverrides.withoutGalleryIcons(keys),
            ))
        }
    }

    internal fun removePackage(packageRemoval: RemovedPackage) {
        current = current?.let { snapshot ->
            snapshot.copy(
                settings = packageRemoval.clean(snapshot.settings),
                launchCounts = snapshot.launchCounts?.filterKeys { !packageRemoval.owns(it) },
            )
        }
    }
}
