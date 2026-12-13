/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (folder/ClippedFolderIconLayoutRule.java, folder/PreviewBackground.java).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.components

import org.openminimal.launcher.data.FolderPreviewStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Where the apps sit in a folder icon, Launcher3's clipped folder preview: up to [MAX_ITEMS] icons on a small
 * circle inside the folder's background (two side by side, three in a triangle, four in a square), large enough
 * to touch its edge. Everything is a fraction of the background's size, so it is pure and works at any icon size
 * and shape.
 *
 * Launcher3 draws the background as the normalized circle (about 0.92 of the icon box), lays the items out on
 * that, and clips them to the background grown by [ICON_OVERLAP_FACTOR], which comes back to about the icon box.
 * Its icon bitmaps carry the same normalization padding, so an item's visible art is [ITEM_ART_FACTOR] of its
 * slot. Our backgrounds and icons both fill their box, so [art] removes that padding from each slot and the
 * items are clipped by the background itself ([CLIP_FACTOR]): nothing ever shows past its edge, whatever the
 * icon shape or size.
 */
object FolderPreviewLayout {
    const val MAX_ITEMS = 4
    private const val MIN_ITEMS = 2

    /** Item scale with four items, and with up to three. */
    const val MIN_SCALE = 0.44f
    const val MAX_SCALE = 0.51f

    private const val MAX_RADIUS_DILATION = 0.25f

    /** How far the items may reach past the background; the clip is the background this much larger. */
    const val ICON_OVERLAP_FACTOR = 1f + MAX_RADIUS_DILATION / 2f
    private const val ITEM_RADIUS_SCALE_FACTOR = 1.15f

    /** The clip around the items, as a multiple of the background: the background itself, see the class notes. */
    const val CLIP_FACTOR = 1f

    /** The part of an item's slot its art fills in Launcher3: `IconNormalizer.ICON_VISIBLE_AREA_FACTOR`. */
    const val ITEM_ART_FACTOR = 0.92f

    /**
     * Launcher3's folder-accept feedback (`PreviewBackground`): the background behind a target grows to
     * [ACCEPT_SCALE] in [ACCEPT_MILLIS] when a held icon may drop into it, and shrinks back as fast.
     */
    const val ACCEPT_SCALE = 1.2f
    const val ACCEPT_MILLIS = 100

    /** One item: its top-left and size, as fractions of the preview's size. */
    data class Item(val left: Float, val top: Float, val size: Float)

    /** The visible art of [item]: its slot without Launcher3's normalization padding, about the same centre. */
    fun art(item: Item): Item {
        val size = item.size * ITEM_ART_FACTOR
        val inset = (item.size - size) / 2f
        return Item(item.left + inset, item.top + inset, size)
    }

    /** Item scale for a preview showing [count] items. */
    fun scale(count: Int): Float = if (count <= 3) MAX_SCALE else MIN_SCALE

    /**
     * The first [MAX_ITEMS] of [count] apps in reading order (mirrored in [rtl]). A single app sits in the
     * middle; Launcher3's workspace parks it in the left slot only while a folder is being made.
     */
    fun items(count: Int, rtl: Boolean, style: FolderPreviewStyle = FolderPreviewStyle.GRID): List<Item> {
        if (style == FolderPreviewStyle.STACK) {
            val shown = count.coerceIn(0, 3)
            val size = 0.62f
            return List(shown) { index ->
                val delta = (index - (shown - 1) / 2f) * 0.14f
                val inset = (1f - size) / 2f
                Item(inset + if (rtl) -delta else delta, inset - delta, size)
            }
        }
        val shown = count.coerceIn(0, MAX_ITEMS)
        if (shown == 0) return emptyList()
        val size = scale(shown)
        if (shown == 1) return listOf(Item(0.5f - size / 2f, 0.5f - size / 2f, size))
        val radius = ITEM_RADIUS_SCALE_FACTOR / 2f *
            (1f + MAX_RADIUS_DILATION * (shown - MIN_ITEMS) / (MAX_ITEMS - MIN_ITEMS))
        // A circle of items from the upper left, clockwise (counter-clockwise in RTL), symmetric on both axes.
        val direction = if (rtl) 1 else -1
        val shift = when (shown) {
            3 -> PI / 2
            4 -> PI / 4
            else -> 0.0
        }
        val theta0 = (if (rtl) 0.0 else PI) + direction * shift
        return List(shown) { index ->
            // Four items go round the circle; swapping the last two puts them in reading order.
            val slot = if (shown == 4 && index >= 2) 5 - index else index
            val theta = theta0 + slot * (2 * PI / shown) * direction
            val centerX = 0.5f + (radius * cos(theta) / 2).toFloat()
            val centerY = 0.5f - (radius * sin(theta) / 2).toFloat()
            Item(centerX - size / 2f, centerY - size / 2f, size)
        }
    }
}
