package org.openminimal.launcher.ui.theme

/** Shared gate for compositor blur and cached panel backdrops. No device API calls in this policy. */
internal fun blurAvailable(
    sdkInt: Int,
    requested: Boolean,
    reduceTransparency: Boolean,
    lowRam: Boolean,
    crossWindowBlurEnabled: Boolean,
    powerSave: Boolean,
): Boolean = sdkInt >= 31 && requested && !reduceTransparency && !lowRam && crossWindowBlurEnabled && !powerSave

/** Three separable box passes approximate a Gaussian, on the small cached wallpaper only. */
internal fun blurPixels(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
    require(width > 0 && height > 0 && pixels.size == width * height)
    if (radius <= 0) return pixels.copyOf()
    var input = pixels.copyOf()
    var output = IntArray(input.size)
    val r = radius.coerceAtMost(maxOf(width, height))
    val divisor = 2 * r + 1
    repeat(3) {
        for (vertical in listOf(false, true)) {
            val lines = if (vertical) width else height
            val length = if (vertical) height else width
            val step = if (vertical) width else 1
            for (line in 0 until lines) {
                val base = if (vertical) line else line * width
                var red = 0
                var green = 0
                var blue = 0
                for (offset in -r..r) {
                    val color = input[base + offset.coerceIn(0, length - 1) * step]
                    red += (color shr 16) and 255
                    green += (color shr 8) and 255
                    blue += color and 255
                }
                for (i in 0 until length) {
                    output[base + i * step] = (255 shl 24) or ((red / divisor) shl 16) or
                        ((green / divisor) shl 8) or (blue / divisor)
                    val leaving = input[base + (i - r).coerceIn(0, length - 1) * step]
                    val entering = input[base + (i + r + 1).coerceIn(0, length - 1) * step]
                    red += ((entering shr 16) and 255) - ((leaving shr 16) and 255)
                    green += ((entering shr 8) and 255) - ((leaving shr 8) and 255)
                    blue += (entering and 255) - (leaving and 255)
                }
            }
            val swap = input
            input = output
            output = swap
        }
    }
    return input
}
