package org.openminimal.launcher.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.openminimal.launcher.widget.AtAGlanceDateFormat
import org.openminimal.launcher.widget.AtAGlanceSettings

/** Persists [LauncherSettings] in a [DataStore]. All edits are atomic read-modify-write operations. */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<LauncherSettings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }
        .distinctUntilChanged()

    internal val galleryIconIds: Flow<Set<String>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Keys.appOverrides] }
        .distinctUntilChanged()
        .map { AppOverrideCodec.decode(it).galleryIconIds() }
        .distinctUntilChanged()

    /** A failed settings read must not be interpreted as permission to delete the icon files. */
    internal suspend fun persistedGalleryIconIds(): Set<String> =
        AppOverrideCodec.decode(dataStore.data.first()[Keys.appOverrides]).galleryIconIds()

    val launchCounts: Flow<Map<String, Int>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Keys.launchCounts] }
        .distinctUntilChanged()
        .map { DrawerApps.decodeLaunchCounts(it) }

    /** Read launch counts and timing from the same edit so suggestions see a consistent snapshot. */
    internal val launchUsage: Flow<Pair<Map<String, Int>, Map<String, LaunchStats>>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Keys.launchCounts] to it[Keys.launchHistory] }
        .distinctUntilChanged()
        .map { (counts, history) -> DrawerApps.decodeLaunchCounts(counts) to SuggestedApps.decode(history) }

    val presets: Flow<List<StylePreset>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Keys.stylePresets] }
        .distinctUntilChanged()
        .map { BackupCodec.decodePresetList(it) }

    internal val dailyFocusCounters: Flow<DailyFocusCounters> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[Keys.dailyFocusCounters] }
        .distinctUntilChanged()
        .map { DailyFocusCountersCodec.decode(it) }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        dataStore.edit { prefs -> prefs.write(transform(prefs.toSettings()).normalized()) }
    }

    internal suspend fun recordDailyAppOpen(key: String, nowMillis: Long, day: String) {
        if (key.isBlank()) return
        dataStore.edit { prefs ->
            val current = DailyFocusCountersCodec.decode(prefs[Keys.dailyFocusCounters])
            val updated = current.recordLaunch(key, nowMillis, day)
            prefs[Keys.dailyFocusCounters] = DailyFocusCountersCodec.encode(updated)
        }
    }

    internal suspend fun recordMindfulSkip(day: String, nowMillis: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            val current = DailyFocusCountersCodec.decode(prefs[Keys.dailyFocusCounters])
            val updated = current.recordSkip(day, nowMillis)
            prefs[Keys.dailyFocusCounters] = DailyFocusCountersCodec.encode(updated)
        }
    }

    internal suspend fun removePackage(packageRemoval: RemovedPackage) {
        dataStore.edit { prefs ->
            val settings = prefs.toSettings()
            val cleaned = packageRemoval.clean(settings)
            if (cleaned != settings) prefs.write(cleaned)
            val counts = DrawerApps.decodeLaunchCounts(prefs[Keys.launchCounts])
            val history = SuggestedApps.decode(prefs[Keys.launchHistory])
            if (counts.keys.any(packageRemoval::owns)) {
                prefs[Keys.launchCounts] = DrawerApps.encodeLaunchCounts(counts.filterKeys { !packageRemoval.owns(it) })
            }
            if (history.keys.any(packageRemoval::owns)) {
                prefs[Keys.launchHistory] = SuggestedApps.encode(history.filterKeys { !packageRemoval.owns(it) })
            }
            val rawDaily = prefs[Keys.dailyFocusCounters]
            if (rawDaily != null) {
                val decoded = DailyFocusCountersCodec.decode(rawDaily)
                val pruned = decoded.withoutPackage(packageRemoval)
                if (pruned != decoded) prefs[Keys.dailyFocusCounters] = DailyFocusCountersCodec.encode(pruned)
            }
        }
    }

    suspend fun recordLaunch(key: String) {
        if (key.isBlank()) return
        dataStore.edit { prefs ->
            val current = DrawerApps.decodeLaunchCounts(prefs[Keys.launchCounts])
            val updated = DrawerApps.increment(current, key)
            prefs[Keys.launchCounts] = DrawerApps.encodeLaunchCounts(updated)
            val history = SuggestedApps.record(SuggestedApps.decode(prefs[Keys.launchHistory]), key, System.currentTimeMillis())
            prefs[Keys.launchHistory] = SuggestedApps.encode(history)
        }
    }

    suspend fun setLaunchCounts(counts: Map<String, Int>) {
        dataStore.edit { prefs ->
            val encoded = DrawerApps.encodeLaunchCounts(counts)
            if (encoded.isEmpty()) {
                prefs.remove(Keys.launchCounts)
                prefs.remove(Keys.launchHistory)
            } else prefs[Keys.launchCounts] = encoded
        }
    }

    suspend fun savePreset(preset: StylePreset) {
        if (preset.builtIn) return
        val normalized = preset.normalized()
        dataStore.edit { prefs ->
            val existing = BackupCodec.decodePresetList(prefs[Keys.stylePresets])
            val updated = existing.filterNot { it.id == normalized.id } + normalized
            prefs[Keys.stylePresets] = BackupCodec.encodePresetList(updated)
        }
    }

    suspend fun renamePreset(id: String, name: String) {
        val trimmed = name.trim().take(StylePreset.MAX_NAME_LENGTH)
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            val existing = BackupCodec.decodePresetList(prefs[Keys.stylePresets])
            val updated = existing.map { if (it.id == id) it.copy(name = trimmed).normalized() else it }
            prefs[Keys.stylePresets] = BackupCodec.encodePresetList(updated)
        }
    }

    suspend fun deletePreset(id: String) {
        dataStore.edit { prefs ->
            val existing = BackupCodec.decodePresetList(prefs[Keys.stylePresets])
            val updated = existing.filterNot { it.id == id }
            if (updated.isEmpty()) prefs.remove(Keys.stylePresets)
            else prefs[Keys.stylePresets] = BackupCodec.encodePresetList(updated)
        }
    }

    /** Atomically writes [settings] and, when provided, [launchCounts] and [presets] in one edit. */
    suspend fun restoreSnapshot(
        settings: LauncherSettings,
        launchCounts: Map<String, Int>? = null,
        presets: List<StylePreset>? = null,
    ) {
        dataStore.edit { prefs ->
            prefs.write(settings.normalized())
            if (launchCounts != null) {
                val encoded = DrawerApps.encodeLaunchCounts(launchCounts)
                if (encoded.isEmpty()) prefs.remove(Keys.launchCounts) else prefs[Keys.launchCounts] = encoded
            }
            if (presets != null) {
                val cleaned = presets.filterNot { it.builtIn }.map { it.normalized() }
                if (cleaned.isEmpty()) prefs.remove(Keys.stylePresets)
                else prefs[Keys.stylePresets] = BackupCodec.encodePresetList(cleaned)
            }
        }
    }
}

