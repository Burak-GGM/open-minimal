package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSuggestionsTest {
    private val drawables = listOf(
        "youtube", "youtube_music", "ic_youtube_studio", "maps", "google_maps", "gmail", "calculator",
        "camera", "clock_alarm", "deskclock", "whatsapp", "telegram", "weather_sun", "photos",
    )

    @Test
    fun exactLabelMatchRanksFirst() {
        val ranked = IconSuggestions.rank("YouTube", "com.google.android.youtube", drawables)
        assertEquals("youtube", ranked.first())
        assertTrue("youtube_music" in ranked)
    }

    @Test
    fun packageSegmentFindsAppsWhoseLabelDiffers() {
        val ranked = IconSuggestions.rank("Mesajlar", "org.telegram.messenger", drawables + "messenger")
        assertEquals("messenger", ranked.first())
        assertTrue("telegram" in ranked)
    }

    @Test
    fun multiWordLabelPrefersTheFullMatch() {
        val ranked = IconSuggestions.rank("Google Maps", "com.google.android.apps.maps", drawables)
        assertEquals(listOf("google_maps", "maps"), ranked.take(2))
    }

    @Test
    fun packMappingComesFirstEvenWithoutANameMatch() {
        val ranked = IconSuggestions.rank("Clock", "com.google.android.deskclock", drawables, mapped = listOf("weather_sun"))
        assertEquals("weather_sun", ranked.first())
        assertTrue("deskclock" in ranked)
        assertEquals(ranked.distinct(), ranked)
    }

    @Test
    fun unrelatedAppsGetNoSuggestionsAndLimitIsHonoured() {
        assertTrue(IconSuggestions.rank("Zzyzx", "net.zzyzx.app", drawables).isEmpty())
        val many = (1..40).map { "youtube_$it" }
        assertEquals(5, IconSuggestions.rank("YouTube", "com.google.android.youtube", many, limit = 5).size)
        assertTrue(IconSuggestions.rank("YouTube", "com.x", drawables, limit = 0).isEmpty())
    }

    @Test
    fun genericWordsAloneDoNotMatch() {
        val ranked = IconSuggestions.rank("Google", "com.google.android.googlequicksearchbox", listOf("google_play", "android_auto", "search"))
        assertTrue("android_auto" !in ranked)
    }
}
