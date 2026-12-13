package org.openminimal.launcher.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.positionInRoot
import org.openminimal.launcher.data.FavoriteSlot
import org.openminimal.launcher.data.favoriteInsertAt
import org.openminimal.launcher.data.favoriteRowShift
import org.openminimal.launcher.data.favoriteSlotAt
import org.openminimal.launcher.ui.components.LauncherHaptic

internal sealed interface FavoriteDrop {
    data class Move(val key: String) : FavoriteDrop
    data class Group(val key: String) : FavoriteDrop

    /** A folder app taken out to the top level, next to [anchor] (before it, or [after] it). */
    data class MoveOut(val anchor: String, val after: Boolean) : FavoriteDrop

    /** A folder app moved to [key]'s place inside the folder it is held from. */
    data class Reorder(val key: String) : FavoriteDrop
    data object Remove : FavoriteDrop
}

/** The rows keep their layout positions during preview so the held pointer and hit tests stay stable. */
internal class VerticalFavoriteDrag {
    val rows = mutableMapOf<String, LayoutCoordinates>()

    /** Apps inside the expanded folder, by app key: held from there, they can leave the folder. */
    val childRows = mutableMapOf<String, LayoutCoordinates>()
    val groupHeaderHeights = mutableMapOf<String, Int>()
    var viewport: LayoutCoordinates? = null
    var removeBounds = Rect.Zero

    /** The open pop-up folder's card, or empty when folders open inline; held over it, its apps reorder. */
    var popupBounds = Rect.Zero
    var removeSlack = 0f
    var groupingLane = 0f
    var rtl = false

    var key by mutableStateOf<String?>(null)
        private set
    val active: Boolean get() = key != null
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var origin by mutableStateOf(Rect.Zero)
        private set
    val previewTopLeft: Offset get() = origin.topLeft + pointer - grabPoint
    var destination by mutableStateOf<FavoriteDrop?>(null)
        private set
    var heldApps = emptyList<String>()
        private set

    /** The folder the held app is being taken out of, or null when a top-level favorite is held. */
    var sourceFolder by mutableStateOf<String?>(null)
        private set

    /**
     * True once an app held from the pop-up folder has been dragged off the card. The card then fades and stays
     * out of the drop logic for the rest of the drag (Niagara closes it the same way); it is closed after the drop.
     */
    var leftPopup by mutableStateOf(false)
        private set

    /** True while the pointer is dragged laterally outside the favorites strip (invalid drop zone). */
    var outsideStrip: Boolean = false
        private set

    private var order = emptyList<String>()
    private var sourceIndex = -1
    private var folderOrder = emptyList<String>()
    private var folderSourceIndex = -1
    private var grabPoint = Offset.Zero
    private var pin: PinnableContainer.PinnedHandle? = null
    private var liftHeight by mutableFloatStateOf(0f)

    var locked: Boolean = false
    var onBlocked: (() -> Unit)? = null
    var onHaptic: (LauncherHaptic) -> Unit = {}

    private fun lockRefuses(): Boolean {
        if (!locked) return false
        onHaptic(LauncherHaptic.INVALID_DROP)
        onBlocked?.invoke()
        return true
    }

