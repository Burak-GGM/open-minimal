package org.openminimal.launcher.data

import java.text.Collator
import java.util.Locale

/** Local-only launch counting and app drawer sorting. */
object DrawerApps {
    private const val RECORD_SEPARATOR = "\n"
    private const val FIELD_SEPARATOR = "\t"

    /**
     * Sorts [apps] according to [sort]. Ties in [DrawerSort.MOST_USED] fall back to locale-aware
     * alphabetical collation so unused or equally used apps remain predictably ordered.
     */
    fun sort(
        apps: List<AppEntry>,
        sort: DrawerSort,
        launchCounts: Map<String, Int> = emptyMap(),
        locale: Locale = Locale.getDefault(),
    ): List<AppEntry> {
        if (apps.size <= 1) return apps
        val collator = Collator.getInstance(locale)
        return when (sort) {
            DrawerSort.ALPHABETICAL -> apps.sortedWith { a, b ->
                val cmp = collator.compare(a.label, b.label)
                if (cmp != 0) cmp else a.key.compareTo(b.key)
            }
            DrawerSort.MOST_USED -> apps.sortedWith { a, b ->
                val countA = (launchCounts[a.key] ?: 0).coerceAtLeast(0)
                val countB = (launchCounts[b.key] ?: 0).coerceAtLeast(0)
                val countCmp = countB.compareTo(countA)
                if (countCmp != 0) {
                    countCmp
                } else {
                    val labelCmp = collator.compare(a.label, b.label)
                    if (labelCmp != 0) labelCmp else a.key.compareTo(b.key)
                }
            }
        }
    }

    /** Increments the local launch counter for [key] by one, clamping against integer overflow. */
    fun increment(counts: Map<String, Int>, key: String): Map<String, Int> {
        if (key.isBlank()) return counts
        val current = (counts[key] ?: 0).coerceAtLeast(0)
        val next = if (current == Int.MAX_VALUE) Int.MAX_VALUE else current + 1
        return counts + (key to next)
    }

    internal fun encodeLaunchCounts(counts: Map<String, Int>): String =
        counts.entries
            .filter { it.key.isNotBlank() && it.value > 0 }
            .sortedBy { it.key }
            .joinToString(RECORD_SEPARATOR) { "${it.key}$FIELD_SEPARATOR${it.value}" }

    internal fun decodeLaunchCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, Int>()
        for (line in raw.split(RECORD_SEPARATOR)) {
            val sep = line.lastIndexOf(FIELD_SEPARATOR)
            if (sep <= 0) continue
            val key = line.substring(0, sep)
            val count = line.substring(sep + 1).toIntOrNull() ?: continue
            if (key.isNotBlank() && count > 0) map[key] = count
        }
        return map
    }
}
