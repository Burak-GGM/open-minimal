package org.openminimal.launcher.data

/** Drawer tabs. Clone-profile apps live in [PERSONAL]; work and private space get their own tab. */
enum class ProfileTab {
    PERSONAL,
    WORK,
    PRIVATE;

    /** The profile kind whose pause switch this tab controls, or null for [PERSONAL]. */
    val kind: ProfileKind?
        get() = when (this) {
            PERSONAL -> null
            WORK -> ProfileKind.WORK
            PRIVATE -> ProfileKind.PRIVATE
        }

    companion object {
        fun of(kind: ProfileKind?): ProfileTab = when (kind) {
            null, ProfileKind.CLONE -> PERSONAL
            ProfileKind.WORK -> WORK
            ProfileKind.PRIVATE -> PRIVATE
        }

        /** Tabs worth showing: none when every app is personal (or a clone). */
        fun available(kinds: Collection<ProfileKind>): List<ProfileTab> {
            val extra = kinds.map(::of).filter { it != PERSONAL }.distinct().sorted()
            return if (extra.isEmpty()) emptyList() else listOf(PERSONAL) + extra
        }

        /** Apps that belong to [tab]. Apps from a profile that is no longer listed fall back to work. */
        fun <T> filter(apps: List<T>, kindsBySerial: Map<Long, ProfileKind>, tab: ProfileTab, serialOf: (T) -> Long?): List<T> =
            apps.filter { app ->
                val serial = serialOf(app)
                of(serial?.let { kindsBySerial[it] ?: ProfileKind.WORK }) == tab
            }
    }
}
