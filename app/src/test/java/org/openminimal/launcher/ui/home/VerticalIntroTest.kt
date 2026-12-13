package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class VerticalIntroTest {
    @Test fun aShortListStaysWholeInTheAlignedIntro() {
        assertEquals(0, verticalIntroFavoriteCount(0))
        assertEquals(8, verticalIntroFavoriteCount(8))
        // Favorite #9 used to start a lazy list below a screen-tall intro, leaving a gap after #8.
        assertEquals(10, verticalIntroFavoriteCount(10))
    }

    @Test fun onlyAVeryLongListContinuesLazily() {
        assertEquals(VERTICAL_INTRO_FAVORITES, verticalIntroFavoriteCount(VERTICAL_INTRO_FAVORITES))
        assertEquals(VERTICAL_INTRO_FAVORITES, verticalIntroFavoriteCount(VERTICAL_INTRO_FAVORITES + 5))
    }
}
