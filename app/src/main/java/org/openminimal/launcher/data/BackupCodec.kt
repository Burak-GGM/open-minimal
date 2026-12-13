package org.openminimal.launcher.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.openminimal.launcher.widget.AtAGlanceSettings
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGrid

/** Complete launcher state exported to a versioned backup JSON document. */
data class LauncherBackupPayload(
    val settings: LauncherSettings,
    val widgets: List<WidgetBackupMetadata> = emptyList(),
    val launchCounts: Map<String, Int> = emptyMap(),
    val presets: List<StylePreset> = emptyList(),
    val appVersion: String = "",
    val exportedAt: Long = 0L,
    val galleryIcons: Map<String, ByteArray> = emptyMap(),
)

sealed interface BackupImportResult {
    data class Success(
        val settings: LauncherSettings,
        val launchCounts: Map<String, Int>,
        val presets: List<StylePreset>,
        val widgets: List<WidgetBackupMetadata>,
        val skippedApps: Set<String>,
        val galleryIcons: Map<String, ByteArray> = emptyMap(),
    ) : BackupImportResult

    data class VersionMismatch(
        val foundVersion: Int,
        val supportedVersion: Int = BackupCodec.BACKUP_VERSION,
    ) : BackupImportResult

    data class InvalidFormat(val reason: String) : BackupImportResult
}

sealed interface PresetImportResult {
    data class Success(val preset: StylePreset) : PresetImportResult

    data class VersionMismatch(
        val foundVersion: Int,
        val supportedVersion: Int = BackupCodec.PRESET_VERSION,
    ) : PresetImportResult

    data class InvalidFormat(val reason: String) : PresetImportResult
}

/**
 * Versioned JSON serializer/deserializer for full launcher backups and shareable style presets.
 * Built strictly on Android's built-in `org.json` package with zero external dependencies.
 */
object BackupCodec {
    const val BACKUP_FORMAT = "openminimal_backup"
    const val BACKUP_VERSION = 1

    const val PRESET_FORMAT = "openminimal_preset"
    const val PRESET_VERSION = 1

    fun encodeBackup(payload: LauncherBackupPayload): String {
        val norm = payload.settings.normalized()
        val root = JSONObject()
        root.put("format", BACKUP_FORMAT)
        root.put("version", BACKUP_VERSION)
        if (payload.appVersion.isNotEmpty()) root.put("appVersion", payload.appVersion)
        if (payload.exportedAt > 0L) root.put("exportedAt", payload.exportedAt)
        val galleryIds = norm.appOverrides.galleryIconIds()
        val gallery = payload.galleryIcons.filterKeys { it in galleryIds }
        if (gallery.isNotEmpty()) {
            root.put("galleryIcons", JSONObject().apply {
                gallery.toSortedMap().forEach { (id, bytes) -> put(id, GalleryIconData.encode(bytes)) }
            })
        }
        root.put("settings", encodeSettings(norm.copy(
            appOverrides = norm.appOverrides.withoutGalleryIcons { key ->
                (norm.appOverrides[key]?.icon as? CustomIconRef.Gallery)?.id !in gallery
            },
        )))
        root.put("widgets", encodeWidgets(payload.widgets))
        root.put("launchCounts", encodeLaunchCountsJson(payload.launchCounts))
        root.put("presets", encodePresetsArray(payload.presets.filterNot { it.builtIn }))
        return root.toString(2)
    }

    /**
     * Parses and validates a backup JSON document.
     * When [installedApps] is non-null, unknown/uninstalled app keys are stripped from placements,
     * hidden apps, and launch counts and reported in [BackupImportResult.Success.skippedApps].
     */
    fun decodeBackup(
        json: String,
        installedApps: Set<String>? = null,
        pausedProfileSerials: Set<Long> = emptySet(),
    ): BackupImportResult {
        if (json.isBlank()) return BackupImportResult.InvalidFormat("Empty file")
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return BackupImportResult.InvalidFormat(e.message ?: "Malformed JSON")
        } catch (e: RuntimeException) {
            return BackupImportResult.InvalidFormat(e.message ?: "Malformed JSON")
        }

        val format = root.optString("format", "")
        if (format != BACKUP_FORMAT) {
            return BackupImportResult.InvalidFormat("Unexpected format: $format")
        }
        if (!root.has("version") || root.isNull("version")) {
            return BackupImportResult.InvalidFormat("Missing schema version")
        }
        val version = try {
            root.getInt("version")
        } catch (e: JSONException) {
            return BackupImportResult.InvalidFormat("Invalid schema version")
        }
        if (version != BACKUP_VERSION) {
            return BackupImportResult.VersionMismatch(foundVersion = version)
        }

        val settingsObj = root.optJSONObject("settings")
            ?: return BackupImportResult.InvalidFormat("Missing settings object")
        val decodedSettings = decodeSettings(settingsObj)
        val galleryJson = root.optJSONObject("galleryIcons")
        val gallery = buildMap {
            if (galleryJson != null) {
                for (id in decodedSettings.appOverrides.galleryIconIds()) {
                    GalleryIconData.decode(id, galleryJson.optString(id))?.let { put(id, it) }
                }
            }
        }
        val rawSettings = decodedSettings.copy(
            appOverrides = decodedSettings.appOverrides.withoutGalleryIcons { key ->
                (decodedSettings.appOverrides[key]?.icon as? CustomIconRef.Gallery)?.id !in gallery
            },
        )
        val rawCounts = decodeLaunchCountsJson(root.optJSONObject("launchCounts"))
        val widgets = decodeWidgets(root.optJSONArray("widgets"))
        val presets = decodePresetsArray(root.optJSONArray("presets"))

