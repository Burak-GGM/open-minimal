package org.openminimal.launcher.data

/** Foreground transitions from Android; the calculator is kept independent of Android for testing. */
data class FocusUsageEvent(val packageName: String, val timestamp: Long, val foreground: Boolean, val instance: String = "", val clearAll: Boolean = false)

data class FocusUsageSnapshot(val dayStart: Long, val sampledAt: Long, val packages: Map<String, Long>) {
    val totalMillis: Long get() = packages.values.sum()
    val topApps: List<Pair<String, Long>> get() = packages.toList().sortedByDescending { it.second }.take(5)
}

object FocusUsage {
    /** Clip sessions at local midnight and merge overlapping activities of the same package. */
    fun calculate(events: List<FocusUsageEvent>, start: Long, now: Long): FocusUsageSnapshot {
        val active = mutableMapOf<String, MutableSet<String>>()
        val opened = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        fun close(pkg: String, time: Long) {
            val began = opened.remove(pkg) ?: return
            val duration = (minOf(time, now) - maxOf(began, start)).coerceAtLeast(0)
            if (duration > 0) totals[pkg] = (totals[pkg] ?: 0) + duration
        }
        events.sortedBy { it.timestamp }.forEach { event ->
            if (event.timestamp > now) return@forEach
            if (event.clearAll) {
                opened.keys.toList().forEach { close(it, event.timestamp) }
                active.clear()
            } else if (event.foreground) {
                val instances = active.getOrPut(event.packageName) { mutableSetOf() }
                if (instances.isEmpty()) opened[event.packageName] = event.timestamp
                instances += event.instance
            } else {
                val instances = active[event.packageName]
                instances?.remove(event.instance)
                if (instances.isNullOrEmpty()) close(event.packageName, event.timestamp)
            }
        }
        opened.keys.toList().forEach { close(it, now) }
        return FocusUsageSnapshot(start, now, totals)
    }
}
