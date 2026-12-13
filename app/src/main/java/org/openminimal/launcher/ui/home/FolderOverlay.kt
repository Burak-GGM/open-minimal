/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (folder/Folder.java, folder/FolderAnimationManager.java).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.IconCurve
import org.openminimal.launcher.data.IconOutline
import org.openminimal.launcher.data.ResolvedIconShape
import org.openminimal.launcher.data.FolderColor
import org.openminimal.launcher.data.FolderPreviewStyle
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.FolderIcon
import org.openminimal.launcher.ui.components.iconPath
import org.openminimal.launcher.ui.components.FolderPreviewLayout
import org.openminimal.launcher.ui.components.GridAppCell
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.rememberFolderChildActions
import org.openminimal.launcher.ui.components.folderContainerColor
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.frostedPanel

/**
 * Where an open folder came from: its icon's bounds in root pixels, whether that icon is on the home pages
 * (which shrink while an icon is held) rather than in the dock, and whether it sits on a phone-landscape side dock.
 */
@Immutable
data class FolderAnchor(val bounds: Rect, val onPages: Boolean, val onSideDock: Boolean = false)

/** Written by a folder icon as it is laid out and read when it is tapped, without recomposing anything. */
class FolderIconBounds {
    private var coordinates: LayoutCoordinates? = null
    private var last: Rect = Rect.Zero

    /**
     * Where the icon is when a folder opens, measured on demand: tracking it with `onGloballyPositioned`
     * recomputed root bounds for every folder icon on every frame of a page swipe. The last attached
     * bounds stand in once the icon has left the layout.
     */
    val bounds: Rect
        get() {
            coordinates?.takeIf { it.isAttached }?.let { last = it.boundsInRoot() }
            return last
        }

    fun attach(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }
}

// Material 3's emphasized easing: the panel decelerates out of the icon and accelerates back into it.
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val OPEN_MILLIS = 400
private const val CLOSE_MILLIS = 300
private const val REDUCED_MOTION_FADE_MILLIS = 120
private const val FOLDER_REORDER_MILLIS = 200
/** How far the panel has opened when a requested rename starts, so the keyboard does not fight the growth. */
private const val RENAME_AFTER_PROGRESS = 0.85f

/**
 * The open folder over the home. It stays composed while it animates closed, and while an app dragged out of it
 * is still held, because that app's gesture lives in the folder. [progress] (0 closed, 1 open) is shared with
 * the home, which blurs by it.
 */
@Composable
fun FolderOverlayHost(
    state: UiState,
    vm: LauncherViewModel,
    progress: Animatable<Float, AnimationVector1D>,
    backdrop: FolderBackdrop,
    reduceMotion: Boolean,
) {
    val drag = vm.homeDrag
    val folderDefaults = state.settings.appearance.defaultFolderAppearance
    val live = vm.openFolderId?.let { state.settings.grid.folders[it]?.withDefaults(folderDefaults) }
    var last by remember { mutableStateOf<HomeFolder?>(null) }
    var lastAnchor by remember { mutableStateOf<FolderAnchor?>(null) }
    val openAnchor = vm.openFolderAnchor
    SideEffect {
        if (live != null) {
            last = live
            lastAnchor = openAnchor
        }
    }
    val folder = live ?: last
    val anchor = if (live != null) openAnchor else lastAnchor
    val open = live != null
    val haptics = LocalLauncherHaptics.current
    var wasOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        if (open && !wasOpen) {
            haptics.perform(LauncherHaptic.FOLDER_OPEN)
        } else if (!open && wasOpen && !drag.hidesOpenFolder) {
            haptics.perform(LauncherHaptic.FOLDER_CLOSE)
        }
        wasOpen = open
    }
    LaunchedEffect(open, reduceMotion) {
        val millis = when {
            reduceMotion -> REDUCED_MOTION_FADE_MILLIS
            open -> OPEN_MILLIS
            else -> CLOSE_MILLIS
        }
        progress.animateTo(if (open) 1f else 0f, tween(millis, easing = if (open) EmphasizedDecelerate else EmphasizedAccelerate))
    }
    val showing by remember { derivedStateOf { progress.value > 0f } }
    val heldFromIt = folder != null && drag.phase != DragPhase.IDLE &&
        drag.origin == DragOrigin.FOLDER && drag.originFolderId == folder.id
    val covering = if (folder != null && (open || showing)) folder.id else null
    SideEffect { vm.coveredFolderId = covering }
    if (folder == null || !(open || showing || heldFromIt)) return
    FolderPanel(folder, anchor, open, progress, backdrop, state, vm, reduceMotion)
}

