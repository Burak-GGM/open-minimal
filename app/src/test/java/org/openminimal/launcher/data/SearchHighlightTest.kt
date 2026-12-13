package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightTest {
    private fun ranges(label: String, query: String) = SearchHighlight.ranges(label, query)

    /** The label with matched runs wrapped in brackets, easy to read in assertions. */
    private fun marked(label: String, query: String): String {
        val sb = StringBuilder()
        val rs = ranges(label, query)
        var i = 0
        while (i < label.length) {
            val r = rs.firstOrNull { i in it }
            if (r != null) {
                sb.append('[').append(label, r.first, r.last + 1).append(']')
                i = r.last + 1
            } else {
                sb.append(label[i])
                i++
            }
        }
        return sb.toString()
    }

    @Test
    fun blankQueryAndLabelHighlightNothing() {
        assertTrue(ranges("Chrome", "  ").isEmpty())
        assertTrue(ranges("", "ch").isEmpty())
    }

    @Test
    fun prefixIsHighlighted() {
        assertEquals("[Ch]rome", marked("Chrome", "ch"))
        assertEquals("[Chrome]", marked("Chrome", "CHROME"))
    }

    @Test
    fun wordPrefixIsHighlighted() {
        assertEquals("Google [Ma]ps", marked("Google Maps", "ma"))
    }

    @Test
    fun camelCasePrefixIsHighlighted() {
        assertEquals("You[Tu]be", marked("YouTube", "tu"))
    }

    @Test
    fun queryMayRunAcrossSeparatorsFromTheStart() {
        assertEquals("[Google M]aps", marked("Google Maps", "google m"))
        assertEquals("[Google M]aps", marked("Google Maps", "googlem"))
    }

    @Test
    fun initialsHighlightEachInitial() {
        assertEquals("[Y]ou[T]ube", marked("YouTube", "yt"))
        assertEquals("[G]oogle [M]aps", marked("Google Maps", "gm"))
        assertEquals("[Y]ou[T]ube [M]usic", marked("YouTube Music", "ytm"))
    }

    @Test
    fun substringIsHighlighted() {
        assertEquals("Cal[cula]tor", marked("Calculator", "cula"))
    }

    @Test
    fun typoAndOriginalLabelTiersHighlightNothing() {
        assertTrue(ranges("Chrome", "chorme").isEmpty())
        assertTrue(ranges("My Browser", "chrome").isEmpty())
        assertTrue(ranges("Notes", "zzz").isEmpty())
    }

    @Test
    fun turkishFoldedMatchesMapBackToOriginalLetters() {
        assertEquals("[Gün]eş", marked("Güneş", "gun"))
        assertEquals("[Işık] Rehberi", marked("Işık Rehberi", "isik"))
        assertEquals("[İş]Bankası", marked("İşBankası", "is"))
        assertEquals("[İ]ş[B]ankası", marked("İşBankası", "ib"))
        assertEquals("Işık [Reh]beri", marked("Işık Rehberi", "reh"))
        // Dotless ı in the query side folds to i, and ı in the label matches a typed i.
        assertEquals("[Kı]rmızı", marked("Kırmızı", "ki"))
    }

    @Test
    fun sharpSMapsBothFoldedLettersToOneCharacter() {
        assertEquals("[Straß]e", marked("Straße", "strass"))
        assertEquals("[Stra]ße", marked("Straße", "stra"))
    }

    @Test
    fun combiningCharactersStayInsideTheirCluster() {
        val decomposedI = "İşık" // İ written as I + combining dot above
        assertEquals("[İş]ık", marked(decomposedI, "is"))
        val accent = "Café Bar"
        assertEquals("[Café] Bar", marked(accent, "cafe"))
        assertEquals("Café [Bar]", marked(accent, "bar"))
    }

    @Test
    fun surrogatePairsNeverSplit() {
        val label = "😀 Smile"
        val rs = ranges(label, "smile")
        assertEquals(listOf(3..7), rs)
    }

    @Test
    fun rangesAreAlwaysInsideTheLabel() {
        val labels = listOf(
            "İstanbul", "ıspanak", "Işık", "Straße", "ẞ", "Café", "İ", "̇", "  padded  ", "ΟΔΟΣ",
            "한국어 앱", "😀😀", "á́́b", "-", "A-B_C.D", "ǅ", "ﬁ ligature",
        )
        val queries = listOf("i", "is", "ss", "a", "ab", "abcd", "ı", "İ", "e", "st", "한", "ob", "̇", "fi")
        for (label in labels) for (query in queries) {
            for (r in ranges(label, query)) {
                assertTrue("$label/$query -> $r", r.first >= 0 && r.last < label.length && r.first <= r.last)
            }
        }
    }

    @Test
    fun rangesAreOrderedAndDisjoint() {
        for (label in listOf("YouTube Music Player", "Google Maps Go", "A B C D")) {
            for (query in listOf("ymp", "gmg", "abc", "abcd", "tu")) {
                val rs = ranges(label, query)
                for (k in 1 until rs.size) assertTrue(rs[k].first > rs[k - 1].last + 1)
            }
        }
    }
}
