package org.openminimal.launcher.ui.customize

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.AppOverride
import org.openminimal.launcher.data.CustomIconRef
import org.openminimal.launcher.data.DockPosition
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.LabelColor
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.data.ScrubberSide
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.SurfaceStyle
import org.openminimal.launcher.data.UndoTracker
import org.openminimal.launcher.data.VerticalLayoutState
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.widget.CellRect

class CustomizeModelTest {

    @Test
    fun elementsForLayoutMatchExpectedReadingOrder() {
        assertEquals(
            listOf(HomeElement.GRID, HomeElement.DOCK, HomeElement.SEARCH),
            CustomizeOptions.elementsFor(LayoutMode.GRID),
        )
        assertEquals(
            listOf(HomeElement.CLOCK, HomeElement.WIDGETS, HomeElement.LIST, HomeElement.SEARCH),
            CustomizeOptions.elementsFor(LayoutMode.VERTICAL),
        )
    }

    @Test
    fun visibilityReflectsLayoutAndBarFlags() {
        val defaults = LauncherSettings()
        assertTrue(CustomizeOptions.isVisible(HomeElement.GRID, defaults))
        assertTrue(CustomizeOptions.isVisible(HomeElement.DOCK, defaults))
        assertTrue(CustomizeOptions.isVisible(HomeElement.SEARCH, defaults))
        assertFalse(CustomizeOptions.isVisible(HomeElement.LIST, defaults))

        val hiddenDockAndSearch = defaults.copy(
            appearance = defaults.appearance.copy(
                showDock = false,
                searchBarPosition = SearchBarPosition.HIDDEN,
            ),
        )
        assertFalse(CustomizeOptions.isVisible(HomeElement.DOCK, hiddenDockAndSearch))
        assertFalse(CustomizeOptions.isVisible(HomeElement.SEARCH, hiddenDockAndSearch))
        assertTrue(CustomizeOptions.isVisible(HomeElement.GRID, hiddenDockAndSearch))

        val vertical = defaults.copy(layoutMode = LayoutMode.VERTICAL)
        assertTrue(CustomizeOptions.isVisible(HomeElement.LIST, vertical))
        assertTrue(CustomizeOptions.isVisible(HomeElement.SEARCH, vertical))
        assertFalse(CustomizeOptions.isVisible(HomeElement.DOCK, vertical))
        assertFalse(CustomizeOptions.isVisible(HomeElement.GRID, vertical))
    }

    @Test
    fun clockAndWidgetsAreOnlyVisibleInVerticalAndHonorTheirToggles() {
        val classic = LauncherSettings()
        val vertical = classic.copy(layoutMode = LayoutMode.VERTICAL)
        val hidden = vertical.copy(
            vertical = vertical.vertical.copy(clock = vertical.vertical.clock.copy(visible = false), showWidgets = false),
        )

        for (element in listOf(HomeElement.CLOCK, HomeElement.WIDGETS)) {
            assertFalse(CustomizeOptions.isVisible(element, classic))
            assertTrue(CustomizeOptions.isVisible(element, vertical))
            assertFalse(CustomizeOptions.isVisible(element, hidden))
            assertEquals(SettingsPage.WIDGETS, CustomizeOptions.settingsPageFor(element))
        }
    }

    @Test
    fun clockSheetShowsAllControlsWhenVisibleAndWidgetsHaveTheirOwnToggle() {
        val vertical = LauncherSettings(layoutMode = LayoutMode.VERTICAL)
        val hidden = vertical.copy(vertical = vertical.vertical.copy(clock = vertical.vertical.clock.copy(visible = false)))

        assertEquals(
            listOf(
                CustomizeOption.CLOCK_SHOW,
                CustomizeOption.CLOCK_FORMAT,
                CustomizeOption.CLOCK_SIZE,
                CustomizeOption.CLOCK_DATE,
                CustomizeOption.CLOCK_SECONDS,
                CustomizeOption.CLOCK_COLLAPSIBLE,
                CustomizeOption.CLOCK_EVENT,
                CustomizeOption.CLOCK_ALARM,
                CustomizeOption.CLOCK_BATTERY,
            ),
            CustomizeOptions.optionsFor(HomeElement.CLOCK, vertical),
        )
        assertEquals(listOf(CustomizeOption.CLOCK_SHOW), CustomizeOptions.optionsFor(HomeElement.CLOCK, hidden))
        assertEquals(listOf(CustomizeOption.WIDGETS_SHOW), CustomizeOptions.optionsFor(HomeElement.WIDGETS, vertical))
    }

