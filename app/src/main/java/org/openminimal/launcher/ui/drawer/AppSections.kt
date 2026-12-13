package org.openminimal.launcher.ui.drawer

import androidx.compose.runtime.Immutable
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LetterIndex

@Immutable
sealed interface SectionItem {
    data class Header(val letter: String) : SectionItem
    data class App(val app: AppEntry) : SectionItem
}

/** Alphabetical apps with a header per letter, plus the list position of each letter for the scrubber. */
@Immutable
class AppSections(items: List<SectionItem>, letterPositions: Map<String, Int>) {
    val items: ImmutableList<SectionItem> = items.toImmutableList()
    private val positions = letterPositions.toMap()
    val letters: ImmutableList<String> = positions.keys.toImmutableList()
    fun positionOf(letter: String): Int? = positions[letter]
    private val byStart = positions.entries.sortedBy { it.value }
    private val starts = IntArray(byStart.size) { byStart[it].value }

    /**
     * Letter of the section that list [position] (header or app row) belongs to, or null outside the sections:
     * the scrubber's passive highlight while the list scrolls by hand.
     */
    fun letterAt(position: Int): String? {
        if (position < 0 || position >= this.items.size || starts.isEmpty()) return null
        var low = 0
        var high = starts.lastIndex
        // Last section starting at or before the position; the starts ascend with the list.
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (starts[mid] <= position) low = mid else high = mid - 1
        }
        return if (starts[low] <= position) byStart[low].key else null
    }

    // Read-only compatibility view for existing callers; never expose the backing map.
    val letterPositions: Map<String, Int> get() = positions.toMap()

    companion object {
        fun empty(): AppSections = AppSections(emptyList(), emptyMap())
        /** [apps] must already be sorted in collation order. */
        fun build(apps: List<AppEntry>, index: LetterIndex): AppSections {
            val ordered = apps.groupBy { index.bucket(it.label) }
            val items = mutableListOf<SectionItem>()
            val positions = linkedMapOf<String, Int>()
            for (letter in index.lettersOf(ordered.keys)) {
                positions[letter] = items.size
                items += SectionItem.Header(letter)
                ordered[letter].orEmpty().forEach { items += SectionItem.App(it) }
            }
            return AppSections(items, positions)
        }
    }
}

/** Letters of an alphabetical, header-less grid and the position of the first app of each, for the scrubber. */
@Immutable
class GridLetters(letters: List<String>, positions: Map<String, Int>) {
    val letters: ImmutableList<String> = letters.toImmutableList()
    private val positions = positions.toMap()
    fun positionOf(letter: String): Int? = positions[letter]

    companion object {
        fun empty(): GridLetters = GridLetters(emptyList(), emptyMap())

        /** [apps] must already be sorted in collation order. */
        fun build(apps: List<AppEntry>, index: LetterIndex): GridLetters {
            val first = HashMap<String, Int>()
            apps.forEachIndexed { position, app -> first.putIfAbsent(index.bucket(app.label), position) }
            return GridLetters(index.lettersOf(first.keys), first)
        }
    }
}
