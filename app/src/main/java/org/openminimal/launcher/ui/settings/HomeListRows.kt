package org.openminimal.launcher.ui.settings

import org.openminimal.launcher.data.HomeFolder

/**
 * One row of a Settings list of home items, with the moves its arrows may offer. A folder is one row and moves
 * as one item among the top-level entries; the apps inside it, when listed, move only within the folder.
 */
internal sealed interface HomeListRow<out T> {
    val key: String
    val canMoveEarlier: Boolean
    val canMoveLater: Boolean

    data class App<T>(
        val app: T,
        override val key: String,
        override val canMoveEarlier: Boolean,
        override val canMoveLater: Boolean,
        /** The folder the app is listed under, or null for a top-level app. */
        val folder: HomeFolder? = null,
    ) : HomeListRow<T>

    data class Folder<T>(
        val folder: HomeFolder,
        val apps: List<T>,
        override val canMoveEarlier: Boolean,
        override val canMoveLater: Boolean,
    ) : HomeListRow<T> {
        override val key: String get() = folder.key
    }
}

/**
 * Rows for the top-level [keys] (apps and folder keys) in order, skipping what does not resolve and folders with
 * no resolvable app. With [listFolderApps], each folder's apps follow it. Arrows are bounded by the list they move
 * in, so they are never offered where the move would do nothing.
 */
internal fun <T> homeListRows(
    keys: List<String>,
    folder: (String) -> HomeFolder?,
    app: (String) -> T?,
    listFolderApps: Boolean,
): List<HomeListRow<T>> {
    // Top-level entries that show: an app, or a folder with the apps of it that resolve.
    val top = keys.mapNotNull { key ->
        if (HomeFolder.isFolderKey(key)) {
            val found = folder(key) ?: return@mapNotNull null
            val apps = found.apps.mapNotNull { member -> app(member)?.let { member to it } }
            if (apps.isEmpty()) null else Top.Folder(found, apps)
        } else {
            app(key)?.let { Top.App(key, it) }
        }
    }
    return buildList {
        top.forEachIndexed { index, entry ->
            val earlier = index > 0
            val later = index < top.lastIndex
            when (entry) {
                is Top.App -> add(HomeListRow.App(entry.app, entry.key, earlier, later))
                is Top.Folder -> {
                    add(HomeListRow.Folder(entry.folder, entry.apps.map { it.second }, earlier, later))
                    if (listFolderApps) entry.apps.forEachIndexed { i, (member, value) ->
                        add(HomeListRow.App(value, member, i > 0, i < entry.apps.lastIndex, entry.folder))
                    }
                }
            }
        }
    }
}

private sealed interface Top<T> {
    class App<T>(val key: String, val app: T) : Top<T>
    class Folder<T>(val folder: HomeFolder, val apps: List<Pair<String, T>>) : Top<T>
}
