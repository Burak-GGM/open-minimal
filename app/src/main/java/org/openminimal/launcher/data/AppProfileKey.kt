package org.openminimal.launcher.data

/** Stable app identity. Personal keys retain the original component-only format. */
object AppProfileKey {
    data class Decoded(val component: String, val serial: Long?)

    fun encode(component: String, serial: Long? = null): String {
        require(validComponent(component))
        require(serial == null || serial >= 0)
        return if (serial == null) component else "$component#$serial"
    }

    fun decode(key: String): Decoded? {
        val separator = key.indexOf('#')
        val component = if (separator < 0) key else key.substring(0, separator)
        if (!validComponent(component)) return null
        if (separator < 0) return Decoded(component, null)
        val rawSerial = key.substring(separator + 1)
        if (rawSerial.isEmpty() || rawSerial.any { it !in '0'..'9' }) return null
        val serial = rawSerial.toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return Decoded(component, serial)
    }

    private fun validComponent(component: String): Boolean =
        component.count { it == '/' } == 1 && !component.startsWith('/') && !component.endsWith('/') &&
            component.none { it.isWhitespace() || it == '#' }
}

/** All app identities referenced by persisted organization and metadata. */
internal fun LauncherSettings.savedAppKeys(): Set<String> =
    (grid.pinned + grid.dock + grid.folders.values.flatMap { it.apps } + vertical.favoriteAppKeys() +
        hiddenApps + appOverrides.keys + focus.apps.keys).filterNot { HomeFolder.isFolderKey(it) || PinnedShortcutKey.isKey(it) }.toSet()

/** A quiet profile is temporarily unavailable, not uninstalled. Removed profiles are not retained. */
internal fun LauncherSettings.installedKeysIncludingPausedProfiles(installed: Set<String>, paused: Set<Long>): Set<String> =
    installed + (savedAppKeys() + referencedShortcutKeys()).filter { profileSerialOfKey(it) in paused }
