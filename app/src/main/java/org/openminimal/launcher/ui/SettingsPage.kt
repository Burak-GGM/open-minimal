package org.openminimal.launcher.ui

import org.openminimal.launcher.data.LayoutMode

enum class SettingsPage {
    ROOT,
    PRESET_STORE,
    HOME_SCREEN,
    DOCK,
    DRAWER,
    FOLDERS,
    ICONS_AND_STYLE,
    WIDGETS,
    SEARCH,
    GESTURES,
    FOCUS,
    BACKUP,
    ABOUT,
    ICONS,
    FONTS_AND_COLORS,
    STYLE_PRESETS,
    ACCESSIBILITY,
    HIDDEN_APPS,
    CUSTOMIZED_APPS,
    ABOUT_LICENSES;

    val parent: SettingsPage?
        get() = when (this) {
            ROOT -> null
            HIDDEN_APPS, CUSTOMIZED_APPS -> DRAWER
            ICONS, FONTS_AND_COLORS, STYLE_PRESETS, ACCESSIBILITY -> ICONS_AND_STYLE
            ABOUT_LICENSES -> ABOUT
            else -> ROOT
        }

    internal fun forLayout(layout: LayoutMode): SettingsPage =
        if (this == DOCK && layout == LayoutMode.VERTICAL) HOME_SCREEN else this

    companion object {
        internal fun categories(layout: LayoutMode): List<SettingsPage> =
            entries.filter { it.parent == ROOT && it.forLayout(layout) == it }
    }
}