    @Test
    fun dockSheetShowsOnlyToggleWhenHiddenAndIncludesBarOrderOnlyWhenSharingEdge() {
        val hiddenDock = LauncherSettings(
            appearance = AppearanceSettings(showDock = false),
        )
        assertEquals(
            listOf(CustomizeOption.DOCK_SHOW),
            CustomizeOptions.optionsFor(HomeElement.DOCK, hiddenDock),
        )

        val sharedEdge = LauncherSettings(
            appearance = AppearanceSettings(
                showDock = true,
                dockPosition = DockPosition.BOTTOM,
                searchBarPosition = SearchBarPosition.BOTTOM,
            ),
        )
        assertEquals(
            listOf(
                CustomizeOption.DOCK_SHOW,
                CustomizeOption.DOCK_POSITION,
                CustomizeOption.BAR_ORDER,
                CustomizeOption.DOCK_MAX_ICONS,
                CustomizeOption.DOCK_ICON_SIZE,
                CustomizeOption.DOCK_LABELS,
                CustomizeOption.DOCK_SURFACE,
                CustomizeOption.DOCK_OPACITY,
                CustomizeOption.DOCK_CORNER,
            ),
            CustomizeOptions.optionsFor(HomeElement.DOCK, sharedEdge),
        )

        val oppositeEdges = sharedEdge.copy(
            appearance = sharedEdge.appearance.copy(searchBarPosition = SearchBarPosition.TOP),
        )
        val oppositeOptions = CustomizeOptions.optionsFor(HomeElement.DOCK, oppositeEdges)
        assertFalse(CustomizeOption.BAR_ORDER in oppositeOptions)
        assertTrue(CustomizeOption.DOCK_POSITION in oppositeOptions)
        assertTrue(CustomizeOption.DOCK_CORNER in oppositeOptions)
    }

    @Test
    fun searchSheetShowsOnlyToggleWhenHiddenAndHidesBarOrderInVerticalLayout() {
        val hiddenSearch = LauncherSettings(
            appearance = AppearanceSettings(searchBarPosition = SearchBarPosition.HIDDEN),
        )
        assertEquals(
            listOf(CustomizeOption.SEARCH_SHOW),
            CustomizeOptions.optionsFor(HomeElement.SEARCH, hiddenSearch),
        )

        val gridSharedEdge = LauncherSettings(
            layoutMode = LayoutMode.GRID,
            appearance = AppearanceSettings(
                showDock = true,
                dockPosition = DockPosition.BOTTOM,
                searchBarPosition = SearchBarPosition.BOTTOM,
            ),
        )
        assertEquals(
            listOf(
                CustomizeOption.SEARCH_SHOW,
                CustomizeOption.SEARCH_POSITION,
                CustomizeOption.BAR_ORDER,
                CustomizeOption.SEARCH_CORNER,
                CustomizeOption.SEARCH_SURFACE,
            ),
            CustomizeOptions.optionsFor(HomeElement.SEARCH, gridSharedEdge),
        )

        val verticalSameEdge = gridSharedEdge.copy(layoutMode = LayoutMode.VERTICAL)
        assertEquals(
            listOf(
                CustomizeOption.SEARCH_SHOW,
                CustomizeOption.SEARCH_POSITION,
                CustomizeOption.SEARCH_CORNER,
                CustomizeOption.SEARCH_SURFACE,
            ),
            CustomizeOptions.optionsFor(HomeElement.SEARCH, verticalSameEdge),
        )
    }

    @Test
    fun gridSheetFiltersIconAndLabelOptionsBasedOnTextOnlyAndLabelToggle() {
        val defaults = LauncherSettings()
        assertEquals(
            listOf(
                CustomizeOption.GRID_COLUMNS,
                CustomizeOption.GRID_ROWS,
                CustomizeOption.HOME_ICON_SIZE,
                CustomizeOption.GRID_LABELS,
                CustomizeOption.GRID_TEXT_ONLY,
                CustomizeOption.LABEL_COLOR,
            ),
            CustomizeOptions.optionsFor(HomeElement.GRID, defaults),
        )

        val noLabels = defaults.copy(grid = GridLayoutState(showLabels = false))
        assertEquals(
            listOf(
                CustomizeOption.GRID_COLUMNS,
                CustomizeOption.GRID_ROWS,
                CustomizeOption.HOME_ICON_SIZE,
                CustomizeOption.GRID_LABELS,
                CustomizeOption.GRID_TEXT_ONLY,
            ),
            CustomizeOptions.optionsFor(HomeElement.GRID, noLabels),
        )

        val textOnly = defaults.copy(
            grid = GridLayoutState(showLabels = false),
            appearance = AppearanceSettings(homeTextOnly = true),
        )
        assertEquals(
            listOf(
                CustomizeOption.GRID_COLUMNS,
                CustomizeOption.GRID_ROWS,
                CustomizeOption.GRID_TEXT_ONLY,
                CustomizeOption.LABEL_COLOR,
            ),
            CustomizeOptions.optionsFor(HomeElement.GRID, textOnly),
        )
    }

