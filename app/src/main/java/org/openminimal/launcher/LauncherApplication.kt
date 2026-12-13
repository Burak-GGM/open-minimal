package org.openminimal.launcher

import android.app.Application
import androidx.datastore.preferences.preferencesDataStore
import android.content.Context
import java.io.File
import org.openminimal.launcher.data.AppRepository
import org.openminimal.launcher.data.AppShortcutRepository
import org.openminimal.launcher.data.DynamicCalendarIconProvider
import org.openminimal.launcher.data.DynamicClockIconProvider
import org.openminimal.launcher.data.GalleryIconStore
import org.openminimal.launcher.data.IconPackRepository
import org.openminimal.launcher.data.IconRepository
import org.openminimal.launcher.data.PinnedShortcutRepository
import org.openminimal.launcher.data.SettingsRepository

private val Context.settingsDataStore by preferencesDataStore(
    name = "launcher_settings",
    corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { androidx.datastore.preferences.core.emptyPreferences() },
)

class LauncherApplication : Application() {
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(settingsDataStore) }
    val appRepository: AppRepository by lazy { AppRepository(this) }
    val iconPackRepository: IconPackRepository by lazy { IconPackRepository(this) }
    internal val galleryIconStore by lazy { GalleryIconStore(File(filesDir, "custom_icons")) }
    val iconRepository: IconRepository by lazy {
        IconRepository(
            appRepository,
            iconPackRepository,
            getSystemService(android.app.ActivityManager::class.java).memoryClass,
            pinnedShortcuts,
            DynamicCalendarIconProvider(this),
            galleryIconStore::bitmap,
            DynamicClockIconProvider(this),
        )
    }
    val shortcutRepository: AppShortcutRepository by lazy { AppShortcutRepository(this) }
    val pinnedShortcuts: PinnedShortcutRepository by lazy { PinnedShortcutRepository(this) }
}
