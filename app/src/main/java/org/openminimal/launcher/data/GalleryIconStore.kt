package org.openminimal.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.sync.Mutex

/** Private content-addressed PNGs shared by the picker, icon renderer and backup. */
internal class GalleryIconStore(private val directory: File) {
    // Keep file and settings changes serialized even when the launcher activity is recreated.
    val mutex = Mutex()

    fun prepare(context: Context, uri: Uri): ByteArray {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val crop = GalleryIconData.centeredCrop(info.size.width, info.size.height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setTargetSize(crop.width, crop.height)
            decoder.setCrop(Rect(crop.left, crop.top, crop.left + crop.side, crop.top + crop.side))
        }
        val scaled = decoded.scale(GalleryIconData.SIZE, GalleryIconData.SIZE)
        return try {
            ByteArrayOutputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("Could not encode icon")
                out.toByteArray()
            }
        } finally {
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }
    }

    fun write(id: String, bytes: ByteArray) {
        val file = file(id) ?: throw IOException("Invalid gallery icon ID")
        if (file.isFile) return
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Could not create icon directory")
        val temp = File.createTempFile("icon-", ".tmp", directory)
        try {
            temp.writeBytes(bytes)
            if (!temp.renameTo(file)) throw IOException("Could not save gallery icon")
        } finally {
            temp.delete()
        }
    }

    fun bitmap(id: String): Bitmap? = file(id)?.let { BitmapFactory.decodeFile(it.path) }

    fun contains(id: String): Boolean = file(id)?.isFile == true

    fun read(id: String): ByteArray? = file(id)?.takeIf { it.isFile }?.readBytes()

    fun prune(keep: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (file.extension == "tmp" || file.extension == "png" && file.nameWithoutExtension !in keep) file.delete()
        }
    }

    private fun file(id: String): File? = if (GalleryIconData.isId(id)) File(directory, "$id.png") else null
}