internal object Keys {
    const val SCHEMA_VERSION = 2

    val schemaVersion = intPreferencesKey("schema_version")
    val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
    val layoutMode = stringPreferencesKey("layout_mode")
    val style = stringPreferencesKey("style")
    val themeMode = stringPreferencesKey("theme_mode")
    val density = stringPreferencesKey("density")
    val iconScale = floatPreferencesKey("icon_scale")
    val textScale = floatPreferencesKey("text_scale")
    val homeBackdrop = stringPreferencesKey("home_backdrop")
    val wallpaperDim = floatPreferencesKey("wallpaper_dim")
    val hideStatusBar = booleanPreferencesKey("hide_status_bar")
    val allowHomeRotation = booleanPreferencesKey("allow_home_rotation")
    val contrastBoost = booleanPreferencesKey("contrast_boost")
    val reduceTransparency = booleanPreferencesKey("reduce_transparency")
    val reduceMotion = booleanPreferencesKey("reduce_motion")
    val lockHomeLayout = booleanPreferencesKey("lock_home_layout")
    val hapticsEnabled = booleanPreferencesKey("haptics_enabled")
    val offlineMode = booleanPreferencesKey("offline_mode")
    val drawerHiddenSection = booleanPreferencesKey("drawer_hidden_section")
    val webSearchHandoff = booleanPreferencesKey("web_search_handoff")
    val searchApps = booleanPreferencesKey("search_apps")
    val searchShortcuts = booleanPreferencesKey("search_shortcuts")
    val searchSystemSettings = booleanPreferencesKey("search_systemSettings")
    val searchContacts = booleanPreferencesKey("search_contacts")
    val searchCalculator = booleanPreferencesKey("search_calculator")
    val searchAutoKeyboard = booleanPreferencesKey("search_autoKeyboard")
    val searchAutoLaunchSingleMatch = booleanPreferencesKey("search_autoLaunchSingleMatch")
    val searchWebEngine = stringPreferencesKey("search_web_engine")
    val searchWebCustomUrl = stringPreferencesKey("search_web_custom_url")
    val focus = stringPreferencesKey("focus_tools")
    val dailyFocusCounters = stringPreferencesKey("daily_focus_counters")
    val hiddenApps = stringPreferencesKey("hidden_apps")
    val appOverrides = stringPreferencesKey("app_overrides")
    val pinnedShortcuts = stringPreferencesKey("pinned_shortcuts")

