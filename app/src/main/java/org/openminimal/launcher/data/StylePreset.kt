package org.openminimal.launcher.data

/** Built-in visual presets shipped with OpenMinimal. */
enum class BuiltInPreset(val presetId: String, val defaultName: String) {
    STOCK_ANDROID("builtin_stock_android", "Stock Android"),
    MINIMAL_TEXT("builtin_minimal_text", "Minimal text"),
    GLASS("builtin_glass", "Glass"),
    DENSE_WIDGETS("builtin_dense_widgets", "Dense widgets"),
}

/**
 * A named visual preset capturing appearance-only settings (base style, [AppearanceSettings],
 * density, icon/text scales, wallpaper dimming, and theme mode).
 *
 * App placements, layouts, gestures, hidden apps, and privacy settings are intentionally excluded
 * so applying a preset only changes how the launcher looks.
 */
data class StylePreset(
    val id: String,
    val name: String,
    val style: LauncherStyle = LauncherStyle.ANDROID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val density: Density = Density.COMFORTABLE,
    val iconScale: Float = 1f,
    val textScale: Float = 1f,
    val wallpaperDim: Float = 0f,
    val appearance: AppearanceSettings = AppearanceSettings(),
    val builtIn: Boolean = false,
) {
    fun normalized(): StylePreset = copy(
        name = name.trim().ifEmpty { DEFAULT_NAME }.take(MAX_NAME_LENGTH),
        iconScale = iconScale.coerceIn(LauncherSettings.MIN_ICON_SCALE, LauncherSettings.MAX_ICON_SCALE),
        textScale = textScale.coerceIn(LauncherSettings.MIN_TEXT_SCALE, LauncherSettings.MAX_TEXT_SCALE),
        wallpaperDim = wallpaperDim.coerceIn(0f, LauncherSettings.MAX_WALLPAPER_DIM),
        appearance = appearance.normalized(),
    )

    /** Applies only visual/look settings onto [settings], leaving layouts, placements, and apps untouched. */
    fun applyTo(settings: LauncherSettings): LauncherSettings {
        val norm = normalized()
        return settings.copy(
            style = norm.style,
            themeMode = norm.themeMode,
            density = norm.density,
            iconScale = norm.iconScale,
            textScale = norm.textScale,
            wallpaperDim = norm.wallpaperDim,
            appearance = norm.appearance,
        ).normalized()
    }

    /** True when [settings] currently matches every visual property of this preset. */
    fun matches(settings: LauncherSettings): Boolean {
        val norm = normalized()
        val current = settings.normalized()
        return current.style == norm.style &&
            current.themeMode == norm.themeMode &&
            current.density == norm.density &&
            current.iconScale == norm.iconScale &&
            current.textScale == norm.textScale &&
            current.wallpaperDim == norm.wallpaperDim &&
            current.appearance == norm.appearance
    }

    companion object {
        const val MAX_NAME_LENGTH = 48
        private const val DEFAULT_NAME = "Preset"

        /** Captures the current look from [settings] into a user preset. */
        fun fromSettings(id: String, name: String, settings: LauncherSettings): StylePreset {
            val s = settings.normalized()
            return StylePreset(
                id = id,
                name = name,
                style = s.style,
                themeMode = s.themeMode,
                density = s.density,
                iconScale = s.iconScale,
                textScale = s.textScale,
                wallpaperDim = s.wallpaperDim,
                appearance = s.appearance,
                builtIn = false,
            ).normalized()
        }

        val StockAndroid: StylePreset = StylePreset(
            id = BuiltInPreset.STOCK_ANDROID.presetId,
            name = BuiltInPreset.STOCK_ANDROID.defaultName,
            style = LauncherStyle.ANDROID,
            themeMode = ThemeMode.SYSTEM,
            density = Density.COMFORTABLE,
            iconScale = 1f,
            textScale = 1f,
            wallpaperDim = 0f,
            appearance = AppearanceSettings(),
            builtIn = true,
        )

        val MinimalText: StylePreset = StylePreset(
            id = BuiltInPreset.MINIMAL_TEXT.presetId,
            name = BuiltInPreset.MINIMAL_TEXT.defaultName,
            style = LauncherStyle.MINIMAL,
            themeMode = ThemeMode.SYSTEM,
            density = Density.COMFORTABLE,
            iconScale = 1f,
            textScale = 1.05f,
            wallpaperDim = 0f,
            appearance = AppearanceSettings(
                iconTreatment = IconTreatment.MONOCHROME,
                showDock = false,
                searchBarPosition = SearchBarPosition.HIDDEN,
                homeTextOnly = true,
                font = LauncherFont.SANS,
            ),
            builtIn = true,
        )

        val Glass: StylePreset = StylePreset(
            id = BuiltInPreset.GLASS.presetId,
            name = BuiltInPreset.GLASS.defaultName,
            style = LauncherStyle.GLASS,
            themeMode = ThemeMode.SYSTEM,
            density = Density.COMFORTABLE,
            iconScale = 1f,
            textScale = 1f,
            wallpaperDim = 0.1f,
            appearance = AppearanceSettings(
                iconTreatment = IconTreatment.STYLE,
                iconShape = IconShape.SQUIRCLE,
                dockSurface = SurfaceStyle.STYLE,
                searchSurface = SurfaceStyle.STYLE,
                searchBarCorner = SearchBarCorner.PILL,
            ),
            builtIn = true,
        )

        val DenseWidgets: StylePreset = StylePreset(
            id = BuiltInPreset.DENSE_WIDGETS.presetId,
            name = BuiltInPreset.DENSE_WIDGETS.defaultName,
            style = LauncherStyle.ANDROID,
            themeMode = ThemeMode.SYSTEM,
            density = Density.COMPACT,
            iconScale = 0.85f,
            textScale = 0.9f,
            wallpaperDim = 0f,
            appearance = AppearanceSettings(
                dockMaxIcons = 6,
                dockIconScale = 0.9f,
                drawerIconScale = 0.9f,
                searchBarPosition = SearchBarPosition.HIDDEN,
            ),
            builtIn = true,
        )

        val builtInPresets: List<StylePreset> = listOf(
            StockAndroid,
            MinimalText,
            Glass,
            DenseWidgets,
        )

        fun builtIn(kind: BuiltInPreset): StylePreset = when (kind) {
            BuiltInPreset.STOCK_ANDROID -> StockAndroid
            BuiltInPreset.MINIMAL_TEXT -> MinimalText
            BuiltInPreset.GLASS -> Glass
            BuiltInPreset.DENSE_WIDGETS -> DenseWidgets
        }
    }
}
