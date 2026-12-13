package org.openminimal.launcher.data

import org.openminimal.launcher.widget.AtAGlanceSettings

/** Home layout. Each layout owns its own persisted state, see [GridLayoutState] and [VerticalLayoutState]. */
enum class LayoutMode { GRID, VERTICAL }

/** Visual style. Independent of [LayoutMode]: every style works with every layout. */
enum class LauncherStyle { MINIMAL, ANDROID, GLASS, VIVID }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class Density { COMPACT, COMFORTABLE, SPACIOUS }

enum class ScrubberSide {
    /** Trailing edge: right in LTR, left in RTL. */
    AUTO,
    LEFT,
    RIGHT,
}

/**
 * State that only applies to the Classic Grid layout. App keys are
 * [android.content.ComponentName.flattenToString] values.
 */
data class GridLayoutState(
    val columns: Int = DEFAULT_COLUMNS,
    /** Rows on every home page. The cell height follows from the space the page has. */
    val rows: Int = DEFAULT_ROWS,
    val showLabels: Boolean = true,
    val pinned: List<String> = emptyList(),
    val dock: List<String> = emptyList(),
    /**
     * Where each pinned app or folder sits on the home grid, see [ClassicPlacement]. Items without an
     * entry (older saved order, or newly pinned) take the first free cell in [pinned] order.
     */
    val cells: Map<String, GridCell> = emptyMap(),
    /** Folders placed on the home grid or dock, keyed by [HomeFolder.id]. */
    val folders: Map<String, HomeFolder> = emptyMap(),
    /** False until the layout has been seeded or edited, see [LayoutSeeding]. */
    val configured: Boolean = false,
    /** Null follows the selected style's default. */
    val scrollWallpaper: Boolean? = null,
    /**
     * Pixel Launcher's "Add app icons to Home screen": a newly installed app lands on the first free cell of
     * the last page, see [NewAppPlacement]. Never applies to the Vertical layout.
     */
    val addNewApps: Boolean = true,
    /** The page that Home returns to; trimmed to the existing pages when drawn. */
    val defaultPage: Int = 0,
    /** Explicitly added pages stay available even when they have nothing on them. */
    val keptPages: Set<Int> = emptySet(),
) {
    fun scrollsWallpaper(style: LauncherStyle): Boolean = scrollWallpaper ?: (style == LauncherStyle.ANDROID)

    fun normalized(maxDock: Int = MAX_DOCK): GridLayoutState {
        val dockLimit = maxDock.coerceIn(AppearanceSettings.MIN_DOCK_MAX_ICONS, AppearanceSettings.MAX_DOCK_MAX_ICONS)
        val cleanPinned = pinned.distinct().toMutableList()
        val cleanDock = dock.distinct().take(dockLimit).toMutableList()
        val cleanCells = LinkedHashMap(cells)
        val cleanFolders = LinkedHashMap<String, HomeFolder>()
        val usedFolderApps = HashSet<String>()

        for ((rawId, rawFolder) in folders) {
            val id = rawFolder.id.trim().ifEmpty { rawId.trim() }
            if (id.isEmpty() || id in cleanFolders) continue
            val folder = rawFolder.copy(id = id).normalized()
            val filteredApps = folder.apps.filter { it !in usedFolderApps }
            val fKey = HomeFolder.keyFor(id)
            val inPinned = fKey in cleanPinned
            val inDock = fKey in cleanDock
            if (inPinned && inDock) cleanDock.remove(fKey)
            if (!inPinned && !inDock) {
                cleanCells.remove(fKey)
                continue
            }
            when (filteredApps.size) {
                0 -> {
                    cleanPinned.remove(fKey)
                    cleanDock.remove(fKey)
                    cleanCells.remove(fKey)
                }
                1 -> {
                    val soleApp = filteredApps.first()
                    usedFolderApps += soleApp
                    if (inPinned) {
                        val idx = cleanPinned.indexOf(fKey)
                        if (soleApp !in cleanPinned && soleApp !in cleanDock) {
                            cleanPinned[idx] = soleApp
                            if (soleApp !in cleanCells) cleanCells[fKey]?.let { cleanCells[soleApp] = it }
                        } else {
                            cleanPinned.removeAt(idx)
                        }
                        cleanCells.remove(fKey)
                    } else {
                        val idx = cleanDock.indexOf(fKey)
                        if (soleApp !in cleanDock && soleApp !in cleanPinned) {
                            cleanDock[idx] = soleApp
                        } else {
                            cleanDock.removeAt(idx)
                        }
                    }
                }
                else -> {
                    usedFolderApps += filteredApps
                    cleanFolders[id] = folder.copy(apps = filteredApps)
                }
            }
        }

        cleanPinned.removeAll { HomeFolder.isFolderKey(it) && HomeFolder.idFromKey(it) !in cleanFolders }
        cleanDock.removeAll { HomeFolder.isFolderKey(it) && HomeFolder.idFromKey(it) !in cleanFolders }

        val finalPinned = cleanPinned.distinct()
        val finalDock = cleanDock.distinct().take(dockLimit)
        return copy(
            columns = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS),
            rows = rows.coerceIn(MIN_ROWS, MAX_ROWS),
            pinned = finalPinned,
            dock = finalDock,
            cells = cleanCells.filter { (key, cell) ->
                key in finalPinned && cell.x in 0..ClassicPlacement.MAX_COLUMN && cell.y in 0..ClassicPlacement.MAX_ROW &&
                    cell.page in 0..ClassicPlacement.MAX_PAGE
            },
            folders = cleanFolders,
            defaultPage = defaultPage.coerceIn(0, ClassicPlacement.MAX_PAGE),
            keptPages = keptPages.filterTo(mutableSetOf()) { it in 0..ClassicPlacement.MAX_PAGE },
        )
    }

    companion object {
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 6
        const val DEFAULT_COLUMNS = 4
        const val MIN_ROWS = 3
        const val MAX_ROWS = 8
        const val DEFAULT_ROWS = 5
        const val MAX_DOCK = 5
    }
}

