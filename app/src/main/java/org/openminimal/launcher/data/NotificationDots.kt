package org.openminimal.launcher.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Minimal metadata extracted from a status bar notification for unread dot aggregation.
 * Intentionally excludes notification titles, text, extras, and intents so notification
 * content is never read or stored.
 */
data class NotificationSignal(
    val packageName: String,
    val key: String,
    val isGroupSummary: Boolean = false,
    val isOngoing: Boolean = false,
    val isClearable: Boolean = true,
    val badgeCount: Int = 1,
    /** Null for the personal profile, otherwise the user serial (work, private space, clone). */
    val profileSerial: Long? = null,
)

/**
 * Key of the dot counts map. Personal apps keep the bare package name; other profiles append
 * `#serial` (same shape as [AppProfileKey]) so Work Slack never lights up Personal Slack.
 */
object NotificationDotKey {
    fun of(packageName: String, profileSerial: Long?): String =
        if (profileSerial == null) packageName else "$packageName#$profileSerial"
}

/** Pure per-package, per-profile unread notification counter. */
object NotificationDotAggregator {
    /**
     * Aggregates [signals] into a map of [NotificationDotKey] `-> count`.
     *
     * Rules:
     * - Ignores [excludedPackage] (typically the launcher itself) and blank package names.
     * - Ignores group summary notifications so grouped conversations are not double-counted.
     * - Ignores non-clearable ongoing notifications (persistent foreground services like media/VPN).
     * - Deduplicates by [NotificationSignal.key] (keeping the latest entry for a key).
     * - Counts each qualifying notification by `badgeCount.coerceAtLeast(1)`.
     */
    fun aggregate(
        signals: Iterable<NotificationSignal>,
        excludedPackage: String? = null,
    ): Map<String, Int> {
        val deduped = LinkedHashMap<String, NotificationSignal>()
        for (signal in signals) {
            if (signal.key.isBlank()) continue
            deduped[signal.key] = signal
        }
        val counts = LinkedHashMap<String, Int>()
        for (signal in deduped.values) {
            if (!counts(signal, excludedPackage)) continue
            val delta = signal.badgeCount.coerceAtLeast(1)
            val countKey = NotificationDotKey.of(signal.packageName, signal.profileSerial)
            val current = counts[countKey] ?: 0
            // Guard against overflow from extreme Notification.number values.
            counts[countKey] = (current.toLong() + delta.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        return counts
    }

    /** Whether [signal] lights a dot; notification previews follow the same rule (see [aggregate]). */
    fun counts(signal: NotificationSignal, excludedPackage: String? = null): Boolean {
        val pkg = signal.packageName
        if (pkg.isBlank() || pkg == excludedPackage) return false
        if (signal.isGroupSummary) return false
        return !(signal.isOngoing && !signal.isClearable)
    }

    /**
     * Unread total for a folder: the sum of [counts] over each of [apps], looked up by package and profile
     * like an icon's own dot. Pinned shortcuts own no dot, and an app listed twice counts once.
     */
    fun folderUnreadCount(apps: Iterable<AppEntry>, counts: Map<String, Int>): Int {
        if (counts.isEmpty()) return 0
        var total = 0L
        // Counts are per package and profile, so two activities of one app share one count: add it once.
        val keys = apps.filterNot { it.isShortcut }.mapTo(LinkedHashSet()) { NotificationDotKey.of(it.packageName, it.profileSerial) }
        for (key in keys) total += counts[key] ?: 0
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Formats a badge count for compact display inside an icon dot. */
    fun formatBadgeCount(count: Int): String = when {
        count <= 0 -> ""
        count > 99 -> "99+"
        else -> count.toString()
    }

    /**
     * Checks whether [packageName] appears in Android's colon-separated
     * `enabled_notification_listeners` secure setting string.
     */
    fun isPackageEnabledInSetting(enabledListenersFlat: String?, packageName: String): Boolean {
        if (enabledListenersFlat.isNullOrBlank() || packageName.isBlank()) return false
        return enabledListenersFlat.split(':').any { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@any false
            val slash = trimmed.indexOf('/')
            val pkg = if (slash > 0) trimmed.substring(0, slash) else trimmed
            pkg == packageName
        }
    }
}

/**
 * In-memory reactive store holding ONLY per-package-and-profile unread counts published by
 * [org.openminimal.launcher.system.LauncherNotificationListener].
 */
object NotificationDotStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    fun updateFromSignals(signals: Iterable<NotificationSignal>, excludedPackage: String? = null) {
        _counts.value = NotificationDotAggregator.aggregate(signals, excludedPackage)
    }

    fun clear() {
        _counts.value = emptyMap()
    }
}
