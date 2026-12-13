package org.openminimal.launcher.widget

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pure stack rules of the vertical home's widget area. */
class VerticalWidgetsStackTest {
    private fun placement(id: Int, y: Int, span: Int) =
        WidgetPlacement(id, "p/.$id", CellRect(0, y, 1, span, VerticalWidgets.PAGE))

    @Test
    fun reservedPageIsTheLastValidPageAndNeverAClassicOne() {
        assertEquals(WidgetGrid.MAX_PAGES - 1, VerticalWidgets.PAGE)
        assertTrue(VerticalWidgets.isVertical(CellRect(0, 0, 1, 1, VerticalWidgets.PAGE)))
        assertFalse(VerticalWidgets.isVertical(CellRect(0, 0, 1, 1, 0)))
    }

    @Test
    fun restackPacksWidgetsContiguouslyInTheGivenOrder() {
        val placements = listOf(placement(1, 0, 2), placement(2, 4, 3), placement(3, 9, 1))
        val packed = VerticalWidgets.restack(placements, order = listOf(3, 1, 2))
        assertEquals(listOf(3, 1, 2), packed.map { it.appWidgetId })
        assertEquals(listOf(0, 1, 3), packed.map { it.rect.y })
        assertEquals(listOf(1, 2, 3), packed.map { it.rect.spanY })
        assertTrue(packed.all { it.rect.x == 0 && it.rect.spanX == 1 && it.rect.page == VerticalWidgets.PAGE })
    }

    @Test
    fun restackKeepsUnlistedWidgetsAfterListedOnesAndIgnoresUnknownIds() {
        val placements = listOf(placement(1, 0, 1), placement(2, 1, 1), placement(3, 2, 1))
        val packed = VerticalWidgets.restack(placements, order = listOf(99, 3))
        assertEquals(listOf(3, 1, 2), packed.map { it.appWidgetId })
    }

    @Test
    fun restackAppliesAndClampsHeights() {
        val placements = listOf(placement(1, 0, 2), placement(2, 2, 2))
        val packed = VerticalWidgets.restack(placements, spans = mapOf(1 to 100, 2 to 0))
        assertEquals(VerticalWidgets.MAX_UNITS, packed[0].rect.spanY)
        assertEquals(1, packed[1].rect.spanY)
        assertEquals(VerticalWidgets.MAX_UNITS, packed[1].rect.y)
    }

    @Test
    fun restackIgnoresClassicPlacements() {
        val classic = WidgetPlacement(7, "c/.W", CellRect(0, 0, 2, 2, 0))
        val packed = VerticalWidgets.restack(listOf(classic, placement(1, 3, 2)))
        assertEquals(listOf(1), packed.map { it.appWidgetId })
        assertEquals(0, packed.single().rect.y)
    }

    @Test
    fun moveShiftsOneWidgetAndClampsAtTheEnds() {
        val order = listOf(1, 2, 3)
        assertEquals(listOf(2, 1, 3), VerticalWidgets.move(order, 2, -1))
        assertEquals(listOf(1, 3, 2), VerticalWidgets.move(order, 2, 1))
        assertEquals(order, VerticalWidgets.move(order, 1, -1))
        assertEquals(order, VerticalWidgets.move(order, 3, 1))
        assertEquals(order, VerticalWidgets.move(order, 42, 1))
        assertEquals(listOf(2, 3, 1), VerticalWidgets.move(order, 1, 5))
    }

    @Test
    fun stackHasARowBudget() {
        val full = (1..3).map { placement(it, (it - 1) * 8, 8) }
        assertFalse(VerticalWidgets.hasRoomFor(full, 1))
        assertTrue(VerticalWidgets.hasRoomFor(full.take(2), 8))
    }

    @Test
    fun gridUsesOneColumnOfFixedRowHeight() {
        val grid = VerticalWidgets.grid(360f)
        assertEquals(1, grid.columns)
        assertEquals(360f, grid.widthDp(1), 0.01f)
        assertEquals(2 * VerticalWidgets.UNIT_DP, grid.heightDp(2), 0.01f)
    }

