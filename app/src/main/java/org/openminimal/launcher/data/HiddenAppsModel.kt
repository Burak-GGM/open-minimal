package org.openminimal.launcher.data

import java.util.Locale

/** Pure rules for the Hidden apps screen and its "Add apps to hide" picker. */
object HiddenAppsModel {
    /** Visible apps matching [query] (label, ignoring case), in the order given. */
    fun candidates(apps: List<AppEntry>, query: String, locale: Locale = Locale.getDefault()): List<AppEntry> {
        val needle = query.trim().lowercase(locale)
        if (needle.isEmpty()) return apps
        return apps.filter { it.label.lowercase(locale).contains(needle) }
    }

    /** Media session metadata has a package, not an activity key. Never expose a hidden player. */
    fun hiddenPlayers(keys: List<String>): Set<String> = keys.mapNotNullTo(mutableSetOf()) { key ->
        AppProfileKey.decode(key)?.takeIf { it.serial == null }?.component?.substringBefore('/')
    }

    /** Hides every key in [keys] in one change; keys already hidden are left alone. */
    fun hideAll(settings: LauncherSettings, keys: Collection<String>): LauncherSettings =
        keys.fold(settings) { acc, key -> if (key in acc.hiddenApps) acc else acc.withHidden(key, true) }

    /** The section is shown at the end of the drawer only when enabled and not while searching. */
    fun showDrawerSection(settings: LauncherSettings, query: String): Boolean =
        settings.drawerHiddenSection && query.isBlank()
}
