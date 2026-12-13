package org.openminimal.launcher.data

import java.text.Normalizer
import java.util.Locale

/**
 * Which characters of an app label a search query matched, for bolding them in the results (Lawnchair
 * highlights the matched part of each label; Launcher3's `StringMatcherUtility` is the reference).
 *
 * [AppSearch] ranks on a normalized copy of the label (lowercase, diacritics and Turkish `İ`/`ı` folded,
 * `ß` -> `ss`), so the indices of a match in it do not line up with the label that is drawn. This keeps a
 * map from every normalized character back to the label character that produced it, and returns ranges in
 * the **original** label, always within `0 until label.length`.
 */
object SearchHighlight {
    /**
     * The ranges of [label] that [query] matched, ascending and non-overlapping, or empty when there is
     * nothing to bold. Mirrors the label tiers of [AppSearch] (exact, prefix, word/CamelCase prefix,
     * initials, substring); the original-label, package-name and typo tiers highlight nothing, because the
     * matched text is not what is on screen (or, for a typo, is not a contiguous run).
     */
    fun ranges(label: String, query: String): List<IntRange> {
        val q = AppSearch.normalize(query)
        if (q.isEmpty() || label.isEmpty()) return emptyList()
        val n = foldLabel(label) ?: return emptyList()
        val text = n.text
        if (text.isEmpty()) return emptyList()
        val tokens = tokenize(label, n)

        val matched = when {
            text == q -> listOf(0 until text.length)
            text.startsWith(q) -> listOf(0 until q.length)
            else -> compactPrefix(text, q) ?: tokenPrefix(text, q, tokens) ?: initials(text, q, tokens)
                ?: substring(text, q)
        } ?: return emptyList()
        return toLabelRanges(label, n, matched)
    }

    /** Normalized label plus, for each of its characters, the span of label characters it came from. */
    internal class Folded(val text: String, val origStart: IntArray, val origEnd: IntArray)

    /**
     * Folds [label] the way [AppSearch.normalize] does, one code point at a time so each result character
     * keeps its source index. Null when the per-code-point fold disagrees with the whole-string one (for
     * example Greek final sigma, which lowercases by context): no highlight beats a wrong one.
     */
    internal fun foldLabel(label: String): Folded? {
        val out = StringBuilder(label.length)
        val starts = IntArray(label.length * 4 + 4)
        val ends = IntArray(starts.size)
        var count = 0
        var i = 0
        while (i < label.length) {
            val cp = label.codePointAt(i)
            val width = Character.charCount(cp)
            // Combining marks that follow a base letter belong to its cluster: bold them with it.
            var end = i + width
            val piece = foldCodePoint(cp)
            if (piece.isNotEmpty()) {
                while (end < label.length && isMark(label.codePointAt(end))) end += Character.charCount(label.codePointAt(end))
            }
            for (ch in piece) {
                if (count == starts.size) return null
                out.append(ch)
                starts[count] = i
                ends[count] = end
                count++
            }
            i += width
        }
        // AppSearch.normalize trims, so drop the same leading and trailing whitespace here.
        var from = 0
        var to = count
        while (from < to && out[from].isWhitespace()) from++
        while (to > from && out[to - 1].isWhitespace()) to--
        val text = out.substring(from, to)
        if (text != AppSearch.normalize(label)) return null
        return Folded(text, starts.copyOfRange(from, to), ends.copyOfRange(from, to))
    }

    private fun foldCodePoint(cp: Int): String {
        if (cp < 128) return (if (cp in 'A'.code..'Z'.code) cp + 32 else cp).toChar().toString()
        val raw = when (cp) {
            'ı'.code, 'İ'.code -> "i"
            'ß'.code, 'ẞ'.code -> "ss"
            else -> String(Character.toChars(cp))
        }
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val stripped = StringBuilder(decomposed.length)
        var k = 0
        while (k < decomposed.length) {
            val c = decomposed.codePointAt(k)
            if (!isMark(c)) stripped.appendCodePoint(c)
            k += Character.charCount(c)
        }
        return stripped.toString().lowercase(Locale.ROOT)
    }