    @Test
    fun fitsVerticalHomeRejectsOversizedWidgetsAndHonorsResizeFloor() {
        val compact = ProviderSizing(minWidthDp = 180f, minHeightDp = 110f, resizeVertical = true, minResizeHeightDp = 72f)
        val resizableTall = ProviderSizing(minWidthDp = 250f, minHeightDp = 300f, resizeVertical = true, minResizeHeightDp = 180f)
        val giantFixed = ProviderSizing(minWidthDp = 250f, minHeightDp = 320f, resizeVertical = false)
        val giantMinResize = ProviderSizing(minWidthDp = 250f, minHeightDp = 320f, resizeVertical = true, minResizeHeightDp = 260f)

        assertTrue(VerticalWidgets.fitsVerticalHome(compact))
        assertTrue(VerticalWidgets.fitsVerticalHome(resizableTall))
        assertFalse(VerticalWidgets.fitsVerticalHome(giantFixed))
        assertFalse(VerticalWidgets.fitsVerticalHome(giantMinResize))

        // Resize floor prevents crushing a 180dp-min widget below 3 rows, and caps height at MAX_HOME_UNITS (3).
        assertEquals(3..3, VerticalWidgets.homeSpanBounds(resizableTall, internal = null))
        assertEquals(1..3, VerticalWidgets.homeSpanBounds(compact, internal = null))
        assertEquals(1..2, VerticalWidgets.homeSpanBounds(null, InternalWidget.AT_A_GLANCE))
        assertEquals(1..3, VerticalWidgets.homeSpanBounds(null, InternalWidget.AGENDA))
    }
}

/** The coordinator keeps Classic grid widgets and the vertical area apart while sharing one host. */
class VerticalWidgetsCoordinatorTest {
    private val weather = "com.weather/.W"
    private val tall = "com.tall/.W"
    private lateinit var file: File
    private val jobs = mutableListOf<Job>()
    private val bound = mutableSetOf<Int>()
    private val providerOf = mutableMapOf<Int, String>()
    private val host = mutableSetOf<Int>()
    private var nextId = 1
    private val providers = mutableMapOf<String, WidgetProviderSnapshot>()