/** The panel's layout, in pixels of the overlay. */
private data class PanelGeometry(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val pad: Float,
    val footer: Float,
    val cellWidth: Float,
    val cellHeight: Float,
    /** The icon's centre below a cell's top. */
    val iconY: Float,
    val iconPx: Float,
) {
    val centreX: Float get() = left + width / 2f
    val centreY: Float get() = top + height / 2f
    val gridLeft: Float get() = left + pad
    val gridTop: Float get() = top + pad

    fun contains(x: Float, y: Float): Boolean = x in left..(left + width) && y in top..(top + height)
}

private data class RevealShape(
    val width: Float,
    val height: Float,
    val corner: Float,
    val iconShape: ResolvedIconShape,
    val panelOutline: List<IconCurve>?,
    val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val left = (size.width - width) / 2f
        val top = (size.height - height) / 2f
        return when {
            panelOutline != null && progress < 1f -> {
                val curves = IconOutline.morph(iconShape, panelOutline, progress)
                Outline.Generic(iconPath(curves, width, height, left, top))
            }
            else -> Outline.Rounded(RoundRect(left, top, left + width, top + height, CornerRadius(corner)))
        }
    }
}

@Composable
private fun FolderPanel(
    folder: HomeFolder,
    anchor: FolderAnchor?,
    open: Boolean,
    progress: Animatable<Float, AnimationVector1D>,
    backdrop: FolderBackdrop,
    state: UiState,
    vm: LauncherViewModel,
    reduceMotion: Boolean,
) {
    val apps = remember(folder.apps, state.apps, state.shortcuts) { state.resolve(folder.apps) }
    LaunchedEffect(open, apps.isEmpty()) { if (open && apps.isEmpty()) vm.closeFolder() }
    if (apps.isEmpty()) return

    val tokens = LocalStyleTokens.current
    val scheme = MaterialTheme.colorScheme
    val drag = vm.homeDrag
    val layoutDirection = LocalLayoutDirection.current
    val rtl = layoutDirection == LayoutDirection.Rtl
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current

    // The name is plain text until tapped, then an inline field; Done, a tap elsewhere or closing saves it, and
    // an empty name becomes the default one (in the view model).
    var editing by remember(folder.id) { mutableStateOf(false) }
    val nameState = rememberTextFieldState(folder.name)
    val nameFocus = remember { FocusRequester() }
    val currentName by rememberUpdatedState(folder.name)
    fun commitRename() {
        if (!editing) return
        editing = false
        val name = nameState.text.toString().trim()
        if (name != currentName) vm.renameFolder(folder.id, name)
    }
    LaunchedEffect(editing) { if (editing) nameFocus.requestFocus() }
    // "Rename" in the long-press menu opens the folder with its title already in edit mode: once the panel has
    // grown, the field takes focus exactly as if the title had been tapped.
    val renameRequested = vm.folderRenameRequest == folder.id
    LaunchedEffect(open, renameRequested) {
        if (!open || !renameRequested) return@LaunchedEffect
        snapshotFlow { progress.value }.first { it >= RENAME_AFTER_PROGRESS }
        nameState.setTextAndSelectAll(currentName)
        editing = true
        vm.consumeFolderRenameRequest()
    }
    LaunchedEffect(open) {
        if (!open) {
            commitRename()
            focusManager.clearFocus()
        }
    }
    DisposableEffect(folder.id) {
        onDispose {
            if (editing) {
                val name = nameState.text.toString().trim()
                if (name != currentName) vm.renameFolder(folder.id, name)
            }
        }
    }
    BackHandler(enabled = open && !drag.active) {
        commitRename()
        focusManager.clearFocus()
        vm.closeFolder()
    }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val smallestWidthDp = rememberSmallestWidthDp()

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val insets = WindowInsets.safeDrawing
        val safeWidthDp = with(density) {
            (constraints.maxWidth - insets.getLeft(density, layoutDirection) - insets.getRight(density, layoutDirection))
                .coerceAtLeast(1).toDp().value
        }
        val safeHeightDp = with(density) {
            (constraints.maxHeight - insets.getTop(density) - insets.getBottom(density))
                .coerceAtLeast(1).toDp().value
        }
        val profile = LauncherDeviceProfile.resolve(
            windowWidthDp = safeWidthDp,
            windowHeightDp = safeHeightDp,
            smallestWidthDp = smallestWidthDp,
            settings = state.settings,
            fontScale = density.fontScale,
        )
        val look = drag.look
        val baseIconDp = look?.iconDp ?: profile.workspaceIconDp
        val labelSp = profile.gridLabelSp
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val anchorLocal = anchor?.bounds?.translate(-origin)
        val (grid, geometry, fittedIconDp) = with(density) {
            val margin = 16.dp.toPx()
            val pad = 16.dp.toPx()
            val footer = 56.dp.toPx()
            val iconPx = baseIconDp.dp.toPx()
            val labelBlock = 6.dp.toPx() + (labelSp * 1.2f).sp.toPx()
            val wantCellHeight = iconPx + labelBlock + 20.dp.toPx()
            val minCell = iconPx + 16.dp.toPx()
            val wantCellWidth = (look?.cellWidthDp?.dp?.toPx() ?: (iconPx + 28.dp.toPx())).coerceIn(minCell, maxOf(minCell, iconPx * 1.9f))
            var boundLeft = insets.getLeft(density, layoutDirection) + margin
            var boundRight = widthPx - insets.getRight(density, layoutDirection) - margin
            var boundTop = insets.getTop(density) + margin
            var boundBottom = heightPx - insets.getBottom(density) - margin
            val fitted = FolderGrid.fitPanel(
                count = apps.size,
                maxColumns = profile.folderMaxColumns,
                maxRows = profile.folderMaxRows,
                wantCellWidth = wantCellWidth,
                wantCellHeight = wantCellHeight,
                wantIconSize = iconPx,
                labelBlock = labelBlock,
                pad = pad,
                footer = footer,
                availableWidth = (boundRight - boundLeft).coerceAtLeast(1f),
                availableHeight = (boundBottom - boundTop).coerceAtLeast(1f),
            )
            // A dock folder opens beside the dock (horizontally for the side dock, vertically for top/bottom docks).
            if (anchor != null && anchorLocal != null && !anchor.onPages) {
                if (anchor.onSideDock) {
                    if (anchorLocal.center.x > widthPx / 2f) {
                        val right = minOf(boundRight, anchorLocal.left - margin)
                        if (right - boundLeft >= fitted.width) boundRight = right
                    } else {
                        val left = maxOf(boundLeft, anchorLocal.right + margin)
                        if (boundRight - left >= fitted.width) boundLeft = left
                    }
                } else if (anchorLocal.center.y > heightPx / 2f) {
                    val bottom = minOf(boundBottom, anchorLocal.top - margin)
                    if (bottom - boundTop >= fitted.height) boundBottom = bottom
                } else {
                    val top = maxOf(boundTop, anchorLocal.bottom + margin)
                    if (boundBottom - top >= fitted.height) boundTop = top
                }
            }
            val (left, top) = FolderGrid.panelOrigin(
                anchorLocal?.center?.x, anchorLocal?.center?.y, fitted.width, fitted.height,
                boundLeft, boundTop, boundRight, boundBottom,
            )
            Triple(
                fitted.grid,
                PanelGeometry(
                    left = left,
                    top = top,
                    width = fitted.width,
                    height = fitted.height,
                    pad = pad,
                    footer = footer,
                    cellWidth = fitted.cellWidth,
                    cellHeight = fitted.cellHeight,
                    iconY = fitted.cellHeight / 2f - labelBlock / 2f,
                    iconPx = fitted.iconSize,
                ),
                fitted.iconSize.toDp().value,
            )
        }
        val pageCount = FolderGrid.pageCount(apps.size, grid)
        val pagerState = rememberPagerState { pageCount }
        LaunchedEffect(pageCount) {
            if (pagerState.currentPage >= pageCount) pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
        }
        val geo by rememberUpdatedState(geometry)
        val currentOrigin by rememberUpdatedState(origin)

        // The folder icon now: icons on the home pages shrink with them while something is held.
        val anchorNow: () -> Rect? = remember(anchor) {
            {
                val bounds = anchor?.bounds
                if (bounds == null) {
                    null
                } else {
                    val o = currentOrigin
                    val scale = if (anchor.onPages) drag.pagesScale else 1f
                    if (scale == 1f) {
                        bounds.translate(-o)
                    } else {
                        val pivot = drag.pagesPivot
                        Rect(pivot + (bounds.topLeft - pivot) * scale - o, pivot + (bounds.bottomRight - pivot) * scale - o)
                    }
                }
            }
        }

        // Dragging inside the folder: the cell under the held icon, the order the others make room in, and the
        // folder closing once the icon has been outside the panel for a moment.
        val heldKey = drag.app?.key?.takeIf {
            drag.phase != DragPhase.IDLE && drag.origin == DragOrigin.FOLDER && drag.originFolderId == folder.id
        }
        val draggingHere by remember(folder.id) {
            derivedStateOf {
                drag.active && drag.origin == DragOrigin.FOLDER && drag.originFolderId == folder.id && !drag.leftFolderBounds
            }
        }
        val rawSlot by remember(folder.id, apps.size, grid, rtl) {
            derivedStateOf(structuralEqualityPolicy()) {
                if (!draggingHere || pagerState.isScrollInProgress) return@derivedStateOf null
                val g = geo
                val c = drag.pointer - drag.grab - currentOrigin
                FolderGrid.slotAt(
                    c.x - g.gridLeft, c.y - g.gridTop, g.cellWidth, g.cellHeight, grid, pagerState.currentPage, apps.size, rtl,
                )
            }
        }
        var slot by remember(folder.id) { mutableStateOf<Int?>(null) }
        LaunchedEffect(rawSlot) {
            val next = rawSlot ?: return@LaunchedEffect
            if (next != slot) {
                delay(FolderGrid.REORDER_DELAY_MILLIS)
                slot = next
            }
        }
        LaunchedEffect(drag.phase) { if (drag.phase == DragPhase.IDLE) slot = null }
        val keys = remember(apps) { apps.map { it.key } }
        val shown = remember(keys, heldKey, slot) { if (heldKey != null) FolderGrid.reordered(keys, heldKey, slot) else keys }
        val hover = slot?.let { target ->
            val pos = FolderGrid.position(target, grid)
            val column = if (rtl) grid.columns - 1 - pos.column else pos.column
            DropHover(
                target,
                origin + Offset(
                    geometry.gridLeft + (column + 0.5f) * geometry.cellWidth,
                    geometry.gridTop + (pos.row + 0.5f) * geometry.cellHeight,
                ),
            )
        }
        val currentHover by rememberUpdatedState(hover)
        LaunchedEffect(folder.id) {
            snapshotFlow { if (draggingHere) currentHover else null }.collect { drag.folderReorderHover = it }
        }
        val outside by remember(folder.id) {
            derivedStateOf(structuralEqualityPolicy()) {
                val p = drag.pointer - currentOrigin
                draggingHere && !geo.contains(p.x, p.y)
            }
        }
        LaunchedEffect(outside) {
            if (outside) {
                delay(FolderGrid.EXIT_CLOSE_DELAY_MILLIS)
                drag.markLeftFolderBounds(anchor)
                vm.closeFolder()
            }
        }
        // Resting at the panel's side turns the page, as Launcher3's folder scroll hint does.
        val edge by remember(folder.id, pageCount) {
            derivedStateOf(structuralEqualityPolicy()) {
                if (pageCount <= 1 || !draggingHere) return@derivedStateOf 0
                val g = geo
                val p = drag.pointer - currentOrigin
                val zone = g.pad + g.cellWidth * 0.25f
                when {
                    !g.contains(p.x, p.y) -> 0
                    p.x < g.left + zone -> -1
                    p.x > g.left + g.width - zone -> 1
                    else -> 0
                }
            }
        }
        val haptics = LocalLauncherHaptics.current
        LaunchedEffect(edge) {
            if (edge == 0) return@LaunchedEffect
            while (true) {
                delay(FolderGrid.PAGE_FLIP_DELAY_MILLIS)
                // Pages run right to left in RTL, so the left side is the next page there.
                val target = pagerState.currentPage + if (rtl) -edge else edge
                if (target !in 0 until pageCount) break
                haptics.perform(LauncherHaptic.PAGE_SNAP)
                if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
            }
        }

        val panelCorner = if (tokens.style == LauncherStyle.ANDROID) 28.dp else tokens.settingsCardCorner.coerceAtLeast(16.dp)
        val panelShape = RoundedCornerShape(panelCorner)
        val panelCornerPx = with(density) { panelCorner.toPx() }
        val panelOutline = remember(tokens.iconShape, geometry.width, geometry.height, panelCornerPx) {
            when (tokens.iconShape) {
                ResolvedIconShape.SQUIRCLE, ResolvedIconShape.TEARDROP ->
                    IconOutline.roundedPanel(geometry.width, geometry.height, panelCornerPx)
                else -> null
            }
        }
        val elevationPx = with(density) { (if (tokens.style == LauncherStyle.GLASS && !tokens.opaque) 0.dp else 8.dp).toPx() }
        val iconColor = folderContainerColor(tokens, folder.appearance.color)
        val autoPanelColor = frostedContainerColor(tokens.menuContainer)
        val panelColor = if (folder.appearance.color == FolderColor.AUTO) autoPanelColor else lerp(autoPanelColor, iconColor, 0.3f)
        val scrimColor = if (backdrop.tinted) tokens.scrimBottom.copy(alpha = 1f) else Color.Black
        val morph = !reduceMotion && anchor != null
        val previewItems = remember(apps.size, rtl, folder.appearance.preview) {
            FolderPreviewLayout.items(apps.size, rtl, folder.appearance.preview).map(FolderPreviewLayout::art)
        }
        val stack = folder.appearance.preview == FolderPreviewStyle.STACK

        // The dim behind the panel; a tap on it closes the folder.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(scrimColor, alpha = backdrop.dim * progress.value) }
                .then(
                    if (open) {
                        Modifier.pointerInput(folder.id) {
                            detectTapGestures {
                                commitRename()
                                focusManager.clearFocus()
                                vm.closeFolder()
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        )

        with(density) {
            Box(
                Modifier
                    .absoluteOffset { IntOffset(geometry.left.roundToInt(), geometry.top.roundToInt()) }
                    .size(geometry.width.toDp(), geometry.height.toDp())
                    .graphicsLayer {
                        val p = progress.value
                        val g = geo
                        val a = anchorNow()
                        shadowElevation = elevationPx * p
                        clip = true
                        if (!morph || a == null) {
                            // Reduced motion only fades; without an icon to grow from, it also scales up a little.
                            alpha = p
                            if (!reduceMotion) {
                                val s = 0.92f + 0.08f * p
                                scaleX = s
                                scaleY = s
                            }
                            shape = panelShape
                            return@graphicsLayer
                        }
                        val t = FolderMotion.panel(p, a.center.x, a.center.y, a.width, g.left, g.top, g.width, g.height)
                        scaleX = t.scale
                        scaleY = t.scale
                        translationX = t.translationX
                        translationY = t.translationY
                        val (w, h, corner) = FolderMotion.reveal(p, g.width, g.height, tokens.iconCornerFraction, panelCornerPx)
                        shape = RevealShape(w, h, corner, tokens.iconShape, panelOutline, p)
                        // Closed after a drag left it, it stays composed but must not cover the folder icon.
                        alpha = if (p > 0f) 1f else 0f
                    }
                    .frostedPanel(panelShape, tokens.menuContainer)
                    .drawBehind { drawRect(lerp(iconColor, panelColor, if (morph) progress.value else 1f)) }
                    .let { m -> (tokens.menuBorder ?: tokens.settingsCardBorder)?.let { m.border(tokens.borderWidth, it, panelShape) } ?: m }
                    // Taps on the panel's own space stay here (they would close the folder through the dim).
                    .pointerInput(folder.id) {
                        detectTapGestures {
                            commitRename()
                            focusManager.clearFocus()
                        }
                    },
            ) {
                val pageContent: @Composable (Int) -> Unit = { page ->
                    Box(Modifier.fillMaxSize()) {
                        apps.forEachIndexed { modelIndex, app ->
                            val shownIndex = shown.indexOf(app.key).coerceAtLeast(0)
                            // The held app stays on its own page so its gesture survives a page turn.
                            val pageOf = FolderGrid.position(if (app.key == heldKey) modelIndex else shownIndex, grid).page
                            if (pageOf == page) {
                                key(app.key) {
                                    FolderAppCell(
                                        app = app,
                                        folder = folder,
                                        modelIndex = modelIndex,
                                        count = apps.size,
                                        shownIndex = shownIndex,
                                        grid = grid,
                                        geometry = geometry,
                                        rtl = rtl,
                                        labelSp = labelSp,
                                        iconDp = fittedIconDp,
                                        morph = morph && modelIndex < previewItems.size && page == 0,
                                        preview = previewItems.getOrNull(modelIndex),
                                        stack = stack,
                                        anchorNow = anchorNow,
                                        progress = progress,
                                        reduceMotion = reduceMotion,
                                        state = state,
                                        vm = vm,
                                        onLaunch = { source ->
                                            commitRename()
                                            vm.launch(app, source)
                                            vm.closeFolder()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                val gridModifier = Modifier
                    .absoluteOffset { IntOffset(geometry.pad.roundToInt(), geometry.pad.roundToInt()) }
                    .size((geometry.cellWidth * grid.columns).toDp(), (geometry.cellHeight * grid.rows).toDp())
                if (pageCount > 1) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = gridModifier,
                        beyondViewportPageCount = pageCount,
                        userScrollEnabled = open && !drag.active,
                    ) { page -> pageContent(page) }
                } else {
                    Box(gridModifier) { pageContent(0) }
                }

                // The footer, Launcher3's: the name at the start, the page dots at the end.
                Row(
                    Modifier
                        .absoluteOffset { IntOffset(0, (geometry.height - geometry.footer).roundToInt()) }
                        .size(geometry.width.toDp(), geometry.footer.toDp())
                        .padding(horizontal = geometry.pad.toDp())
                        .graphicsLayer { alpha = fadeIn(progress.value, morph) }
                        // Taps in the name field place the cursor; they must not reach the panel and end editing.
                        .pointerInput(Unit) { detectTapGestures { } },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FolderName(
                        name = folder.name,
                        editing = editing,
                        nameState = nameState,
                        focusRequester = nameFocus,
                        onStartEditing = {
                            nameState.setTextAndSelectAll(folder.name)
                            editing = true
                        },
                        onDone = {
                            commitRename()
                            focusManager.clearFocus()
                        },
                        onFocusLost = { commitRename() },
                        enabled = open,
                        modifier = Modifier.weight(1f),
                    )
                    if (pageCount > 1) {
                        PageDots(
                            count = pageCount,
                            current = pagerState.currentPage,
                            color = scheme.onSurface,
                            goToPage = { commitRename(); pagerState.requestScrollToPage(it) },
                        )
                    }
                    // Batch add, not drag: hidden while the layout is locked, like every other way of adding apps.
                    if (open && !state.settings.lockHomeLayout) {
                        IconButton(
                            onClick = {
                                commitRename()
                                vm.requestAddAppsToFolder(folder.key, vertical = false)
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = stringResource(R.string.folder_add_apps),
                                tint = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Content that is not flying in from the icon fades in over the second part of the opening. */
private fun fadeIn(progress: Float, morph: Boolean): Float =
    if (!morph) 1f else ((progress - 0.4f) / 0.6f).coerceIn(0f, 1f)

@Composable
private fun FolderAppCell(
    app: AppEntry,
    folder: HomeFolder,
    modelIndex: Int,
    count: Int,
    shownIndex: Int,
    grid: FolderGrid.Size,
    geometry: PanelGeometry,
    rtl: Boolean,
    labelSp: Float,
    iconDp: Float,
    morph: Boolean,
    preview: FolderPreviewLayout.Item?,
    stack: Boolean,
    anchorNow: () -> Rect?,
    progress: Animatable<Float, AnimationVector1D>,
    reduceMotion: Boolean,
    state: UiState,
    vm: LauncherViewModel,
    onLaunch: (org.openminimal.launcher.system.AppLaunchSource?) -> Unit,
) {
    val drag = vm.homeDrag
    val density = LocalDensity.current
    val pos = FolderGrid.position(shownIndex, grid)
    val column = if (rtl) grid.columns - 1 - pos.column else pos.column
    val target = IntOffset((column * geometry.cellWidth).roundToInt(), (pos.row * geometry.cellHeight).roundToInt())
    val position = animateIntOffsetAsState(
        target,
        tween(if (reduceMotion) 0 else FOLDER_REORDER_MILLIS),
        label = "folder icon position",
    )
    val geo by rememberUpdatedState(geometry)
    val cellDrag = remember(app, folder.id, drag) { drag.dragOf(app, DragOrigin.FOLDER, originFolderId = folder.id) }
    val labelAlpha = remember(morph) { if (morph) ({ ((progress.value - 0.5f) / 0.5f).coerceIn(0f, 1f) }) else null }
    with(density) {
        GridAppCell(
            app = app,
            iconSize = iconDp.dp,
            labelSp = labelSp,
            showLabel = true,
            contentColor = MaterialTheme.colorScheme.onSurface,
            onWallpaper = false,
            onClick = onLaunch,
            actions = rememberFolderChildActions(app, folder, modelIndex, count, state, vm),
            drag = cellDrag,
            fillHeight = true,
            labelLines = 1,
            labelAlpha = labelAlpha,
            modifier = Modifier
                .absoluteOffset { position.value }
                .size(geometry.cellWidth.toDp(), geometry.cellHeight.toDp())
                .then(if (stack && morph) Modifier.zIndex(-modelIndex.toFloat()) else Modifier)
                .graphicsLayer {
                    if (drag.isHoldingInFolder(folder.id, app.key)) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val p = progress.value
                    val a = anchorNow()
                    if (!morph || preview == null || a == null) {
                        alpha = fadeIn(p, !reduceMotion && a != null)
                        return@graphicsLayer
                    }
                    if (p >= 1f) return@graphicsLayer
                    val g = geo
                    val panel = FolderMotion.panel(p, a.center.x, a.center.y, a.width, g.left, g.top, g.width, g.height)
                    val offset = position.value
                    val item = FolderMotion.item(
                        progress = p,
                        panel = panel,
                        panelCentreX = g.centreX,
                        panelCentreY = g.centreY,
                        cellIconX = g.gridLeft + offset.x + g.cellWidth / 2f,
                        cellIconY = g.gridTop + offset.y + g.iconY,
                        iconSize = g.iconPx,
                        previewX = a.left + (preview.left + preview.size / 2f) * a.width,
                        previewY = a.top + (preview.top + preview.size / 2f) * a.width,
                        previewSize = preview.size * a.width,
                    )
                    transformOrigin = TransformOrigin(0.5f, (g.iconY / g.cellHeight).coerceIn(0f, 1f))
                    scaleX = item.scale
                    scaleY = item.scale
                    translationX = item.translationX
                    translationY = item.translationY
                },
        )
    }
}

/** The folder's name: text until tapped, then an inline field with the name selected. */
@Composable
private fun FolderName(
    name: String,
    editing: Boolean,
    nameState: androidx.compose.foundation.text.input.TextFieldState,
    focusRequester: FocusRequester,
    onStartEditing: () -> Unit,
    onDone: () -> Unit,
    onFocusLost: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleMedium.copy(fontFamily = tokens.fontFamily, fontWeight = FontWeight.Medium)
    val renameLabel = stringResource(R.string.folder_rename_action)
    Box(modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        if (!editing) {
            Text(
                text = name,
                style = style,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = renameLabel, onClick = onStartEditing)
                    .padding(vertical = 12.dp),
            )
        } else {
            if (nameState.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.folder_edit_name_hint),
                    style = style,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            var focused by remember { mutableStateOf(false) }
            val hint = stringResource(R.string.folder_name_hint)
            BasicTextField(
                state = nameState,
                inputTransformation = InputTransformation.maxLengthTrim(HomeFolder.MAX_NAME_LENGTH),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = style.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = KeyboardActionHandler { onDone() },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        if (focused && !state.isFocused) onFocusLost()
                        focused = state.isFocused
                    }
                    .semantics { contentDescription = hint },
            )
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int, color: Color, goToPage: (Int) -> Unit) {
    val description = stringResource(R.string.home_page_indicator, current + 1, count)
    val previous = stringResource(R.string.accessibility_previous_page)
    val next = stringResource(R.string.accessibility_next_page)
    Row(
        Modifier.semantics {
            contentDescription = description
            customActions = buildList {
                if (current > 0) add(CustomAccessibilityAction(previous) { goToPage(current - 1); true })
                if (current < count - 1) add(CustomAccessibilityAction(next) { goToPage(current + 1); true })
            }
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { page ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (page == current) color else color.copy(alpha = 0.3f)),
            )
        }
    }
}

/**
 * Non-drag picker dialog invoked from "Add to folder…" (both long-press menu and TalkBack custom
 * action), letting the user add [app] to an existing folder or combine it with another home/dock app.
 */
@Composable
fun AddToFolderDialog(
    app: AppEntry,
    folders: List<Pair<HomeFolder, List<AppEntry>>>,
    candidateApps: List<AppEntry>,
    onSelectFolder: (HomeFolder) -> Unit,
    onCreateWithApp: (AppEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val itemShape = RoundedCornerShape(12.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(tokens.settingsCardCorner.coerceAtLeast(16.dp)),
        containerColor = tokens.menuContainer,
        title = { Text(stringResource(R.string.folder_add_to_title, app.label)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (folders.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.folder_existing_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).semantics { heading() },
                    )
                    folders.forEach { (folder, folderApps) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(itemShape)
                                .clickable(role = Role.Button) { onSelectFolder(folder); onDismiss() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FolderIcon(remember(folderApps) { folderApps.toImmutableList() }, 32.dp, appearance = folder.appearance)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.folder_app_count, folderApps.size, folderApps.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (candidateApps.isNotEmpty()) {
                    if (folders.isNotEmpty()) Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.folder_create_with_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).semantics { heading() },
                    )
                    candidateApps.forEach { candidate ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(itemShape)
                                .clickable(role = Role.Button) { onCreateWithApp(candidate); onDismiss() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppIcon(candidate, 32.dp, showNotificationDot = false)
                            Text(
                                text = candidate.label,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