enum class ListPosition { TOP, CENTER, BOTTOM }

/** Horizontal alignment of the Vertical List clock and names when icons are hidden. */
enum class VerticalTextAlignment { START, CENTER, END }

/** How a Vertical List folder opens: expanded in the list, or as a card floating over it (Niagara's pop-up folders). */
enum class VerticalFolderStyle { INLINE, POPUP }

/** How apps are arranged inside the all-apps drawer. */
enum class DrawerLayout { GRID, LIST }

/** Sort order inside the all-apps drawer. Launch counts are tracked locally on device only. */
enum class DrawerSort { ALPHABETICAL, MOST_USED }

/** Where the search field sits inside the all-apps drawer. */
enum class DrawerSearchPosition { TOP, BOTTOM }

/** Options scoped to the all-apps drawer. When [layout] is null, the drawer matches [LauncherSettings.layoutMode]. */
data class DrawerSettings(
    val layout: DrawerLayout? = null,
    val columns: Int = DEFAULT_COLUMNS,
    val sort: DrawerSort = DrawerSort.ALPHABETICAL,
    val searchPosition: DrawerSearchPosition = DrawerSearchPosition.TOP,
    /** Android 15+ private space: when false the launcher hides its tab and apps without touching Android. */
    val showPrivateSpace: Boolean = false,
    /** "Suggested apps" at the top of the drawer. Null follows the style: on for Android, off otherwise. */
    val showSuggestions: Boolean? = null,
) {
    fun normalized(): DrawerSettings = copy(
        columns = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS),
    )

    fun showsSuggestions(style: LauncherStyle): Boolean = showSuggestions ?: (style == LauncherStyle.ANDROID)

    companion object {
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 7
        const val DEFAULT_COLUMNS = 4
    }
}

