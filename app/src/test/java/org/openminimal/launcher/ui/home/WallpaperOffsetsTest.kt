package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperOffsetsTest {
    @Test
    fun staticWallpaperUsesFourPagesOfParallaxEvenWithFewerPages() {
        val offset = wallpaperOffset(1.5f, 3, rtl = false, live = false, enabled = true)
        assertEquals(WallpaperOffset(x = 0.5f, step = 1f / 3), offset)
    }

    @Test
    fun rtlStartsAtTheRightAndMirrorsTheSameMotion() {
        val start = wallpaperOffset(0f, 2, rtl = true, live = false, enabled = true)
        val end = wallpaperOffset(1f, 2, rtl = true, live = false, enabled = true)
        assertEquals(1f, start.x, 0f)
        assertEquals(2f / 3, end.x, 0.0001f)
        assertEquals(start.step, end.step, 0f)
    }

    @Test
    fun liveWallpaperUsesTheFullSpanAndClampsScrollAfterPageRemoval() {
        val offset = wallpaperOffset(3f, 2, rtl = false, live = true, enabled = true)
        assertEquals(WallpaperOffset(x = 1f, step = 1f), offset)
        assertEquals(0f, wallpaperOffset(-0.2f, 2, rtl = false, live = true, enabled = true).x, 0f)
    }

    @Test
    fun recomputesPositionAndStepWhenThePageCountChanges() {
        val three = wallpaperOffset(1f, 3, rtl = false, live = false, enabled = true)
        val five = wallpaperOffset(1f, 5, rtl = false, live = false, enabled = true)
        assertEquals(WallpaperOffset(x = 1f / 3, step = 1f / 3), three)
        assertEquals(WallpaperOffset(x = 0.25f, step = 0.25f), five)
    }

    @Test
    fun centersTheWallpaperWhenDisabledOrOnASinglePage() {
        val center = WallpaperOffset(x = 0.5f, step = 1f)
        assertEquals(center, wallpaperOffset(3f, 5, rtl = false, live = false, enabled = false))
        assertEquals(center, wallpaperOffset(0f, 1, rtl = true, live = true, enabled = true))
    }
}
