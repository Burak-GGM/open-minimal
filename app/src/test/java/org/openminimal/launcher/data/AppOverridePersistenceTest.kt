package org.openminimal.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppOverridePersistenceTest {
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("override-test").toFile(), "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        file.parentFile?.deleteRecursively()
    }

    private fun openRepository(): SettingsRepository {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
        scopes.clear()
        val job = Job()
        scopes += job
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        return SettingsRepository(store)
    }

    @Test
    fun codecRoundTripsSpecialCharactersUnicodeAndPartialOverrides() {
        val original = mapOf(
            "com.example.cam/.Main" to AppOverride(
                label = "Photo\tTab & Slash\\Name",
                icon = CustomIconRef.Pack("com.pack.minimal", "ic_camera_alt"),
            ),
            "com.example.mail/.Inbox" to AppOverride(
                label = "البريد • Günlük ✉️",
                icon = null,
            ),
            "com.example.notes/.Home" to AppOverride(
                label = null,
                icon = CustomIconRef.Pack("com.pack.delta", "ic_notes"),
            ),
            "com.example.blank/.Skip" to AppOverride(label = "   ", icon = CustomIconRef.Pack("", "bad")),
        )

        val encoded = AppOverrideCodec.encode(original)
        val decoded = AppOverrideCodec.decode(encoded)

        assertEquals(3, decoded.size)
        assertEquals("Photo\tTab & Slash\\Name", decoded["com.example.cam/.Main"]?.label)
        assertEquals(CustomIconRef.Pack("com.pack.minimal", "ic_camera_alt"), decoded["com.example.cam/.Main"]?.icon)
        assertEquals("البريد • Günlük ✉️", decoded["com.example.mail/.Inbox"]?.label)
        assertNull(decoded["com.example.mail/.Inbox"]?.icon)
        assertNull(decoded["com.example.notes/.Home"]?.label)
        assertEquals(CustomIconRef.Pack("com.pack.delta", "ic_notes"), decoded["com.example.notes/.Home"]?.icon)
        assertNull(decoded["com.example.blank/.Skip"])
    }

    @Test
    fun codecIgnoresMalformedLinesGracefully() {
        val raw = "broken_line_no_tabs\n\ncom.a/.A\tRenamed\t\t\nbad\tonly_two"
        val decoded = AppOverrideCodec.decode(raw)
        assertEquals(mapOf("com.a/.A" to AppOverride(label = "Renamed")), decoded)
    }

    @Test
    fun overridesIconPackAndNotificationDotSettingsSurviveRestart() = runBlocking {
        val overrides = mapOf(
            "com.a/.Main" to AppOverride(label = "Work Mail", icon = CustomIconRef.Pack("com.pack.one", "ic_mail")),
            "com.b/.Home" to AppOverride(label = "Browser"),
        )
        val repo = openRepository()
        repo.update {
            it.copy(
                appOverrides = overrides,
                appearance = it.appearance.copy(
                    iconPackPackage = "com.pack.one",
                    iconPackMaskUnsupported = false,
                    showNotificationDots = true,
                    showNotificationCount = true,
                    showNotificationPreviews = true,
                    iconTintedDots = true,
                ),
            )
        }

        val restored = openRepository().settings.first()
        assertEquals(overrides, restored.appOverrides)
        assertEquals("com.pack.one", restored.appearance.iconPackPackage)
        assertFalse(restored.appearance.iconPackMaskUnsupported)
        assertTrue(restored.appearance.showNotificationDots)
        assertTrue(restored.appearance.showNotificationCount)
        assertTrue(restored.appearance.showNotificationPreviews)
        assertTrue(restored.appearance.iconTintedDots)

        // Resetting overrides and icon pack clears stored keys cleanly.
        openRepository().update {
            it.copy(
                appOverrides = emptyMap(),
                appearance = it.appearance.copy(
                    iconPackPackage = null,
                    iconPackMaskUnsupported = true,
                    showNotificationDots = false,
                    showNotificationCount = false,
                    showNotificationPreviews = false,
                    iconTintedDots = false,
                ),
            )
        }
        val cleared = openRepository().settings.first()
        assertTrue(cleared.appOverrides.isEmpty())
        assertNull(cleared.appearance.iconPackPackage)
        assertTrue(cleared.appearance.iconPackMaskUnsupported)
        assertFalse(cleared.appearance.showNotificationDots)
        assertFalse(cleared.appearance.showNotificationCount)
        assertFalse(cleared.appearance.showNotificationPreviews)
        assertFalse(cleared.appearance.iconTintedDots)
    }

    @Test
    fun searchMatchesRenamedAppByBothCustomAndOriginalLabel() {
        val renamed = AppEntry(
            key = "com.android.chrome/.Main",
            packageName = "com.android.chrome",
            label = "Web Browser",
            originalLabel = "Chrome",
        )
        val other = AppEntry(
            key = "com.example.calc/.Calc",
            packageName = "com.example.calc",
            label = "Calculator",
        )
        assertEquals(listOf(renamed), AppSearch.filter(listOf(other, renamed), "web"))
        assertEquals(listOf(renamed), AppSearch.filter(listOf(other, renamed), "chrome"))
    }

    @Test
    fun iconRenderRequestCacheKeyDistinguishesPackAndCustomOverrides() {
        val base = IconRenderRequest(ResolvedIconTreatment.NATIVE, ResolvedIconShape.SYSTEM)
        val withPack = base.copy(iconPackPackage = "com.pack.one", iconPackMaskUnsupported = true, iconPackRevision = 1)
        val withPackNoMask = withPack.copy(iconPackMaskUnsupported = false)
        val withPackUpdated = withPack.copy(iconPackRevision = 2)
        val withCustom = base.copy(customIcon = CustomIconRef.Pack("com.pack.two", "ic_star"))

        val keyBase = base.cacheKey("a/.A", 1)
        val keyPack = withPack.cacheKey("a/.A", 1)
        val keyNoMask = withPackNoMask.cacheKey("a/.A", 1)
        val keyUpdated = withPackUpdated.cacheKey("a/.A", 1)
        val keyCustom = withCustom.cacheKey("a/.A", 1)

        assertNotEquals(keyBase, keyPack)
        assertNotEquals(keyPack, keyNoMask)
        assertNotEquals(keyPack, keyUpdated)
        assertNotEquals(keyPack, keyCustom)
        assertNotEquals(keyBase, keyCustom)
    }
}
