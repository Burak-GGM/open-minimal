package org.openminimal.launcher.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LetterIndex
import org.openminimal.launcher.ui.drawer.AppSections
import org.openminimal.launcher.ui.drawer.GridLetters
import org.openminimal.launcher.ui.drawer.SectionItem

class AppSectionsTest {
    private fun app(label: String) = AppEntry("p.$label/.M", "p.$label", label)

    @Test
    fun groupsAppsUnderLetterHeadersAndRecordsPositions() {
        val sections = AppSections.build(
            listOf(app("Apple"), app("Avocado"), app("Banana"), app("42")),
            LetterIndex(Locale.ENGLISH),
        )
        assertEquals(listOf("A", "B", "#"), sections.letters)
        assertEquals(0, sections.letterPositions["A"])
        assertEquals(3, sections.letterPositions["B"])
        assertEquals(5, sections.letterPositions["#"])
        assertTrue(sections.items[sections.letterPositions.getValue("B")] is SectionItem.Header)
    }

    @Test
    fun emptyListHasNoSections() {
        val sections = AppSections.build(emptyList(), LetterIndex(Locale.ENGLISH))
        assertTrue(sections.items.isEmpty() && sections.letters.isEmpty())
    }

    @Test
    fun gridLettersPointAtTheFirstAppOfEachLetter() {
        val letters = GridLetters.build(
            listOf(app("Apple"), app("Avocado"), app("Banana"), app("Cherry"), app("42")),
            LetterIndex(Locale.ENGLISH),
        )
        assertEquals(listOf("A", "B", "C", "#"), letters.letters)
        assertEquals(0, letters.positionOf("A"))
        assertEquals(2, letters.positionOf("B"))
        assertEquals(3, letters.positionOf("C"))
        assertEquals(4, letters.positionOf("#"))
    }

    @Test
    fun letterAtFindsTheSectionOfAnyRow() {
        val sections = AppSections.build(
            listOf(app("Apple"), app("Avocado"), app("Banana"), app("42")),
            LetterIndex(Locale.ENGLISH),
        )
        // A(0) Apple(1) Avocado(2) B(3) Banana(4) #(5) 42(6)
        assertEquals(listOf("A", "A", "A", "B", "B", "#", "#"), (0..6).map { sections.letterAt(it) })
        assertNull(sections.letterAt(-1))
        assertNull("rows past the sections (profiles, hidden apps) have no letter", sections.letterAt(7))
        assertNull(AppSections.empty().letterAt(0))
    }

    @Test
    fun letterAtFollowsTurkishSections() {
        val turkish = LetterIndex(Locale.forLanguageTag("tr-TR"))
        val apps = listOf("Çay", "Dergi", "Gazete", "Ğ Oyunu", "İnternet", "Ölçer", "Şarkı", "Ütü")
            .map(::app)
            .sortedWith(compareBy(java.text.Collator.getInstance(Locale.forLanguageTag("tr-TR"))) { it.label })
        val sections = AppSections.build(apps, turkish)
        for (letter in sections.letters) {
            val start = sections.positionOf(letter)!!
            assertEquals(letter, sections.letterAt(start))
            assertEquals(letter, sections.letterAt(start + 1))
        }
        assertTrue(sections.letters.containsAll(listOf("Ç", "İ", "Ö", "Ş", "Ü")))
    }
}
