package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.InternalWidget

class NativeWidgetDataTest {
    private fun app(pkg: String, label: String, serial: Long? = null, paused: Boolean = false) = AppEntry(
        key = if (serial == null) "$pkg/.Main" else "$pkg/.Main#$serial",
        packageName = pkg,
        label = label,
        profileSerial = serial,
        profilePaused = paused,
    )

    @Test
    fun discoverAiAppsFollowsPriorityAndSkipsPausedProfiles() {
        val apps = listOf(
            app("com.anthropic.claude", "Claude"),
            app("com.openai.chatgpt", "ChatGPT"),
            app("ai.perplexity.app.android", "Perplexity", serial = 10L, paused = true),
            app("com.example.other", "Other"),
        )
        val found = NativeWidgetData.discoverAiApps(apps)
        assertEquals(listOf("ChatGPT", "Claude"), found.map { it.label })
    }

    @Test
    fun discoverMusicAppsPrefersPersonalProfileOverWorkProfile() {
        val apps = listOf(
            app("com.spotify.music", "Spotify Work", serial = 10L),
            app("com.spotify.music", "Spotify"),
            app("com.google.android.apps.youtube.music", "YT Music"),
        )
        val found = NativeWidgetData.discoverMusicApps(apps)
        assertEquals(listOf("Spotify", "YT Music"), found.map { it.label })
    }

    @Test
    fun discoverExpandedOfflineAiAndMusicPackagesInOrder() {
        val aiApps = listOf(
            app("com.google.android.apps.labs.language.tailwind", "NotebookLM"),
            app("com.moonshot.kimichat", "Kimi"),
        )
        assertEquals(listOf("Kimi", "NotebookLM"), NativeWidgetData.discoverAiApps(aiApps).map { it.label })

        val musicApps = listOf(
            app("org.videolan.vlc", "VLC"),
            app("com.metrolist.music", "Metrolist"),
        )
        assertEquals(listOf("Metrolist", "VLC"), NativeWidgetData.discoverMusicApps(musicApps).map { it.label })
    }

    @Test
    fun internalWidgetLayoutSupportMatchesVerticalOnlyFlag() {
        assertTrue(InternalWidget.AT_A_GLANCE.supportsLayout(vertical = false))
        assertFalse(InternalWidget.AT_A_GLANCE.supportsLayout(vertical = true))
        assertFalse(InternalWidget.AGENDA.supportsLayout(vertical = false))
        assertTrue(InternalWidget.AGENDA.supportsLayout(vertical = true))
        assertFalse(InternalWidget.MEDIA_PLAYER.supportsLayout(vertical = false))
        assertTrue(InternalWidget.AI_HUB.supportsLayout(vertical = true))
        assertTrue(InternalWidget.SCREEN_TIME.supportsLayout(vertical = true))
    }

    @Test fun widgetSuggestionsNeverExposeOtherProfilesOrDisabledActivities() {
        val privatePlayer = app("com.spotify.music", "Player", serial = 11L)
        val disabled = app("org.videolan.vlc", "VLC").copy(disabled = true)
        assertTrue(NativeWidgetData.discoverMusicApps(listOf(privatePlayer, disabled)).isEmpty())
        assertTrue(NativeWidgetData.discoverAiApps(listOf(app("com.openai.chatgpt", "Work", serial = 10L))).isEmpty())
    }
}
