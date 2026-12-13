package org.openminimal.launcher.data

/** A confirmed uninstall in a specific profile, independent of the current app-list snapshot. */
internal data class RemovedPackage(val packageName: String, val profileSerial: Long?) {
    fun owns(key: String): Boolean {
        PinnedShortcutKey.decode(key)?.let { return it.packageName == packageName && it.serial == profileSerial }
        val app = AppProfileKey.decode(key) ?: return false
        return app.component.substringBefore('/') == packageName && app.serial == profileSerial
    }

    fun clean(settings: LauncherSettings): LauncherSettings = with(settings) {
        copy(
            grid = grid.copy(
                pinned = grid.pinned.filterNot(::owns),
                dock = grid.dock.filterNot(::owns),
                cells = grid.cells.filterKeys { !owns(it) },
                folders = grid.folders.mapValues { (_, folder) -> folder.copy(apps = folder.apps.filterNot(::owns)) },
            ),
            vertical = vertical.filteredFavoriteApps { !owns(it) },
            hiddenApps = hiddenApps.filterNot(::owns),
            appOverrides = appOverrides.filterKeys { !owns(it) },
            focus = focus.copy(apps = focus.apps.filterKeys { !owns(it) }),
            pinnedShortcuts = pinnedShortcuts.filterKeys { !owns(it) },
        ).normalized()
    }
}
