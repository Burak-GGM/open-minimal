package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect

/** Pure favorite-list helpers. */
object Favorites {
    fun add(list: List<String>, key: String): List<String> =
        if (key in list) list else list + key

    fun remove(list: List<String>, key: String): List<String> = list.filterNot { it == key }

    /** Moves [key] by [offset] positions (negative = earlier), clamped to the list bounds. */
    fun move(list: List<String>, key: String, offset: Int): List<String> {
        val from = list.indexOf(key)
        if (from < 0) return list
        val to = (from + offset).coerceIn(0, list.lastIndex)
        if (to == from) return list
        return list.toMutableList().apply {
            removeAt(from)
            add(to, key)
        }
    }
}

/**
 * First-time seeding between layouts. The first time the user switches to a layout that was never
 * configured, it is seeded once from the layout they were using; afterwards the two diverge.
 */
object LayoutSeeding {
    const val VERTICAL_SEED_LIMIT = 8
    const val DEFAULT_DOCK_SIZE = 4

    fun verticalFrom(grid: GridLayoutState, base: VerticalLayoutState): VerticalLayoutState {
        val dockApps = expandFolderKeys(grid.dock, grid.folders)
        val homeApps = expandFolderKeys(grid.pinned, grid.folders)
        val keys = (dockApps + homeApps.take(grid.columns)).distinct().take(VERTICAL_SEED_LIMIT)
        return base.copy(favorites = keys, configured = true)
    }

    private fun expandFolderKeys(keys: List<String>, folders: Map<String, HomeFolder>): List<String> =
        keys.flatMap { key ->
            val folderId = HomeFolder.idFromKey(key)
            if (folderId != null) folders[folderId]?.apps.orEmpty() else listOf(key)
        }

    fun gridFrom(vertical: VerticalLayoutState, base: GridLayoutState): GridLayoutState {
        val apps = vertical.favoriteAppKeys()
        val dock = apps.take(DEFAULT_DOCK_SIZE)
        val pinned = apps.drop(DEFAULT_DOCK_SIZE).take(base.columns)
        return base.copy(dock = dock, pinned = pinned, configured = true)
    }
}

/** Where an app can be placed on the active layout's home. */
enum class Placement { GRID_HOME, GRID_DOCK, VERTICAL_FAVORITES }

fun LauncherSettings.placements(key: String): Set<Placement> = buildSet {
    if (key in grid.pinned || grid.folderContaining(key, inDock = false) != null) add(Placement.GRID_HOME)
    if (key in grid.dock || grid.folderContaining(key, inDock = true) != null) add(Placement.GRID_DOCK)
    if (key in vertical.favorites || vertical.folders.values.any { key in it.apps }) add(Placement.VERTICAL_FAVORITES)
}

/** Switches layout, seeding the target from the current one if it was never configured. */
fun LauncherSettings.withLayout(mode: LayoutMode): LauncherSettings {
    if (mode == layoutMode) return this
    return when (mode) {
        LayoutMode.GRID ->
            if (grid.configured) copy(layoutMode = mode)
            else copy(layoutMode = mode, grid = LayoutSeeding.gridFrom(vertical, grid))
        LayoutMode.VERTICAL ->
            if (vertical.configured) copy(layoutMode = mode)
            else copy(layoutMode = mode, vertical = LayoutSeeding.verticalFrom(grid, vertical))
    }
}

/**
 * The layout choice made while onboarding is still open. Nothing is seeded between layouts yet: trying
 * the other card would otherwise mark both layouts as configured and the first-run stock home would
 * never be applied. Once onboarding is done this is the ordinary [withLayout].
 */
fun LauncherSettings.withLayoutChoice(mode: LayoutMode): LauncherSettings =
    if (onboardingCompleted) withLayout(mode) else copy(layoutMode = mode)

