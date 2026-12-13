package org.openminimal.launcher.data

import java.util.Locale

/** One entry of Settings > Renamed & customized apps. [app] is null while the app is not installed. */
data class CustomizedAppRow(val key: String, val app: AppEntry?, val override: AppOverride) {
    /** What the list shows first: the custom label, else the installed app's label, else the saved key. */
    val displayLabel: String get() = override.label ?: app?.originalLabel ?: key
}

/** Pure rules for the list of apps carrying a custom label or icon, see [AppOverride]. */
object CustomizedApps {
    /**
     * Hidden apps keep their overrides out of this unlocked list, even when currently uninstalled.
     */
    fun visibleCount(settings: LauncherSettings): Int =
        settings.appOverrides.count { (key, value) -> !value.isEmpty && key !in settings.hiddenApps }

    fun rows(settings: LauncherSettings, apps: List<AppEntry>, locale: Locale = Locale.getDefault()): List<CustomizedAppRow> {
        val byKey = apps.associateBy { it.key }
        return settings.appOverrides
            .filter { (key, value) -> !value.isEmpty && key !in settings.hiddenApps }
            .map { (key, override) -> CustomizedAppRow(key, byKey[key], override) }
            .sortedWith(compareBy({ it.displayLabel.lowercase(locale) }, { it.key }))
    }

    fun reset(settings: LauncherSettings, key: String): LauncherSettings =
        if (key in settings.appOverrides) settings.copy(appOverrides = settings.appOverrides - key) else settings

    fun resetAll(settings: LauncherSettings): LauncherSettings =
        settings.copy(appOverrides = settings.appOverrides.filterKeys { it in settings.hiddenApps })
}
