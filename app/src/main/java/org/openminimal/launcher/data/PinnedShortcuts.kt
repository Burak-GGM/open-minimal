package org.openminimal.launcher.data

import org.openminimal.launcher.widget.CellRect

/**
 * Identity of a pinned deep shortcut on the home: `shortcut:<package>:<escaped id>`, plus `#<serial>` for a
 * work or private profile, mirroring [AppProfileKey]. Pinned shortcuts live in the same lists as apps (home
 * grid, dock, folders, vertical favorites), so every drag, reorder and folder rule treats them like an app.
 *
 * The id is percent-escaped so the key never contains `/` (it must not parse as a component), `#`, `:`, `%`,
 * whitespace or control characters (the persisted lists are newline and tab separated).
 */
object PinnedShortcutKey {
    const val PREFIX = "shortcut:"

    data class Decoded(val packageName: String, val shortcutId: String, val serial: Long?)

    fun isKey(key: String): Boolean = key.startsWith(PREFIX)

    fun encode(packageName: String, shortcutId: String, serial: Long? = null): String {
        require(validPackage(packageName))
        require(shortcutId.isNotEmpty())
        require(serial == null || serial >= 0)
        val base = "$PREFIX$packageName:${escape(shortcutId)}"
        return if (serial == null) base else "$base#$serial"
    }

    fun decode(key: String): Decoded? {
        if (!key.startsWith(PREFIX)) return null
        val body = key.substring(PREFIX.length)
        val hash = body.indexOf('#')
        val main = if (hash < 0) body else body.substring(0, hash)
        val serial = if (hash < 0) null else {
            val raw = body.substring(hash + 1)
            if (raw.isEmpty() || raw.any { it !in '0'..'9' }) return null
            raw.toLongOrNull() ?: return null
        }
        val colon = main.indexOf(':')
        if (colon <= 0) return null
        val packageName = main.substring(0, colon)
        if (!validPackage(packageName)) return null
        val id = unescape(main.substring(colon + 1)) ?: return null
        if (id.isEmpty()) return null
        return Decoded(packageName, id, serial)
    }

    /** The `pkg#serial` profile identity of the app that owns [key], or null when [key] is no shortcut key. */
    fun ownerOf(key: String): String? = decode(key)?.let { ownerKey(it.packageName, it.serial) }

    internal fun ownerKey(packageName: String, serial: Long?): String =
        if (serial == null) packageName else "$packageName#$serial"

    private fun validPackage(name: String): Boolean =
        name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '.' || it == '_' }

    private fun safe(ch: Char): Boolean =
        ch.code in 0x21..0x7E && ch != '%' && ch != '/' && ch != '#' && ch != ':'

    private fun escape(text: String): String = buildString(text.length) {
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            val ch = (byte.toInt() and 0xFF).toChar()
            if (byte >= 0 && safe(ch)) append(ch) else append('%').append(HEX[(byte.toInt() shr 4) and 0xF]).append(HEX[byte.toInt() and 0xF])
        }
    }

    private fun unescape(text: String): String? {
        val out = java.io.ByteArrayOutputStream(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '%') {
                if (i + 2 > text.lastIndex) return null
                val hi = Character.digit(text[i + 1], 16)
                val lo = Character.digit(text[i + 2], 16)
                if (hi < 0 || lo < 0) return null
                out.write((hi shl 4) or lo)
                i += 3
            } else {
                if (!safe(ch)) return null
                out.write(ch.code)
                i++
            }
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private const val HEX = "0123456789ABCDEF"
}

/**
 * What the launcher keeps about a pinned shortcut besides its key, so it can still be drawn (disabled) when
 * Android no longer reports it: after the app disables it, on a restored backup, or while its profile is off.
 */
data class PinnedShortcut(val label: String) {
    fun normalized(): PinnedShortcut = copy(label = label.trim().take(MAX_LABEL_LENGTH))

    companion object {
        const val MAX_LABEL_LENGTH = 80
    }
}

/** Plain-text persistence for [LauncherSettings.pinnedShortcuts]: one `<key>\t<escaped label>` per line. */
internal object PinnedShortcutCodec {
    fun encode(map: Map<String, PinnedShortcut>): String =
        map.entries.joinToString("\n") { (key, value) -> key + "\t" + escape(value.normalized().label) }

