package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.VerticalWidgets

class NewAppPlacementTest {
    private val none = emptyList<CellRect>()

    private fun entry(component: String, serial: Long? = null) =
        AppEntry(
            key = AppProfileKey.encode(component, serial),
            packageName = component.substringBefore('/'),
            label = component,
            profileSerial = serial,
        )

    private fun settings(
        pinned: List<String> = emptyList(),
        cells: Map<String, GridCell> = emptyMap(),
        dock: List<String> = emptyList(),
        addNewApps: Boolean = true,
        configured: Boolean = true,
        layout: LayoutMode = LayoutMode.GRID,
        onboarded: Boolean = true,
    ) = LauncherSettings(
        onboardingCompleted = onboarded,
        layoutMode = layout,
        grid = GridLayoutState(pinned = pinned, cells = cells, dock = dock, addNewApps = addNewApps, configured = configured),
    )

    // region which installs count

    @Test
    fun anInstalledAppIsNewButAnUpdateOrReenabledOneIsNot() {
        val old = entry("com.old/.Main")
        val fresh = entry("com.fresh/.Main")
        val previous = setOf(old.key)
        val added = listOf(AddedPackage("com.fresh", null), AddedPackage("com.old", null))
        assertEquals(listOf(fresh.key), NewAppPlacement.newKeys(previous, listOf(old, fresh), added))
    }

    @Test
    fun nothingIsNewBeforeTheFirstLoadOrWithoutAnAddedPackage() {
        val app = entry("com.fresh/.Main")
        assertTrue(NewAppPlacement.newKeys(emptySet(), listOf(app), listOf(AddedPackage("com.fresh", null))).isEmpty())
        assertTrue(NewAppPlacement.newKeys(setOf("x/.Y"), listOf(app), emptyList()).isEmpty())
    }

    @Test
    fun onlyTheFirstActivityOfAPackageIsTaken() {
        val first = entry("com.fresh/.Main")
        val second = entry("com.fresh/.Settings")
        val keys = NewAppPlacement.newKeys(setOf("x/.Y"), listOf(first, second), listOf(AddedPackage("com.fresh", null)))
        assertEquals(listOf(first.key), keys)
    }

    @Test
    fun theProfileMustMatchTheReportedInstall() {
        val personal = entry("com.fresh/.Main")
        val work = entry("com.fresh/.Main", serial = 10)
        val previous = setOf("x/.Y")
        assertEquals(listOf(work.key), NewAppPlacement.newKeys(previous, listOf(personal, work), listOf(AddedPackage("com.fresh", 10))))
        assertEquals(listOf(personal.key), NewAppPlacement.newKeys(previous, listOf(personal, work), listOf(AddedPackage("com.fresh", null))))
    }

    // endregion

    // region wants

    @Test
    fun anOrdinaryNewAppIsWanted() {
        assertTrue(NewAppPlacement.wants(settings(), "com.a/.A", emptySet()))
    }

    @Test
    fun settingOffVerticalLayoutAndUnseededGridNeverAdd() {
        assertFalse(NewAppPlacement.wants(settings(addNewApps = false), "com.a/.A", emptySet()))
        assertFalse(NewAppPlacement.wants(settings(layout = LayoutMode.VERTICAL), "com.a/.A", emptySet()))
        assertFalse(NewAppPlacement.wants(settings(configured = false), "com.a/.A", emptySet()))
        assertFalse(NewAppPlacement.wants(settings(onboarded = false), "com.a/.A", emptySet()))
    }

    @Test
    fun placedHiddenAndPrivateAppsAreNotWanted() {
        val folder = HomeFolder("f", "F", listOf("com.f/.A", "com.f/.B"))
        val base = settings(pinned = listOf("com.p/.A"), dock = listOf("com.d/.A")).let {
            it.copy(hiddenApps = listOf("com.h/.A"), grid = it.grid.copy(folders = mapOf("f" to folder)))
        }
        for (key in listOf("com.p/.A", "com.d/.A", "com.h/.A", "com.f/.B")) {
            assertFalse(key, NewAppPlacement.wants(base, key, emptySet()))
        }
        val private = AppProfileKey.encode("com.x/.A", 11)
        assertFalse(NewAppPlacement.wants(base, private, setOf(11L)))
        assertTrue(NewAppPlacement.wants(base, private, setOf(12L)))
    }

