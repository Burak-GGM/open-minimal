package org.openminimal.launcher.data

import java.util.Locale

/** The "Add apps" batch picker of an open folder: which apps it offers, and adding the checked ones at once. */
object FolderAddApps {
    /**
     * Apps that could still join [folderApps] and match [query] (label, ignoring case), in the order given.
     * Apps already in the folder are left out; apps elsewhere on the home are offered and are moved in.
     */
    fun candidates(apps: List<AppEntry>, folderApps: Collection<String>, query: String, locale: Locale = Locale.getDefault()): List<AppEntry> {
        val inside = folderApps.toHashSet()
        return HiddenAppsModel.candidates(apps.filter { it.key !in inside && !it.isShortcut }, query, locale)
    }
}

/** Adds every key of [appKeys] to Classic folder [folderId] in one change, each leaving its previous place like a drop. */
fun LauncherSettings.withAppsAddedToFolder(folderId: String, appKeys: Collection<String>, context: GridContext): LauncherSettings =
    appKeys.distinct().fold(this) { acc, key -> acc.withAppAddedToFolder(folderId, key, context) }

/** Adds every key of [appKeys] to the Vertical folder [folderKey]; a key that was a plain favorite or in another folder moves. */
internal fun LauncherSettings.withAppsAddedToVerticalFolder(folderKey: String, appKeys: Collection<String>): LauncherSettings {
    val folder = vertical.folder(folderKey) ?: return this
    val fresh = appKeys.distinct().filter { it.isNotEmpty() && !HomeFolder.isFolderKey(it) && it !in folder.apps }
    if (fresh.isEmpty()) return this
    val moving = fresh.toHashSet()
    val folders = vertical.folders.mapValues { (id, other) ->
        if (id == folder.id) folder.copy(apps = folder.apps + fresh) else other.copy(apps = other.apps.filterNot { it in moving })
    }
    return copy(
        vertical = vertical.copy(
            favorites = vertical.favorites.filterNot { it in moving },
            folders = folders,
            configured = true,
        ).normalized(),
    )
}
