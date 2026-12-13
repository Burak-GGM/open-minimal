package org.openminimal.launcher.data

import android.os.Build
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.openminimal.launcher.R

/** Section order is also the keyboard submission order. */
enum class SearchSection(@param:StringRes val title: Int) {
    APPS(R.string.search_section_apps), SHORTCUTS(R.string.search_section_shortcuts),
    SETTINGS(R.string.search_section_settings), CONTACTS(R.string.search_section_contacts),
    CALCULATOR(R.string.search_section_calculator), WEB(R.string.search_section_web),
}

sealed interface SearchResult {
    val key: String
    val label: String
    val section: SearchSection

    data class App(val entry: AppEntry) : SearchResult {
        override val key = "app:${entry.key}"
        override val label = entry.label
        override val section = SearchSection.APPS
    }
    data class Shortcut(val item: AppShortcutItem) : SearchResult {
        override val key = "shortcut:${item.appKey}:${item.id}"
        override val label = item.label
        override val section = SearchSection.SHORTCUTS
    }
    data class SettingsPage(val action: String, override val label: String) : SearchResult {
        override val key = "settings:$action"
        override val section = SearchSection.SETTINGS
    }
    data class Contact(val id: Long, override val label: String, val number: String) : SearchResult {
        override val key = "contact:$id"
        override val section = SearchSection.CONTACTS
    }
    data class Calculation(val expression: String, val answer: String) : SearchResult {
        override val key = "calculator"
        override val label = "$expression = $answer"
        override val section = SearchSection.CALCULATOR
    }
    data class Web(val query: String, override val label: String) : SearchResult {
        override val key = "web"
        override val section = SearchSection.WEB
    }
}

/** All local providers run on workers. This repository performs no network access. */
class UniversalSearchRepository(private val context: Context, private val shortcuts: AppShortcutRepository) {
    private val appIndex = AppSearch.IndexCache()

    fun hasContactsPermission(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    /** The pre-normalized app index for [apps]; the first call builds it, later calls reuse it until the list changes. */
    fun appIndex(apps: List<AppEntry>): AppSearch.Index = appIndex.get(apps)

    internal suspend fun searchProviders(
        query: String,
        apps: List<AppEntry>,
        settings: LauncherSettings,
    ): ImmutableList<SearchResult> = withContext(Dispatchers.Default) {
        val q = query.trim().take(256)
        if (q.isEmpty()) return@withContext emptyList<SearchResult>().toImmutableList()
        val options = settings.search
        val result = ArrayList<SearchResult>()
        if (options.shortcuts) result += shortcuts.search(apps, q).map(SearchResult::Shortcut)
        coroutineContext.ensureActive()
        if (options.systemSettings) result += settingPages.mapNotNull { (action, labelId) ->
            val label = context.getString(labelId)
            if (AppSearch.matches(label, q) && context.packageManager.resolveActivity(Intent(action), 0) != null)
                SearchResult.SettingsPage(action, label) else null
        }
        if (options.contacts && hasContactsPermission()) result += contacts(q)
        if (options.calculator && q.any { it in "+-−*/×÷%()" }) {
            Calculator.calculate(q)?.let { result += SearchResult.Calculation(q, it) }
        }
        if (settings.webSearchAllowed) result += SearchResult.Web(q, context.getString(R.string.drawer_search_web, q))
        result.toImmutableList()
    }

    private suspend fun contacts(query: String): List<SearchResult.Contact> = withContext(Dispatchers.IO) {
        val results = ArrayList<SearchResult.Contact>()
        // The Contacts provider does its own indexed name/number matching. No contact data is persisted.
        try {
            context.contentResolver.query(
                Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(query)),
                arrayOf(Phone._ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER), null, null,
                Phone.DISPLAY_NAME_PRIMARY + " COLLATE LOCALIZED ASC",
            )?.use { cursor ->
                val seen = HashSet<Pair<String, String>>()
                while (results.size < 20 && cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val number = cursor.getString(2).orEmpty()
                    val name = cursor.getString(1).orEmpty().ifBlank { number }
                    if (number.isBlank() || !seen.add(name to number)) continue
                    results += SearchResult.Contact(cursor.getLong(0), name, number)
                }
            }
        } catch (_: SecurityException) {
            // Permission can be revoked while a query is in flight.
        } catch (_: IllegalArgumentException) {
            // Some devices do not expose a contacts provider.
        }
        results
    }

    companion object {
        private val settingPages = listOf(
            Settings.ACTION_WIFI_SETTINGS to R.string.search_settings_wifi,
            Settings.ACTION_BLUETOOTH_SETTINGS to R.string.search_settings_bluetooth,
            Settings.ACTION_DISPLAY_SETTINGS to R.string.search_settings_display,
            Settings.ACTION_BATTERY_SAVER_SETTINGS to R.string.search_settings_battery,
            Settings.ACTION_SOUND_SETTINGS to R.string.search_settings_sound,
            Settings.ACTION_APPLICATION_SETTINGS to R.string.search_settings_apps,
            (if (Build.VERSION.SDK_INT >= 33) Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
                else "android.settings.NOTIFICATION_SETTINGS") to R.string.search_settings_notifications,
            Settings.ACTION_LOCATION_SOURCE_SETTINGS to R.string.search_settings_location,
            Settings.ACTION_SECURITY_SETTINGS to R.string.search_settings_security,
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS to R.string.search_settings_storage,
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS to R.string.search_settings_developer,
            Settings.ACTION_DATE_SETTINGS to R.string.search_settings_date,
            Settings.ACTION_LOCALE_SETTINGS to R.string.search_settings_language,
            Settings.ACTION_ACCESSIBILITY_SETTINGS to R.string.search_settings_accessibility,
            Settings.ACTION_SETTINGS to R.string.search_settings_system,
        )
    }
}
