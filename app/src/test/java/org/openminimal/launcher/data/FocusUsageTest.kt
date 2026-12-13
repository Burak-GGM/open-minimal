package org.openminimal.launcher.data

import org.junit.Assert.*
import org.junit.Test

class FocusUsageTest {
    @Test fun clipsSpanningSessionAtMidnight() {
        val usage = FocusUsage.calculate(listOf(FocusUsageEvent("a", 50, true), FocusUsageEvent("a", 180, false)), 100, 200)
        assertEquals(80L, usage.packages["a"])
    }
    @Test fun ongoingSessionIsCountedUntilNow() {
        val usage = FocusUsage.calculate(listOf(FocusUsageEvent("a", 110, true)), 100, 200)
        assertEquals(90L, usage.totalMillis)
    }
    @Test fun overlappingActivitiesDoNotDoubleCountPackage() {
        val events = listOf(FocusUsageEvent("a", 110, true, "first"), FocusUsageEvent("a", 120, true, "second"),
            FocusUsageEvent("a", 130, false, "first"), FocusUsageEvent("a", 150, false, "second"))
        assertEquals(40L, FocusUsage.calculate(events, 100, 200).totalMillis)
    }
    @Test fun screenOffOrShutdownEndsSessions() {
        val events = listOf(FocusUsageEvent("a", 110, true), FocusUsageEvent("", 130, false, clearAll = true))
        assertEquals(20L, FocusUsage.calculate(events, 100, 200).totalMillis)
    }
    @Test fun repeatedPauseAndOutOfWindowEventsAreHarmless() {
        val events = listOf(FocusUsageEvent("a", 10, true), FocusUsageEvent("a", 40, false),
            FocusUsageEvent("a", 60, false), FocusUsageEvent("a", 210, true))
        assertEquals(0L, FocusUsage.calculate(events, 100, 200).totalMillis)
    }
    @Test fun topFiveAreSortedByUsage() {
        val events = (1..6).flatMap { listOf(FocusUsageEvent("app$it", 100, true), FocusUsageEvent("app$it", 100L + it, false)) }
        val usage = FocusUsage.calculate(events, 100, 200)
        assertEquals(listOf("app6", "app5", "app4", "app3", "app2"), usage.topApps.map { it.first })
        assertEquals(21L, usage.totalMillis)
    }
}
