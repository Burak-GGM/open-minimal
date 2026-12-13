/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (iconloaderlib IconNormalizer.java). See the NOTICE file at the
 * repository root.
 */
package org.openminimal.launcher.data

import kotlin.math.sqrt

/**
 * Launcher3's icon normalization, so legacy (non-adaptive) icons look as large as adaptive ones.
 *
 * The visible part of the icon (alpha above [MIN_VISIBLE_ALPHA]) is reduced to its convex hull, and the hull is
 * compared with its bounding box to tell how round or square it is. A circle may cover [MAX_CIRCLE_AREA_FACTOR]
 * of the icon box and a square [MAX_SQUARE_AREA_FACTOR], with shapes in between interpolated; an icon covering
 * more is scaled down to that area. Icons are never scaled up. Pure: it reads an alpha mask.
 */
object IconNormalizer {
    private const val MAX_SQUARE_AREA_FACTOR = 375f / 576f
    private const val MAX_CIRCLE_AREA_FACTOR = 380f / 576f
    private const val CIRCLE_AREA_BY_RECT = (Math.PI / 4).toFloat()
    private const val LINEAR_SCALE_SLOPE =
        (MAX_CIRCLE_AREA_FACTOR - MAX_SQUARE_AREA_FACTOR) / (1 - CIRCLE_AREA_BY_RECT)
    const val MIN_VISIBLE_ALPHA = 40

    /** How much of the icon box an adaptive icon's mask fills across; Launcher3 draws them at this size. */
    const val ICON_VISIBLE_AREA_FACTOR = 0.92f

    /**
     * The scale, at most 1, that brings the visible part of a [width] x [height] icon drawn into [alpha] (one byte per
     * pixel, rows [width] apart, as an `ALPHA_8` bitmap stores it) to Launcher3's target area. 1 for an empty mask.
     */
    fun scale(alpha: ByteArray, width: Int, height: Int): Float {
        if (width <= 0 || height <= 0 || alpha.size < width * height) return 1f
        val left = FloatArray(height) { -1f }
        val right = FloatArray(height) { -1f }
        var top = -1
        var bottom = -1
        var minX = width + 1
        var maxX = -1
        for (y in 0 until height) {
            var first = -1
            var last = -1
            val row = y * width
            for (x in 0 until width) {
                if ((alpha[row + x].toInt() and 0xFF) > MIN_VISIBLE_ALPHA) {
                    if (first == -1) first = x
                    last = x
                }
            }
            left[y] = first.toFloat()
            right[y] = last.toFloat()
            if (first != -1) {
                bottom = y
                if (top == -1) top = y
                minX = minOf(minX, first)
                maxX = maxOf(maxX, last)
            }
        }
        if (top == -1 || maxX == -1) return 1f
        makeConvex(left, 1, top, bottom)
        makeConvex(right, -1, top, bottom)
        var hullArea = 0f
        for (y in 0 until height) {
            if (left[y] <= -1) continue
            hullArea += right[y] - left[y] + 1
        }
        val rectArea = ((bottom + 1 - top) * (maxX + 1 - minX)).toFloat()
        return scaleFor(hullArea, rectArea, (width * height).toFloat())
    }

    /** The scale for a hull of [hullArea] whose bounding box is [boundingArea], in an icon of [fullArea]. */
    internal fun scaleFor(hullArea: Float, boundingArea: Float, fullArea: Float): Float {
        val hullByRect = hullArea / boundingArea
        val required = if (hullByRect < CIRCLE_AREA_BY_RECT) {
            MAX_CIRCLE_AREA_FACTOR
        } else {
            MAX_SQUARE_AREA_FACTOR + LINEAR_SCALE_SLOPE * (1 - hullByRect)
        }
        val areaScale = hullArea / fullArea
        // The image is scaled on both axes, so the linear scale is the square root of the area ratio.
        return if (areaScale > required) sqrt(required / areaScale) else 1f
    }

    /**
     * Turns one side of the shape's outline (x per row, -1 where a row is empty) into the side of its convex hull,
     * filling the gaps between [top] and [bottom]. [direction] is 1 for the left side and -1 for the right.
     */
    private fun makeConvex(xs: FloatArray, direction: Int, top: Int, bottom: Int) {
        val angles = FloatArray(xs.size)
        var last = -1
        var lastAngle = Float.MAX_VALUE
        for (i in top + 1..bottom) {
            if (xs[i] <= -1) continue
            var start: Int
            if (lastAngle == Float.MAX_VALUE) {
                start = top
            } else {
                var angle = (xs[i] - xs[last]) / (i - last)
                start = last
                // A concave turn: walk back up until the outline turns convex again.
                if ((angle - lastAngle) * direction < 0) {
                    while (start > top) {
                        start--
                        angle = (xs[i] - xs[start]) / (i - start)
                        if ((angle - angles[start]) * direction >= 0) break
                    }
                }
            }
            lastAngle = (xs[i] - xs[start]) / (i - start)
            for (j in start until i) {
                angles[j] = lastAngle
                xs[j] = xs[start] + lastAngle * (j - start)
            }
            last = i
        }
    }
}
