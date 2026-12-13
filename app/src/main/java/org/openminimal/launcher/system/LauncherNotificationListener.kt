package org.openminimal.launcher.system

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.openminimal.launcher.data.NotificationDotAggregator
import org.openminimal.launcher.data.NotificationDotStore
import org.openminimal.launcher.data.NotificationPreview
import org.openminimal.launcher.data.NotificationPreviewAction
import org.openminimal.launcher.data.NotificationPreviewAggregator
import org.openminimal.launcher.data.NotificationPreviewStore
import org.openminimal.launcher.data.NotificationSignal
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional notification listener. By default it publishes ONLY per-package unread counts to
 * [NotificationDotStore] and never reads titles, text, extras or intents. Only while the user has opted in to
 * previews ([NotificationPreviewStore.enabled]) does it also read each notification's title, text, time,
 * intents and picture into [NotificationPreviewStore], in memory.
 *
 * Callbacks arrive on the main thread. They only schedule a sync on a background thread, and a burst of posts
 * (a group chat, a sync) collapses into one sync [SYNC_DELAY_MS] later, so the home never recomposes per post.
 */
class LauncherNotificationListener : NotificationListenerService() {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var scope: CoroutineScope? = null
    private val syncPending = AtomicBoolean(false)

    /** False once disconnected, so a sync still running then cannot publish after the stores were cleared. */
    @Volatile
    private var connected = false
    private val sync = Runnable {
        syncPending.set(false)
        syncActiveNotifications()
    }