/** State that only applies to the Vertical List layout. */
data class VerticalLayoutState(
    val showIcons: Boolean = true,
    /** Where the favorites list sits vertically. Centered by default, like a classic minimal launcher. */
    val listPosition: ListPosition = ListPosition.CENTER,
    /** Horizontal alignment for text-only Vertical mode (clock, favorites, and A–Z list). Ignored while icons are shown. */
    val textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
    val scrubberSide: ScrubberSide = ScrubberSide.AUTO,
    /** Niagara's search anchor below the A–Z index: letting go on it opens search. */
    val scrubberSearchAnchor: Boolean = true,
    /**
     * Niagara's floating button: a small round search button in the bottom corner opposite the A–Z index.
     * Off by default; the scrubber's own search anchor keeps working beside it.
     */
    val floatingSearchButton: Boolean = false,
    /** Fades the A–Z index out when idle; a touch on the edge or a list scroll brings it back. */
    val scrubberAutoHide: Boolean = false,
    /** Swiping an app row toward the screen centre opens its shortcuts and options right away. */
    val swipeAppActions: Boolean = true,
    /** Inline keeps the list's own accordion; pop-up floats the folder over the list next to its row. */
    val folderStyle: VerticalFolderStyle = VerticalFolderStyle.INLINE,
    val favorites: List<String> = emptyList(),
    val configured: Boolean = false,
    /** Time and date header at the top of the list. Vertical layout only. */
    val clock: VerticalClockSettings = VerticalClockSettings(),
    /**
     * Whether the widget area above the list is drawn. The area itself is empty, and takes no space, until
     * the user adds a widget; turning this off hides the widgets without removing them.
     */
    val showWidgets: Boolean = true,
    /**
     * The automatic now-playing card under the clock. On by default; it only appears once notification access
     * is granted (the same access the dots use) and only while something plays or was paused recently.
     */
    val showMedia: Boolean = true,
    /** Minimal starts text-only, with an independent opt-in for icons. */
    val showIconsInMinimal: Boolean = false,
    /** Inline groups owned by Vertical; their keys occupy slots in [favorites]. */
    val folders: Map<String, HomeFolder> = emptyMap(),
) {
    fun showsIcons(style: LauncherStyle): Boolean =
        if (style == LauncherStyle.MINIMAL) showIconsInMinimal else showIcons

    /** Text alignment only applies in icons-off mode; icons-on rows stay start-aligned. */
    fun effectiveTextAlignment(style: LauncherStyle): VerticalTextAlignment =
        if (showsIcons(style)) VerticalTextAlignment.START else textAlignment

    fun withIcons(style: LauncherStyle, visible: Boolean): VerticalLayoutState =
        if (style == LauncherStyle.MINIMAL) copy(showIconsInMinimal = visible) else copy(showIcons = visible)

    fun normalized(): VerticalLayoutState = normalizeFavorites()
}

/** Local search providers; contacts are opt-in and need a separate Android permission. */
data class SearchSettings(
    val apps: Boolean = true,
    val shortcuts: Boolean = true,
    val systemSettings: Boolean = true,
    val contacts: Boolean = false,
    val calculator: Boolean = true,
    val autoKeyboard: Boolean = false,
    /** Open the app right away when it is the only match, after two characters. Off by default. */
    val autoLaunchSingleMatch: Boolean = false,
    /** Where "Search the web" goes. The system intent by default, see [WebSearch]. */
    val webSearchEngine: WebSearchEngine = WebSearchEngine.SYSTEM,
    /** URL template with `%s` for [WebSearchEngine.CUSTOM]. */
    val webSearchCustomUrl: String = "",
)

