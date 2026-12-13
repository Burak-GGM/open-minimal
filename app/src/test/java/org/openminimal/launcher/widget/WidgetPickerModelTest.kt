package org.openminimal.launcher.widget

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPickerModelTest {
    private val sizing = ProviderSizing(160f, 100f)

    private fun entry(pkg: String, app: String, label: String) =
        PickerEntry("$pkg/.$label", pkg, app, label, null, sizing)

    private val groups = WidgetPickerModel.group(
        listOf(
            entry("com.chat", "ChatGPT", "Voice"),
            entry("com.chat", "ChatGPT", "Quick ask"),
            entry("com.chrome", "Chrome", "Search bar"),
            entry("com.clock", "Clock", "Digital"),
            entry("com.clock", "Clock", "Analog"),
        ),
        Locale.ENGLISH,
    )

    @Test
    fun groupsAndEntriesAreSortedByLabel() {
        assertEquals(listOf("ChatGPT", "Chrome", "Clock"), groups.map { it.appLabel })
        assertEquals(listOf("Quick ask", "Voice"), groups[0].entries.map { it.label })
    }

    @Test
    fun blankQueryKeepsEverything() {
        assertEquals(groups, WidgetPickerModel.filter(groups, "  ", Locale.ENGLISH))
    }

    @Test
    fun appNameMatchKeepsAllItsWidgets() {
        val r = WidgetPickerModel.filter(groups, "clo", Locale.ENGLISH)
        assertEquals(listOf("Clock"), r.map { it.appLabel })
        assertEquals(2, r.single().entries.size)
    }

    @Test
    fun widgetLabelMatchKeepsOnlyMatchingWidgets() {
        val r = WidgetPickerModel.filter(groups, "search", Locale.ENGLISH)
        assertEquals(listOf("Chrome"), r.map { it.appLabel })
        val r2 = WidgetPickerModel.filter(groups, "VOICE", Locale.ENGLISH)
        assertEquals(listOf("Voice"), r2.single().entries.map { it.label })
    }

    @Test
    fun noMatchGivesNoGroups() {
        assertTrue(WidgetPickerModel.filter(groups, "zzz", Locale.ENGLISH).isEmpty())
    }

    @Test
    fun turkishDottedCapitalIMatches() {
        val tr = Locale.forLanguageTag("tr")
        val g = WidgetPickerModel.group(listOf(entry("p", "İş", "Takvim")), tr)
        assertEquals(1, WidgetPickerModel.filter(g, "iş", tr).size)
    }

    @Test
    fun internalEntryUsesItsOwnDefaultSpan() {
        val e = PickerEntry(
            InternalWidget.AT_A_GLANCE.provider, "org.openminimal", "OpenMinimal", "At a Glance", null,
            InternalWidgets.sizing(InternalWidget.AT_A_GLANCE), InternalWidget.AT_A_GLANCE,
        )
        val grid = WidgetGridSpec(4, 80f, 100f, rows = 5)
        assertEquals(WidgetSpan(4, 1), WidgetPickerModel.spanOf(e, grid, 34))
    }

    /** The "4 × 2" size label, the drag ghost and the cells a picker drop takes all come from this one span. */
    @Test
    fun sizeLabelUsesTargetCellsOnApi31AndUp() {
        val grid = WidgetGridSpec(5, 70f, 90f, spacingDp = 8f, rows = 6)
        val e = PickerEntry("c/.w", "c", "Clock", "w", null, ProviderSizing(100f, 50f, targetCellWidth = 4, targetCellHeight = 2))
        assertEquals(WidgetSpan(4, 2), WidgetPickerModel.spanOf(e, grid, 31))
        // Before API 31 the provider's minimum size decides: 100dp needs two 70dp cells, 50dp fits one 90dp row.
        assertEquals(WidgetSpan(2, 1), WidgetPickerModel.spanOf(e, grid, 30))
    }

    @Test
    fun sizeLabelNeverExceedsTheGrid() {
        val grid = WidgetGridSpec(4, 80f, 100f, rows = 3)
        val wide = PickerEntry("c/.w", "c", "Clock", "w", null, ProviderSizing(100f, 50f, targetCellWidth = 6, targetCellHeight = 5))
        assertEquals(WidgetSpan(4, 3), WidgetPickerModel.spanOf(wide, grid, 34))
        val huge = PickerEntry("c/.h", "c", "Clock", "h", null, ProviderSizing(900f, 900f))
        assertEquals(WidgetSpan(4, 3), WidgetPickerModel.spanOf(huge, grid, 29))
    }

    private fun tabbed(pkg: String, tab: PickerTab) =
        PickerEntry("$pkg/.w", pkg, pkg, "w", null, sizing, tab = tab)

    @Test
    fun privateSpaceWidgetsStayOffTheWorkTabAndAreHiddenWhenPrivateSpaceIsOff() {
        val entries = listOf(
            tabbed("p", PickerTab.PERSONAL), tabbed("w", PickerTab.WORK), tabbed("x", PickerTab.PRIVATE),
        )
        assertEquals(listOf(PickerTab.PERSONAL, PickerTab.WORK), WidgetPickerModel.tabs(entries, showPrivate = false))
        assertEquals(
            listOf(PickerTab.PERSONAL, PickerTab.WORK, PickerTab.PRIVATE),
            WidgetPickerModel.tabs(entries, showPrivate = true),
        )
        val groups = WidgetPickerModel.group(entries)
        assertEquals(listOf("w"), WidgetPickerModel.inTab(groups, PickerTab.WORK).map { it.packageName })
        assertEquals(listOf("x"), WidgetPickerModel.inTab(groups, PickerTab.PRIVATE).map { it.packageName })
    }

    @Test
    fun personalTabIsAlwaysOffered() {
        assertEquals(listOf(PickerTab.PERSONAL), WidgetPickerModel.tabs(emptyList(), showPrivate = true))
    }
}
