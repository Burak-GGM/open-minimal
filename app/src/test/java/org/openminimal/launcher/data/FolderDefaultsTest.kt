package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.json.JSONObject
import org.junit.Assert.assertSame
import org.junit.Test

class FolderDefaultsTest {
    private val stackPrimary = FolderAppearance(FolderColor.PRIMARY, FolderPreviewStyle.STACK, FolderLabel.HIDE)

    @Test
    fun uncustomizedFolderFollowsEveryDefault() {
        assertEquals(stackPrimary, FolderAppearance().resolved(stackPrimary))
    }

    @Test
    fun explicitFolderFieldsBeatTheDefaults() {
        val own = FolderAppearance(FolderColor.TERTIARY, FolderPreviewStyle.GRID, FolderLabel.SHOW)
        assertEquals(own, own.resolved(stackPrimary))
    }

    @Test
    fun fieldsResolveIndependently() {
        val own = FolderAppearance(color = FolderColor.SECONDARY)
        assertEquals(
            FolderAppearance(FolderColor.SECONDARY, FolderPreviewStyle.STACK, FolderLabel.HIDE),
            own.resolved(stackPrimary),
        )
    }

    @Test
    fun unsetDefaultsDrawAsGridAndKeepAutoColourAndLabel() {
        val resolved = FolderAppearance().resolved(FolderAppearance())
        assertEquals(FolderPreviewStyle.GRID, resolved.preview)
        assertEquals(FolderColor.AUTO, resolved.color)
        assertEquals(FolderLabel.AUTO, resolved.label)
    }

    @Test
    fun withDefaultsKeepsTheSameInstanceWhenNothingChanges() {
        val folder = HomeFolder("f1", "Games", listOf("a", "b"), FolderAppearance(FolderColor.PRIMARY, FolderPreviewStyle.GRID, FolderLabel.SHOW))
        assertSame(folder, folder.withDefaults(stackPrimary))
        assertEquals(
            FolderAppearance(FolderColor.PRIMARY, FolderPreviewStyle.STACK, FolderLabel.SHOW),
            folder.copy(appearance = folder.appearance.copy(preview = FolderPreviewStyle.AUTO)).withDefaults(stackPrimary).appearance,
        )
    }

    @Test
    fun backupRoundTripsTheDefaultsAndOldBackupsFallBackToAuto() {
        val settings = LauncherSettings(
            appearance = AppearanceSettings(defaultFolderAppearance = stackPrimary, synthesizeMonochromeIcons = false),
        )
        val raw = BackupCodec.encodeBackup(LauncherBackupPayload(settings = settings))
        val restored = (BackupCodec.decodeBackup(raw) as BackupImportResult.Success).settings.appearance
        assertEquals(stackPrimary, restored.defaultFolderAppearance)
        assertEquals(false, restored.synthesizeMonochromeIcons)

        val old = JSONObject(raw)
        old.getJSONObject("settings").getJSONObject("appearance").run {
            remove("folderDefaultColor"); remove("folderDefaultPreview"); remove("folderDefaultLabel"); remove("synthesizeMonochromeIcons")
        }
        val legacy = (BackupCodec.decodeBackup(old.toString()) as BackupImportResult.Success).settings.appearance
        assertEquals(FolderAppearance(), legacy.defaultFolderAppearance)
        assertEquals(true, legacy.synthesizeMonochromeIcons)
    }
}
