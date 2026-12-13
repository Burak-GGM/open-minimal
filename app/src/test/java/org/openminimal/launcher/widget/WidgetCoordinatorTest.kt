package org.openminimal.launcher.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.IOException
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.openminimal.launcher.data.ClassicPageEdit
import org.openminimal.launcher.data.ClassicPages
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.WidgetBackupMetadata

/** In-memory stand-in for the system widget host. Ids are only ever released through [deleteId]. */
private class FakePlatform : WidgetPlatform {
    override var sdkInt = 34
    val providers = mutableMapOf<String, WidgetProviderSnapshot>()
    val bound = mutableSetOf<Int>()
    val host = mutableSetOf<Int>()
    val deleted = mutableListOf<Int>()
    var nextId = 1
    var bindAllowedImmediately = true
    var consentLaunchable = true
    var configureLaunchable = true
    var deleteFails = false
    var hostIdsUnknown = false
    var consentLaunches = 0
    var configureLaunches = 0

    override fun provider(provider: String) = providers[provider]
    override fun boundProvider(appWidgetId: Int) = if (appWidgetId in bound) providerOf[appWidgetId]?.let(providers::get) else null
    val providerOf = mutableMapOf<Int, String>()
    override fun allocateId(): Int = nextId++.also { host += it }
    override fun deleteId(appWidgetId: Int) {
        if (deleteFails) throw IllegalStateException("system busy")
        deleted += appWidgetId
        host -= appWidgetId
        bound -= appWidgetId
    }
    override fun hostIds(): Set<Int>? = if (hostIdsUnknown) null else host.toSet()
    override fun tryBind(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean {
        if (!bindAllowedImmediately) return false
        markBound(appWidgetId, provider)
        return true
    }
    override fun launchBindConsent(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean {
        consentLaunches++
        return consentLaunchable
    }
    override fun launchConfigure(appWidgetId: Int): Boolean {
        configureLaunches++
        return configureLaunchable
    }
    fun markBound(id: Int, provider: String) {
        bound += id
        providerOf[id] = provider
    }
}

class WidgetCoordinatorTest {
    private val clock = "com.clock/.W"
    private val grid = WidgetGridSpec(4, 80f, 100f)
    private lateinit var file: File
    private val jobs = mutableListOf<Job>()
    private lateinit var platform: FakePlatform

    private fun snapshot(name: String, configure: Boolean = false, optional: Boolean = false, reconfigurable: Boolean = false) =
        WidgetProviderSnapshot(name, name, ProviderSizing(160f, 100f, resizeHorizontal = true, resizeVertical = true), configure, optional, reconfigurable)

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("widget-test").toFile(), "w.preferences_pb")
        platform = FakePlatform().apply { providers[clock] = snapshot(clock) }
    }

