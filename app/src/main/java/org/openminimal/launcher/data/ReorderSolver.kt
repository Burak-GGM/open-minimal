/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (celllayout/ReorderAlgorithm.java, celllayout/ViewCluster.kt).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.data

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin

/**
 * The reorder rules of Pixel Launcher's home grid, as a pure function over one page.
 *
 * When a held item is over occupied cells, the items in the way are pushed out of it rather than shuffled
 * along the reading order:
 * 1. Push: the items under the drop move one step at a time in a direction, taking every item they touch
 *    with them, until the drop area is clear. The push direction is away from where the finger came from,
 *    then the opposite way, then the two perpendicular ways. A push that would leave the page or move a
 *    fixed block (a widget) fails.
 * 2. Block move: the items under the drop move together, keeping their shape, to the nearest place they fit.
 * 3. One by one: each item under the drop moves to the nearest free cell.
 * Ties in distance go to the candidate that points the same way as the push direction. When nothing in the
 * way can move, the held item takes the nearest free area instead; when there is none, there is no solution.
 *
 * All coordinates are logical cells on one page (x from the start edge), so RTL callers mirror their
 * pixel deltas before calling [pushDirection].
 */
object ReorderSolver {
    /** A rectangle of cells. */
    data class Area(val x: Int, val y: Int, val spanX: Int = 1, val spanY: Int = 1) {
        val right: Int get() = x + spanX
        val bottom: Int get() = y + spanY

        fun intersects(other: Area): Boolean =
            x < other.right && other.x < right && y < other.bottom && other.y < bottom
    }

    /** A step of -1, 0 or 1 cells on each axis. */
    data class Direction(val x: Int, val y: Int)

    /**
     * Where the held item lands ([cell], which is the requested target unless nothing could move out of its
     * way) and the items that move to make room, with their new areas. Items that stay put are not listed.
     */
    data class Solution(val cell: Area, val moves: Map<String, Area>)

    /**
     * The push direction for a held item whose centre is ([dx], [dy]) pixels away from the centre of the items it
     * is over (`items centre - held centre`, in logical direction): the items are pushed away from the finger,
     * locked to one axis unless the angle is close to a diagonal. A held item right on the centre pushes forward.
     */
    fun pushDirection(dx: Float, dy: Float): Direction =
        if (dx == 0f && dy == 0f) Direction(1, 0) else direction(dx, dy)

    /** One of the eight directions from ([dx], [dy]), with (0, 0) for no offset. */
    internal fun direction(dx: Float, dy: Float): Direction {
        val angle = atan(dy / dx)
        val x = if (abs(cos(angle)) > 0.5f) sign(dx).toInt() else 0
        val y = if (abs(sin(angle)) > 0.5f) sign(dy).toInt() else 0
        return Direction(x, y)
    }

    /**
     * Makes room for an item of [spanX] x [spanY] at ([targetX], [targetY]) on a page of [columns] x [rows].
     * [items] are the movable items on the page, without the held one (its own cells count as free, because it
     * is leaving them); [fixed] are areas nothing may move into or out of, such as widgets. Returns null when
     * the target is outside the page or on a fixed area, or the page has no room. [allowFallback] lets the
     * held item land in a nearby area when the exact target cannot be cleared.
     */
    fun solve(
        columns: Int,
        rows: Int,
        items: Map<String, Area>,
        fixed: Collection<Area>,
        targetX: Int,
        targetY: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        direction: Direction = Direction(1, 0),
        allowFallback: Boolean = true,
    ): Solution? {
        if (columns < 1 || rows < 1 || spanX < 1 || spanY < 1) return null
        val target = Area(targetX, targetY, spanX, spanY)
        if (target.x < 0 || target.y < 0 || target.right > columns || target.bottom > rows) return null
        if (fixed.any { it.intersects(target) }) return null
        val state = Page(columns, rows, items, fixed)
        if (state.rearrange(target, direction)) {
            return Solution(target, state.moves(items))
        }
        if (!allowFallback) return null
        val nearest = Page(columns, rows, items, fixed).nearestFree(target, direction) ?: return null
        return Solution(nearest, emptyMap())
    }

