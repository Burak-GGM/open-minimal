package org.openminimal.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.data.ProfileTab
import org.openminimal.launcher.ui.SettingsPage

class VerticalAllAppsModelTest {
    private val personalApp = AppEntry(key = "com.a/.Main", packageName = "com.a", label = "Alpha")
    private val cloneApp = AppEntry(key = "com.a/.Main#10", packageName = "com.a", label = "Alpha Clone", profileSerial = 10L)
    private val workApp = AppEntry(key = "com.w/.Main#20", packageName = "com.w", label = "Work Mail", profileSerial = 20L)
    private val privateApp = AppEntry(key = "com.p/.Main#30", packageName = "com.p", label = "Vault", profileSerial = 30L)
    private val pausedPrivateApp = privateApp.copy(profilePaused = true)

    private val cloneProfile = VerticalProfileInfo(serial = 10L, kind = ProfileKind.CLONE, paused = false)
    private val workProfile = VerticalProfileInfo(serial = 20L, kind = ProfileKind.WORK, paused = false)
    private val privateProfile = VerticalProfileInfo(serial = 30L, kind = ProfileKind.PRIVATE, paused = false)

    @Test
    fun availableTabsHidePrivateWhenSettingIsOffAndStayEmptyForPersonalOnly() {
        assertEquals(emptyList<ProfileTab>(), VerticalAllAppsProfiles.availableTabs(emptyList(), showPrivateSpace = true))
        assertEquals(emptyList<ProfileTab>(), VerticalAllAppsProfiles.availableTabs(listOf(cloneProfile), showPrivateSpace = true))
        assertEquals(
            listOf(ProfileTab.PERSONAL, ProfileTab.WORK),
            VerticalAllAppsProfiles.availableTabs(listOf(workProfile, privateProfile), showPrivateSpace = false),
        )
        assertEquals(
            listOf(ProfileTab.PERSONAL, ProfileTab.WORK, ProfileTab.PRIVATE),
            VerticalAllAppsProfiles.availableTabs(listOf(workProfile, privateProfile), showPrivateSpace = true),
        )
    }

    @Test
    fun resolveTabFallsBackToPersonalWhenSelectedTabDisappears() {
        val available = listOf(ProfileTab.PERSONAL, ProfileTab.WORK)
        assertEquals(ProfileTab.WORK, VerticalAllAppsProfiles.resolveTab(ProfileTab.WORK, available))
        assertEquals(ProfileTab.PERSONAL, VerticalAllAppsProfiles.resolveTab(ProfileTab.PRIVATE, available))
        assertEquals(ProfileTab.PERSONAL, VerticalAllAppsProfiles.resolveTab(ProfileTab.WORK, emptyList()))
    }

    @Test
    fun pausedStateTracksOnlyMatchingVisibleProfiles() {
        val pausedWork = workProfile.copy(paused = true)
        val lockedPrivate = privateProfile.copy(paused = true)
        val profiles = listOf(pausedWork, lockedPrivate)

        assertFalse(VerticalAllAppsProfiles.isTabPaused(profiles, showPrivateSpace = true, ProfileTab.PERSONAL))
        assertTrue(VerticalAllAppsProfiles.isTabPaused(profiles, showPrivateSpace = true, ProfileTab.WORK))
        assertTrue(VerticalAllAppsProfiles.isTabPaused(profiles, showPrivateSpace = true, ProfileTab.PRIVATE))
        assertFalse(VerticalAllAppsProfiles.isTabPaused(profiles, showPrivateSpace = false, ProfileTab.PRIVATE))
    }

