package org.openminimal.launcher.data

import org.openminimal.launcher.R
import org.openminimal.launcher.widget.InternalWidget

/**
 * Pure, offline discovery helpers for OpenMinimal's native List-mode widgets.
 * Everything works strictly from the device's already-loaded [AppEntry] list — zero network calls.
 */
object NativeWidgetData {
    /** Well-known AI assistant packages in display priority order. */
    val AI_PACKAGES: List<String> = listOf(
        "com.openai.chatgpt",
        "com.google.android.apps.bard",
        "com.anthropic.claude",
        "ai.perplexity.app.android",
        "com.deepseek.chat",
        "com.moonshot.kimichat",
        "com.google.android.apps.labs.language.tailwind",
        "ai.qwen.app",
        "com.alibaba.qwen",
        "com.microsoft.copilot",
        "ai.x.grok",
        "com.meta.ai",
        "com.quora.poe",
        "ai.mistral.chat",
        "com.lumaai.dreammachine",
        "com.facebook.stella",
        "ai.inflection.pi",
        "ai.character.app",
    )

    /** Well-known music and podcast apps in display priority order, for quick-launch when idle. */
    val MUSIC_PACKAGES: List<String> = listOf(
        "com.spotify.music",
        "com.spotify.lite",
        "com.google.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "com.metrolist.music",
        "com.dd3boh.outertune",
        "com.malopieds.innertune",
        "com.zionhuang.music",
        "it.fast4x.rimusic",
        "com.apple.android.music",
        "com.aspiro.tidal",
        "deezer.android.app",
        "com.soundcloud.android",
        "com.amazon.mp3",
        "org.videolan.vlc",
        "com.maxmpz.audioplayer",
        "com.aimp.player",
        "com.rhmsoft.pulsar",
        "app.symfonik.music.player",
        "com.piyush.music",
        "in.krosbits.musicolet",
        "com.bandcamp.android",
        "au.com.shiftyjelly.pocketcasts",
        "de.danoeh.antennapod",
        "com.audible.application",
        "com.sec.android.app.music",
        "tv.plex.labs.plexamp",
    )

    /**
     * Picks installed personal-profile AI apps matching [AI_PACKAGES] in priority order, up to [limit].
     * Paused-profile entries are skipped so the hub only surfaces immediately launchable assistants.
     */
    fun discoverAiApps(apps: List<AppEntry>, limit: Int = 6): List<AppEntry> =
        discoverByPriority(apps, AI_PACKAGES, limit)

    /** Picks installed music / audio apps matching [MUSIC_PACKAGES] in priority order, up to [limit]. */
    fun discoverMusicApps(apps: List<AppEntry>, limit: Int = 4): List<AppEntry> =
        discoverByPriority(apps, MUSIC_PACKAGES, limit)

    private fun discoverByPriority(apps: List<AppEntry>, priorityPackages: List<String>, limit: Int): List<AppEntry> {
        if (apps.isEmpty() || limit <= 0) return emptyList()
        val byPackage = LinkedHashMap<String, AppEntry>(apps.size)
        for (app in apps) {
            if (app.profilePaused || app.profileSerial != null || app.disabled || app.isShortcut) continue
            byPackage.putIfAbsent(app.packageName, app)
        }
        val result = ArrayList<AppEntry>(minOf(limit, priorityPackages.size))
        for (pkg in priorityPackages) {
            val match = byPackage[pkg] ?: continue
            result.add(match)
            if (result.size >= limit) break
        }
        return result
    }

    fun labelRes(kind: InternalWidget): Int = when (kind) {
        InternalWidget.AT_A_GLANCE -> R.string.widget_at_a_glance_label
        InternalWidget.AGENDA -> R.string.widget_native_agenda_label
        InternalWidget.MEDIA_PLAYER -> R.string.widget_native_media_label
        InternalWidget.AI_HUB -> R.string.widget_native_ai_label
        InternalWidget.SCREEN_TIME -> R.string.widget_native_screen_time_label
    }

    fun descriptionRes(kind: InternalWidget): Int = when (kind) {
        InternalWidget.AT_A_GLANCE -> R.string.widget_at_a_glance_description
        InternalWidget.AGENDA -> R.string.widget_native_agenda_description
        InternalWidget.MEDIA_PLAYER -> R.string.widget_native_media_description
        InternalWidget.AI_HUB -> R.string.widget_native_ai_description
        InternalWidget.SCREEN_TIME -> R.string.widget_native_screen_time_description
    }
}
