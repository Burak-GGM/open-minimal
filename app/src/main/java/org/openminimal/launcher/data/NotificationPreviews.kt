package org.openminimal.launcher.data

import android.app.PendingIntent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A notification button that needs no typed reply, so one tap can fire it (Mark as read, Archive). A data class:
 * a re-read notification's [PendingIntent] equals the old one, so an unchanged preview does not recompose.
 */
data class NotificationPreviewAction(
    val title: String,
    val intent: PendingIntent,
)

/**
 * The content of one active notification, read only while the user has opted in to previews
 * ([AppearanceSettings.showNotificationPreviews]). It lives in memory and is never written to disk.
 */
data class NotificationPreview(
    val key: String,
    val packageName: String,
    /** Null for the personal profile, otherwise the user serial, as in [NotificationSignal]. */
    val profileSerial: Long?,
    val title: String,
    val text: String,
    val postTime: Long,
    val isClearable: Boolean = true,
    /** The app asked for the notification to go once it is opened (`FLAG_AUTO_CANCEL`). */
    val autoCancel: Boolean = false,
    val contentIntent: PendingIntent? = null,
    val actions: List<NotificationPreviewAction> = emptyList(),
    /** The sender's picture or the notification's large icon, decoded and scaled off the main thread. */
    val largeIcon: Bitmap? = null,
)

/** The newest previews of one app in one profile, newest first, and how many notifications it has in all. */
data class AppNotificationPreviews(
    val items: List<NotificationPreview>,
    val total: Int,
) {
    val newest: NotificationPreview get() = items.first()

    /** Notifications beyond the newest, for a quiet `+N`. */
    val more: Int get() = (total - 1).coerceAtLeast(0)
}

/** Pure rules that turn active notifications into per-app previews. */
object NotificationPreviewAggregator {
    /** Kept per app: the popup lists this many and the Vertical row shows the first. */
    const val MAX_PER_APP = 3

    /** Longest title or text kept; a preview line is one line, so the rest is never shown. */
    const val MAX_CHARS = 160

    /**
     * Groups [entries] by [NotificationDotKey], with the same filter the dots use (no group summaries, no
     * persistent ongoing notifications, nothing from [excludedPackage]) so a preview never shows for an app
     * without a dot. Entries with neither title nor text are skipped. A key seen twice keeps its last entry.
     */
    fun group(
        entries: Iterable<Pair<NotificationSignal, NotificationPreview>>,
        excludedPackage: String? = null,
    ): Map<String, AppNotificationPreviews> {
        val deduped = LinkedHashMap<String, Pair<NotificationSignal, NotificationPreview>>()
        for (entry in entries) {
            if (entry.first.key.isBlank()) continue
            deduped[entry.first.key] = entry
        }
        val byApp = LinkedHashMap<String, MutableList<NotificationPreview>>()
        for ((signal, preview) in deduped.values) {
            if (!NotificationDotAggregator.counts(signal, excludedPackage)) continue
            if (preview.title.isBlank() && preview.text.isBlank()) continue
            byApp.getOrPut(NotificationDotKey.of(signal.packageName, signal.profileSerial)) { mutableListOf() } += preview
        }
        return byApp.mapValues { (_, previews) ->
            val newestFirst = previews.sortedWith(compareByDescending<NotificationPreview> { it.postTime }.thenBy { it.key })
            AppNotificationPreviews(newestFirst.take(MAX_PER_APP), previews.size)
        }
    }

    /** [current] without the notification [key], as soon as the user dismisses it and before the system confirms. */
    fun without(current: Map<String, AppNotificationPreviews>, key: String): Map<String, AppNotificationPreviews> {
        val appKey = current.entries.firstOrNull { (_, app) -> app.items.any { it.key == key } }?.key ?: return current
        val app = current.getValue(appKey)
        val left = app.items.filterNot { it.key == key }
        return if (left.isEmpty()) current - appKey
        else current + (appKey to AppNotificationPreviews(left, (app.total - 1).coerceAtLeast(left.size)))
    }

    /** One line of plain text: whitespace and line breaks collapse to single spaces, and long text is cut. */
    fun clean(raw: CharSequence?): String {
        if (raw == null) return ""
        val collapsed = raw.toString().trim().replace(WHITESPACE, " ")
        return if (collapsed.length <= MAX_CHARS) collapsed else collapsed.take(MAX_CHARS - 1).trimEnd() + "…"
    }

    /** The first of [candidates] that is not blank once cleaned, or empty. */
    fun firstText(vararg candidates: CharSequence?): String {
        for (candidate in candidates) {
            val text = clean(candidate)
            if (text.isNotEmpty()) return text
        }
        return ""
    }

    private val WHITESPACE = Regex("\\s+")
}

/** How long ago a notification arrived, in the largest whole unit, for a compact `5m` / `3h` / `2d`. */
sealed interface NotificationAge {
    data object Now : NotificationAge
    data class Minutes(val value: Int) : NotificationAge
    data class Hours(val value: Int) : NotificationAge
    data class Days(val value: Int) : NotificationAge

    companion object {
        fun of(postTime: Long, now: Long): NotificationAge {
            val minutes = ((now - postTime) / 60_000L).coerceAtLeast(0L)
            return when {
                minutes < 1 -> Now
                minutes < 60 -> Minutes(minutes.toInt())
                minutes < 24 * 60 -> Hours((minutes / 60).toInt())
                else -> Days((minutes / (24 * 60)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
    }
}

/**
 * In-memory store of notification previews, filled by
 * [org.openminimal.launcher.system.LauncherNotificationListener] only while [enabled]. Turning previews off
 * empties it at once, and the listener then stops reading notification content.
 */
object NotificationPreviewStore {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _previews = MutableStateFlow<Map<String, AppNotificationPreviews>>(emptyMap())
    val previews: StateFlow<Map<String, AppNotificationPreviews>> = _previews.asStateFlow()

    /** Set by the connected listener; cancels a notification by its key. */
    @Volatile
    private var canceller: ((String) -> Unit)? = null

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        if (!enabled) clear()
    }

    fun publish(previews: Map<String, AppNotificationPreviews>) {
        // A sync that started before previews were turned off must not bring the content back.
        _previews.value = if (_enabled.value) previews else emptyMap()
    }

    fun clear() {
        _previews.value = emptyMap()
    }

    /** Dismisses [key] as the shade would. The preview goes at once; the system then confirms the removal. */
    fun dismiss(key: String) {
        val cancel = canceller ?: return
        _previews.value = NotificationPreviewAggregator.without(_previews.value, key)
        runCatching { cancel(key) }
    }

    internal fun attach(cancel: (String) -> Unit) {
        canceller = cancel
    }

    internal fun detach() {
        canceller = null
    }
}
