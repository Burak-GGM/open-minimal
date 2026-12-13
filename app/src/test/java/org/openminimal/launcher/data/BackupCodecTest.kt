package org.openminimal.launcher.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.widget.AtAGlanceDateFormat
import org.openminimal.launcher.widget.AtAGlanceSettings
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetPlacement

class BackupCodecTest {

    @Test
    fun focusBackupRoundTripAndInstalledFiltering() {
        val focus = FocusSettings(
            apps = mapOf("a/.A" to AppFocusOptions(10, 30, true, "2026-12-06", 2400000), "gone/.A" to AppFocusOptions(3)),
            active = true, untilEpochMillis = 1800000000000, grayscale = true,
            showHomeToggle = true, screenTimeGlance = true,
        )
        val raw = BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings(focus = focus)))
        val restored = BackupCodec.decodeBackup(raw) as BackupImportResult.Success
        assertEquals(focus, restored.settings.focus)
        val filtered = BackupCodec.decodeBackup(raw, setOf("a/.A")) as BackupImportResult.Success
        assertEquals(focus.copy(apps = focus.apps.filterKeys { it == "a/.A" }), filtered.settings.focus)
        assertTrue("gone/.A" in filtered.skippedApps)
    }

    @Test
    fun oldBackupAndMalformedFocusDefaultToOff() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        root.getJSONObject("settings").remove("focus")
        val restored = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(FocusSettings(), restored.settings.focus)
        assertEquals(FocusSettings(), FocusCodec.decode("invalid"))
    }

    @Test
    fun legacyBackupsAndPresetsConvertAbsoluteDockSizesToRelativeSizes() {
        val settings = LauncherSettings(iconScale = 1.2f)
        val preset = StylePreset.fromSettings("saved", "Saved", settings)
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings, presets = listOf(preset))))
        val appearance = root.getJSONObject("settings").getJSONObject("appearance")
        val presetAppearance = root.getJSONArray("presets").getJSONObject(0).getJSONObject("appearance")
        appearance.remove("dockToGridIconScale")
        presetAppearance.remove("dockToGridIconScale")
        appearance.put("dockIconScale", 1.0)
        presetAppearance.put("dockIconScale", 1.4)

        val restored = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(1f, restored.settings.appearance.dockIconScale, 0f)
        assertEquals(48.6f * 1.4f, 54f * 1.2f * restored.presets.single().appearance.dockIconScale, 0.001f)
    }

    @Test
    fun fullBackupRoundTripPreservesSettingsBothLayoutsWidgetsCountsAndPresets() {
        val appearance = AppearanceSettings(
            blurEnabled = false,
            blurStrength = BlurStrength.STRONG,
            glassIconFrame = false,
            iconTreatment = IconTreatment.MONOCHROME,
            iconShape = IconShape.SQUIRCLE,
            dockSurface = SurfaceStyle.SOLID,
            searchSurface = SurfaceStyle.TRANSPARENT,
            showDock = true,
            showDockLabels = true,
            dockPosition = DockPosition.TOP,
            bottomBarOrder = BottomBarOrder.SEARCH_ABOVE_DOCK,
            dockMaxIcons = 6,
            searchBarPosition = SearchBarPosition.TOP,
            searchBarCorner = SearchBarCorner.ROUNDED,
            drawerIconScale = 1.15f,
            showDrawerLabels = false,
            drawerBackgroundOpacity = 0.55f,
            labelColor = LabelColor.ACCENT,
            labelShadow = false,
            homeTextOnly = true,
            font = LauncherFont.ROUNDED,
            accentColor = AccentColor.TEAL,
            dockBackgroundOpacity = 0.75f,
            dockCornerRadiusDp = 20,
            dockIconScale = 0.9f,
            iconPackPackage = "com.example.iconpack",
            iconPackMaskUnsupported = false,
            showNotificationDots = true,
            showNotificationCount = true,
            defaultFolderAppearance = FolderAppearance(FolderColor.PRIMARY, FolderPreviewStyle.STACK, FolderLabel.HIDE),
            synthesizeMonochromeIcons = false,
            showNotificationPreviews = true,
            iconTintedDots = true,
        )
        val settings = LauncherSettings(
            onboardingCompleted = true,
            layoutMode = LayoutMode.VERTICAL,
            style = LauncherStyle.GLASS,
            themeMode = ThemeMode.DARK,
            density = Density.SPACIOUS,
            iconScale = 1.2f,
            textScale = 1.1f,
            wallpaperDim = 0.35f,
            homeBackdrop = HomeBackdrop.PRISM,
            hideStatusBar = true,
            allowHomeRotation = true,
            contrastBoost = true,
            reduceTransparency = true,
            reduceMotion = true,
            lockHomeLayout = true,
            hapticsEnabled = false,
            offlineMode = true,
            webSearchHandoff = false,
            hiddenApps = listOf("com.secret/.Vault", "com.bloat/.Store"),
            appOverrides = mapOf(
                "com.one/.A" to AppOverride(label = "One Custom", icon = CustomIconRef.Pack("com.example.iconpack", "ic_one")),
                "com.two/.B" to AppOverride(label = "Two Renamed", icon = null),
            ),
            appearance = appearance,
            gestures = GestureSettings(
                doubleTap = DoubleTapAction.OPEN_NOTIFICATIONS,
                swipeDown = SwipeDownAction.OPEN_SEARCH,
                swipeUp = SwipeUpAction.OPEN_DRAWER,
                verticalSwipeLeft = HorizontalSwipeAction.OPEN_DRAWER,
                verticalSwipeRight = HorizontalSwipeAction.OPEN_SETTINGS,
            ),
            drawer = DrawerSettings(
                layout = DrawerLayout.GRID,
                columns = 6,
                sort = DrawerSort.MOST_USED,
                searchPosition = DrawerSearchPosition.TOP,
                showPrivateSpace = false,
                showSuggestions = false,
            ),
            grid = GridLayoutState(
                columns = 5,
                rows = 6,
                showLabels = false,
                pinned = listOf("com.one/.A", "folder:f1", "com.three/.C"),
                dock = listOf("com.phone/.Dialer", "com.msg/.Sms"),
                cells = mapOf(
                    "com.one/.A" to GridCell(x = 0, y = 0, page = 0),
                    "folder:f1" to GridCell(x = 3, y = 4, page = 1),
                    "com.three/.C" to GridCell(x = 1, y = 2, page = 2),
                ),
                folders = mapOf(
                    "f1" to HomeFolder(
                        id = "f1", name = "Work", apps = listOf("com.two/.B", "com.mail/.Inbox"),
                        appearance = FolderAppearance(FolderColor.TERTIARY, FolderPreviewStyle.STACK, FolderLabel.SHOW),
                    ),
                ),
                configured = true,
                addNewApps = false,
                defaultPage = 1,
                keptPages = setOf(3, 5),
                scrollWallpaper = false,
            ),
            vertical = VerticalLayoutState(
                showIcons = false,
                listPosition = ListPosition.BOTTOM,
                textAlignment = VerticalTextAlignment.END,
                scrubberSide = ScrubberSide.LEFT,
                scrubberSearchAnchor = false,
                floatingSearchButton = true,
                scrubberAutoHide = true,
                swipeAppActions = false,
                folderStyle = VerticalFolderStyle.POPUP,
                favorites = listOf("com.phone/.Dialer", "com.notes/.Main"),
                configured = true,
                showMedia = false,
            ),
            atAGlance = AtAGlanceSettings(
                dateFormat = AtAGlanceDateFormat.SHORT,
                showAlarm = false,
                showCalendarEvents = true,
                showBattery = false,
                tapOpensCalendar = false,
                showMedia = false,
            ),
        )
        val widgets = listOf(
            WidgetBackupMetadata.fromPlacement(
                WidgetPlacement(appWidgetId = 42, provider = "com.clock/.Widget", rect = CellRect(0, 0, 4, 2, page = 0)),
            ),
            WidgetBackupMetadata(provider = "com.weather/.Card", x = 1, y = 2, spanX = 3, spanY = 2, page = 1),
            WidgetBackupMetadata(
                provider = "com.calendar/.Agenda#15", x = 0, y = 3, spanX = 1, spanY = 2,
                page = VerticalWidgets.PAGE, label = "Agenda",
            ),
            WidgetBackupMetadata(provider = InternalWidget.AT_A_GLANCE.provider, x = 0, y = 0, spanX = 4, spanY = 1, page = 3),
        )
        val launchCounts = mapOf("com.one/.A" to 17, "com.phone/.Dialer" to 4)
        val savedPreset = StylePreset.fromSettings("user_1", "Frosted Night", settings)

        val json = BackupCodec.encodeBackup(
            LauncherBackupPayload(
                settings = settings,
                widgets = widgets,
                launchCounts = launchCounts,
                presets = listOf(savedPreset, StylePreset.StockAndroid),
                appVersion = "0.1.0",
                exportedAt = 1_765_000_000_000L,
            ),
        )

        val decoded = BackupCodec.decodeBackup(json, installedApps = null)
        assertTrue("Expected Success but got $decoded", decoded is BackupImportResult.Success)
        val success = decoded as BackupImportResult.Success
        assertEquals(settings, success.settings)
        assertEquals(widgets, success.widgets)
        val serializedWidgets = JSONObject(json).getJSONArray("widgets")
        assertFalse(serializedWidgets.getJSONObject(0).has("appWidgetId"))
        assertEquals("vertical", serializedWidgets.getJSONObject(2).getString("area"))
        assertEquals(launchCounts, success.launchCounts)
        assertEquals(listOf(savedPreset), success.presets)
        assertTrue(success.skippedApps.isEmpty())
    }

    @Test
    fun legacyBackupsMayOmitWidgetsOrUseOnlyTheReservedVerticalPage() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        root.remove("widgets")

        val noWidgets = BackupCodec.decodeBackup(root.toString(), installedApps = emptySet()) as BackupImportResult.Success
        assertTrue(noWidgets.widgets.isEmpty())

        val legacyWidget = JSONObject()
            .put("provider", "com.weather/.Card#15")
            .put("x", 0).put("y", 1).put("spanX", 1).put("spanY", 3)
            .put("page", VerticalWidgets.PAGE)
        root.put("widgets", JSONArray().put(legacyWidget))

        val legacy = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(
            listOf(WidgetBackupMetadata("com.weather/.Card#15", 0, 1, 1, 3, VerticalWidgets.PAGE)),
            legacy.widgets,
        )
    }

    @Test
    fun appWidgetReportMatchesExactPlacementsBeforeSuggestingMoveOrAdd() {
        val personal = "com.weather/.Card"
        val exact = WidgetPlacement(1, personal, CellRect(0, 0, 2, 1))
        val moved = WidgetPlacement(2, personal, CellRect(0, 1, 2, 1))
        val existingWork = WidgetPlacement(3, "$personal#21", CellRect(0, 2, 2, 1))
        val existingVertical = WidgetPlacement(4, personal, CellRect(0, 0, 1, 2, VerticalWidgets.PAGE))
        val needsMove = WidgetBackupMetadata(personal, 0, 1, 2, 1, page = 1)
        val needsAdd = WidgetBackupMetadata(personal, 0, 3, 2, 1)
        val otherProfile = WidgetBackupMetadata("$personal#15", 0, 2, 2, 1)
        val builtIn = WidgetBackupMetadata(InternalWidget.AT_A_GLANCE.provider, 0, 0, 4, 1)
        val saved = listOf(needsMove, needsAdd, WidgetBackupMetadata.fromPlacement(exact), otherProfile, builtIn)

        assertEquals(
            listOf(WidgetPlacementAction(needsMove, true), WidgetPlacementAction(needsAdd, false), WidgetPlacementAction(otherProfile, false)),
            appWidgetsToPlace(saved, listOf(exact, moved, existingWork, existingVertical)),
        )
    }

    @Test
    fun blurOverridesSurviveBackupsAndSharedPresets() {
        for (enabled in listOf(null, false, true)) {
            for (strength in BlurStrength.entries) {
                val appearance = AppearanceSettings(blurEnabled = enabled, blurStrength = strength)
                val settings = LauncherSettings(appearance = appearance)
                val backup = BackupCodec.decodeBackup(
                    BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings)),
                ) as BackupImportResult.Success
                assertEquals(appearance, backup.settings.appearance)
                val preset = StylePreset.fromSettings("qa", "Glass preferences", settings)
                val shared = BackupCodec.decodePreset(BackupCodec.encodePreset(preset), "imported") as PresetImportResult.Success
                assertEquals(appearance, shared.preset.appearance)
            }
        }
    }

    @Test
    fun oldBackupsWithoutBlurFieldsFollowStyleAtMediumStrength() {
        val obj = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        val appearance = obj.getJSONObject("settings").getJSONObject("appearance")
        appearance.remove("blurEnabled")
        appearance.remove("blurStrength")
        val restored = BackupCodec.decodeBackup(obj.toString()) as BackupImportResult.Success
        assertNull(restored.settings.appearance.blurEnabled)
        assertEquals(BlurStrength.MEDIUM, restored.settings.appearance.blurStrength)
    }

    @Test
    fun nullableAppearanceAndDrawerFieldsRoundTripCleanly() {
        val defaults = LauncherSettings()
        val json = BackupCodec.encodeBackup(LauncherBackupPayload(settings = defaults))
        val result = BackupCodec.decodeBackup(json) as BackupImportResult.Success
        assertEquals(defaults, result.settings)
        assertNull(result.settings.appearance.dockBackgroundOpacity)
        assertNull(result.settings.appearance.dockCornerRadiusDp)
        assertNull(result.settings.appearance.drawerBackgroundOpacity)
        assertNull(result.settings.drawer.layout)
    }

    @Test
    fun versionMismatchIsRejectedWithExactVersionReported() {
        val validJson = BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings()))
        val futureObj = JSONObject(validJson).apply { put("version", 2) }
        val futureResult = BackupCodec.decodeBackup(futureObj.toString())
        assertEquals(BackupImportResult.VersionMismatch(foundVersion = 2, supportedVersion = 1), futureResult)

        val zeroObj = JSONObject(validJson).apply { put("version", 0) }
        val zeroResult = BackupCodec.decodeBackup(zeroObj.toString())
        assertEquals(BackupImportResult.VersionMismatch(foundVersion = 0, supportedVersion = 1), zeroResult)
    }

    @Test
    fun malformedJsonWrongFormatOrMissingVersionReturnsInvalidFormat() {
        assertTrue(BackupCodec.decodeBackup("") is BackupImportResult.InvalidFormat)
        assertTrue(BackupCodec.decodeBackup("{not-json") is BackupImportResult.InvalidFormat)
        assertTrue(BackupCodec.decodeBackup("""{"format":"other","version":1,"settings":{}}""") is BackupImportResult.InvalidFormat)
        assertTrue(BackupCodec.decodeBackup("""{"format":"openminimal_backup","settings":{}}""") is BackupImportResult.InvalidFormat)

        val presetJson = BackupCodec.encodePreset(StylePreset.MinimalText)
        assertTrue(BackupCodec.decodeBackup(presetJson) is BackupImportResult.InvalidFormat)
    }

    @Test
    fun restoreSkipsUnknownAndUninstalledAppsAcrossBothLayoutsFoldersOverridesHiddenAndLaunchCounts() {
        val settings = LauncherSettings(
            onboardingCompleted = true,
            hiddenApps = listOf("com.installed/.Hidden", "com.missing/.HiddenGhost"),
            appOverrides = mapOf(
                "com.installed/.Camera" to AppOverride(label = "Cam"),
                "com.missing/.GhostOverride" to AppOverride(label = "Ghost"),
            ),
            grid = GridLayoutState(
                columns = 4,
                rows = 5,
                pinned = listOf("com.installed/.Camera", "com.missing/.OldGame", "folder:f1", "folder:f2"),
                dock = listOf("com.installed/.Phone", "com.missing/.OldBrowser"),
                cells = mapOf(
                    "com.installed/.Camera" to GridCell(0, 0, page = 0),
                    "com.missing/.OldGame" to GridCell(1, 0, page = 0),
                    "folder:f1" to GridCell(2, 3, page = 1),
                    "folder:f2" to GridCell(1, 1, page = 0),
                ),
                folders = mapOf(
                    "f1" to HomeFolder("f1", "Social", listOf("com.installed/.ChatA", "com.missing/.ChatGhost", "com.installed/.ChatB")),
                    "f2" to HomeFolder("f2", "Maps", listOf("com.installed/.Maps", "com.missing/.Transit")),
                ),
                configured = true,
            ),
            vertical = VerticalLayoutState(
                favorites = listOf("com.missing/.Notes", "com.installed/.Phone", "com.installed/.Camera"),
                configured = true,
            ),
        )
        val counts = mapOf(
            "com.installed/.Phone" to 25,
            "com.missing/.OldGame" to 99,
        )
        val json = BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings, launchCounts = counts))

        val installedOnDevice = setOf(
            "com.installed/.Camera",
            "com.installed/.Maps",
            "com.installed/.Phone",
            "com.installed/.Hidden",
            "com.installed/.ChatA",
            "com.installed/.ChatB",
        )
        val result = BackupCodec.decodeBackup(json, installedApps = installedOnDevice) as BackupImportResult.Success

        assertEquals(
            setOf(
                "com.missing/.OldGame",
                "com.missing/.OldBrowser",
                "com.missing/.Notes",
                "com.missing/.HiddenGhost",
                "com.missing/.GhostOverride",
                "com.missing/.ChatGhost",
                "com.missing/.Transit",
            ),
            result.skippedApps,
        )
        // Folder f1 keeps its 2 installed apps; folder f2 had 1 remaining installed app so it unwraps into Maps at f2's cell!
        assertEquals(listOf("com.installed/.Camera", "folder:f1", "com.installed/.Maps"), result.settings.grid.pinned)
        assertEquals(listOf("com.installed/.ChatA", "com.installed/.ChatB"), result.settings.grid.folders["f1"]?.apps)
        assertNull(result.settings.grid.folders["f2"])
        assertEquals(listOf("com.installed/.Phone"), result.settings.grid.dock)
        assertEquals(
            mapOf(
                "com.installed/.Camera" to GridCell(0, 0, page = 0),
                "folder:f1" to GridCell(2, 3, page = 1),
                "com.installed/.Maps" to GridCell(1, 1, page = 0),
            ),
            result.settings.grid.cells,
        )
        assertEquals(listOf("com.installed/.Phone", "com.installed/.Camera"), result.settings.vertical.favorites)
        assertEquals(listOf("com.installed/.Hidden"), result.settings.hiddenApps)
        assertEquals(mapOf("com.installed/.Camera" to AppOverride(label = "Cam")), result.settings.appOverrides)
        assertEquals(mapOf("com.installed/.Phone" to 25), result.launchCounts)
    }

    @Test
    fun outOfRangeValuesInEditedBackupJsonAreClampedCleanly() {
        val raw = """
            {
              "format": "openminimal_backup",
              "version": 1,
              "settings": {
                "iconScale": 9.0,
                "textScale": 0.1,
                "wallpaperDim": 4.0,
                "drawer": { "columns": 99 },
                "grid": { "columns": 1, "rows": 50 }
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decodeBackup(raw) as BackupImportResult.Success
        assertEquals(LauncherSettings.MAX_ICON_SCALE, decoded.settings.iconScale, 0f)
        assertEquals(LauncherSettings.MIN_TEXT_SCALE, decoded.settings.textScale, 0f)
        assertEquals(LauncherSettings.MAX_WALLPAPER_DIM, decoded.settings.wallpaperDim, 0f)
        assertEquals(DrawerSettings.MAX_COLUMNS, decoded.settings.drawer.columns)
        assertEquals(GridLayoutState.MIN_COLUMNS, decoded.settings.grid.columns)
        assertEquals(GridLayoutState.MAX_ROWS, decoded.settings.grid.rows)
    }

    @Test
    fun olderBackupsWithoutAtAGlanceDefaultCleanly() {
        val root = JSONObject(BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings())))
        root.getJSONObject("settings").remove("atAGlance")
        val decoded = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertEquals(AtAGlanceSettings(), decoded.settings.atAGlance)
    }

    @Test
    fun hapticsSettingRoundTripsAndOlderBackupsDefaultOn() {
        val offJson = BackupCodec.encodeBackup(LauncherBackupPayload(settings = LauncherSettings(hapticsEnabled = false)))
        val decodedOff = BackupCodec.decodeBackup(offJson) as BackupImportResult.Success
        assertFalse(decodedOff.settings.hapticsEnabled)

        val root = JSONObject(offJson)
        root.getJSONObject("settings").remove("hapticsEnabled")
        val decodedLegacy = BackupCodec.decodeBackup(root.toString()) as BackupImportResult.Success
        assertTrue(decodedLegacy.settings.hapticsEnabled)
    }

    @Test
    fun olderBackupsKeepExistingOptionsAndUseDefaultsForNewHomeOptions() {
        val raw = """
            {
              "format": "openminimal_backup",
              "version": 1,
              "settings": {
                "grid": {"columns": 5},
                "vertical": {"showWidgets": false, "clock": {"showDate": false}},
                "search": {"apps": false},
                "atAGlance": {"showAlarm": false}
              }
            }
        """.trimIndent()
        val settings = (BackupCodec.decodeBackup(raw) as BackupImportResult.Success).settings
        val defaults = LauncherSettings()

        assertFalse(settings.lockHomeLayout)
        assertEquals(defaults.grid.copy(columns = 5), settings.grid)
        assertEquals(defaults.vertical.copy(showWidgets = false, clock = defaults.vertical.clock.copy(showDate = false)), settings.vertical)
        assertEquals(defaults.search.copy(apps = false), settings.search)
        assertEquals(defaults.atAGlance.copy(showAlarm = false), settings.atAGlance)
    }

    @Test
    fun verticalNativeWidgetsRoundTripWhileVerticalAtAGlanceIsRejected() {
        val agenda = WidgetBackupMetadata(
            provider = InternalWidget.AGENDA.provider,
            x = 0,
            y = 0,
            spanX = 1,
            spanY = 2,
            page = VerticalWidgets.PAGE,
        )
        val verticalAtAGlance = WidgetBackupMetadata(
            provider = InternalWidget.AT_A_GLANCE.provider,
            x = 0,
            y = 2,
            spanX = 1,
            spanY = 1,
            page = VerticalWidgets.PAGE,
        )
        val json = BackupCodec.encodeBackup(
            LauncherBackupPayload(
                settings = LauncherSettings(),
                widgets = listOf(agenda, verticalAtAGlance),
            ),
        )
        val restored = BackupCodec.decodeBackup(json) as BackupImportResult.Success
        assertEquals(listOf(agenda), restored.widgets)
    }
}