/** Everything the launcher persists. Layout-specific data lives in [grid] and [vertical]; the rest is shared. */
data class LauncherSettings(
    val onboardingCompleted: Boolean = false,
    val layoutMode: LayoutMode = LayoutMode.GRID,
    val style: LauncherStyle = LauncherStyle.ANDROID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val density: Density = Density.COMFORTABLE,
    val iconScale: Float = 1f,
    val textScale: Float = 1f,
    val wallpaperDim: Float = 0f,
    val homeBackdrop: HomeBackdrop? = null,
    val hideStatusBar: Boolean = false,
    /** Pixel Launcher's "Allow home screen rotation": phones stay portrait unless enabled; large screens (>= 600dp) always rotate. */
    val allowHomeRotation: Boolean = false,
    val contrastBoost: Boolean = false,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    /**
     * Lawnchair's "Lock home screen": nothing on the home or dock is dragged, added, removed, moved or
     * resized until it is turned off. Taps, the app popup and the empty-space menu keep working.
     */
    val lockHomeLayout: Boolean = false,
    /** Global switch for launcher-initiated haptic feedback. Always honours the system touch-feedback setting. */
    val hapticsEnabled: Boolean = true,
    val offlineMode: Boolean = false,
    /** Shows the locked Hidden apps section at the end of the drawer. */
    val drawerHiddenSection: Boolean = true,
    val webSearchHandoff: Boolean = true,
    val hiddenApps: List<String> = emptyList(),
    /** Launcher-only per-app label and icon overrides, keyed by [AppEntry.key]. Shared across layouts. */
    val appOverrides: Map<String, AppOverride> = emptyMap(),
    /**
     * Labels of the pinned shortcuts placed on either home, keyed by [PinnedShortcutKey]. Kept so a shortcut
     * Android no longer reports (disabled, or restored from a backup) can still be drawn and removed.
     */
    val pinnedShortcuts: Map<String, PinnedShortcut> = emptyMap(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val gestures: GestureSettings = GestureSettings(),
    val drawer: DrawerSettings = DrawerSettings(),
    val search: SearchSettings = SearchSettings(),
    val focus: FocusSettings = FocusSettings(),
    val grid: GridLayoutState = GridLayoutState(),
    val vertical: VerticalLayoutState = VerticalLayoutState(),
    val atAGlance: AtAGlanceSettings = AtAGlanceSettings(),
) {
    fun normalized(): LauncherSettings {
        val cleanAppearance = appearance.normalized()
        val cleanGrid = grid.normalized(maxDock = cleanAppearance.dockMaxIcons)
        val cleanVertical = vertical.normalized()
        val placedShortcuts = copy(grid = cleanGrid, vertical = cleanVertical).referencedShortcutKeys()
        return copy(
            iconScale = iconScale.coerceIn(MIN_ICON_SCALE, MAX_ICON_SCALE),
            textScale = textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE),
            wallpaperDim = wallpaperDim.coerceIn(0f, MAX_WALLPAPER_DIM),
            hiddenApps = hiddenApps.distinct(),
            appOverrides = appOverrides.entries
                .mapNotNull { (key, value) ->
                    val cleanKey = key.trim()
                    val cleanValue = value.normalized()
                    if (cleanKey.isEmpty() || cleanValue.isEmpty) null else cleanKey to cleanValue
                }
                .toMap(),
            appearance = cleanAppearance,
            drawer = drawer.normalized(),
            focus = focus.normalized(),
            grid = cleanGrid,
            vertical = cleanVertical,
            // A shortcut's label only matters while it is on a home; Undo snapshots keep their own copy.
            pinnedShortcuts = pinnedShortcuts.filterKeys { it in placedShortcuts }.mapValues { it.value.normalized() },
        )
    }

    /** Effective app drawer layout: explicit override when set, otherwise matches [layoutMode]. */
    val effectiveDrawerLayout: DrawerLayout
        get() = drawer.layout ?: if (layoutMode == LayoutMode.GRID) DrawerLayout.GRID else DrawerLayout.LIST

    /** Whether launcher-owned online handoffs (web search) are currently permitted. */
    val webSearchAllowed: Boolean get() = !offlineMode && webSearchHandoff

    companion object {
        const val MIN_ICON_SCALE = 0.75f
        const val MAX_ICON_SCALE = 1.5f
        const val MIN_TEXT_SCALE = 0.85f
        const val MAX_TEXT_SCALE = 1.5f
        const val MAX_WALLPAPER_DIM = 0.6f
    }
}
