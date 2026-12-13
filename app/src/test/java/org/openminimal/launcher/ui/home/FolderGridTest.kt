package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.LauncherStyle

class FolderGridTest {
    @Test
    fun theGridGrowsWithItsContentLikeLauncher3() {
        val expected = mapOf(
            1 to (1 to 1), 2 to (2 to 1), 3 to (2 to 2), 4 to (2 to 2), 5 to (3 to 2), 6 to (3 to 2),
            7 to (3 to 3), 9 to (3 to 3), 10 to (4 to 3), 12 to (4 to 3), 13 to (4 to 4), 16 to (4 to 4), 40 to (4 to 4),
        )
        expected.forEach { (count, size) ->
            assertEquals("count $count", FolderGrid.Size(size.first, size.second), FolderGrid.size(count))
        }
        // Every size holds its items and never exceeds the 4x4 page.
        for (count in 1..40) {
            val size = FolderGrid.size(count)
            assertTrue(size.columns <= FolderGrid.MAX_COLUMNS && size.rows <= FolderGrid.MAX_ROWS)
            assertTrue(size.perPage >= minOf(count, 16))
        }
    }

    @Test
    fun aSmallerMaximumGridIsRespected() {
        assertEquals(FolderGrid.Size(3, 3), FolderGrid.size(20, maxColumns = 3, maxRows = 3))
        assertEquals(FolderGrid.Size(3, 2), FolderGrid.size(5, maxColumns = 3, maxRows = 3))
    }

    @Test
    fun morePagesOnlyBeyondAFullPage() {
        assertEquals(1, FolderGrid.pageCount(0, FolderGrid.size(0)))
        assertEquals(1, FolderGrid.pageCount(16, FolderGrid.size(16)))
        assertEquals(2, FolderGrid.pageCount(17, FolderGrid.size(17)))
        assertEquals(3, FolderGrid.pageCount(33, FolderGrid.size(33)))
        val size = FolderGrid.size(20)
        assertEquals(FolderGrid.Position(1, 0, 0), FolderGrid.position(16, size))
        assertEquals(FolderGrid.Position(0, 3, 1), FolderGrid.position(7, size))
        assertEquals(4, FolderGrid.itemsOnPage(20, size, 1))
        assertEquals(0, FolderGrid.itemsOnPage(20, size, 2))
    }

    @Test
    fun theCellUnderAHeldIconMapsToAFolderIndex() {
        val size = FolderGrid.size(5) // 3 x 2, cells 100 x 120
        assertEquals(0, FolderGrid.slotAt(10f, 10f, 100f, 120f, size, 0, 5, rtl = false))
        assertEquals(2, FolderGrid.slotAt(250f, 10f, 100f, 120f, size, 0, 5, rtl = false))
        assertEquals(4, FolderGrid.slotAt(150f, 200f, 100f, 120f, size, 0, 5, rtl = false))
        // The empty cell after the last item means "at the end".
        assertEquals(4, FolderGrid.slotAt(250f, 200f, 100f, 120f, size, 0, 5, rtl = false))
        // RTL counts columns from the right.
        assertEquals(2, FolderGrid.slotAt(10f, 10f, 100f, 120f, size, 0, 5, rtl = true))
        assertNull(FolderGrid.slotAt(-1f, 10f, 100f, 120f, size, 0, 5, rtl = false))
        assertNull(FolderGrid.slotAt(10f, 240f, 100f, 120f, size, 0, 5, rtl = false))
        // On a second page the index continues from the first.
        val paged = FolderGrid.size(18)
        assertEquals(17, FolderGrid.slotAt(390f, 470f, 100f, 120f, paged, 1, 18, rtl = false))
        assertEquals(16, FolderGrid.slotAt(10f, 10f, 100f, 120f, paged, 1, 18, rtl = false))
    }

