package org.openminimal.launcher.ui.home

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import org.openminimal.launcher.data.ListPosition

class FavoritesArrangementTest {
    @Test
    fun favoritesAlignInTheSpaceBelowTheHeader() {
        assertArrayEquals(intArrayOf(0, 100), arrange(ListPosition.TOP))
        assertArrayEquals(intArrayOf(0, 175), arrange(ListPosition.CENTER))
        assertArrayEquals(intArrayOf(0, 250), arrange(ListPosition.BOTTOM))
    }

    @Test
    fun largeContentKeepsItsNaturalOrder() {
        ListPosition.entries.forEach { position ->
            assertArrayEquals(intArrayOf(0, 100), arrange(position, viewportHeight = 120))
        }
    }

    @Test
    fun headerlessTwoPaneListAlignsAcrossFullViewport() {
        assertArrayEquals(intArrayOf(0, 0), arrange(ListPosition.TOP, headerHeight = 0))
        assertArrayEquals(intArrayOf(0, 125), arrange(ListPosition.CENTER, headerHeight = 0))
        assertArrayEquals(intArrayOf(0, 250), arrange(ListPosition.BOTTOM, headerHeight = 0))
    }

    private fun arrange(position: ListPosition, viewportHeight: Int = 300, headerHeight: Int = 100): IntArray {
        val positions = IntArray(2)
        with(FavoritesArrangement(position)) {
            Density(1f).arrange(viewportHeight, intArrayOf(headerHeight, 50), positions)
        }
        return positions
    }
}
