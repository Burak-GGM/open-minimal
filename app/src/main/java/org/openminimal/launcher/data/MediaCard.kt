package org.openminimal.launcher.data

import android.media.session.PlaybackState

/** What a media session is doing, reduced to the three cases the card cares about. */
enum class MediaPlayback { PLAYING, PAUSED, STOPPED }

/** One active media session as read from the platform, before any decision about showing it. */
data class MediaSessionSnapshot(
    val packageName: String,
    val title: String?,
    val artist: String?,
    val playback: MediaPlayback,
    /** How long the session has been paused. Zero while playing or on the first observation of a pause. */
    val pausedForMillis: Long = 0L,
    /** [PlaybackState.getActions] bits. */
    val actions: Long = 0L,
)

/** The card's text and button availability. Art and controls live next to it in the UI model. */
data class MediaCardInfo(
    val packageName: String,
    val title: String,
    val artist: String?,
    val playing: Boolean,
    val canPlayPause: Boolean,
    val canPrevious: Boolean,
    val canNext: Boolean,
    /** Delay until a paused card should disappear; null while playing. */
    val hideInMillis: Long?,
)

/**
 * Pure rules for the automatic media card (Niagara's inline player): which session to show, when it
 * goes away again and which buttons it offers. The platform side only feeds [MediaSessionSnapshot]s in.
 */
object MediaCardRules {
    /** A paused player stays on the home this long; Niagara hides it after a while of silence too. */
    const val PAUSED_TIMEOUT_MILLIS = 30 * 60 * 1000L

    /** A player can omit its update timestamp. Keep the first observed pause time for that session. */
    internal fun pauseStartedAt(
        playback: MediaPlayback,
        reportedUpdateMillis: Long,
        previousStartMillis: Long?,
        nowMillis: Long,
    ): Long? = if (playback == MediaPlayback.PAUSED) {
        reportedUpdateMillis.takeIf { it in 1..nowMillis } ?: previousStartMillis ?: nowMillis
    } else null

    /** Maps [PlaybackState] state ids. Buffering and seeking count as playing so the card does not flicker. */
    fun playbackOf(platformState: Int): MediaPlayback = when (platformState) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        -> MediaPlayback.PLAYING
        PlaybackState.STATE_PAUSED -> MediaPlayback.PAUSED
        else -> MediaPlayback.STOPPED
    }

    /** The card needs something to say, and a stopped or long-paused session has nothing to offer. */
    fun showable(snapshot: MediaSessionSnapshot): Boolean = when {
        snapshot.title.isNullOrBlank() && snapshot.artist.isNullOrBlank() -> false
        else -> when (snapshot.playback) {
            MediaPlayback.PLAYING -> true
            MediaPlayback.PAUSED -> snapshot.pausedForMillis < PAUSED_TIMEOUT_MILLIS
            MediaPlayback.STOPPED -> false
        }
    }

    /**
     * The session to show: the first one playing (the system lists the most recently active first), else the one
     * paused most recently.
     */
    fun choose(snapshots: List<MediaSessionSnapshot>): MediaSessionSnapshot? {
        val candidates = snapshots.filter { showable(it) }
        return candidates.firstOrNull { it.playback == MediaPlayback.PLAYING }
            ?: candidates.minByOrNull { it.pausedForMillis }
    }

    fun card(snapshot: MediaSessionSnapshot): MediaCardInfo {
        val actions = snapshot.actions
        val playing = snapshot.playback == MediaPlayback.PLAYING
        // Some players report no actions at all yet still obey the transport controls, so play/pause stays on then.
        val playPause = actions == 0L || actions and (PlaybackState.ACTION_PLAY_PAUSE or
            if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY) != 0L
        val title = snapshot.title?.takeIf { it.isNotBlank() } ?: snapshot.artist.orEmpty()
        return MediaCardInfo(
            packageName = snapshot.packageName,
            title = title,
            // With no title the artist took its place, so it is not said twice.
            artist = snapshot.artist?.takeIf { it.isNotBlank() && it != title },
            playing = playing,
            canPlayPause = playPause,
            canPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            hideInMillis = if (playing) null else (PAUSED_TIMEOUT_MILLIS - snapshot.pausedForMillis).coerceAtLeast(0L),
        )
    }

    /** Whether the card may be drawn: the user switch, and the notification access the sessions need. */
    fun enabled(showMedia: Boolean, hasNotificationAccess: Boolean): Boolean = showMedia && hasNotificationAccess

    /** True while Focus is active and the user marked the media app as distracting, so the card would leak it. */
    fun hiddenByFocus(focus: FocusSettings, packageName: String, now: Long): Boolean {
        if (!focus.isActive(now)) return false
        return focus.apps.any { (key, options) ->
            options.distracting && AppProfileKey.decode(key)?.component?.substringBefore('/') == packageName
        }
    }
}