    fun decode(value: String?): Map<String, PinnedShortcut> {
        if (value.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, PinnedShortcut>()
        for (line in value.split('\n')) {
            val tab = line.indexOf('\t')
            val key = if (tab < 0) line else line.substring(0, tab)
            if (PinnedShortcutKey.decode(key) == null || key in result) continue
            val label = if (tab < 0) "" else unescape(line.substring(tab + 1))
            result[key] = PinnedShortcut(label).normalized()
        }
        return result
    }

    private fun escape(text: String): String =
        text.replace("%", "%25").replace("\t", "%09").replace("\n", "%0A").replace("\r", "%0D")

    private fun unescape(text: String): String =
        text.replace("%0D", "\r").replace("%0A", "\n").replace("%09", "\t").replace("%25", "%")
}

/** Every pinned-shortcut key placed on either layout's home, including inside folders. */
fun LauncherSettings.referencedShortcutKeys(): Set<String> =
    (grid.pinned + grid.dock + grid.folders.values.flatMap { it.apps } + vertical.favoriteAppKeys())
        .filterTo(LinkedHashSet(), PinnedShortcutKey::isKey)

/**
 * A pinned shortcut stays while the app that owns it is installed in its profile; Android drops the pin when
 * that app goes away, so the launcher does too. [installed] are app keys ([AppProfileKey]) and, optionally,
 * shortcut keys known to be alive.
 */
internal fun shortcutStillOwned(key: String, installed: Set<String>, installedOwners: Set<String>): Boolean =
    key in installed || PinnedShortcutKey.ownerOf(key)?.let { it in installedOwners } == true

/** `pkg#serial` owners of every app key in [keys]. */
internal fun ownersOf(keys: Collection<String>): Set<String> = keys.mapNotNullTo(HashSet()) { key ->
    AppProfileKey.decode(key)?.let { decoded ->
        decoded.component.substringBefore('/').let { PinnedShortcutKey.ownerKey(it, decoded.serial) }
    }
}

/** The profile serial of an app or pinned-shortcut key (null for the personal profile or an unknown key). */
internal fun profileSerialOfKey(key: String): Long? =
    PinnedShortcutKey.decode(key)?.serial ?: AppProfileKey.decode(key)?.serial

/** Where a new pinned item went, see [withPinnedShortcut]. */
enum class PinOutcome { GRID, FAVORITES, ALREADY_PLACED, NO_ROOM }

data class PinResult(val settings: LauncherSettings, val outcome: PinOutcome)

/**
 * Adds a confirmed pin request to the active home, as Launcher3's `ItemInstallQueue` does: on the Classic grid
 * the first free cell scanning page by page from the first page ([context] supplies the columns, rows and widget
 * rects on screen; without it the saved grid size is used), on the Vertical layout the end of the favorites.
 */
fun LauncherSettings.withPinnedShortcut(key: String, label: String, context: GridContext?): PinResult {
    val withMeta = copy(pinnedShortcuts = pinnedShortcuts + (key to PinnedShortcut(label).normalized()))
    val placed = placements(key)
    return when (layoutMode) {
        LayoutMode.VERTICAL -> if (Placement.VERTICAL_FAVORITES in placed) PinResult(withMeta, PinOutcome.ALREADY_PLACED)
        else PinResult(
            withMeta.copy(vertical = vertical.copy(favorites = vertical.favorites + key, configured = true)),
            PinOutcome.FAVORITES,
        )
        LayoutMode.GRID -> {
            if (Placement.GRID_HOME in placed || Placement.GRID_DOCK in placed) return PinResult(withMeta, PinOutcome.ALREADY_PLACED)
            val columns = context?.columns ?: grid.columns
            val rows = context?.rows ?: grid.rows
            val blocked = context?.blocked.orEmpty()
            val cell = PinPlacement.firstFreeCell(columns, rows, grid.pinned, grid.cells, blocked)
                ?: return PinResult(this, PinOutcome.NO_ROOM)
            PinResult(withMeta.withGridIconDropped(key, cell, columns, blocked, rows), PinOutcome.GRID)
        }
    }
}

object PinPlacement {
    /** The first cell no icon or widget uses, page by page and row by row from the first page. */
    fun firstFreeCell(
        columns: Int,
        rows: Int,
        pinned: List<String>,
        stored: Map<String, GridCell>,
        blocked: Collection<CellRect>,
    ): GridCell? {
        if (columns < 1 || rows < 1) return null
        val taken = ClassicPlacement.resolve(columns, pinned, stored, blocked, rows).values.toHashSet()
        for (page in 0..ClassicPlacement.MAX_PAGE) {
            ClassicPlacement.firstFreeOnPage(columns, rows, page, taken, blocked)?.let { return it }
        }
        return null
    }

