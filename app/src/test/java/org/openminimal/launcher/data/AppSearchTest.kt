package org.openminimal.launcher.data

import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private fun app(label: String, pkg: String = "com.example.${label.filter(Char::isLetter).lowercase(Locale.ROOT)}") =
        AppEntry(key = "$pkg/.Main", packageName = pkg, label = label)

    private val apps = listOf(
        app("Calculator"), app("Camera"), app("Google Maps", "com.google.maps"),
        app("Maps Go", "com.example.mapsgo"), app("Notes"), app("Güneş"), app("Işık Rehberi"),
    )

    private fun labels(query: String) = AppSearch.filter(apps, query).map { it.label }

    @Test
    fun blankQueryReturnsEverythingInOrder() {
        assertEquals(apps, AppSearch.filter(apps, "  "))
    }

    @Test
    fun matchingIsCaseInsensitive() {
        assertEquals(listOf("Camera", "Calculator").sorted(), labels("CA").sorted())
    }

    @Test
    fun prefixMatchesRankBeforeWordAndSubstringMatches() {
        // "Maps Go" starts with the query, "Google Maps" only has it as a later word.
        assertEquals(listOf("Maps Go", "Google Maps"), labels("maps"))
    }

    @Test
    fun initialsMatch() {
        assertEquals(listOf("Google Maps"), labels("gm"))
    }

    @Test
    fun camelCaseAndWordInitialAcronymsMatch() {
        val catalog = listOf(
            app("YouTube"),
            app("YouTube Music"),
            app("WhatsApp"),
            app("Google Maps", "com.google.maps"),
            app("GitHub"),
            app("PDFReader"),
            app("İşBankası"),
            app("Notes"),
        )
        assertEquals(listOf("YouTube", "YouTube Music"), AppSearch.filter(catalog, "yt").map { it.label })
        assertEquals(listOf("YouTube Music"), AppSearch.filter(catalog, "ytm").map { it.label })
        assertEquals(listOf("YouTube Music"), AppSearch.filter(catalog, "ym").map { it.label })
        assertEquals(listOf("WhatsApp"), AppSearch.filter(catalog, "wa").map { it.label })
        assertEquals(listOf("Google Maps"), AppSearch.filter(catalog, "gm").map { it.label })
        assertEquals(listOf("GitHub"), AppSearch.filter(catalog, "gh").map { it.label })
        assertEquals(listOf("PDFReader"), AppSearch.filter(catalog, "pr").map { it.label })
        assertEquals(listOf("İşBankası"), AppSearch.filter(catalog, "ib").map { it.label })
        assertEquals(listOf("YouTube", "YouTube Music"), AppSearch.filter(catalog, "tube").map { it.label })
    }

    @Test
    fun camelCaseWordPrefixRanksAbovePlainSubstring() {
        val camel = app("YouTube")
        val sub = app("Stubborn")
        // "tub" is a CamelCase word prefix in YouTube (tier 2), only a middle substring in Stubborn (tier 4).
        assertEquals(listOf(camel, sub), AppSearch.filter(listOf(sub, camel), "tub"))
    }

    @Test
    fun diacriticsAreIgnoredBothWays() {
        assertEquals(listOf("Güneş"), labels("gunes"))
        assertEquals(listOf("Güneş"), labels("GÜNEŞ"))
    }

    @Test
    fun turkishDottedAndDotlessIAreEquivalent() {
        assertEquals(listOf("Işık Rehberi"), labels("isik"))
        assertEquals(listOf("Işık Rehberi"), labels("ışık"))
    }

    @Test
    fun turkishCaseFoldingAndAccentsMatchAsciiUnderTurkishLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val catalog = listOf(
                app("Kâmera"),
                app("Şms"),
                app("İstanbulKart"),
                app("Fotoğraf"),
                app("Ödeme"),
                app("Ücret"),
                app("Çeviri"),
                app("Instagram"),
            )
            assertEquals(listOf("Kâmera"), AppSearch.filter(catalog, "kamera").map { it.label })
            assertEquals(listOf("Kâmera"), AppSearch.filter(catalog, "KAMERA").map { it.label })
            assertEquals(listOf("Şms"), AppSearch.filter(catalog, "sms").map { it.label })
            assertEquals(listOf("Şms"), AppSearch.filter(catalog, "SMS").map { it.label })
            assertEquals(listOf("İstanbulKart"), AppSearch.filter(catalog, "istanbul").map { it.label })
            assertEquals(listOf("İstanbulKart"), AppSearch.filter(catalog, "ik").map { it.label })
            assertEquals(listOf("Fotoğraf"), AppSearch.filter(catalog, "fotograf").map { it.label })
            assertEquals(listOf("Ödeme"), AppSearch.filter(catalog, "odeme").map { it.label })
            assertEquals(listOf("Ücret"), AppSearch.filter(catalog, "ucret").map { it.label })
            assertEquals(listOf("Çeviri"), AppSearch.filter(catalog, "ceviri").map { it.label })
            assertEquals(listOf("Instagram"), AppSearch.filter(catalog, "INSTAGRAM").map { it.label })
            assertEquals(listOf("Instagram"), AppSearch.filter(catalog, "ınstagram").map { it.label })
            assertEquals("strasse", AppSearch.normalize("STRAẞE"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun packageNameMatchesOnlyForLongerQueries() {
        assertTrue(labels("co").none { it == "Notes" })
        assertEquals(listOf("Google Maps"), labels("google.maps"))
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertTrue(labels("zzzz").isEmpty())
    }

    @Test fun matchQualityWinsBeforeLaunchCounts() {
        val exact = app("Maps")
        val prefix = app("Maps Go")
        val word = app("Google Maps")
        assertEquals(listOf(exact, prefix, word), AppSearch.filter(listOf(word, prefix, exact), "maps",
            mapOf(word.key to 200, prefix.key to 100)))
    }

    @Test fun launchCountsBreakTiesWithinMatchQuality() {
        val calculator = app("Calculator")
        val camera = app("Camera")
        assertEquals(listOf(camera, calculator), AppSearch.filter(listOf(calculator, camera), "ca", mapOf(camera.key to 10)))
        assertEquals(listOf(calculator, camera), AppSearch.filter(listOf(calculator, camera), "ca"))
    }

    @Test fun recentAndFrequentLaunchHistoryRanksWithinTierDeterministically() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = 1_750_000_000_000L
        val slot = SuggestedApps.slotOf(now, utc)
        fun slotsWith(at: Int, n: Int) = List(SuggestedApps.SLOTS) { if (it == at) n else 0 }

        val calculator = app("Calculator")
        val calendar = app("Calendar")
        val camera = app("Camera")
        val catalog = listOf(calculator, calendar, camera)

        val dayMs = 86_400_000L
        val counts = mapOf(
            calculator.key to 5,
            calendar.key to 2,
            camera.key to 2,
        )
        val history = mapOf(
            // Old launches in an opposite time slot
            calculator.key to LaunchStats(now - 35 * dayMs, slotsWith((slot + 3) % SuggestedApps.SLOTS, 5)),
            // Recent launch in the current time slot
            camera.key to LaunchStats(now - 60_000L, slotsWith(slot, 2)),
            // Older launch with the same count as camera
            calendar.key to LaunchStats(now - 14 * dayMs, slotsWith(slot, 2)),
        )

        val first = AppSearch.filter(catalog, "ca", counts, history, now, utc)
        val second = AppSearch.filter(catalog, "ca", counts, history, now, utc)
        assertEquals(first, second)
        assertEquals(listOf(camera, calendar, calculator), first)

        // Match tier still overrides usage history: exact/prefix beats word match even if word match is hot.
        val exact = app("Camera")
        val wordMatch = app("Open Camera")
        assertEquals(
            listOf(exact, wordMatch),
            AppSearch.filter(
                listOf(wordMatch, exact),
                "camera",
                mapOf(wordMatch.key to 50),
                mapOf(wordMatch.key to LaunchStats(now, slotsWith(slot, 50))),
                now,
                utc,
            ),
        )
    }

    @Test fun fuzzySearchAcceptsOneMissingExtraWrongOrTransposedLetter() {
        val calculator = app("Calculator")
        val chrome = app("Chrome")
        val gmail = app("Gmail")
        val whatsapp = app("WhatsApp")
        for (query in listOf("calcuator", "calcculator", "calxulator", "caluclator")) {
            assertEquals(query, listOf(calculator), AppSearch.filter(listOf(calculator), query))
        }
        assertEquals(listOf(chrome), AppSearch.filter(listOf(chrome, gmail), "chorme"))
        assertEquals(listOf(gmail), AppSearch.filter(listOf(chrome, gmail), "gmial"))
        assertEquals(listOf(whatsapp), AppSearch.filter(listOf(chrome, whatsapp), "whtasapp"))

        // Two edits or non-adjacent swaps must still be rejected.
        assertTrue(AppSearch.filter(listOf(calculator), "calxxlator").isEmpty())
        assertTrue(AppSearch.filter(listOf(chrome), "chormx").isEmpty())
        assertTrue(AppSearch.filter(listOf(chrome), "cohrme").isEmpty())
    }

    @Test fun turkishInitialsAndTransliteratedQueriesMatch() {
        val apps = listOf(app("İş Bankası"), app("Şehir Işığı"))
        assertEquals(listOf(apps[0]), AppSearch.filter(apps, "ib"))
        assertEquals(listOf(apps[1]), AppSearch.filter(apps, "sehir isigi"))
        assertEquals("isik sis guc", AppSearch.normalize("IŞIK ŞİŞ GÜÇ"))
    }

    @Test fun punctuationAndWordSeparatorsDoNotPreventLocalLabelMatches() {
        assertTrue(AppSearch.matches("Wi-Fi", "wifi"))
        assertTrue(AppSearch.matches("You Tube", "youtube"))
        assertTrue(AppSearch.matches("İş-Bankası", "isbankasi"))
        assertFalse(AppSearch.matches("Wi-Fi", "*"))
    }

    @Test fun reusableIndexMatchesDirectFilterAcrossQueries() {
        val catalog = listOf(
            app("YouTube"), app("Chrome"), app("Gmail"), app("WhatsApp"),
            app("Google Maps", "com.google.maps"), app("Kâmera"), app("Şms"),
        )
        val counts = mapOf(catalog[0].key to 4, catalog[3].key to 9)
        val now = 1_750_000_000_000L
        val utc = TimeZone.getTimeZone("UTC")
        val index = AppSearch.index(catalog)
        for (query in listOf("", "  ", "yt", "wa", "gm", "chorme", "gmial", "kamera", "sms", "google.maps")) {
            assertEquals(
                query,
                AppSearch.filter(catalog, query, counts, emptyMap(), now, utc),
                index.filter(query, counts, emptyMap(), now, utc),
            )
        }
    }

    @Test fun indexCacheReusesTheIndexUntilTheAppListChanges() {
        val cache = AppSearch.IndexCache()
        val first = cache.get(apps)
        assertSame(first, cache.get(apps))
        // An equal but different list is indexed again, e.g. after an app was installed.
        val second = cache.get(apps.toList())
        assertNotSame(first, second)
        assertEquals(listOf("Google Maps"), second.filter("gm").map { it.label })
        val copy = apps.toList()
        val indexed = cache.get(copy)
        assertNotSame(second, indexed)
        assertSame(indexed, cache.get(copy))
    }

    @Test fun singleMatchNeedsTwoCharactersAndExactlyOneApp() {
        val maps = app("Google Maps", "com.google.maps")
        val camera = app("Camera")
        val calculator = app("Calculator")
        assertEquals(maps, AppSearch.singleMatch(listOf(maps), "gm"))
        assertEquals(maps, AppSearch.singleMatch(listOf(maps), " GM "))
        // A Turkish letter counts as one character, so "iş" is long enough for "Işık" and "ı" is not.
        val light = app("Işık")
        assertEquals(light, AppSearch.singleMatch(listOf(light), "iş"))
        assertNull(AppSearch.singleMatch(listOf(light), "ı"))
        assertNull(AppSearch.singleMatch(listOf(maps), "g"))
        assertNull(AppSearch.singleMatch(listOf(maps), " "))
        assertNull(AppSearch.singleMatch(emptyList(), "gm"))
        assertNull(AppSearch.singleMatch(listOf(camera, calculator), "ca"))
    }
}
