package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect

/** Returns the folder containing [appKey], optionally filtered to home grid (`false`) or dock (`true`). */
fun GridLayoutState.folderContaining(appKey: String, inDock: Boolean? = null): HomeFolder? {
    for (folder in folders.values) {
        if (appKey !in folder.apps) continue
        val key = folder.key
        when (inDock) {
            null -> if (key in pinned || key in dock) return folder
            false -> if (key in pinned) return folder
            true -> if (key in dock) return folder
        }
    }
    return null
}

/**
 * Removes [appKey] from any folder in this grid, dissolving a 1-app folder back into its sole
 * remaining app at the folder's cell or dock slot. Preserves already-resolved grid cells when passed.
 */
internal fun GridLayoutState.removingAppFromFolders(
    appKey: String,
    resolvedCells: Map<String, GridCell>? = null,
    maxDock: Int = GridLayoutState.MAX_DOCK,
): GridLayoutState {
    val updatedFolders = folders.mapValues { (_, folder) ->
        if (appKey in folder.apps) folder.copy(apps = folder.apps.filterNot { it == appKey })
        else folder
    }
    val baseCells = resolvedCells ?: cells
    return copy(folders = updatedFolders, cells = baseCells).normalized(maxDock)
}

/**
 * Creates a folder on the cell or dock slot currently holding [targetKey], containing `[targetKey, draggedKey]`.
 * If [targetKey] is already a folder, [draggedKey] is added to it instead.
 * [draggedKey] may come from the home grid, the dock, another folder, or the drawer.
 */
fun LauncherSettings.withFolderCreated(
    targetKey: String,
    draggedKey: String,
    context: GridContext,
    defaultName: String = HomeFolder.DEFAULT_NAME,
): LauncherSettings {
    if (targetKey == draggedKey || draggedKey.isEmpty() || HomeFolder.isFolderKey(draggedKey)) return this
    if (HomeFolder.isFolderKey(targetKey)) {
        val folderId = HomeFolder.idFromKey(targetKey) ?: return this
        return withAppAddedToFolder(folderId, draggedKey, context)
    }
    val targetInHome = targetKey in grid.pinned
    val targetInDock = targetKey in grid.dock
    if (!targetInHome && !targetInDock) return this

    val maxDock = effectiveDockMaxIcons()
    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val detached = grid.removingAppFromFolders(draggedKey, resolved, maxDock = maxDock)

    val newId = HomeFolder.nextId(detached.folders.keys)
    val folderKey = HomeFolder.keyFor(newId)
    val folder = HomeFolder(id = newId, name = HomeFolder.sanitizeName(defaultName), apps = listOf(targetKey, draggedKey))

    val cells = LinkedHashMap(detached.cells).apply { remove(draggedKey) }
    var pinned = detached.pinned.filter { it != draggedKey }.toMutableList()
    var dock = detached.dock.filter { it != draggedKey }.toMutableList()

    if (targetInHome) {
        val targetCell = resolved[targetKey] ?: cells[targetKey] ?: return this
        val idx = pinned.indexOf(targetKey)
        if (idx >= 0) pinned[idx] = folderKey else pinned.add(folderKey)
        cells.remove(targetKey)
        cells[folderKey] = targetCell
    } else {
        val idx = dock.indexOf(targetKey)
        if (idx >= 0) dock[idx] = folderKey else return this
    }

    val finalPinned = ClassicPlacement.visualOrder(pinned, cells)
    return copy(
        grid = detached.copy(
            pinned = finalPinned,
            dock = dock,
            cells = cells,
            folders = detached.folders + (newId to folder),
            configured = true,
        ).normalized(maxDock),
    )
}

/**
 * Adds [appKey] to existing folder [folderId]. Removes [appKey] from its previous home cell,
 * dock slot, or other folder while keeping every other placed icon in its exact cell.
 */