    // Appearance overrides persist independently of the selected base style.
    val appearanceBlurEnabled = booleanPreferencesKey("appearance_blur_enabled")
    val appearanceBlurStrength = stringPreferencesKey("appearance_blur_strength")
    val glassIconFrame = booleanPreferencesKey("appearance_glass_icon_frame")
    val appearanceIconTreatment = stringPreferencesKey("appearance_icon_treatment")
    val appearanceIconShape = stringPreferencesKey("appearance_icon_shape")
    val appearanceDockSurface = stringPreferencesKey("appearance_dock_surface")
    val appearanceSearchSurface = stringPreferencesKey("appearance_search_surface")
    val appearanceShowDock = booleanPreferencesKey("appearance_show_dock")
    val appearanceShowDockLabels = booleanPreferencesKey("appearance_show_dock_labels")
    val appearanceDockPosition = stringPreferencesKey("appearance_dock_position")
    val appearanceBottomBarOrder = stringPreferencesKey("appearance_bottom_bar_order")
    val appearanceDockMaxIcons = intPreferencesKey("appearance_dock_max_icons")
    val appearanceShowSearchBar = booleanPreferencesKey("appearance_show_search_bar")
    val appearanceSearchBarPosition = stringPreferencesKey("appearance_search_bar_position")
    val appearanceSearchBarCorner = stringPreferencesKey("appearance_search_bar_corner")
    val appearanceDrawerIconScale = floatPreferencesKey("appearance_drawer_icon_scale")
    val appearanceShowDrawerLabels = booleanPreferencesKey("appearance_show_drawer_labels")
    val appearanceDrawerBackgroundOpacity = floatPreferencesKey("appearance_drawer_background_opacity")
    val appearanceLabelColor = stringPreferencesKey("appearance_label_color")
    val appearanceLabelShadow = booleanPreferencesKey("appearance_label_shadow")
    val appearanceHomeTextOnly = booleanPreferencesKey("appearance_home_text_only")
    val appearanceFont = stringPreferencesKey("appearance_font")
    val appearanceAccentColor = stringPreferencesKey("appearance_accent_color")
    val appearanceDockBackgroundOpacity = floatPreferencesKey("appearance_dock_background_opacity")
    val appearanceDockCornerRadiusDp = intPreferencesKey("appearance_dock_corner_radius_dp")
    val appearanceDockIconScale = floatPreferencesKey("appearance_dock_icon_scale")
    val appearanceIconPack = stringPreferencesKey("appearance_icon_pack")
    val appearanceIconPackMaskUnsupported = booleanPreferencesKey("appearance_icon_pack_mask_unsupported")
    val appearanceShowNotificationDots = booleanPreferencesKey("appearance_show_notification_dots")
    val appearanceShowNotificationCount = booleanPreferencesKey("appearance_show_notification_count")
    val appearanceFolderDefaultColor = stringPreferencesKey("appearance_folder_default_color")
    val appearanceFolderDefaultPreview = stringPreferencesKey("appearance_folder_default_preview")
    val appearanceFolderDefaultLabel = stringPreferencesKey("appearance_folder_default_label")
    val appearanceSynthesizeMonochrome = booleanPreferencesKey("appearance_synthesize_monochrome_icons")
    val appearanceShowNotificationPreviews = booleanPreferencesKey("appearance_show_notification_previews")
    val appearanceIconTintedDots = booleanPreferencesKey("appearance_icon_tinted_dots")

    // Home screen gestures.
    val gestureDoubleTap = stringPreferencesKey("gesture_double_tap")
    val gestureSwipeDown = stringPreferencesKey("gesture_swipe_down")
    val gestureSwipeUp = stringPreferencesKey("gesture_swipe_up")
    val gestureVerticalSwipeLeft = stringPreferencesKey("gesture_vertical_swipe_left")
    val gestureVerticalSwipeRight = stringPreferencesKey("gesture_vertical_swipe_right")

    // App drawer options, local launch counts, and saved style presets.
    val drawerLayout = stringPreferencesKey("drawer_layout")
    val drawerColumns = intPreferencesKey("drawer_columns")
    val drawerSort = stringPreferencesKey("drawer_sort")
    val drawerSearchPosition = stringPreferencesKey("drawer_search_position")
    val drawerShowPrivateSpace = booleanPreferencesKey("drawer_show_private_space")
    val drawerShowSuggestions = booleanPreferencesKey("drawer_show_suggestions")
    val launchCounts = stringPreferencesKey("launch_counts")
    val launchHistory = stringPreferencesKey("launch_history")
    val stylePresets = stringPreferencesKey("style_presets")

    // Grid and vertical layout state are stored under separate, prefixed keys.
    val gridColumns = intPreferencesKey("grid_columns")
    val gridRows = intPreferencesKey("grid_rows")
    val gridShowLabels = booleanPreferencesKey("grid_show_labels")
    val gridScrollWallpaper = booleanPreferencesKey("grid_scroll_wallpaper")
    val gridPinned = stringPreferencesKey("grid_pinned")
    val gridDock = stringPreferencesKey("grid_dock")
    val gridCells = stringPreferencesKey("grid_cells")
    val gridFolders = stringPreferencesKey("grid_folders")
    val gridConfigured = booleanPreferencesKey("grid_configured")
    val gridAddNewApps = booleanPreferencesKey("grid_add_new_apps")
    val gridDefaultPage = intPreferencesKey("grid_default_page")
    val gridKeptPages = stringSetPreferencesKey("grid_kept_pages")

    val verticalShowIcons = booleanPreferencesKey("vertical_show_icons")
    val verticalShowIconsInMinimal = booleanPreferencesKey("vertical_show_icons_in_minimal")
    val verticalListPosition = stringPreferencesKey("vertical_list_position")
    val verticalTextAlignment = stringPreferencesKey("vertical_text_alignment")
    val verticalScrubberSide = stringPreferencesKey("vertical_scrubber_side")
    val verticalScrubberSearchAnchor = booleanPreferencesKey("vertical_scrubber_search_anchor")
    val verticalFloatingSearchButton = booleanPreferencesKey("vertical_floating_search_button")
    val verticalScrubberAutoHide = booleanPreferencesKey("vertical_scrubber_auto_hide")
    val verticalSwipeAppActions = booleanPreferencesKey("vertical_swipe_app_actions")
    val verticalFolderStyle = stringPreferencesKey("vertical_folder_style")
    val verticalFavorites = stringPreferencesKey("vertical_favorites")
    val verticalFolders = stringPreferencesKey("vertical_folders")
    val verticalConfigured = booleanPreferencesKey("vertical_configured")
    val verticalShowWidgets = booleanPreferencesKey("vertical_show_widgets")
    val verticalShowMedia = booleanPreferencesKey("vertical_show_media")
    val atAGlanceShowMedia = booleanPreferencesKey("at_a_glance_show_media")
    val verticalClockVisible = booleanPreferencesKey("vertical_clock_visible")
    val verticalClockFormat = stringPreferencesKey("vertical_clock_format")
    val verticalClockShowDate = booleanPreferencesKey("vertical_clock_show_date")
    val verticalClockShowSeconds = booleanPreferencesKey("vertical_clock_show_seconds")
    val verticalClockSize = stringPreferencesKey("vertical_clock_size")
    val verticalClockCollapsible = booleanPreferencesKey("vertical_clock_collapsible")
    val verticalClockCollapsed = booleanPreferencesKey("vertical_clock_collapsed")
    val verticalClockShowEvent = booleanPreferencesKey("vertical_clock_show_event")
    val verticalClockShowAlarm = booleanPreferencesKey("vertical_clock_show_alarm")
    val verticalClockShowBattery = booleanPreferencesKey("vertical_clock_show_battery")

