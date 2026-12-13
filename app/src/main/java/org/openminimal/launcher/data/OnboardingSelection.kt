package org.openminimal.launcher.data

import java.util.Locale

/**
 * Pure rules for the onboarding "Pick apps" selector. The selection is an ordered list of app keys: the
 * first [StockHome.DOCK_SIZE] fill the Grid dock and the rest the first page (or all become Vertical favorites).
 */
object OnboardingSelection {
    /** The pre-checked apps: the common-apps [suggested] keys that are really installed, in suggestion order. */
    fun defaults(suggested: List<String>, installed: List<AppEntry>): List<String> {
        val present = installed.asSequence().filterNot { it.isShortcut }.map { it.key }.toSet()
        return suggested.filter { it in present }.distinct()
    }

    /**
     * What the user ends up with. [custom] is null until they open the picker, so apps that finish loading
     * after the step was shown are still covered by the suggestion.
     */
    fun resolve(custom: List<String>?, defaults: List<String>, installed: List<AppEntry>): List<String> {
        val chosen = custom ?: return defaults
        val present = installed.asSequence().filterNot { it.isShortcut }.map { it.key }.toSet()
        return chosen.filter { it in present }.distinct()
    }

    /** Unchecks [key] when selected, otherwise appends it so earlier picks keep their dock slots. */
    fun toggle(selection: List<String>, key: String): List<String> =
        if (key in selection) selection - key else selection + key

    /** The picker's rows: real apps (no pinned shortcuts) whose label contains [query], ignoring case. */
    fun candidates(apps: List<AppEntry>, query: String, locale: Locale = Locale.getDefault()): List<AppEntry> =
        HiddenAppsModel.candidates(apps.filterNot { it.isShortcut }, query, locale)

    fun configured(s: LauncherSettings): Boolean =
        if (s.layoutMode == LayoutMode.GRID) s.grid.configured else s.vertical.configured

    /** Offer additions only. Re-running setup must never put removed favorites back by itself. */
    fun available(s: LauncherSettings, apps: List<AppEntry>): List<AppEntry> {
        val placed = if (s.layoutMode == LayoutMode.GRID) {
            (s.grid.pinned + s.grid.dock + s.grid.folders.values.flatMap { it.apps }).toSet()
        } else s.vertical.favoriteAppKeys().toSet()
        return apps.filter { it.profileSerial == null && !it.isPresetStore && !it.isShortcut && it.key !in placed && it.key !in s.hiddenApps }
    }

    /** Empty and untouched are distinct on first run. On later runs additions are always explicit. */
    fun finish(current: LauncherSettings, chosen: List<String>?, suggested: List<String>): LauncherSettings {
        val starters = chosen ?: if (configured(current)) emptyList() else suggested
        val seeded = when {
            current.lockHomeLayout -> current
            current.layoutMode == LayoutMode.VERTICAL -> current.withFavoritesAppended(starters).let {
                it.copy(vertical = it.vertical.copy(configured = true))
            }
            !current.grid.configured -> StockHome.seedGrid(current, starters)
            else -> starters.fold(current) { acc, key ->
                if (key in acc.grid.pinned || key in acc.grid.dock || acc.grid.folderContaining(key) != null) acc
                else {
                    val dockFree = acc.appearance.showDock && acc.grid.dock.size < minOf(StockHome.DOCK_SIZE, acc.effectiveDockMaxIcons())
                    acc.withPlacement(key, if (dockFree) Placement.GRID_DOCK else Placement.GRID_HOME)
                }
            }
        }
        return seeded.copy(onboardingCompleted = true)
    }
}
