package org.openminimal.launcher.system

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import org.openminimal.launcher.data.MediaCardInfo
import org.openminimal.launcher.data.MediaCardRules
import org.openminimal.launcher.data.MediaPlayback
import org.openminimal.launcher.data.MediaSessionSnapshot

/** What the card draws and drives: the pure [info], a small cover, and the session's transport. */
class ActiveMedia internal constructor(
    val info: MediaCardInfo,
    val art: ImageBitmap?,
    private val controller: MediaController,
) {
    val sessionActivity: PendingIntent? get() = runCatching { controller.sessionActivity }.getOrNull()

    fun playPause() = runCatching {
        if (info.playing) controller.transportControls.pause() else controller.transportControls.play()
    }

    fun previous() = runCatching { controller.transportControls.skipToPrevious() }
    fun next() = runCatching { controller.transportControls.skipToNext() }

    // The cover is compared by identity: a new track brings a new bitmap, and the same one must not recompose.
    override fun equals(other: Any?): Boolean =
        other is ActiveMedia && other.info == info && other.art === art && other.controller == controller

    override fun hashCode(): Int = info.hashCode() * 31 + controller.hashCode()
}

/**
 * The now-playing session behind Niagara's automatic media card. It reads active MediaSessions through the
 * already-declared [LauncherNotificationListener] (no extra permission), which Android only allows while
 * notification access is granted; without it the flow is a single null.
 *
 * It is event driven and cold: the listeners are registered when a collector starts and removed when it stops,
 * and the UI collects it lifecycle-aware, so nothing runs while the home is not visible. The only timer is one
 * delayed refresh that retires a paused card once [MediaCardRules.PAUSED_TIMEOUT_MILLIS] has passed.
 */
object ActiveMediaRepository {
    /** Longest side of the cover kept for the card; it is drawn at about 48 dp. */
    private const val ART_MAX_PX = 144

    fun observe(context: Context): Flow<ActiveMedia?> {
        val app = context.applicationContext
        return rawSessions(app).let { raw ->
            flow {
                // Downscaling happens once per distinct cover and off the main thread (the flowOn below).
                var lastSource: Bitmap? = null
                var lastScaled: ImageBitmap? = null
                raw.collect { session ->
                    if (session == null) {
                        emit(null)
                        return@collect
                    }
                    val source = session.art
                    if (source !== lastSource) {
                        lastSource = source
                        lastScaled = source?.let(::downscale)?.asImageBitmap()
                    }
                    emit(ActiveMedia(session.info, lastScaled, session.controller))
                }
            }.distinctUntilChanged().flowOn(Dispatchers.Default).conflate()
        }
    }

    private class RawSession(val info: MediaCardInfo, val art: Bitmap?, val controller: MediaController) {
        override fun equals(other: Any?): Boolean =
            other is RawSession && other.info == info && other.art === art && other.controller == controller

        override fun hashCode(): Int = info.hashCode() * 31 + controller.hashCode()
    }

    private fun rawSessions(context: Context): Flow<RawSession?> = callbackFlow<RawSession?> {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        if (manager == null || !NotificationAccess.isGranted(context)) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = ComponentName(context, LauncherNotificationListener::class.java)
        val handler = Handler(Looper.getMainLooper())
        var controllers: List<MediaController> = emptyList()
        val pauseStarts = mutableMapOf<MediaSession.Token, Long>()
        var closed = false

        lateinit var refresh: () -> Unit
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) = refreshIfOpen()
            override fun onMetadataChanged(metadata: MediaMetadata?) = refreshIfOpen()
            override fun onSessionDestroyed() = refreshIfOpen()

