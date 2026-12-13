package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.openminimal.launcher.ui.theme.styleTokens

class DrawerOptionsTest {
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("drawer-options-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    private fun openRepository(): SettingsRepository {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        scopes.clear()
        val job = Job()
        scopes += job
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        return SettingsRepository(store)
    }

    @Test
    fun freshInstallUsesStockDrawerDefaults() = runBlocking {
        val drawer = openRepository().settings.first().drawer
        assertEquals(DrawerSearchPosition.TOP, drawer.searchPosition)
        assertEquals(DrawerSort.ALPHABETICAL, drawer.sort)
        assertEquals(4, drawer.columns)
    }

    @Test
    fun alphabeticalAndMostUsedSortingOrderAppsAndBreakTiesAlphabetically() {
        val apps = listOf(
            AppEntry("pkg.z/.Z", "pkg.z", "Zebra"),
            AppEntry("pkg.c/.C", "pkg.c", "Camera"),
            AppEntry("pkg.a/.A", "pkg.a", "Alarm"),
            AppEntry("pkg.m/.M", "pkg.m", "Messages"),
            AppEntry("pkg.b/.B", "pkg.b", "Browser"),
        )
        val counts = mapOf(
            "pkg.m/.M" to 12,
            "pkg.c/.C" to 5,
            "pkg.z/.Z" to 5,
        )

        val alpha = DrawerApps.sort(apps, DrawerSort.ALPHABETICAL, counts, Locale.ENGLISH)
        assertEquals(listOf("Alarm", "Browser", "Camera", "Messages", "Zebra"), alpha.map { it.label })

        val mostUsed = DrawerApps.sort(apps, DrawerSort.MOST_USED, counts, Locale.ENGLISH)
        // Messages (12) -> Camera (5) & Zebra (5) in A-Z -> Alarm (0) & Browser (0) in A-Z.
        assertEquals(listOf("Messages", "Camera", "Zebra", "Alarm", "Browser"), mostUsed.map { it.label })
    }

    @Test
    fun launchCountsIncrementLocallyAndPersistAcrossRestarts() = runBlocking {
        val repo = openRepository()
        repo.recordLaunch("com.app/.One")
        repo.recordLaunch("com.app/.Two")
        repo.recordLaunch("com.app/.One")
        repo.recordLaunch("com.app/.One")

        val counts = openRepository().launchCounts.first()
        assertEquals(3, counts["com.app/.One"])
        assertEquals(1, counts["com.app/.Two"])
        assertNull(counts["com.app/.NeverOpened"])
    }

    @Test
    fun effectiveDrawerLayoutFollowsHomeByDefaultAndHonorsExplicitOverride() {
        val defaultGrid = LauncherSettings(layoutMode = LayoutMode.GRID)
        assertEquals(DrawerLayout.GRID, defaultGrid.effectiveDrawerLayout)

        val defaultVertical = LauncherSettings(layoutMode = LayoutMode.VERTICAL)
        assertEquals(DrawerLayout.LIST, defaultVertical.effectiveDrawerLayout)

        val listOnGridHome = LauncherSettings(
            layoutMode = LayoutMode.GRID,
            drawer = DrawerSettings(layout = DrawerLayout.LIST),
        )
        assertEquals(DrawerLayout.LIST, listOnGridHome.effectiveDrawerLayout)

        val gridOnVerticalHome = LauncherSettings(
            layoutMode = LayoutMode.VERTICAL,
            drawer = DrawerSettings(layout = DrawerLayout.GRID),
        )
        assertEquals(DrawerLayout.GRID, gridOnVerticalHome.effectiveDrawerLayout)
    }

    @Test
    fun drawerColumnsClampBetweenThreeAndSevenAndDrawerMetricsHonorThem() {
        assertEquals(3, DrawerSettings(columns = 1).normalized().columns)
        assertEquals(7, DrawerSettings(columns = 12).normalized().columns)

        for (cols in 3..7) {
            val settings = LauncherSettings(drawer = DrawerSettings(columns = cols))
            assertEquals(cols, settings.drawerMetrics(360f).columns)
        }

        // Large text scales still reflow columns down safely so labels remain readable.
        val largeText = LauncherSettings(
            textScale = LauncherSettings.MAX_TEXT_SCALE,
            drawer = DrawerSettings(columns = 7),
        )
        assertTrue(largeText.drawerMetrics(320f).columns < 7)
    }

    @Test
    fun drawerOptionsAndBackgroundOpacityPersistAndFollowStyleTokens() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                drawer = DrawerSettings(
                    layout = DrawerLayout.LIST,
                    columns = 7,
                    sort = DrawerSort.MOST_USED,
                    searchPosition = DrawerSearchPosition.TOP,
                ),
                appearance = it.appearance.copy(
                    drawerBackgroundOpacity = 0.25f,
                    showDrawerLabels = false,
                ),
            )
        }

        val restored = openRepository().settings.first()
        assertEquals(DrawerLayout.LIST, restored.drawer.layout)
        assertEquals(7, restored.drawer.columns)
        assertEquals(DrawerSort.MOST_USED, restored.drawer.sort)
        assertEquals(DrawerSearchPosition.TOP, restored.drawer.searchPosition)
        assertEquals(0.25f, restored.appearance.drawerBackgroundOpacity!!, 0f)
        assertFalse(restored.appearance.showDrawerLabels)

        // Low drawer background opacity switches drawer text over-wallpaper protection on.
        val sheerTokens = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = true,
            appearance = restored.appearance,
        )
        assertTrue(sheerTokens.drawerOnWallpaper)
        assertEquals(sheerTokens.homeLabelColor, sheerTokens.drawerContentColor)

        // Reduce transparency forces solid surface and turns over-wallpaper off.
        val reducedTokens = styleTokens(
            style = LauncherStyle.ANDROID,
            dark = true,
            opaque = true,
            appearance = restored.appearance,
        )
        assertFalse(reducedTokens.drawerOnWallpaper)
        assertEquals(reducedTokens.colorScheme.onSurface, reducedTokens.drawerContentColor)
    }
}
