package org.openminimal.launcher.data

enum class FolderColor { AUTO, PRIMARY, SECONDARY, TERTIARY }

/** [AUTO] follows the global default folder appearance (Settings > Folders); it draws as [GRID] when that is unset too. */
enum class FolderPreviewStyle { AUTO, GRID, STACK }

enum class FolderLabel {
    AUTO, SHOW, HIDE;

    fun isVisible(default: Boolean): Boolean = when (this) {
        AUTO -> default
        SHOW -> true
        HIDE -> false
    }
}

/**
 * How one folder looks. Every field defaults to AUTO, which means "follow the global default"
 * ([AppearanceSettings.defaultFolderAppearance]); only a folder the user customized holds explicit values,
 * so changing the global default restyles every folder that never was.
 */
data class FolderAppearance(
    val color: FolderColor = FolderColor.AUTO,
    val preview: FolderPreviewStyle = FolderPreviewStyle.AUTO,
    val label: FolderLabel = FolderLabel.AUTO,
) {
    /**
     * This appearance with each AUTO field replaced by [defaults]' value. Colour and label may stay AUTO (their
     * AUTO is the style's own look); the preview never does, so drawing code only sees GRID or STACK.
     */
    fun resolved(defaults: FolderAppearance): FolderAppearance = FolderAppearance(
        color = if (color == FolderColor.AUTO) defaults.color else color,
        preview = when {
            preview != FolderPreviewStyle.AUTO -> preview
            defaults.preview != FolderPreviewStyle.AUTO -> defaults.preview
            else -> FolderPreviewStyle.GRID
        },
        label = if (label == FolderLabel.AUTO) defaults.label else label,
    )

    companion object {
        internal fun decode(color: String?, preview: String?, label: String?) = FolderAppearance(
            color = FolderColor.entries.firstOrNull { it.name == color } ?: FolderColor.AUTO,
            preview = FolderPreviewStyle.entries.firstOrNull { it.name == preview } ?: FolderPreviewStyle.AUTO,
            label = FolderLabel.entries.firstOrNull { it.name == label } ?: FolderLabel.AUTO,
        )
    }
}

/**
 * A folder on the Classic Grid home or dock, or an inline Vertical favorite.
 *
 * Each layout stores folders under [key] (`"folder:<id>"`) so placement treats a folder like a single app.
 */
data class HomeFolder(
    val id: String,
    val name: String = DEFAULT_NAME,
    val apps: List<String> = emptyList(),
    val appearance: FolderAppearance = FolderAppearance(),
) {
    val key: String get() = keyFor(id)

    /** This folder with its appearance resolved against the global [defaults], for drawing. */
    fun withDefaults(defaults: FolderAppearance): HomeFolder =
        copy(appearance = appearance.resolved(defaults)).takeIf { it.appearance != appearance } ?: this

    fun normalized(): HomeFolder = copy(
        name = sanitizeName(name),
        apps = apps.distinct().filter { it.isNotEmpty() && !isFolderKey(it) },
    )

    companion object {
        const val KEY_PREFIX = "folder:"
        const val DEFAULT_NAME = "Folder"
        const val MAX_NAME_LENGTH = 40

        fun keyFor(id: String): String = "$KEY_PREFIX$id"

        fun isFolderKey(key: String): Boolean = key.startsWith(KEY_PREFIX)

        fun idFromKey(key: String): String? =
            if (key.startsWith(KEY_PREFIX) && key.length > KEY_PREFIX.length) key.substring(KEY_PREFIX.length) else null

        /** [raw] trimmed and capped at [MAX_NAME_LENGTH]; a blank name falls back to [fallback]. */
        fun sanitizeName(raw: String, fallback: String = DEFAULT_NAME): String =
            raw.trim().ifEmpty { fallback.trim().ifEmpty { DEFAULT_NAME } }.take(MAX_NAME_LENGTH)

        /** Allocates the next unused folder id (`f1`, `f2`, ...). */
        fun nextId(existingIds: Set<String>): String {
            var index = 1
            while ("f$index" in existingIds) index++
            return "f$index"
        }
    }
}

internal fun GridLayoutState.hasForcedFolderLabel(keys: List<String>): Boolean = keys.any { key ->
    val id = HomeFolder.idFromKey(key) ?: return@any false
    folders[id]?.appearance?.label == FolderLabel.SHOW
}

/**
 * Plain-text persistence codec for [HomeFolder]s. Records are newline-separated and fields are
 * tab-separated so it requires no JSON library and stays pure-JVM unit-testable.
 *
 * Non-default appearance is an optional `folder:appearance:` field before the app keys.
 */
internal object FolderCodec {
    private const val FIELD = '\t'
    private const val RECORD = '\n'
    private const val APPEARANCE_PREFIX = "folder:appearance:"

    fun encode(folders: Collection<HomeFolder>): String =
        folders.joinToString(RECORD.toString()) { folder ->
            val clean = folder.normalized()
            val fields = buildList {
                add(clean.id)
                add(escape(clean.name))
                val appearance = clean.appearance
                if (appearance != FolderAppearance()) {
                    add("$APPEARANCE_PREFIX${appearance.color.name},${appearance.preview.name},${appearance.label.name}")
                }
                addAll(clean.apps)
            }
            fields.joinToString(FIELD.toString())
        }

    fun decode(value: String?): Map<String, HomeFolder> {
        if (value.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, HomeFolder>()
        for (line in value.split(RECORD)) {
            if (line.isEmpty()) continue
            val fields = line.split(FIELD)
            if (fields.size < 3) continue
            val id = fields[0].trim()
            if (id.isEmpty() || id in result) continue
            val name = unescape(fields[1])
            val apps = fields.drop(2).filter { it.isNotEmpty() && !HomeFolder.isFolderKey(it) }.distinct()
            if (apps.isEmpty()) continue
            val parts = fields[2].takeIf { it.startsWith(APPEARANCE_PREFIX) }
                ?.removePrefix(APPEARANCE_PREFIX)?.split(',').orEmpty()
            val appearance = FolderAppearance.decode(parts.getOrNull(0), parts.getOrNull(1), parts.getOrNull(2))
            result[id] = HomeFolder(id, HomeFolder.sanitizeName(name), apps, appearance)
        }
        return result
    }

    private fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '%' -> append("%25")
                '\t' -> append("%09")
                '\n' -> append("%0A")
                '\r' -> append("%0D")
                else -> append(ch)
            }
        }
    }

    private fun unescape(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            if (text[i] == '%' && i + 2 < text.length) {
                when (text.substring(i + 1, i + 3)) {
                    "25" -> { append('%'); i += 3; continue }
                    "09" -> { append('\t'); i += 3; continue }
                    "0A" -> { append('\n'); i += 3; continue }
                    "0D" -> { append('\r'); i += 3; continue }
                }
            }
            append(text[i])
            i++
        }
    }
}