    /** Shortcut ids grouped by owner (`pkg#serial`). */
    fun group(keys: Collection<String>): Map<String, Set<String>> {
        val result = LinkedHashMap<String, MutableSet<String>>()
        for (key in keys) {
            val decoded = PinnedShortcutKey.decode(key) ?: continue
            result.getOrPut(PinnedShortcutKey.ownerKey(decoded.packageName, decoded.serial)) { LinkedHashSet() } += decoded.shortcutId
        }
        return result
    }
}

/** What Android currently reports about one pinned shortcut. */
data class LiveShortcut(
    val key: String,
    val label: String,
    val enabled: Boolean = true,
    val disabledMessage: String? = null,
    /** Changes whenever the app updates the shortcut, so its icon is re-rendered. */
    val lastChanged: Long = 0,
)

/**
 * Keeps Android's pinned set equal to the shortcuts the homes show. `LauncherApps.pinShortcuts` replaces the
 * launcher's whole pinned set of one package, and unpinning a shortcut the app no longer publishes deletes it for
 * good, so new pins are applied at once while removals wait for [settle], after the Undo window has passed.
 *
 * Every result maps an owner (`pkg#serial`) to the complete list of ids to pin for it.
 */
class PinSync {
    private var told: Map<String, Set<String>>? = null

    /** The homes now show [current]: pins every new shortcut and keeps removed ones pinned for now. */
    fun onHomeChanged(current: Set<String>): Map<String, Set<String>> {
        val previous = told.orEmpty()
        val wanted = PinPlacement.group(current)
        val changes = wanted.filter { (owner, ids) -> !previous[owner].orEmpty().containsAll(ids) }
            .mapValues { (owner, ids) -> previous[owner].orEmpty() + ids }
        told = previous + changes
        return changes
    }

    /** True when something is still pinned that [current] no longer shows. */
    fun hasRemovals(current: Set<String>): Boolean {
        val wanted = PinPlacement.group(current)
        return told.orEmpty().any { (owner, ids) -> !wanted[owner].orEmpty().containsAll(ids) }
    }

    /** Unpins what [current] no longer shows. */
    fun settle(current: Set<String>): Map<String, Set<String>> {
        val wanted = PinPlacement.group(current)
        val changes = told.orEmpty().filter { (owner, ids) -> wanted[owner].orEmpty() != ids }
            .mapValues { (owner, _) -> wanted[owner].orEmpty() }
        told = wanted
        return changes
    }
}

/**
 * The home entries of the pinned shortcuts in [settings]. [apps] are every app, including hidden ones, so the
 * owner is found for badging and launching; [live] is what Android reports. A shortcut is shown disabled when
 * Android does not report it, reports it disabled, or its profile is paused. Shortcuts of apps Focus hides and
 * of [hiddenSerials] (a private space the user hides) are left out.
 */
fun pinnedShortcutEntries(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    live: Map<String, LiveShortcut>,
    hiddenSerials: Set<Long> = emptySet(),
    focusHides: (String) -> Boolean = { false },
): Map<String, AppEntry> {
    val result = LinkedHashMap<String, AppEntry>()
    for (key in settings.referencedShortcutKeys()) {
        val decoded = PinnedShortcutKey.decode(key) ?: continue
        if (decoded.serial != null && decoded.serial in hiddenSerials) continue
        val owner = apps.firstOrNull { it.packageName == decoded.packageName && it.profileSerial == decoded.serial }
        if (owner != null && focusHides(owner.key)) continue
        val shortcut = live[key]
        val label = settings.appOverrides[key]?.label
            ?: shortcut?.label?.takeIf { it.isNotBlank() }
            ?: settings.pinnedShortcuts[key]?.label?.takeIf { it.isNotBlank() }
            ?: owner?.label
            ?: decoded.packageName
        val paused = owner?.profilePaused == true
        result[key] = AppEntry(
            key = key,
            packageName = decoded.packageName,
            label = label,
            // Shortcuts cannot be uninstalled; this keeps Uninstall off their popup and drop targets.
            isSystem = true,
            iconRevision = (shortcut?.lastChanged ?: 0L) * 31 + (owner?.iconRevision ?: 0L) + if (shortcut == null) 1 else 0,
            originalLabel = shortcut?.label?.takeIf { it.isNotBlank() } ?: settings.pinnedShortcuts[key]?.label ?: label,
            profileSerial = decoded.serial,
            profilePaused = paused,
            disabled = shortcut == null || !shortcut.enabled || paused,
        )
    }
    return result
}