    private fun isMark(cp: Int): Boolean {
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    /**
     * Word segments of the normalized label as `[start, end)` pairs: split on separators, then at CamelCase
     * boundaries (read from the label's own letter case), like [AppSearch.extractCamelWords] but positional.
     */
    private fun tokenize(label: String, n: Folded): List<IntArray> {
        val text = n.text
        val out = ArrayList<IntArray>(4)
        var i = 0
        while (i < text.length) {
            while (i < text.length && AppSearch.isWordSeparator(text[i])) i++
            if (i >= text.length) break
            var segEnd = i
            while (segEnd < text.length && !AppSearch.isWordSeparator(text[segEnd])) segEnd++
            var tokenStart = i
            for (pos in (i + 1) until segEnd) {
                // One source letter can fold to several characters (ß -> ss); never split inside it.
                if (n.origStart[pos] == n.origStart[pos - 1]) continue
                val prev = label[n.origStart[pos - 1]]
                val curr = label[n.origStart[pos]]
                var nextPos = pos + 1
                while (nextPos < segEnd && n.origStart[nextPos] == n.origStart[pos]) nextPos++
                val next = if (nextPos < segEnd) label[n.origStart[nextPos]] else null
                val boundary =
                    (prev.isLowerCase() && curr.isUpperCase()) ||
                        (prev.isDigit() && curr.isUpperCase()) ||
                        (prev.isUpperCase() && curr.isUpperCase() && next != null && next.isLowerCase())
                if (boundary) {
                    out += intArrayOf(tokenStart, pos)
                    tokenStart = pos
                }
            }
            out += intArrayOf(tokenStart, segEnd)
            i = segEnd + 1
        }
        return out
    }

    /** Tier 1 second half: the query typed without separators ("googlem") is a prefix of the label's letters. */
    private fun compactPrefix(text: String, q: String): List<IntRange>? {
        val compactQuery = q.filter { it.isLetterOrDigit() }
        if (compactQuery.isEmpty()) return null
        var matchedChars = 0
        var first = -1
        for (idx in text.indices) {
            if (!text[idx].isLetterOrDigit()) continue
            if (text[idx] != compactQuery[matchedChars]) return null
            if (first < 0) first = idx
            matchedChars++
            if (matchedChars == compactQuery.length) return listOf(first..idx)
        }
        return null
    }

    /** Tier 2: the query is a prefix of one word, in either the space or the CamelCase split. */
    private fun tokenPrefix(text: String, q: String, tokens: List<IntArray>): List<IntRange>? {
        for (t in tokens) {
            if (t[1] - t[0] >= q.length && text.startsWith(q, t[0])) return listOf(t[0] until t[0] + q.length)
        }
        // A space-separated word may hold several CamelCase tokens ("YouTube"): the query can span them.
        var i = 0
        while (i < text.length) {
            while (i < text.length && AppSearch.isWordSeparator(text[i])) i++
            if (i >= text.length) break
            var end = i
            while (end < text.length && !AppSearch.isWordSeparator(text[end])) end++
            if (end - i >= q.length && text.startsWith(q, i)) return listOf(i until i + q.length)
            i = end
        }
        return null
    }

    /** Tier 3: each query letter is the first letter of a successive word ("yt" -> **Y**ou**T**ube). */
    private fun initials(text: String, q: String, tokens: List<IntArray>): List<IntRange>? {
        if (q.length < 2) return null
        fun pick(starts: List<Int>): List<IntRange>? {
            if (starts.size < 2 || q.length > starts.size) return null
            for (k in q.indices) if (text[starts[k]] != q[k]) return null
            return q.indices.map { starts[it]..starts[it] }
        }
        pick(tokens.map { it[0] })?.let { return it }
        val spaceStarts = ArrayList<Int>(4)
        var i = 0
        while (i < text.length) {
            while (i < text.length && AppSearch.isWordSeparator(text[i])) i++
            if (i >= text.length) break
            spaceStarts += i
            while (i < text.length && !AppSearch.isWordSeparator(text[i])) i++
        }
        return pick(spaceStarts)
    }

    private fun substring(text: String, q: String): List<IntRange>? {
        val at = text.indexOf(q)
        return if (at < 0) null else listOf(at until at + q.length)
    }

    /** Maps normalized-character ranges back to label ranges, merging neighbours, clamped to the label. */
    private fun toLabelRanges(label: String, n: Folded, matched: List<IntRange>): List<IntRange> {
        val out = ArrayList<IntRange>(matched.size)
        for (r in matched) {
            if (r.isEmpty()) continue
            val first = r.first.coerceIn(0, n.text.length - 1)
            val last = r.last.coerceIn(first, n.text.length - 1)
            val start = n.origStart[first].coerceIn(0, label.length - 1)
            val end = n.origEnd[last].coerceIn(start + 1, label.length) - 1
            val previous = out.lastOrNull()
            if (previous != null && start <= previous.last + 1) {
                out[out.lastIndex] = previous.first..maxOf(previous.last, end)
            } else {
                out += start..end
            }
        }
        return out
    }
}
