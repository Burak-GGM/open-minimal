package org.openminimal.launcher.data

import java.text.Normalizer
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Offline, locale-independent and diacritic-insensitive app matching.
 *
 * Call [index] once per app list and reuse [Index.filter] on each keystroke to avoid repeating
 * Unicode normalization and word splitting while typing.
 */
object AppSearch {
    /**
     * Normalizes [text] for case- and diacritic-insensitive matching, including Turkish
     * `İ`/`I`/`ı`, `ş`, `ğ`, `ç`, `ö`, `ü`, circumflexes (`â`/`î`/`û`), and `ß`/`ẞ`.
     * Independent of the device's default [Locale].
     */
    fun normalize(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        if (isPureAscii(trimmed)) return lowercaseAscii(trimmed)

        val prefolded = StringBuilder(trimmed.length)
        for (i in trimmed.indices) {
            when (val ch = trimmed[i]) {
                'ı', 'İ' -> prefolded.append('i')
                'ß', 'ẞ' -> prefolded.append("ss")
                else -> prefolded.append(ch)
            }
        }
        val decomposed = Normalizer.normalize(prefolded, Normalizer.Form.NFD)
        val stripped = StringBuilder(decomposed.length)
        for (i in decomposed.indices) {
            val ch = decomposed[i]
            val type = Character.getType(ch)
            if (type != Character.NON_SPACING_MARK.toInt() &&
                type != Character.COMBINING_SPACING_MARK.toInt() &&
                type != Character.ENCLOSING_MARK.toInt()
            ) {
                stripped.append(ch)
            }
        }
        return stripped.toString().lowercase(Locale.ROOT).trim()
    }

    /** Pre-normalized search index reusable across keystrokes for a fixed [apps] snapshot. */
    class Index internal constructor(
        private val apps: List<AppEntry>,
        private val entries: List<IndexedApp>,
    ) {
        /**
         * Returns the apps matching [query], best match tier first. Within a tier, recently and
         * frequently launched apps rank higher via [SuggestedApps.score], falling back to raw
         * launch count, last launch timestamp, and input order for deterministic ties.
         *
         * Ranks: 0 exact label, 1 label/compact prefix, 2 word/CamelCase prefix, 3 initials/acronym,
         * 4 substring, 5 original label, 6 package name, 7 typo (Damerau-Levenshtein <= 1).
         */
        fun filter(
            query: String,
            launchCounts: Map<String, Int> = emptyMap(),
            launchHistory: Map<String, LaunchStats> = emptyMap(),
            nowMillis: Long = System.currentTimeMillis(),
            zone: TimeZone = TimeZone.getDefault(),
        ): List<AppEntry> {
            val q = normalize(query)
            if (q.isEmpty()) return apps
            val compactQuery = compactAlnum(q)
            val useHistory = launchHistory.isNotEmpty()
            val slot = if (useHistory) SuggestedApps.slotOf(nowMillis, zone) else 0
            val matched = ArrayList<RankedApp>()
            for (i in entries.indices) {
                val entry = entries[i]
                val tier = rank(entry, q, compactQuery) ?: continue
                val key = entry.app.key
                val count = (launchCounts[key] ?: 0).coerceAtLeast(0)
                val stats = if (useHistory) launchHistory[key] else null
                val effectiveCount = if (count > 0) count else (stats?.slots?.sum() ?: 0).coerceAtLeast(0)
                val score = if (effectiveCount > 0) SuggestedApps.score(effectiveCount, stats, nowMillis, slot) else 0.0
                matched += RankedApp(
                    app = entry.app,
                    tier = tier,
                    score = score,
                    count = effectiveCount,
                    lastLaunchMillis = stats?.lastLaunchMillis ?: 0L,
                )
            }
            if (matched.size > 1) {
                matched.sortWith(
                    compareBy<RankedApp> { it.tier }
                        .thenByDescending { it.score }
                        .thenByDescending { it.count }
                        .thenByDescending { it.lastLaunchMillis },
                )
            }
            return List(matched.size) { matched[it].app }
        }
    }

    /** Builds a pre-normalized [Index] for [apps]. Call once per app list, ideally off the main thread. */
    fun index(apps: List<AppEntry>): Index = Index(apps, apps.map(::indexApp))

    /** Shortest query that may open its only match automatically; one character matches far too much. */
    const val SINGLE_MATCH_MIN_CHARS = 2