    /** One attempt at a solution: the items' working positions and which cells are taken. */
    private class Page(
        val columns: Int,
        val rows: Int,
        items: Map<String, Area>,
        val fixed: Collection<Area>,
    ) {
        /** Working positions, in a fixed order so results never depend on map iteration order. */
        val config = LinkedHashMap<String, Area>().apply {
            items.entries
                .sortedWith(compareBy({ it.value.x }, { it.value.y }, { it.key }))
                .forEach { put(it.key, it.value) }
        }
        val occupied = Array(columns) { BooleanArray(rows) }

        init {
            fixed.forEach { mark(it, true) }
            config.values.forEach { mark(it, true) }
        }

        fun mark(area: Area, value: Boolean) {
            for (x in area.x until area.right) for (y in area.y until area.bottom) {
                if (x in 0 until columns && y in 0 until rows) occupied[x][y] = value
            }
        }

        fun moves(original: Map<String, Area>): Map<String, Area> =
            config.filter { (key, area) -> original[key] != area }

        /** True when the items intersecting [target] could be moved out of it; [config] then holds the result. */
        fun rearrange(target: Area, direction: Direction): Boolean {
            val intersecting = config.filterValues { it.intersects(target) }.keys.toList()
            if (intersecting.isEmpty()) return true
            if (attemptPush(intersecting, target, direction)) return true
            if (moveAsBlock(intersecting, target, direction)) return true
            return intersecting.all { moveAlone(it, target, direction) }
        }

        /** Tries the push in each direction in Launcher3's order, the given direction first. */
        private fun attemptPush(keys: List<String>, target: Area, direction: Direction): Boolean {
            val order = if (direction.x != 0 && direction.y != 0) {
                // A diagonal tries each of its components, then the opposite ones.
                listOf(
                    Direction(direction.x, 0),
                    Direction(0, direction.y),
                    Direction(-direction.x, 0),
                    Direction(0, -direction.y),
                )
            } else {
                listOf(
                    direction,
                    Direction(-direction.x, -direction.y),
                    Direction(direction.y, direction.x),
                    Direction(-direction.y, -direction.x),
                )
            }
            return order.any { it != Direction(0, 0) && push(keys, target, it) }
        }

        /**
         * Pushes the cluster of [keys] out of [target] along [direction]: each step, every item touching the
         * cluster's leading edge joins it, then the whole cluster moves one cell. Fails on leaving the page or
         * touching a fixed area, and then restores every position.
         */
        private fun push(keys: List<String>, target: Area, direction: Direction): Boolean {
            val cluster = LinkedHashSet(keys)
            var bounds = boundsOf(cluster)
            var distance = when {
                direction.x < 0 -> bounds.right - target.x
                direction.x > 0 -> target.right - bounds.x
                direction.y < 0 -> bounds.bottom - target.y
                else -> target.bottom - bounds.y
            }
            if (distance <= 0) return false
            val saved = LinkedHashMap(config)
            cluster.forEach { mark(config.getValue(it), false) }
            // Consider items in the order the leading edge reaches them.
            val sorted = config.keys.sortedWith(
                when {
                    direction.x < 0 -> compareByDescending { config.getValue(it).right }
                    direction.x > 0 -> compareBy { config.getValue(it).x }
                    direction.y < 0 -> compareByDescending { config.getValue(it).bottom }
                    else -> compareBy { config.getValue(it).y }
                },
            )
            var fail = false
            while (distance > 0 && !fail) {
                for (key in sorted) {
                    if (key in cluster) continue
                    if (touchesLeadingEdge(cluster, config.getValue(key), direction)) {
                        cluster += key
                        mark(config.getValue(key), false)
                    }
                }
                if (fixed.any { touchesLeadingEdge(cluster, it, direction) }) fail = true
                distance--
                for (key in cluster) {
                    val a = config.getValue(key)
                    config[key] = a.copy(x = a.x + direction.x, y = a.y + direction.y)
                }
            }
            bounds = boundsOf(cluster)
            val ok = !fail && bounds.x >= 0 && bounds.right <= columns && bounds.y >= 0 && bounds.bottom <= rows
            if (!ok) {
                config.clear()
                config.putAll(saved)
            }
            cluster.forEach { mark(config.getValue(it), true) }
            return ok
        }

        /** True when [area] sits right in front of the cluster's leading edge, sharing a row or column with it. */
        private fun touchesLeadingEdge(cluster: Set<String>, area: Area, direction: Direction): Boolean =
            cluster.any { key ->
                val c = config.getValue(key)
                when {
                    direction.x < 0 -> c.x == area.right && overlapsRows(c, area)
                    direction.x > 0 -> c.right == area.x && overlapsRows(c, area)
                    direction.y < 0 -> c.y == area.bottom && overlapsColumns(c, area)
                    else -> c.bottom == area.y && overlapsColumns(c, area)
                }
            }

        private fun overlapsRows(a: Area, b: Area) = a.y < b.bottom && b.y < a.bottom
        private fun overlapsColumns(a: Area, b: Area) = a.x < b.right && b.x < a.right

        private fun boundsOf(keys: Collection<String>): Area {
            val areas = keys.map { config.getValue(it) }
            val left = areas.minOf { it.x }
            val top = areas.minOf { it.y }
            return Area(left, top, areas.maxOf { it.right } - left, areas.maxOf { it.bottom } - top)
        }

        /** Moves [keys] together, keeping their shape, to the nearest place where they fit. */
        private fun moveAsBlock(keys: List<String>, target: Area, direction: Direction): Boolean {
            val bounds = boundsOf(keys)
            keys.forEach { mark(config.getValue(it), false) }
            val shape = Array(bounds.spanX) { BooleanArray(bounds.spanY) }
            for (key in keys) {
                val a = config.getValue(key)
                for (x in a.x until a.right) for (y in a.y until a.bottom) shape[x - bounds.x][y - bounds.y] = true
            }
            val before = occupiedCopy()
            mark(target, true)
            val spot = nearestArea(bounds.x, bounds.y, bounds.spanX, bounds.spanY, direction, shape)
            restoreOccupied(before)
            if (spot != null) {
                for (key in keys) {
                    val a = config.getValue(key)
                    config[key] = a.copy(x = a.x + spot.first - bounds.x, y = a.y + spot.second - bounds.y)
                }
            }
            keys.forEach { mark(config.getValue(it), true) }
            return spot != null
        }

        /** Moves [key] alone to the nearest free area of its size outside [target]. */
        private fun moveAlone(key: String, target: Area, direction: Direction): Boolean {
            val a = config.getValue(key)
            mark(a, false)
            mark(target, true)
            val spot = nearestArea(a.x, a.y, a.spanX, a.spanY, direction, null)
            if (spot != null) config[key] = a.copy(x = spot.first, y = spot.second)
            mark(config.getValue(key), true)
            return spot != null
        }

        /** The nearest free area of [target]'s size to it, for a held item that nothing could make room for. */
        fun nearestFree(target: Area, direction: Direction): Area? =
            nearestArea(target.x, target.y, target.spanX, target.spanY, direction, null)
                ?.let { (x, y) -> target.copy(x = x, y = y) }

        /**
         * The top-left of the free area of [spanX] x [spanY] nearest ([cellX], [cellY]) in cell units, ties going
         * to the one most in [direction]. With a [shape], only its true cells need to be free.
         */
        private fun nearestArea(
            cellX: Int,
            cellY: Int,
            spanX: Int,
            spanY: Int,
            direction: Direction,
            shape: Array<BooleanArray>?,
        ): Pair<Int, Int>? {
            var best: Pair<Int, Int>? = null
            var bestDistance = Float.MAX_VALUE
            var bestScore = Int.MIN_VALUE
            for (y in 0..rows - spanY) {
                candidate@ for (x in 0..columns - spanX) {
                    for (i in 0 until spanX) for (j in 0 until spanY) {
                        if (occupied[x + i][y + j] && (shape == null || shape[i][j])) continue@candidate
                    }
                    val distance = hypot((x - cellX).toFloat(), (y - cellY).toFloat())
                    val towards = direction((x - cellX).toFloat(), (y - cellY).toFloat())
                    val score = direction.x * towards.x + direction.y * towards.y
                    if (distance < bestDistance || (distance == bestDistance && score > bestScore)) {
                        best = x to y
                        bestDistance = distance
                        bestScore = score
                    }
                }
            }
            return best
        }

        private fun occupiedCopy(): Array<BooleanArray> = Array(columns) { occupied[it].copyOf() }

        private fun restoreOccupied(from: Array<BooleanArray>) {
            for (x in 0 until columns) from[x].copyInto(occupied[x])
        }
    }
}
