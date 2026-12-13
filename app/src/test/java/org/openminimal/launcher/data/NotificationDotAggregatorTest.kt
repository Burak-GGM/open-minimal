package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDotAggregatorTest {

    @Test
    fun aggregatesPerPackageCountsAndFiltersSummaryOngoingAndSelf() {
        val signals = listOf(
            // Chat app with a group summary + 2 individual messages (one with badgeCount = 3)
            NotificationSignal(packageName = "com.chat.app", key = "chat:summary", isGroupSummary = true),
            NotificationSignal(packageName = "com.chat.app", key = "chat:1", badgeCount = 1),
            NotificationSignal(packageName = "com.chat.app", key = "chat:2", badgeCount = 3),
            // Mail app with 1 regular notification
            NotificationSignal(packageName = "com.mail.app", key = "mail:1", badgeCount = 1),
            // Persistent foreground VPN service (ongoing + non-clearable) should not show a dot
            NotificationSignal(packageName = "com.vpn.app", key = "vpn:fg", isOngoing = true, isClearable = false),
            // Ongoing but clearable notification still counts
            NotificationSignal(packageName = "com.timer.app", key = "timer:1", isOngoing = true, isClearable = true),
            // Launcher's own package is excluded
            NotificationSignal(packageName = "org.openminimal.launcher", key = "self:1"),
            // Blank package/key entries are ignored
            NotificationSignal(packageName = "", key = "blank:pkg"),
            NotificationSignal(packageName = "com.bad.app", key = ""),
        )

        val counts = NotificationDotAggregator.aggregate(
            signals = signals,
            excludedPackage = "org.openminimal.launcher",
        )

        assertEquals(
            mapOf(
                "com.chat.app" to 4,
                "com.mail.app" to 1,
                "com.timer.app" to 1,
            ),
            counts,
        )
    }

    @Test
    fun deduplicatesRepeatedKeysUsingLatestSignal() {
        val signals = listOf(
            NotificationSignal(packageName = "com.chat.app", key = "k1", badgeCount = 1),
            NotificationSignal(packageName = "com.chat.app", key = "k1", badgeCount = 5),
            NotificationSignal(packageName = "com.chat.app", key = "k2", badgeCount = 0),
        )
        val counts = NotificationDotAggregator.aggregate(signals)
        // k1 takes latest value (5), k2 coerces 0 to at least 1 -> total 6.
        assertEquals(mapOf("com.chat.app" to 6), counts)
    }

    @Test
    fun formatBadgeCountCapsAtNinetyNinePlus() {
        assertEquals("", NotificationDotAggregator.formatBadgeCount(0))
        assertEquals("", NotificationDotAggregator.formatBadgeCount(-2))
        assertEquals("1", NotificationDotAggregator.formatBadgeCount(1))
        assertEquals("42", NotificationDotAggregator.formatBadgeCount(42))
        assertEquals("99", NotificationDotAggregator.formatBadgeCount(99))
        assertEquals("99+", NotificationDotAggregator.formatBadgeCount(100))
        assertEquals("99+", NotificationDotAggregator.formatBadgeCount(999))
    }

    @Test
    fun checksNotificationListenerEnabledSettingString() {
        val setting = "com.other.app/com.other.Listener:org.openminimal.launcher.dev/org.openminimal.launcher.system.LauncherNotificationListener"
        assertTrue(NotificationDotAggregator.isPackageEnabledInSetting(setting, "org.openminimal.launcher.dev"))
        assertTrue(NotificationDotAggregator.isPackageEnabledInSetting(setting, "com.other.app"))
        assertFalse(NotificationDotAggregator.isPackageEnabledInSetting(setting, "org.openminimal.launcher"))
        assertFalse(NotificationDotAggregator.isPackageEnabledInSetting(null, "org.openminimal.launcher"))
        assertFalse(NotificationDotAggregator.isPackageEnabledInSetting("", "org.openminimal.launcher"))
    }

    @Test
    fun countsSamePackageSeparatelyPerProfile() {
        val counts = NotificationDotAggregator.aggregate(
            listOf(
                NotificationSignal(packageName = "com.slack", key = "p:1"),
                NotificationSignal(packageName = "com.slack", key = "w:1", badgeCount = 3, profileSerial = 10),
                NotificationSignal(packageName = "com.slack", key = "w:2", profileSerial = 10),
            ),
        )
        assertEquals(1, counts[NotificationDotKey.of("com.slack", null)])
        assertEquals(4, counts[NotificationDotKey.of("com.slack", 10)])
        assertEquals(null, counts[NotificationDotKey.of("com.slack", 11)])
    }

    private fun app(pkg: String, serial: Long? = null, cls: String = ".Main") =
        AppEntry(key = AppProfileKey.encode("$pkg/$cls", serial), packageName = pkg, label = pkg)

    @Test
    fun folderUnreadCountSumsItsAppsPerProfile() {
        val counts = mapOf(
            NotificationDotKey.of("com.chat", null) to 2,
            NotificationDotKey.of("com.chat", 10) to 5,
            NotificationDotKey.of("com.mail", null) to 1,
            NotificationDotKey.of("com.other", null) to 9,
        )
        // Work chat is a different app from personal chat: only the personal copy is in this folder.
        val folder = listOf(app("com.chat"), app("com.mail"), app("com.quiet"))
        assertEquals(3, NotificationDotAggregator.folderUnreadCount(folder, counts))
        assertEquals(5, NotificationDotAggregator.folderUnreadCount(listOf(app("com.chat", 10)), counts))
        assertEquals(0, NotificationDotAggregator.folderUnreadCount(listOf(app("com.quiet")), counts))
        assertEquals(0, NotificationDotAggregator.folderUnreadCount(emptyList(), counts))
        assertEquals(0, NotificationDotAggregator.folderUnreadCount(folder, emptyMap()))
    }

    @Test
    fun folderUnreadCountSkipsShortcutsCountsAnAppOnceAndCapsOverflow() {
        val counts = mapOf("com.chat" to 4, "com.big" to Int.MAX_VALUE, "com.big2" to 7)
        val shortcut = AppEntry(
            key = PinnedShortcutKey.encode("com.chat", "room"),
            packageName = "com.chat",
            label = "Room",
        )
        // Two activities of one app share a package count: it is added once. A shortcut owns no dot.
        val folder = listOf(app("com.chat"), app("com.chat", cls = ".Other"), shortcut)
        assertEquals(4, NotificationDotAggregator.folderUnreadCount(folder, counts))
        assertEquals(Int.MAX_VALUE, NotificationDotAggregator.folderUnreadCount(listOf(app("com.big"), app("com.big2")), counts))
    }
}
