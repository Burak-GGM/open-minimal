package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.composeShape
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.system.systemAnimationsDisabled
import org.openminimal.launcher.ui.components.AppDrag
import org.openminimal.launcher.ui.components.FolderPreviewLayout
import org.openminimal.launcher.ui.components.GridAppCellContent
import org.openminimal.launcher.ui.components.GridFolderCellContent
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/** Where a held item was picked up. */
enum class DragOrigin { DRAWER, HOME, DOCK, FOLDER }

enum class DragPhase {
    IDLE,

    /** The finger is down and the icon follows it. */
    DRAGGING,

    /** The finger lifted; the icon glides to where it lands (or back) before the layout takes over. */
    SETTLING,
}

/** How a held icon is drawn: the home grid's own cell, so it looks like what it will become. */
data class DragLook(
    val cellWidthDp: Float,
    val cellHeightDp: Float,
    val iconDp: Float,
    val labelSp: Float,
    val showLabel: Boolean,
)

/** A drop target and the screen position (root pixels) of its centre, where the icon glides to. */
data class DropHover<T>(val target: T, val center: Offset)

/** The drop targets at the top of the screen while an icon is held, as on Pixel Launcher and Lawnchair. */
enum class DragAction { REMOVE, UNINSTALL }

/** Folder action triggered by hovering a folder or dwelling over an icon during drag. */
sealed interface FolderDropAction {
    data class CreateFolder(val targetKey: String) : FolderDropAction
    data class AddToFolder(val folderId: String) : FolderDropAction
}

/**
 * One icon or folder being dragged across the home, the dock, open folders, and the drawer. It lives
 * in the view model so drags crossing surfaces stay continuous, and every position is in root pixels.
 */
