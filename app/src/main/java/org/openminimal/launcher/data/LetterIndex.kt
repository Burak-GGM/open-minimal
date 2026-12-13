package org.openminimal.launcher.data

import android.icu.text.AlphabeticIndex
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** How labels map to index letters. One implementation per locale, built once and then only read. */
interface LetterBuckets {
    /** The index letter [label] files under, or [LetterIndex.OTHER]. */
    fun bucket(label: String): String

    /** Orders two distinct index letters (never [LetterIndex.OTHER]) the way the locale sorts them. */
    fun compare(a: String, b: String): Int
}

/**
 * Buckets labels into index letters for the A-Z scrubber and list headers.
 * On a device the buckets come from ICU's `AlphabeticIndex` for the current locale (plus Latin, so
 * English labels still file under A-Z), which also covers Cyrillic, Greek, CJK and friends. Letters the
 * locale treats as distinct (Ç, Ğ, İ, Ö, Ş and Ü in Turkish) get their own bucket; everything else that
 * is not a letter shares the [OTHER] bucket. Where ICU is not available (plain JVM unit tests) a
 * collator-based fallback with the same rules for Latin scripts is used.
 */
class LetterIndex(
    locale: Locale = Locale.getDefault(),
    private val buckets: LetterBuckets = bucketsFor(locale),
) {
    fun bucket(label: String): String = buckets.bucket(label)

    /** Distinct buckets present in [labels], in the locale's order with [OTHER] last. */
    fun letters(labels: Iterable<String>): List<String> = lettersOf(labels.mapTo(linkedSetOf()) { bucket(it) })

    /** Same as [letters], for buckets that were already computed (avoids bucketing every label twice). */
    fun lettersOf(present: Set<String>): List<String> {
        val letters = present.filter { it != OTHER }.sortedWith(buckets::compare)
        return if (OTHER in present) letters + OTHER else letters
    }

    companion object {
        const val OTHER = "#"

        // Building an ICU index costs a few milliseconds, so it is kept per locale rather than per composition.
        private val cache = ConcurrentHashMap<Locale, LetterBuckets>()

        fun bucketsFor(locale: Locale): LetterBuckets = cache.getOrPut(locale) {
            runCatching { IcuLetterBuckets(locale) }.getOrNull()
                ?: CollatorLetterBuckets(locale)
        }
    }
}

/** ICU's `AlphabeticIndex` buckets; overflow, underflow and inflow labels all collapse into [LetterIndex.OTHER]. */
internal class IcuLetterBuckets(locale: Locale) : LetterBuckets {
    private val index: AlphabeticIndex.ImmutableIndex<Int>
    private val order: Map<String, Int>

    init {
        val built = AlphabeticIndex<Int>(locale).addLabels(Locale.ENGLISH).buildImmutableIndex()
        val positions = HashMap<String, Int>()
        var position = 0
        for (bucket in built) {
            if (bucket.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) positions.putIfAbsent(bucket.label, position)
            position++
        }
        index = built
        order = positions
    }

    override fun bucket(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return LetterIndex.OTHER
        val bucket = index.getBucket(index.getBucketIndex(trimmed))
        return if (bucket.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) bucket.label else LetterIndex.OTHER
    }

    override fun compare(a: String, b: String): Int = (order[a] ?: Int.MAX_VALUE).compareTo(order[b] ?: Int.MAX_VALUE)
}

/** The pure fallback: first letter, accents folded unless the locale's collator keeps them apart. */
internal class CollatorLetterBuckets(private val locale: Locale) : LetterBuckets {
    private val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }

    override fun bucket(label: String): String {
        val first = label.trim().codePoints().findFirst()
        if (!first.isPresent) return LetterIndex.OTHER
        val raw = String(Character.toChars(first.asInt))
        if (!Character.isLetter(raw[0])) return LetterIndex.OTHER
        val upper = raw.uppercase(locale)
        val base = Normalizer.normalize(upper, Normalizer.Form.NFD).take(1)
        return if (base != upper && collator.compare(base, upper) != 0) upper else base
    }

    override fun compare(a: String, b: String): Int = collator.compare(a, b)
}
