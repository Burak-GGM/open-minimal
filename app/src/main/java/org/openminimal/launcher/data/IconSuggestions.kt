package org.openminimal.launcher.data

import java.util.Locale

/**
 * Ranks an icon pack's drawables by how well their names match an app, for the "Suggested" row of the per-app
 * icon picker, so the right icon is on top instead of somewhere in thousands of drawables. Pure name matching on
 * the app's label and package; a pack's own mapping for the app ([mapped]) always comes first.
 */
object IconSuggestions {
    const val DEFAULT_LIMIT = 12
    private const val MIN_SCORE = 12

    /** Words that name a vendor or a kind of app rather than the app; they only count when nothing else is left. */
    private val GENERIC = setOf(
        "app", "apps", "android", "google", "com", "org", "net", "io", "the", "and", "for", "mobile",
        "free", "pro", "lite", "beta", "official", "client", "ic", "icon", "launcher",
    )

    fun rank(
        label: String,
        packageName: String,
        drawables: List<String>,
        mapped: List<String> = emptyList(),
        limit: Int = DEFAULT_LIMIT,
        locale: Locale = Locale.ROOT,
    ): List<String> {
        val labelTokens = meaningful(tokens(label, locale))
        val packageTokens = meaningful(tokens(packageName, locale))
        val lastSegment = packageName.substringAfterLast('.').lowercase(locale).filter(Char::isLetterOrDigit)
        val compactLabel = label.lowercase(locale).filter(Char::isLetterOrDigit)
        val wanted = (labelTokens + packageTokens.takeLast(2)).distinct()
        val scored = drawables.asSequence()
            .filter { it !in mapped }
            .map { it to score(it, labelTokens, wanted, compactLabel, lastSegment, locale) }
            .filter { it.second >= MIN_SCORE }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.length }.thenBy { it.first })
            .map { it.first }
        return (mapped.asSequence() + scored).distinct().take(limit.coerceAtLeast(0)).toList()
    }

    private fun score(
        drawable: String,
        labelTokens: List<String>,
        wanted: List<String>,
        compactLabel: String,
        lastSegment: String,
        locale: Locale,
    ): Int {
        val compact = drawable.lowercase(locale).filter(Char::isLetterOrDigit)
        if (compact.isEmpty()) return 0
        if (compactLabel.length >= 2 && compact == compactLabel) return 100
        if (lastSegment.length >= 3 && compact == lastSegment) return 95
        val drawableTokens = tokens(drawable, locale).toSet()
        var total = 0
        for (token in wanted) {
            total += when {
                token in drawableTokens -> 30
                token.length >= 3 && compact.contains(token) -> 12
                else -> 0
            }
        }
        if (labelTokens.size > 1 && labelTokens.all { it in drawableTokens }) total += 20
        if (compactLabel.length >= 4 && compact.contains(compactLabel)) total += 25
        else if (compact.length >= 5 && compactLabel.contains(compact)) total += 15
        return total
    }

    /** Lower-case letter/digit runs; a run of one character is dropped. */
    internal fun tokens(text: String, locale: Locale = Locale.ROOT): List<String> =
        text.lowercase(locale).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }

    private fun meaningful(tokens: List<String>): List<String> =
        tokens.filter { it !in GENERIC }.ifEmpty { tokens }
}
