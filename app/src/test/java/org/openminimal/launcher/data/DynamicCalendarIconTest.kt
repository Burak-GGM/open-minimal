package org.openminimal.launcher.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicCalendarIconTest {
    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-12-06T23:30:00Z. */
    private val lateDec6Utc = 1_796_599_800_000L

    @Test
    fun dayOfMonthHonoursTimeZoneAndMidnightRollover() {
        assertEquals(6, DynamicCalendarIcon.dayOfMonth(lateDec6Utc, utc))
        assertEquals(7, DynamicCalendarIcon.dayOfMonth(lateDec6Utc + 30 * 60_000L, utc))
        // In Tokyo (UTC+9), 23:30 UTC on Dec 6 is already 08:30 on Dec 7.
        assertEquals(7, DynamicCalendarIcon.dayOfMonth(lateDec6Utc, TimeZone.getTimeZone("Asia/Tokyo")))
    }

    @Test
    fun dayIndexMapsOneBasedDaysToZeroBasedArrayIndices() {
        assertEquals(0, DynamicCalendarIcon.dayIndex(1))
        assertEquals(6, DynamicCalendarIcon.dayIndex(7))
        assertEquals(30, DynamicCalendarIcon.dayIndex(31))
        assertEquals(-1, DynamicCalendarIcon.dayIndex(0))
        assertEquals(-1, DynamicCalendarIcon.dayIndex(-5))
        assertEquals(-1, DynamicCalendarIcon.dayIndex(32))
    }

    @Test
    fun resourceIdForDayMapsEveryValidDayAndRejectsOutOfBounds() {
        val ids = IntArray(31) { dayIndex -> 0x7f080000 + dayIndex + 1 }
        assertEquals(0x7f080001, DynamicCalendarIcon.resourceIdForDay(1, ids))
        assertEquals(0x7f080007, DynamicCalendarIcon.resourceIdForDay(7, ids))
        assertEquals(0x7f08001f, DynamicCalendarIcon.resourceIdForDay(31, ids))

        assertEquals(0, DynamicCalendarIcon.resourceIdForDay(0, ids))
        assertEquals(0, DynamicCalendarIcon.resourceIdForDay(32, ids))
        assertEquals(0, DynamicCalendarIcon.resourceIdForDay(15, IntArray(10) { it + 1 }))
        assertEquals(0, DynamicCalendarIcon.resourceIdForDay(1, intArrayOf()))
    }

    @Test
    fun metadataArrayIdChecksPackageKeyThenGoogleCalendarFallback() {
        val googleMeta = mapOf("com.google.android.calendar.dynamic_icons" to 42)
        assertEquals(
            42,
            DynamicCalendarIcon.metadataArrayId("com.google.android.calendar") { googleMeta[it] ?: 0 },
        )

        val customPkgMeta = mapOf("org.example.calendar.dynamic_icons" to 99)
        assertEquals(
            99,
            DynamicCalendarIcon.metadataArrayId("org.example.calendar") { customPkgMeta[it] ?: 0 },
        )

        // Third-party calendar reusing Google Calendar's standard metadata key still resolves.
        assertEquals(
            42,
            DynamicCalendarIcon.metadataArrayId("org.example.calendar") { googleMeta[it] ?: 0 },
        )

        assertEquals(0, DynamicCalendarIcon.metadataArrayId("org.example.calendar") { 0 })
        assertEquals(0, DynamicCalendarIcon.metadataArrayId("   ") { 42 })
    }

    @Test
    fun packDrawableCandidatesPreferUnpaddedAndOfferZeroPaddedFallback() {
        assertEquals(listOf("calendar_1", "calendar_01"), DynamicCalendarIcon.packDrawableCandidates("calendar_", 1))
        assertEquals(listOf("calendar_9", "calendar_09"), DynamicCalendarIcon.packDrawableCandidates("calendar_", 9))
        assertEquals(listOf("calendar_10"), DynamicCalendarIcon.packDrawableCandidates("calendar_", 10))
        assertEquals(listOf("calendar_31"), DynamicCalendarIcon.packDrawableCandidates("calendar_", 31))
        assertEquals(emptyList<String>(), DynamicCalendarIcon.packDrawableCandidates("", 7))
        assertEquals(emptyList<String>(), DynamicCalendarIcon.packDrawableCandidates("calendar_", 0))
        assertEquals(emptyList<String>(), DynamicCalendarIcon.packDrawableCandidates("calendar_", 32))
    }

    @Test
    fun millisUntilNextMidnightComputesExactRemainderAndFullDayAtMidnight() {
        assertEquals(30 * 60_000L, DynamicCalendarIcon.millisUntilNextMidnight(lateDec6Utc, utc))
        val exactMidnight = lateDec6Utc + 30 * 60_000L
        assertEquals(24 * 60 * 60_000L, DynamicCalendarIcon.millisUntilNextMidnight(exactMidnight, utc))
    }

    @Test
    fun systemResolverPackagesAreFilteredOut() {
        assertTrue(DynamicCalendarIcon.isSystemResolverPackage(null))
        assertTrue(DynamicCalendarIcon.isSystemResolverPackage(""))
        assertTrue(DynamicCalendarIcon.isSystemResolverPackage("android"))
        assertTrue(DynamicCalendarIcon.isSystemResolverPackage("com.android.intentresolver"))
        assertFalse(DynamicCalendarIcon.isSystemResolverPackage("com.google.android.calendar"))
    }

    @Test
    fun renderRequestCacheKeyChangesWhenCalendarDayChanges() {
        val base = IconRenderRequest(calendarDay = 0).cacheKey("com.google.android.calendar/.Main", 1L)
        val day6 = IconRenderRequest(calendarDay = 6).cacheKey("com.google.android.calendar/.Main", 1L)
        val day7 = IconRenderRequest(calendarDay = 7).cacheKey("com.google.android.calendar/.Main", 1L)
        assertNotEquals(base, day6)
        assertNotEquals(day6, day7)
    }
}