/** Adds [key] to [placement]. A key lives in either the grid home or the dock, never both. */
fun LauncherSettings.withPlacement(key: String, placement: Placement): LauncherSettings = when (placement) {
    Placement.GRID_HOME -> {
        val cleaned = grid.removingAppFromFolders(key, maxDock = effectiveDockMaxIcons())
        copy(
            grid = cleaned.copy(
                pinned = Favorites.add(cleaned.pinned, key),
                dock = Favorites.remove(cleaned.dock, key),
                configured = true,
            ),
        )
    }
    Placement.GRID_DOCK -> {
        val maxDock = effectiveDockMaxIcons()
        val inDockFolder = grid.folderContaining(key, inDock = true) != null
        val cleaned = if (inDockFolder) grid else grid.removingAppFromFolders(key, maxDock = maxDock)
        if (key in cleaned.dock || (!inDockFolder && cleaned.dock.size < maxDock)) {
            val finalGrid = if (inDockFolder) cleaned.removingAppFromFolders(key, maxDock = maxDock) else cleaned
            if (key in finalGrid.dock || finalGrid.dock.size < maxDock) {
                copy(
                    grid = finalGrid.copy(
                        dock = Favorites.add(finalGrid.dock, key),
                        pinned = Favorites.remove(finalGrid.pinned, key),
                        configured = true,
                    ),
                )
            } else {
                this
            }
        } else {
            this
        }
    }
    Placement.VERTICAL_FAVORITES -> {
        if (Placement.VERTICAL_FAVORITES in placements(key)) this
        else copy(vertical = vertical.copy(favorites = Favorites.add(vertical.favorites, key), configured = true))
    }
}

fun LauncherSettings.withoutPlacement(key: String, placement: Placement): LauncherSettings = when (placement) {
    Placement.GRID_HOME -> {
        val inHomeFolder = grid.folderContaining(key, inDock = false) != null
        val base = if (inHomeFolder) grid.removingAppFromFolders(key, maxDock = effectiveDockMaxIcons()) else grid
        copy(grid = base.copy(pinned = Favorites.remove(base.pinned, key)))
    }
    Placement.GRID_DOCK -> {
        val inDockFolder = grid.folderContaining(key, inDock = true) != null
        val base = if (inDockFolder) grid.removingAppFromFolders(key, maxDock = effectiveDockMaxIcons()) else grid
        copy(grid = base.copy(dock = Favorites.remove(base.dock, key)))
    }
    Placement.VERTICAL_FAVORITES -> copy(vertical = vertical.withoutFavorite(key))
}

fun LauncherSettings.withMoved(key: String, placement: Placement, offset: Int): LauncherSettings = when (placement) {
    Placement.GRID_HOME -> copy(grid = grid.copy(pinned = Favorites.move(grid.pinned, key, offset)))
    Placement.GRID_DOCK -> copy(grid = grid.copy(dock = Favorites.move(grid.dock, key, offset)))
    Placement.VERTICAL_FAVORITES ->
        copy(vertical = vertical.withFavoriteStepped(key, offset))
}

/**
 * What the classic grid reports about the page it drew, so a move can be computed against what is on
 * screen: the effective column count, the rows of one page and the widget rects it keeps clear.
 */
data class GridContext(val columns: Int, val rows: Int, val blocked: List<CellRect>)

/**
 * Classic grid icon moves. [blocked] are the widget rects on screen, [columns] the column count the grid
 * was drawn with and [maxRows] the rows of one page. Every move stores a complete set of cells, so apps
 * that only had a position by flow keep exactly the cell they were drawn at, and [GridLayoutState.pinned]
 * follows reading order.
 *
 * [key] may sit on the home grid (it moves or swaps), in the dock (it leaves the dock, and an icon on the
 * target cell takes its dock slot) or be a drawer app that is not placed at all (it is pinned to the
 * target, which must then be vacant).
 */