fun LauncherSettings.withAppAddedToFolder(
    folderId: String,
    appKey: String,
    context: GridContext,
): LauncherSettings {
    val targetFolder = grid.folders[folderId] ?: return this
    if (appKey.isEmpty() || HomeFolder.isFolderKey(appKey) || appKey in targetFolder.apps) return this

    val maxDock = effectiveDockMaxIcons()
    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val detached = grid.removingAppFromFolders(appKey, resolved, maxDock = maxDock)
    val updatedTarget = detached.folders[folderId] ?: return this

    val cells = LinkedHashMap(detached.cells).apply { remove(appKey) }
    val pinned = detached.pinned.filter { it != appKey }
    val dock = detached.dock.filter { it != appKey }
    val newFolders = detached.folders + (folderId to updatedTarget.copy(apps = updatedTarget.apps + appKey))

    return copy(
        grid = detached.copy(
            pinned = ClassicPlacement.visualOrder(pinned, cells),
            dock = dock,
            cells = cells,
            folders = newFolders,
            configured = true,
        ).normalized(maxDock),
    )
}

/** Moves [appKey] inside folder [folderId] to [toIndex]. */
fun LauncherSettings.withFolderAppReordered(folderId: String, appKey: String, toIndex: Int): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    val from = folder.apps.indexOf(appKey)
    if (from < 0) return this
    val target = toIndex.coerceIn(0, folder.apps.lastIndex)
    if (target == from) return this
    val reordered = folder.apps.toMutableList().apply {
        removeAt(from)
        add(target, appKey)
    }
    return copy(
        grid = grid.copy(
            folders = grid.folders + (folderId to folder.copy(apps = reordered)),
            configured = true,
        ),
    )
}

/** Moves [appKey] inside folder [folderId] by [offset] positions (clamped). */
fun LauncherSettings.withFolderAppMoved(folderId: String, appKey: String, offset: Int): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    val moved = Favorites.move(folder.apps, appKey, offset)
    if (moved == folder.apps) return this
    return copy(
        grid = grid.copy(
            folders = grid.folders + (folderId to folder.copy(apps = moved)),
            configured = true,
        ),
    )
}

/**
 * Drops [appKey] dragged out of folder [folderId] onto [target] on the home grid.
 * Vacant cells place [appKey] there; another existing folder absorbs [appKey].
 * If [folderId] only has 1 app left, it dissolves back into that app at the folder's cell/dock slot.
 */
fun LauncherSettings.withFolderAppDroppedToGrid(
    folderId: String,
    appKey: String,
    target: GridCell,
    context: GridContext,
): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    if (appKey !in folder.apps) return this
    if (!ClassicPlacement.isLandable(target, context.columns, context.blocked, context.rows)) return this

    val current = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val occupant = current.entries.firstOrNull { it.value == target }?.key
    if (occupant != null) {
        val targetFolderId = HomeFolder.idFromKey(occupant) ?: return this
        if (targetFolderId == folderId) return this
        return withAppAddedToFolder(targetFolderId, appKey, context)
    }

    val maxDock = effectiveDockMaxIcons()
    val detached = grid.removingAppFromFolders(appKey, current, maxDock = maxDock)
    val cells = LinkedHashMap(detached.cells).apply { this[appKey] = target }
    val pinned = ClassicPlacement.visualOrder(detached.pinned + appKey, cells)
    return copy(
        grid = detached.copy(
            pinned = pinned,
            cells = cells,
            configured = true,
        ).normalized(maxDock),
    )
}

/**
 * Drops [appKey] dragged out of folder [folderId] onto the dock at [index].
 * Refuses when the dock is full and [replace] is false, or when trying to replace the origin folder itself.
 */
fun LauncherSettings.withFolderAppDroppedToDock(
    folderId: String,
    appKey: String,
    index: Int,
    replace: Boolean,
    context: GridContext,
): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    if (appKey !in folder.apps) return this
    val dockSlot = grid.dock.indexOf(folder.key)
    if (replace && dockSlot == index) return this
    val maxDock = effectiveDockMaxIcons()
    if (grid.dock.size >= maxDock && !replace) return this

    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val detached = grid.removingAppFromFolders(appKey, resolved, maxDock = maxDock)
    return copy(grid = detached).withDockDrop(appKey, index, replace, context)
}

/**
 * Accessibility / non-drag action: moves [appKey] out of folder [folderId] to the nearest free cell
 * on the home grid (starting on the folder's page, or page 0 if the folder is in the dock).
 */