    private val platform = object : WidgetPlatform {
        override val sdkInt = 34
        override fun provider(provider: String) = providers[provider]
        override fun boundProvider(appWidgetId: Int) = if (appWidgetId in bound) providerOf[appWidgetId]?.let(providers::get) else null
        override fun allocateId(): Int = nextId++.also { host += it }
        override fun deleteId(appWidgetId: Int) {
            host -= appWidgetId
            bound -= appWidgetId
        }
        override fun hostIds(): Set<Int>? = host.toSet()
        override fun tryBind(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean {
            bound += appWidgetId
            providerOf[appWidgetId] = provider
            return true
        }
        override fun launchBindConsent(appWidgetId: Int, provider: String, size: WidgetSizeDp) = false
        override fun launchConfigure(appWidgetId: Int) = false
    }

    private val classicGrid = WidgetGridSpec(4, 80f, 100f, rows = 5)
    private val verticalGrid = VerticalWidgets.grid(360f)

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("vertical-widget-test").toFile(), "w.preferences_pb")
        // 100dp tall: two 72dp rows. The other asks for far more than the area allows.
        providers[weather] = WidgetProviderSnapshot(weather, weather, ProviderSizing(160f, 100f), false, false, false)
        providers[tall] = WidgetProviderSnapshot(tall, tall, ProviderSizing(160f, 2000f), false, false, false)
    }

    @After
    fun tearDown() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    private fun coordinator(): Pair<WidgetCoordinator, WidgetStore> {
        val job = Job().also { jobs += it }
        val store = WidgetStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file })
        return WidgetCoordinator(store, platform) to store
    }

    private suspend fun WidgetCoordinator.addVertical(provider: String) =
        add(provider, verticalGrid, VerticalWidgets.PAGE, maxPages = WidgetGrid.MAX_PAGES)

    @Test
    fun verticalWidgetsLandOnTheReservedPageStackedFromTheTop() = runBlocking {
        val (c, store) = coordinator()
        c.addVertical(weather)
        c.addVertical(weather)
        val placements = store.read().placements
        assertEquals(listOf(0, 2), placements.map { it.rect.y })
        assertEquals(listOf(2, 2), placements.map { it.rect.spanY })
        assertTrue(placements.all { it.rect.page == VerticalWidgets.PAGE && it.rect.spanX == 1 })
    }

    @Test
    fun verticalWidgetsNeverAppearInTheClassicState() = runBlocking {
        val (c, _) = coordinator()
        c.add(weather, classicGrid)
        c.addVertical(weather)
        assertEquals(1, c.state.value.items.size)
        assertEquals(0, c.state.value.items.single().placement.rect.page)
        assertEquals(1, c.verticalState.value.items.size)
        assertEquals(VerticalWidgets.PAGE, c.verticalState.value.items.single().placement.rect.page)
    }

    @Test
    fun aTallProviderIsCappedToTheMaximumHeight() = runBlocking {
        val (c, store) = coordinator()
        c.addVertical(tall)
        assertEquals(VerticalWidgets.MAX_HOME_UNITS, store.read().placements.single().rect.spanY)
    }

    @Test
    fun classicAddNeverSpillsOntoTheReservedPage() = runBlocking {
        val (c, store) = coordinator()
        // Starting on the last classic page with no room left means no room at all, not the reserved page.
        val full = (0 until VerticalWidgets.PAGE).flatMap { page ->
            (0 until 5).map { row -> CellRect(0, row, 4, 1, page) }
        }
        c.add(weather, classicGrid, page = VerticalWidgets.PAGE - 1, occupiedExtra = full, maxPages = WidgetGrid.MAX_PAGES)
        assertTrue(store.read().placements.isEmpty())
    }

    @Test
    fun removingFromTheMiddleClosesTheGap() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.addVertical(weather) }
        c.remove(2)
        assertEquals(listOf(1, 3), VerticalWidgets.ordered(store.read().placements).map { it.appWidgetId })
        assertEquals(listOf(0, 2), VerticalWidgets.ordered(store.read().placements).map { it.rect.y })
        c.addVertical(weather)
        assertEquals(listOf(0, 2, 4), VerticalWidgets.ordered(store.read().placements).map { it.rect.y })
    }

    @Test
    fun restackReordersAndResizesAndKeepsTheStackPacked() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.addVertical(weather) }
        c.restackVertical(order = listOf(3, 1, 2), spans = mapOf(1 to 3))
        val stack = VerticalWidgets.ordered(store.read().placements)
        assertEquals(listOf(3, 1, 2), stack.map { it.appWidgetId })
        assertEquals(listOf(0, 2, 5), stack.map { it.rect.y })
        assertEquals(listOf(2, 3, 2), stack.map { it.rect.spanY })
        assertEquals(listOf(3, 1, 2), c.verticalState.value.items.map { it.placement.appWidgetId })
    }

    @Test
    fun restackThatOverflowsTheStackIsRejected() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.addVertical(weather) }
        c.restackVertical(order = emptyList(), spans = mapOf(1 to 8, 2 to 8, 3 to 8))
        // Three 8-row widgets is exactly the budget and is accepted; a fourth row anywhere is not.
        assertEquals(24, store.read().placements.sumOf { it.rect.spanY })
        c.addVertical(weather)
        assertEquals(3, store.read().placements.size)
    }

    @Test
    fun classicFitAndUndoLeaveVerticalWidgetsAlone() = runBlocking {
        val (c, store) = coordinator()
        c.add(weather, classicGrid)
        c.addVertical(weather)
        val before = VerticalWidgets.ordered(store.read().placements)
        c.fitToGrid(WidgetGridSpec(3, 80f, 100f, rows = 4))
        c.restoreRects(mapOf(1 to CellRect(0, 0, 2, 1)), columns = 4, rows = 5)
        assertEquals(before, VerticalWidgets.ordered(store.read().placements))
    }

    @Test
    fun widgetsCannotBeDraggedBetweenTheClassicGridAndTheVerticalArea() = runBlocking {
        val (c, store) = coordinator()
        c.add(weather, classicGrid)
        c.addVertical(weather)
        val classicBefore = store.read().placement(1)!!.rect
        val verticalBefore = store.read().placement(2)!!.rect
        c.placeAt(1, CellRect(0, 0, 1, 2, VerticalWidgets.PAGE), columns = 1, rows = 24)
        c.placeAt(2, CellRect(0, 0, 2, 1, 0), columns = 4, rows = 5)
        c.setRect(2, verticalBefore.copy(spanY = 4), columns = 1, rows = 24)
        assertEquals(classicBefore, store.read().placement(1)!!.rect)
        assertEquals(verticalBefore, store.read().placement(2)!!.rect)
    }

    @Test
    fun reconcileKeepsVerticalWidgetsThatTheHostStillHolds() = runBlocking {
        val (c, store) = coordinator()
        c.addVertical(weather)
        c.reconcile()
        assertEquals(1, store.read().placements.size)
        assertEquals(1, c.verticalState.value.items.size)
    }

    @Test
    fun removeWithUndoRemovesVerticalWidgetAndRestoresAtOriginalIndex() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.addVertical(weather) }
        c.removeWithUndo(2, awaitUndo = { true }) { _, _ -> null }
        val restored = VerticalWidgets.ordered(store.read().placements)
        assertEquals(listOf(1, 2, 3), restored.map { it.appWidgetId })
        assertEquals(listOf(0, 2, 4), restored.map { it.rect.y })
        assertTrue(2 in host)
    }

    @Test
    fun removeWithUndoCommitsRemovalAndRestacksWhenNotUndone() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.addVertical(weather) }
        c.removeWithUndo(2, awaitUndo = { false }) { _, _ -> null }
        val remaining = VerticalWidgets.ordered(store.read().placements)
        assertEquals(listOf(1, 3), remaining.map { it.appWidgetId })
        assertEquals(listOf(0, 2), remaining.map { it.rect.y })
        assertFalse(2 in host)
    }

    @Test
    fun nativeListWidgetsLandOnVerticalPageAndRejectClassicGrid() = runBlocking {
        val (c, store) = coordinator()
        // Vertical-only native widget cannot be placed on Classic grid.
        c.addInternal(InternalWidget.AGENDA, classicGrid, page = 0)
        assertTrue(store.read().placements.isEmpty())

        // Adding native list widgets on the vertical page stacks them cleanly.
        c.addInternal(InternalWidget.AGENDA, verticalGrid, page = VerticalWidgets.PAGE)
        c.addInternal(InternalWidget.AI_HUB, verticalGrid, page = VerticalWidgets.PAGE)
        c.addInternal(InternalWidget.SCREEN_TIME, verticalGrid, page = VerticalWidgets.PAGE)
        val stack = VerticalWidgets.ordered(store.read().placements)
        assertEquals(
            listOf(InternalWidget.AGENDA.id, InternalWidget.AI_HUB.id, InternalWidget.SCREEN_TIME.id),
            stack.map { it.appWidgetId },
        )
        assertEquals(listOf(0, 2, 4), stack.map { it.rect.y })

        // Removing the middle native widget closes the gap cleanly.
        c.removeWithUndo(InternalWidget.AI_HUB.id, awaitUndo = { false }) { _, _ -> null }
        val after = VerticalWidgets.ordered(store.read().placements)
        assertEquals(listOf(InternalWidget.AGENDA.id, InternalWidget.SCREEN_TIME.id), after.map { it.appWidgetId })
        assertEquals(listOf(0, 2), after.map { it.rect.y })
    }

    @Test
    fun addRestoredClampsOversizedVerticalSpanToMaxHomeUnits() = runBlocking {
        val (c, store) = coordinator()
        c.addRestored(
            provider = tall,
            saved = CellRect(0, 0, 1, VerticalWidgets.MAX_UNITS, VerticalWidgets.PAGE),
            grid = verticalGrid,
            maxPages = VerticalWidgets.PAGE + 1,
        )
        assertEquals(VerticalWidgets.MAX_HOME_UNITS, store.read().placements.single().rect.spanY)
    }
}
