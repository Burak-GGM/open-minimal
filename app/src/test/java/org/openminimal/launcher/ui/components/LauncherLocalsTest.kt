package org.openminimal.launcher.ui.components

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.NotificationDotKey

class LauncherLocalsTest {
    @Test
    fun notificationDotConfigReadsLiveStateWithoutRecreatingConfig() {
        val counts = mutableStateOf<Map<String, Int>>(emptyMap())
        val config = NotificationDotConfig(enabled = true, showCount = true, counts = counts, iconTinted = true)
        val appA = AppEntry("com.example.a/.Main", "com.example.a", "App A")
        val appB = AppEntry("com.example.b/.Main", "com.example.b", "App B")

        assertEquals(0, config.countFor("com.example.a"))
        assertEquals(0, config.folderCount(listOf(appA, appB)))

        counts.value = mapOf(
            NotificationDotKey.of("com.example.a", null) to 3,
            NotificationDotKey.of("com.example.b", null) to 2,
        )
        assertEquals(3, config.countFor("com.example.a"))
        assertEquals(5, config.folderCount(listOf(appA, appB)))
    }

    @Test
    fun disabledNotificationDotConfigAlwaysReturnsZero() {
        val counts = mutableStateOf(mapOf(NotificationDotKey.of("com.example.a", null) to 4))
        val config = NotificationDotConfig(enabled = false, counts = counts)
        val appA = AppEntry("com.example.a/.Main", "com.example.a", "App A")

        assertEquals(0, config.countFor("com.example.a"))
        assertEquals(0, config.folderCount(listOf(appA)))
    }

    @Test
    fun clockIconStateOnlyReturnsMinuteForResolvedClockPackage() {
        val pkg = mutableStateOf<String?>(null)
        val minute = mutableLongStateOf(42L)
        val state = ClockIconState(pkg, minute)

        assertEquals(0L, state.minuteFor("com.google.android.deskclock"))

        pkg.value = "com.google.android.deskclock"
        assertEquals(42L, state.minuteFor("com.google.android.deskclock"))
        assertEquals(0L, state.minuteFor("com.android.chrome"))

        minute.longValue = 43L
        assertEquals(43L, state.minuteFor("com.google.android.deskclock"))
        assertEquals(0L, state.minuteFor("com.android.chrome"))
    }
}