    @Test
    fun appsForTabSeparatesPersonalWorkAndPrivateAndNeverLeaksLockedPrivateApps() {
        val profiles = listOf(cloneProfile, workProfile, privateProfile)
        val all = listOf(personalApp, cloneApp, workApp, privateApp)

        assertEquals(
            listOf(personalApp, cloneApp),
            VerticalAllAppsProfiles.appsForTab(all, profiles, showPrivateSpace = true, ProfileTab.PERSONAL),
        )
        assertEquals(
            listOf(workApp),
            VerticalAllAppsProfiles.appsForTab(all, profiles, showPrivateSpace = true, ProfileTab.WORK),
        )
        assertEquals(
            listOf(privateApp),
            VerticalAllAppsProfiles.appsForTab(all, profiles, showPrivateSpace = true, ProfileTab.PRIVATE),
        )
        assertEquals(
            emptyList<AppEntry>(),
            VerticalAllAppsProfiles.appsForTab(all, profiles, showPrivateSpace = false, ProfileTab.PRIVATE),
        )

        val lockedProfiles = listOf(workProfile, privateProfile.copy(paused = true))
        assertEquals(
            emptyList<AppEntry>(),
            VerticalAllAppsProfiles.appsForTab(listOf(personalApp, workApp, pausedPrivateApp), lockedProfiles, showPrivateSpace = true, ProfileTab.PRIVATE),
        )
    }

    @Test
    fun listIndexMathAccountsForRemainingFavoritesAndAllAppsHeaders() {
        assertEquals(1, VerticalListLayout.allAppsStart(remainingFavoriteCount = 0))
        assertEquals(4, VerticalListLayout.allAppsStart(remainingFavoriteCount = 3))

        assertEquals(0, VerticalListLayout.allAppsHeaderCount(hasProfileTabs = false, hasProfilePauseRow = false))
        assertEquals(1, VerticalListLayout.allAppsHeaderCount(hasProfileTabs = true, hasProfilePauseRow = false))
        assertEquals(2, VerticalListLayout.allAppsHeaderCount(hasProfileTabs = true, hasProfilePauseRow = true))

        val sectionsStart = VerticalListLayout.sectionsStart(remainingFavoriteCount = 2, headerCount = 2)
        assertEquals(5, sectionsStart)
        assertNull(VerticalListLayout.sectionOffsetAt(firstVisibleItemIndex = 0, sectionsStart = sectionsStart))
        assertNull(VerticalListLayout.sectionOffsetAt(firstVisibleItemIndex = 4, sectionsStart = sectionsStart))
        assertEquals(0, VerticalListLayout.sectionOffsetAt(firstVisibleItemIndex = 5, sectionsStart = sectionsStart))
        assertEquals(7, VerticalListLayout.sectionOffsetAt(firstVisibleItemIndex = 12, sectionsStart = sectionsStart))

        assertFalse(VerticalListLayout.isScrolledIntoAllApps(firstVisibleItemIndex = 0, allAppsStart = 1))
        assertTrue(VerticalListLayout.isScrolledIntoAllApps(firstVisibleItemIndex = 1, allAppsStart = 1))
        assertFalse(VerticalListLayout.isScrolledIntoAllApps(firstVisibleItemIndex = 2, allAppsStart = 3))
        assertTrue(VerticalListLayout.isScrolledIntoAllApps(firstVisibleItemIndex = 3, allAppsStart = 3))
    }

    @Test
    fun settingsReturnPolicyPreservesHomeScreenOriginOnlyForSharedAppManagementPages() {
        assertEquals(
            SettingsPage.HOME_SCREEN,
            SettingsReturnPolicy.returnOverride(SettingsPage.HOME_SCREEN, SettingsPage.HIDDEN_APPS),
        )
        assertEquals(
            SettingsPage.HOME_SCREEN,
            SettingsReturnPolicy.returnOverride(SettingsPage.HOME_SCREEN, SettingsPage.CUSTOMIZED_APPS),
        )
        assertNull(SettingsReturnPolicy.returnOverride(SettingsPage.DRAWER, SettingsPage.HIDDEN_APPS))
        assertNull(SettingsReturnPolicy.returnOverride(null, SettingsPage.HIDDEN_APPS))
        assertNull(SettingsReturnPolicy.returnOverride(SettingsPage.HOME_SCREEN, SettingsPage.GESTURES))

        assertEquals(
            SettingsPage.HOME_SCREEN,
            SettingsReturnPolicy.backTarget(SettingsPage.HIDDEN_APPS, SettingsPage.HOME_SCREEN),
        )
        assertEquals(
            SettingsPage.DRAWER,
            SettingsReturnPolicy.backTarget(SettingsPage.HIDDEN_APPS, null),
        )
        assertNull(SettingsReturnPolicy.backTarget(SettingsPage.ROOT, null))
    }
}
