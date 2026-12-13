package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileTabTest {
    @Test fun userTypesMapToKinds() {
        assertEquals(ProfileKind.PRIVATE, ProfileKind.fromUserType("android.os.usertype.profile.PRIVATE"))
        assertEquals(ProfileKind.CLONE, ProfileKind.fromUserType("android.os.usertype.profile.CLONE"))
        assertEquals(ProfileKind.WORK, ProfileKind.fromUserType("android.os.usertype.profile.MANAGED"))
        assertEquals(ProfileKind.WORK, ProfileKind.fromUserType(null))
    }

    @Test fun clonesDoNotCreateTabs() {
        assertEquals(emptyList<ProfileTab>(), ProfileTab.available(listOf(ProfileKind.CLONE)))
        assertEquals(listOf(ProfileTab.PERSONAL, ProfileTab.PRIVATE), ProfileTab.available(listOf(ProfileKind.CLONE, ProfileKind.PRIVATE)))
        assertEquals(
            listOf(ProfileTab.PERSONAL, ProfileTab.WORK, ProfileTab.PRIVATE),
            ProfileTab.available(listOf(ProfileKind.PRIVATE, ProfileKind.WORK, ProfileKind.WORK)),
        )
    }

    @Test fun appsAreSplitByProfileKind() {
        val apps = listOf("personal" to null, "work" to 10L, "private" to 1000L, "clone" to 20L, "unknown" to 99L)
        val kinds = mapOf(10L to ProfileKind.WORK, 1000L to ProfileKind.PRIVATE, 20L to ProfileKind.CLONE)
        fun names(tab: ProfileTab) = ProfileTab.filter(apps, kinds, tab) { it.second }.map { it.first }
        assertEquals(listOf("personal", "clone"), names(ProfileTab.PERSONAL))
        assertEquals(listOf("work", "unknown"), names(ProfileTab.WORK))
        assertEquals(listOf("private"), names(ProfileTab.PRIVATE))
    }
}