    /**
     * The app to open for [query] when "Open single match automatically" is on: exactly one app may match,
     * and only after [SINGLE_MATCH_MIN_CHARS] characters.
     */
    fun singleMatch(matches: List<AppEntry>, query: String): AppEntry? {
        if (normalize(query).length < SINGLE_MATCH_MIN_CHARS) return null
        return matches.singleOrNull()
    }

    /**
     * Keeps the [Index] of the last app list it was asked for. The drawer searches the same list on every
     * keystroke, so the normalization and word splitting run again only when the apps change.
     */
    class IndexCache {
        @Volatile
        private var cached: Pair<List<AppEntry>, Index>? = null

        fun get(apps: List<AppEntry>): Index {
            val previous = cached
            if (previous != null && previous.first === apps) return previous.second
            return index(apps).also { cached = apps to it }
        }
    }

    /**
     * Returns the apps matching [query], best matches first. Order within a rank follows recency
     * and frequency ([SuggestedApps.score]) from [launchCounts] / [launchHistory], then input order,
     * so pass an alphabetically sorted list for predictable ties.
     */
    fun filter(
        apps: List<AppEntry>,
        query: String,
        launchCounts: Map<String, Int> = emptyMap(),
        launchHistory: Map<String, LaunchStats> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
    ): List<AppEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return apps
        return index(apps).filter(q, launchCounts, launchHistory, nowMillis, zone)
    }

    /** Same normalized matching for local provider labels (shortcuts, settings pages). */
    fun matches(label: String, query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return true
        return matchesNormalized(label, q, compactAlnum(q))
    }

    internal fun matchesNormalized(label: String, normalizedQuery: String, compactQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        val entry = indexLabel(label)
        return rank(entry, normalizedQuery, compactQuery) != null
    }

    /**
     * True when [word] and [query] are within Damerau-Levenshtein distance 1:
     * at most one insertion, deletion, substitution, or adjacent character transposition.
     */
    internal fun editDistanceAtMostOne(word: String, query: String): Boolean {
        val lenA = word.length
        val lenB = query.length
        if (abs(lenA - lenB) > 1) return false
        val minLen = minOf(lenA, lenB)
        var i = 0
        while (i < minLen && word[i] == query[i]) i++
        if (i == minLen) return true
        return when {
            lenA == lenB -> {
                val tail = lenA - i - 1
                // Single substitution at i
                if (word.regionMatches(i + 1, query, i + 1, tail)) return true
                // Single adjacent transposition at (i, i + 1)
                i + 1 < lenA &&
                    word[i] == query[i + 1] &&
                    word[i + 1] == query[i] &&
                    word.regionMatches(i + 2, query, i + 2, lenA - i - 2)
            }
            lenA > lenB -> word.regionMatches(i + 1, query, i, lenB - i)
            else -> word.regionMatches(i, query, i + 1, lenA - i)
        }
    }

    /** Splits a raw label into normalized CamelCase + separator words before lowercasing destroys case boundaries. */
    internal fun extractCamelWords(rawLabel: String): List<String> {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return emptyList()
        // Compose decomposed diacritics so case checks see whole letters (e.g. 'İ' instead of 'I' + combining dot).
        val text = if (isPureAscii(trimmed)) trimmed else Normalizer.normalize(trimmed, Normalizer.Form.NFC)
        val out = ArrayList<String>(4)
        var i = 0
        val len = text.length
        while (i < len) {
            while (i < len && isWordSeparator(text[i])) i++
            if (i >= len) break
            var segEnd = i
            while (segEnd < len && !isWordSeparator(text[segEnd])) segEnd++
            var tokenStart = i
            for (pos in (i + 1) until segEnd) {
                val prev = text[pos - 1]
                val curr = text[pos]
                val next = if (pos + 1 < segEnd) text[pos + 1] else null
                val camelBoundary =
                    (prev.isLowerCase() && curr.isUpperCase()) ||
                        (prev.isDigit() && curr.isUpperCase()) ||
                        (prev.isUpperCase() && curr.isUpperCase() && next != null && next.isLowerCase())
                if (camelBoundary) {
                    val norm = normalize(text.substring(tokenStart, pos))
                    if (norm.isNotEmpty()) out += norm
                    tokenStart = pos
                }
            }
            val norm = normalize(text.substring(tokenStart, segEnd))
            if (norm.isNotEmpty()) out += norm
            i = segEnd + 1
        }
        return out
    }

    private fun indexApp(app: AppEntry): IndexedApp =
        indexLabel(
            label = app.label,
            app = app,
            originalLabel = if (app.originalLabel != app.label) normalize(app.originalLabel) else null,
            lowercasePackage = app.packageName.lowercase(Locale.ROOT),
        )

    private fun indexLabel(
        label: String,
        app: AppEntry = LOCAL_PLACEHOLDER,
        originalLabel: String? = null,
        lowercasePackage: String = "",
    ): IndexedApp {
        val normalized = normalize(label)
        val spaceWords = splitWords(normalized)
        val camelWords = extractCamelWords(label)
        val wordInitials = initialsOf(spaceWords)
        val camelInitials = initialsOf(camelWords)
        return IndexedApp(
            app = app,
            normalizedLabel = normalized,
            compactLabel = compactAlnum(normalized),
            spaceWords = spaceWords,
            camelWords = camelWords,
            wordInitials = wordInitials,
            camelInitials = camelInitials,
            normalizedOriginalLabel = originalLabel,
            lowercasePackage = lowercasePackage,
        )
    }

    private fun rank(entry: IndexedApp, q: String, compactQuery: String): Int? {
        val label = entry.normalizedLabel
        val primary = when {
            label == q -> 0
            label.startsWith(q) -> 1
            compactQuery.isNotEmpty() && entry.compactLabel.startsWith(compactQuery) -> 1
            entry.spaceWords.any { it.startsWith(q) } || entry.camelWords.any { it.startsWith(q) } -> 2
            q.length >= 2 && (entry.camelInitials.startsWith(q) || entry.wordInitials.startsWith(q)) -> 3
            label.contains(q) -> 4
            else -> null
        }
        if (primary != null) return primary
        val original = entry.normalizedOriginalLabel
        if (original != null && (original.startsWith(q) || original.contains(q))) return 5
        if (q.length >= 3 && entry.lowercasePackage.contains(q)) return 6
        return if (fuzzyMatches(entry, q)) 7 else null
    }

    private fun fuzzyMatches(entry: IndexedApp, query: String): Boolean {
        if (query.length !in 4..64) return false
        for (i in entry.spaceWords.indices) {
            if (editDistanceAtMostOne(entry.spaceWords[i], query)) return true
        }
        for (i in entry.camelWords.indices) {
            if (editDistanceAtMostOne(entry.camelWords[i], query)) return true
        }
        return false
    }

    private fun splitWords(normalized: String): List<String> {
        if (normalized.isEmpty()) return emptyList()
        val out = ArrayList<String>(4)
        var start = 0
        for (i in normalized.indices) {
            if (isWordSeparator(normalized[i])) {
                if (i > start) out += normalized.substring(start, i)
                start = i + 1
            }
        }
        if (start < normalized.length) out += normalized.substring(start)
        return out
    }

    private fun initialsOf(words: List<String>): String {
        if (words.size < 2) return ""
        val sb = StringBuilder(words.size)
        for (i in words.indices) {
            sb.append(words[i][0])
        }
        return sb.toString()
    }

    internal fun isWordSeparator(ch: Char): Boolean =
        ch == ' ' || ch == '-' || ch == '_' || ch == '.' || ch.isWhitespace()

    private fun isPureAscii(text: String): Boolean {
        for (i in text.indices) {
            if (text[i].code >= 128) return false
        }
        return true
    }

    private fun lowercaseAscii(text: String): String {
        var needsChange = false
        for (i in text.indices) {
            val c = text[i]
            if (c in 'A'..'Z') {
                needsChange = true
                break
            }
        }
        if (!needsChange) return text
        val chars = CharArray(text.length)
        for (i in text.indices) {
            val c = text[i]
            chars[i] = if (c in 'A'..'Z') (c.code + 32).toChar() else c
        }
        return String(chars)
    }

    private fun compactAlnum(text: String): String {
        var allAlnum = true
        for (i in text.indices) {
            if (!text[i].isLetterOrDigit()) {
                allAlnum = false
                break
            }
        }
        if (allAlnum) return text
        val sb = StringBuilder(text.length)
        for (i in text.indices) {
            val c = text[i]
            if (c.isLetterOrDigit()) sb.append(c)
        }
        return sb.toString()
    }

    internal class IndexedApp(
        val app: AppEntry,
        val normalizedLabel: String,
        val compactLabel: String,
        val spaceWords: List<String>,
        val camelWords: List<String>,
        val wordInitials: String,
        val camelInitials: String,
        val normalizedOriginalLabel: String?,
        val lowercasePackage: String,
    )

    private class RankedApp(
        val app: AppEntry,
        val tier: Int,
        val score: Double,
        val count: Int,
        val lastLaunchMillis: Long,
    )

    private val LOCAL_PLACEHOLDER = AppEntry("local/.Result", "", "")
}
