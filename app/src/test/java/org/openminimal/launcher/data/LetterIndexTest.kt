package org.openminimal.launcher.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LetterIndexTest {
    private val english = LetterIndex(Locale.ENGLISH)
    private val turkish = LetterIndex(Locale.forLanguageTag("tr-TR"))

    @Test
    fun englishFoldsAccentsIntoBaseLetter() {
        assertEquals("E", english.bucket("Étoile"))
        assertEquals("A", english.bucket("apple"))
    }

    @Test
    fun turkishKeepsItsOwnLetters() {
        assertEquals("Ç", turkish.bucket("çay"))
        assertEquals("Ö", turkish.bucket("Önder"))
        assertEquals("İ", turkish.bucket("İstanbul"))
        assertEquals("I", turkish.bucket("ışık"))
    }

    @Test
    fun nonLettersShareTheOtherBucket() {
        assertEquals(LetterIndex.OTHER, english.bucket("1Password"))
        assertEquals(LetterIndex.OTHER, english.bucket("  "))
        assertEquals(LetterIndex.OTHER, english.bucket(""))
    }

    @Test
    fun lettersAreSortedWithOtherLast() {
        assertEquals(listOf("A", "B", "#"), english.letters(listOf("banana", "9lives", "apple", "avocado")))
    }

    @Test
    fun turkishCollationPlacesCAfterC() {
        assertEquals(listOf("C", "Ç", "D"), turkish.letters(listOf("dağ", "çay", "cam")))
    }

    @Test
    fun turkishSpecialLettersGetTheirOwnBucketsInOrder() {
        val labels = listOf("Çay", "Ğ Oyun", "İstanbul", "Işık", "Ödev", "Şeker", "Üzüm", "Cam", "Gül", "Hava", "Opera", "Sinema", "Ulaşım", "Zaman")
        assertEquals(
            listOf("C", "Ç", "G", "Ğ", "H", "I", "İ", "O", "Ö", "S", "Ş", "U", "Ü", "Z"),
            turkish.letters(labels),
        )
        assertEquals("Ğ", turkish.bucket("ğ"))
        assertEquals("Ş", turkish.bucket("şeker"))
        assertEquals("Ü", turkish.bucket("üzüm"))
    }

    @Test
    fun lettersOfBucketsMatchesLettersOfLabels() {
        val labels = listOf("çay", "dağ", "9lives", "cam")
        assertEquals(turkish.letters(labels), turkish.lettersOf(labels.mapTo(linkedSetOf()) { turkish.bucket(it) }))
    }

    @Test
    fun customBucketsDriveTheOrderAndOverflowCollapsesToOther() {
        // What the ICU-backed buckets look like to LetterIndex: its order wins and non-letters share "#".
        val buckets = object : LetterBuckets {
            private val order = listOf("あ", "か", "さ")
            override fun bucket(label: String) = order.firstOrNull { label.startsWith(it) } ?: LetterIndex.OTHER
            override fun compare(a: String, b: String) = order.indexOf(a).compareTo(order.indexOf(b))
        }
        val index = LetterIndex(Locale.JAPANESE, buckets)
        assertEquals(listOf("あ", "か", "さ", "#"), index.letters(listOf("さくら", "1x", "かめら", "あめ")))
    }
}