    @Test
    fun listSheetOptionsAndSettingsPageMapping() {
        assertEquals(
            listOf(
                CustomizeOption.LIST_POSITION,
                CustomizeOption.LIST_ICONS,
                CustomizeOption.HOME_ICON_SIZE,
                CustomizeOption.TEXT_SIZE,
                CustomizeOption.LIST_DENSITY,
                CustomizeOption.LABEL_COLOR,
                CustomizeOption.SCRUBBER_SIDE,
                CustomizeOption.SCRUBBER_SEARCH_ANCHOR,
                CustomizeOption.SCRUBBER_AUTO_HIDE,
            ),
            CustomizeOptions.optionsFor(HomeElement.LIST, LauncherSettings(layoutMode = LayoutMode.VERTICAL)),
        )

        val iconsOff = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            vertical = VerticalLayoutState(showIcons = false),
        )
        assertEquals(
            listOf(
                CustomizeOption.LIST_POSITION,
                CustomizeOption.LIST_ICONS,
                CustomizeOption.LIST_TEXT_ALIGNMENT,
                CustomizeOption.TEXT_SIZE,
                CustomizeOption.LIST_DENSITY,
                CustomizeOption.LABEL_COLOR,
                CustomizeOption.SCRUBBER_SIDE,
                CustomizeOption.SCRUBBER_SEARCH_ANCHOR,
                CustomizeOption.SCRUBBER_AUTO_HIDE,
            ),
            CustomizeOptions.optionsFor(HomeElement.LIST, iconsOff),
        )

