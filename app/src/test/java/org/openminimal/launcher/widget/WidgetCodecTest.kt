package org.openminimal.launcher.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.WidgetBackupMetadata

class WidgetCodecTest {
    private val placement = WidgetPlacement(7, "com.a/com.a.W", CellRect(1, 2, 3, 4))

    @Test
    fun placementsRoundTrip() {
        val list = listOf(placement, WidgetPlacement(9, "com.b/.W", CellRect(0, 0, 1, 1)))
        assertEquals(list, WidgetCodec.decodePlacements(WidgetCodec.encodePlacements(list)))
    }

    @Test
    fun emptyAndNullDecodeToEmpty() {
        assertEquals(emptyList<WidgetPlacement>(), WidgetCodec.decodePlacements(null))
        assertEquals(emptyList<WidgetPlacement>(), WidgetCodec.decodePlacements(""))
    }

    @Test
    fun malformedRecordsAreSkippedNotFatal() {
        val text = listOf(
            WidgetCodec.encodePlacements(listOf(placement)),
            "garbage",
            "1\tp/c\t-1\t0\t1\t1", // negative cell
            "2\tp/c\t0\t0\t0\t1", // zero span
            "7\tp/c\t0\t0\t1\t1", // duplicate id
            "x\tp/c\t0\t0\t1\t1",
        ).joinToString("\n")
        assertEquals(listOf(placement), WidgetCodec.decodePlacements(text))
    }

    @Test
    fun pendingRoundTrip() {
        val p = PendingWidget(WidgetOperation.ADD, 5, "com.a/.W", WidgetStage.CONFIGURE, true, CellRect(0, 1, 2, 2), 4, true)
        assertEquals(p, WidgetCodec.decodePending(WidgetCodec.encodePending(p)))
    }

    @Test
    fun corruptPendingIsNull() {
        assertNull(WidgetCodec.decodePending("ADD\t5"))
        assertNull(WidgetCodec.decodePending("NOPE\t5\tp/c\tBIND\ttrue\t0\t0\t1\t1\t4\tfalse"))
        assertNull(WidgetCodec.decodePending("ADD\t5\tp/c\tBIND\tmaybe\t0\t0\t1\t1\t4\tfalse"))
        assertNull(WidgetCodec.decodePending(null))
    }

    @Test
    fun idsRoundTrip() {
        assertEquals(setOf(3, 1, 8), WidgetCodec.decodeIds(WidgetCodec.encodeIds(setOf(8, 1, 3))))
        assertEquals(emptySet<Int>(), WidgetCodec.decodeIds(""))
    }

    @Test
    fun pageSurvivesTheRoundTripAndOldRecordsMeanPageZero() {
        val paged = WidgetPlacement(3, "com.a/.W", CellRect(1, 2, 2, 2, page = 4))
        assertEquals(listOf(paged), WidgetCodec.decodePlacements(WidgetCodec.encodePlacements(listOf(paged))))
        // Six fields: the format written before home pages existed.
        assertEquals(
            listOf(WidgetPlacement(7, "p/c", CellRect(1, 2, 3, 4, page = 0))),
            WidgetCodec.decodePlacements("7\tp/c\t1\t2\t3\t4"),
        )
        assertEquals(emptyList<WidgetPlacement>(), WidgetCodec.decodePlacements("7\tp/c\t1\t2\t3\t4\t99"))
        assertEquals(emptyList<WidgetPlacement>(), WidgetCodec.decodePlacements("7\tp/c\t1\t2\t3\t4\t-1"))
    }

    @Test
    fun pendingKeepsPageAndRowsAndReadsTheOldFormat() {
        val p = PendingWidget(WidgetOperation.ADD, 5, "com.a/.W", WidgetStage.BIND, true, CellRect(0, 1, 2, 2, page = 3), 4, false, rows = 5)
        assertEquals(p, WidgetCodec.decodePending(WidgetCodec.encodePending(p)))
        val old = WidgetCodec.decodePending("ADD\t5\tp/c\tBIND\ttrue\t0\t1\t2\t2\t4\tfalse")!!
        assertEquals(0, old.target.page)
        assertEquals(WidgetGrid.MAX_ROWS, old.rows)
    }

    // region restored widget setup

    private val weather = "com.weather/.Card"
    private val clock = "com.clock/.Face"
    private fun saved(provider: String, y: Int = 0, page: Int = 0, label: String? = null) =
        WidgetBackupMetadata(provider, 0, y, 2, 1, page, label)

