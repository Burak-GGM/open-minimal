package org.openminimal.launcher.data

/** A pack drawable or an imported image stored in the launcher's private files. */
sealed interface CustomIconRef {
    data class Pack(val packPackage: String, val drawableName: String) : CustomIconRef
    data class Gallery(val id: String) : CustomIconRef
}

internal fun Map<String, AppOverride>.galleryIconIds(): Set<String> =
    values.mapNotNullTo(mutableSetOf()) { (it.icon as? CustomIconRef.Gallery)?.id }

internal fun Map<String, AppOverride>.withoutGalleryIcons(keys: (String) -> Boolean): Map<String, AppOverride> =
    mapValues { (key, override) ->
        if (override.icon is CustomIconRef.Gallery && keys(key)) override.copy(icon = null) else override
    }.filterValues { !it.isEmpty }

/**
 * Launcher-only per-app customizations persisted across restarts and shared across layouts.
 * Null fields mean "follow the default" (system label / active icon pack or system icon).
 */
data class AppOverride(
    val label: String? = null,
    val icon: CustomIconRef? = null,
) {
    val isEmpty: Boolean get() = label == null && icon == null

    fun normalized(): AppOverride = AppOverride(
        label = label?.trim()?.takeIf { it.isNotEmpty() },
        icon = when (val ref = icon) {
            is CustomIconRef.Gallery -> ref.takeIf { GalleryIconData.isId(it.id) }
            is CustomIconRef.Pack -> CustomIconRef.Pack(ref.packPackage.trim(), ref.drawableName.trim())
                .takeIf { it.packPackage.isNotEmpty() && it.drawableName.isNotEmpty() }
            null -> null
        },
    )
}

/**
 * Lossless, zero-dependency line codec for persisting [AppOverride] maps in Preferences DataStore.
 * A gallery image uses the optional fifth field for its content ID.
 */
object AppOverrideCodec {
    private const val ENTRY_SEPARATOR = "\n"
    private const val FIELD_SEPARATOR = '\t'

    fun encode(overrides: Map<String, AppOverride>): String {
        if (overrides.isEmpty()) return ""
        return overrides.entries
            .mapNotNull { (key, raw) ->
                val cleanKey = key.trim()
                val clean = raw.normalized()
                if (cleanKey.isEmpty() || clean.isEmpty) return@mapNotNull null
                buildString {
                    append(escape(cleanKey))
                    append(FIELD_SEPARATOR)
                    append(escape(clean.label.orEmpty()))
                    append(FIELD_SEPARATOR)
                    val pack = clean.icon as? CustomIconRef.Pack
                    append(escape(pack?.packPackage.orEmpty()))
                    append(FIELD_SEPARATOR)
                    append(escape(pack?.drawableName.orEmpty()))
                    (clean.icon as? CustomIconRef.Gallery)?.let {
                        append(FIELD_SEPARATOR)
                        append(it.id)
                    }
                }
            }
            .joinToString(ENTRY_SEPARATOR)
    }

    fun decode(raw: String?): Map<String, AppOverride> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, AppOverride>()
        for (line in raw.split(ENTRY_SEPARATOR)) {
            if (line.isEmpty()) continue
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size !in 4..5) continue
            val key = unescape(parts[0]).trim()
            if (key.isEmpty()) continue
            val label = unescape(parts[1]).trim().takeIf { it.isNotEmpty() }
            val packPkg = unescape(parts[2]).trim()
            val drawable = unescape(parts[3]).trim()
            val galleryId = parts.getOrNull(4)?.takeIf(GalleryIconData::isId)
            val icon = when {
                galleryId != null -> CustomIconRef.Gallery(galleryId)
                packPkg.isNotEmpty() && drawable.isNotEmpty() -> CustomIconRef.Pack(packPkg, drawable)
                else -> null
            }
            val override = AppOverride(label = label, icon = icon).normalized()
            if (!override.isEmpty) result[key] = override
        }
        return result
    }

    private fun escape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    '\\' -> { append('\\'); i += 2 }
                    't' -> { append('\t'); i += 2 }
                    'n' -> { append('\n'); i += 2 }
                    'r' -> { append('\r'); i += 2 }
                    else -> { append(ch); i++ }
                }
            } else {
                append(ch)
                i++
            }
        }
    }
}