    val atAGlanceDateFormat = stringPreferencesKey("at_a_glance_date_format")
    val atAGlanceShowAlarm = booleanPreferencesKey("at_a_glance_show_alarm")
    val atAGlanceShowCalendarEvents = booleanPreferencesKey("at_a_glance_show_calendar_events")
    val atAGlanceShowBattery = booleanPreferencesKey("at_a_glance_show_battery")
    val atAGlanceTapOpensCalendar = booleanPreferencesKey("at_a_glance_tap_opens_calendar")
}

private const val LIST_SEPARATOR = "\n"

internal fun encodeList(list: List<String>): String = list.joinToString(LIST_SEPARATOR)

internal fun decodeList(value: String?): List<String> =
    value?.split(LIST_SEPARATOR)?.filter { it.isNotEmpty() }.orEmpty()

private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E {
    val stored = this[key] ?: return default
    return enumValues<E>().firstOrNull { it.name == stored } ?: default
}

internal fun Preferences.toSettings(): LauncherSettings {
    val defaults = LauncherSettings()
    val appearanceDefaults = AppearanceSettings()
    val gestureDefaults = GestureSettings()
    val drawerDefaults = DrawerSettings()
    val gridDefaults = GridLayoutState()
    val verticalDefaults = VerticalLayoutState()
    val clockDefaults = verticalDefaults.clock
    val glanceDefaults = AtAGlanceSettings()
    val storedIconScale = this[Keys.iconScale]
    val storedGridShowLabels = this[Keys.gridShowLabels]
    val storedSearchPosition = this[Keys.appearanceSearchBarPosition]
    val searchBarPosition = if (storedSearchPosition != null) {
        enumValues<SearchBarPosition>().firstOrNull { it.name == storedSearchPosition } ?: appearanceDefaults.searchBarPosition
    } else {
        when (this[Keys.appearanceShowSearchBar]) {
            false -> SearchBarPosition.HIDDEN
            true, null -> appearanceDefaults.searchBarPosition
        }
    }
    val rawDockOpacity = this[Keys.appearanceDockBackgroundOpacity]
    val rawDockCorner = this[Keys.appearanceDockCornerRadiusDp]
    val rawDrawerOpacity = this[Keys.appearanceDrawerBackgroundOpacity]
    val rawDrawerLayout = this[Keys.drawerLayout]
    val storedDockScale = this[Keys.appearanceDockIconScale]
    val dockIconScale = if ((this[Keys.schemaVersion] ?: 0) < 2) {
        migrateDockIconScale(storedDockScale, storedIconScale ?: defaults.iconScale)
    } else {
        storedDockScale ?: appearanceDefaults.dockIconScale
    }
    return LauncherSettings(
        onboardingCompleted = this[Keys.onboardingCompleted] ?: defaults.onboardingCompleted,
        layoutMode = enum(Keys.layoutMode, defaults.layoutMode),
        style = enum(Keys.style, defaults.style),
        themeMode = enum(Keys.themeMode, defaults.themeMode),
        density = enum(Keys.density, defaults.density),
        iconScale = storedIconScale ?: defaults.iconScale,
        textScale = this[Keys.textScale] ?: defaults.textScale,
        homeBackdrop = HomeBackdrop.find(this[Keys.homeBackdrop]),
        wallpaperDim = this[Keys.wallpaperDim] ?: defaults.wallpaperDim,
        hideStatusBar = this[Keys.hideStatusBar] ?: defaults.hideStatusBar,
        allowHomeRotation = this[Keys.allowHomeRotation] ?: defaults.allowHomeRotation,
        contrastBoost = this[Keys.contrastBoost] ?: defaults.contrastBoost,
        reduceTransparency = this[Keys.reduceTransparency] ?: defaults.reduceTransparency,
        reduceMotion = this[Keys.reduceMotion] ?: defaults.reduceMotion,
        lockHomeLayout = this[Keys.lockHomeLayout] ?: defaults.lockHomeLayout,
        hapticsEnabled = this[Keys.hapticsEnabled] ?: defaults.hapticsEnabled,
        offlineMode = this[Keys.offlineMode] ?: defaults.offlineMode,
        drawerHiddenSection = this[Keys.drawerHiddenSection] ?: defaults.drawerHiddenSection,
        webSearchHandoff = this[Keys.webSearchHandoff] ?: defaults.webSearchHandoff,
        search = SearchSettings(
            apps = this[Keys.searchApps] ?: defaults.search.apps,
            shortcuts = this[Keys.searchShortcuts] ?: defaults.search.shortcuts,
            systemSettings = this[Keys.searchSystemSettings] ?: defaults.search.systemSettings,
            contacts = this[Keys.searchContacts] ?: defaults.search.contacts,
            calculator = this[Keys.searchCalculator] ?: defaults.search.calculator,
            autoKeyboard = this[Keys.searchAutoKeyboard] ?: defaults.search.autoKeyboard,
            autoLaunchSingleMatch = this[Keys.searchAutoLaunchSingleMatch] ?: defaults.search.autoLaunchSingleMatch,
            webSearchEngine = enumValues<WebSearchEngine>().firstOrNull { it.name == this[Keys.searchWebEngine] }
                ?: defaults.search.webSearchEngine,
            webSearchCustomUrl = this[Keys.searchWebCustomUrl] ?: defaults.search.webSearchCustomUrl,
        ),
        hiddenApps = decodeList(this[Keys.hiddenApps]),
        focus = FocusCodec.decode(this[Keys.focus]),
        appOverrides = AppOverrideCodec.decode(this[Keys.appOverrides]),
        pinnedShortcuts = PinnedShortcutCodec.decode(this[Keys.pinnedShortcuts]),
        appearance = AppearanceSettings(
            blurEnabled = this[Keys.appearanceBlurEnabled],
            blurStrength = enum(Keys.appearanceBlurStrength, appearanceDefaults.blurStrength),
            glassIconFrame = this[Keys.glassIconFrame] ?: appearanceDefaults.glassIconFrame,
            iconTreatment = enum(Keys.appearanceIconTreatment, appearanceDefaults.iconTreatment),
            iconShape = enum(Keys.appearanceIconShape, appearanceDefaults.iconShape),
            dockSurface = enum(Keys.appearanceDockSurface, appearanceDefaults.dockSurface),
            searchSurface = enum(Keys.appearanceSearchSurface, appearanceDefaults.searchSurface),
            showDock = this[Keys.appearanceShowDock] ?: appearanceDefaults.showDock,
            showDockLabels = this[Keys.appearanceShowDockLabels] ?: appearanceDefaults.showDockLabels,
            dockPosition = enum(Keys.appearanceDockPosition, appearanceDefaults.dockPosition),
            bottomBarOrder = enum(Keys.appearanceBottomBarOrder, appearanceDefaults.bottomBarOrder),
            dockMaxIcons = this[Keys.appearanceDockMaxIcons] ?: appearanceDefaults.dockMaxIcons,
            searchBarPosition = searchBarPosition,
            searchBarCorner = enum(Keys.appearanceSearchBarCorner, appearanceDefaults.searchBarCorner),
            drawerIconScale = this[Keys.appearanceDrawerIconScale] ?: storedIconScale ?: appearanceDefaults.drawerIconScale,
            showDrawerLabels = this[Keys.appearanceShowDrawerLabels] ?: storedGridShowLabels ?: appearanceDefaults.showDrawerLabels,
            drawerBackgroundOpacity = rawDrawerOpacity?.takeIf { it >= 0f },
            labelColor = enum(Keys.appearanceLabelColor, appearanceDefaults.labelColor),
            labelShadow = this[Keys.appearanceLabelShadow] ?: appearanceDefaults.labelShadow,
            homeTextOnly = this[Keys.appearanceHomeTextOnly] ?: appearanceDefaults.homeTextOnly,
            font = enum(Keys.appearanceFont, appearanceDefaults.font),
            accentColor = enum(Keys.appearanceAccentColor, appearanceDefaults.accentColor),
            dockBackgroundOpacity = rawDockOpacity?.takeIf { it >= 0f },
            dockCornerRadiusDp = rawDockCorner?.takeIf { it >= 0 },
            dockIconScale = dockIconScale,
            iconPackPackage = this[Keys.appearanceIconPack]?.trim()?.takeIf { it.isNotEmpty() },
            iconPackMaskUnsupported = this[Keys.appearanceIconPackMaskUnsupported] ?: appearanceDefaults.iconPackMaskUnsupported,
            showNotificationDots = this[Keys.appearanceShowNotificationDots] ?: appearanceDefaults.showNotificationDots,
            showNotificationCount = this[Keys.appearanceShowNotificationCount] ?: appearanceDefaults.showNotificationCount,
            defaultFolderAppearance = FolderAppearance.decode(
                this[Keys.appearanceFolderDefaultColor],
                this[Keys.appearanceFolderDefaultPreview],
                this[Keys.appearanceFolderDefaultLabel],
            ),
            synthesizeMonochromeIcons = this[Keys.appearanceSynthesizeMonochrome] ?: appearanceDefaults.synthesizeMonochromeIcons,
            showNotificationPreviews = this[Keys.appearanceShowNotificationPreviews] ?: appearanceDefaults.showNotificationPreviews,
            iconTintedDots = this[Keys.appearanceIconTintedDots] ?: appearanceDefaults.iconTintedDots,
        ),
        gestures = GestureSettings(
            doubleTap = enum(Keys.gestureDoubleTap, gestureDefaults.doubleTap),
            swipeDown = enum(Keys.gestureSwipeDown, gestureDefaults.swipeDown),
            swipeUp = enum(Keys.gestureSwipeUp, gestureDefaults.swipeUp),
            verticalSwipeLeft = enum(Keys.gestureVerticalSwipeLeft, gestureDefaults.verticalSwipeLeft),
            verticalSwipeRight = enum(Keys.gestureVerticalSwipeRight, gestureDefaults.verticalSwipeRight),
        ),
        drawer = DrawerSettings(
            layout = rawDrawerLayout?.let { name -> DrawerLayout.entries.firstOrNull { it.name == name } },
            columns = this[Keys.drawerColumns] ?: drawerDefaults.columns,
            sort = enum(Keys.drawerSort, drawerDefaults.sort),
            searchPosition = enum(Keys.drawerSearchPosition, drawerDefaults.searchPosition),
            showPrivateSpace = this[Keys.drawerShowPrivateSpace] ?: drawerDefaults.showPrivateSpace,
            showSuggestions = this[Keys.drawerShowSuggestions],
        ),
        grid = GridLayoutState(
            columns = this[Keys.gridColumns] ?: gridDefaults.columns,
            rows = this[Keys.gridRows] ?: gridDefaults.rows,
            showLabels = this[Keys.gridShowLabels] ?: gridDefaults.showLabels,
            scrollWallpaper = this[Keys.gridScrollWallpaper],
            pinned = decodeList(this[Keys.gridPinned]),
            dock = decodeList(this[Keys.gridDock]),
            cells = ClassicPlacement.decode(this[Keys.gridCells]),
            folders = FolderCodec.decode(this[Keys.gridFolders]),
            configured = this[Keys.gridConfigured] ?: gridDefaults.configured,
            addNewApps = this[Keys.gridAddNewApps] ?: gridDefaults.addNewApps,
            defaultPage = this[Keys.gridDefaultPage] ?: gridDefaults.defaultPage,
            keptPages = this[Keys.gridKeptPages].orEmpty().mapNotNullTo(mutableSetOf(), String::toIntOrNull),
        ),
        vertical = VerticalLayoutState(
            showIcons = this[Keys.verticalShowIcons] ?: verticalDefaults.showIcons,
            showIconsInMinimal = this[Keys.verticalShowIconsInMinimal] ?: verticalDefaults.showIconsInMinimal,
            listPosition = enum(Keys.verticalListPosition, verticalDefaults.listPosition),
            textAlignment = enum(Keys.verticalTextAlignment, verticalDefaults.textAlignment),
            scrubberSide = enum(Keys.verticalScrubberSide, verticalDefaults.scrubberSide),
            scrubberSearchAnchor = this[Keys.verticalScrubberSearchAnchor] ?: verticalDefaults.scrubberSearchAnchor,
            floatingSearchButton = this[Keys.verticalFloatingSearchButton] ?: verticalDefaults.floatingSearchButton,
            scrubberAutoHide = this[Keys.verticalScrubberAutoHide] ?: verticalDefaults.scrubberAutoHide,
            swipeAppActions = this[Keys.verticalSwipeAppActions] ?: verticalDefaults.swipeAppActions,
            folderStyle = enum(Keys.verticalFolderStyle, verticalDefaults.folderStyle),
            favorites = decodeList(this[Keys.verticalFavorites]),
            folders = FolderCodec.decode(this[Keys.verticalFolders]),
            configured = this[Keys.verticalConfigured] ?: verticalDefaults.configured,
            showWidgets = this[Keys.verticalShowWidgets] ?: verticalDefaults.showWidgets,
            showMedia = this[Keys.verticalShowMedia] ?: verticalDefaults.showMedia,
            clock = VerticalClockSettings(
                visible = this[Keys.verticalClockVisible] ?: clockDefaults.visible,
                format = enum(Keys.verticalClockFormat, clockDefaults.format),
                showDate = this[Keys.verticalClockShowDate] ?: clockDefaults.showDate,
                showSeconds = this[Keys.verticalClockShowSeconds] ?: clockDefaults.showSeconds,
                size = enum(Keys.verticalClockSize, clockDefaults.size),
                collapsible = this[Keys.verticalClockCollapsible] ?: clockDefaults.collapsible,
                collapsed = this[Keys.verticalClockCollapsed] ?: clockDefaults.collapsed,
                showEvent = this[Keys.verticalClockShowEvent] ?: clockDefaults.showEvent,
                showAlarm = this[Keys.verticalClockShowAlarm] ?: clockDefaults.showAlarm,
                showBattery = this[Keys.verticalClockShowBattery] ?: clockDefaults.showBattery,
            ),
        ),
        atAGlance = AtAGlanceSettings(
            dateFormat = enum(Keys.atAGlanceDateFormat, glanceDefaults.dateFormat),
            showAlarm = this[Keys.atAGlanceShowAlarm] ?: glanceDefaults.showAlarm,
            showCalendarEvents = this[Keys.atAGlanceShowCalendarEvents] ?: glanceDefaults.showCalendarEvents,
            showBattery = this[Keys.atAGlanceShowBattery] ?: glanceDefaults.showBattery,
            tapOpensCalendar = this[Keys.atAGlanceTapOpensCalendar] ?: glanceDefaults.tapOpensCalendar,
            showMedia = this[Keys.atAGlanceShowMedia] ?: glanceDefaults.showMedia,
        ),
    ).normalized()
}

