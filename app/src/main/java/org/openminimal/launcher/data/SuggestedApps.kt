package org.openminimal.launcher.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ln
import kotlin.math.pow

/**
 * When and in which part of the day an app was launched, kept on device next to the plain launch
 * counts. [slots] counts launches per [SuggestedApps.SLOT_HOURS]-hour block of the local day.
 */
data class LaunchStats(val lastLaunchMillis: Long, val slots: List<Int>) {
    init {
        require(slots.size == SuggestedApps.SLOTS) { "expected ${SuggestedApps.SLOTS} slots" }
    }
}

/**
 * The "Suggested apps" row of the drawer. Everything here is pure and computed on device from the
 * local launch counts, so it is unit-testable and never talks to a network or a system API.
 *
 * Score = how much the app is used (log-damped, so one favourite does not drown everything)
 *       + how recently it was used (halves every [RECENCY_HALF_LIFE_DAYS] days)
 *       + how often it is used around this time of day (the current block counts fully, the two
 *         neighbouring blocks half), like Pixel's time-of-day suggestions.
 */
object SuggestedApps {
    const val SLOT_HOURS = 4
    const val SLOTS = 24 / SLOT_HOURS
    const val RECENCY_HALF_LIFE_DAYS = 7.0
    private const val RECENCY_WEIGHT = 2.0
    private const val TIME_WEIGHT = 1.5
    private const val MAX_SLOT_COUNT = 10_000
    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val RECORD_SEPARATOR = "\n"
    private const val FIELD_SEPARATOR = "\t"

    fun slotOf(nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Int {
        val hour = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        return hour / SLOT_HOURS
    }

    /** [history] after one more launch of [key] at [nowMillis]. */
    fun record(history: Map<String, LaunchStats>, key: String, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Map<String, LaunchStats> {
        if (key.isBlank()) return history
        val slot = slotOf(nowMillis, zone)
        val previous = history[key]?.slots ?: List(SLOTS) { 0 }
        val slots = previous.mapIndexed { i, n -> if (i == slot) (n + 1).coerceAtMost(MAX_SLOT_COUNT) else n }
        return history + (key to LaunchStats(nowMillis, slots))
    }

    fun score(count: Int, stats: LaunchStats?, nowMillis: Long, slot: Int): Double {
        val used = count.coerceAtLeast(0)
        if (used == 0) return 0.0
        var score = ln(1.0 + used)
        if (stats != null) {
            val ageDays = ((nowMillis - stats.lastLaunchMillis).coerceAtLeast(0)) / MILLIS_PER_DAY
            score += RECENCY_WEIGHT * 0.5.pow(ageDays / RECENCY_HALF_LIFE_DAYS)
            val near = stats.slots[slot] + (stats.slots[(slot + 1) % SLOTS] + stats.slots[(slot + SLOTS - 1) % SLOTS]) / 2.0
            score += TIME_WEIGHT * ln(1.0 + near)
        }
        return score
    }

    /**
     * The best [limit] of [candidates], most suggested first. Apps never launched are not
     * suggested, and ties fall back to launch count, label and key so the order is deterministic.
     * Callers pass only apps they may show: hidden, Focus-hidden and locked Private Space apps
     * are already left out of [candidates].
     */
    fun rank(
        candidates: List<AppEntry>,
        counts: Map<String, Int>,
        history: Map<String, LaunchStats>,
        nowMillis: Long,
        limit: Int,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<AppEntry> {
        if (limit <= 0) return emptyList()
        val slot = slotOf(nowMillis, zone)
        return candidates
            .filter { (counts[it.key] ?: 0) > 0 }
            .map { it to score(counts[it.key] ?: 0, history[it.key], nowMillis, slot) }
            .sortedWith(
                compareByDescending<Pair<AppEntry, Double>> { it.second }
                    .thenByDescending { counts[it.first.key] ?: 0 }
                    .thenBy { it.first.label.lowercase() }
                    .thenBy { it.first.key },
            )
            .take(limit)
            .map { it.first }
    }

    /**
     * Whether the drawer may replace its ranking now. It ranks while closed (warm-up, after a launch, on each
     * return home), so the row is already final when the drawer opens; once a row is [showing] in a drawer
     * that is [drawerSeen] (open or sliding) it stays put. A drawer opened before anything was ranked still ranks.
     */
    fun mayRerank(drawerSeen: Boolean, showing: Boolean): Boolean = !drawerSeen || !showing

    /**
     * Suggestions to show now, from a ranking frozen while the drawer was closed. Following
     * [frozenKeys] keeps the row from reshuffling while the drawer is open; apps that have
     * vanished since (hidden, uninstalled) just drop out and the next ones move up.
     */
    fun resolve(frozenKeys: List<String>, visible: List<AppEntry>, limit: Int): List<AppEntry> {
        val byKey = visible.associateBy { it.key }
        return frozenKeys.mapNotNull { byKey[it] }.take(limit)
    }

    /** The most the drawer ever asks for: Pixel shows four or five. */
    const val MAX_SUGGESTIONS = 5

    /** How many suggestions fit in one row of the drawer grid. */
    fun limitFor(columns: Int): Int = columns.coerceIn(0, MAX_SUGGESTIONS)

    /** The Vertical list's "Suggested" section stays short so it does not push the alphabet away. */
    const val LIST_LIMIT = 3

    internal fun encode(history: Map<String, LaunchStats>): String =
        history.entries
            .filter { it.key.isNotBlank() }
            .sortedBy { it.key }
            .joinToString(RECORD_SEPARATOR) {
                "${it.key}$FIELD_SEPARATOR${it.value.lastLaunchMillis}$FIELD_SEPARATOR${it.value.slots.joinToString(",")}"
            }

    internal fun decode(raw: String?): Map<String, LaunchStats> {
        if (raw.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, LaunchStats>()
        for (line in raw.split(RECORD_SEPARATOR)) {
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size != 3 || parts[0].isBlank()) continue
            val last = parts[1].toLongOrNull() ?: continue
            val slots = parts[2].split(",").mapNotNull { it.toIntOrNull() }
            if (slots.size != SLOTS) continue
            map[parts[0]] = LaunchStats(last, slots.map { it.coerceIn(0, MAX_SLOT_COUNT) })
        }
        return map
    }
}
