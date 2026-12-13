package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetPlacement

class RestoredWidgetSetupTest {
    private val weather = "com.weather/.Card"
    private val clock = "com.clock/.Face"
    private fun saved(provider: String, y: Int = 0, page: Int = 0) = WidgetBackupMetadata(provider, 0, y, 2, 1, page)
    private fun placed(id: Int, provider: String, y: Int = 0, page: Int = 0) = WidgetPlacement(id, provider, CellRect(0, y, 2, 1, page))
    private fun statuses(setup: RestoredWidgetSetup, current: List<WidgetPlacement>) = setup.rows(current).map { it.status }

    @Test
    fun widgetsAbsentFromTheHomeNeedSetupAndKeepTheirBackupOrder() {
        val a = saved(weather, 0)
        val b = saved(clock, 1)
        val setup = RestoredWidgetSetup.of(listOf(a, b), emptyList())
        assertEquals(listOf(a, b), setup.rows(emptyList()).map { it.action.widget })
        assertEquals(listOf(RestoredWidgetStatus.NEEDS_SETUP, RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, emptyList()))
        assertEquals(2, setup.pendingCount(emptyList()))
    }

    @Test
    fun addingTheWidgetSettlesItsRowWhateverFlowAddedIt() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather), saved(clock, 1)), emptyList())
        val afterWeather = listOf(placed(1, weather, y = 3))
        assertEquals(listOf(RestoredWidgetStatus.SET_UP, RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, afterWeather))
        assertEquals(1, setup.pendingCount(afterWeather))
        assertTrue(setup.pendingCount(afterWeather + placed(2, clock, 5)) == 0)
    }

    @Test
    fun twoSavedWidgetsOfOneProviderSettleOneAtATime() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0), saved(weather, 1)), emptyList())
        assertEquals(listOf(RestoredWidgetStatus.NEEDS_SETUP, RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, emptyList()))
        assertEquals(listOf(RestoredWidgetStatus.SET_UP, RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, listOf(placed(1, weather))))
        assertEquals(listOf(RestoredWidgetStatus.SET_UP, RestoredWidgetStatus.SET_UP), statuses(setup, listOf(placed(1, weather), placed(2, weather, 2))))
    }

    @Test
    fun anExistingInstanceIsOfferedForMoveNotSetup() {
        val existing = listOf(placed(1, weather, y = 4))
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0)), existing)
        assertEquals(listOf(RestoredWidgetStatus.MOVE_EXISTING), statuses(setup, existing))
        // Moving it does not change the count, so the row stays a move row.
        assertEquals(listOf(RestoredWidgetStatus.MOVE_EXISTING), statuses(setup, listOf(placed(1, weather, y = 0))))
    }

    @Test
    fun anInstanceAlreadyOnTheHomeBeforeTheRestoreDoesNotSettleASecondRow() {
        val existing = listOf(placed(1, weather, y = 4))
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0), saved(weather, 1)), existing)
        assertEquals(listOf(RestoredWidgetStatus.MOVE_EXISTING, RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, existing))
        assertEquals(
            listOf(RestoredWidgetStatus.MOVE_EXISTING, RestoredWidgetStatus.SET_UP),
            statuses(setup, existing + placed(2, weather, 6)),
        )
    }

    @Test
    fun widgetsAtTheirExactSavedPositionAreNotListed() {
        val exact = placed(1, weather, y = 0)
        val setup = RestoredWidgetSetup.of(listOf(WidgetBackupMetadata.fromPlacement(exact), saved(clock, 2)), listOf(exact))
        assertEquals(listOf(clock), setup.rows(listOf(exact)).map { it.action.widget.provider })
    }

    @Test
    fun theVerticalHomeAndClassicGridAreCountedSeparately() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0, page = VerticalWidgets.PAGE)), emptyList())
        // A Classic weather widget does not stand in for the vertical one.
        assertEquals(listOf(RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, listOf(placed(1, weather))))
        assertEquals(
            listOf(RestoredWidgetStatus.SET_UP),
            statuses(setup, listOf(placed(2, weather, page = VerticalWidgets.PAGE))),
        )
    }

    @Test
    fun builtInWidgetsNeverCountAsSetups() {
        val glance = WidgetPlacement(InternalWidget.AT_A_GLANCE.id, InternalWidget.AT_A_GLANCE.provider, CellRect(0, 0, 4, 1))
        val setup = RestoredWidgetSetup.of(listOf(saved(weather)), listOf(glance))
        assertEquals(listOf(RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, listOf(glance)))
    }

    @Test
    fun removingAnUnrelatedWidgetNeverInventsASetup() {
        val before = listOf(placed(1, clock, 4))
        val setup = RestoredWidgetSetup.of(listOf(saved(weather)), before)
        assertEquals(listOf(RestoredWidgetStatus.NEEDS_SETUP), statuses(setup, emptyList()))
        // Deleting a widget of the same provider the restore found also leaves the row waiting.
        val sameProvider = listOf(placed(1, weather, 4))
        val moveSetup = RestoredWidgetSetup.of(listOf(saved(weather, 0), saved(weather, 1)), sameProvider)
        assertEquals(listOf(RestoredWidgetStatus.MOVE_EXISTING, RestoredWidgetStatus.NEEDS_SETUP), statuses(moveSetup, emptyList()))
    }

    @Test
    fun dismissingARowDropsItWithoutDisturbingTheOthers() {
        val a = saved(weather, 0)
        val b = saved(clock, 1)
        val setup = RestoredWidgetSetup.of(listOf(a, b), emptyList())
        val rest = setup.dismissed(setup.actions.first())
        assertEquals(listOf(b), rest.rows(emptyList()).map { it.action.widget })
        assertEquals(listOf(RestoredWidgetStatus.SET_UP), statuses(rest, listOf(placed(1, clock))))
    }

    @Test
    fun anEmptyRestoreHasNothingPending() {
        val setup = RestoredWidgetSetup.of(emptyList(), listOf(placed(1, weather)))
        assertTrue(setup.rows(listOf(placed(1, weather))).isEmpty())
        assertEquals(0, setup.pendingCount(emptyList()))
    }

    @Test
    fun settlingTheLastHostedWidgetKeepsTheBuiltInMissedCount() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather)), emptyList()).copy(builtInMissed = 1)

        assertEquals(RestoredWidgetSetup(builtInMissed = 1), setup.settle(listOf(placed(1, weather))))
    }

    @Test
    fun dismissingTheLastHostedWidgetKeepsTheBuiltInMissedCount() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather)), emptyList()).copy(builtInMissed = 1)

        assertEquals(RestoredWidgetSetup(builtInMissed = 1), setup.dismissedById(setup.entryId(0)))
    }

    @Test
    fun settingUpSecondWidgetOfSameProviderSettlesMatchingPositionFirst() {
        val top = saved(weather, y = 0)
        val bottom = saved(weather, y = 2)
        val setup = RestoredWidgetSetup.of(listOf(top, bottom), emptyList())
        // User tapped the bottom placeholder; its real widget landed at y = 2.
        assertEquals(
            listOf(RestoredWidgetStatus.NEEDS_SETUP, RestoredWidgetStatus.SET_UP),
            statuses(setup, listOf(placed(1, weather, y = 2))),
        )
    }

    @Test
    fun settingUpClampedSpanWidgetMatchesByOriginBeforeListOrder() {
        val top = WidgetBackupMetadata(weather, 0, 0, 2, 2)
        val bottom = WidgetBackupMetadata(weather, 0, 2, 2, 2)
        val setup = RestoredWidgetSetup.of(listOf(top, bottom), emptyList())
        // Provider clamped span from 2x2 to 2x1 at the bottom placeholder's origin.
        val clamped = WidgetPlacement(1, weather, CellRect(0, 2, 2, 1))
        assertEquals(
            listOf(RestoredWidgetStatus.NEEDS_SETUP, RestoredWidgetStatus.SET_UP),
            statuses(setup, listOf(clamped)),
        )
    }

    @Test
    fun movingAndDismissingKeepStableEntryIds() {
        val a = saved(weather, y = 0)
        val b = saved(clock, y = 1)
        val setup = RestoredWidgetSetup.of(listOf(a, b), emptyList())
        val idA = setup.entryId(0)
        val idB = setup.entryId(1)

        val moved = setup.moved(setup.actions[1], CellRect(2, 3, 2, 1, page = 1))
        assertEquals(idA, moved.entryId(0))
        assertEquals(idB, moved.entryId(1))
        assertEquals(CellRect(2, 3, 2, 1, page = 1), moved.actions[1].widget.rect)

        val dismissed = moved.dismissed(moved.actions[0])
        assertEquals(1, dismissed.actions.size)
        assertEquals(idB, dismissed.entryId(0))
    }

    @Test
    fun remapClassicPagesShiftsClassicEntriesAndLeavesVerticalUntouched() {
        val classic = saved(weather, y = 0, page = 2)
        val vertical = saved(clock, y = 0, page = VerticalWidgets.PAGE)
        val setup = RestoredWidgetSetup.of(listOf(classic, vertical), emptyList())
        val remapped = setup.remapClassicPages { page -> if (page == 2) 1 else page }
        assertEquals(1, remapped.actions[0].widget.page)
        assertEquals(VerticalWidgets.PAGE, remapped.actions[1].widget.page)
    }

    @Test
    fun rowsCarryTheStableEntryIdSoSettingsDismissesTheRightOne() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0), saved(weather, 0), saved(clock, 1)), emptyList()).dismissedById(1)
        assertEquals(listOf(2, 3), setup.rows(emptyList()).map { it.entryId })
    }
}