    /**
     * Holds a favorite; with [folder], [key] is an app inside that folder, listed in [folderApps] order: the drag
     * reorders it there while it stays over the folder, and takes it out anywhere else.
     */
    fun start(
        key: String,
        order: List<String>,
        appKeys: List<String>,
        finger: Offset,
        container: PinnableContainer?,
        folder: String? = null,
        folderApps: List<String> = emptyList(),
    ) {
        if (active) return
        if (lockRefuses()) return
        // An app held in a folder starts from the folder's slot.
        val index = order.indexOf(folder ?: key)
        val bounds = (if (folder == null) rows[key] else childRows[key]).rootRect() ?: return
        if (index < 0) return
        this.order = order
        sourceIndex = index
        pointer = finger
        grabPoint = finger
        // A folder travels as its header: it collapses as it lifts and its ghost is the collapsed row, so its
        // neighbours make room for that alone rather than for the whole expanded folder.
        val height = groupHeaderHeights[key]?.takeIf { it > 0 && folder == null }?.toFloat()?.coerceAtMost(bounds.height)
            ?: bounds.height
        origin = Rect(bounds.topLeft, Size(bounds.width, height))
        liftHeight = height
        heldApps = appKeys
        sourceFolder = folder
        folderOrder = if (folder == null) emptyList() else folderApps
        folderSourceIndex = folderOrder.indexOf(key)
        leftPopup = false
        removeBounds = Rect.Zero
        pin = container?.pin()
        this.key = key
    }

    fun move(key: String, finger: Offset) {
        if (this.key != key) return
        pointer = finger
        refreshDestination()
    }

    fun refreshDestination() {
        if (!active) return
        if (!removeBounds.isEmpty && pointer.y <= removeBounds.bottom &&
            (grabPoint.y > removeBounds.bottom || grabPoint.y - pointer.y > removeSlack) &&
            pointer.x in (removeBounds.left - removeSlack)..(removeBounds.right + removeSlack)
        ) {
            outsideStrip = false
            destination = FavoriteDrop.Remove
            return
        }
        val folder = sourceFolder
        val centerY = previewTopLeft.y + origin.height / 2f
        // The card floats over other favorites, so it wins over grouping and the slots underneath.
        if (folder != null && !leftPopup && !popupBounds.isEmpty) {
            if (popupBounds.contains(pointer)) {
                outsideStrip = false
                destination = folderReorder(centerY)
                return
            }
            leftPopup = true
        }
        val inStrip = viewport.rootRect()?.let { pointer.x in (it.left - removeSlack)..(it.right + removeSlack) } ?: true
        if (!inStrip) {
            outsideStrip = true
            destination = null
            return
        }
        outsideStrip = false
        // A sideways move into another row's label area creates a group. Straight up/down always reorders.
        if (heldApps.singleOrNull() == key && kotlin.math.abs(pointer.x - grabPoint.x) >= removeSlack) {
            val group = order.firstOrNull { row ->
                row != key && row != sourceFolder && rows[row].rootRect()?.let { bounds ->
                    val startDistance = if (rtl) bounds.right - pointer.x else pointer.x - bounds.left
                    val headerHeight = groupHeaderHeights[row]?.toFloat() ?: bounds.height
                    startDistance in 0f..groupingLane &&
                        pointer.y in (bounds.top + headerHeight / 4f)..(bounds.top + headerHeight * 0.75f)
                } == true
            }
            if (group != null) {
                destination = FavoriteDrop.Group(group)
                return
            }
        }
        val slots = order.mapIndexedNotNull { index, key ->
            rows[key].rootRect()?.let { FavoriteSlot(index, it.center.y) }
        }
        if (folder != null) {
            // Over its own (inline) folder the app reorders there; anywhere else among the favorites it leaves
            // the folder there. A pop-up folder's collapsed row only keeps it put.
            val bounds = rows[folder].rootRect()
            if (popupBounds.isEmpty && bounds != null && centerY in bounds.top..bounds.bottom) {
                destination = folderReorder(centerY)
                return
            }
            val insert = favoriteInsertAt(centerY, bounds?.top ?: centerY, bounds?.bottom ?: centerY, slots)
            destination = when {
                insert == null || order.isEmpty() -> null
                insert < order.size -> FavoriteDrop.MoveOut(order[insert], after = false)
                else -> FavoriteDrop.MoveOut(order.last(), after = true)
            }
            return
        }
        val index = favoriteSlotAt(sourceIndex, centerY, slots)
        destination = if (index == sourceIndex) null else FavoriteDrop.Move(order[index])
    }

