package org.openminimal.launcher.widget

import kotlin.math.roundToInt

/**
 * Geometry of widget previews in the picker, kept pure for tests. Like Launcher3's `WidgetCell`, a preview is
 * laid out at the widget's real size for its default span on this grid and then scaled down as a whole to fit
 * the picker, so a `previewLayout` renders exactly as the widget would and every preview keeps its aspect ratio.
 */
object WidgetPreviewSizing {
    /** Size the preview is laid out at: the widget's own size at [span] on [grid]. */
    fun layoutSize(span: WidgetSpan, grid: WidgetGridSpec): WidgetSizeDp =
        WidgetSizeDp(grid.widthDp(span.spanX).coerceAtLeast(1f), grid.heightDp(span.spanY).coerceAtLeast(1f))

    /** Scale that fits [width] x [height] inside [maxWidth] x [maxHeight] without ever enlarging it. */
    fun fitScale(width: Float, height: Float, maxWidth: Float, maxHeight: Float): Float {
        if (width <= 0f || height <= 0f) return 1f
        if (maxWidth <= 0f || maxHeight <= 0f) return 0f
        return minOf(1f, maxWidth / width, maxHeight / height)
    }

    /**
     * Pixel size to rasterize a preview drawable at: its intrinsic size, shrunk to fit [maxWidthPx] x [maxHeightPx]
     * with the aspect ratio kept, so the cached bitmap is never larger than what the picker shows. Drawables with no
     * intrinsic size (vectors without one, colours) render at [fallbackPx] square, also fitted.
     */
    fun rasterSize(intrinsicWidth: Int, intrinsicHeight: Int, maxWidthPx: Int, maxHeightPx: Int, fallbackPx: Int): Pair<Int, Int> {
        val w = (if (intrinsicWidth > 0) intrinsicWidth else fallbackPx).coerceAtLeast(1)
        val h = (if (intrinsicHeight > 0) intrinsicHeight else fallbackPx).coerceAtLeast(1)
        val scale = fitScale(w.toFloat(), h.toFloat(), maxWidthPx.toFloat().coerceAtLeast(1f), maxHeightPx.toFloat().coerceAtLeast(1f))
        return (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
    }

    /**
     * Where the finger holds the full-size drag ghost, from where it held the preview: the offset from the
     * preview's centre ([dx], [dy]) is scaled back up by the preview's [previewScale] and kept inside the ghost
     * of [ghostWidth] x [ghostHeight], so the widget grows around the finger instead of jumping away from it.
     */
    fun grabOffset(dx: Float, dy: Float, previewScale: Float, ghostWidth: Float, ghostHeight: Float): Pair<Float, Float> {
        val scale = if (previewScale > 0f) previewScale else 1f
        val halfW = (ghostWidth / 2f).coerceAtLeast(0f)
        val halfH = (ghostHeight / 2f).coerceAtLeast(0f)
        return (dx / scale).coerceIn(-halfW, halfW) to (dy / scale).coerceIn(-halfH, halfH)
    }
}