    @Test
    fun theOthersMakeRoomForTheHeldIcon() {
        val keys = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), FolderGrid.reordered(keys, "a", 2))
        assertEquals(listOf("d", "a", "b", "c"), FolderGrid.reordered(keys, "d", 0))
        assertEquals(keys, FolderGrid.reordered(keys, "a", null))
        assertEquals(keys, FolderGrid.reordered(keys, "z", 1))
        assertEquals(listOf("b", "c", "d", "a"), FolderGrid.reordered(keys, "a", 9))
    }

    @Test
    fun thePanelCentresOnItsIconAndStaysOnScreen() {
        // Centred on the icon when there is room.
        assertEquals(400f to 500f, FolderGrid.panelOrigin(500f, 600f, 200f, 200f, 0f, 0f, 1000f, 2000f))
        // Pushed back inside near an edge.
        assertEquals(16f to 1700f, FolderGrid.panelOrigin(20f, 1990f, 200f, 300f, 16f, 16f, 1064f, 2000f))
        // Centred on the bounds without an icon, or when it does not fit.
        assertEquals(400f to 900f, FolderGrid.panelOrigin(null, null, 200f, 200f, 0f, 0f, 1000f, 2000f))
        assertEquals(-50f to 0f, FolderGrid.panelOrigin(10f, 1000f, 1100f, 2000f, 0f, 0f, 1000f, 2000f))
    }

    @Test
    fun thePanelStartsAsTheIconAndEndsInPlace() {
        // A 300 x 200 panel at (100, 400) opened from a 50 px icon centred at (700, 900).
        val start = FolderMotion.panel(0f, 700f, 900f, 50f, 100f, 400f, 300f, 200f)
        assertEquals(50f / 200f, start.scale, 1e-5f)
        assertEquals(700f - 250f, start.translationX, 1e-3f)
        assertEquals(900f - 500f, start.translationY, 1e-3f)
        val (w, h, corner) = FolderMotion.reveal(0f, 300f, 200f, 0.5f, 28f)
        assertEquals(200f, w, 0f)
        assertEquals(200f, h, 0f)
        assertEquals(100f, corner, 1e-4f)

        val end = FolderMotion.panel(1f, 700f, 900f, 50f, 100f, 400f, 300f, 200f)
        assertEquals(FolderMotion.PanelTransform(1f, 0f, 0f), end)
        assertEquals(Triple(300f, 200f, 28f), FolderMotion.reveal(1f, 300f, 200f, 0.5f, 28f))
    }

    @Test
    fun aPreviewAppTravelsFromItsPlaceInTheIconToItsCell() {
        val panelLeft = 100f
        val panelTop = 400f
        for (p in listOf(0f, 0.3f, 0.7f, 1f)) {
            val panel = FolderMotion.panel(p, 700f, 900f, 50f, panelLeft, panelTop, 300f, 200f)
            val item = FolderMotion.item(
                progress = p, panel = panel, panelCentreX = 250f, panelCentreY = 500f,
                cellIconX = 160f, cellIconY = 450f, iconSize = 48f,
                previewX = 690f, previewY = 900f, previewSize = 22f,
            )
            // Where the item's icon centre ends up on screen, and how large it looks there.
            val x = 250f + (160f + item.translationX - 250f) * panel.scale + panel.translationX
            val y = 500f + (450f + item.translationY - 500f) * panel.scale + panel.translationY
            assertEquals(690f + (160f - 690f) * p, x, 1e-2f)
            assertEquals(900f + (450f - 900f) * p, y, 1e-2f)
            assertEquals(22f + (48f - 22f) * p, 48f * item.scale * panel.scale, 1e-3f)
        }
    }

    @Test
    fun theBackdropFollowsTheStyle() {
        LauncherStyle.entries.forEach { style ->
            listOf(true, false).forEach { blur ->
                val backdrop = FolderBackdrop.of(style, dark = true, blurAvailable = blur)
                assertTrue(backdrop.dim in 0f..1f)
                if (!blur) assertEquals(0f, backdrop.blurDp, 0f)
            }
        }
        assertEquals(0f, FolderBackdrop.of(LauncherStyle.MINIMAL, dark = false, blurAvailable = true).blurDp, 0f)
        assertTrue(FolderBackdrop.of(LauncherStyle.GLASS, dark = false, blurAvailable = true).blurDp > 0f)
        assertTrue(FolderBackdrop.of(LauncherStyle.VIVID, dark = true, blurAvailable = false).tinted)
        assertFalse(FolderBackdrop.of(LauncherStyle.ANDROID, dark = true, blurAvailable = true).tinted)
    }

    @Test
    fun fittedPanelStaysInsideShortLandscapeViewport() {
        // Short phone landscape safe area (e.g. 820 x 320 px/dp equivalent) with a 16-app folder.
        val fitted = FolderGrid.fitPanel(
            count = 16,
            maxColumns = 5,
            maxRows = 2,
            wantCellWidth = 96f,
            wantCellHeight = 110f,
            wantIconSize = 54f,
            labelBlock = 22f,
            pad = 16f,
            footer = 56f,
            availableWidth = 820f,
            availableHeight = 320f,
        )
        assertEquals(FolderGrid.Size(5, 2), fitted.grid)
        assertEquals(2, FolderGrid.pageCount(16, fitted.grid))
        assertTrue("width ${fitted.width} <= 820", fitted.width <= 820.01f)
        assertTrue("height ${fitted.height} <= 320", fitted.height <= 320.01f)
        assertTrue(fitted.iconSize > 0f)
    }
}
