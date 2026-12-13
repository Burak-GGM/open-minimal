package org.openminimal.launcher.ui.home

import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppProfile
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.data.ProfileTab
import org.openminimal.launcher.ui.SettingsPage

/** Pure profile snapshot without Android [android.os.UserHandle], so filtering stays JVM unit-testable. */
internal data class VerticalProfileInfo(
    val serial: Long,
    val kind: ProfileKind,
    val paused: Boolean,
)

internal fun AppProfile.toVerticalProfileInfo(): VerticalProfileInfo =
    VerticalProfileInfo(serial = serial, kind = kind, paused = paused)

/**
 * Pure profile-filtering and pause-state rules for the Vertical home A–Z section.
 * Mirrors the app drawer's Work / Private Space rules so switching profiles inline
 * behaves identically without leaving the Vertical scroll surface.
 */
internal object VerticalAllAppsProfiles {
    /**
     * Profile tabs shown at the top of the Vertical A–Z section. Empty when only Personal
     * (or Clone) apps exist; otherwise `[PERSONAL, WORK?, PRIVATE?]`.
     */
    fun availableTabs(profiles: List<VerticalProfileInfo>, showPrivateSpace: Boolean): List<ProfileTab> =
        ProfileTab.available(
            profiles.map { it.kind }.filter { it != ProfileKind.PRIVATE || showPrivateSpace },
        )

    /** Keeps [selected] while it is still present in [available], otherwise falls back to [ProfileTab.PERSONAL]. */
    fun resolveTab(selected: ProfileTab, available: List<ProfileTab>): ProfileTab =
        if (selected in available) selected else ProfileTab.PERSONAL

    /** Profiles whose pause/lock switch applies to [tab] (empty for [ProfileTab.PERSONAL]). */
    fun profilesForTab(
        profiles: List<VerticalProfileInfo>,
        showPrivateSpace: Boolean,
        tab: ProfileTab,
    ): List<VerticalProfileInfo> {
        val kind = tab.kind ?: return emptyList()
        return profiles.filter { it.kind == kind && (it.kind != ProfileKind.PRIVATE || showPrivateSpace) }
    }

    /** True when [tab] belongs to Work or Private Space and every matching profile is currently paused/locked. */
    fun isTabPaused(
        profiles: List<VerticalProfileInfo>,
        showPrivateSpace: Boolean,
        tab: ProfileTab,
    ): Boolean {
        val matching = profilesForTab(profiles, showPrivateSpace, tab)
        return matching.isNotEmpty() && matching.all { it.paused }
    }

    /**
     * Visible apps for [tab] in the Vertical A–Z list. Locked or hidden Private Space apps are
     * never returned so private apps cannot leak when the space is locked or turned off.
     */
    fun appsForTab(
        allApps: List<AppEntry>,
        profiles: List<VerticalProfileInfo>,
        showPrivateSpace: Boolean,
        tab: ProfileTab,
    ): List<AppEntry> {
        val visibleProfiles = if (showPrivateSpace) profiles else profiles.filter { it.kind != ProfileKind.PRIVATE }
        val kindsBySerial = visibleProfiles.associate { it.serial to it.kind }
        val unavailablePrivate = profiles
            .filter { it.kind == ProfileKind.PRIVATE && (it.paused || !showPrivateSpace) }
            .mapTo(HashSet()) { it.serial }
        val accessible = allApps.filterNot { it.profileSerial in unavailablePrivate }
        return ProfileTab.filter(accessible, kindsBySerial, tab) { it.profileSerial }
            .filterNot { tab == ProfileTab.PRIVATE && it.profilePaused }
    }
}

/**
 * Pure `LazyColumn` index math for the Vertical home list:
 * `[0 = home intro] [1..remainingFavorites] [all-apps header items] [A–Z sections] [hidden apps]`.
 */
internal object VerticalListLayout {
    /** Index where the all-apps region begins (profile switcher when present, else first letter). */
    fun allAppsStart(remainingFavoriteCount: Int): Int = 1 + remainingFavoriteCount.coerceAtLeast(0)

    /** Number of non-section items placed between favorites and the first A–Z letter header. */
    fun allAppsHeaderCount(hasProfileTabs: Boolean, hasProfilePauseRow: Boolean): Int =
        (if (hasProfileTabs) 1 else 0) + (if (hasProfilePauseRow) 1 else 0)

    /** Index of the first item inside `AppSections.items`. */
    fun sectionsStart(remainingFavoriteCount: Int, headerCount: Int): Int =
        allAppsStart(remainingFavoriteCount) + headerCount.coerceAtLeast(0)

    /** Section item offset for [firstVisibleItemIndex], or null while above the A–Z list. */
    fun sectionOffsetAt(firstVisibleItemIndex: Int, sectionsStart: Int): Int? {
        val offset = firstVisibleItemIndex - sectionsStart
        return if (offset >= 0) offset else null
    }

    /** True once the user has scrolled past Favorites into the A–Z section (or below). */
    fun isScrolledIntoAllApps(firstVisibleItemIndex: Int, allAppsStart: Int): Boolean =
        firstVisibleItemIndex >= allAppsStart
}

/**
 * Resolves the back destination inside Settings when a shared subpage (`Hidden apps` / `Customized apps`)
 * was opened from `Home screen` in Vertical mode rather than from `App drawer`.
 */
internal object SettingsReturnPolicy {
    fun returnOverride(from: SettingsPage?, target: SettingsPage): SettingsPage? =
        if (from == SettingsPage.HOME_SCREEN && (target == SettingsPage.HIDDEN_APPS || target == SettingsPage.CUSTOMIZED_APPS)) {
            SettingsPage.HOME_SCREEN
        } else {
            null
        }

    fun backTarget(current: SettingsPage?, returnOverride: SettingsPage?): SettingsPage? =
        returnOverride ?: current?.parent
}