@Stable
class HomeDragState(
    private val commit: (
        key: String,
        origin: DragOrigin,
        originFolderId: String?,
        cell: GridCell?,
        dock: DockTarget?,
        folderAction: FolderDropAction?,
        reflow: Map<String, GridCell>,
    ) -> Boolean,
    private val commitFolderReorder: (folderId: String, appKey: String, toIndex: Int) -> Boolean = { _, _, _ -> false },
    /** Runs a top-bar drop action; returns true when the held item leaves the home (it fades out instead of flying back). */
    private val commitAction: (key: String, origin: DragOrigin, action: DragAction) -> Boolean = { _, _, _ -> false },
) {
    var locked: Boolean = false
    var onBlocked: (() -> Unit)? = null

    var app by mutableStateOf<AppEntry?>(null)
        private set
    var folder by mutableStateOf<HomeFolder?>(null)
        private set
    var folderApps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var phase by mutableStateOf(DragPhase.IDLE)
        private set
    var origin = DragOrigin.HOME
        private set
    var originFolderId by mutableStateOf<String?>(null)
        private set
    var leftFolderBounds by mutableStateOf(false)
        private set

    /** The finger. */
    var pointer by mutableStateOf(Offset.Zero)
        private set

    /** Finger minus the centre of the held icon, so a picked-up icon does not jump under the finger. */
    var grab by mutableStateOf(Offset.Zero)
        private set
    var settleCenter by mutableStateOf<Offset?>(null)
        private set
    var activeLook by mutableStateOf<DragLook?>(null)
        private set

    /** True while settling into a cell of the home pages, so the glide follows the pages as they scale back up. */
    var settleOnPages by mutableStateOf(false)
        private set

    /** The home cell the last drop landed on, while it settles. */
    var landedCell by mutableStateOf<GridCell?>(null)
        private set

    /** True while the held item settles into the Remove or Uninstall target: it shrinks and fades instead of landing. */
    var settleVanish by mutableStateOf(false)
        private set

    /** The folder drop the held app settles into: it shrinks into its place in the folder icon. */
    var settleIntoFolder by mutableStateOf<FolderDropAction?>(null)
        private set

    /** True when [settleCenter] is an icon's centre rather than a cell's, so the glide lines the icons up. */
    var settleAtIcon by mutableStateOf(false)
        private set

    /**
     * The icon of the folder an app was dragged out of, written when the folder closes behind the drag: a drop
     * that is refused flies back into it, as in Launcher3, since the folder is no longer open.
     */
    var folderReturn: FolderAnchor? = null

    /**
     * The spring-loaded scale of the home pages (1 at rest) and the root pixel it scales around. The pages write
     * them every frame of the scale animation and the ghost reads them in its layout and draw phases only.
     */
    var pagesScale by mutableFloatStateOf(1f)
    var pagesPivot by mutableStateOf(Offset.Zero)

    /** The Remove / Uninstall target under the finger, written by the drop-target bar. */
    var actionHover by mutableStateOf<DropHover<DragAction>?>(null)

    /** Look the page grid last reported; the next drag captures it. */
    var look: DragLook? = null
    var cellHover: DropHover<GridCell>? = null
    var cellFolderAction: FolderDropAction? = null

    /** The home icons that shift along to make room at [cellHover], applied with the drop. */
    var cellReflow: Map<String, GridCell>? = null
    var dockHover: DropHover<DockTarget>? = null
    var dockFolderAction: FolderDropAction? = null
    var folderReorderHover: DropHover<Int>? = null

    /** Tactile feedback callback attached by the root composition; kept plain so drag state stays unit-testable. */
    var onHaptic: (LauncherHaptic) -> Unit = {}

    private var originCenter = Offset.Zero
    private var drawerHidden = false

    val active: Boolean get() = phase == DragPhase.DRAGGING

    /** True while an icon held from the home or dock is in flight, or once a folder item leaves the folder card. */
    val activeOnHome: Boolean
        get() = phase == DragPhase.DRAGGING && (origin != DragOrigin.FOLDER || leftFolderBounds)

    /** True while a drag that started in the drawer is in flight, so the drawer and home swap roles. */
    val hidesDrawer: Boolean get() = phase != DragPhase.IDLE && drawerHidden

    /** True once an app dragged from an open folder leaves the folder card bounds onto the home screen. */
    val hidesOpenFolder: Boolean
        get() = phase != DragPhase.IDLE && origin == DragOrigin.FOLDER && leftFolderBounds

    /** True for the home or dock item [key] while it is held: its place stays empty until it lands. */
    fun isHolding(key: String): Boolean =
        phase != DragPhase.IDLE &&
            origin != DragOrigin.DRAWER &&
            origin != DragOrigin.FOLDER &&
            (app?.key == key || folder?.key == key)

    /** True for an app inside [folderId] while it is being dragged. */
    fun isHoldingInFolder(folderId: String, appKey: String): Boolean =
        phase != DragPhase.IDLE &&
            origin == DragOrigin.FOLDER &&
            originFolderId == folderId &&
            app?.key == appKey

    /** A new hold may begin while the previous drop still settles; the settle is cut short instead of the hold being lost. */
    private fun readyToBegin(): Boolean {
        if (phase == DragPhase.SETTLING) clear()
        return phase == DragPhase.IDLE
    }

    fun begin(
        app: AppEntry,
        origin: DragOrigin,
        finger: Offset,
        center: Offset,
        originFolderId: String? = null,
    ) {
        val look = look ?: return
        if (!readyToBegin()) return
        if (lockRefuses()) return
        this.app = app
        this.folder = null
        this.folderApps = emptyList()
        startDrag(origin, originFolderId, look, finger, center)
    }

    fun beginFolder(
        folder: HomeFolder,
        apps: List<AppEntry>,
        origin: DragOrigin,
        finger: Offset,
        center: Offset,
    ) {
        val look = look ?: return
        if (!readyToBegin()) return
        if (lockRefuses()) return
        this.app = null
        this.folder = folder
        this.folderApps = apps
        startDrag(origin, originFolderId = null, look = look, finger = finger, center = center)
    }

    private fun startDrag(
        origin: DragOrigin,
        originFolderId: String?,
        look: DragLook,
        finger: Offset,
        center: Offset,
    ) {
        this.origin = origin
        this.originFolderId = originFolderId
        this.leftFolderBounds = false
        folderReturn = null
        settleAtIcon = false
        activeLook = look
        pointer = finger
        // A drawer icon becomes a home icon, so its centre rides the finger; others keep their grab point.
        grab = if (origin == DragOrigin.DRAWER) Offset.Zero else finger - center
        originCenter = if (origin == DragOrigin.DRAWER) finger else center
        settleCenter = null
        settleOnPages = false
        settleVanish = false
        actionHover = null
        drawerHidden = origin == DragOrigin.DRAWER
        cellHover = null
        cellFolderAction = null
        cellReflow = null
        dockHover = null
        dockFolderAction = null
        folderReorderHover = null
        phase = DragPhase.DRAGGING
    }

    private fun lockRefuses(): Boolean {
        if (!locked) return false
        onHaptic(LauncherHaptic.INVALID_DROP)
        onBlocked?.invoke()
        return true
    }

    fun move(finger: Offset) {
        if (phase == DragPhase.DRAGGING) pointer = finger
    }

    /** The app held from an open folder left it: the folder closes and the home takes over the drag. */
    fun markLeftFolderBounds(returnTo: FolderAnchor? = null) {
        if (phase == DragPhase.DRAGGING && origin == DragOrigin.FOLDER) {
            folderReturn = returnTo
            leftFolderBounds = true
        }
    }

    /**
     * Ends the drag. [committed] is false when the drag is abandoned (Back, the launcher pausing) and the item
     * flies back. [pointerCancelled] is a gesture the system took away (ACTION_CANCEL, for example an edge
     * swipe): the item still lands on the cell or dock slot it was outlining, so the result matches what the user
     * saw, but never triggers Remove or Uninstall. Returns true when the item was placed.
     */
    fun finish(committed: Boolean, pointerCancelled: Boolean = false): Boolean {
        val heldKey = app?.key ?: folder?.key
        if (phase != DragPhase.DRAGGING || heldKey == null) return false
        settleVanish = false
        settleOnPages = false
        settleIntoFolder = null
        settleAtIcon = false
        landedCell = null

        if (origin == DragOrigin.FOLDER && !leftFolderBounds) {
            val reorder = folderReorderHover
            val folderId = originFolderId
            val accepted = committed && reorder != null && folderId != null &&
                commitFolderReorder(folderId, heldKey, reorder.target)
            settleCenter = if (accepted) reorder.center else originCenter
            phase = DragPhase.SETTLING
            if (accepted) {
                onHaptic(LauncherHaptic.DROP_CONFIRM)
            } else if (committed && !pointerCancelled) {
                onHaptic(LauncherHaptic.INVALID_DROP)
            }
            return accepted
        }

        val action = actionHover
        if (committed && !pointerCancelled && action != null) {
            val gone = commitAction(heldKey, origin, action.target)
            if (gone) {
                settleCenter = action.center
                settleVanish = true
                phase = DragPhase.SETTLING
                onHaptic(LauncherHaptic.DROP_CONFIRM)
            } else {
                flyBack()
                onHaptic(if (action.target == DragAction.UNINSTALL) LauncherHaptic.DROP_CONFIRM else LauncherHaptic.INVALID_DROP)
            }
            return gone
        }

        val dock = dockHover
        val cell = cellHover
        val folderAction = if (dock != null) dockFolderAction else cellFolderAction
        val accepted = committed &&
            (dock != null || cell != null || folderAction != null) &&
            commit(
                heldKey, origin, originFolderId, cell?.target, dock?.target, folderAction,
                if (dock == null && folderAction == null) cellReflow.orEmpty() else emptyMap(),
            )
        if (accepted) {
            settleCenter = dock?.center ?: cell?.center
            settleOnPages = dock == null
            landedCell = if (dock == null && folderAction == null) cell?.target else null
            settleIntoFolder = folderAction
            phase = DragPhase.SETTLING
            val createsOrAddsFolder = folderAction is FolderDropAction.CreateFolder ||
                (folderAction is FolderDropAction.AddToFolder && folderAction.folderId != originFolderId)
            onHaptic(if (createsOrAddsFolder) LauncherHaptic.FOLDER_CREATE else LauncherHaptic.DROP_CONFIRM)
        } else {
            flyBack()
            if (committed && !pointerCancelled) onHaptic(LauncherHaptic.INVALID_DROP)
        }
        return accepted
    }

    private fun flyBack() {
        if (origin == DragOrigin.DRAWER) {
            clear()
            return
        }
        val folderId = originFolderId
        val home = folderReturn
        if (origin == DragOrigin.FOLDER && leftFolderBounds && folderId != null && home != null) {
            settleCenter = home.bounds.center
            settleAtIcon = true
            settleOnPages = home.onPages
            settleIntoFolder = FolderDropAction.AddToFolder(folderId)
            phase = DragPhase.SETTLING
            return
        }
        settleCenter = originCenter
        settleOnPages = origin == DragOrigin.HOME
        phase = DragPhase.SETTLING
    }

    /** Drops the drag without a gesture, for example on Back or when the launcher pauses: the item flies back. */
    fun cancel() {
        if (phase == DragPhase.DRAGGING) finish(false)
    }

    /** Forgets any drag at once, whatever its phase, for surfaces that leave composition mid-drag. */
    fun reset() {
        if (phase != DragPhase.IDLE) clear()
    }

    /** The settle animation ended; a drag that began meanwhile is left alone. */
    fun settled() {
        if (phase == DragPhase.SETTLING) clear()
    }

    private fun clear() {
        phase = DragPhase.IDLE
        app = null
        folder = null
        folderApps = emptyList()
        originFolderId = null
        leftFolderBounds = false
        activeLook = null
        settleCenter = null
        settleOnPages = false
        settleVanish = false
        settleIntoFolder = null
        settleAtIcon = false
        folderReturn = null
        landedCell = null
        actionHover = null
        drawerHidden = false
        cellHover = null
        cellFolderAction = null
        cellReflow = null
        dockHover = null
        dockFolderAction = null
        folderReorderHover = null
    }

    /**
     * The gesture callbacks for [app] picked up at [origin]. [onDropped] runs when the drop was accepted
     * (the drawer closes itself there).
     */
    fun dragOf(
        app: AppEntry,
        origin: DragOrigin,
        originFolderId: String? = null,
        onDropped: () -> Unit = {},
    ): AppDrag = AppDrag(
        start = { finger, center -> begin(app, origin, finger, center, originFolderId) },
        move = ::move,
        finish = { committed, cancelled -> if (finish(committed, cancelled)) onDropped() },
    )

    fun dragOfFolder(folder: HomeFolder, apps: List<AppEntry>, origin: DragOrigin): AppDrag = AppDrag(
        start = { finger, center -> beginFolder(folder, apps, origin, finger, center) },
        move = ::move,
        finish = { committed, cancelled -> finish(committed, cancelled) },
    )
}