fun LauncherSettings.withGridIconDropped(
    key: String,
    target: GridCell,
    columns: Int,
    blocked: Collection<CellRect>,
    maxRows: Int,
): LauncherSettings {
    if (key in grid.pinned) {
        return withGridCells(ClassicPlacement.drop(columns, grid.pinned, grid.cells, blocked, key, target, maxRows))
    }
    // Resolve the other icons first so removing the dock icon never makes them flow into other cells.
    val others = grid.pinned.filter { it != key }
    val current = ClassicPlacement.resolve(columns, others, grid.cells, blocked, maxRows)
    if (!ClassicPlacement.isLandable(target, columns, blocked, maxRows)) return this
    val occupant = current.entries.firstOrNull { it.value == target }?.key
    val slot = grid.dock.indexOf(key)
    if (occupant != null && slot < 0) return this
    val cells = LinkedHashMap(current)
    if (occupant != null) cells.remove(occupant)
    cells[key] = target
    val dock = when {
        slot < 0 -> grid.dock
        occupant != null -> grid.dock.toMutableList().also { it[slot] = occupant }
        else -> Favorites.remove(grid.dock, key)
    }
    val pinned = (others.filter { it != occupant } + key)
    return copy(
        grid = grid.copy(cells = cells, pinned = ClassicPlacement.visualOrder(pinned, cells), dock = dock, configured = true),
    )
}

/** Moves [key] one cell in logical direction ([dx], [dy]) on its page; see [ClassicPlacement.step]. */
fun LauncherSettings.withGridIconStepped(key: String, dx: Int, dy: Int, context: GridContext): LauncherSettings =
    withGridCells(ClassicPlacement.step(context.columns, grid.pinned, grid.cells, context.blocked, key, dx, dy, context.rows))

/** Moves [key] [offset] cells in reading order across pages; see [ClassicPlacement.shift]. */
fun LauncherSettings.withGridIconShifted(key: String, offset: Int, context: GridContext): LauncherSettings =
    withGridCells(ClassicPlacement.shift(context.columns, grid.pinned, grid.cells, context.blocked, key, offset, context.rows))

/** Moves [key] to the next ([delta] > 0) or previous page; see [ClassicPlacement.movePage]. */
fun LauncherSettings.withGridIconPaged(key: String, delta: Int, context: GridContext): LauncherSettings =
    withGridCells(ClassicPlacement.movePage(context.columns, context.rows, grid.pinned, grid.cells, context.blocked, key, delta, grid.keptPages))

/**
 * Moves other home icons to make room for a drop, as [ClassicPlacement.makeRoom] planned. Every icon keeps
 * its resolved cell except those in [moves] and, when it is already on the home, [held], which goes to [heldTo].
 */
fun LauncherSettings.withGridIconsMoved(
    moves: Map<String, GridCell>,
    context: GridContext,
    held: String? = null,
    heldTo: GridCell? = null,
): LauncherSettings {
    if (moves.isEmpty()) return this
    val resolved = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val cells = LinkedHashMap(resolved)
    for ((key, cell) in moves) if (key in resolved) cells[key] = cell
    // A home icon may be moving into the cell the held icon leaves, so the held one lands in the same change.
    if (held != null && heldTo != null && held in resolved) cells[held] = heldTo
    return withGridCells(cells)
}

internal fun LauncherSettings.withGridCells(cells: Map<String, GridCell>?): LauncherSettings =
    if (cells == null) this
    else copy(grid = grid.copy(cells = cells, pinned = ClassicPlacement.visualOrder(grid.pinned, cells), configured = true))

/**
 * Drops [key] on the dock at [index] (a position among the dock icons, the slot to take when [replace]).
 * [key] may come from the home grid, the dock itself (it is reordered) or the drawer. A full dock only
 * takes a [replace] drop; the app it displaces goes to the cell [key] left, or to the first free cell
 * when [key] came from the drawer or the dock. Icons that stay on the home keep their exact cells.
 */
fun LauncherSettings.withDockDrop(key: String, index: Int, replace: Boolean, context: GridContext): LauncherSettings {
    val dock = grid.dock
    if (key in dock) {
        val rest = dock.filter { it != key }
        val at = index.coerceIn(0, rest.size)
        val moved = rest.toMutableList().also { it.add(at, key) }
        return if (moved == dock) this else copy(grid = grid.copy(dock = moved, configured = true))
    }
    val full = dock.size >= effectiveDockMaxIcons()
    if (full && !replace) return this
    val current = ClassicPlacement.resolve(context.columns, grid.pinned, grid.cells, context.blocked, context.rows)
    val origin = current[key]
    val cells = LinkedHashMap(current).also { it.remove(key) }
    var pinned = grid.pinned.filter { it != key }
    val newDock: List<String>
    if (full) {
        val slot = index.coerceIn(0, dock.lastIndex)
        val displaced = dock[slot]
        newDock = dock.toMutableList().also { it[slot] = key }
        pinned = pinned + displaced
        if (origin != null) cells[displaced] = origin
    } else {
        newDock = dock.toMutableList().also { it.add(index.coerceIn(0, it.size), key) }
    }
    return copy(
        grid = grid.copy(
            dock = newDock,
            pinned = ClassicPlacement.visualOrder(pinned, cells),
            cells = cells,
            configured = true,
        ),
    )
}

