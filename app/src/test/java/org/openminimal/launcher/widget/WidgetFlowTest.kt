package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFlowTest {
    private fun info(configure: Boolean = false, optional: Boolean = false, reconfigurable: Boolean = false) =
        WidgetProviderSnapshot("a/b", "A", ProviderSizing(10f, 10f), configure, optional, reconfigurable)

    @Test
    fun noConfigureActivityMeansSkip() {
        assertEquals(WidgetFlow.ConfigPlan.SKIP, WidgetFlow.configPlan(info(), 34))
    }

    @Test
    fun plainConfigureIsRequiredOnEveryApi() {
        assertEquals(WidgetFlow.ConfigPlan.REQUIRED, WidgetFlow.configPlan(info(configure = true), 29))
        assertEquals(WidgetFlow.ConfigPlan.REQUIRED, WidgetFlow.configPlan(info(configure = true), 34))
    }

    @Test
    fun optionalPlusReconfigurableSkipsOnApi31() {
        val p = info(configure = true, optional = true, reconfigurable = true)
        assertEquals(WidgetFlow.ConfigPlan.SKIP, WidgetFlow.configPlan(p, 31))
    }

    @Test
    fun optionalAloneIsOfferedButCancellable() {
        val p = info(configure = true, optional = true)
        assertEquals(WidgetFlow.ConfigPlan.OPTIONAL, WidgetFlow.configPlan(p, 31))
    }

    @Test
    fun flagsAreIgnoredBeforeApi31() {
        val p = info(configure = true, optional = true, reconfigurable = true)
        assertEquals(WidgetFlow.ConfigPlan.REQUIRED, WidgetFlow.configPlan(p, 30))
        assertFalse(WidgetFlow.canReconfigure(p, 30))
        assertTrue(WidgetFlow.canReconfigure(p, 31))
    }

    private fun pending(op: WidgetOperation, stage: WidgetStage, keep: Boolean = false) =
        PendingWidget(op, 5, "a/b", stage, op == WidgetOperation.ADD, CellRect(0, 0, 1, 1), 4, keep)

    @Test
    fun configureResults() {
        val add = pending(WidgetOperation.ADD, WidgetStage.CONFIGURE)
        assertEquals(WidgetFlow.Outcome.PLACE, WidgetFlow.onConfigureResult(add, true))
        assertEquals(WidgetFlow.Outcome.DISCARD, WidgetFlow.onConfigureResult(add, false))
        assertEquals(WidgetFlow.Outcome.PLACE, WidgetFlow.onConfigureResult(add.copy(keepOnConfigureCancel = true), false))
        val re = pending(WidgetOperation.RECONFIGURE, WidgetStage.CONFIGURE)
        assertEquals(WidgetFlow.Outcome.KEEP_EXISTING, WidgetFlow.onConfigureResult(re, false))
        assertEquals(WidgetFlow.Outcome.KEEP_EXISTING, WidgetFlow.onConfigureResult(re, true))
    }

    @Test
    fun staleFlows() {
        assertEquals(WidgetFlow.Outcome.DISCARD, WidgetFlow.onStale(pending(WidgetOperation.ADD, WidgetStage.BIND)))
        assertEquals(WidgetFlow.Outcome.PLACE, WidgetFlow.onStale(pending(WidgetOperation.ADD, WidgetStage.CONFIGURE)))
        assertEquals(WidgetFlow.Outcome.PLACE, WidgetFlow.onStale(pending(WidgetOperation.ADD, WidgetStage.CONFIGURE, keep = true)))
        assertEquals(WidgetFlow.Outcome.KEEP_EXISTING, WidgetFlow.onStale(pending(WidgetOperation.RECONFIGURE, WidgetStage.CONFIGURE)))
    }

    private fun place(id: Int) = WidgetPlacement(id, "a/b", CellRect(0, id, 1, 1))

    @Test
    fun reconcilerDropsMissingAndFreesOnlyUnreferencedHostIds() {
        val snapshot = WidgetStoreSnapshot(
            placements = listOf(place(1), place(2)),
            pending = pending(WidgetOperation.ADD, WidgetStage.BIND).copy(appWidgetId = 3),
            doomed = setOf(4),
            initialized = true,
        )
        val plan = WidgetReconciler.plan(snapshot, hostIds = setOf(1, 3, 4, 9))
        assertEquals(setOf(2), plan.dropPlacements)
        assertEquals(setOf(9), plan.orphans)
    }

    @Test
    fun uninitializedStoreNeverFreesAnything() {
        val plan = WidgetReconciler.plan(WidgetStoreSnapshot(), hostIds = setOf(1, 2))
        assertTrue(plan.orphans.isEmpty())
        assertTrue(plan.dropPlacements.isEmpty())
    }
}
