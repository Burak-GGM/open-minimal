package org.openminimal.launcher.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicClockIconTest {
    private val utc = TimeZone.getTimeZone("UTC")

    /** The Pixel clock's declaration: all three hands, drawn at 10:10:30. */
    private val pixel = DynamicClockIcon.Metadata(
        iconResId = 7, hourLayer = 1, minuteLayer = 2, secondLayer = 3,
        defaultHour = 10, defaultMinute = 10, defaultSecond = 30,
    )
    private val upright = pixel.copy(defaultHour = 0, defaultMinute = 0, defaultSecond = 0)

    @Test
    fun metadataIsParsedFromTheDeclaredKeys() {
        val values = mapOf(
            DynamicClockIcon.KEY_ICON to 7,
            DynamicClockIcon.KEY_HOUR_LAYER to 1,
            DynamicClockIcon.KEY_MINUTE_LAYER to 2,
            DynamicClockIcon.KEY_SECOND_LAYER to 3,
            DynamicClockIcon.KEY_DEFAULT_HOUR to 10,
            DynamicClockIcon.KEY_DEFAULT_MINUTE to 10,
            DynamicClockIcon.KEY_DEFAULT_SECOND to 30,
        )
        assertEquals(pixel, DynamicClockIcon.parseMetadata { key, default -> values[key] ?: default })
    }

    @Test
    fun missingIconOrHandsFallBackToNoDynamicIcon() {
        assertNull(DynamicClockIcon.parseMetadata { _, default -> default })
        val iconOnly = mapOf(DynamicClockIcon.KEY_ICON to 5)
        assertNull(DynamicClockIcon.parseMetadata { key, default -> iconOnly[key] ?: default })
        val hourOnly = mapOf(DynamicClockIcon.KEY_ICON to 5, DynamicClockIcon.KEY_HOUR_LAYER to 0)
        val parsed = DynamicClockIcon.parseMetadata { key, default -> hourOnly[key] ?: default }
        assertEquals(0, parsed?.hourLayer)
        assertEquals(DynamicClockIcon.NO_LAYER, parsed?.minuteLayer)
        assertTrue(parsed?.hasHands == true)
    }

    @Test
    fun outOfRangeDefaultTimesAreWrapped() {
        val values = mapOf(
            DynamicClockIcon.KEY_ICON to 5, DynamicClockIcon.KEY_HOUR_LAYER to 0,
            DynamicClockIcon.KEY_DEFAULT_HOUR to 15, DynamicClockIcon.KEY_DEFAULT_MINUTE to -5, DynamicClockIcon.KEY_DEFAULT_SECOND to 61,
        )
        val parsed = DynamicClockIcon.parseMetadata { key, default -> values[key] ?: default }!!
        assertEquals(3, parsed.defaultHour)
        assertEquals(55, parsed.defaultMinute)
        assertEquals(1, parsed.defaultSecond)
    }

    @Test
    fun levelsCountTicksFromTwelveOClock() {
        // 3:15:20 -> hour hand 3h15m of 720, minute hand 3*60+15 ticks, second hand 20 s.
        assertEquals(DynamicClockIcon.HandLevels(195, 195, 200), DynamicClockIcon.levels(upright, 3, 15, 20))
        assertEquals(DynamicClockIcon.HandLevels(0, 0, 0), DynamicClockIcon.levels(upright, 0, 0, 0))
        assertEquals(DynamicClockIcon.HandLevels(719, 719, 590), DynamicClockIcon.levels(upright, 11, 59, 59))
    }

    @Test
    fun levelsAreRelativeToTheTimeTheArtworkIsDrawnAt() {
        // At the drawn time (10:10:30) no hand has turned.
        val atDefault = DynamicClockIcon.levels(pixel, 10, 10, 30)
        assertEquals(DynamicClockIcon.HandLevels(0, 600, 0), atDefault)
        // Five minutes later the minute hand is five ticks on and the hour hand five minute-ticks on.
        val later = DynamicClockIcon.levels(pixel, 10, 15, 30)
        assertEquals(5, later.hour)
        assertEquals(atDefault.minute + 5, later.minute)
        assertEquals(0, later.second)
        // Hours wrap: 1:10 is three hours after the drawn 10:10; 9:00 is just short of twelve hours after it.
        assertEquals(3 * 60, DynamicClockIcon.levels(pixel, 1, 10, 30).hour)
        assertEquals(12 * 60 - 70, DynamicClockIcon.levels(pixel, 9, 0, 30).hour)
        // The minute hand's level is a whole number of turns apart from the artwork's own minute.
        assertEquals(55, (DynamicClockIcon.levels(pixel, 11, 5, 30).minute) % 60)
    }

    @Test
    fun handsWithoutALayerGetNoLevel() {
        val hourOnly = upright.copy(minuteLayer = DynamicClockIcon.NO_LAYER, secondLayer = DynamicClockIcon.NO_LAYER)
        val levels = DynamicClockIcon.levels(hourOnly, 2, 30, 10)
        assertEquals(150, levels.hour)
        assertEquals(DynamicClockIcon.NO_LEVEL, levels.minute)
        assertEquals(DynamicClockIcon.NO_LEVEL, levels.second)
    }

    @Test
    fun levelsAtUsesTheTwelveHourClockOfTheZone() {
        // 2026-12-07 15:45:10 UTC is 3:45:10 on a twelve-hour clock.
        val now = 1_796_658_310_000L
        assertEquals(DynamicClockIcon.levels(upright, 3, 45, 10), DynamicClockIcon.levelsAt(upright, now, utc))
        val plusThree = TimeZone.getTimeZone("GMT+03:00")
        assertEquals(DynamicClockIcon.levels(upright, 6, 45, 10), DynamicClockIcon.levelsAt(upright, now, plusThree))
    }

    @Test
    fun minuteStampChangesOnlyAtMinuteBoundaries() {
        val minuteStart = 120_000L
        assertEquals(DynamicClockIcon.minuteStamp(minuteStart), DynamicClockIcon.minuteStamp(minuteStart + 59_999))
        assertEquals(DynamicClockIcon.minuteStamp(minuteStart) + 1, DynamicClockIcon.minuteStamp(minuteStart + 60_000))
        assertTrue(DynamicClockIcon.minuteStamp(0) > 0)
        assertEquals(minuteStart, DynamicClockIcon.millisOfStamp(DynamicClockIcon.minuteStamp(minuteStart + 1234)))
    }

    @Test
    fun nextMinuteDelayNeverReachesZero() {
        assertEquals(60_000L, DynamicClockIcon.millisUntilNextMinute(120_000L))
        assertEquals(1L, DynamicClockIcon.millisUntilNextMinute(179_999L))
        assertEquals(30_000L, DynamicClockIcon.millisUntilNextMinute(150_000L))
    }
}
