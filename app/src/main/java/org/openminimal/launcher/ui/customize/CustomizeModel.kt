package org.openminimal.launcher.ui.customize

import kotlinx.coroutines.Deferred
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.UndoTracker
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.widget.CellRect

/** A part of the home screen that can be customized in place, from its own compact sheet. */
enum class HomeElement {
    DOCK,
    SEARCH,

    /** Classic Grid pages, including the page dots under them. */
    GRID,

    /** The Vertical List favorites. */
    LIST,
    CLOCK,
    WIDGETS,
}

/**
 * One setting row. The same rows render on the full settings pages and in the in-place sheets
 * (see `ElementOptionRows`), so both always edit the same persisted value in the same way.
 */
enum class CustomizeOption {
    DOCK_SHOW,
    DOCK_POSITION,

    /** Dock above or below the search bar when both share an edge. Shown by both the dock and search sheets. */
    BAR_ORDER,
    DOCK_MAX_ICONS,
    DOCK_ICON_SIZE,
    DOCK_LABELS,
    DOCK_SURFACE,
    DOCK_OPACITY,
    DOCK_CORNER,

    SEARCH_SHOW,
    SEARCH_POSITION,
    SEARCH_CORNER,
    SEARCH_SURFACE,

    GRID_COLUMNS,
    GRID_ROWS,
    HOME_ICON_SIZE,
    GRID_TEXT_ONLY,
    GRID_LABELS,
    LABEL_COLOR,

    LIST_POSITION,
    LIST_ICONS,
    LIST_TEXT_ALIGNMENT,
    TEXT_SIZE,

    /** Row spacing: the shared Compact / Comfortable / Spacious density, previewed live behind the sheet. */
    LIST_DENSITY,
    SCRUBBER_SIDE,
    SCRUBBER_SEARCH_ANCHOR,
    SCRUBBER_AUTO_HIDE,

    CLOCK_SHOW,
    CLOCK_FORMAT,
    CLOCK_SIZE,
    CLOCK_DATE,
    CLOCK_SECONDS,
    CLOCK_COLLAPSIBLE,
    CLOCK_EVENT,
    CLOCK_ALARM,
    CLOCK_BATTERY,
    WIDGETS_SHOW,
}

/** Which elements exist on each layout and which rows each element's sheet offers. Pure, so it is unit-tested. */
object CustomizeOptions {
    internal val clockRows = listOf(
        CustomizeOption.CLOCK_SHOW,
        CustomizeOption.CLOCK_FORMAT,
        CustomizeOption.CLOCK_SIZE,
        CustomizeOption.CLOCK_DATE,
        CustomizeOption.CLOCK_SECONDS,
        CustomizeOption.CLOCK_COLLAPSIBLE,
        CustomizeOption.CLOCK_EVENT,
        CustomizeOption.CLOCK_ALARM,
        CustomizeOption.CLOCK_BATTERY,
    )

    /** Elements that edit mode outlines (and lists in its toolbar) for [layout], in reading order. */
    fun elementsFor(layout: LayoutMode): List<HomeElement> = when (layout) {
        LayoutMode.GRID -> listOf(HomeElement.GRID, HomeElement.DOCK, HomeElement.SEARCH)
        LayoutMode.VERTICAL -> listOf(HomeElement.CLOCK, HomeElement.WIDGETS, HomeElement.LIST, HomeElement.SEARCH)
    }

    /** True when [element] is drawn on the home screen right now, so it can be outlined and tapped. */
    fun isVisible(element: HomeElement, settings: LauncherSettings): Boolean = when (element) {
        HomeElement.DOCK -> settings.layoutMode == LayoutMode.GRID && settings.appearance.showDock
        HomeElement.SEARCH -> settings.appearance.searchBarPosition != SearchBarPosition.HIDDEN
        HomeElement.GRID -> settings.layoutMode == LayoutMode.GRID
        HomeElement.LIST -> settings.layoutMode == LayoutMode.VERTICAL
        HomeElement.CLOCK -> settings.layoutMode == LayoutMode.VERTICAL && settings.vertical.clock.visible
        HomeElement.WIDGETS -> settings.layoutMode == LayoutMode.VERTICAL && settings.vertical.showWidgets
    }