    // endregion

    // region where it goes

    @Test
    fun takesTheFirstFreeCellOfTheLastPage() {
        val resolved = mapOf("a" to GridCell(0, 0, 0), "b" to GridCell(0, 0, 1), "c" to GridCell(1, 0, 1))
        assertEquals(GridCell(2, 0, 1), NewAppPlacement.targetCell(resolved, 4, 3, none))
    }

    @Test
    fun skipsWidgetsOnTheLastPage() {
        val resolved = mapOf("a" to GridCell(0, 0, 0))
        val widget = CellRect(0, 0, 4, 1, page = 0)
        assertEquals(GridCell(0, 1, 0), NewAppPlacement.targetCell(resolved, 4, 3, listOf(widget)))
    }

    @Test
    fun aFullLastPageOpensANewPage() {
        val resolved = (0 until 4).associate { "k$it" to GridCell(it % 2, it / 2, 0) }
        assertEquals(GridCell(0, 0, 1), NewAppPlacement.targetCell(resolved, 2, 2, none))
    }

    @Test
    fun aWidgetOnlyLastPageCountsAsLast() {
        val resolved = mapOf("a" to GridCell(0, 0, 0))
        val widget = CellRect(0, 0, 2, 2, page = 1)
        assertEquals(GridCell(2, 0, 1), NewAppPlacement.targetCell(resolved, 4, 3, listOf(widget)))
    }

    @Test
    fun noRoomWhenPagesRunOutBeforeTheVerticalWidgetPage() {
        val resolved = mapOf("a" to GridCell(0, 0, VerticalWidgets.PAGE - 1))
        assertNull(NewAppPlacement.targetCell(resolved, 1, 1, none))
    }

    @Test
    fun withNewAppsPinsInOrderAndKeepsExistingCells() {
        val before = settings(
            pinned = listOf("com.a/.A", "com.b/.B"),
            cells = mapOf("com.a/.A" to GridCell(0, 0, 0), "com.b/.B" to GridCell(2, 0, 0)),
        )
        val after = NewAppPlacement.withNewApps(before, listOf("com.n/.N", "com.m/.M"), emptySet(), 4, 3, none)
        assertEquals(GridCell(0, 0, 0), after.grid.cells["com.a/.A"])
        assertEquals(GridCell(2, 0, 0), after.grid.cells["com.b/.B"])
        assertEquals(GridCell(1, 0, 0), after.grid.cells["com.n/.N"])
        assertEquals(GridCell(3, 0, 0), after.grid.cells["com.m/.M"])
        assertEquals(listOf("com.a/.A", "com.n/.N", "com.b/.B", "com.m/.M"), after.grid.pinned)
    }

    @Test
    fun withNewAppsFillsThePageThenOpensANewOne() {
        var current = settings()
        for (index in 0 until 5) {
            current = NewAppPlacement.withNewApps(current, listOf("com.n$index/.N"), emptySet(), 2, 2, none)
        }
        assertEquals(GridCell(0, 0, 1), current.grid.cells["com.n4/.N"])
        assertEquals(GridCell(1, 1, 0), current.grid.cells["com.n3/.N"])
    }

    @Test
    fun withNewAppsLeavesAnUnwantedAppAndTheOtherLayoutAlone() {
        val vertical = settings(layout = LayoutMode.VERTICAL)
        assertEquals(vertical, NewAppPlacement.withNewApps(vertical, listOf("com.n/.N"), emptySet(), 4, 3, none))
        val off = settings(addNewApps = false)
        assertEquals(off, NewAppPlacement.withNewApps(off, listOf("com.n/.N"), emptySet(), 4, 3, none))
        val grid = settings()
        val result = NewAppPlacement.withNewApps(grid, listOf("com.n/.N"), emptySet(), 4, 3, none)
        assertEquals(grid.vertical, result.vertical)
        assertEquals(grid.grid.dock, result.grid.dock)
    }

    // endregion
}
