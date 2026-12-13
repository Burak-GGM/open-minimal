package org.openminimal.launcher.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.openminimal.launcher.R

/** Stable keys are used in settings and backups. Only OpenMinimal renders these backgrounds. */
enum class HomeBackdrop(val id: String, @param:DrawableRes val image: Int, val light: Boolean = false) {
    TERRACE("terrace", R.drawable.store_wall_classic),
    PRISM("prism", R.drawable.store_wall_glass),
    DUSK("dusk", R.drawable.store_wall_list),
    BLOOM("bloom", R.drawable.store_wall_vivid),
    CARBON("carbon", R.drawable.store_wall_mono),
    SAND("sand", R.drawable.store_wall_minimal, light = true);

    companion object {
        fun find(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** A store look may switch layouts. Personal StylePresets remain appearance-only. */
data class HomePreset(
    val id: String,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    @param:DrawableRes val preview: Int,
    val backdrop: HomeBackdrop,
    val layout: LayoutMode,
    val style: LauncherStyle,
    val theme: ThemeMode = ThemeMode.DARK,
    val appearance: AppearanceSettings = AppearanceSettings(),
    val gridLabels: Boolean = true,
    val textOnly: Boolean = false,
    val iconScale: Float = 1.03f,
    val dim: Float = 0f,
) {
    fun applyTo(settings: LauncherSettings, includeWallpaper: Boolean): LauncherSettings {
        if (settings.lockHomeLayout && layout != settings.layoutMode) return settings
        val s = settings.withLayoutChoice(layout)
        val grid = layout == LayoutMode.GRID
        val old = s.appearance
        // Never shrink a populated dock, opt into notifications, or touch a user's folder overrides.
        val look = appearance.copy(
            dockMaxIcons = old.dockMaxIcons,
            showNotificationDots = old.showNotificationDots,
            showNotificationCount = old.showNotificationCount,
            showNotificationPreviews = old.showNotificationPreviews,
            iconTintedDots = old.iconTintedDots,
            defaultFolderAppearance = old.defaultFolderAppearance,
        )
        return s.copy(
            style = style, themeMode = theme, appearance = look, density = Density.COMFORTABLE,
            iconScale = iconScale, textScale = if (grid) 1f else 1.12f, hideStatusBar = true,
            homeBackdrop = if (includeWallpaper) backdrop else s.homeBackdrop,
            wallpaperDim = if (includeWallpaper) dim else s.wallpaperDim,
            // Keep the user's geometry so widgets, folders, pages and gaps stay in place.
            grid = if (grid) s.grid.copy(showLabels = gridLabels) else s.grid,
            vertical = if (grid) s.vertical else s.vertical.copy(
                showIcons = !textOnly, showIconsInMinimal = !textOnly,
                textAlignment = VerticalTextAlignment.START, listPosition = ListPosition.CENTER,
                scrubberAutoHide = textOnly, floatingSearchButton = false,
                clock = s.vertical.clock.copy(
                    visible = true, collapsed = false, format = ClockFormat.H24,
                    size = if (textOnly) ClockSize.MEDIUM else ClockSize.LARGE,
                    showDate = true, showSeconds = false,
                ),
            ),
        )
    }

    fun matches(settings: LauncherSettings): Boolean =
        settings.layoutMode == layout && applyTo(settings, includeWallpaper = false) == settings
}

/** Add a record and its preview resources to ship another offline look. */
object PresetCatalog {
    private val mono = AppearanceSettings(
        iconShape = IconShape.CIRCLE, iconTreatment = IconTreatment.MONOCHROME,
        searchBarPosition = SearchBarPosition.HIDDEN, dockSurface = SurfaceStyle.TRANSPARENT,
    )
    val entries = listOf(
        HomePreset(
            "classic", R.string.catalog_classic, R.string.catalog_classic_detail, R.drawable.store_preview_classic,
            HomeBackdrop.TERRACE, LayoutMode.GRID, LauncherStyle.ANDROID, ThemeMode.LIGHT,
            appearance = AppearanceSettings(showDockLabels = true),
        ),
        HomePreset(
            "glass", R.string.catalog_glass, R.string.catalog_glass_detail, R.drawable.store_preview_glass,
            HomeBackdrop.PRISM, LayoutMode.GRID, LauncherStyle.GLASS, ThemeMode.DARK,
            appearance = AppearanceSettings(accentColor = AccentColor.VIOLET),
        ),
        HomePreset(
            "dusk", R.string.catalog_dusk, R.string.catalog_dusk_detail, R.drawable.store_preview_list,
            HomeBackdrop.DUSK, LayoutMode.VERTICAL, LauncherStyle.ANDROID, ThemeMode.DARK,
        ),
        HomePreset(
            "bloom", R.string.catalog_bloom, R.string.catalog_bloom_detail, R.drawable.store_preview_vivid,
            HomeBackdrop.BLOOM, LayoutMode.GRID, LauncherStyle.VIVID, ThemeMode.DARK,
            appearance = AppearanceSettings(iconShape = IconShape.CIRCLE),
            gridLabels = false, iconScale = 1.16f, dim = 0.05f,
        ),
        HomePreset(
            "graphite", R.string.catalog_graphite, R.string.catalog_graphite_detail, R.drawable.store_preview_mono,
            HomeBackdrop.CARBON, LayoutMode.GRID, LauncherStyle.MINIMAL, ThemeMode.DARK,
            appearance = mono, gridLabels = false, iconScale = 1.16f,
        ),
        HomePreset(
            "sand", R.string.catalog_sand, R.string.catalog_sand_detail, R.drawable.store_preview_minimal,
            HomeBackdrop.SAND, LayoutMode.VERTICAL, LauncherStyle.MINIMAL, ThemeMode.LIGHT,
            appearance = AppearanceSettings(searchBarPosition = SearchBarPosition.HIDDEN, font = LauncherFont.SERIF, labelShadow = false),
            textOnly = true,
        ),
        HomePreset(
            "carbon", R.string.catalog_carbon, R.string.catalog_carbon_detail, R.drawable.store_preview_carbon,
            HomeBackdrop.CARBON, LayoutMode.VERTICAL, LauncherStyle.MINIMAL, ThemeMode.DARK,
            appearance = mono, iconScale = 1.16f,
        ),
        HomePreset(
            "amber", R.string.catalog_amber, R.string.catalog_amber_detail, R.drawable.store_preview_extra,
            HomeBackdrop.DUSK, LayoutMode.VERTICAL, LauncherStyle.ANDROID, ThemeMode.DARK,
            appearance = AppearanceSettings(iconTreatment = IconTreatment.MONOCHROME, accentColor = AccentColor.AMBER),
        ),
    )
}
