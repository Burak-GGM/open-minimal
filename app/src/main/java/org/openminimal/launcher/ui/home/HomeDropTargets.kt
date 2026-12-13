package org.openminimal.launcher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.widgets.WidgetController

/**
 * The Remove and Uninstall targets across the top of the screen while an icon is held on the home, as on
 * Pixel Launcher. Remove takes a home, dock or folder item off the home (with Undo); Uninstall asks the system to
 * uninstall an app that is not part of the system image, and the icon flies back while the dialog decides.
 * The finger, not the icon, picks the target, and the whole strip above the pills counts.
 */
@Composable
fun HomeDropTargets(drag: HomeDragState, widgets: WidgetController, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val heldApp = drag.app
    // An app dragged out of a folder can be removed too: it leaves the folder (Launcher3 does the same).
    val showIconRemove = drag.origin == DragOrigin.HOME || drag.origin == DragOrigin.DOCK || drag.origin == DragOrigin.FOLDER
    val widgetDragging = widgets.activelyDragging
    val showRemove = widgetDragging || showIconRemove
    val showUninstall = !widgetDragging && heldApp != null && !heldApp.isSystem
    val visible = widgetDragging || drag.activeOnHome && (showRemove || showUninstall)
    val density = LocalDensity.current
    val slack = with(density) { 24.dp.toPx() }
    var removeBounds by remember { mutableStateOf(Rect.Zero) }
    var widgetRemoveBounds by remember { mutableStateOf(Rect.Zero) }
    var uninstallBounds by remember { mutableStateOf(Rect.Zero) }
    val hover by remember(showIconRemove, showUninstall, slack) {
        derivedStateOf {
            if (!drag.activeOnHome) return@derivedStateOf null
            DropTargetGeometry.targetAt(
                finger = drag.pointer,
                remove = removeBounds.takeIf { showIconRemove && !it.isEmpty },
                uninstall = uninstallBounds.takeIf { showUninstall && !it.isEmpty },
                slack = slack,
            )
        }
    }
    val widgetHover by remember(widgets, slack) {
        derivedStateOf {
            widgets.activelyDragging && DropTargetGeometry.targetAt(
                finger = widgets.dragPointer,
                remove = widgetRemoveBounds.takeUnless { it.isEmpty },
                uninstall = null,
                slack = slack,
            ) != null
        }
    }
    DisposableEffect(widgets, slack) {
        widgets.overRemoveTarget = { widgetHover }
        onDispose { widgets.overRemoveTarget = { false } }
    }
    val haptics = LocalLauncherHaptics.current
    LaunchedEffect(drag, showIconRemove, showUninstall, slack) {
        snapshotFlow { hover }.collect { now ->
            val before = drag.actionHover?.target
            drag.actionHover = now
            if (now != null && now.target != before) haptics.perform(LauncherHaptic.DRAG_STEP)
        }
    }
    LaunchedEffect(widgets, slack) {
        snapshotFlow { widgetHover }.collect { over ->
            if (over) haptics.perform(LauncherHaptic.DRAG_STEP)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(SETTLE_MILLIS)) + slideInVertically(tween(SETTLE_MILLIS)) { -it / 2 },
        exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(SETTLE_MILLIS)) + slideOutVertically(tween(SETTLE_MILLIS)) { -it / 2 },
        modifier = modifier.zIndex(if (widgetDragging) 11f else 0f),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 8.dp)
                // A minimum, not a fixed height: pill labels clip at large font scales otherwise (UX-SPEC 7.2).
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRemove) {
                DropTargetPill(
                    label = stringResource(R.string.action_remove),
                    icon = Icons.Filled.Close,
                    hovered = widgetHover || hover?.target == DragAction.REMOVE,
                    modifier = Modifier.onGloballyPositioned {
                        removeBounds = it.boundsInRoot()
                        widgetRemoveBounds = it.boundsInWindow()
                    },
                )
            }
            if (showUninstall) {
                DropTargetPill(
                    label = stringResource(R.string.action_uninstall),
                    icon = Icons.Outlined.Delete,
                    hovered = hover?.target == DragAction.UNINSTALL,
                    modifier = Modifier.onGloballyPositioned { uninstallBounds = it.boundsInRoot() },
                )
            }
        }
    }
}

@Composable
internal fun DropTargetPill(label: String, icon: ImageVector, hovered: Boolean, modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(50)
    val colour = tokens.onWallpaper
    Row(
        modifier
            .background(colour.copy(alpha = if (hovered) 0.28f else 0.08f), shape)
            .border(1.dp, colour.copy(alpha = if (hovered) 0.9f else 0.55f), shape)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
        Box {
            Text(
                text = label,
                maxLines = 1,
                style = wallpaperTextStyle(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), colour),
            )
        }
    }
}

/** Pure hit-testing for the drop-target bar, in root pixels. */
object DropTargetGeometry {
    /**
     * The target the [finger] is over: anything from the top of the screen down to the bottom of the pills (not
     * below, so an icon picked up from the top row does not start over a target), split halfway between the two
     * pills when both show, and reaching [slack] past the outer pill edges.
     */
    fun targetAt(finger: Offset, remove: Rect?, uninstall: Rect?, slack: Float): DropHover<DragAction>? {
        // Called on every move of a held icon, so it allocates nothing but the result.
        val first: Rect
        val firstAction: DragAction
        val second: Rect?
        when {
            remove == null && uninstall == null -> return null
            remove == null -> { first = uninstall!!; firstAction = DragAction.UNINSTALL; second = null }
            uninstall == null -> { first = remove; firstAction = DragAction.REMOVE; second = null }
            else -> {
                val removeFirst = remove.center.x <= uninstall.center.x
                first = if (removeFirst) remove else uninstall
                firstAction = if (removeFirst) DragAction.REMOVE else DragAction.UNINSTALL
                second = if (removeFirst) uninstall else remove
            }
        }
        val bottom = if (second == null) first.bottom else maxOf(first.bottom, second.bottom)
        val right = second?.right ?: first.right
        if (finger.y > bottom || finger.x < first.left - slack || finger.x > right + slack) return null
        if (second == null || finger.x < (first.right + second.left) / 2f) return DropHover(firstAction, first.center)
        val secondAction = if (firstAction == DragAction.REMOVE) DragAction.UNINSTALL else DragAction.REMOVE
        return DropHover(secondAction, second.center)
    }
}
