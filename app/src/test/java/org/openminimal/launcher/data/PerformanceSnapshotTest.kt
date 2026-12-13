package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.openminimal.launcher.ui.drawer.AppSections
import org.openminimal.launcher.ui.drawer.SectionItem

class PerformanceSnapshotTest {
    @Test fun immutableListDoesNotRetainMutableAlias() {
        val source = mutableListOf("A", "B")
        val snapshot = source.toImmutableList()
        source.clear()
        assertEquals(listOf("A", "B"), snapshot)
        assertSame(snapshot, snapshot.toImmutableList())
    }
    @Test fun sectionSnapshotFreezesItemsAndLetterPositions() {
        val items = mutableListOf<SectionItem>(SectionItem.Header("A"))
        val positions = linkedMapOf("A" to 0)
        val sections = AppSections(items, positions)
        items.clear()
        positions.clear()
        assertEquals(listOf("A"), sections.letters)
        assertEquals(0, sections.positionOf("A"))
        assertEquals(1, sections.items.size)
    }
    @Test fun iconCacheScalesWithinHeapBudget() {
        assertEquals(4 * 1024 * 1024, iconCacheBytes(32))
        assertEquals(8 * 1024 * 1024, iconCacheBytes(64))
        assertEquals(16 * 1024 * 1024, iconCacheBytes(128))
        assertEquals(32 * 1024 * 1024, iconCacheBytes(1024))
    }
}