/** Hiding an app also takes it off every home. It can be restored from the hidden-apps list. */
fun LauncherSettings.withHidden(key: String, hidden: Boolean): LauncherSettings =
    if (hidden) {
        val maxDock = effectiveDockMaxIcons()
        val cleanedGrid = grid.removingAppFromFolders(key, maxDock = maxDock)
        copy(
            hiddenApps = Favorites.add(hiddenApps, key),
            grid = cleanedGrid.copy(
                pinned = Favorites.remove(cleanedGrid.pinned, key),
                dock = Favorites.remove(cleanedGrid.dock, key),
            ).normalized(maxDock),
            vertical = vertical.withoutFavorite(key),
        )
    } else {
        copy(hiddenApps = Favorites.remove(hiddenApps, key))
    }

/** Resets only the active layout's own state; the other layout and all shared settings stay untouched. */
fun LauncherSettings.withActiveLayoutReset(): LauncherSettings = when (layoutMode) {
    LayoutMode.GRID -> copy(grid = GridLayoutState(configured = true))
    LayoutMode.VERTICAL -> copy(vertical = VerticalLayoutState(configured = true))
}

/** Resolve placement capacity and ordering against the current installed-app snapshot. */
fun LauncherSettings.withInstalledApps(keys: Set<String>): LauncherSettings {
    val hidden = hiddenApps.toSet()
    val owners = ownersOf(keys)
    // Pinned shortcuts follow the app that owns them, as Android drops their pins with it.
    fun present(key: String) = key in keys || PinnedShortcutKey.isKey(key) && shortcutStillOwned(key, keys, owners)
    val filteredFolders = grid.folders.mapValues { (_, folder) ->
        folder.copy(apps = folder.apps.filter { present(it) && it !in hidden })
    }
    val filteredGrid = grid.copy(
        pinned = grid.pinned.filter { present(it) || HomeFolder.isFolderKey(it) },
        dock = grid.dock.filter { present(it) || HomeFolder.isFolderKey(it) },
        folders = filteredFolders,
    ).normalized(effectiveDockMaxIcons())
    return copy(
        grid = filteredGrid,
        vertical = vertical.filteredFavoriteApps { present(it) && it !in hidden },
    )
}

/** How full the vertical home's favorites are; drives whether the home offers inline "add favorites" help. */
enum class FavoritesFill { EMPTY, SPARSE, FULL }

object FavoritesPresentation {
    /** Below this many favorites the list reads as unfinished, so the home shows an add/edit card. */
    const val SPARSE_BELOW = 4

    /**
     * Favorites that sit on one phone screen without scrolling (Niagara's guidance). It is soft: more favorites
     * are allowed and flow into the A–Z list, so nothing is ever refused, only explained.
     */
    const val COMFORTABLE_MAX = 8

    fun scrolls(count: Int): Boolean = count > COMFORTABLE_MAX

    fun fill(count: Int): FavoritesFill = when {
        count <= 0 -> FavoritesFill.EMPTY
        count < SPARSE_BELOW -> FavoritesFill.SPARSE
        else -> FavoritesFill.FULL
    }
}

/**
 * Appends [keys] to the vertical favorites without removing or reordering anything the user already has.
 * Hidden apps are never added.
 */
fun LauncherSettings.withFavoritesAppended(keys: List<String>): LauncherSettings {
    val existing = vertical.favoriteAppKeys().toHashSet()
    val additions = keys.filter { it !in existing && it !in hiddenApps }.distinct()
    if (additions.isEmpty()) return this
    return copy(vertical = vertical.copy(favorites = vertical.favorites + additions, configured = true))
}