            private fun refreshIfOpen() {
                if (!closed) refresh()
            }
        }
        val retire = Runnable { if (!closed) refresh() }

        fun setControllers(next: List<MediaController>) {
            controllers.forEach { runCatching { it.unregisterCallback(callback) } }
            controllers = next
            pauseStarts.keys.retainAll(next.mapTo(HashSet()) { it.sessionToken })
            controllers.forEach { runCatching { it.registerCallback(callback, handler) } }
        }

        refresh = {
            handler.removeCallbacks(retire)
            val now = SystemClock.elapsedRealtime()
            val snapshots = controllers.map { it.toSnapshot(now, pauseStarts) }
            val chosen = MediaCardRules.choose(snapshots)
            val index = chosen?.let { snapshots.indexOf(it) } ?: -1
            if (chosen == null || index < 0) {
                trySend(null)
            } else {
                val controller = controllers[index]
                val info = MediaCardRules.card(chosen)
                trySend(RawSession(info, controller.metadata?.cover(), controller))
                // A paused card retires itself once; a playing one never needs a timer.
                info.hideInMillis?.let { handler.postDelayed(retire, it + 1_000L) }
            }
        }

        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
            if (!closed) {
                setControllers(list.orEmpty())
                refresh()
            }
        }
        try {
            val initial = try {
                manager.addOnActiveSessionsChangedListener(sessionsListener, listener, handler)
                manager.getActiveSessions(listener)
            } catch (_: SecurityException) {
                // Access was revoked between the check and registration.
                trySend(null)
                close()
                return@callbackFlow
            }
            setControllers(initial)
            refresh()
            awaitClose()
        } finally {
            closed = true
            handler.removeCallbacks(retire)
            runCatching { manager.removeOnActiveSessionsChangedListener(sessionsListener) }
            controllers.forEach { runCatching { it.unregisterCallback(callback) } }
            controllers = emptyList()
        }
        // Register, refresh and remove on the same looper so a queued callback cannot reattach after cleanup.
    }.conflate().flowOn(Dispatchers.Main.immediate)

    private fun MediaController.toSnapshot(
        now: Long,
        pauseStarts: MutableMap<MediaSession.Token, Long>,
    ): MediaSessionSnapshot {
        val state = playbackState
        val playback = state?.let { MediaCardRules.playbackOf(it.state) } ?: MediaPlayback.STOPPED
        val meta = metadata
        val token = sessionToken
        val pausedAt = MediaCardRules.pauseStartedAt(playback, state?.lastPositionUpdateTime ?: 0L, pauseStarts[token], now)
        if (pausedAt == null) pauseStarts.remove(token) else pauseStarts[token] = pausedAt
        return MediaSessionSnapshot(
            packageName = packageName.orEmpty(),
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            playback = playback,
            pausedForMillis = if (pausedAt == null) 0L else now - pausedAt,
            actions = state?.actions ?: 0L,
        )
    }

    private fun MediaMetadata.cover(): Bitmap? =
        getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

    /** Software copy at most [ART_MAX_PX] on the long side; null when the platform refuses (hardware bitmaps can). */
    private fun downscale(source: Bitmap): Bitmap? = runCatching {
        val longest = maxOf(source.width, source.height)
        if (longest <= 0) return@runCatching null
        val scale = (ART_MAX_PX.toFloat() / longest).coerceAtMost(1f)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val software = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val scaled = try {
            software.scale(width, height)
        } catch (t: Throwable) {
            if (software !== source) software.recycle()
            throw t
        }
        if (software !== source && scaled !== software) software.recycle()
        scaled
    }.getOrNull()
}

/**
 * The active media for the home surface, or null. Collected lifecycle-aware (STARTED), so the session listeners
 * are gone while the launcher is in the background, and not even registered while [enabled] is false.
 */
@Composable
internal fun rememberActiveMedia(enabled: Boolean): State<ActiveMedia?> {
    val context = LocalContext.current
    val flow = remember(context, enabled) {
        if (enabled) ActiveMediaRepository.observe(context) else flowOf(null)
    }
    return flow.collectAsStateWithLifecycle(initialValue = null)
}
