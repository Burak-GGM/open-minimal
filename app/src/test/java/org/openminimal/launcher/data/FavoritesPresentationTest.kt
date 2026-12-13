package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FavoritesPresentationTest {
    @Test
    fun fillBucketsFavoriteCount() {
        assertEquals(FavoritesFill.EMPTY, FavoritesPresentation.fill(0))
        assertEquals(FavoritesFill.SPARSE, FavoritesPresentation.fill(1))
        assertEquals(FavoritesFill.SPARSE, FavoritesPresentation.fill(FavoritesPresentation.SPARSE_BELOW - 1))
        assertEquals(FavoritesFill.FULL, FavoritesPresentation.fill(FavoritesPresentation.SPARSE_BELOW))
    }

    @Test
    fun favoritesScrollOnlyPastTheComfortableCount() {
        assertEquals(false, FavoritesPresentation.scrolls(0))
        assertEquals(false, FavoritesPresentation.scrolls(FavoritesPresentation.COMFORTABLE_MAX))
        assertEquals(true, FavoritesPresentation.scrolls(FavoritesPresentation.COMFORTABLE_MAX + 1))
    }

    @Test
    fun appendingFavoritesKeepsUserOrderAndNeverOverwrites() {
        val settings = LauncherSettings(
            vertical = VerticalLayoutState(favorites = listOf("ff"), configured = true),
            hiddenApps = listOf("secret"),
        )
        val updated = settings.withFavoritesAppended(listOf("phone", "ff", "secret", "sms", "phone"))
        assertEquals(listOf("ff", "phone", "sms"), updated.vertical.favorites)
        assertEquals(settings.grid, updated.grid)
    }

    @Test
    fun appendingNothingReturnsSameInstance() {
        val settings = LauncherSettings(vertical = VerticalLayoutState(favorites = listOf("a"), configured = true))
        assertSame(settings, settings.withFavoritesAppended(listOf("a")))
    }

    @Test
    fun starterPickFallsBackPerRoleAndNeverReusesAnApp() {
        val apps = listOf(
            AppEntry("fox/.Main", "fox", "Firefox"),
            AppEntry("cam/.Main", "cam", "Camera"),
        )
        val picked = StarterApps.pick(
            listOf(
                listOf("dialer.missing"),
                listOf("fox", "cam"),
                listOf("fox", "cam"),
            ),
            apps,
        )
        assertEquals(listOf("fox/.Main", "cam/.Main"), picked)
    }
}