internal fun androidx.datastore.preferences.core.MutablePreferences.write(settings: LauncherSettings) {
    this[Keys.schemaVersion] = Keys.SCHEMA_VERSION
    this[Keys.onboardingCompleted] = settings.onboardingCompleted
    this[Keys.layoutMode] = settings.layoutMode.name
    this[Keys.style] = settings.style.name
    this[Keys.themeMode] = settings.themeMode.name
    this[Keys.density] = settings.density.name
    this[Keys.iconScale] = settings.iconScale
    this[Keys.textScale] = settings.textScale
    this[Keys.wallpaperDim] = settings.wallpaperDim
    if (settings.homeBackdrop == null) remove(Keys.homeBackdrop) else this[Keys.homeBackdrop] = settings.homeBackdrop.id
    this[Keys.hideStatusBar] = settings.hideStatusBar
    this[Keys.allowHomeRotation] = settings.allowHomeRotation
    this[Keys.contrastBoost] = settings.contrastBoost
    this[Keys.reduceTransparency] = settings.reduceTransparency
    this[Keys.reduceMotion] = settings.reduceMotion
    this[Keys.lockHomeLayout] = settings.lockHomeLayout
    this[Keys.hapticsEnabled] = settings.hapticsEnabled
    this[Keys.offlineMode] = settings.offlineMode
    this[Keys.drawerHiddenSection] = settings.drawerHiddenSection
    this[Keys.webSearchHandoff] = settings.webSearchHandoff
    this[Keys.searchApps] = settings.search.apps
    this[Keys.searchShortcuts] = settings.search.shortcuts
    this[Keys.searchSystemSettings] = settings.search.systemSettings
    this[Keys.searchContacts] = settings.search.contacts
    this[Keys.searchCalculator] = settings.search.calculator
    this[Keys.searchAutoKeyboard] = settings.search.autoKeyboard
    this[Keys.searchAutoLaunchSingleMatch] = settings.search.autoLaunchSingleMatch
    this[Keys.searchWebEngine] = settings.search.webSearchEngine.name
    this[Keys.searchWebCustomUrl] = settings.search.webSearchCustomUrl
    this[Keys.focus] = FocusCodec.encode(settings.focus).toString()
    this[Keys.hiddenApps] = encodeList(settings.hiddenApps)
    val encodedOverrides = AppOverrideCodec.encode(settings.appOverrides)
    if (encodedOverrides.isNotEmpty()) this[Keys.appOverrides] = encodedOverrides
    else this.remove(Keys.appOverrides)
    val encodedShortcuts = PinnedShortcutCodec.encode(settings.pinnedShortcuts)
    if (encodedShortcuts.isNotEmpty()) this[Keys.pinnedShortcuts] = encodedShortcuts
    else this.remove(Keys.pinnedShortcuts)

    settings.appearance.blurEnabled?.let { this[Keys.appearanceBlurEnabled] = it }
        ?: remove(Keys.appearanceBlurEnabled)
    this[Keys.appearanceBlurStrength] = settings.appearance.blurStrength.name
    this[Keys.glassIconFrame] = settings.appearance.glassIconFrame
    this[Keys.appearanceIconTreatment] = settings.appearance.iconTreatment.name
    this[Keys.appearanceIconShape] = settings.appearance.iconShape.name
    this[Keys.appearanceDockSurface] = settings.appearance.dockSurface.name
    this[Keys.appearanceSearchSurface] = settings.appearance.searchSurface.name
    this[Keys.appearanceShowDock] = settings.appearance.showDock
    this[Keys.appearanceShowDockLabels] = settings.appearance.showDockLabels
    this[Keys.appearanceDockPosition] = settings.appearance.dockPosition.name
    this[Keys.appearanceBottomBarOrder] = settings.appearance.bottomBarOrder.name
    this[Keys.appearanceDockMaxIcons] = settings.appearance.dockMaxIcons
    this[Keys.appearanceShowSearchBar] = settings.appearance.showSearchBar
    this[Keys.appearanceSearchBarPosition] = settings.appearance.searchBarPosition.name
    this[Keys.appearanceSearchBarCorner] = settings.appearance.searchBarCorner.name
    this[Keys.appearanceDrawerIconScale] = settings.appearance.drawerIconScale
    this[Keys.appearanceShowDrawerLabels] = settings.appearance.showDrawerLabels
    val drawerOpacity = settings.appearance.drawerBackgroundOpacity
    if (drawerOpacity != null) this[Keys.appearanceDrawerBackgroundOpacity] = drawerOpacity
    else this.remove(Keys.appearanceDrawerBackgroundOpacity)
    this[Keys.appearanceLabelColor] = settings.appearance.labelColor.name
    this[Keys.appearanceLabelShadow] = settings.appearance.labelShadow
    this[Keys.appearanceHomeTextOnly] = settings.appearance.homeTextOnly
    this[Keys.appearanceFont] = settings.appearance.font.name
    this[Keys.appearanceAccentColor] = settings.appearance.accentColor.name
    val dockOpacity = settings.appearance.dockBackgroundOpacity
    if (dockOpacity != null) this[Keys.appearanceDockBackgroundOpacity] = dockOpacity
    else this.remove(Keys.appearanceDockBackgroundOpacity)
    val dockCorner = settings.appearance.dockCornerRadiusDp
    if (dockCorner != null) this[Keys.appearanceDockCornerRadiusDp] = dockCorner
    else this.remove(Keys.appearanceDockCornerRadiusDp)
    this[Keys.appearanceDockIconScale] = settings.appearance.dockIconScale
    val iconPack = settings.appearance.iconPackPackage
    if (iconPack != null) this[Keys.appearanceIconPack] = iconPack
    else this.remove(Keys.appearanceIconPack)
    this[Keys.appearanceIconPackMaskUnsupported] = settings.appearance.iconPackMaskUnsupported
    this[Keys.appearanceShowNotificationDots] = settings.appearance.showNotificationDots
    this[Keys.appearanceShowNotificationCount] = settings.appearance.showNotificationCount
    this[Keys.appearanceFolderDefaultColor] = settings.appearance.defaultFolderAppearance.color.name
    this[Keys.appearanceFolderDefaultPreview] = settings.appearance.defaultFolderAppearance.preview.name
    this[Keys.appearanceFolderDefaultLabel] = settings.appearance.defaultFolderAppearance.label.name
    this[Keys.appearanceSynthesizeMonochrome] = settings.appearance.synthesizeMonochromeIcons
    this[Keys.appearanceShowNotificationPreviews] = settings.appearance.showNotificationPreviews
    this[Keys.appearanceIconTintedDots] = settings.appearance.iconTintedDots

    this[Keys.gestureDoubleTap] = settings.gestures.doubleTap.name
    this[Keys.gestureSwipeDown] = settings.gestures.swipeDown.name
    this[Keys.gestureSwipeUp] = settings.gestures.swipeUp.name
    this[Keys.gestureVerticalSwipeLeft] = settings.gestures.verticalSwipeLeft.name
    this[Keys.gestureVerticalSwipeRight] = settings.gestures.verticalSwipeRight.name

    val drawerLayout = settings.drawer.layout
    if (drawerLayout != null) this[Keys.drawerLayout] = drawerLayout.name
    else this.remove(Keys.drawerLayout)
    this[Keys.drawerColumns] = settings.drawer.columns
    this[Keys.drawerSort] = settings.drawer.sort.name
    this[Keys.drawerSearchPosition] = settings.drawer.searchPosition.name
    this[Keys.drawerShowPrivateSpace] = settings.drawer.showPrivateSpace
    val showSuggestions = settings.drawer.showSuggestions
    if (showSuggestions != null) this[Keys.drawerShowSuggestions] = showSuggestions else this.remove(Keys.drawerShowSuggestions)

    this[Keys.gridColumns] = settings.grid.columns
    this[Keys.gridRows] = settings.grid.rows
    this[Keys.gridShowLabels] = settings.grid.showLabels
    val scrollWallpaper = settings.grid.scrollWallpaper
    if (scrollWallpaper != null) this[Keys.gridScrollWallpaper] = scrollWallpaper
    else this.remove(Keys.gridScrollWallpaper)
    this[Keys.gridPinned] = encodeList(settings.grid.pinned)
    this[Keys.gridDock] = encodeList(settings.grid.dock)
    this[Keys.gridCells] = ClassicPlacement.encode(settings.grid.cells)
    val encodedFolders = FolderCodec.encode(settings.grid.folders.values)
    if (encodedFolders.isNotEmpty()) this[Keys.gridFolders] = encodedFolders
    else this.remove(Keys.gridFolders)
    this[Keys.gridConfigured] = settings.grid.configured
    this[Keys.gridAddNewApps] = settings.grid.addNewApps
    this[Keys.gridDefaultPage] = settings.grid.defaultPage
    this[Keys.gridKeptPages] = settings.grid.keptPages.mapTo(mutableSetOf(), Int::toString)

    this[Keys.verticalShowIcons] = settings.vertical.showIcons
    this[Keys.verticalShowIconsInMinimal] = settings.vertical.showIconsInMinimal
    this[Keys.verticalListPosition] = settings.vertical.listPosition.name
    this[Keys.verticalTextAlignment] = settings.vertical.textAlignment.name
    this[Keys.verticalScrubberSide] = settings.vertical.scrubberSide.name
    this[Keys.verticalScrubberSearchAnchor] = settings.vertical.scrubberSearchAnchor
    this[Keys.verticalFloatingSearchButton] = settings.vertical.floatingSearchButton
    this[Keys.verticalScrubberAutoHide] = settings.vertical.scrubberAutoHide
    this[Keys.verticalSwipeAppActions] = settings.vertical.swipeAppActions
    this[Keys.verticalFolderStyle] = settings.vertical.folderStyle.name
    this[Keys.verticalFavorites] = encodeList(settings.vertical.favorites)
    val encodedVerticalFolders = FolderCodec.encode(settings.vertical.folders.values)
    if (encodedVerticalFolders.isNotEmpty()) this[Keys.verticalFolders] = encodedVerticalFolders
    else this.remove(Keys.verticalFolders)
    this[Keys.verticalConfigured] = settings.vertical.configured
    this[Keys.verticalShowWidgets] = settings.vertical.showWidgets
    this[Keys.verticalShowMedia] = settings.vertical.showMedia
    this[Keys.verticalClockVisible] = settings.vertical.clock.visible
    this[Keys.verticalClockFormat] = settings.vertical.clock.format.name
    this[Keys.verticalClockShowDate] = settings.vertical.clock.showDate
    this[Keys.verticalClockShowSeconds] = settings.vertical.clock.showSeconds
    this[Keys.verticalClockSize] = settings.vertical.clock.size.name
    this[Keys.verticalClockCollapsible] = settings.vertical.clock.collapsible
    this[Keys.verticalClockCollapsed] = settings.vertical.clock.collapsed
    this[Keys.verticalClockShowEvent] = settings.vertical.clock.showEvent
    this[Keys.verticalClockShowAlarm] = settings.vertical.clock.showAlarm
    this[Keys.verticalClockShowBattery] = settings.vertical.clock.showBattery

    this[Keys.atAGlanceDateFormat] = settings.atAGlance.dateFormat.name
    this[Keys.atAGlanceShowAlarm] = settings.atAGlance.showAlarm
    this[Keys.atAGlanceShowCalendarEvents] = settings.atAGlance.showCalendarEvents
    this[Keys.atAGlanceShowBattery] = settings.atAGlance.showBattery
    this[Keys.atAGlanceTapOpensCalendar] = settings.atAGlance.tapOpensCalendar
    this[Keys.atAGlanceShowMedia] = settings.atAGlance.showMedia
}