/** The held icon or folder, drawn above everything and gliding to its landing cell when released. */
@Composable
fun HomeDragGhost(drag: HomeDragState, reduceMotion: Boolean, folders: Map<String, HomeFolder>) {
    // If the ghost leaves composition mid-settle nothing else would end the drag, and every later hold would be refused.
    DisposableEffect(drag) { onDispose { drag.settled() } }
    val heldApp = drag.app
    val heldFolder = drag.folder
    if (heldApp == null && heldFolder == null) return
    val look = drag.activeLook ?: return
    val density = LocalDensity.current
    val tokens = LocalStyleTokens.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val settle = remember { Animatable(0f) }
    LaunchedEffect(drag.phase) {
        if (drag.phase == DragPhase.SETTLING) {
            settle.snapTo(0f)
            val millis = if (drag.settleIntoFolder != null) FOLDER_DROP_MILLIS else SETTLE_MILLIS
            settle.animateTo(1f, tween(if (reduceMotion) 0 else millis, easing = FastOutSlowInEasing))
            drag.settled()
        } else {
            settle.snapTo(0f)
        }
    }
    val width = with(density) { look.cellWidthDp.dp.roundToPx() }
    val height = with(density) { look.cellHeightDp.dp.roundToPx() }
    val liftPx = with(density) { LIFT_ELEVATION.dp.toPx() }
    val exclusionHalfHeight = with(density) { (EXCLUSION_HEIGHT / 2).roundToPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // A cell's icon sits above its centre by half the label block under it.
    val showLabel = heldFolder?.appearance?.label?.isVisible(look.showLabel) ?: look.showLabel
    val iconAbovePx = if (showLabel) with(density) { (6.dp.toPx() + (look.labelSp * 1.2f).sp.toPx()) / 2f } else 0f
    // Apps beyond the visible preview shrink toward the center of the folder.
    val intoFolder = drag.settleIntoFolder
    val preview = when (intoFolder) {
        null -> null
        is FolderDropAction.CreateFolder -> FolderPreviewLayout.items(2, rtl)[1]
        is FolderDropAction.AddToFolder -> folders[intoFolder.folderId]?.let { folder ->
            val existing = heldApp?.key?.let(folder.apps::indexOf) ?: -1
            val index = if (existing >= 0) existing else folder.apps.size
            val count = if (existing >= 0) folder.apps.size else folder.apps.size + 1
            FolderPreviewLayout.items(count, rtl, folder.appearance.preview).getOrNull(index)
        }
    }?.let(FolderPreviewLayout::art)
    val folderSlot = if (preview == null) Offset.Zero else {
        val iconPx = with(density) { look.iconDp.dp.toPx() }
        Offset(
            (preview.left + preview.size / 2f - 0.5f) * iconPx,
            (preview.top + preview.size / 2f - 0.5f) * iconPx,
        )
    }
    val folderScale = if (intoFolder == null) 1f else preview?.size ?: FolderPreviewLayout.MIN_SCALE
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(GHOST_Z)
            .onGloballyPositioned { rootOrigin = it.positionInRoot() },
    ) {
        if (drag.phase == DragPhase.DRAGGING) {
            // A strip across the screen that follows the finger keeps the system back gesture from taking a held
            // icon near the edges. Android honours at most 200dp of exclusion per edge, so it is not the full height.
            Box(
                Modifier
                    .offset { IntOffset(0, (drag.pointer.y - rootOrigin.y).roundToInt() - exclusionHalfHeight) }
                    .fillMaxWidth()
                    .height(EXCLUSION_HEIGHT)
                    .systemGestureExclusion(),
            )
        }
        Box(
            Modifier
                .size(look.cellWidthDp.dp, look.cellHeightDp.dp)
                .offset {
                    val held = drag.pointer - drag.grab
                    val centre = drag.settleCenter?.let { landing ->
                        // An icon's centre is above its cell's by half the label block.
                        val to = landing + folderSlot + if (drag.settleAtIcon) Offset(0f, iconAbovePx) else Offset.Zero
                        val target = if (drag.settleOnPages) drag.pagesPivot + (to - drag.pagesPivot) * drag.pagesScale else to
                        held + (target - held) * settle.value
                    } ?: held
                    IntOffset(
                        (centre.x - rootOrigin.x - width / 2f).roundToInt(),
                        (centre.y - rootOrigin.y - height / 2f).roundToInt(),
                    )
                }
                .graphicsLayer {
                    // Reduced motion keeps the shadow (a state cue) but drops the scale.
                    val t = settle.value
                    val end = when {
                        drag.settleVanish -> VANISH_SCALE
                        drag.settleOnPages -> drag.pagesScale
                        else -> 1f
                    } * folderScale
                    val scale = if (reduceMotion) 1f else (1f + LIFT_SCALE) * (1f - t) + end * t
                    scaleX = scale
                    scaleY = scale
                    alpha = when {
                        drag.settleVanish -> 1f - t
                        // The folder icon already shows the app; the copy fades as it arrives.
                        intoFolder != null -> ((1f - t) / (1f - FOLDER_FADE_FROM)).coerceIn(0f, 1f)
                        else -> 1f
                    }
                    if (intoFolder != null && size.height > 0f) {
                        transformOrigin = TransformOrigin(0.5f, 0.5f - iconAbovePx / size.height)
                    }
                },
        ) {
            val iconMod = Modifier.graphicsLayer {
                shadowElevation = liftPx * (1f - settle.value)
                shape = tokens.iconShape.composeShape()
                clip = false
            }
            if (heldApp != null) {
                GridAppCellContent(
                    app = heldApp,
                    iconSize = look.iconDp.dp,
                    labelSp = look.labelSp,
                    showLabel = look.showLabel,
                    contentColor = tokens.onWallpaper,
                    onWallpaper = true,
                    fillHeight = true,
                    modifier = iconMod,
                )
            } else if (heldFolder != null) {
                GridFolderCellContent(
                    folder = heldFolder,
                    apps = remember(drag.folderApps) { drag.folderApps.toImmutableList() },
                    iconSize = look.iconDp.dp,
                    labelSp = look.labelSp,
                    showLabel = look.showLabel,
                    contentColor = tokens.onWallpaper,
                    onWallpaper = true,
                    fillHeight = true,
                    modifier = iconMod,
                )
            }
        }
    }
}