fun LauncherSettings.withAppMovedOutOfFolder(
    folderId: String,
    appKey: String,
    context: GridContext,
): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    if (appKey !in folder.apps) return this
    val maxDock = effectiveDockMaxIcons()
    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val preferredPage = resolved[folder.key]?.page ?: 0
    val detached = grid.removingAppFromFolders(appKey, resolved, maxDock = maxDock)
    val freeCell = firstFreeGridCell(
        columns = context.columns,
        rows = context.rows,
        startPage = preferredPage,
        taken = detached.cells.values.toSet(),
        blocked = context.blocked,
    ) ?: return this
    val cells = LinkedHashMap(detached.cells).apply { this[appKey] = freeCell }
    return copy(
        grid = detached.copy(
            pinned = ClassicPlacement.visualOrder(detached.pinned + appKey, cells),
            cells = cells,
            configured = true,
        ).normalized(maxDock),
    )
}

/** Renames folder [folderId]. A blank name falls back to [defaultName], the localized "Folder". */
fun LauncherSettings.withFolderRenamed(
    folderId: String,
    name: String,
    defaultName: String = HomeFolder.DEFAULT_NAME,
): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    val sanitized = HomeFolder.sanitizeName(name, defaultName)
    if (sanitized == folder.name) return this
    return copy(
        grid = grid.copy(
            folders = grid.folders + (folderId to folder.copy(name = sanitized)),
            configured = true,
        ),
    )
}

/** Which classic surface [folderId] sits on, for undo messages when removing it. */
internal fun GridLayoutState.folderRemovalPlacement(folderId: String): Placement =
    if (HomeFolder.keyFor(folderId) in dock) Placement.GRID_DOCK else Placement.GRID_HOME

/**
 * Dissolves folder [folderId]: the first app takes the folder's home cell or dock slot, and the
 * remaining apps are placed into free cells on the home grid without moving any existing items.
 */
fun LauncherSettings.withFolderRemoved(folderId: String, context: GridContext): LauncherSettings {
    val folder = grid.folders[folderId] ?: return this
    val fKey = folder.key
    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val apps = folder.apps.filter { !HomeFolder.isFolderKey(it) }
    val remainingFolders = grid.folders - folderId

    val maxDock = effectiveDockMaxIcons()
    if (apps.isEmpty()) {
        return copy(
            grid = grid.copy(
                pinned = grid.pinned.filter { it != fKey },
                dock = grid.dock.filter { it != fKey },
                cells = resolved - fKey,
                folders = remainingFolders,
                configured = true,
            ).normalized(maxDock),
        )
    }

    val cells = LinkedHashMap(resolved)
    val pinned = grid.pinned.toMutableList()
    val dock = grid.dock.toMutableList()
    val first = apps.first()
    val rest = apps.drop(1)
    var startPage = 0

    if (fKey in pinned) {
        val folderCell = cells.remove(fKey)
        startPage = folderCell?.page ?: 0
        val idx = pinned.indexOf(fKey)
        if (first !in pinned && first !in dock) {
            pinned[idx] = first
            if (folderCell != null) cells[first] = folderCell
        } else {
            pinned.removeAt(idx)
        }
    } else if (fKey in dock) {
        val idx = dock.indexOf(fKey)
        if (first !in dock && first !in pinned) {
            dock[idx] = first
        } else {
            dock.removeAt(idx)
        }
    }

    val taken = cells.values.toHashSet()
    for (extra in rest) {
        if (extra in pinned || extra in dock) continue
        val freeCell = firstFreeGridCell(context.columns, context.rows, startPage, taken, context.blocked)
            ?: firstFreeGridCell(context.columns, context.rows, 0, taken, context.blocked)
            ?: break
        taken += freeCell
        pinned += extra
        cells[extra] = freeCell
    }

    return copy(
        grid = grid.copy(
            pinned = ClassicPlacement.visualOrder(pinned, cells),
            dock = dock,
            cells = cells,
            folders = remainingFolders,
            configured = true,
        ).normalized(maxDock),
    )
}

private fun firstFreeGridCell(
    columns: Int,
    rows: Int,
    startPage: Int,
    taken: Set<GridCell>,
    blocked: Collection<CellRect>,
): GridCell? {
    if (columns < 1 || rows < 1) return null
    val initial = startPage.coerceIn(0, ClassicPlacement.MAX_PAGE)
    for (page in initial..ClassicPlacement.MAX_PAGE) {
        ClassicPlacement.firstFreeOnPage(columns, rows, page, taken, blocked)?.let { return it }
    }
    for (page in 0 until initial) {
        ClassicPlacement.firstFreeOnPage(columns, rows, page, taken, blocked)?.let { return it }
    }
    return null
}
