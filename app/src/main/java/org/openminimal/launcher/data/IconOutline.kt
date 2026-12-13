package org.openminimal.launcher.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

private data class Point(val x: Float, val y: Float) {
    operator fun plus(other: Point) = Point(x + other.x, y + other.y)
    operator fun times(scale: Float) = Point(x * scale, y * scale)
}

internal data class IconCurve(
    val control1X: Float, val control1Y: Float,
    val control2X: Float, val control2Y: Float,
    val endX: Float, val endY: Float,
) {
    fun toward(end: IconCurve, progress: Float): IconCurve {
        fun lerp(a: Float, b: Float) = a + (b - a) * progress
        return IconCurve(
            lerp(control1X, end.control1X), lerp(control1Y, end.control1Y),
            lerp(control2X, end.control2X), lerp(control2Y, end.control2Y),
            lerp(endX, end.endX), lerp(endY, end.endY),
        )
    }
}

private fun curve(a: Point, b: Point, end: Point) = IconCurve(a.x, a.y, b.x, b.y, end.x, end.y)

/** Clockwise cubic curves beginning at the top midpoint of the box. */
internal object IconOutline {
    private const val ARC_SEGMENTS = 6
    private const val SEGMENTS_PER_QUARTER = ARC_SEGMENTS + 2
    private const val SEGMENTS = 4 * SEGMENTS_PER_QUARTER

    private val squircle = List(SEGMENTS) { i ->
        val step = 2 * PI / SEGMENTS
        val start = i * step - PI / 2
        val end = start + step
        val (a, tangentA) = superellipse(start)
        val (b, tangentB) = superellipse(end)
        // Shorten the tangents symmetrically near the axes so the controls stay within the box.
        val handle = (step / 3).toFloat()
        curve(a + boundedHandle(a, tangentA, handle), b + boundedHandle(b, tangentB, handle) * -1f, b)
    }

    private fun boundedHandle(point: Point, tangent: Point, length: Float): Point {
        fun limit(value: Float, velocity: Float): Float =
            if (abs(velocity) < 0.000001f) length else minOf(value, 1f - value) / abs(velocity)
        return tangent * minOf(length, limit(point.x, tangent.x), limit(point.y, tangent.y))
    }

    private fun superellipse(angle: Double): Pair<Point, Point> {
        val x = cos(angle)
        val y = sin(angle)
        // Polar form of x^4 + y^4 = 1, and its derivative with respect to the angle.
        val sum = x.pow(4) + y.pow(4)
        val radius = 0.5 * sum.pow(-0.25)
        val derivative = radius * x * y * (x * x - y * y) / sum
        return Point((0.5 + radius * x).toFloat(), (0.5 + radius * y).toFloat()) to
            Point((derivative * x - radius * y).toFloat(), (derivative * y + radius * x).toFloat())
    }

    fun forShape(shape: ResolvedIconShape): List<IconCurve> = outlines.getValue(shape)

    private val outlines = ResolvedIconShape.entries.associateWith { shape ->
        when (shape) {
            ResolvedIconShape.SQUIRCLE -> squircle
            ResolvedIconShape.TEARDROP -> rounded(1f, 1f, 0.5f, bottomRightRadius = 0f)
            else -> rounded(1f, 1f, shape.cornerFraction)
        }
    }

    fun morph(shape: ResolvedIconShape, panel: List<IconCurve>, progress: Float): List<IconCurve> =
        forShape(shape).mapIndexed { index, start -> start.toward(panel[index], progress) }

    fun roundedPanel(width: Float, height: Float, radius: Float): List<IconCurve> =
        rounded(width, height, radius).map { curve ->
            IconCurve(
                curve.control1X / width, curve.control1Y / height,
                curve.control2X / width, curve.control2Y / height,
                curve.endX / width, curve.endY / height,
            )
        }

    private fun rounded(width: Float, height: Float, radius: Float, bottomRightRadius: Float = radius): List<IconCurve> {
        val r = radius.coerceIn(0f, minOf(width, height) / 2f)
        val sharp = bottomRightRadius.coerceIn(0f, r)
        val right = width / 2f
        val bottom = height / 2f
        return buildList(SEGMENTS) {
            for (corner in 0..3) {
                val round = if (corner == 1) sharp else r
                val center = Point(
                    if (corner < 2) width - round else round,
                    if (corner == 1 || corner == 2) height - round else round,
                )
                val startAngle = (corner - 1) * PI / 2
                fun radial(angle: Double) = Point(cos(angle).toFloat(), sin(angle).toFloat())
                fun tangent(angle: Double) = Point(-sin(angle).toFloat(), cos(angle).toFloat())
                val start = center + radial(startAngle) * round
                val midpoint = when (corner) {
                    0 -> Point(right, 0f)
                    1 -> Point(width, bottom)
                    2 -> Point(right, height)
                    else -> Point(0f, bottom)
                }
                add(curve(midpoint, start, start))
                val arcStep = PI / (2 * ARC_SEGMENTS)
                val arcControl = (4.0 / 3 * tan(arcStep / 4)).toFloat() * round
                var from = start
                repeat(ARC_SEGMENTS) { segment ->
                    val a = startAngle + segment * arcStep
                    val b = a + arcStep
                    val to = center + radial(b) * round
                    add(curve(from + tangent(a) * arcControl, to + tangent(b) * -arcControl, to))
                    from = to
                }
                val end = when (corner) {
                    0 -> Point(width, bottom)
                    1 -> Point(right, height)
                    2 -> Point(0f, bottom)
                    else -> Point(right, 0f)
                }
                add(curve(from, end, end))
            }
        }
    }
}
