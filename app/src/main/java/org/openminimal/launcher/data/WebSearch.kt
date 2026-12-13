package org.openminimal.launcher.data

import java.net.URLEncoder

/**
 * Where a search the launcher cannot answer locally is handed off to. [SYSTEM] keeps the platform's
 * web search intent (the pre-existing behaviour); the others open the engine's results page in the
 * user's browser. The launcher itself never makes the request.
 */
enum class WebSearchEngine(val template: String?) {
    SYSTEM(null),
    GOOGLE("https://www.google.com/search?q=%s"),
    DUCKDUCKGO("https://duckduckgo.com/?q=%s"),
    BING("https://www.bing.com/search?q=%s"),
    STARTPAGE("https://www.startpage.com/sp/search?query=%s"),
    BRAVE("https://search.brave.com/search?q=%s"),

    /** The user's own URL; must contain `%s`, see [WebSearch.isValidCustomTemplate]. */
    CUSTOM(null),
}

/** What a hand-off should do for a query: ask the system, or open a URL. */
sealed interface WebSearchTarget {
    data object System : WebSearchTarget
    data class Url(val url: String) : WebSearchTarget
}

/** Pure rules for building the search hand-off, kept free of Android types so they unit-test. */
object WebSearch {
    private const val PLACEHOLDER = "%s"

    /** A custom template needs an http(s) scheme, a host, and at least one `%s` to put the query in. */
    fun isValidCustomTemplate(template: String): Boolean {
        val trimmed = template.trim()
        if (PLACEHOLDER !in trimmed) return false
        val afterScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
            else -> return false
        }
        val host = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' }
        return host.isNotEmpty() && host != PLACEHOLDER
    }

    /** Percent-encodes [query] so it is safe in a path or a query string (spaces as `%20`, not `+`). */
    fun encodeQuery(query: String): String = URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    /** Replaces every `%s` in [template] with the encoded [query]. */
    fun fillTemplate(template: String, query: String): String = template.replace(PLACEHOLDER, encodeQuery(query))

    /**
     * The hand-off for [query]. An unusable choice (a custom engine with a missing or invalid URL)
     * falls back to [WebSearchTarget.System] so a search never silently does nothing.
     */
    fun target(search: SearchSettings, query: String): WebSearchTarget {
        val text = query.trim()
        if (text.isEmpty()) return WebSearchTarget.System
        val template = when (search.webSearchEngine) {
            WebSearchEngine.SYSTEM -> null
            WebSearchEngine.CUSTOM -> search.webSearchCustomUrl.trim().takeIf(::isValidCustomTemplate)
            else -> search.webSearchEngine.template
        }
        return if (template == null) WebSearchTarget.System else WebSearchTarget.Url(fillTemplate(template, text))
    }
}
