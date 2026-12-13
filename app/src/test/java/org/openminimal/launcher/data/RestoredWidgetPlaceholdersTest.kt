package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetPlacement

class RestoredWidgetPlaceholdersTest {
    private val weather = "com.weather/.Card"
    private val clock = "com.clock/.Face"
    private val calendar = "com.calendar/.Agenda"

    private fun saved(
        provider: String,
        x: Int = 0,
        y: Int = 0,
        spanX: Int = 2,
        spanY: Int = 1,
        page: Int = 0,
        label: String? = null,
    ) = WidgetBackupMetadata(provider, x, y, spanX, spanY, page, label)

    private fun placed(
        id: Int,
        provider: String,
        x: Int = 0,
        y: Int = 0,
        spanX: Int = 2,
        spanY: Int = 1,
        page: Int = 0,
    ) = WidgetPlacement(id, provider, CellRect(x, y, spanX, spanY, page))

    @Test
    fun classicNeedsSetupRowsOnFreeCellsBecomePlaceholders() {
        val a = saved(weather, x = 0, y = 0, spanX = 2, spanY = 1)
        val b = saved(clock, x = 0, y = 2, spanX = 4, spanY = 2, page = 1)
        val setup = RestoredWidgetSetup.of(listOf(a, b), emptyList())

        val result = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = emptyList(),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )

        assertEquals(listOf(a.rect, b.rect), result.map { it.rect })
        assertEquals(listOf(weather, clock), result.map { it.provider })
    }

    @Test
    fun classicOmitsMoveExistingSetUpAndVerticalRows() {
        val existingWeather = placed(1, weather, x = 0, y = 4)
        val moveRow = saved(weather, x = 0, y = 0)
        val setupRow = saved(clock, x = 2, y = 0)
        val verticalRow = saved(calendar, x = 0, y = 0, spanX = 1, spanY = 2, page = VerticalWidgets.PAGE)
        val setup = RestoredWidgetSetup.of(listOf(moveRow, setupRow, verticalRow), listOf(existingWeather))

        // Before clock is set up: only clock is a Classic placeholder.
        val before = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = listOf(existingWeather),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )
        assertEquals(listOf(clock), before.map { it.provider })

        // After clock is set up: no Classic placeholders remain.
        val after = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = listOf(existingWeather, placed(2, clock, x = 2, y = 0)),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )
        assertTrue(after.isEmpty())
    }

    @Test
    fun classicFallsBackToSettingsWhenRealWidgetOccupiesSavedCells() {
        val existing = placed(1, calendar, x = 1, y = 0, spanX = 2, spanY = 1)
        val colliding = saved(weather, x = 0, y = 0, spanX = 2, spanY = 1)
        val clear = saved(clock, x = 0, y = 2, spanX = 2, spanY = 1)
        val setup = RestoredWidgetSetup.of(listOf(colliding, clear), listOf(existing))

        val result = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = listOf(existing),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )
        assertEquals(listOf(clock), result.map { it.provider })
    }

    @Test
    fun classicFallsBackToSettingsWhenPinnedStoredIconOccupiesSavedCell() {
        val blockedByIcon = saved(weather, x = 0, y = 0, spanX = 2, spanY = 1)
        val clear = saved(clock, x = 0, y = 2, spanX = 2, spanY = 1)
        val setup = RestoredWidgetSetup.of(listOf(blockedByIcon, clear), emptyList())

        val result = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = emptyList(),
            columns = 4,
            rows = 5,
            pinnedKeys = listOf("com.app/.One", "com.app/.Unpositioned"),
            storedIconCells = mapOf(
                "com.app/.One" to GridCell(1, 0, page = 0),
                // Stale cell for an app no longer pinned must not block a placeholder.
                "com.app/.Removed" to GridCell(0, 2, page = 0),
            ),
        )
        assertEquals(listOf(clock), result.map { it.provider })
    }

    @Test
    fun classicFallsBackToSettingsWhenOutOfBoundsForCurrentGrid() {
        val tooWide = saved(weather, x = 3, y = 0, spanX = 2, spanY = 1)
        val tooLow = saved(calendar, x = 0, y = 4, spanX = 2, spanY = 2)
        val fits = saved(clock, x = 0, y = 0, spanX = 2, spanY = 1)
        val setup = RestoredWidgetSetup.of(listOf(tooWide, tooLow, fits), emptyList())

        val result = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = emptyList(),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )
        assertEquals(listOf(clock), result.map { it.provider })
    }

    @Test
    fun overlappingRestoredWidgetsKeepFirstAndDropSecondToSettingsOnly() {
        val first = saved(weather, x = 0, y = 0, spanX = 2, spanY = 2)
        val overlap = saved(clock, x = 1, y = 1, spanX = 2, spanY = 1)
        val setup = RestoredWidgetSetup.of(listOf(first, overlap), emptyList())

        val result = RestoredWidgetPlaceholders.classicPlaceholders(
            setup = setup,
            currentPlacements = emptyList(),
            columns = 4,
            rows = 5,
            pinnedKeys = emptyList(),
            storedIconCells = emptyMap(),
        )
        assertEquals(listOf(weather), result.map { it.provider })
    }

    @Test
    fun verticalPlaceholdersAreSortedByRowAndCappedAtMaxStackRows() {
        val existing = listOf(
            placed(1, calendar, x = 0, y = 0, spanX = 1, spanY = 8, page = VerticalWidgets.PAGE),
            placed(2, "com.mail/.Inbox", x = 0, y = 8, spanX = 1, spanY = 8, page = VerticalWidgets.PAGE),
            placed(3, "com.tasks/.Today", x = 0, y = 16, spanX = 1, spanY = 4, page = VerticalWidgets.PAGE),
        )
        val second = saved(clock, x = 0, y = 3, spanX = 1, spanY = 2, page = VerticalWidgets.PAGE)
        val first = saved(weather, x = 0, y = 0, spanX = 1, spanY = 2, page = VerticalWidgets.PAGE)
        val overflow = saved("com.notes/.List", x = 0, y = 6, spanX = 1, spanY = 2, page = VerticalWidgets.PAGE)
        val classic = saved("com.other/.Grid", x = 0, y = 0, spanX = 2, spanY = 1, page = 0)
        val setup = RestoredWidgetSetup.of(listOf(second, first, overflow, classic), existing)

        // 20 existing (8 + 8 + 4) + 2 (first) + 2 (second) = 24 (MAX_STACK_ROWS); overflow (+2) stays in Settings only.
        val result = RestoredWidgetPlaceholders.verticalPlaceholders(setup, existing)
        assertEquals(listOf(weather, clock), result.map { it.provider })
    }

    @Test
    fun providerPackageAndFallbackLabelParsePersonalAndProfileKeys() {
        assertEquals("com.weather" to null, RestoredWidgetPlaceholders.providerPackageAndSerial("com.weather/.Card"))
        assertEquals("com.weather" to 11L, RestoredWidgetPlaceholders.providerPackageAndSerial("com.weather/com.weather.Card#11"))
        assertEquals(
            "Weather",
            RestoredWidgetPlaceholders.fallbackLabel(saved(weather, label = "Weather")),
        )
        assertEquals(
            "Card",
            RestoredWidgetPlaceholders.fallbackLabel(saved("com.weather/.ui.Card", label = null)),
        )
    }
}