    @After
    fun tearDown() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    /** A new coordinator on the same file simulates a process restart; the platform (the system) survives. */
    private fun coordinator(failures: (() -> Boolean)? = null): Pair<WidgetCoordinator, WidgetStore> {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
        val job = Job().also { jobs += it }
        val backing = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val store = WidgetStore(object : DataStore<Preferences> {
            override val data = backing.data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                if (failures?.invoke() == true) throw IOException("Simulated disk failure")
                return backing.updateData(transform)
            }
        })
        return WidgetCoordinator(store, platform) to store
    }

    private suspend fun drain(c: WidgetCoordinator): List<WidgetEvent> {
        val out = mutableListOf<WidgetEvent>()
        // events is a buffered channel; collect what is queued without waiting for more.
        kotlinx.coroutines.withTimeoutOrNull(50) { c.events.collect { out += it } }
        return out
    }

    @Test
    fun backupRestoreRecreatesBuiltInAtAFreePositionAndUndoPreservesAppWidgets() = runBlocking {
        val (coordinator, store) = coordinator()
        coordinator.add(clock, grid)
        coordinator.add(clock, VerticalWidgets.grid(320f), page = VerticalWidgets.PAGE)
        val existing = store.read().placements
        val hostIds = platform.host.toSet()
        val kind = InternalWidget.AT_A_GLANCE
        val blockedPosition = CellRect(0, 0, 4, 1)

        val restored = coordinator.restoreInternalPlacements(mapOf(kind to blockedPosition), columns = 4, rows = 5)
        assertEquals(mapOf(kind to null), restored.previousRects)
        assertEquals(setOf(kind), restored.missedPositions)
        assertEquals(existing + WidgetPlacement(kind.id, kind.provider, CellRect(0, 1, 4, 1)), store.read().placements)
        assertEquals(hostIds, platform.host)

        val undone = coordinator.restoreInternalPlacements(restored.previousRects, columns = 4, rows = 5, relocateIfBlocked = false)
        assertTrue(undone.missedPositions.isEmpty())
        assertEquals(existing, store.read().placements)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun backupRestoreMovesAnExistingBuiltInToItsSavedRectAndCanUndo() = runBlocking {
        val (coordinator, store) = coordinator()
        val kind = InternalWidget.AT_A_GLANCE
        val original = CellRect(0, 0, 4, 1)
        val saved = CellRect(1, 2, 3, 2, page = 2)
        coordinator.seedInternal(kind, original, columns = 4, rows = 5)

        val restored = coordinator.restoreInternalPlacements(mapOf(kind to saved), columns = 4, rows = 5)
        assertEquals(emptySet<InternalWidget>(), restored.missedPositions)
        assertEquals(mapOf(kind to original), restored.previousRects)
        assertEquals(saved, store.read().placement(kind.id)?.rect)

        coordinator.restoreInternalPlacements(restored.previousRects, columns = 4, rows = 5, relocateIfBlocked = false)
        assertEquals(listOf(WidgetPlacement(kind.id, kind.provider, original)), store.read().placements)
        assertTrue(platform.host.isEmpty())
    }

    @Test
    fun reconcileKeepsAnImmediatelyBoundPinUntilTheRequestAnswers() = runBlocking {
        val (coordinator, store) = coordinator()
        val start = coordinator.startPinned(clock, grid) as WidgetCoordinator.PinStart.Bound

        coordinator.reconcile()
        assertEquals(start.appWidgetId, store.read().pending?.appWidgetId)
        assertTrue(platform.deleted.isEmpty())

        assertTrue(coordinator.finishPinned(start.appWidgetId) { true })
        assertEquals(start.appWidgetId, store.read().placements.single().appWidgetId)
    }

    @Test
    fun stalePinResultDoesNotDisarmAnActiveBindConsent() = runBlocking {
        platform.bindAllowedImmediately = false
        val (coordinator, store) = coordinator()
        val start = coordinator.startPinned(clock, grid) as WidgetCoordinator.PinStart.NeedsConsent

        assertFalse(coordinator.finishPinned(start.appWidgetId + 1) { error("Stale result accepted") })
        coordinator.onBindResult(resultOk = false, resultId = null)
        coordinator.reconcile()
        assertEquals(start.appWidgetId, store.read().pending?.appWidgetId)

        coordinator.finishPinned(start.appWidgetId)
        assertNull(store.read().pending)
        assertEquals(listOf(start.appWidgetId), platform.deleted)
    }

    @Test
    fun acceptedPinSurvivesFailedPlacementWritesAndRestart() = runBlocking {
        var failWrites = false
        val (coordinator, _) = coordinator()
        val start = coordinator.startPinned(clock, grid) as WidgetCoordinator.PinStart.Bound
        var writesRemaining = 1
        // The confirmation is persisted; the following placement writes fail.
        val (restarted, restartedStore) = coordinator {
            failWrites && writesRemaining-- <= 0
        }
        failWrites = true
        assertTrue(restarted.finishPinned(start.appWidgetId) { true })
        assertEquals(WidgetStage.PIN_ACCEPTED, restartedStore.read().pending?.stage)

        failWrites = false
        val (recovered, recoveredStore) = coordinator()
        recovered.reconcile()
        assertEquals(start.appWidgetId, recoveredStore.read().placements.single().appWidgetId)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun addWithoutConfigurePlacesImmediately() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        val s = store.read()
        assertNull(s.pending)
        assertEquals(listOf(WidgetPlacement(1, clock, CellRect(0, 0, 2, 1))), s.placements)
        assertTrue(c.state.value.items.single().availability == WidgetAvailability.AVAILABLE)
        assertEquals(listOf(WidgetEvent.ADDED), drain(c))
    }

    @Test
    fun consentIsPersistedBeforeLaunchAndResultCompletesTheFlow() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        c.add(clock, grid)
        assertEquals(1, platform.consentLaunches)
        val pending = store.read().pending!!
        assertEquals(WidgetStage.BIND, pending.stage)
        assertTrue(pending.ownsId)
        assertTrue(c.state.value.busy)

        platform.markBound(1, clock) // user granted consent
        c.onBindResult(true, 1)
        assertNull(store.read().pending)
        assertEquals(1, store.read().placements.size)
    }

    @Test
    fun restoredWidgetRunsTheBindAndConfigureFlowAtItsSavedCells() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        val saved = CellRect(2, 3, 2, 2, page = 1)
        c.addRestored(clock, saved, grid, maxPages = 4)

        // The same persisted-before-launch flow as any add: consent first, then the widget's configure screen.
        assertEquals(1, platform.consentLaunches)
        assertEquals(saved, store.read().pending!!.target)
        platform.markBound(1, clock)
        c.onBindResult(true, 1)
        assertEquals(1, platform.configureLaunches)
        c.onConfigureResult(true, 1)
        assertNull(store.read().pending)
        assertEquals(listOf(WidgetPlacement(1, clock, saved)), store.read().placements)
    }

    @Test
    fun restoredWidgetFallsBackToTheFirstFreeSpotWhenItsCellsAreTaken() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid) // takes (0,0) 2x1 on page 0
        c.addRestored(clock, CellRect(0, 0, 2, 1), grid, maxPages = 1)
        assertEquals(listOf(CellRect(0, 0, 2, 1), CellRect(2, 0, 2, 1)), store.read().placements.map { it.rect })
    }

    @Test
    fun restoredWidgetSettlesTheSelectedEntryAtAFallbackSpotAfterRestart() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        val (c, store) = coordinator()
        val first = WidgetBackupMetadata(clock, 0, 0, 2, 1)
        val second = first.copy(x = 2)
        val setup = RestoredWidgetSetup.of(listOf(first, second), emptyList())
        store.update { it.copy(restoredSetup = setup) }

        c.addRestored(clock, second.rect, grid, occupiedExtra = listOf(second.rect), restoreEntryId = setup.entryId(1))
        assertEquals(first.rect, store.read().pending?.target)
        val (restarted, reopened) = coordinator()
        restarted.onConfigureResult(true, 1)

        assertEquals(first, reopened.read().restoredSetup.actions.single().widget)
        assertEquals(setup.entryId(0), reopened.read().restoredSetup.entryId(0))
        assertEquals(first.rect, reopened.read().placements.single().rect)
    }

    @Test
    fun aStaleRestoreEntryDoesNotStartANewWidgetFlow() = runBlocking {
        val (c, store) = coordinator()
        val saved = WidgetBackupMetadata(clock, 0, 0, 2, 1)
        val setup = RestoredWidgetSetup.of(listOf(saved), emptyList(), firstEntryId = 2)
        store.update { it.copy(restoredSetup = setup) }

        c.addRestored(clock, saved.rect, grid, restoreEntryId = 1)

        assertTrue(platform.host.isEmpty())
        assertEquals(setup, store.read().restoredSetup)
    }

    @Test
    fun restoredWidgetStaysClearOfIconCells() = runBlocking {
        val (c, store) = coordinator()
        c.addRestored(clock, CellRect(0, 0, 2, 1), grid, occupiedExtra = listOf(CellRect(0, 0, 1, 1)), maxPages = 1)
        assertEquals(CellRect(1, 0, 2, 1), store.read().placements.single().rect)
    }

    @Test
    fun restoredWidgetIsClampedToWhatTheProviderAllowsHere() = runBlocking {
        val (c, store) = coordinator()
        // The backup came from a device where the widget was wider than this grid has columns.
        c.addRestored(clock, CellRect(0, 0, 6, 1), grid, maxPages = 1)
        assertEquals(4, store.read().placements.single().rect.spanX)
    }

    @Test
    fun restoredVerticalWidgetStaysInTheVerticalHome() = runBlocking {
        val (c, store) = coordinator()
        c.addRestored(clock, CellRect(0, 0, 1, 3, page = VerticalWidgets.PAGE), VerticalWidgets.grid(320f), maxPages = 4)
        val placed = store.read().placements.single().rect
        assertTrue(VerticalWidgets.isVertical(placed))
        assertEquals(3, placed.spanY)
    }

    @Test
    fun restoredWidgetWithoutAProviderReportsItAndAllocatesNothing() = runBlocking {
        val (c, store) = coordinator()
        c.addRestored("com.missing/.W", CellRect(0, 0, 2, 1), grid)
        assertTrue(WidgetEvent.PROVIDER_MISSING in drain(c))
        assertNull(store.read().pending)
        assertTrue(platform.host.isEmpty())
    }

    @Test
    fun restoredWidgetIsRefusedWhileAnotherFlowIsPending() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.addRestored(clock, CellRect(0, 1, 2, 1), grid)
        assertTrue(WidgetEvent.BUSY in drain(c))
        assertEquals(1, platform.host.size)
        assertEquals(1, store.read().pending!!.appWidgetId)
    }

    @Test
    fun deniedConsentDeletesTheNewIdOnly() = runBlocking {
        platform.host += 99 // another flow's or leftover id that this operation must not touch
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.onBindResult(false, null)
        assertEquals(listOf(1), platform.deleted)
        assertTrue(99 in platform.host)
        val s = store.read()
        assertNull(s.pending)
        assertTrue(s.placements.isEmpty())
        assertTrue(s.doomed.isEmpty())
        assertTrue(WidgetEvent.BIND_DENIED in drain(c))
    }

    @Test
    fun requiredConfigureCancelDeletesAndPlacesNothing() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        val (c, store) = coordinator()
        c.add(clock, grid)
        assertEquals(1, platform.configureLaunches)
        assertEquals(WidgetStage.CONFIGURE, store.read().pending!!.stage)
        c.onConfigureResult(false, 1)
        assertEquals(listOf(1), platform.deleted)
        assertTrue(store.read().placements.isEmpty())
        assertTrue(WidgetEvent.CONFIGURE_CANCELLED in drain(c))
    }

    @Test
    fun requiredConfigureOkPlaces() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.onConfigureResult(true, 1)
        assertEquals(1, store.read().placements.size)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun optionalConfigureCancelKeepsWidget() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true, optional = true)
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.onConfigureResult(false, 1)
        assertEquals(1, store.read().placements.size)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun optionalAndReconfigurableSkipsConfigureEntirely() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true, optional = true, reconfigurable = true)
        val (c, store) = coordinator()
        c.add(clock, grid)
        assertEquals(0, platform.configureLaunches)
        assertEquals(1, store.read().placements.size)
    }

    @Test
    fun reconfigureCancelPreservesIdAndPlacement() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true, optional = true, reconfigurable = true)
        val (c, store) = coordinator()
        c.add(clock, grid)
        val before = store.read().placements
        c.reconfigure(1)
        assertEquals(1, platform.configureLaunches)
        assertEquals(false, store.read().pending!!.ownsId)
        c.onConfigureResult(false, 1)
        assertNull(store.read().pending)
        assertEquals(before, store.read().placements)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun reconfigureIsRefusedWhenProviderDoesNotSupportIt() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.reconfigure(1)
        assertEquals(0, platform.configureLaunches)
        assertNull(store.read().pending)
    }

    @Test
    fun launchFailureCleansUp() = runBlocking {
        platform.bindAllowedImmediately = false
        platform.consentLaunchable = false
        val (c, store) = coordinator()
        c.add(clock, grid)
        assertEquals(listOf(1), platform.deleted)
        assertNull(store.read().pending)
        assertTrue(WidgetEvent.LAUNCH_FAILED in drain(c))
    }

    @Test
    fun missingProviderAllocatesNothing() = runBlocking {
        val (c, _) = coordinator()
        c.add("gone/.W", grid)
        assertTrue(platform.host.isEmpty())
        assertTrue(WidgetEvent.PROVIDER_MISSING in drain(c))
    }

    @Test
    fun fullGridAllocatesNothing() = runBlocking {
        val (c, _) = coordinator()
        val tall = snapshot("tall/.W").copy(sizing = ProviderSizing(80f, 100f * WidgetGrid.MAX_ROWS))
        platform.providers["tall/.W"] = tall
        c.add("tall/.W", grid.copy(columns = 1))
        platform.providers["x/.W"] = snapshot("x/.W")
        c.add("x/.W", grid.copy(columns = 1)) // 2-wide widget on a 1-column grid
        assertEquals(1, platform.host.size)
        assertTrue(WidgetEvent.NO_ROOM in drain(c))
    }

    @Test
    fun secondFlowWhileOnePendingIsBusy() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, _) = coordinator()
        c.add(clock, grid)
        c.add(clock, grid)
        assertEquals(1, platform.host.size)
        assertTrue(WidgetEvent.BUSY in drain(c))
    }

    @Test
    fun newWidgetsLandOnFreeCellsWithoutOverlap() = runBlocking {
        val (c, store) = coordinator()
        repeat(3) { c.add(clock, grid) }
        val rects = store.read().placements.map { it.rect }
        assertEquals(listOf(CellRect(0, 0, 2, 1), CellRect(2, 0, 2, 1), CellRect(0, 1, 2, 1)), rects)
    }

    @Test
    fun processDeathDuringConsentThenResultCompletesWithPersistedState() = runBlocking {
        platform.bindAllowedImmediately = false
        val (first, _) = coordinator()
        first.add(clock, grid)
        // Process dies; a new one starts. The system still delivers the consent result.
        platform.markBound(1, clock)
        val (second, store) = coordinator()
        second.onBindResult(true, 1)
        second.reconcile()
        assertEquals(1, store.read().placements.size)
        assertNull(store.read().pending)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun staleFlowAtLaunchWithNoResultIsCancelledAndIdFreed() = runBlocking {
        platform.bindAllowedImmediately = false
        val (first, _) = coordinator()
        first.add(clock, grid)
        val (second, store) = coordinator() // new process, user never returned from the consent screen
        second.reconcile()
        assertNull(store.read().pending)
        assertEquals(listOf(1), platform.deleted)
        assertFalse(second.state.value.busy)
    }

    @Test
    fun resultBeforeReconcileIsNotPreemptedByStaleCleanup() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        val (first, _) = coordinator()
        first.add(clock, grid)
        val (second, store) = coordinator()
        // Activity result is queued ahead of onResume's reconcile, exactly as Android orders them.
        second.onConfigureResult(true, 1)
        second.reconcile()
        assertEquals(1, store.read().placements.size)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun reconcileDoesNotCancelFlowWhileSystemUiIsOpenInThisProcess() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.reconcile()
        assertEquals(WidgetStage.BIND, store.read().pending!!.stage)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun removeFreesTheIdAndRecordsNothingElse() = runBlocking {
        platform.host += 77
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.remove(1)
        assertEquals(listOf(1), platform.deleted)
        assertTrue(77 in platform.host)
        assertTrue(store.read().placements.isEmpty())
        assertTrue(store.read().doomed.isEmpty())
    }

    @Test
    fun failedDeleteIsRetriedOnNextReconcile() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        platform.deleteFails = true
        c.remove(1)
        assertEquals(setOf(1), store.read().doomed)
        assertTrue(store.read().placements.isEmpty())
        platform.deleteFails = false
        c.reconcile()
        assertTrue(store.read().doomed.isEmpty())
        assertEquals(listOf(1), platform.deleted)
    }

    @Test
    fun reconcileDropsPlacementsTheSystemRemoved() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.add(clock, grid)
        platform.host -= 1 // provider uninstalled: the system dropped the id
        platform.bound -= 1
        c.reconcile()
        assertEquals(listOf(2), store.read().placements.map { it.appWidgetId })
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun reconcileFreesLeakedHostIdsButNeverReferencedOnes() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        platform.host += 50 // allocated, then the process died before it was recorded
        c.reconcile()
        assertEquals(listOf(50), platform.deleted)
        assertEquals(listOf(1), store.read().placements.map { it.appWidgetId })
    }

    @Test
    fun unknownHostStateChangesNothing() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        platform.hostIdsUnknown = true
        platform.host.clear()
        c.reconcile()
        assertEquals(1, store.read().placements.size)
    }

    @Test
    fun emptyStoreNeverFreesHostIds() = runBlocking {
        platform.host += listOf(5, 6)
        val (c, _) = coordinator()
        c.reconcile()
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun missingProviderKeepsPlacementAsPlaceholder() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        platform.bound -= 1 // package updating: id still held by the host, provider unresolved
        c.reconcile()
        assertEquals(WidgetAvailability.PROVIDER_MISSING, c.state.value.items.single().availability)
        assertEquals(1, store.read().placements.size)
    }

    @Test
    fun setRectRejectsCollisionAndAcceptsFreeCells() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.add(clock, grid)
        c.setRect(1, CellRect(1, 0, 2, 1), 4) // overlaps widget 2
        assertEquals(CellRect(0, 0, 2, 1), store.read().placement(1)!!.rect)
        c.setRect(1, CellRect(0, 1, 3, 2), 4)
        assertEquals(CellRect(0, 1, 3, 2), store.read().placement(1)!!.rect)
    }

    @Test
    fun fitToGridKeepsEveryWidgetInsideAndDisjoint() = runBlocking {
        val (c, store) = coordinator()
        repeat(2) { c.add(clock, grid) }
        c.fitToGrid(grid.copy(columns = 2))
        val rects = store.read().placements.map { it.rect }
        assertTrue(rects.all { WidgetGrid.inBounds(it, 2) })
        assertFalse(rects[0].overlaps(rects[1]))
    }

    @Test
    fun successfulConfigureRetriesATransientFinalizeWriteFailure() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        var failCount = 0
        val (c, store) = coordinator { if (failCount > 0) { failCount--; true } else false }
        c.add(clock, grid)
        failCount = 1
        c.onConfigureResult(true, 1)
        assertNull(store.read().pending)
        assertEquals(1, store.read().placements.size)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun repeatedFinalizeFailuresKeepConfiguredIdAndRestartRecoversIt() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        var writesFail = false
        val (first, store) = coordinator { writesFail }
        first.add(clock, grid)
        writesFail = true
        first.onConfigureResult(true, 1)
        first.reconcile()
        assertEquals(WidgetStage.CONFIGURE, store.read().pending!!.stage)
        assertTrue(store.read().doomed.isEmpty())
        assertTrue(platform.deleted.isEmpty())
        // Recreate coordinator and DataStore: recovery must use the persisted record, not memory.
        val (restarted, restored) = coordinator()
        restarted.reconcile()
        assertNull(restored.read().pending)
        assertEquals(listOf(1), restored.read().placements.map { it.appWidgetId })
        assertTrue(platform.deleted.isEmpty())
    }

    // region pages

    private val paged = WidgetGridSpec(4, 80f, 100f, 0f, rows = 5)

    @Test
    fun widgetIsAddedOnTheRequestedPage() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged, page = 2, maxPages = WidgetGrid.MAX_PAGES)
        assertEquals(CellRect(0, 0, 2, 1, page = 2), store.read().placements.single().rect)
    }

    @Test
    fun widgetAvoidsIconCellsAndSpillsToTheNextPageWhenThePageIsFull() = runBlocking {
        val (c, store) = coordinator()
        // Icons fill row 0 completely: the widget goes to the second row.
        val icons = (0 until 4).map { CellRect(it, 0, 1, 1, page = 0) }
        c.add(clock, paged, page = 0, occupiedExtra = icons, maxPages = WidgetGrid.MAX_PAGES)
        assertEquals(CellRect(0, 1, 2, 1, page = 0), store.read().placements.single().rect)
        // A page with every cell taken by icons pushes the widget to the following page.
        val full = (0 until 5).flatMap { y -> (0 until 4).map { x -> CellRect(x, y, 1, 1, page = 0) } }
        c.add(clock, paged, page = 0, occupiedExtra = full, maxPages = WidgetGrid.MAX_PAGES)
        assertEquals(1, store.read().placements.last().rect.page)
    }

    @Test
    fun noRoomOnTheOnlyAllowedPageReportsNoRoom() = runBlocking {
        val (c, store) = coordinator()
        val full = (0 until 5).flatMap { y -> (0 until 4).map { x -> CellRect(x, y, 1, 1, page = 0) } }
        c.add(clock, paged, page = 0, occupiedExtra = full) // default: page 0 only
        assertTrue(store.read().placements.isEmpty())
        assertTrue(WidgetEvent.NO_ROOM in drain(c))
    }

    @Test
    fun widgetPageSurvivesARestartAndSetRectNeverChangesIt() = runBlocking {
        val (c, _) = coordinator()
        c.add(clock, paged, page = 1, maxPages = WidgetGrid.MAX_PAGES)
        c.setRect(1, CellRect(2, 1, 2, 1, page = 1), 4, 5)
        c.setRect(1, CellRect(0, 0, 2, 1, page = 0), 4, 5) // a page change is not a move
        val (_, reopened) = coordinator()
        assertEquals(CellRect(2, 1, 2, 1, page = 1), reopened.read().placements.single().rect)
    }

    @Test
    fun setRectRejectsAWidgetPastTheBottomOfItsPage() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        c.setRect(1, CellRect(0, 5, 2, 1), 4, 5)
        assertEquals(CellRect(0, 0, 2, 1), store.read().placements.single().rect)
    }

    @Test
    fun moveToPagePlacesTheWidgetOnTheFirstFreeSpotThereOrReportsNoRoom() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        c.moveToPage(1, 1, paged, occupiedExtra = listOf(CellRect(0, 0, 1, 1, page = 1)))
        assertEquals(CellRect(1, 0, 2, 1, page = 1), store.read().placements.single().rect)
        val full = (0 until 5).flatMap { y -> (0 until 4).map { x -> CellRect(x, y, 1, 1, page = 2) } }
        c.moveToPage(1, 2, paged, occupiedExtra = full)
        assertEquals(1, store.read().placements.single().rect.page)
        assertTrue(WidgetEvent.NO_ROOM in drain(c))
    }

    @Test
    fun placeAtMovesWidgetAcrossPagesAndRejectsCollisions() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged, page = 0)
        // Blocked by an icon on page 1 -> unchanged.
        c.placeAt(1, CellRect(1, 2, 2, 1, page = 1), 4, 5, occupiedExtra = listOf(CellRect(2, 2, 1, 1, page = 1)))
        assertEquals(CellRect(0, 0, 2, 1, page = 0), store.read().placement(1)!!.rect)
        // Free spot on page 1 -> moves and persists across restart.
        c.placeAt(1, CellRect(1, 3, 2, 1, page = 1), 4, 5, occupiedExtra = listOf(CellRect(2, 2, 1, 1, page = 1)))
        val (_, reopened) = coordinator()
        assertEquals(CellRect(1, 3, 2, 1, page = 1), reopened.read().placement(1)!!.rect)
    }

    @Test
    fun staleOrFailedIconWriteRestoresTheWidgetBeforePublishing() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        val from = store.read().placement(1)!!.rect
        val target = from.copy(y = 1)

        assertFalse(c.placeWithIconReflow(1, from, target, paged, emptyList()) { false })
        assertEquals(from, store.read().placement(1)!!.rect)
        assertFalse(c.placeWithIconReflow(1, from, target, paged, emptyList()) {
            assertEquals(from, c.state.value.rects.single())
            throw IOException("Simulated settings write failure")
        })
        assertEquals(from, store.read().placement(1)!!.rect)
        assertEquals(from, c.state.value.rects.single())
    }

    @Test
    fun pageReorderPublishesWidgetsAfterTheIconWriteAndRemapsPlaceholders() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged, page = 1, maxPages = WidgetGrid.MAX_PAGES)
        c.add(clock, VerticalWidgets.grid(320f), page = VerticalWidgets.PAGE)
        val saved = WidgetBackupMetadata("weather/.Widget", 0, 1, 2, 1, page = 1)
        val setup = RestoredWidgetSetup.of(listOf(saved), emptyList())
        store.update { it.copy(restoredSetup = setup) }
        c.reconcile()
        val before = store.read()
        val pages = ClassicPages(emptyMap(), before.placements.map { it.rect } + saved.rect, emptySet())
        val move = requireNotNull(pages.plan(ClassicPageEdit.Move(1, 0)))

        assertNull(c.remapClassicPages(plan = { _, _, _ -> move }) {
            assertEquals(1, c.state.value.rects.single().page)
            assertEquals(setup, c.state.value.restoredSetup)
            false
        })
        assertEquals(before, store.read())
        assertEquals(setup, c.state.value.restoredSetup)

        c.remapClassicPages(plan = { _, _, _ -> move }) {
            assertEquals(1, c.state.value.rects.single().page)
            assertEquals(setup, c.state.value.restoredSetup)
            true
        }
        assertEquals(0, c.state.value.rects.single().page)
        assertEquals(saved.copy(page = 0), store.read().restoredSetup.actions.single().widget)
        assertEquals(store.read().restoredSetup, c.state.value.restoredSetup)
        assertEquals(requireNotNull(before.placement(2)), store.read().placement(2))
    }

    @Test
    fun resizePublishesOnlyAfterTheIconReflowSaves() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        val from = store.read().placement(1)!!.rect
        val wider = from.copy(spanX = from.spanX + 1)

        assertFalse(c.placeWithIconReflow(1, from, wider.copy(page = 1), paged, emptyList()) {
            error("A resize must stay on the original page")
        })
        assertTrue(c.placeWithIconReflow(1, from, wider, paged, emptyList()) {
            assertEquals(from, c.state.value.rects.single())
            true
        })
        assertEquals(wider, c.state.value.rects.single())
        assertEquals(wider, store.read().placement(1)!!.rect)
    }

    @Test
    fun undoRestoresTheSameBindingEvenWhenReconcileRunsWhileTheSnackbarIsOpen() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        val placement = store.read().placement(1)

        c.removeClassicWithUndo(1, awaitUndo = {
            assertNull(store.read().placement(1))
            assertEquals(setOf(1), store.read().doomed)
            c.reconcile()
            assertTrue(c.state.value.rects.isEmpty())
            assertTrue(platform.deleted.isEmpty())
            true
        }) { rect, occupied ->
            assertTrue(occupied.isEmpty())
            rect
        }

        assertEquals(placement, store.read().placement(1))
        assertTrue(store.read().doomed.isEmpty())
        assertTrue(1 in platform.bound)
    }

    @Test
    fun widgetUndoFollowsAReorderedPage() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged, page = 1, maxPages = 2)
        c.add(clock, paged, page = 1, maxPages = 2)
        c.removeClassicWithUndo(1, awaitUndo = {
            val pages = ClassicPages(emptyMap(), c.state.value.rects, emptySet())
            val move = requireNotNull(pages.plan(ClassicPageEdit.Move(1, 0)))
            assertNull(c.remapClassicPages(plan = { _, _, _ -> move }, persistIcons = { false }))
            c.remapClassicPages(plan = { _, _, _ -> move }, persistIcons = { true })
            true
        }) { rect, occupied ->
            assertEquals(0, rect.page)
            assertTrue(occupied.none(rect::overlaps))
            rect
        }

        assertEquals(0, store.read().placement(1)?.rect?.page)
        assertEquals(0, store.read().placement(2)?.rect?.page)
    }

    @Test
    fun cancellingTheSnackbarReleasesTheRemovedWidgetsBinding() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        val snackbar = CompletableDeferred<Unit>()
        val removal = launch {
            c.removeClassicWithUndo(1, awaitUndo = {
                snackbar.complete(Unit)
                CompletableDeferred<Boolean>().await()
            }) { _, _ -> error("Cancellation must not restore the widget") }
        }
        snackbar.await()
        removal.cancelAndJoin()
        assertNull(store.read().placement(1))
        assertTrue(store.read().doomed.isEmpty())
        assertEquals(listOf(1), platform.deleted)
    }

    @Test
    fun widgetStoreFailureOrCollisionLeavesIconsUntouched() = runBlocking {
        var failWrite = false
        val (c, store) = coordinator { failWrite }
        c.add(clock, paged)
        c.add(clock, paged)
        val from = store.read().placement(1)!!.rect
        val other = store.read().placement(2)!!.rect

        assertFalse(c.placeWithIconReflow(1, from, other, paged, listOf(other)) {
            error("Must reject before moving icons")
        })
        failWrite = true
        assertFalse(c.placeWithIconReflow(1, from, from.copy(y = 1), paged, listOf(other)) {
            error("Must leave icons untouched when the widget write fails")
        })
        assertEquals(from, store.read().placement(1)!!.rect)
    }

    @Test
    fun cancellingCallerAfterReleaseFinishesBothWrites() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, paged)
        val from = store.read().placement(1)!!.rect
        val target = from.copy(page = 1)
        val iconWriteStarted = CompletableDeferred<Unit>()
        val finishIconWrite = CompletableDeferred<Unit>()
        var iconsMoved = false
        val move = launch {
            c.placeWithIconReflow(1, from, target, paged, emptyList()) {
                iconWriteStarted.complete(Unit)
                finishIconWrite.await()
                iconsMoved = true
                true
            }
        }
        iconWriteStarted.await()
        move.cancel()
        finishIconWrite.complete(Unit)
        move.join()

        assertTrue(iconsMoved)
        assertEquals(target, c.state.value.rects.single())
        val (_, reopened) = coordinator()
        assertEquals(target, reopened.read().placement(1)!!.rect)
    }

    @Test
    fun fitToGridWrapsAWidgetStoredOnAOneTallPageOntoTheNextPage() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid) // legacy grid: unbounded rows, page 0
        c.setRect(1, CellRect(0, 7, 2, 1), 4) // row 7 of the old tall page
        c.fitToGrid(paged)
        assertEquals(CellRect(0, 2, 2, 1, page = 1), store.read().placements.single().rect)
    }

    @Test
    fun restoreRectsWidensAWidgetThatAGridChangeNarrowed() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        c.setRect(1, CellRect(0, 0, 4, 1), 4)
        val wide = store.read().placements.single().rect
        c.fitToGrid(grid.copy(columns = 2))
        assertTrue(store.read().placements.single().rect.spanX <= 2)
        c.restoreRects(mapOf(1 to wide), columns = 4, rows = WidgetGrid.MAX_ROWS)
        assertEquals(wide, store.read().placements.single().rect)
    }

    @Test
    fun restoreRectsIgnoresMissingWidgetsAndLayoutsThatDoNotFit() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        val current = store.read().placements.single().rect
        c.restoreRects(mapOf(99 to CellRect(0, 0, 1, 1)), columns = 4, rows = WidgetGrid.MAX_ROWS)
        c.restoreRects(mapOf(1 to CellRect(0, 0, 5, 1)), columns = 4, rows = WidgetGrid.MAX_ROWS)
        assertEquals(current, store.read().placements.single().rect)
        assertEquals(1, store.read().placements.size)
    }

    // endregion

    // region internal (launcher-drawn) widgets

    @Test
    fun internalWidgetIsPlacedFullWidthWithoutHostId() = runBlocking {
        val (c, store) = coordinator()
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        val placed = store.read().placements.single()
        assertEquals(InternalWidget.AT_A_GLANCE.id, placed.appWidgetId)
        assertEquals(CellRect(0, 0, 4, 1), placed.rect)
        assertTrue(platform.host.isEmpty())
        val item = c.state.value.items.single()
        assertEquals(InternalWidget.AT_A_GLANCE, item.internal)
        assertEquals(WidgetAvailability.AVAILABLE, item.availability)
        assertEquals(listOf(WidgetEvent.ADDED), drain(c))
    }

    @Test
    fun internalWidgetIsAddedOnlyOnce() = runBlocking {
        val (c, store) = coordinator()
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        drain(c)
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        assertEquals(1, store.read().placements.size)
        assertEquals(listOf(WidgetEvent.ALREADY_PLACED), drain(c))
    }

    @Test
    fun internalWidgetSurvivesReconcileAndIsNeverDeletedFromTheHost() = runBlocking {
        val (c, store) = coordinator()
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        c.reconcile()
        assertEquals(1, store.read().placements.size)
        c.remove(InternalWidget.AT_A_GLANCE.id)
        assertTrue(store.read().placements.isEmpty())
        assertTrue(store.read().doomed.isEmpty())
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun seedingPlacesAtTheRequestedRectAndIsIdempotent() = runBlocking {
        val (c, store) = coordinator()
        c.seedInternal(InternalWidget.AT_A_GLANCE, CellRect(0, 0, 4, 1), 4, 5)
        c.seedInternal(InternalWidget.AT_A_GLANCE, CellRect(0, 2, 4, 1), 4, 5)
        assertEquals(listOf(CellRect(0, 0, 4, 1)), store.read().placements.map { it.rect })
        assertTrue(drain(c).isEmpty())
    }

    @Test
    fun internalWidgetResizesAndMovesLikeAnyOther() = runBlocking {
        val (c, store) = coordinator()
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        c.setRect(InternalWidget.AT_A_GLANCE.id, CellRect(0, 1, 3, 2), 4, 5)
        assertEquals(CellRect(0, 1, 3, 2), store.read().placements.single().rect)
    }

    @Test
    fun internalWidgetNarrowsWhenColumnsShrink() = runBlocking {
        val (c, store) = coordinator()
        c.addInternal(InternalWidget.AT_A_GLANCE, grid)
        c.fitToGrid(WidgetGridSpec(3, 80f, 100f, rows = 5))
        assertEquals(CellRect(0, 0, 3, 1), store.read().placements.single().rect)
    }

    @Test
    fun reconcilerIgnoresInternalPlacements() {
        val snapshot = WidgetStoreSnapshot(
            placements = listOf(WidgetPlacement(-1, InternalWidget.AT_A_GLANCE.provider, CellRect(0, 0, 4, 1))),
            initialized = true,
        )
        val plan = WidgetReconciler.plan(snapshot, emptySet())
        assertTrue(plan.dropPlacements.isEmpty())
        assertTrue(plan.orphans.isEmpty())
    }

    // endregion

    // region addAt: a widget dragged out of the picker onto exact cells

    private val pageGrid = WidgetGridSpec(4, 80f, 100f, rows = 5)
    private val dropRect = CellRect(1, 2, 2, 1)

    /** Runs [addAt] for [clock] at [rect], recording when the icon reflow was saved relative to id allocation. */
    private suspend fun dropClock(
        c: WidgetCoordinator,
        rect: CellRect = dropRect,
        others: List<CellRect> = emptyList(),
        iconsSaved: Boolean = true,
        log: MutableList<String> = mutableListOf(),
    ): Boolean = c.addAt(clock, rect, pageGrid, others) {
        log += "icons@${platform.nextId}"
        iconsSaved
    }

    @Test
    fun pickerDropPlacesAtTheExactCellsAfterSavingIcons() = runBlocking {
        val (c, store) = coordinator()
        val log = mutableListOf<String>()
        assertTrue(dropClock(c, log = log))
        // Icons move before an id exists, so a failed save never leaves an id behind.
        assertEquals(listOf("icons@1"), log)
        assertEquals(listOf(WidgetPlacement(1, clock, dropRect)), store.read().placements)
        assertNull(store.read().pending)
        assertTrue(WidgetEvent.ADDED in drain(c))
    }

    @Test
    fun pickerDropBindDeniedFreesTheIdAndPlacesNothing() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        assertTrue(dropClock(c))
        assertEquals(1, platform.consentLaunches)
        assertEquals(WidgetStage.BIND, store.read().pending!!.stage)
        assertEquals(dropRect, store.read().pending!!.target)
        c.onBindResult(false, 1)
        assertNull(store.read().pending)
        assertTrue(store.read().placements.isEmpty())
        assertEquals(listOf(1), platform.deleted)
        assertTrue(platform.host.isEmpty())
        assertTrue(WidgetEvent.BIND_DENIED in drain(c))
    }

    @Test
    fun pickerDropBindAllowedThenConfigureLandsOnTheDropCells() = runBlocking {
        platform.bindAllowedImmediately = false
        platform.providers[clock] = snapshot(clock, configure = true)
        val (c, store) = coordinator()
        dropClock(c)
        platform.markBound(1, clock)
        c.onBindResult(true, 1)
        assertEquals(1, platform.configureLaunches)
        assertEquals(WidgetStage.CONFIGURE, store.read().pending!!.stage)
        c.onConfigureResult(true, 1)
        assertEquals(listOf(WidgetPlacement(1, clock, dropRect)), store.read().placements)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun pickerDropRequiredConfigureCancelFreesTheId() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true)
        val (c, store) = coordinator()
        dropClock(c)
        c.onConfigureResult(false, 1)
        assertNull(store.read().pending)
        assertTrue(store.read().placements.isEmpty())
        assertEquals(listOf(1), platform.deleted)
        assertTrue(WidgetEvent.CONFIGURE_CANCELLED in drain(c))
    }

    @Test
    fun pickerDropOptionalConfigureCancelKeepsTheWidgetAtTheDropCells() = runBlocking {
        platform.providers[clock] = snapshot(clock, configure = true, optional = true)
        val (c, store) = coordinator()
        dropClock(c)
        c.onConfigureResult(false, 1)
        assertEquals(listOf(WidgetPlacement(1, clock, dropRect)), store.read().placements)
        assertTrue(platform.deleted.isEmpty())
    }

    @Test
    fun pickerDropAbandonedAtTheBindScreenIsFreedAfterARestart() = runBlocking {
        platform.bindAllowedImmediately = false
        val (first, _) = coordinator()
        dropClock(first)
        // The process dies while the bind screen is open; no result ever arrives.
        val (c, store) = coordinator()
        c.reconcile()
        assertNull(store.read().pending)
        assertTrue(store.read().placements.isEmpty())
        assertEquals(listOf(1), platform.deleted)
    }

    @Test
    fun pickerDropFailedIconSaveAllocatesNothing() = runBlocking {
        val (c, store) = coordinator()
        assertFalse(dropClock(c, iconsSaved = false))
        assertEquals(1, platform.nextId)
        assertNull(store.read().pending)
        assertTrue(store.read().placements.isEmpty())
        assertTrue(WidgetEvent.MOVE_FAILED in drain(c))
    }

    @Test
    fun pickerDropOntoAWidgetOrAStaleLayoutIsRefusedBeforeIconsMove() = runBlocking {
        val (c, store) = coordinator()
        dropClock(c, rect = CellRect(0, 0, 2, 1))
        val placed = store.read().placements.map { it.rect }
        val log = mutableListOf<String>()
        // Overlaps the widget just placed.
        assertFalse(dropClock(c, rect = CellRect(1, 0, 2, 1), others = placed, log = log))
        // The drop was computed before that widget existed.
        assertFalse(dropClock(c, rect = CellRect(0, 3, 2, 1), others = emptyList(), log = log))
        assertTrue(log.isEmpty())
        assertEquals(1, store.read().placements.size)
        assertEquals(listOf(WidgetEvent.ADDED, WidgetEvent.NO_ROOM, WidgetEvent.NO_ROOM), drain(c))
    }

    @Test
    fun pickerDropWhileAnotherFlowWaitsIsBusy() = runBlocking {
        platform.bindAllowedImmediately = false
        val (c, store) = coordinator()
        dropClock(c)
        val log = mutableListOf<String>()
        assertFalse(dropClock(c, rect = CellRect(0, 0, 2, 1), log = log))
        assertTrue(log.isEmpty())
        assertEquals(1, store.read().pending!!.appWidgetId)
        assertTrue(WidgetEvent.BUSY in drain(c))
    }

    @Test
    fun pickerDropOfAtAGlancePlacesItWithoutAnId() = runBlocking {
        val (c, store) = coordinator()
        val kind = InternalWidget.AT_A_GLANCE
        val rect = CellRect(0, 4, 4, 1)
        assertTrue(c.addInternalAt(kind, rect, pageGrid, emptyList()) { true })
        assertEquals(listOf(WidgetPlacement(kind.id, kind.provider, rect)), store.read().placements)
        assertEquals(1, platform.nextId)
        assertFalse(c.addInternalAt(kind, CellRect(0, 0, 4, 1), pageGrid, listOf(rect)) { true })
        assertEquals(listOf(WidgetEvent.ADDED, WidgetEvent.ALREADY_PLACED), drain(c))
    }

    // region persisted restored widgets

    private fun savedWidget(provider: String = clock, y: Int = 0, page: Int = 0) = WidgetBackupMetadata(provider, 0, y, 2, 1, page)
    private val other = "com.other/.W"

    @Test
    fun restoredSetupSurvivesProcessDeath() = runBlocking {
        val (c, store) = coordinator()
        val restore = c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 2)), columns = 4, rows = 5)
        assertEquals(2, restore.restoredSetup.actions.size)
        assertTrue(restore.previousRestoredSetup.actions.isEmpty())

        val before = store.read().restoredSetup
        val (restarted, restartedStore) = coordinator()
        assertEquals(before, restartedStore.read().restoredSetup)
        assertEquals(listOf(clock, other), restartedStore.read().restoredSetup.actions.map { it.widget.provider })
        restarted.reconcile()
        assertEquals(before, restartedStore.read().restoredSetup)
    }

    @Test
    fun theMissedBuiltInCountSurvivesProcessDeathAndUndoBringsTheOldOneBack() = runBlocking {
        val (c, store) = coordinator()
        // A saved spot outside the 4x5 grid is unavailable, so the built-in widget is "missed".
        val offGrid = mapOf(InternalWidget.AT_A_GLANCE to CellRect(0, 0, 9, 9))
        val first = c.applyBackupRestore(offGrid, listOf(savedWidget(clock, 0)), columns = 4, rows = 5)
        assertEquals(1, first.missedPositions.size)
        assertEquals(1, store.read().restoredSetup.builtInMissed)

        // A missed-only set (no third-party rows) is kept too.
        val second = c.applyBackupRestore(offGrid, emptyList(), columns = 4, rows = 5)
        assertEquals(1, store.read().restoredSetup.builtInMissed)
        assertTrue(store.read().restoredSetup.actions.isEmpty())

        val third = c.applyBackupRestore(emptyMap(), emptyList(), columns = 4, rows = 5)
        assertEquals(0, store.read().restoredSetup.builtInMissed)
        c.undoBackupRestore(third.previousRects, third.previousRestoredSetup, columns = 4, rows = 5)
        assertEquals(1, store.read().restoredSetup.builtInMissed)
        assertEquals(second.restoredSetup, store.read().restoredSetup)
        // ... and it is what a restarted process reads.
        assertEquals(1, coordinator().second.read().restoredSetup.builtInMissed)
    }

    @Test
    fun entryIdsKeepCountingAcrossRestoresEvenWhenTheSetWasEmptied() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 2)), columns = 4, rows = 5)
        val firstIds = store.read().restoredSetup.entryIds
        assertEquals(listOf(1, 2), firstIds)

        // Another restore while the first set is live: fresh ids, none of the old ones.
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 2)), columns = 4, rows = 5)
        val secondIds = store.read().restoredSetup.entryIds
        assertEquals(listOf(3, 4), secondIds)

        // Dismissing everything and restoring again, even across a restart, still never reuses an id.
        secondIds.forEach { c.dismissRestoredWidgetById(it) }
        assertTrue(store.read().restoredSetup.actions.isEmpty())
        val (restarted, restartedStore) = coordinator()
        restarted.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0)), columns = 4, rows = 5)
        assertEquals(listOf(5), restartedStore.read().restoredSetup.entryIds)
        // A stale id from an earlier restore matches nothing.
        assertFalse(restarted.moveRestoredWidget(1, CellRect(1, 3, 2, 1)))
    }

    @Test
    fun aNewRestoreReplacesThePendingSetAndUndoPutsItBack() = runBlocking {
        val (c, store) = coordinator()
        val first = c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 1)), columns = 4, rows = 5)
        val second = c.applyBackupRestore(emptyMap(), listOf(savedWidget(other, 3)), columns = 4, rows = 5)
        assertEquals(listOf(other), store.read().restoredSetup.actions.map { it.widget.provider })
        assertEquals(first.restoredSetup, second.previousRestoredSetup)

        c.undoBackupRestore(emptyMap(), second.previousRestoredSetup, columns = 4, rows = 5)
        assertEquals(first.restoredSetup, store.read().restoredSetup)
        assertEquals(first.restoredSetup, coordinator().second.read().restoredSetup)
    }

    @Test
    fun aRestoreWithoutThirdPartyWidgetsClearsThePendingSet() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget()), columns = 4, rows = 5)
        c.applyBackupRestore(emptyMap(), emptyList(), columns = 4, rows = 5)
        assertTrue(store.read().restoredSetup.actions.isEmpty())
    }

    @Test
    fun restoreAndUndoLeaveBuiltInPlacementsAndThePendingSetConsistent() = runBlocking {
        val (c, store) = coordinator()
        val kind = InternalWidget.AT_A_GLANCE
        val restored = c.applyBackupRestore(
            mapOf(kind to CellRect(0, 0, 4, 1)), listOf(savedWidget()), columns = 4, rows = 5,
        )
        assertEquals(mapOf(kind to null), restored.previousRects)
        assertEquals(CellRect(0, 0, 4, 1), store.read().placement(kind.id)?.rect)
        assertEquals(1, store.read().restoredSetup.actions.size)

        c.undoBackupRestore(restored.previousRects, restored.previousRestoredSetup, columns = 4, rows = 5)
        assertNull(store.read().placement(kind.id))
        assertTrue(store.read().restoredSetup.actions.isEmpty())
    }

    @Test
    fun addingTheProviderSettlesItsEntryDurably() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 2)), columns = 4, rows = 5)
        c.add(clock, grid)
        assertEquals(listOf(other), store.read().restoredSetup.actions.map { it.widget.provider })
        assertEquals(listOf(other), coordinator().second.read().restoredSetup.actions.map { it.widget.provider })
    }

    @Test
    fun removingASetUpWidgetDoesNotSettleTheNextEntryOfTheSameProvider() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(clock, 3)), columns = 4, rows = 5)
        c.add(clock, grid)
        val id = store.read().placements.single().appWidgetId
        assertEquals(1, store.read().restoredSetup.actions.size)
        c.remove(id)
        val setup = store.read().restoredSetup
        assertEquals(1, setup.actions.size)
        assertEquals(1, setup.pendingCount(store.read().placements))
    }

    @Test
    fun dismissAndMovePersistByStableEntryId() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0), savedWidget(other, 2)), columns = 4, rows = 5)
        val ids = store.read().restoredSetup.entryIds

        assertTrue(c.moveRestoredWidget(ids[1], CellRect(1, 3, 2, 1)))
        c.dismissRestoredWidgetById(ids[0])

        // Stale ids and the Vertical page are ignored.
        assertFalse(c.moveRestoredWidget(999, CellRect(0, 0, 2, 1)))
        assertFalse(c.moveRestoredWidget(ids[1], CellRect(0, 0, 2, 1, page = VerticalWidgets.PAGE)))

        val (_, restartedStore) = coordinator()
        val setup = restartedStore.read().restoredSetup
        assertEquals(listOf(other), setup.actions.map { it.widget.provider })
        assertEquals(CellRect(1, 3, 2, 1), setup.actions.single().widget.rect)
        assertEquals(listOf(ids[1]), setup.entryIds)
    }

    @Test
    fun aFailedIconReflowRollsTheMovedPlaceholderBack() = runBlocking {
        val (c, store) = coordinator()
        c.applyBackupRestore(emptyMap(), listOf(savedWidget(clock, 0)), columns = 4, rows = 5)
        val id = store.read().restoredSetup.entryIds.single()
        assertFalse(c.moveRestoredWidgetWithIconReflow(id, CellRect(1, 3, 2, 1)) { false })
        assertEquals(CellRect(0, 0, 2, 1), store.read().restoredSetup.actions.single().widget.rect)
        assertTrue(c.moveRestoredWidgetWithIconReflow(id, CellRect(1, 3, 2, 1)) { true })
        assertEquals(CellRect(1, 3, 2, 1), store.read().restoredSetup.actions.single().widget.rect)
    }

    @Test
    fun aStoreWithoutTheRestoredFieldHasNoPendingEntries() = runBlocking {
        val (c, store) = coordinator()
        c.add(clock, grid)
        assertTrue(store.read().restoredSetup.actions.isEmpty())
        assertEquals(RestoredWidgetSetup(), coordinator().second.read().restoredSetup)
    }

    // endregion
}
