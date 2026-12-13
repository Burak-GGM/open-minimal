package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalFoldersTest {
    private val first = "a.one/.Main"
    private val second = "a.two/.Main"
    private val third = "a.three/.Main"
    private val initial = LauncherSettings(
        grid = GridLayoutState(pinned = listOf(third, second, first), configured = true),
        vertical = VerticalLayoutState(favorites = listOf(first, second, third), configured = true),
    )

    @Test
    fun groupingKeepsTargetSlotAndDoesNotChangeGrid() {
        val grouped = initial.withVerticalFavoriteGrouped(first, third, "Group")
        val folder = grouped.vertical.folders.values.single()
        assertEquals(listOf(second, folder.key), grouped.vertical.favorites)
        assertEquals(listOf(third, first), folder.apps)
        assertEquals(initial.grid, grouped.grid)
        assertSame(grouped, grouped.withVerticalFavoriteGrouped(folder.key, second, "Group"))

        val added = grouped.withVerticalFavoriteGrouped(second, folder.key, "Group")
        assertEquals(listOf(folder.key), added.vertical.favorites)
        assertEquals(listOf(third, first, second), added.vertical.folders.getValue(folder.id).apps)
        assertEquals(setOf(Placement.GRID_HOME, Placement.VERTICAL_FAVORITES), added.placements(first))
        assertSame(added, added.withPlacement(first, Placement.VERTICAL_FAVORITES))
    }

    @Test
    fun renamingAndExtractingFromTwoMemberGroupReturnsPartnerToItsSlot() {
        val grouped = initial.withVerticalFavoriteGrouped(third, second, "Group")
        val folder = grouped.vertical.folders.values.single()
        val renamed = grouped.withVerticalFolderRenamed(folder.key, " Reading ", "Group")
        assertEquals("Reading", renamed.vertical.folders.getValue(folder.id).name)
        assertEquals("Group", renamed.withVerticalFolderRenamed(folder.key, " ", "Group").vertical.folders.getValue(folder.id).name)

        val extracted = renamed.withVerticalFavoriteMovedOut(third)
        assertEquals(listOf(first, second, third), extracted.vertical.favorites)
        assertTrue(extracted.vertical.folders.isEmpty())
    }

    @Test
    fun draggingAnAppOutOfAFolderPlacesItNextToTheChosenFavorite() {
        val fourth = "a.four/.Main"
        val start = initial.copy(vertical = initial.vertical.copy(favorites = listOf(first, second, third, fourth)))
        val pair = start.withVerticalFavoriteGrouped(third, second, "Group")
        val grouped = pair.withVerticalFavoriteGrouped(fourth, pair.vertical.folders.values.single().key, "Group")
        val folder = grouped.vertical.folders.values.single()
        assertEquals(listOf(first, folder.key), grouped.vertical.favorites)
        assertEquals(listOf(second, third, fourth), folder.apps)

        val before = grouped.withVerticalFavoriteMovedOut(third, anchor = first, after = false)
        assertEquals(listOf(third, first, folder.key), before.vertical.favorites)
        assertEquals(listOf(second, fourth), before.vertical.folders.getValue(folder.id).apps)

        val atEnd = grouped.withVerticalFavoriteMovedOut(second, anchor = folder.key, after = true)
        assertEquals(listOf(first, folder.key, second), atEnd.vertical.favorites)

        // Leaving one app behind dissolves the folder into that app, in the folder's slot.
        val dissolved = before.withVerticalFavoriteMovedOut(fourth, anchor = first, after = true)
        assertEquals(listOf(third, first, fourth, second), dissolved.vertical.favorites)
        assertTrue(dissolved.vertical.folders.isEmpty())

        assertSame(grouped, grouped.withVerticalFavoriteMovedOut(third, anchor = "gone"))
    }

    @Test
    fun aFolderAppDroppedOnAnotherFavoriteJoinsIt() {
        val fourth = "a.four/.Main"
        val start = initial.copy(vertical = initial.vertical.copy(favorites = listOf(first, second, third, fourth)))
        val grouped = start.withVerticalFavoriteGrouped(third, second, "Group")
        val regrouped = grouped.withVerticalFolderAppGrouped(third, fourth, "Group")
        val newFolder = regrouped.vertical.folders.values.single { fourth in it.apps }
        // The source folder dissolves to its last app; the new one takes the target's slot.
        assertEquals(listOf(first, second, newFolder.key), regrouped.vertical.favorites)
        assertEquals(listOf(fourth, third), newFolder.apps)
        assertEquals(1, regrouped.vertical.folders.size)
    }

    @Test
    fun aDropOnAMissingTargetLeavesTheFavoriteInItsFolder() {
        val grouped = initial.withVerticalFavoriteGrouped(third, second, "Group")

        assertSame(grouped, grouped.withVerticalFolderAppGrouped(third, "gone/.App", "Group"))
    }

    @Test
    fun aStaleFolderDropCannotGroupAnAppThatAlreadyLeftItsFolder() {
        assertSame(initial, initial.withVerticalFolderAppGrouped(third, first, "Group"))
    }

    @Test
    fun backupPreservesGroupsAndPrunesMissingMembers() {
        val grouped = initial.withVerticalFavoriteGrouped(first, second, "Group")
        val payload = BackupCodec.encodeBackup(LauncherBackupPayload(settings = grouped))
        val restored = BackupCodec.decodeBackup(payload) as BackupImportResult.Success
        assertEquals(grouped.vertical, restored.settings.vertical)
        assertEquals(grouped.grid, restored.settings.grid)

        val trimmed = BackupCodec.decodeBackup(payload, installedApps = setOf(first, third)) as BackupImportResult.Success
        assertEquals(listOf(first, third), trimmed.settings.vertical.favorites)
        assertTrue(trimmed.settings.vertical.folders.isEmpty())
        assertEquals(setOf(second), trimmed.skippedApps)
    }

    @Test
    fun uninstallAndHideDissolveAGroupAndRemoveOwnedShortcuts() {
        val shortcut = PinnedShortcutKey.encode("a.one", "page")
        val favorites = initial.copy(
            vertical = initial.vertical.copy(favorites = listOf(first, second, third, shortcut)),
            pinnedShortcuts = mapOf(shortcut to PinnedShortcut("Page")),
        )
        val pair = favorites.withVerticalFavoriteGrouped(first, second, "Group")
        val folder = pair.vertical.folders.values.single()
        val grouped = pair.withVerticalFavoriteGrouped(shortcut, folder.key, "Group")
        assertEquals(setOf(shortcut), grouped.referencedShortcutKeys())
        val cleaned = RemovedPackage("a.one", null).clean(grouped)
        assertEquals(listOf(second, third), cleaned.vertical.favorites)
        assertTrue(cleaned.vertical.folders.isEmpty())
        assertTrue(cleaned.pinnedShortcuts.isEmpty())
        assertEquals(listOf(second, third, shortcut), pair.withHidden(first, true).vertical.favorites)
    }

    @Test
    fun folderAppsReorderInsideTheirFolderOnly() {
        val folder = HomeFolder("f1", "Group", listOf(second, first, third))
        val grouped = initial.copy(
            vertical = VerticalLayoutState(favorites = listOf(folder.key), folders = mapOf(folder.id to folder), configured = true),
        )

        val down = grouped.withVerticalFolderAppMovedTo(second, third)
        assertEquals(listOf(first, third, second), down.vertical.folders.getValue(folder.id).apps)
        assertEquals(grouped.vertical.favorites, down.vertical.favorites)
        val up = grouped.withVerticalFolderAppMovedTo(third, second)
        assertEquals(listOf(third, second, first), up.vertical.folders.getValue(folder.id).apps)

        assertSame(grouped, grouped.withVerticalFolderAppMovedTo(first, first))
        assertSame(grouped, grouped.withVerticalFolderAppMovedTo(first, "missing/.Main"))
        assertSame(initial, initial.withVerticalFolderAppMovedTo(first, second))
    }
}