    /**
     * The most common options for [element], in display order. Rows that cannot do anything in the current
     * state are left out to keep the sheet short (a hidden dock only offers "Show dock"), whereas the full
     * settings page keeps them visible but disabled.
     */
    fun optionsFor(element: HomeElement, settings: LauncherSettings): List<CustomizeOption> {
        val appearance = settings.appearance
        val grid = settings.layoutMode == LayoutMode.GRID
        return when (element) {
            HomeElement.DOCK -> buildList {
                add(CustomizeOption.DOCK_SHOW)
                if (!appearance.showDock) return@buildList
                add(CustomizeOption.DOCK_POSITION)
                if (appearance.barsShareEdge) add(CustomizeOption.BAR_ORDER)
                add(CustomizeOption.DOCK_MAX_ICONS)
                add(CustomizeOption.DOCK_ICON_SIZE)
                add(CustomizeOption.DOCK_LABELS)
                add(CustomizeOption.DOCK_SURFACE)
                add(CustomizeOption.DOCK_OPACITY)
                add(CustomizeOption.DOCK_CORNER)
            }
            HomeElement.SEARCH -> buildList {
                add(CustomizeOption.SEARCH_SHOW)
                if (!appearance.showSearchBar) return@buildList
                add(CustomizeOption.SEARCH_POSITION)
                // The vertical layout has no dock, so the order between the two bars only matters on the grid.
                if (grid && appearance.barsShareEdge) add(CustomizeOption.BAR_ORDER)
                add(CustomizeOption.SEARCH_CORNER)
                add(CustomizeOption.SEARCH_SURFACE)
            }
            HomeElement.GRID -> buildList {
                add(CustomizeOption.GRID_COLUMNS)
                add(CustomizeOption.GRID_ROWS)
                if (!appearance.homeTextOnly) add(CustomizeOption.HOME_ICON_SIZE)
                if (!appearance.homeTextOnly) add(CustomizeOption.GRID_LABELS)
                add(CustomizeOption.GRID_TEXT_ONLY)
                if (settings.grid.showLabels || appearance.homeTextOnly) add(CustomizeOption.LABEL_COLOR)
            }
            HomeElement.LIST -> buildList {
                add(CustomizeOption.LIST_POSITION)
                add(CustomizeOption.LIST_ICONS)
                val icons = settings.vertical.showsIcons(settings.style)
                if (!icons) add(CustomizeOption.LIST_TEXT_ALIGNMENT)
                // Icon size only means something while rows draw icons; text-only rows are sized by the text.
                if (icons) add(CustomizeOption.HOME_ICON_SIZE)
                add(CustomizeOption.TEXT_SIZE)
                add(CustomizeOption.LIST_DENSITY)
                add(CustomizeOption.LABEL_COLOR)
                add(CustomizeOption.SCRUBBER_SIDE)
                add(CustomizeOption.SCRUBBER_SEARCH_ANCHOR)
                add(CustomizeOption.SCRUBBER_AUTO_HIDE)
            }
            HomeElement.CLOCK -> if (settings.vertical.clock.visible) clockRows else listOf(CustomizeOption.CLOCK_SHOW)
            HomeElement.WIDGETS -> listOf(CustomizeOption.WIDGETS_SHOW)
        }
    }

    /** The full settings page behind a sheet's "More settings" link. */
    fun settingsPageFor(element: HomeElement): SettingsPage = when (element) {
        HomeElement.DOCK -> SettingsPage.DOCK
        HomeElement.SEARCH -> SettingsPage.SEARCH
        HomeElement.GRID, HomeElement.LIST -> SettingsPage.HOME_SCREEN
        HomeElement.CLOCK, HomeElement.WIDGETS -> SettingsPage.WIDGETS
    }
}

/**
 * Tracks a single in-place customization sheet session so live edits (including multi-tick slider drags)
 * produce at most one undo snapshot in [UndoTracker] when the sheet closes.
 */
class CustomizeUndoSession(private val undoTracker: UndoTracker) {
    var activeElement: HomeElement? = null
        private set
    var baseline: LauncherSettings? = null
        private set

    /**
     * Pending read of the widget rects when the sheet opened, for elements that can change the grid.
     * It is awaited at commit time, so a session closed before the read finished still gets the rects
     * into its undo snapshot.
     */
    var widgetRects: Deferred<Map<Int, CellRect>>? = null
        private set

    fun attachWidgetRects(element: HomeElement, rects: Deferred<Map<Int, CellRect>>) {
        if (activeElement == element) widgetRects = rects
    }

    fun begin(element: HomeElement, currentSettings: LauncherSettings) {
        activeElement = element
        widgetRects = null
        baseline = currentSettings.normalized()
    }

    /**
     * Completes the active session against [currentSettings] and records one snapshot in [undoTracker]
     * if the final settings differ from [baseline]. Returns `(element, undoToken)` when recorded, or null.
     */
    fun finish(currentSettings: LauncherSettings): Pair<HomeElement, Long>? {
        val (element, start) = detach() ?: return null
        return commitDetached(element, start, currentSettings)
    }

    /** Detaches the active session for asynchronous completion against the latest persisted state. */
    fun detach(): Pair<HomeElement, LauncherSettings>? {
        val element = activeElement ?: return null
        val start = baseline ?: return null
        activeElement = null
        baseline = null
        return element to start
    }

    /** Records one undo snapshot for a previously detached session against [currentSettings]. */
    fun commitDetached(
        element: HomeElement,
        baselineSettings: LauncherSettings,
        currentSettings: LauncherSettings,
        baselineWidgetRects: Map<Int, CellRect>? = null,
    ): Pair<HomeElement, Long>? {
        // A layout customization does not own app overrides, which may have changed since the sheet opened.
        val previous = baselineSettings.copy(appOverrides = currentSettings.appOverrides)
        val token = undoTracker.recordIfChanged(
            previous.normalized(), currentSettings.normalized(), previousWidgetRects = baselineWidgetRects,
        ) ?: return null
        return element to token
    }

    /** Takes the widget rects captured for the session being detached; call before [detach]. */
    fun takeWidgetRects(): Deferred<Map<Int, CellRect>>? = widgetRects.also { widgetRects = null }

    fun cancel() {
        activeElement = null
        baseline = null
        widgetRects = null
    }
}
