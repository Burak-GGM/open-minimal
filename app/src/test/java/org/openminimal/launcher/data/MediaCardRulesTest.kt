package org.openminimal.launcher.data

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCardRulesTest {
    private fun session(
        pkg: String = "com.music",
        title: String? = "Song",
        artist: String? = "Band",
        playback: MediaPlayback = MediaPlayback.PLAYING,
        pausedFor: Long = 0L,
        actions: Long = PlaybackState.ACTION_PLAY_PAUSE,
    ) = MediaSessionSnapshot(pkg, title, artist, playback, pausedFor, actions)

    @Test
    fun platformStatesMapToThreeCases() {
        assertEquals(MediaPlayback.PLAYING, MediaCardRules.playbackOf(PlaybackState.STATE_PLAYING))
        assertEquals(MediaPlayback.PLAYING, MediaCardRules.playbackOf(PlaybackState.STATE_BUFFERING))
        assertEquals(MediaPlayback.PAUSED, MediaCardRules.playbackOf(PlaybackState.STATE_PAUSED))
        assertEquals(MediaPlayback.STOPPED, MediaCardRules.playbackOf(PlaybackState.STATE_STOPPED))
        assertEquals(MediaPlayback.STOPPED, MediaCardRules.playbackOf(PlaybackState.STATE_NONE))
        assertEquals(MediaPlayback.STOPPED, MediaCardRules.playbackOf(PlaybackState.STATE_ERROR))
    }

    @Test
    fun playingAlwaysShowsAndStoppedNeverDoes() {
        assertTrue(MediaCardRules.showable(session()))
        assertFalse(MediaCardRules.showable(session(playback = MediaPlayback.STOPPED)))
    }

    @Test
    fun pausedHidesAfterTheTimeout() {
        val limit = MediaCardRules.PAUSED_TIMEOUT_MILLIS
        assertTrue(MediaCardRules.showable(session(playback = MediaPlayback.PAUSED, pausedFor = limit - 1)))
        assertFalse(MediaCardRules.showable(session(playback = MediaPlayback.PAUSED, pausedFor = limit)))
    }

    @Test
    fun pausedSessionWithoutATimestampStillTimesOut() {
        val started = MediaCardRules.pauseStartedAt(MediaPlayback.PAUSED, 0, null, nowMillis = 2000)
        val now = 2000 + MediaCardRules.PAUSED_TIMEOUT_MILLIS
        val refreshed = MediaCardRules.pauseStartedAt(MediaPlayback.PAUSED, 0, started, now)

        assertEquals(2000L, refreshed)
        assertFalse(MediaCardRules.showable(session(playback = MediaPlayback.PAUSED, pausedFor = now - requireNotNull(refreshed))))
    }

    @Test
    fun playbackClearsThePauseAndTheNextPauseCanUseAReportedTime() {
        assertNull(MediaCardRules.pauseStartedAt(MediaPlayback.PLAYING, 1000, 1000, nowMillis = 3000))
        assertEquals(2500L, MediaCardRules.pauseStartedAt(MediaPlayback.PAUSED, 2500, null, nowMillis = 3000))
    }

    @Test
    fun aSessionWithoutAnyTextIsNotShown() {
        assertFalse(MediaCardRules.showable(session(title = null, artist = " ")))
        assertTrue(MediaCardRules.showable(session(title = null, artist = "Band")))
    }

    @Test
    fun playingBeatsPausedAndNewerPauseBeatsOlder() {
        val paused = session("a", playback = MediaPlayback.PAUSED, pausedFor = 1_000)
        val older = session("b", playback = MediaPlayback.PAUSED, pausedFor = 9_000)
        val playing = session("c")
        assertEquals("c", MediaCardRules.choose(listOf(older, paused, playing))?.packageName)
        assertEquals("a", MediaCardRules.choose(listOf(older, paused))?.packageName)
        assertNull(MediaCardRules.choose(emptyList()))
    }

    @Test
    fun skipButtonsFollowTheSessionsActions() {
        val bare = MediaCardRules.card(session(actions = PlaybackState.ACTION_PLAY_PAUSE))
        assertFalse(bare.canPrevious)
        assertFalse(bare.canNext)
        val full = MediaCardRules.card(
            session(actions = PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS),
        )
        assertTrue(full.canPrevious)
        assertTrue(full.canNext)
        assertTrue(full.canPlayPause)
    }

    @Test
    fun playPauseNeedsTheMatchingActionUnlessTheAppReportsNone() {
        // Playing needs pause; a session that only advertises play cannot be paused from here.
        assertFalse(MediaCardRules.card(session(actions = PlaybackState.ACTION_PLAY)).canPlayPause)
        assertTrue(
            MediaCardRules.card(session(playback = MediaPlayback.PAUSED, actions = PlaybackState.ACTION_PLAY)).canPlayPause,
        )
        assertTrue(MediaCardRules.card(session(actions = 0L)).canPlayPause)
    }

    @Test
    fun cardCarriesTheCountdownOnlyWhilePaused() {
        assertNull(MediaCardRules.card(session()).hideInMillis)
        val paused = MediaCardRules.card(session(playback = MediaPlayback.PAUSED, pausedFor = 10 * 60 * 1000L))
        assertEquals(MediaCardRules.PAUSED_TIMEOUT_MILLIS - 10 * 60 * 1000L, paused.hideInMillis)
    }

    @Test
    fun cardFallsBackToArtistAndDropsDuplicateArtist() {
        val noTitle = MediaCardRules.card(session(title = null, artist = "Band"))
        assertEquals("Band", noTitle.title)
        assertNull(noTitle.artist)
        assertNull(MediaCardRules.card(session(title = "Same", artist = "Same")).artist)
        assertEquals("Band", MediaCardRules.card(session()).artist)
    }

    @Test
    fun switchAndNotificationAccessBothGateTheCard() {
        assertTrue(MediaCardRules.enabled(showMedia = true, hasNotificationAccess = true))
        assertFalse(MediaCardRules.enabled(showMedia = true, hasNotificationAccess = false))
        assertFalse(MediaCardRules.enabled(showMedia = false, hasNotificationAccess = true))
    }

    @Test
    fun focusHidesOnlyDistractingAppsWhileActive() {
        val key = AppProfileKey.encode("com.music/.Main")
        val focus = FocusSettings(
            apps = mapOf(key to AppFocusOptions(distracting = true)),
            active = true,
        )
        assertTrue(MediaCardRules.hiddenByFocus(focus, "com.music", now = 1L))
        assertFalse(MediaCardRules.hiddenByFocus(focus, "com.other", now = 1L))
        assertFalse(MediaCardRules.hiddenByFocus(focus.copy(active = false), "com.music", now = 1L))
        val notDistracting = focus.copy(apps = mapOf(key to AppFocusOptions(pauseSeconds = 5)))
        assertFalse(MediaCardRules.hiddenByFocus(notDistracting, "com.music", now = 1L))
    }

    @Test
    fun defaultsAreOn() {
        assertTrue(VerticalLayoutState().showMedia)
        assertTrue(org.openminimal.launcher.widget.AtAGlanceSettings().showMedia)
    }
}
