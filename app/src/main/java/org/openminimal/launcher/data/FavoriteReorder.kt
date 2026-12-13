package org.openminimal.launcher.data

/** Reorder against a visible favorite by key, preserving favorites absent from the current view. */
internal fun LauncherSettings.withFavoriteMovedTo(key: String, target: String): LauncherSettings {
    val favorites = vertical.favorites
    val from = favorites.indexOf(key)
    val to = favorites.indexOf(target)
    if (from < 0 || to < 0 || from == to) return this
    return copy(vertical = vertical.copy(favorites = Favorites.move(favorites, key, to - from), configured = true))
}

internal data class FavoriteSlot(val index: Int, val centerY: Float)

/** Crossing a neighboring row's center makes room in that slot, even when rows differ in height. */
internal fun favoriteSlotAt(from: Int, centerY: Float, slots: Iterable<FavoriteSlot>): Int {
    var earlier = from
    var later = from
    for (slot in slots) {
        if (slot.index < from && centerY < slot.centerY) earlier = minOf(earlier, slot.index)
        if (slot.index > from && centerY > slot.centerY) later = maxOf(later, slot.index)
    }
    return if (earlier != from) earlier else later
}

/**
 * Where a favorite dragged out of its folder lands among the top-level favorites: the [slots] index to insert
 * it at, or null while its centre is still over the folder it came from ([folderTop]..[folderBottom]), which
 * keeps it there. Slots of rows that are not laid out are simply missing, so it inserts after the last row
 * above the finger and otherwise before the first row shown.
 */
internal fun favoriteInsertAt(centerY: Float, folderTop: Float, folderBottom: Float, slots: Iterable<FavoriteSlot>): Int? {
    if (centerY in folderTop..folderBottom) return null
    val above = slots.filter { it.centerY < centerY }.maxOfOrNull { it.index }
    return above?.plus(1) ?: slots.minOfOrNull { it.index }
}

internal fun favoriteRowShift(index: Int, from: Int, to: Int): Int = when {
    index in (from + 1)..to -> -1
    index in to until from -> 1
    else -> 0
}