    private fun folderReorder(centerY: Float): FavoriteDrop? {
        if (folderSourceIndex < 0) return null
        val slots = folderOrder.mapIndexedNotNull { index, app -> childRows[app].rootRect()?.let { FavoriteSlot(index, it.center.y) } }
        val index = favoriteSlotAt(folderSourceIndex, centerY, slots)
        return if (index == folderSourceIndex) null else FavoriteDrop.Reorder(folderOrder[index])
    }

    /** How far [app], inside the folder the held app comes from, moves aside to open the slot it would land in. */
    fun childShift(app: String): Float {
        val target = destination as? FavoriteDrop.Reorder ?: return 0f
        val index = folderOrder.indexOf(app)
        if (index < 0) return 0f
        return favoriteRowShift(index, folderSourceIndex, folderOrder.indexOf(target.key)) * liftHeight
    }

    /** True while an app held from the pop-up folder is still over its card. */
    val overPopup: Boolean get() = active && sourceFolder != null && !leftPopup && !popupBounds.isEmpty

    fun shift(index: Int): Float = when (val target = destination) {
        is FavoriteDrop.Move -> favoriteRowShift(index, sourceIndex, order.indexOf(target.key)) * liftHeight
        // The app's own slot stays open in its folder; the rows from the landing slot on make room for it.
        is FavoriteDrop.MoveOut -> {
            val insert = order.indexOf(target.anchor) + if (target.after) 1 else 0
            if (index >= insert) liftHeight else 0f
        }
        else -> 0f
    }

    /** Scroll only within the favorites segment, even when the A–Z entries continue below it. */
    fun edgeScroll(edge: Float, maxStep: Float): Float {
        val bounds = viewport.rootRect() ?: return 0f
        if (destination == FavoriteDrop.Remove || overPopup) return 0f
        val distance = when {
            pointer.y < bounds.top + edge -> pointer.y - (bounds.top + edge)
            pointer.y > bounds.bottom - edge -> {
                val remaining = order.lastOrNull()?.let { rows[it].rootRect()?.bottom }?.minus(bounds.bottom)
                if (remaining != null && remaining <= 0f) return 0f
                val step = ((pointer.y - (bounds.bottom - edge)) / edge).coerceIn(0f, 1f) * maxStep
                return if (remaining == null) step else minOf(step, remaining)
            }
            else -> return 0f
        }
        return (distance / edge).coerceIn(-1f, 0f) * maxStep
    }

    /** See [removeTargetShift]; the list is read at placement, while a drag holds it in place. */
    fun removeTargetShift(overlayLeft: Float, overlayWidth: Float): Float =
        removeTargetShift(viewport.rootRect(), overlayLeft, overlayWidth)

    fun orderChanged(order: List<String>) {
        if (active && this.order != order) cancel()
    }

    fun finish(key: String, commit: Boolean): FavoriteDrop? {
        if (this.key != key) return null
        val drop = destination.takeIf { commit }
        cancel()
        return drop
    }

    fun cancel() {
        key = null
        destination = null
        outsideStrip = false
        heldApps = emptyList()
        sourceFolder = null
        folderOrder = emptyList()
        folderSourceIndex = -1
        leftPopup = false
        pin?.release()
        pin = null
    }
}

/**
 * How far to move the Remove pill from the overlay's centre so it sits over the centre of the favorites [list].
 * In the two-pane landscape layout the list is only the end pane: a pill centred on the whole screen sat over
 * the gap between the panes, off to the side of a finger dragging a favorite straight up.
 */
internal fun removeTargetShift(list: Rect?, overlayLeft: Float, overlayWidth: Float): Float =
    if (list == null || list.isEmpty) 0f else list.center.x - (overlayLeft + overlayWidth / 2f)

private fun LayoutCoordinates?.rootRect(): Rect? {
    if (this == null || !isAttached) return null
    return Rect(positionInRoot(), Size(size.width.toFloat(), size.height.toFloat()))
}
