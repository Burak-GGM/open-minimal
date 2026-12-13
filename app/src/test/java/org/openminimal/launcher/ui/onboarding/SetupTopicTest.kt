package org.openminimal.launcher.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.LayoutMode

class SetupTopicTest {
    @Test fun everyLayoutIncludesTheCommonChoicesExactlyOnce() {
        for (mode in LayoutMode.entries) {
            val topics = setupTopics(mode)
            assertEquals(topics.size, topics.toSet().size)
            assertTrue(topics.containsAll(listOf(SetupTopic.SEARCH, SetupTopic.ICONS, SetupTopic.DRAWER, SetupTopic.COMFORT)))
        }
    }

    @Test fun dockAndListHeaderAreMutuallyExclusive() {
        val grid = setupTopics(LayoutMode.GRID)
        val list = setupTopics(LayoutMode.VERTICAL)
        assertEquals(SetupTopic.GRID, grid.first())
        assertEquals(SetupTopic.LIST, list.first())
        assertTrue(SetupTopic.DOCK in grid && SetupTopic.WIDGETS in list)
        assertFalse(SetupTopic.DOCK in list || SetupTopic.WIDGETS in grid)
    }
}
