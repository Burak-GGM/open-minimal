package org.openminimal.launcher.data

import org.junit.Assert.*
import org.junit.Test

class AppProfileKeyTest {
    private val personal = "org.example/org.example.Main"
    private val work = "$personal#12"

    @Test fun personalKeyRemainsByteForByteCompatible() {
        assertEquals(personal, AppProfileKey.encode(personal))
        assertEquals(AppProfileKey.Decoded(personal, null), AppProfileKey.decode(personal))
    }
    @Test fun workSerialRoundTripsIncludingLongSerials() {
        for (serial in listOf(0L, 12L, Long.MAX_VALUE)) {
            val key = AppProfileKey.encode(personal, serial)
            assertEquals(AppProfileKey.Decoded(personal, serial), AppProfileKey.decode(key))
        }
    }
    @Test fun shortComponentNamesRoundTrip() {
        assertEquals(AppProfileKey.Decoded("pkg/.Main", 5), AppProfileKey.decode("pkg/.Main#5"))
    }
    @Test fun malformedWorkKeysNeverResolveAsPersonal() {
        listOf("$personal#", "$personal#-1", "$personal#abc", "$personal#1#2", "$personal#9223372036854775808",
            "missing-component", "/Main", "pkg/", "pkg/.Main\n#1").forEach { assertNull(it, AppProfileKey.decode(it)) }
    }
    @Test fun iconPacksMatchWorkAndPersonalComponentsIdentically() {
        val filter = IconPackFilter(componentDrawables = mapOf(personal to "icon_main"))
        assertEquals("icon_main", filter.findDrawable(personal))
        assertEquals("icon_main", filter.findDrawable(work))
    }
    @Test fun placementAndHidingAWorkAppDoNotAffectItsPersonalCopy() {
        val settings = LauncherSettings().withPlacement(personal, Placement.VERTICAL_FAVORITES)
            .withPlacement(work, Placement.VERTICAL_FAVORITES).withHidden(work, true)
        assertEquals(listOf(personal), settings.vertical.favorites)
        assertEquals(listOf(work), settings.hiddenApps)
    }
    @Test fun workKeysRoundTripInFoldersOverridesBackupAndLaunchCounts() {
        val other = "org.other/.Main#12"
        val settings = LauncherSettings(
            grid = GridLayoutState(pinned = listOf("folder:work"), folders = mapOf(
                "work" to HomeFolder("work", "Work", listOf(work, other)),
            ), dock = listOf(personal), configured = true),
            vertical = VerticalLayoutState(favorites = listOf(work, personal)),
            appOverrides = mapOf(work to AppOverride(label = "Work mail")),
            hiddenApps = listOf("org.hidden/.Main#12"),
        ).normalized()
        val counts = mapOf(work to 9, personal to 3)
        val result = BackupCodec.decodeBackup(BackupCodec.encodeBackup(
            LauncherBackupPayload(settings = settings, launchCounts = counts),
        )) as BackupImportResult.Success
        assertEquals(settings, result.settings)
        assertEquals(counts, result.launchCounts)
    }

    @Test fun pausedProfileKeysSurviveColdStartButRemovedProfileKeysDoNot() {
        val settings = LauncherSettings(
            grid = GridLayoutState(dock = listOf(work, personal)),
            vertical = VerticalLayoutState(favorites = listOf(work, personal)),
        )
        val pausedKeys = settings.installedKeysIncludingPausedProfiles(setOf(personal), setOf(12L))
        assertEquals(setOf(work, personal), pausedKeys)
        assertEquals(settings.grid.dock, settings.withInstalledApps(pausedKeys).grid.dock)
        val removedKeys = settings.installedKeysIncludingPausedProfiles(setOf(personal), emptySet())
        assertEquals(listOf(personal), settings.withInstalledApps(removedKeys).grid.dock)
    }

    @Test fun restoringPausedProfileRetainsIncomingKeysThatAreNotYetInCurrentSettings() {
        val settings = LauncherSettings(grid = GridLayoutState(dock = listOf(work, personal)),
            appOverrides = mapOf(work to AppOverride(label = "Work mail")))
        val countOnly = "org.other/.Main#12"
        val json = BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings,
            launchCounts = mapOf(work to 4, countOnly to 2)))
        val paused = BackupCodec.decodeBackup(json, setOf(personal), pausedProfileSerials = setOf(12L))
            as BackupImportResult.Success
        assertEquals(settings.grid.dock, paused.settings.grid.dock)
        assertEquals(settings.appOverrides, paused.settings.appOverrides)
        assertEquals(mapOf(work to 4, countOnly to 2), paused.launchCounts)
        assertTrue(paused.skippedApps.isEmpty())
        val removed = BackupCodec.decodeBackup(json, setOf(personal)) as BackupImportResult.Success
        assertEquals(listOf(personal), removed.settings.grid.dock)
        assertEquals(emptyMap<String, Int>(), removed.launchCounts)
    }
}