/** True when the user asked for reduced motion in Settings or switched animations off system-wide. */
@Composable
fun rememberReduceMotion(setting: Boolean): Boolean {
    val systemOff = rememberSystemAnimationsOff()
    return setting || systemOff
}

/**
 * Whether Android's animator duration scale is 0 ("Remove animations"). Observed, so flipping the system
 * setting while the launcher is alive takes effect straight away instead of at the next process start.
 */
@Composable
fun rememberSystemAnimationsOff(): Boolean {
    val context = LocalContext.current
    var off by remember(context) { mutableStateOf(systemAnimationsDisabled(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                off = systemAnimationsDisabled(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
        )
        // Missed changes while not observing, e.g. between a previous dispose and this registration.
        off = systemAnimationsDisabled(context)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return off
}

/** As long as the pages take to scale back up, so a dropped icon lands together with them. */
internal const val SETTLE_MILLIS = 260
private const val LIFT_SCALE = 0.1f
private const val VANISH_SCALE = 0.4f

/** Launcher3's `FolderIcon.DROP_IN_ANIMATION_DURATION`; the copy fades over its last part. */
private const val FOLDER_DROP_MILLIS = 400
private const val FOLDER_FADE_FROM = 0.6f
private val EXCLUSION_HEIGHT = 200.dp
private const val LIFT_ELEVATION = 12f
private const val GHOST_Z = 10f
