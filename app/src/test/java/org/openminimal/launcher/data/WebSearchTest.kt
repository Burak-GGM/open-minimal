package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchTest {
    private fun search(engine: WebSearchEngine, custom: String = "") =
        SearchSettings(webSearchEngine = engine, webSearchCustomUrl = custom)

    @Test fun systemIsTheDefaultAndKeepsTheSystemIntent() {
        assertEquals(WebSearchEngine.SYSTEM, SearchSettings().webSearchEngine)
        assertEquals(WebSearchTarget.System, WebSearch.target(SearchSettings(), "pixel 9"))
    }

    @Test fun everyBuiltInEngineBuildsItsResultsUrl() {
        val expected = mapOf(
            WebSearchEngine.GOOGLE to "https://www.google.com/search?q=hello%20world",
            WebSearchEngine.DUCKDUCKGO to "https://duckduckgo.com/?q=hello%20world",
            WebSearchEngine.BING to "https://www.bing.com/search?q=hello%20world",
            WebSearchEngine.STARTPAGE to "https://www.startpage.com/sp/search?query=hello%20world",
            WebSearchEngine.BRAVE to "https://search.brave.com/search?q=hello%20world",
        )
        for ((engine, url) in expected) {
            assertEquals(engine.name, WebSearchTarget.Url(url), WebSearch.target(search(engine), "hello world"))
        }
    }

    @Test fun queryIsPercentEncodedSoItCannotBreakOutOfTheUrl() {
        val target = WebSearch.target(search(WebSearchEngine.GOOGLE), "a&b=c #1 ü")
        assertEquals(WebSearchTarget.Url("https://www.google.com/search?q=a%26b%3Dc%20%231%20%C3%BC"), target)
        assertEquals("100%25", WebSearch.encodeQuery("100%"))
    }

    @Test fun queryIsTrimmedAndBlankQueriesFallBackToTheSystem() {
        assertEquals(
            WebSearchTarget.Url("https://duckduckgo.com/?q=maps"),
            WebSearch.target(search(WebSearchEngine.DUCKDUCKGO), "  maps  "),
        )
        assertEquals(WebSearchTarget.System, WebSearch.target(search(WebSearchEngine.DUCKDUCKGO), "   "))
    }

    @Test fun customTemplateFillsEveryPlaceholder() {
        val custom = search(WebSearchEngine.CUSTOM, "https://example.org/find/%s?ref=%s")
        assertEquals(WebSearchTarget.Url("https://example.org/find/a%20b?ref=a%20b"), WebSearch.target(custom, "a b"))
    }

    @Test fun invalidCustomTemplateFallsBackToTheSystem() {
        for (bad in listOf("", "   ", "https://example.org/search", "example.org/?q=%s", "ftp://example.org/?q=%s",
            "javascript:alert(%s)", "https://%s", "https:///?q=%s")) {
            assertFalse(bad, WebSearch.isValidCustomTemplate(bad))
            assertEquals(bad, WebSearchTarget.System, WebSearch.target(search(WebSearchEngine.CUSTOM, bad), "x"))
        }
        assertTrue(WebSearch.isValidCustomTemplate("http://localhost:8080/?q=%s"))
        assertTrue(WebSearch.isValidCustomTemplate("  HTTPS://Example.org/?q=%s "))
    }

    @Test fun engineAndCustomUrlSurviveRestartAndBackup() {
        val settings = LauncherSettings(
            search = SearchSettings(webSearchEngine = WebSearchEngine.CUSTOM, webSearchCustomUrl = "https://example.org/?q=%s"),
        )
        val decoded = BackupCodec.decodeBackup(BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings)))
            as BackupImportResult.Success
        assertEquals(settings.search, decoded.settings.search)
    }

    @Test fun backupsWithoutAnEngineKeepTheSystemDefault() {
        val old = BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings()))
            .replace("\"webSearchEngine\"", "\"unknownKey\"")
        val decoded = BackupCodec.decodeBackup(old) as BackupImportResult.Success
        assertEquals(WebSearchEngine.SYSTEM, decoded.settings.search.webSearchEngine)
    }

    @Test fun offlineModeStillBlocksTheHandoffWhateverTheEngine() {
        val settings = LauncherSettings(offlineMode = true, search = search(WebSearchEngine.GOOGLE))
        assertFalse(settings.webSearchAllowed)
    }
}