    @Test
    fun restoredSetupRoundTripsLabelsPagesBaselineAndEntryIds() {
        val existing = listOf(WidgetPlacement(1, weather, CellRect(0, 5, 2, 1)))
        val setup = RestoredWidgetSetup.of(
            listOf(saved(weather, 0, label = "Weather"), saved(clock, 1, page = VerticalWidgets.PAGE), saved(weather, 2, page = 2)),
            existing,
        ).dismissedById(2)
        val decoded = WidgetCodec.decodeRestoredSetup(WidgetCodec.encodeRestoredSetup(setup))
        assertEquals(setup, decoded)
        assertEquals(listOf(1, 3), decoded.entryIds)
        assertEquals("Weather", decoded.actions[0].widget.label)
        assertTrue(decoded.actions[0].canMoveExisting)
    }

    @Test
    fun builtInMissedRoundTripsAndOlderSetsDecodeAsZero() {
        val setup = RestoredWidgetSetup.of(listOf(saved(weather, 0)), emptyList(), firstEntryId = 7).copy(builtInMissed = 2)
        val decoded = WidgetCodec.decodeRestoredSetup(WidgetCodec.encodeRestoredSetup(setup))
        assertEquals(setup, decoded)
        assertEquals(listOf(7), decoded.entryIds)
        assertEquals(2, decoded.builtInMissed)
        assertEquals(RestoredWidgetSetup(builtInMissed = 3), WidgetCodec.decodeRestoredSetup(WidgetCodec.encodeRestoredSetup(RestoredWidgetSetup(builtInMissed = 3))))
        // A set written before the count existed has no such field.
        val old = WidgetCodec.decodeRestoredSetup(
            "{\"version\":1,\"actions\":[{\"entryId\":1,\"provider\":\"a/.A\",\"x\":0,\"y\":0,\"spanX\":1,\"spanY\":1}]}",
        )
        assertEquals(0, old.builtInMissed)
        assertEquals(2, old.nextFreeEntryId)
    }

    @Test
    fun missingOldOrEmptyRestoredSetupMeansNoPendingEntries() {
        val none = RestoredWidgetSetup()
        assertEquals(none, WidgetCodec.decodeRestoredSetup(null))
        assertEquals(none, WidgetCodec.decodeRestoredSetup(""))
        assertEquals(none, WidgetCodec.decodeRestoredSetup("   "))
        assertEquals(none, WidgetCodec.decodeRestoredSetup(WidgetCodec.encodeRestoredSetup(none)))
    }

    @Test
    fun corruptRestoredSetupDecodesToEmptyInsteadOfThrowing() {
        val none = RestoredWidgetSetup()
        assertEquals(none, WidgetCodec.decodeRestoredSetup("not json"))
        assertEquals(none, WidgetCodec.decodeRestoredSetup("[1,2]"))
        assertEquals(none, WidgetCodec.decodeRestoredSetup("{\"version\":99,\"actions\":[{\"provider\":\"p/c\",\"x\":0,\"y\":0,\"spanX\":1,\"spanY\":1}]}"))
        assertEquals(none, WidgetCodec.decodeRestoredSetup("{\"version\":1}"))
        assertEquals(none, WidgetCodec.decodeRestoredSetup("{\"version\":1,\"actions\":\"x\"}"))
    }

    @Test
    fun badRestoredEntriesAreSkippedAndDuplicateIdsReassigned() {
        val json = """{"version":1,"actions":[
            {"entryId":4,"provider":"a/.A","x":0,"y":0,"spanX":2,"spanY":1,"page":0},
            {"entryId":4,"provider":"b/.B","x":1,"y":1,"spanX":2,"spanY":1,"page":1},
            {"entryId":5,"provider":"","x":0,"y":0,"spanX":1,"spanY":1},
            {"entryId":6,"provider":"c/.C","x":-1,"y":0,"spanX":1,"spanY":1},
            {"entryId":7,"provider":"d/.D","x":0,"y":0,"spanX":0,"spanY":1},
            {"entryId":8,"provider":"e/.E","x":0,"y":0,"spanX":1,"spanY":1,"page":99},
            "junk"],
            "baseline":[{"provider":"a/.A","vertical":false,"count":2},{"provider":"gone/.G","vertical":false,"count":3}]}"""
        val decoded = WidgetCodec.decodeRestoredSetup(json)
        assertEquals(listOf("a/.A", "b/.B"), decoded.actions.map { it.widget.provider })
        assertEquals(2, decoded.entryIds.toSet().size)
        assertEquals(4, decoded.entryIds[0])
        // A baseline for a provider with no remaining entry is dropped.
        assertEquals(mapOf(("a/.A" to false) to 2), decoded.baseline)
    }

    // endregion
}
