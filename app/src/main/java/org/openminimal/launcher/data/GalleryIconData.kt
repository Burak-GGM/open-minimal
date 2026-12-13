package org.openminimal.launcher.data

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.CRC32
import kotlin.math.roundToInt

internal object GalleryIconData {
    const val SIZE = 160
    private const val MAX_PNG_BYTES = 128 * 1024
    private const val MAX_DECODE_SIDE = 4096
    private const val IDAT = 0x49444154
    private const val IEND = 0x49454E44
    private val idPattern = Regex("[0-9a-f]{64}")
    private val pngHeader = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82)

    data class Crop(val width: Int, val height: Int, val left: Int, val top: Int, val side: Int)

    fun centeredCrop(width: Int, height: Int): Crop {
        require(width > 0 && height > 0)
        val scale = minOf(1.0, MAX_DECODE_SIDE.toDouble() / maxOf(width, height), 2.0 * SIZE / minOf(width, height))
        val w = (width * scale).roundToInt().coerceAtLeast(1)
        val h = (height * scale).roundToInt().coerceAtLeast(1)
        val side = minOf(w, h)
        return Crop(w, h, (w - side) / 2, (h - side) / 2, side)
    }

    fun isId(id: String): Boolean = idPattern.matches(id)

    fun id(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decode(id: String, encoded: String): ByteArray? {
        if (!isId(id) || encoded.length > (MAX_PNG_BYTES + 2) / 3 * 4) return null
        val bytes = try {
            Base64.getDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (bytes.size !in 24..MAX_PNG_BYTES || !pngHeader.indices.all { bytes[it] == pngHeader[it] }) return null
        val dimensions = ByteBuffer.wrap(bytes, 16, 8)
        return bytes.takeIf { dimensions.int == SIZE && dimensions.int == SIZE && hasCompleteChunks(it) && id(it) == id }
    }

    private fun hasCompleteChunks(bytes: ByteArray): Boolean {
        val chunks = ByteBuffer.wrap(bytes).apply { position(8) }
        val crc = CRC32()
        var hasImageData = false
        while (chunks.remaining() >= 12) {
            val length = chunks.int
            if (length !in 0..(chunks.remaining() - 8)) return false
            val typeOffset = chunks.position()
            val type = chunks.int
            chunks.position(chunks.position() + length)
            crc.reset()
            crc.update(bytes, typeOffset, length + 4)
            if (chunks.int != crc.value.toInt()) return false
            if (type == IDAT && length > 0) hasImageData = true
            if (type == IEND) return length == 0 && hasImageData && !chunks.hasRemaining()
        }
        return false
    }
}
