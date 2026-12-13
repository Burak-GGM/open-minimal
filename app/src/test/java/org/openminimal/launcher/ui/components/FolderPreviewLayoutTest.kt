package org.openminimal.launcher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.FolderPreviewStyle

class FolderPreviewLayoutTest {
    private fun centre(item: FolderPreviewLayout.Item) = Pair(item.left + item.size / 2f, item.top + item.size / 2f)

    @Test
    fun atMostFourAppsAreShown() {
        assertEquals(0, FolderPreviewLayout.items(0, rtl = false).size)
        assertEquals(4, FolderPreviewLayout.items(9, rtl = false).size)
    }

    @Test
    fun upToThreeAppsAreLargerThanFour() {
        assertEquals(FolderPreviewLayout.MAX_SCALE, FolderPreviewLayout.items(3, rtl = false)[0].size, 0f)
        assertEquals(FolderPreviewLayout.MIN_SCALE, FolderPreviewLayout.items(4, rtl = false)[0].size, 0f)
    }

    @Test
    fun aSingleAppIsCentred() {
        val (x, y) = centre(FolderPreviewLayout.items(1, rtl = false).single())
        assertEquals(0.5f, x, 1e-5f)
        assertEquals(0.5f, y, 1e-5f)
    }

    @Test
    fun twoAppsSitSideBySideInReadingOrder() {
        val (first, second) = FolderPreviewLayout.items(2, rtl = false).map(::centre)
        assertEquals(0.5f, first.second, 1e-5f)
        assertEquals(0.5f, second.second, 1e-5f)
        // Launcher3: centre +- (1.15 / 2) / 2.
        assertEquals(0.5f - 0.2875f, first.first, 1e-5f)
        assertEquals(0.5f + 0.2875f, second.first, 1e-5f)
    }

    @Test
    fun threeAppsMakeATriangleWithOneOnTop() {
        val (top, second, third) = FolderPreviewLayout.items(3, rtl = false).map(::centre)
        assertEquals(0.5f, top.first, 1e-5f)
        assertTrue(top.second < second.second && second.second == third.second)
        assertTrue(second.first > third.first)
    }

    @Test
    fun fourAppsFillASquareInReadingOrder() {
        val (a, b, c, d) = FolderPreviewLayout.items(4, rtl = false).map(::centre)
        assertTrue(a.first < b.first && c.first < d.first)
        assertTrue(a.second < c.second && b.second < d.second)
        assertEquals(a.first, c.first, 1e-5f)
        assertEquals(a.second, b.second, 1e-5f)
        // The items stay inside the clip: the background grown by the overlap factor.
        val reach = (FolderPreviewLayout.ICON_OVERLAP_FACTOR - 1f) / 2f
        FolderPreviewLayout.items(4, rtl = false).forEach {
            assertTrue(it.left >= -reach && it.left + it.size <= 1f + reach)
        }
    }

    @Test
    fun rtlMirrorsTheLayout() {
        val ltr = FolderPreviewLayout.items(4, rtl = false).map(::centre)
        val rtl = FolderPreviewLayout.items(4, rtl = true).map(::centre)
        ltr.zip(rtl).forEach { (l, r) ->
            assertEquals(1f - l.first, r.first, 1e-5f)
            assertEquals(l.second, r.second, 1e-5f)
        }
    }

    @Test
    fun anItemsArtIsItsSlotWithoutTheNormalizationPadding() {
        val slot = FolderPreviewLayout.items(2, rtl = false)[0]
        val art = FolderPreviewLayout.art(slot)
        assertEquals(slot.size * FolderPreviewLayout.ITEM_ART_FACTOR, art.size, 1e-6f)
        assertEquals(centre(slot).first, centre(art).first, 1e-6f)
        assertEquals(centre(slot).second, centre(art).second, 1e-6f)
    }

    @Test
    fun theItemsAreClippedByTheBackgroundItself() {
        // Our background fills the icon box, so the clip is the background: nothing shows past its edge.
        assertEquals(1f, FolderPreviewLayout.CLIP_FACTOR, 0f)
        // Side by side, the two apps reach the background's left and right edges and go past them by only a
        // sliver (Launcher3's 2.2 % of the background), which the clip trims flat; this is backlog 29.
        val (left, right) = FolderPreviewLayout.items(2, rtl = false).map(FolderPreviewLayout::art)
        assertTrue(left.left < 0f && left.left > -0.025f)
        assertEquals(1f - left.left, right.left + right.size, 1e-5f)
        // Launcher3's layout lets two or three apps reach a little past the background (the top one of three
        // the most); all of it is clipped, so the reach only decides how much of an app is trimmed.
        for (count in 1..4) {
            FolderPreviewLayout.items(count, rtl = false).map(FolderPreviewLayout::art).forEach {
                val reach = maxOf(-it.left, -it.top, it.left + it.size - 1f, it.top + it.size - 1f)
                assertTrue("count $count reach $reach", reach < 0.06f)
            }
        }
        // Four apps fit inside the box on every side, so square-ish shapes never cut them.
        FolderPreviewLayout.items(4, rtl = false).map(FolderPreviewLayout::art).forEach {
            assertTrue(it.top >= 0f && it.top + it.size <= 1f)
        }
    }

    @Test
    fun stackOverlapsAtMostThreeIconsAndMirrorsInRtl() {
        val ltr = FolderPreviewLayout.items(5, rtl = false, FolderPreviewStyle.STACK).map(FolderPreviewLayout::art)
        val rtl = FolderPreviewLayout.items(5, rtl = true, FolderPreviewStyle.STACK).map(FolderPreviewLayout::art)
        assertEquals(3, ltr.size)
        assertTrue(ltr[0].left < ltr[1].left && ltr[0].left + ltr[0].size > ltr[1].left)
        ltr.zip(rtl).forEach { (left, right) ->
            assertEquals(1f, left.left + left.size + right.left, 0.0001f)
            assertEquals(left.top, right.top, 0.0001f)
            assertTrue(left.top >= 0f && left.top + left.size <= 1f)
        }
    }
}
