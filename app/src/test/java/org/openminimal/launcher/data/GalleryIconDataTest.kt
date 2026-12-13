package org.openminimal.launcher.data

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryIconDataTest {
    @Test fun centersLandscapeAndPortraitCropsAndBoundsLargeDecodes() {
        assertEquals(GalleryIconData.Crop(480, 320, 80, 0, 320), GalleryIconData.centeredCrop(600, 400))
        assertEquals(GalleryIconData.Crop(320, 480, 0, 80, 320), GalleryIconData.centeredCrop(400, 600))
        assertEquals(GalleryIconData.Crop(640, 320, 160, 0, 320), GalleryIconData.centeredCrop(10000, 5000))
        assertEquals(GalleryIconData.Crop(4096, 1, 2047, 0, 1), GalleryIconData.centeredCrop(100000, 1))
    }

    @Test fun acceptsOnlyBoundedSquarePngAssetsWithMatchingIds() {
        val png = png(160)
        val id = GalleryIconData.id(png)
        assertArrayEquals(png, GalleryIconData.decode(id, GalleryIconData.encode(png)))
        assertNull(GalleryIconData.decode("0".repeat(64), GalleryIconData.encode(png)))
        assertNull(GalleryIconData.decode(id, "invalid?"))
        assertFalse(GalleryIconData.isId("../icon"))
        val wrongSize = png(161)
        assertNull(GalleryIconData.decode(GalleryIconData.id(wrongSize), GalleryIconData.encode(wrongSize)))
    }

    @Test fun truncatedPngInBackupFallsBackToTheDefaultIconAndKeepsTheLabel() {
        val valid = png(160)
        val truncated = valid.copyOf(24)
        val id = GalleryIconData.id(truncated)
        val app = "com.a/.Main"
        val backup = LauncherBackupPayload(
            LauncherSettings(appOverrides = mapOf(app to AppOverride("Custom A", CustomIconRef.Gallery(id)))),
            galleryIcons = mapOf(id to truncated),
        )
        val restored = BackupCodec.decodeBackup(BackupCodec.encodeBackup(backup)) as BackupImportResult.Success
        assertEquals(AppOverride(label = "Custom A"), restored.settings.appOverrides[app])
        assertTrue(restored.galleryIcons.isEmpty())

        val badCrc = valid.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
        assertNull(GalleryIconData.decode(GalleryIconData.id(badCrc), GalleryIconData.encode(badCrc)))
        val trailing = valid + byteArrayOf(0)
        assertNull(GalleryIconData.decode(GalleryIconData.id(trailing), GalleryIconData.encode(trailing)))
        val headerAndEndOnly = valid.copyOf(33) + valid.copyOfRange(valid.size - 12, valid.size)
        assertNull(GalleryIconData.decode(GalleryIconData.id(headerAndEndOnly), GalleryIconData.encode(headerAndEndOnly)))
    }

    @Test fun oldBackupWithoutGalleryIconsSectionStillRestoresPackAndLabelOverrides() {
        val app = "com.a/.Main"
        val pack = CustomIconRef.Pack("example.pack", "ic_a")
        val legacyJson = """
            {
              "format": "openminimal_backup",
              "version": 1,
              "settings": {
                "appOverrides": [
                  {
                    "key": "$app",
                    "label": "Renamed",
                    "iconPackPackage": "${pack.packPackage}",
                    "iconDrawableName": "${pack.drawableName}"
                  }
                ]
              }
            }
        """.trimIndent()
        val restored = BackupCodec.decodeBackup(legacyJson) as BackupImportResult.Success
        assertEquals(AppOverride(label = "Renamed", icon = pack), restored.settings.appOverrides[app])
        assertTrue(restored.galleryIcons.isEmpty())
    }

    @Test fun settingsAndBackupsRoundTripGalleryAndPackOverrides() {
        val png = png(160)
        val id = GalleryIconData.id(png)
        val a = "com.a/.Main"
        val b = "com.b/.Main"
        val overrides = mapOf(
            a to AppOverride("Custom A", CustomIconRef.Gallery(id)),
            b to AppOverride(icon = CustomIconRef.Pack("example.pack", "ic_b")),
        )
        assertEquals(overrides, AppOverrideCodec.decode(AppOverrideCodec.encode(overrides)))
        assertEquals(overrides[b], AppOverrideCodec.decode("$b\t\texample.pack\tic_b")[b])

        val settings = LauncherSettings(appOverrides = overrides)
        val backup = LauncherBackupPayload(settings, galleryIcons = mapOf(id to png, "unused" to png))
        val json = BackupCodec.encodeBackup(backup)
        val restored = BackupCodec.decodeBackup(json) as BackupImportResult.Success
        assertEquals(overrides, restored.settings.appOverrides)
        assertEquals(setOf(id), restored.galleryIcons.keys)
        assertArrayEquals(png, restored.galleryIcons[id])

        val filtered = BackupCodec.decodeBackup(json, setOf(b)) as BackupImportResult.Success
        assertEquals(setOf(b), filtered.settings.appOverrides.keys)
        assertTrue(filtered.galleryIcons.isEmpty())
        val missing = BackupCodec.decodeBackup(BackupCodec.encodeBackup(backup.copy(galleryIcons = emptyMap())))
            as BackupImportResult.Success
        assertEquals(AppOverride(label = "Custom A"), missing.settings.appOverrides[a])
    }

    @Test fun galleryStorageReusesContentAndPrunesOnlyUnreferencedFiles() {
        val dir = Files.createTempDirectory("gallery-icons").toFile()
        try {
            val store = GalleryIconStore(dir)
            val a = png(160)
            val b = a.copyOf().apply { this[lastIndex] = 0 }
            val aId = GalleryIconData.id(a)
            val bId = GalleryIconData.id(b)
            store.write(aId, a)
            store.write(aId, a)
            store.write(bId, b)
            assertEquals(2, dir.listFiles()?.size)
            store.prune(setOf(aId))
            assertArrayEquals(a, store.read(aId))
            assertNull(store.read(bId))
            store.prune(emptySet())
            assertNull(store.read(aId))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun png(size: Int): ByteArray = ByteArrayOutputStream().use { out ->
        ImageIO.write(BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", out)
        out.toByteArray()
    }
}