    /**
     * Decoded large icons by notification key and post time, so a re-sync does not decode them again.
     * Touched only on the sync thread.
     */
    private val iconCache = HashMap<String, Pair<Long, Bitmap?>>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        // A rebind without a disconnect in between must not leave the old sync thread running.
        if (thread != null) shutdown()
        connected = true
        val thread = HandlerThread("notification-sync", Process.THREAD_PRIORITY_BACKGROUND).also { it.start() }
        this.thread = thread
        handler = Handler(thread.looper)
        NotificationPreviewStore.attach { key -> runCatching { cancelNotification(key) } }
        // Turning previews on reads what is already in the shade; turning them off is handled by the store.
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            NotificationPreviewStore.enabled.drop(1).onEach { requestSync(immediate = true) }.launchIn(scope)
        }
        requestSync(immediate = true)
    }

    override fun onListenerDisconnected() {
        shutdown()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        requestSync()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        requestSync()
    }

    private fun requestSync(immediate: Boolean = false) {
        val handler = handler ?: return
        if (immediate) {
            handler.removeCallbacks(sync)
            syncPending.set(true)
            handler.post(sync)
        } else if (syncPending.compareAndSet(false, true)) {
            handler.postDelayed(sync, SYNC_DELAY_MS)
        }
    }

    private fun shutdown() {
        connected = false
        scope?.cancel()
        scope = null
        handler?.let { handler ->
            handler.removeCallbacksAndMessages(null)
            handler.post { iconCache.clear() }
        }
        handler = null
        thread?.quitSafely()
        thread = null
        syncPending.set(false)
        NotificationPreviewStore.detach()
        NotificationDotStore.clear()
        NotificationPreviewStore.clear()
    }

    /** Null for the personal profile; AppRepository gives non-personal apps their user serial. */
    private fun profileSerialOf(sbn: StatusBarNotification): Long? {
        val user = sbn.user ?: return null
        if (user == Process.myUserHandle()) return null
        val userManager = getSystemService(UserManager::class.java) ?: return null
        return runCatching { userManager.getSerialNumberForUser(user) }.getOrNull()?.takeIf { it >= 0 }
    }

    /** Runs on the sync thread. */
    private fun syncActiveNotifications() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        if (!connected) return
        val signals = active.map { sbn ->
            val notification = sbn.notification
            val flags = notification?.flags ?: 0
            sbn to NotificationSignal(
                packageName = sbn.packageName.orEmpty(),
                key = sbn.key.orEmpty(),
                isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0,
                isClearable = sbn.isClearable,
                badgeCount = notification?.number?.takeIf { it > 0 } ?: 1,
                profileSerial = profileSerialOf(sbn),
            )
        }
        NotificationDotStore.updateFromSignals(signals.map { it.second }, excludedPackage = packageName)
        if (!NotificationPreviewStore.enabled.value) {
            iconCache.clear()
            NotificationPreviewStore.clear()
            return
        }
        val entries = signals.mapNotNull { (sbn, signal) ->
            if (!NotificationDotAggregator.counts(signal, packageName)) return@mapNotNull null
            preview(sbn, signal)?.let { signal to it }
        }
        val grouped = NotificationPreviewAggregator.group(entries, excludedPackage = packageName)
        // Only shown previews carry a picture; decode those and forget the rest.
        val shown = grouped.values.flatMap { it.items }
        val activeByKey = active.associateBy { it.key.orEmpty() }
        val withIcons = shown.associate { it.key to it.copy(largeIcon = largeIcon(activeByKey, it)) }
        iconCache.keys.retainAll(withIcons.keys)
        if (!connected) return
        NotificationPreviewStore.publish(
            grouped.mapValues { (_, app) -> app.copy(items = app.items.map { withIcons.getValue(it.key) }) },
        )
    }

    /** Title, text and intents as Launcher3's NotificationInfo reads them. No picture yet (see [largeIcon]). */
    private fun preview(sbn: StatusBarNotification, signal: NotificationSignal): NotificationPreview? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        val title = NotificationPreviewAggregator.firstText(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_TITLE_BIG),
            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE),
        )
        val text = NotificationPreviewAggregator.firstText(
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
        )
        // A reply needs a text field the launcher does not offer; the rest fire with one tap.
        val actions = notification.actions.orEmpty().mapNotNull { action ->
            val intent = action?.actionIntent ?: return@mapNotNull null
            if (!action.remoteInputs.isNullOrEmpty()) return@mapNotNull null
            val label = NotificationPreviewAggregator.clean(action.title)
            if (label.isEmpty()) null else NotificationPreviewAction(label, intent)
        }.take(MAX_ACTIONS)
        return NotificationPreview(
            key = signal.key,
            packageName = signal.packageName,
            profileSerial = signal.profileSerial,
            title = title,
            text = text,
            postTime = sbn.postTime,
            isClearable = sbn.isClearable,
            autoCancel = (notification.flags and Notification.FLAG_AUTO_CANCEL) != 0,
            contentIntent = notification.contentIntent,
            actions = actions,
        )
    }

    /** The sender's picture, decoded once per notification post and scaled down to [ICON_PX]. */
    private fun largeIcon(activeByKey: Map<String, StatusBarNotification>, preview: NotificationPreview): Bitmap? {
        iconCache[preview.key]?.takeIf { it.first == preview.postTime }?.let { return it.second }
        val icon = activeByKey[preview.key]?.notification?.getLargeIcon()
        val bitmap = icon?.let { runCatching { it.loadDrawable(this) }.getOrNull() }?.let { drawable ->
            runCatching {
                val source = (drawable as? BitmapDrawable)?.bitmap
                if (source != null) {
                    // A hardware bitmap cannot be drawn into a software one; copy it out first.
                    val software = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
                    val scaled = try {
                        software.scale(ICON_PX, ICON_PX)
                    } catch (t: Throwable) {
                        if (software !== source) software.recycle()
                        throw t
                    }
                    if (software !== source && scaled !== software) software.recycle()
                    scaled
                } else {
                    createBitmap(ICON_PX, ICON_PX).also { out ->
                        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
                        drawable.draw(Canvas(out))
                    }
                }
            }.getOrNull()
        }
        iconCache[preview.key] = preview.postTime to bitmap
        return bitmap
    }

    private companion object {
        /** Long enough to fold a burst into one update, short enough to feel immediate. */
        const val SYNC_DELAY_MS = 120L
        const val MAX_ACTIONS = 2

        /** Pictures are drawn at 40dp at most; 120px covers that at 3x density. */
        const val ICON_PX = 120
    }
}

/** Checks and opens Android's system notification-access screen for [LauncherNotificationListener]. */
object NotificationAccess {
    private const val ENABLED_LISTENERS_KEY = "enabled_notification_listeners"

    fun isGranted(context: Context): Boolean {
        val flat = runCatching {
            Settings.Secure.getString(context.contentResolver, ENABLED_LISTENERS_KEY)
        }.getOrNull()
        return NotificationDotAggregator.isPackageEnabledInSetting(flat, context.packageName)
    }

    fun openSettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess
}
