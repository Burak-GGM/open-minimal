package org.openminimal.launcher.data

import androidx.compose.runtime.Immutable

/**
 * A launchable activity ([key] encoded by [AppProfileKey]) or a pinned deep shortcut on the home ([key] encoded
 * by [PinnedShortcutKey]; [packageName] is the app that owns it).
 */
@Immutable
data class AppEntry(
    val key: String,
    val packageName: String,
    val label: String,
    val isSystem: Boolean = false,
    val iconRevision: Long = 0,
    val originalLabel: String = label,
    val profileSerial: Long? = AppProfileKey.decode(key)?.serial,
    val profilePaused: Boolean = false,
    /** A pinned shortcut the app disabled or Android no longer reports: drawn greyed out, a tap explains why. */
    val disabled: Boolean = false,
    /** The optional launcher entry uses the store visibility control, never the hidden-app vault. */
    val isPresetStore: Boolean = false,
) {
    val isShortcut: Boolean get() = PinnedShortcutKey.isKey(key)
}
