package org.openminimal.launcher.system

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import org.openminimal.launcher.data.BackupCodec
import org.openminimal.launcher.data.StylePreset

/** Storage Access Framework file I/O and Android share-sheet file sharing, requiring zero storage permissions. */
object BackupFiles {
    private const val MAX_PRESET_BYTES = 4 * 1024 * 1024
    private const val MAX_BACKUP_BYTES = 32 * 1024 * 1024

    /** Writes [content] as UTF-8 text to a Storage Access Framework document [uri]. */
    fun writeText(context: Context, uri: Uri, content: String): Boolean = runCatching {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_BACKUP_BYTES) return false
        val resolver = context.contentResolver
        val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri)
            ?: return false
        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
        true
    }.getOrDefault(false)

    /** Reads bounded UTF-8 text from a Storage Access Framework document. */
    fun readText(context: Context, uri: Uri, includesGalleryIcons: Boolean = false): String? = runCatching {
        val maxBytes = if (includesGalleryIcons) MAX_BACKUP_BYTES else MAX_PRESET_BYTES
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw IOException("Backup file too large")
                buffer.write(chunk, 0, read)
            }
            buffer.toString(Charsets.UTF_8.name())
        }
    }.getOrNull()

    /** Writes [preset] to a temporary `.json` file in app cache and opens the Android share sheet. */
    fun sharePreset(context: Context, preset: StylePreset, chooserTitle: String): Boolean = runCatching {
        val dir = File(context.cacheDir, "presets").apply { mkdirs() }
        val fileName = "${sanitizeFileName(preset.name)}.json"
        val file = File(dir, fileName)
        file.writeText(BackupCodec.encodePreset(preset), Charsets.UTF_8)
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, preset.name)
            clipData = ClipData.newRawUri(preset.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    internal fun sanitizeFileName(raw: String): String {
        val slug = raw.trim()
            .lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-', '.')
        return slug.ifEmpty { "openminimal-preset" }.take(48)
    }
}
