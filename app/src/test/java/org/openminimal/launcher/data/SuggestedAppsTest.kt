package org.openminimal.launcher.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestedAppsTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L
    private val morning = 9 * 3_600_000L + 100 * day // 09:00 UTC, slot 2
    private val evening = 20 * 3_600_000L + 100 * day // 20:00 UTC, slot 5

    private fun app(name: String, serial: Long? = null) =
        AppEntry(key = "p.$name/.M", packageName = "p.$name", label = name, profileSerial = serial)

    private fun stats(last: Long, slot: Int, n: Int) = LaunchStats(last, List(SuggestedApps.SLOTS) { if (it == slot) n else 0 })

    @Test
    fun neverLaunchedAppsAreNotSuggested() {
        val apps = listOf(app("A"), app("B"))
        assertEquals(emptyList<AppEntry>(), SuggestedApps.rank(apps, emptyMap(), emptyMap(), morning, 5, utc))
    }

    @Test
    fun moreLaunchesRankHigher() {
        val a = app("A"); val b = app("B")
        val counts = mapOf(a.key to 2, b.key to 20)
        assertEquals(listOf(b, a), SuggestedApps.rank(listOf(a, b), counts, emptyMap(), morning, 5, utc))
    }

    @Test
    fun recentUseBeatsStaleUseAtEqualCounts() {
        val old = app("Old"); val fresh = app("Fresh")
        val counts = mapOf(old.key to 5, fresh.key to 5)
        val history = mapOf(old.key to stats(morning - 60 * day, 0, 1), fresh.key to stats(morning - day, 0, 1))
        assertEquals(listOf(fresh, old), SuggestedApps.rank(listOf(old, fresh), counts, history, morning, 5, utc))
    }

    @Test
    fun timeOfDayLiftsTheAppUsedAtThisHour() {
        val news = app("News"); val game = app("Game")
        val counts = mapOf(news.key to 6, game.key to 6)
        val history = mapOf(
            news.key to stats(morning - day, SuggestedApps.slotOf(morning, utc), 6),
            game.key to stats(morning - day, SuggestedApps.slotOf(evening, utc), 6),
        )
        assertEquals(news, SuggestedApps.rank(listOf(game, news), counts, history, morning, 1, utc).single())
        assertEquals(game, SuggestedApps.rank(listOf(game, news), counts, history, evening, 1, utc).single())
    }

    @Test
    fun ranksOnlyTheGivenCandidatesAndHonoursTheLimit() {
        val apps = (1..8).map { app("App$it") }
        val counts = apps.associate { it.key to 3 }
        val ranked = SuggestedApps.rank(apps.drop(2), counts, emptyMap(), morning, 5, utc)
        assertEquals(5, ranked.size)
        assertTrue(apps[0] !in ranked && apps[1] !in ranked)
        assertEquals(emptyList<AppEntry>(), SuggestedApps.rank(apps, counts, emptyMap(), morning, 0, utc))
    }

    @Test
    fun tiesAreBrokenDeterministically() {
        val b = app("B"); val a = app("A")
        val counts = mapOf(a.key to 3, b.key to 3)
        assertEquals(listOf(a, b), SuggestedApps.rank(listOf(b, a), counts, emptyMap(), morning, 5, utc))
        assertEquals(listOf(a, b), SuggestedApps.rank(listOf(a, b), counts, emptyMap(), morning, 5, utc))
    }

    @Test
    fun resolveKeepsFrozenOrderAndDropsVanishedApps() {
        val a = app("A"); val b = app("B"); val c = app("C")
        val frozen = listOf(b.key, a.key, c.key)
        assertEquals(listOf(b, a, c), SuggestedApps.resolve(frozen, listOf(a, b, c), 5))
        // B got hidden while the drawer was open: the others keep their order and C moves up.
        assertEquals(listOf(a, c), SuggestedApps.resolve(frozen, listOf(a, c), 5))
        assertEquals(listOf(b), SuggestedApps.resolve(frozen, listOf(a, b, c), 1))
    }

    @Test
    fun recordingCountsTheCurrentSlotAndStampsTheTime() {
        val first = SuggestedApps.record(emptyMap(), "k", morning, utc)
        val second = SuggestedApps.record(first, "k", morning + 1000, utc)
        val slot = SuggestedApps.slotOf(morning, utc)
        assertEquals(2, second.getValue("k").slots[slot])
        assertEquals(morning + 1000, second.getValue("k").lastLaunchMillis)
        assertEquals(first, SuggestedApps.record(first, " ", morning, utc))
    }

    @Test
    fun historyRoundTripsAndSkipsBrokenRows() {
        val history = mapOf("a/.M" to stats(123L, 2, 4), "b/.M" to stats(456L, 5, 1))
        assertEquals(history, SuggestedApps.decode(SuggestedApps.encode(history)))
        assertEquals(emptyMap<String, LaunchStats>(), SuggestedApps.decode("x\tnotanumber\t1,2,3,4,5,6\ny\t5\t1,2"))
        assertEquals(emptyMap<String, LaunchStats>(), SuggestedApps.decode(null))
    }

    @Test
    fun rowSizeFitsNarrowGridsAndCapsAtFive() {
        assertEquals(2, SuggestedApps.limitFor(2))
        assertEquals(3, SuggestedApps.limitFor(3))
        assertEquals(4, SuggestedApps.limitFor(4))
        assertEquals(5, SuggestedApps.limitFor(5))
        assertEquals(5, SuggestedApps.limitFor(7))
    }

    @Test
    fun defaultFollowsTheStyleUnlessChosen() {
        assertTrue(DrawerSettings().showsSuggestions(LauncherStyle.ANDROID))
        assertTrue(!DrawerSettings().showsSuggestions(LauncherStyle.MINIMAL))
        assertTrue(DrawerSettings(showSuggestions = true).showsSuggestions(LauncherStyle.MINIMAL))
        assertTrue(!DrawerSettings(showSuggestions = false).showsSuggestions(LauncherStyle.ANDROID))
    }

    @Test
    fun rankingIsReplacedOnlyWhileTheDrawerIsOutOfSight() {
        // Closed: always re-rank, so the row is final before the drawer opens.
        assertTrue(SuggestedApps.mayRerank(drawerSeen = false, showing = true))
        assertTrue(SuggestedApps.mayRerank(drawerSeen = false, showing = false))
        // Open or sliding with a row showing: frozen, never reshuffled under the finger.
        assertTrue(!SuggestedApps.mayRerank(drawerSeen = true, showing = true))
        // Opened before warm-up ranked anything: rank once.
        assertTrue(SuggestedApps.mayRerank(drawerSeen = true, showing = false))
    }
}
