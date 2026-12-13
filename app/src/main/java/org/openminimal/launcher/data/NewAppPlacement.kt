package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets

/** A package that Android just reported as newly installed, in the profile with [profileSerial] (null: the personal one). */
data class AddedPackage(val packageName: String, val profileSerial: Long?)

/**
 * Pixel Launcher's "Add app icons to Home screen": what a fresh install does to the Classic grid.
 * Pure rules, so the decisions are unit-testable; [AppRepository] reports the installs and the
 * view model applies [withNewApps].
 */
object NewAppPlacement {
    /**
     * The launcher entries that are new installs. [previousKeys] is every key seen by the previous load; an
     * empty set means no load happened yet, which never counts as an install. An update or a re-enabled app
     * keeps its key (it was in the previous load) and so is never new, even when Android reported its
     * package as added. Only the first activity of a package is taken, as Launcher3 does.
     */
    fun newKeys(previousKeys: Set<String>, current: List<AppEntry>, added: Collection<AddedPackage>): List<String> {
        if (previousKeys.isEmpty() || added.isEmpty()) return emptyList()
        val wanted = added.toHashSet()
        val seen = HashSet<AddedPackage>()
        val result = ArrayList<String>()
        for (entry in current) {
            if (entry.key in previousKeys) continue
            val id = AddedPackage(entry.packageName, entry.profileSerial)
            if (id in wanted && seen.add(id)) result += entry.key
        }
        return result
    }

    /**
     * Whether [settings] want [key] on the home. Off for the Vertical layout (its favorites are curated), before
     * the grid was seeded or edited (first-run seeding owns it then), for hidden apps, for apps already on the
     * home or dock or in a folder, and for private-space apps ([privateSerials]), which must not surface by themselves.
     */
    fun wants(settings: LauncherSettings, key: String, privateSerials: Set<Long>): Boolean {
        val grid = settings.grid
        if (!settings.onboardingCompleted || settings.layoutMode != LayoutMode.GRID || !grid.addNewApps || !grid.configured) {
            return false
        }
        if (key in settings.hiddenApps || key in grid.pinned || key in grid.dock) return false
        if (grid.folders.values.any { key in it.apps }) return false
        val serial = AppProfileKey.decode(key)?.serial
        return serial == null || serial !in privateSerials
    }

    /**
     * The cell for a new icon: the first free cell of the last page, or the first cell of a new page when that
     * page is full. Null when every page is used up (the page before the vertical widget page is the last one).
     */
    fun targetCell(
        resolved: Map<String, GridCell>,
        columns: Int,
        rows: Int,
        blocked: Collection<CellRect>,
        keptPages: Set<Int> = emptySet(),
    ): GridCell? {
        val last = maxOf(ClassicPlacement.pageCount(resolved, blocked) - 1, keptPages.maxOrNull() ?: 0)
        ClassicPlacement.firstFreeOnPage(columns, rows, last, resolved.values, blocked)?.let { return it }
        val next = last + 1
        return if (next < VerticalWidgets.PAGE) GridCell(0, 0, next) else null
    }

    /** [settings] with each wanted key of [keys] pinned to the home at its [targetCell]; the rest is untouched. */
    fun withNewApps(
        settings: LauncherSettings,
        keys: List<String>,
        privateSerials: Set<Long>,
        columns: Int,
        rows: Int,
        blocked: Collection<CellRect>,
    ): LauncherSettings {
        if (settings.lockHomeLayout) return settings
        var current = settings
        for (key in keys) {
            if (!wants(current, key, privateSerials)) continue
            val grid = current.grid
            val resolved = ClassicPlacement.resolve(columns, grid.pinned, grid.cells, blocked, rows)
            val target = targetCell(resolved, columns, rows, blocked, grid.keptPages) ?: continue
            val cells = LinkedHashMap(resolved).also { it[key] = target }
            current = current.copy(
                grid = grid.copy(pinned = ClassicPlacement.visualOrder(grid.pinned + key, cells), cells = cells),
            )
        }
        return current
    }
}