        if (installedApps == null) {
            return BackupImportResult.Success(
                settings = rawSettings,
                launchCounts = rawCounts,
                presets = presets,
                widgets = widgets,
                skippedApps = emptySet(),
                galleryIcons = gallery,
            )
        }

        val referencedApps = buildSet {
            addAll(rawSettings.grid.pinned.filterNot(HomeFolder::isFolderKey))
            addAll(rawSettings.grid.dock.filterNot(HomeFolder::isFolderKey))
            rawSettings.grid.folders.values.forEach { addAll(it.apps) }
            addAll(rawSettings.vertical.favoriteAppKeys())
            addAll(rawSettings.hiddenApps)
            addAll(rawSettings.appOverrides.keys)
            addAll(rawSettings.focus.apps.keys)
        }
        // A paused profile may expose no installed activities, including on the first restore.
        val availableApps = installedApps + (referencedApps + rawCounts.keys).filter {
            profileSerialOfKey(it) in pausedProfileSerials
        }
        // A pinned shortcut is restored while the app that owns it is installed; it is re-pinned on the home.
        val owners = ownersOf(availableApps)
        val skipped = referencedApps.filterTo(linkedSetOf()) {
            it !in availableApps && !(PinnedShortcutKey.isKey(it) && shortcutStillOwned(it, availableApps, owners))
        }
        val filteredSettings = rawSettings.copy(
            focus = rawSettings.focus.copy(apps = rawSettings.focus.apps.filterKeys { it in availableApps }),
            hiddenApps = rawSettings.hiddenApps.filter { it in availableApps },
            appOverrides = rawSettings.appOverrides.filterKeys {
                it in availableApps || PinnedShortcutKey.isKey(it) && shortcutStillOwned(it, availableApps, owners)
            },
        ).withInstalledApps(availableApps).normalized()
        val filteredCounts = rawCounts.filterKeys { it in availableApps }
        val retainedGalleryIds = filteredSettings.appOverrides.galleryIconIds()

