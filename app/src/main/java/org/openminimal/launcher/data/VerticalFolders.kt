package org.openminimal.launcher.data

internal fun VerticalLayoutState.folder(key: String): HomeFolder? = HomeFolder.idFromKey(key)?.let(folders::get)

/** Reading order of all favorited apps and shortcuts, including ones organized into groups. */
internal fun VerticalLayoutState.favoriteAppKeys(): List<String> = buildList {
    for (key in favorites) {
        if (HomeFolder.isFolderKey(key)) folder(key)?.let { addAll(it.apps) } else add(key)
    }
}

internal fun VerticalLayoutState.normalizeFavorites(): VerticalLayoutState {
    val order = favorites.distinct()
    if (folders.isEmpty()) return copy(favorites = order.filterNot(HomeFolder::isFolderKey))
    val used = order.filterNotTo(HashSet(), HomeFolder::isFolderKey)
    val survivingFolders = LinkedHashMap<String, HomeFolder>()
    val survivingKeys = order.mapNotNull { key ->
        if (!HomeFolder.isFolderKey(key)) return@mapNotNull key
        val folder = folder(key)?.normalized() ?: return@mapNotNull null
        val members = folder.apps.filter(used::add)
        when (members.size) {
            0 -> null
            1 -> members.first()
            else -> {
                survivingFolders[folder.id] = folder.copy(apps = members)
                folder.key
            }
        }
    }
    return copy(favorites = survivingKeys, folders = survivingFolders)
}

internal fun VerticalLayoutState.filteredFavoriteApps(keep: (String) -> Boolean): VerticalLayoutState =
    copy(
        favorites = favorites.filter { HomeFolder.isFolderKey(it) || keep(it) },
        folders = folders.mapValues { (_, folder) -> folder.copy(apps = folder.apps.filter(keep)) },
    ).normalized()

internal fun VerticalLayoutState.withoutFavorite(key: String): VerticalLayoutState =
    copy(favorites = Favorites.remove(favorites, key)).filteredFavoriteApps { it != key }

internal fun VerticalLayoutState.withFavoriteStepped(key: String, offset: Int): VerticalLayoutState {
    val folder = folders.values.firstOrNull { key in it.apps }
        ?: return copy(favorites = Favorites.move(favorites, key, offset))
    return copy(folders = folders + (folder.id to folder.copy(apps = Favorites.move(folder.apps, key, offset))))
}

internal fun LauncherSettings.withVerticalFavoriteGrouped(key: String, target: String, defaultName: String): LauncherSettings {
    if (key == target || HomeFolder.isFolderKey(key) || key !in vertical.favorites || target !in vertical.favorites) return this
    val existing = vertical.folder(target)
    if (existing == null && HomeFolder.isFolderKey(target)) return this
    val folder = if (existing != null) existing.copy(apps = Favorites.add(existing.apps, key))
    else HomeFolder(HomeFolder.nextId(vertical.folders.keys), HomeFolder.sanitizeName(defaultName), listOf(target, key))
    val favorites = vertical.favorites.filterNot { it == key }.map { if (it == target) folder.key else it }
    return copy(vertical = vertical.copy(favorites = favorites, folders = vertical.folders + (folder.id to folder), configured = true))
}

internal fun LauncherSettings.withVerticalFolderRenamed(key: String, name: String, defaultName: String): LauncherSettings {
    val folder = vertical.folder(key) ?: return this
    val renamed = folder.copy(name = HomeFolder.sanitizeName(name, defaultName))
    return copy(vertical = vertical.copy(folders = vertical.folders + (folder.id to renamed)))
}

/** Takes [key] out of its folder, right after the folder unless an [anchor] favorite says where (before or [after] it). */
internal fun LauncherSettings.withVerticalFavoriteMovedOut(key: String, anchor: String? = null, after: Boolean = true): LauncherSettings {
    val folder = vertical.folders.values.firstOrNull { key in it.apps } ?: return this
    val favorites = vertical.favorites.toMutableList()
    if (folder.key !in favorites) return this
    val index = favorites.indexOf(anchor ?: folder.key)
    if (index < 0) return this
    favorites.add(if (after) index + 1 else index, key)
    val reduced = folder.copy(apps = Favorites.remove(folder.apps, key))
    return copy(vertical = vertical.copy(favorites = favorites, folders = vertical.folders + (folder.id to reduced)).normalized())
}

internal fun LauncherSettings.withVerticalFolderAppGrouped(key: String, target: String, defaultName: String): LauncherSettings {
    val movedOut = withVerticalFavoriteMovedOut(key)
    if (movedOut === this) return this
    val grouped = movedOut.withVerticalFavoriteGrouped(key, target, defaultName)
    return if (grouped === movedOut) this else grouped
}

/** Moves [key] to [target]'s place inside the folder they share; anything else (different folders, unknown keys) is a no-op. */
internal fun LauncherSettings.withVerticalFolderAppMovedTo(key: String, target: String): LauncherSettings {
    val folder = vertical.folders.values.firstOrNull { key in it.apps } ?: return this
    val from = folder.apps.indexOf(key)
    val to = folder.apps.indexOf(target)
    if (to < 0 || from == to) return this
    val moved = folder.copy(apps = Favorites.move(folder.apps, key, to - from))
    return copy(vertical = vertical.copy(folders = vertical.folders + (folder.id to moved), configured = true))
}