        val minimalDefault = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            style = LauncherStyle.MINIMAL,
        )
        assertTrue(CustomizeOption.LIST_TEXT_ALIGNMENT in CustomizeOptions.optionsFor(HomeElement.LIST, minimalDefault))

        assertEquals(SettingsPage.DOCK, CustomizeOptions.settingsPageFor(HomeElement.DOCK))
        assertEquals(SettingsPage.SEARCH, CustomizeOptions.settingsPageFor(HomeElement.SEARCH))
        assertEquals(SettingsPage.HOME_SCREEN, CustomizeOptions.settingsPageFor(HomeElement.GRID))
        assertEquals(SettingsPage.HOME_SCREEN, CustomizeOptions.settingsPageFor(HomeElement.LIST))
    }

    @Test
    fun customizeSessionRecordsSingleUndoSnapshotAcrossMultipleLiveSliderTicks() {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val initial = LauncherSettings()

        session.begin(HomeElement.DOCK, initial)
        assertEquals(HomeElement.DOCK, session.activeElement)

        // Simulate slider ticks (opacity, corner, icon size) and toggles happening live behind the sheet:
        val tick1 = initial.copy(appearance = initial.appearance.copy(dockBackgroundOpacity = 0.2f))
        val tick2 = tick1.copy(appearance = tick1.appearance.copy(dockBackgroundOpacity = 0.5f))
        val tick3 = tick2.copy(appearance = tick2.appearance.copy(dockBackgroundOpacity = 0.75f))
        val tick4 = tick3.copy(
            appearance = tick3.appearance.copy(
                dockCornerRadiusDp = 16,
                showDockLabels = true,
                dockSurface = SurfaceStyle.SOLID,
            ),
        )
        // While sheet is still open, no undo snapshot has been recorded yet.
        assertNull(undo.current)

        val result = session.finish(tick4)
        assertNotNull(result)
        assertEquals(HomeElement.DOCK, result!!.first)
        assertNull(session.activeElement)

        // Exactly one snapshot exists and restores the pre-session baseline, not tick3 or tick2.
        val snapshot = undo.consume(result.second)
        assertNotNull(snapshot)
        assertEquals(initial, snapshot!!.settings)
        assertNull(undo.current)
        assertNull(undo.consume(result.second))
    }

    @Test
    fun customizeSessionRecordsNoUndoSnapshotWhenNetUnchangedOrCancelled() {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val initial = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            vertical = VerticalLayoutState(
                listPosition = ListPosition.BOTTOM,
                showIcons = false,
                scrubberSide = ScrubberSide.LEFT,
            ),
        )

        // Open and close with no changes:
        session.begin(HomeElement.LIST, initial)
        assertNull(session.finish(initial))
        assertNull(undo.current)

        // Open, change, revert back to original, then close:
        session.begin(HomeElement.LIST, initial)
        val changed = initial.copy(
            vertical = initial.vertical.copy(listPosition = ListPosition.TOP, showIcons = true),
        )
        assertNotNull(changed)
        assertNull(session.finish(initial))
        assertNull(undo.current)

        // Open, make changes, cancel:
        session.begin(HomeElement.GRID, initial)
        session.cancel()
        assertNull(session.activeElement)
        assertNull(session.finish(changed))
        assertNull(undo.current)
    }

    @Test
    fun sequentialCustomizeSessionsSupersedePreviousUndoToken() {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val s0 = LauncherSettings()

        session.begin(HomeElement.GRID, s0)
        val s1 = s0.copy(
            grid = s0.grid.copy(columns = 5, rows = 6),
            appearance = s0.appearance.copy(labelColor = LabelColor.ACCENT),
        )
        val first = session.finish(s1)!!

        session.begin(HomeElement.SEARCH, s1)
        val s2 = s1.copy(appearance = s1.appearance.copy(searchBarPosition = SearchBarPosition.TOP))
        val second = session.finish(s2)!!

        // First token is superseded by the second session's snapshot.
        assertNull(undo.consume(first.second))
        val restored = undo.consume(second.second)
        assertNotNull(restored)
        assertEquals(s1, restored!!.settings)
    }

    @Test
    fun gridSessionCarriesWidgetRectsIntoTheUndoSnapshot() {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val s0 = LauncherSettings()
        val wide = mapOf(7 to CellRect(0, 0, 5, 2))

        session.begin(HomeElement.GRID, s0)
        session.attachWidgetRects(HomeElement.GRID, CompletableDeferred(wide))
        val rects = runBlocking { session.takeWidgetRects()?.await() }
        val (element, baseline) = session.detach()!!
        val token = session.commitDetached(element, baseline, s0.copy(grid = s0.grid.copy(columns = s0.grid.columns - 1)), rects)!!

        assertEquals(wide, undo.consume(token.second)!!.widgetRects)
    }

    @Test
    fun gridUndoKeepsTheAppOverridesThatExistWhenTheSheetCloses() {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val app = "com.a/.Main"
        val initial = LauncherSettings(
            appOverrides = mapOf(app to AppOverride(icon = CustomIconRef.Gallery("a".repeat(64)))),
        )
        val updated = initial.copy(
            grid = initial.grid.copy(columns = initial.grid.columns - 1),
            appOverrides = mapOf(app to AppOverride(label = "New name")),
        )

        session.begin(HomeElement.GRID, initial)
        val (_, token) = session.finish(updated)!!

        val restored = undo.consume(token)!!.settings
        assertEquals(initial.grid, restored.grid)
        assertEquals(updated.appOverrides, restored.appOverrides)
    }

    @Test
    fun lateWidgetRectsForAClosedSessionAreIgnored() {
        val session = CustomizeUndoSession(UndoTracker())
        session.begin(HomeElement.GRID, LauncherSettings())
        session.detach()
        session.attachWidgetRects(HomeElement.GRID, CompletableDeferred(mapOf(1 to CellRect(0, 0, 2, 2))))
        assertNull(session.takeWidgetRects())
    }

    @Test
    fun widgetRectsStillPendingAtCommitAreAwaitedIntoTheSnapshot() = runBlocking {
        val undo = UndoTracker()
        val session = CustomizeUndoSession(undo)
        val s0 = LauncherSettings()
        val wide = mapOf(7 to CellRect(0, 0, 5, 2))
        val pending = CompletableDeferred<Map<Int, CellRect>>()

        session.begin(HomeElement.GRID, s0)
        session.attachWidgetRects(HomeElement.GRID, pending)
        // The sheet closes before the capture finishes.
        val taken = session.takeWidgetRects()
        val (element, baseline) = session.detach()!!
        pending.complete(wide)
        val token = session.commitDetached(
            element, baseline, s0.copy(grid = s0.grid.copy(columns = s0.grid.columns - 1)), taken?.await(),
        )!!

        assertEquals(wide, undo.consume(token.second)!!.widgetRects)
    }
}