        return BackupImportResult.Success(
            settings = filteredSettings,
            launchCounts = filteredCounts,
            presets = presets,
            widgets = widgets,
            skippedApps = skipped,
            galleryIcons = gallery.filterKeys { it in retainedGalleryIds },
        )
    }

    fun encodePreset(preset: StylePreset): String {
        val norm = preset.normalized()
        val root = encodePresetObject(norm, includeId = false)
        val ordered = JSONObject()
        ordered.put("format", PRESET_FORMAT)
        ordered.put("version", PRESET_VERSION)
        ordered.put("name", norm.name)
        ordered.put("style", norm.style.name)
        ordered.put("themeMode", norm.themeMode.name)
        ordered.put("density", norm.density.name)
        ordered.put("iconScale", floatNumber(norm.iconScale))
        ordered.put("textScale", floatNumber(norm.textScale))
        ordered.put("wallpaperDim", floatNumber(norm.wallpaperDim))
        ordered.put("appearance", root.getJSONObject("appearance"))
        return ordered.toString(2)
    }

    fun decodePreset(json: String, assignedId: String): PresetImportResult {
        if (json.isBlank()) return PresetImportResult.InvalidFormat("Empty file")
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return PresetImportResult.InvalidFormat(e.message ?: "Malformed JSON")
        } catch (e: RuntimeException) {
            return PresetImportResult.InvalidFormat(e.message ?: "Malformed JSON")
        }

        val format = root.optString("format", "")
        if (format != PRESET_FORMAT) {
            return PresetImportResult.InvalidFormat("Unexpected format: $format")
        }
        if (!root.has("version") || root.isNull("version")) {
            return PresetImportResult.InvalidFormat("Missing schema version")
        }
        val version = try {
            root.getInt("version")
        } catch (e: JSONException) {
            return PresetImportResult.InvalidFormat("Invalid schema version")
        }
        if (version != PRESET_VERSION) {
            return PresetImportResult.VersionMismatch(foundVersion = version)
        }

        val preset = decodePresetObject(root, fallbackId = assignedId, forceId = assignedId)
            ?: return PresetImportResult.InvalidFormat("Missing preset name")
        return PresetImportResult.Success(preset)
    }

    internal fun encodePresetList(presets: List<StylePreset>): String =
        encodePresetsArray(presets.filterNot { it.builtIn }).toString()

    internal fun decodePresetList(json: String?): List<StylePreset> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try {
            JSONArray(json)
        } catch (_: Exception) {
            return emptyList()
        }
        return decodePresetsArray(arr)
    }

    // region internal helpers

    private fun encodePresetsArray(presets: List<StylePreset>): JSONArray {
        val arr = JSONArray()
        presets.forEach { preset -> arr.put(encodePresetObject(preset.normalized(), includeId = true)) }
        return arr
    }

    private fun decodePresetsArray(arr: JSONArray?): List<StylePreset> {
        if (arr == null) return emptyList()
        val seenIds = HashSet<String>()
        val result = ArrayList<StylePreset>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val preset = decodePresetObject(obj, fallbackId = "preset_$i", forceId = null) ?: continue
            if (seenIds.add(preset.id)) result += preset
        }
        return result
    }

    private fun encodePresetObject(preset: StylePreset, includeId: Boolean): JSONObject {
        val obj = JSONObject()
        if (includeId) obj.put("id", preset.id)
        obj.put("name", preset.name)
        obj.put("style", preset.style.name)
        obj.put("themeMode", preset.themeMode.name)
        obj.put("density", preset.density.name)
        obj.put("iconScale", floatNumber(preset.iconScale))
        obj.put("textScale", floatNumber(preset.textScale))
        obj.put("wallpaperDim", floatNumber(preset.wallpaperDim))
        obj.put("appearance", encodeAppearance(preset.appearance))
        return obj
    }

    private fun decodePresetObject(obj: JSONObject, fallbackId: String, forceId: String?): StylePreset? {
        val rawName = obj.optString("name", "").trim()
        if (rawName.isEmpty()) return null
        val defaults = StylePreset(id = fallbackId, name = rawName)
        val id = (forceId ?: obj.optString("id", fallbackId)).trim().ifEmpty { fallbackId }
        val iconScale = obj.optFloat("iconScale", defaults.iconScale)
        val appearance = obj.optJSONObject("appearance")?.let { decodeAppearance(it, iconScale) } ?: defaults.appearance
        return StylePreset(
            id = id,
            name = rawName,
            style = obj.optEnum("style", defaults.style),
            themeMode = obj.optEnum("themeMode", defaults.themeMode),
            density = obj.optEnum("density", defaults.density),
            iconScale = iconScale,
            textScale = obj.optFloat("textScale", defaults.textScale),
            wallpaperDim = obj.optFloat("wallpaperDim", defaults.wallpaperDim),
            appearance = appearance,
            builtIn = false,
        ).normalized()
    }

    private fun encodeSettings(s: LauncherSettings): JSONObject = JSONObject().apply {
        put("onboardingCompleted", s.onboardingCompleted)
        put("layoutMode", s.layoutMode.name)
        put("style", s.style.name)
        put("themeMode", s.themeMode.name)
        put("density", s.density.name)
        put("iconScale", floatNumber(s.iconScale))
        put("textScale", floatNumber(s.textScale))
        put("wallpaperDim", floatNumber(s.wallpaperDim))
        s.homeBackdrop?.let { put("homeBackdrop", it.id) }
        put("hideStatusBar", s.hideStatusBar)
        put("allowHomeRotation", s.allowHomeRotation)
        put("contrastBoost", s.contrastBoost)
        put("reduceTransparency", s.reduceTransparency)
        put("reduceMotion", s.reduceMotion)
        put("lockHomeLayout", s.lockHomeLayout)
        put("hapticsEnabled", s.hapticsEnabled)
        put("offlineMode", s.offlineMode)
        put("drawerHiddenSection", s.drawerHiddenSection)
        put("webSearchHandoff", s.webSearchHandoff)
        put("focus", FocusCodec.encode(s.focus))
        put("hiddenApps", encodeStringList(s.hiddenApps))
        put("appOverrides", encodeAppOverrides(s.appOverrides))
        put("pinnedShortcuts", encodePinnedShortcuts(s.pinnedShortcuts))
        put("appearance", encodeAppearance(s.appearance))
        put("gestures", encodeGestures(s.gestures))
        put("drawer", encodeDrawer(s.drawer))
        put("search", JSONObject().apply {
            put("apps", s.search.apps)
            put("shortcuts", s.search.shortcuts)
            put("systemSettings", s.search.systemSettings)
            put("contacts", s.search.contacts)
            put("calculator", s.search.calculator)
            put("autoKeyboard", s.search.autoKeyboard)
            put("autoLaunchSingleMatch", s.search.autoLaunchSingleMatch)
            put("webSearchEngine", s.search.webSearchEngine.name)
            put("webSearchCustomUrl", s.search.webSearchCustomUrl)
        })
        put("grid", encodeGrid(s.grid))
        put("vertical", encodeVertical(s.vertical))
        put("atAGlance", JSONObject().apply {
            put("dateFormat", s.atAGlance.dateFormat.name)
            put("showAlarm", s.atAGlance.showAlarm)
            put("showCalendarEvents", s.atAGlance.showCalendarEvents)
            put("showBattery", s.atAGlance.showBattery)
            put("tapOpensCalendar", s.atAGlance.tapOpensCalendar)
            put("showMedia", s.atAGlance.showMedia)
        })
    }

    private fun decodeSettings(obj: JSONObject): LauncherSettings {
        val d = LauncherSettings()
        val iconScale = obj.optFloat("iconScale", d.iconScale)
        return LauncherSettings(
            onboardingCompleted = obj.optBoolean("onboardingCompleted", d.onboardingCompleted),
            layoutMode = obj.optEnum("layoutMode", d.layoutMode),
            style = obj.optEnum("style", d.style),
            themeMode = obj.optEnum("themeMode", d.themeMode),
            density = obj.optEnum("density", d.density),
            iconScale = iconScale,
            textScale = obj.optFloat("textScale", d.textScale),
            wallpaperDim = obj.optFloat("wallpaperDim", d.wallpaperDim),
            homeBackdrop = HomeBackdrop.find(obj.optString("homeBackdrop", "")),
            hideStatusBar = obj.optBoolean("hideStatusBar", d.hideStatusBar),
            allowHomeRotation = obj.optBoolean("allowHomeRotation", d.allowHomeRotation),
            contrastBoost = obj.optBoolean("contrastBoost", d.contrastBoost),
            reduceTransparency = obj.optBoolean("reduceTransparency", d.reduceTransparency),
            reduceMotion = obj.optBoolean("reduceMotion", d.reduceMotion),
            lockHomeLayout = obj.optBoolean("lockHomeLayout", d.lockHomeLayout),
            hapticsEnabled = obj.optBoolean("hapticsEnabled", d.hapticsEnabled),
            offlineMode = obj.optBoolean("offlineMode", d.offlineMode),
            drawerHiddenSection = obj.optBoolean("drawerHiddenSection", d.drawerHiddenSection),
            webSearchHandoff = obj.optBoolean("webSearchHandoff", d.webSearchHandoff),
            focus = obj.optJSONObject("focus")?.let(FocusCodec::decode) ?: d.focus,
            hiddenApps = decodeStringList(obj.optJSONArray("hiddenApps")),
            appOverrides = decodeAppOverrides(obj.optJSONArray("appOverrides")),
            pinnedShortcuts = decodePinnedShortcuts(obj.optJSONArray("pinnedShortcuts")),
            appearance = obj.optJSONObject("appearance")?.let { decodeAppearance(it, iconScale) } ?: d.appearance,
            gestures = obj.optJSONObject("gestures")?.let(::decodeGestures) ?: d.gestures,
            drawer = obj.optJSONObject("drawer")?.let(::decodeDrawer) ?: d.drawer,
            search = obj.optJSONObject("search")?.let { search ->
                SearchSettings(
                    apps = search.optBoolean("apps", d.search.apps),
                    shortcuts = search.optBoolean("shortcuts", d.search.shortcuts),
                    systemSettings = search.optBoolean("systemSettings", d.search.systemSettings),
                    contacts = search.optBoolean("contacts", d.search.contacts),
                    calculator = search.optBoolean("calculator", d.search.calculator),
                    autoKeyboard = search.optBoolean("autoKeyboard", d.search.autoKeyboard),
                    autoLaunchSingleMatch = search.optBoolean("autoLaunchSingleMatch", d.search.autoLaunchSingleMatch),
                    webSearchEngine = search.optEnum("webSearchEngine", d.search.webSearchEngine),
                    webSearchCustomUrl = search.optString("webSearchCustomUrl", d.search.webSearchCustomUrl),
                )
            } ?: d.search,
            grid = obj.optJSONObject("grid")?.let(::decodeGrid) ?: d.grid,
            vertical = obj.optJSONObject("vertical")?.let(::decodeVertical) ?: d.vertical,
            atAGlance = obj.optJSONObject("atAGlance")?.let { g ->
                val gd = d.atAGlance
                AtAGlanceSettings(
                    dateFormat = g.optEnum("dateFormat", gd.dateFormat),
                    showAlarm = g.optBoolean("showAlarm", gd.showAlarm),
                    showCalendarEvents = g.optBoolean("showCalendarEvents", gd.showCalendarEvents),
                    showBattery = g.optBoolean("showBattery", gd.showBattery),
                    tapOpensCalendar = g.optBoolean("tapOpensCalendar", gd.tapOpensCalendar),
                    showMedia = g.optBoolean("showMedia", gd.showMedia),
                )
            } ?: d.atAGlance,
        ).normalized()
    }

    private fun encodeAppearance(a: AppearanceSettings): JSONObject = JSONObject().apply {
        put("blurEnabled", a.blurEnabled ?: JSONObject.NULL)
        put("blurStrength", a.blurStrength.name)
        put("glassIconFrame", a.glassIconFrame)
        put("iconTreatment", a.iconTreatment.name)
        put("iconShape", a.iconShape.name)
        put("dockSurface", a.dockSurface.name)
        put("searchSurface", a.searchSurface.name)
        put("showDock", a.showDock)
        put("showDockLabels", a.showDockLabels)
        put("dockPosition", a.dockPosition.name)
        put("bottomBarOrder", a.bottomBarOrder.name)
        put("dockMaxIcons", a.dockMaxIcons)
        put("searchBarPosition", a.searchBarPosition.name)
        put("searchBarCorner", a.searchBarCorner.name)
        put("drawerIconScale", floatNumber(a.drawerIconScale))
        put("showDrawerLabels", a.showDrawerLabels)
        putNullableFloat("drawerBackgroundOpacity", a.drawerBackgroundOpacity)
        put("labelColor", a.labelColor.name)
        put("labelShadow", a.labelShadow)
        put("homeTextOnly", a.homeTextOnly)
        put("font", a.font.name)
        put("accentColor", a.accentColor.name)
        putNullableFloat("dockBackgroundOpacity", a.dockBackgroundOpacity)
        if (a.dockCornerRadiusDp != null) put("dockCornerRadiusDp", a.dockCornerRadiusDp)
        else put("dockCornerRadiusDp", JSONObject.NULL)
        put("dockToGridIconScale", floatNumber(a.dockIconScale))
        put("iconPackPackage", a.iconPackPackage ?: JSONObject.NULL)
        put("iconPackMaskUnsupported", a.iconPackMaskUnsupported)
        put("showNotificationDots", a.showNotificationDots)
        put("showNotificationCount", a.showNotificationCount)
        put("folderDefaultColor", a.defaultFolderAppearance.color.name)
        put("folderDefaultPreview", a.defaultFolderAppearance.preview.name)
        put("folderDefaultLabel", a.defaultFolderAppearance.label.name)
        put("synthesizeMonochromeIcons", a.synthesizeMonochromeIcons)
        put("showNotificationPreviews", a.showNotificationPreviews)
        put("iconTintedDots", a.iconTintedDots)
    }

    private fun decodeAppearance(obj: JSONObject, gridIconScale: Float): AppearanceSettings {
        val d = AppearanceSettings()
        val rawIconPack = if (obj.isNull("iconPackPackage")) {
            null
        } else {
            obj.optString("iconPackPackage", "").trim().takeIf { it.isNotEmpty() }
        }
        return AppearanceSettings(
            blurEnabled = if (obj.isNull("blurEnabled") || !obj.has("blurEnabled")) null else obj.optBoolean("blurEnabled"),
            blurStrength = obj.optEnum("blurStrength", d.blurStrength),
            glassIconFrame = obj.optBoolean("glassIconFrame", d.glassIconFrame),
            iconTreatment = obj.optEnum("iconTreatment", d.iconTreatment),
            iconShape = obj.optEnum("iconShape", d.iconShape),
            dockSurface = obj.optEnum("dockSurface", d.dockSurface),
            searchSurface = obj.optEnum("searchSurface", d.searchSurface),
            showDock = obj.optBoolean("showDock", d.showDock),
            showDockLabels = obj.optBoolean("showDockLabels", d.showDockLabels),
            dockPosition = obj.optEnum("dockPosition", d.dockPosition),
            bottomBarOrder = obj.optEnum("bottomBarOrder", d.bottomBarOrder),
            dockMaxIcons = obj.optInt("dockMaxIcons", d.dockMaxIcons),
            searchBarPosition = obj.optEnum("searchBarPosition", d.searchBarPosition),
            searchBarCorner = obj.optEnum("searchBarCorner", d.searchBarCorner),
            drawerIconScale = obj.optFloat("drawerIconScale", d.drawerIconScale),
            showDrawerLabels = obj.optBoolean("showDrawerLabels", d.showDrawerLabels),
            drawerBackgroundOpacity = obj.optNullableFloat("drawerBackgroundOpacity"),
            labelColor = obj.optEnum("labelColor", d.labelColor),
            labelShadow = obj.optBoolean("labelShadow", d.labelShadow),
            homeTextOnly = obj.optBoolean("homeTextOnly", d.homeTextOnly),
            font = obj.optEnum("font", d.font),
            accentColor = obj.optEnum("accentColor", d.accentColor),
            dockBackgroundOpacity = obj.optNullableFloat("dockBackgroundOpacity"),
            dockCornerRadiusDp = obj.optNullableInt("dockCornerRadiusDp"),
            dockIconScale = obj.optNullableFloat("dockToGridIconScale")
                ?: migrateDockIconScale(obj.optNullableFloat("dockIconScale"), gridIconScale),
            iconPackPackage = rawIconPack,
            iconPackMaskUnsupported = obj.optBoolean("iconPackMaskUnsupported", d.iconPackMaskUnsupported),
            showNotificationDots = obj.optBoolean("showNotificationDots", d.showNotificationDots),
            showNotificationCount = obj.optBoolean("showNotificationCount", d.showNotificationCount),
            // Older backups carry none of these and read back as the AUTO / on defaults.
            defaultFolderAppearance = FolderAppearance.decode(
                obj.optString("folderDefaultColor"),
                obj.optString("folderDefaultPreview"),
                obj.optString("folderDefaultLabel"),
            ),
            synthesizeMonochromeIcons = obj.optBoolean("synthesizeMonochromeIcons", d.synthesizeMonochromeIcons),
            showNotificationPreviews = obj.optBoolean("showNotificationPreviews", d.showNotificationPreviews),
            iconTintedDots = obj.optBoolean("iconTintedDots", d.iconTintedDots),
        ).normalized()
    }

    private fun encodeGestures(g: GestureSettings): JSONObject = JSONObject().apply {
        put("doubleTap", g.doubleTap.name)
        put("swipeDown", g.swipeDown.name)
        put("swipeUp", g.swipeUp.name)
        put("verticalSwipeLeft", g.verticalSwipeLeft.name)
        put("verticalSwipeRight", g.verticalSwipeRight.name)
    }

    private fun decodeGestures(obj: JSONObject): GestureSettings {
        val d = GestureSettings()
        return GestureSettings(
            doubleTap = obj.optEnum("doubleTap", d.doubleTap),
            swipeDown = obj.optEnum("swipeDown", d.swipeDown),
            swipeUp = obj.optEnum("swipeUp", d.swipeUp),
            verticalSwipeLeft = obj.optEnum("verticalSwipeLeft", d.verticalSwipeLeft),
            verticalSwipeRight = obj.optEnum("verticalSwipeRight", d.verticalSwipeRight),
        )
    }

    private fun encodeDrawer(d: DrawerSettings): JSONObject = JSONObject().apply {
        put("layout", d.layout?.name ?: JSONObject.NULL)
        put("columns", d.columns)
        put("sort", d.sort.name)
        put("searchPosition", d.searchPosition.name)
        put("showPrivateSpace", d.showPrivateSpace)
        d.showSuggestions?.let { put("showSuggestions", it) }
    }

    private fun decodeDrawer(obj: JSONObject): DrawerSettings {
        val d = DrawerSettings()
        val layout = if (obj.isNull("layout")) {
            null
        } else {
            val raw = obj.optString("layout", "")
            DrawerLayout.entries.firstOrNull { it.name == raw }
        }
        return DrawerSettings(
            layout = layout,
            columns = obj.optInt("columns", d.columns),
            sort = obj.optEnum("sort", d.sort),
            searchPosition = obj.optEnum("searchPosition", d.searchPosition),
            showPrivateSpace = obj.optBoolean("showPrivateSpace", d.showPrivateSpace),
            showSuggestions = if (obj.has("showSuggestions")) obj.optBoolean("showSuggestions") else null,
        ).normalized()
    }

    private fun encodeGrid(g: GridLayoutState): JSONObject = JSONObject().apply {
        put("columns", g.columns)
        put("rows", g.rows)
        put("showLabels", g.showLabels)
        g.scrollWallpaper?.let { put("scrollWallpaper", it) }
        put("pinned", encodeStringList(g.pinned))
        put("dock", encodeStringList(g.dock))
        val cellsArr = JSONArray()
        for ((key, cell) in g.cells) {
            cellsArr.put(
                JSONObject().apply {
                    put("key", key)
                    put("page", cell.page)
                    put("x", cell.x)
                    put("y", cell.y)
                },
            )
        }
        put("cells", cellsArr)
        put("folders", encodeFolders(g.folders.values))
        put("configured", g.configured)
        put("addNewApps", g.addNewApps)
        put("defaultPage", g.defaultPage)
        put("keptPages", JSONArray(g.keptPages.sorted()))
    }

    private fun decodeGrid(obj: JSONObject): GridLayoutState {
        val d = GridLayoutState()
        val cells = LinkedHashMap<String, GridCell>()
        val cellsArr = obj.optJSONArray("cells")
        if (cellsArr != null) {
            for (i in 0 until cellsArr.length()) {
                val cellObj = cellsArr.optJSONObject(i) ?: continue
                val key = cellObj.optString("key", "")
                if (key.isEmpty()) continue
                val page = cellObj.optInt("page", 0)
                val x = cellObj.optInt("x", -1)
                val y = cellObj.optInt("y", -1)
                if (x in 0..ClassicPlacement.MAX_COLUMN && y in 0..ClassicPlacement.MAX_ROW && page in 0..ClassicPlacement.MAX_PAGE) {
                    cells[key] = GridCell(x = x, y = y, page = page)
                }
            }
        }
        return GridLayoutState(
            columns = obj.optInt("columns", d.columns),
            rows = obj.optInt("rows", d.rows),
            showLabels = obj.optBoolean("showLabels", d.showLabels),
            scrollWallpaper = if (obj.has("scrollWallpaper")) obj.optBoolean("scrollWallpaper") else null,
            pinned = decodeStringList(obj.optJSONArray("pinned")),
            dock = decodeStringList(obj.optJSONArray("dock")),
            cells = cells,
            folders = decodeFolders(obj.optJSONArray("folders")),
            configured = obj.optBoolean("configured", d.configured),
            addNewApps = obj.optBoolean("addNewApps", d.addNewApps),
            defaultPage = obj.optInt("defaultPage", d.defaultPage),
            keptPages = obj.optJSONArray("keptPages")?.let { pages ->
                (0 until pages.length()).mapTo(mutableSetOf()) { pages.optInt(it, -1) }
            }.orEmpty(),
        ).normalized()
    }

    private fun encodeFolders(folders: Collection<HomeFolder>): JSONArray = JSONArray().apply {
        folders.forEach { folder ->
            put(JSONObject().apply {
                put("id", folder.id)
                put("name", folder.name)
                put("apps", encodeStringList(folder.apps))
                if (folder.appearance != FolderAppearance()) {
                    put("color", folder.appearance.color.name)
                    put("preview", folder.appearance.preview.name)
                    put("label", folder.appearance.label.name)
                }
            })
        }
    }

    private fun decodeFolders(array: JSONArray?): Map<String, HomeFolder> {
        if (array == null) return emptyMap()
        val folders = LinkedHashMap<String, HomeFolder>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty() || id in folders) continue
            val name = obj.optString("name", HomeFolder.DEFAULT_NAME)
            val apps = decodeStringList(obj.optJSONArray("apps"))
            val appearance = FolderAppearance.decode(obj.optString("color"), obj.optString("preview"), obj.optString("label"))
            if (apps.isNotEmpty()) folders[id] = HomeFolder(id, name, apps, appearance).normalized()
        }
        return folders
    }

    private fun encodeAppOverrides(overrides: Map<String, AppOverride>): JSONArray {
        val arr = JSONArray()
        overrides.entries
            .sortedBy { it.key }
            .forEach { (key, raw) ->
                val clean = raw.normalized()
                if (key.isNotBlank() && !clean.isEmpty) {
                    arr.put(
                        JSONObject().apply {
                            put("key", key.trim())
                            put("label", clean.label ?: JSONObject.NULL)
                            val pack = clean.icon as? CustomIconRef.Pack
                            put("iconPackPackage", pack?.packPackage ?: JSONObject.NULL)
                            put("iconDrawableName", pack?.drawableName ?: JSONObject.NULL)
                            (clean.icon as? CustomIconRef.Gallery)?.let { put("galleryIconId", it.id) }
                        },
                    )
                }
            }
        return arr
    }

    private fun encodePinnedShortcuts(shortcuts: Map<String, PinnedShortcut>): JSONArray {
        val arr = JSONArray()
        shortcuts.entries.sortedBy { it.key }.forEach { (key, value) ->
            arr.put(JSONObject().apply {
                put("key", key)
                put("label", value.normalized().label)
            })
        }
        return arr
    }

    /** Older backups have no pinned shortcuts; unknown or malformed keys are dropped. */
    private fun decodePinnedShortcuts(arr: JSONArray?): Map<String, PinnedShortcut> {
        if (arr == null) return emptyMap()
        val result = LinkedHashMap<String, PinnedShortcut>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val key = obj.optString("key", "")
            if (PinnedShortcutKey.decode(key) == null || key in result) continue
            result[key] = PinnedShortcut(obj.optString("label", "")).normalized()
        }
        return result
    }

    private fun decodeAppOverrides(arr: JSONArray?): Map<String, AppOverride> {
        if (arr == null) return emptyMap()
        val result = LinkedHashMap<String, AppOverride>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val key = obj.optString("key", "").trim()
            if (key.isEmpty()) continue
            val label = if (obj.isNull("label")) null else obj.optString("label", "").trim().takeIf { it.isNotEmpty() }
            val packPkg = if (obj.isNull("iconPackPackage")) "" else obj.optString("iconPackPackage", "").trim()
            val drawable = if (obj.isNull("iconDrawableName")) "" else obj.optString("iconDrawableName", "").trim()
            val galleryId = obj.optString("galleryIconId", "").takeIf(GalleryIconData::isId)
            val icon = when {
                galleryId != null -> CustomIconRef.Gallery(galleryId)
                packPkg.isNotEmpty() && drawable.isNotEmpty() -> CustomIconRef.Pack(packPkg, drawable)
                else -> null
            }
            val override = AppOverride(label = label, icon = icon).normalized()
            if (!override.isEmpty) result[key] = override
        }
        return result
    }

    private fun encodeVertical(v: VerticalLayoutState): JSONObject = JSONObject().apply {
        put("showIcons", v.showIcons)
        put("showIconsInMinimal", v.showIconsInMinimal)
        put("listPosition", v.listPosition.name)
        put("textAlignment", v.textAlignment.name)
        put("scrubberSide", v.scrubberSide.name)
        put("scrubberSearchAnchor", v.scrubberSearchAnchor)
        put("floatingSearchButton", v.floatingSearchButton)
        put("scrubberAutoHide", v.scrubberAutoHide)
        put("swipeAppActions", v.swipeAppActions)
        put("folderStyle", v.folderStyle.name)
        put("favorites", encodeStringList(v.favorites))
        if (v.folders.isNotEmpty()) put("folders", encodeFolders(v.folders.values))
        put("configured", v.configured)
        put("showWidgets", v.showWidgets)
        put("showMedia", v.showMedia)
        put("clock", JSONObject().apply {
            put("visible", v.clock.visible)
            put("format", v.clock.format.name)
            put("showDate", v.clock.showDate)
            put("showSeconds", v.clock.showSeconds)
            put("size", v.clock.size.name)
            put("collapsible", v.clock.collapsible)
            put("collapsed", v.clock.collapsed)
            put("showEvent", v.clock.showEvent)
            put("showAlarm", v.clock.showAlarm)
            put("showBattery", v.clock.showBattery)
        })
    }

    private fun decodeVertical(obj: JSONObject): VerticalLayoutState {
        val d = VerticalLayoutState()
        return VerticalLayoutState(
            showIcons = obj.optBoolean("showIcons", d.showIcons),
            showIconsInMinimal = obj.optBoolean("showIconsInMinimal", d.showIconsInMinimal),
            listPosition = obj.optEnum("listPosition", d.listPosition),
            textAlignment = obj.optEnum("textAlignment", d.textAlignment),
            scrubberSide = obj.optEnum("scrubberSide", d.scrubberSide),
            scrubberSearchAnchor = obj.optBoolean("scrubberSearchAnchor", d.scrubberSearchAnchor),
            floatingSearchButton = obj.optBoolean("floatingSearchButton", d.floatingSearchButton),
            scrubberAutoHide = obj.optBoolean("scrubberAutoHide", d.scrubberAutoHide),
            swipeAppActions = obj.optBoolean("swipeAppActions", d.swipeAppActions),
            folderStyle = obj.optEnum("folderStyle", d.folderStyle),
            favorites = decodeStringList(obj.optJSONArray("favorites")),
            folders = decodeFolders(obj.optJSONArray("folders")),
            configured = obj.optBoolean("configured", d.configured),
            showWidgets = obj.optBoolean("showWidgets", d.showWidgets),
            showMedia = obj.optBoolean("showMedia", d.showMedia),
            clock = obj.optJSONObject("clock")?.let { c ->
                val cd = d.clock
                VerticalClockSettings(
                    visible = c.optBoolean("visible", cd.visible),
                    format = c.optEnum("format", cd.format),
                    showDate = c.optBoolean("showDate", cd.showDate),
                    showSeconds = c.optBoolean("showSeconds", cd.showSeconds),
                    size = c.optEnum("size", cd.size),
                    collapsible = c.optBoolean("collapsible", cd.collapsible),
                    collapsed = c.optBoolean("collapsed", cd.collapsed),
                    showEvent = c.optBoolean("showEvent", cd.showEvent),
                    showAlarm = c.optBoolean("showAlarm", cd.showAlarm),
                    showBattery = c.optBoolean("showBattery", cd.showBattery),
                )
            } ?: d.clock,
        ).normalized()
    }

    private fun encodeWidgets(widgets: List<WidgetBackupMetadata>): JSONArray {
        val arr = JSONArray()
        widgets.forEach { w ->
            arr.put(
                JSONObject().apply {
                    put("provider", w.provider)
                    w.label?.let { put("label", it) }
                    if (w.isVertical) put("area", "vertical")
                    put("page", w.page)
                    put("x", w.x)
                    put("y", w.y)
                    put("spanX", w.spanX)
                    put("spanY", w.spanY)
                },
            )
        }
        return arr
    }

    private fun decodeWidgets(arr: JSONArray?): List<WidgetBackupMetadata> {
        if (arr == null) return emptyList()
        val list = ArrayList<WidgetBackupMetadata>(arr.length())
        val seen = HashSet<Pair<String, CellRect>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val provider = obj.optString("provider", "")
            val internal = InternalWidget.fromProvider(provider)
            if (internal == null && AppProfileKey.decode(provider) == null) continue
            val widget = WidgetBackupMetadata(
                provider = provider,
                x = obj.optInt("x", -1),
                y = obj.optInt("y", -1),
                spanX = obj.optInt("spanX", 0),
                spanY = obj.optInt("spanY", 0),
                page = if (obj.optString("area") == "vertical") VerticalWidgets.PAGE else obj.optInt("page", 0),
                label = obj.optString("label", "").trim().take(200).takeIf { it.isNotEmpty() },
            )
            // Check spans and origins before adding them, including values from older backups.
            val columns = if (widget.isVertical) 1 else GridLayoutState.MAX_COLUMNS
            val rows = if (widget.isVertical) VerticalWidgets.MAX_STACK_ROWS else WidgetGrid.MAX_ROWS
            if (widget.x !in 0 until columns || widget.spanX !in 1..columns ||
                widget.y !in 0 until rows || widget.spanY !in 1..rows ||
                !WidgetGrid.inBounds(widget.rect, columns, rows)
            ) continue
            if (widget.isVertical && ((internal != null && !internal.supportsLayout(vertical = true)) || widget.spanY > VerticalWidgets.MAX_UNITS)) continue
            if (seen.add(provider to widget.rect)) list += widget
        }
        return list
    }

    private fun encodeLaunchCountsJson(counts: Map<String, Int>): JSONObject {
        val obj = JSONObject()
        counts.entries
            .filter { it.key.isNotBlank() && it.value > 0 }
            .sortedBy { it.key }
            .forEach { (k, v) -> obj.put(k, v) }
        return obj
    }

    private fun decodeLaunchCountsJson(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val map = LinkedHashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val count = obj.optInt(key, 0)
            if (key.isNotBlank() && count > 0) map[key] = count
        }
        return map
    }

    private fun encodeStringList(list: List<String>): JSONArray {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr
    }

    private fun decodeStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotEmpty()) list += s
        }
        return list
    }

    private fun floatNumber(value: Float): Double = value.toString().toDouble()

    private fun JSONObject.putNullableFloat(key: String, value: Float?) {
        if (value != null) put(key, floatNumber(value)) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.optFloat(key: String, default: Float): Float {
        if (!has(key) || isNull(key)) return default
        return when (val raw = opt(key)) {
            is Number -> raw.toString().toFloatOrNull() ?: raw.toFloat()
            is String -> raw.toFloatOrNull() ?: default
            null -> default
            else -> default
        }
    }

    private fun JSONObject.optNullableFloat(key: String): Float? {
        if (!has(key) || isNull(key)) return null
        return when (val raw = opt(key)) {
            is Number -> raw.toString().toFloatOrNull() ?: raw.toFloat()
            is String -> raw.toFloatOrNull()
            null -> null
            else -> null
        }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return when (val raw = opt(key)) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            null -> null
            else -> null
        }
    }

    private inline fun <reified E : Enum<E>> JSONObject.optEnum(key: String, default: E): E {
        if (!has(key) || isNull(key)) return default
        val raw = optString(key, "")
        return enumValues<E>().firstOrNull { it.name == raw } ?: default
    }

    // endregion
}
