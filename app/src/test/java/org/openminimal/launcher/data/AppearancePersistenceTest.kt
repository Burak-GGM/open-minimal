package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.mutablePreferencesOf
import java.io.File
import java.nio.file.Files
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

class AppearancePersistenceTest {
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("appearance-test").toFile(), "settings.preferences_pb")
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
    fun nullableBlurOverrideRetainsStyleDefaultAfterResetAndRestart() = runBlocking {
        val repo = openRepository()
        repo.update { it.copy(appearance = it.appearance.copy(blurEnabled = false, blurStrength = BlurStrength.LIGHT)) }
        val saved = openRepository().settings.first()
        assertEquals(false, saved.appearance.blurEnabled)
        assertEquals(BlurStrength.LIGHT, saved.appearance.blurStrength)
        openRepository().update { it.copy(appearance = it.appearance.copy(blurEnabled = null)) }
        val restored = openRepository().settings.first()
        assertNull(restored.appearance.blurEnabled)
        assertTrue(restored.appearance.blurRequested(LauncherStyle.GLASS))
        assertFalse(restored.appearance.blurRequested(LauncherStyle.ANDROID))
    }

    @Test
    fun appearanceGesturesAndGeneralPersistAcrossRestartAndStyleSwitches() = runBlocking {
        val custom = AppearanceSettings(
            blurEnabled = true,
            blurStrength = BlurStrength.STRONG,
            iconTreatment = IconTreatment.MONOCHROME,
            iconShape = IconShape.TEARDROP,
            dockSurface = SurfaceStyle.SOLID,
            searchSurface = SurfaceStyle.TRANSPARENT,
            showDock = false,
            showDockLabels = true,
            dockPosition = DockPosition.TOP,
            bottomBarOrder = BottomBarOrder.SEARCH_ABOVE_DOCK,
            dockMaxIcons = 7,
            searchBarPosition = SearchBarPosition.TOP,
            searchBarCorner = SearchBarCorner.SQUARE,
            drawerIconScale = 1.25f,
            showDrawerLabels = false,
            labelColor = LabelColor.WHITE,
            labelShadow = false,
            homeTextOnly = true,
            font = LauncherFont.SERIF,
            accentColor = AccentColor.CORAL,
            dockBackgroundOpacity = 0.65f,
            dockCornerRadiusDp = 14,
            dockIconScale = 0.9f,
        )
        val gestures = GestureSettings(
            doubleTap = DoubleTapAction.OPEN_SETTINGS,
            swipeDown = SwipeDownAction.OPEN_NOTIFICATIONS,
            swipeUp = SwipeUpAction.OPEN_SEARCH,
            verticalSwipeLeft = HorizontalSwipeAction.OPEN_SEARCH,
            verticalSwipeRight = HorizontalSwipeAction.OPEN_NOTIFICATIONS,
        )
        val repo = openRepository()
        repo.update { it.copy(style = LauncherStyle.ANDROID, hideStatusBar = true, appearance = custom, gestures = gestures) }
        repo.update { it.copy(style = LauncherStyle.GLASS) }
        repo.update { it.copy(style = LauncherStyle.VIVID, layoutMode = LayoutMode.VERTICAL) }

        val restored = openRepository().settings.first()
        assertEquals(LauncherStyle.VIVID, restored.style)
        assertEquals(LayoutMode.VERTICAL, restored.layoutMode)
        assertTrue(restored.hideStatusBar)
        assertEquals(custom, restored.appearance)
        assertEquals(gestures, restored.gestures)
    }

    @Test
    fun resettingNullableDockOverridesClearsPersistedKeys() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                appearance = it.appearance.copy(
                    dockBackgroundOpacity = 0.5f,
                    dockCornerRadiusDp = 10,
                ),
            )
        }
        val firstRead = openRepository().settings.first()
        assertEquals(0.5f, firstRead.appearance.dockBackgroundOpacity!!, 0f)
        assertEquals(10, firstRead.appearance.dockCornerRadiusDp)

        openRepository().update {
            it.copy(
                appearance = it.appearance.copy(
                    dockBackgroundOpacity = null,
                    dockCornerRadiusDp = null,
                ),
            )
        }
        val resetRead = openRepository().settings.first()
        assertNull(resetRead.appearance.dockBackgroundOpacity)
        assertNull(resetRead.appearance.dockCornerRadiusDp)
    }

    @Test
    fun legacyShowSearchBarMigratesToSearchBarPosition() {
        val hiddenLegacy = mutablePreferencesOf(Keys.appearanceShowSearchBar to false).toSettings()
        assertEquals(SearchBarPosition.HIDDEN, hiddenLegacy.appearance.searchBarPosition)
        assertFalse(hiddenLegacy.appearance.showSearchBar)

        val shownLegacy = mutablePreferencesOf(Keys.appearanceShowSearchBar to true).toSettings()
        assertEquals(SearchBarPosition.BOTTOM, shownLegacy.appearance.searchBarPosition)
        assertTrue(shownLegacy.appearance.showSearchBar)

        val explicitTop = mutablePreferencesOf(
            Keys.appearanceShowSearchBar to false,
            Keys.appearanceSearchBarPosition to SearchBarPosition.TOP.name,
        ).toSettings()
        assertEquals(SearchBarPosition.TOP, explicitTop.appearance.searchBarPosition)
        assertTrue(explicitTop.appearance.showSearchBar)
    }

    @Test
    fun legacyHomeIconScaleAndShowLabelsMigrateToDrawer() {
        val legacy = mutablePreferencesOf(
            Keys.iconScale to 1.3f,
            Keys.gridShowLabels to false,
        ).toSettings()
        assertEquals(1.3f, legacy.iconScale, 0f)
        assertEquals(1.3f, legacy.appearance.drawerIconScale, 0f)
        assertEquals(1f, legacy.appearance.dockIconScale, 0f)
        assertFalse(legacy.grid.showLabels)
        assertFalse(legacy.appearance.showDrawerLabels)
    }

    @Test
    fun legacyDockSizePreservesCustomSizesAndAlignsTheOldDefault() {
        val legacy = mutablePreferencesOf(
            Keys.schemaVersion to 1,
            Keys.iconScale to 1.2f,
            Keys.appearanceDockIconScale to 1.4f,
        )
        val relativeScale = legacy.toSettings().appearance.dockIconScale
        assertEquals(48.6f * 1.4f, 54f * 1.2f * relativeScale, 0.001f)

        legacy[Keys.appearanceDockIconScale] = 1f
        assertEquals(1f, legacy.toSettings().appearance.dockIconScale, 0f)
    }

    @Test
    fun homeDrawerAndDockSizesAndLabelsPersistIndependentlyOnceSaved() = runBlocking {
        val repo = openRepository()
        repo.update {
            it.copy(
                iconScale = 1.2f,
                grid = it.grid.copy(showLabels = false),
                appearance = it.appearance.copy(
                    drawerIconScale = 0.85f,
                    dockIconScale = 1.4f,
                    showDrawerLabels = true,
                ),
            )
        }
        val restored = openRepository().settings.first()
        assertEquals(1.2f, restored.iconScale, 0f)
        assertEquals(0.85f, restored.appearance.drawerIconScale, 0f)
        assertEquals(1.4f, restored.appearance.dockIconScale, 0f)
        assertFalse(restored.grid.showLabels)
        assertTrue(restored.appearance.showDrawerLabels)
    }

    @Test
    fun lockScreenDoubleTapIsStoredAndRestored() {
        val prefs = mutablePreferencesOf(Keys.gestureDoubleTap to "LOCK_SCREEN")
        assertEquals(DoubleTapAction.LOCK_SCREEN, prefs.toSettings().gestures.doubleTap)
    }

    @Test
    fun unknownStoredAppearanceAndGestureEnumsFallBackToDefaults() {
        val prefs = mutablePreferencesOf(
            Keys.appearanceBlurStrength to "EXTREME",
            Keys.appearanceIconTreatment to "NEON_3D",
            Keys.appearanceIconShape to "HEXAGON",
            Keys.appearanceDockSurface to "CHROME",
            Keys.appearanceSearchSurface to "BLURRY",
            Keys.appearanceDockPosition to "LEFT",
            Keys.appearanceBottomBarOrder to "SIDE_BY_SIDE",
            Keys.appearanceSearchBarPosition to "FLOATING",
            Keys.appearanceSearchBarCorner to "BEVEL",
            Keys.appearanceLabelColor to "RAINBOW",
            Keys.appearanceFont to "COMIC_SANS",
            Keys.appearanceAccentColor to "ULTRAVIOLET",
            Keys.gestureDoubleTap to "SHAKE_PHONE",
            Keys.gestureSwipeDown to "SHUTDOWN",
            Keys.gestureSwipeUp to "TELEPORT",
            Keys.gestureVerticalSwipeLeft to "SPIN",
            Keys.gestureVerticalSwipeRight to "WARP",
        )
        val settings = prefs.toSettings()
        assertEquals(AppearanceSettings(), settings.appearance)
        assertEquals(GestureSettings(), settings.gestures)
    }

    @Test
    fun outOfRangeStoredDockMaxIconsClampsToValidBounds() {
        val tooLow = mutablePreferencesOf(Keys.appearanceDockMaxIcons to 1).toSettings()
        assertEquals(AppearanceSettings.MIN_DOCK_MAX_ICONS, tooLow.appearance.dockMaxIcons)

        val tooHigh = mutablePreferencesOf(Keys.appearanceDockMaxIcons to 12).toSettings()
        assertEquals(AppearanceSettings.MAX_DOCK_MAX_ICONS, tooHigh.appearance.dockMaxIcons)
    }
}
