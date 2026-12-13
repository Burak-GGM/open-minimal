package org.openminimal.launcher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.FolderColor
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.folderContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.frostedPanel
import kotlin.math.roundToInt

/**
 * Where a Vertical pop-up folder's card sits next to its row (Niagara's pop-up folders). All values are in the
 * overlay's own pixels, the same space as the [anchor] row.
 */
internal object FolderPopupPlacement {
    /** Card width: the row's width less its start inset, capped at [maxWidth] and kept inside the margins. */
    fun width(anchorWidth: Float, containerWidth: Int, inset: Float, maxWidth: Float, margin: Float): Int =
        minOf(anchorWidth - inset, maxWidth, containerWidth - 2 * margin).coerceAtLeast(0f).roundToInt()

    /**
     * Top-left of the card. Below the row when it fits, else above it, else on the roomier side, always clamped
     * inside the margins. Horizontally it lines up with where the row's names start ([alignment], mirrored in RTL).
     */
    fun topLeft(
        anchor: Rect,
        cardWidth: Int,
        cardHeight: Int,
        containerWidth: Int,
        containerHeight: Int,
        margin: Float,
        gap: Float,
        inset: Float,
        alignment: VerticalTextAlignment,
        rtl: Boolean,
    ): IntOffset {
        val fromLeft = when (alignment) {
            VerticalTextAlignment.START -> !rtl
            VerticalTextAlignment.END -> rtl
            VerticalTextAlignment.CENTER -> null
        }
        val x = when (fromLeft) {
            true -> anchor.left + inset
            false -> anchor.right - inset - cardWidth
            null -> anchor.center.x - cardWidth / 2f
        }.coerceIn(margin, maxOf(margin, containerWidth - margin - cardWidth))

        val below = anchor.bottom + gap
        val above = anchor.top - gap - cardHeight
        val maxTop = maxOf(margin, containerHeight - margin - cardHeight)
        val y = when {
            below + cardHeight <= containerHeight - margin -> below
            above >= margin -> above
            containerHeight - anchor.bottom >= anchor.top -> below.coerceIn(margin, maxTop)
            else -> above.coerceIn(margin, maxTop)
        }
        return IntOffset(x.roundToInt(), y.roundToInt())
    }
}

/**
 * A Vertical folder opened as a card floating over the list, next to its row, instead of expanding inline. The
 * card lives in the home's own window (not a platform popup) so an app held in it joins the favorites drag: it
 * reorders while over the card, and once dragged off the card fades and the app moves among the favorites or to
 * Remove. [group] null closes the card.
 */
@Composable
internal fun VerticalFolderPopup(
    group: VerticalFavorite.Group?,
    anchor: () -> Rect?,
    state: UiState,
    vm: LauncherViewModel,
    drag: VerticalFavoriteDrag,
    titleSp: Float,
    labelSp: Float,
    iconSize: Dp,
    padding: Dp,
    showIcon: Boolean,
    textAlignment: VerticalTextAlignment,
    swipeToMenu: Boolean,
    appDrag: @Composable (VerticalFavorite.Group, AppEntry) -> FolderAppDrag?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    // Keeps the last folder on screen while the card animates out.
    val last = remember { arrayOfNulls<VerticalFavorite.Group>(1) }
    if (group != null) last[0] = group
    val open by rememberUpdatedState(group != null)
    DisposableEffect(drag) { onDispose { drag.popupBounds = Rect.Zero } }
    SideEffect { if (group == null) drag.popupBounds = Rect.Zero }

    AnimatedVisibility(
        visible = group != null,
        modifier = modifier,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(140)),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)),
    ) {
        val shown = group ?: last[0] ?: return@AnimatedVisibility
        val tokens = LocalStyleTokens.current
        val density = LocalDensity.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val closeLabel = stringResource(R.string.folder_close)
        val left = animateFloatAsState(
            if (drag.leftPopup) 0f else 1f,
            if (reduceMotion) snap() else tween(140),
            label = "popup-left",
        )
        val scrim = Color.Black.copy(alpha = if (tokens.contrastBoost) 0.5f else 0.3f)
        Box(Modifier.fillMaxSize()) {
            // A tap outside the card closes it; TalkBack reaches the same through this labelled button.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = left.value }
                    .background(scrim)
                    .clickable(interactionSource = null, indication = null, onClickLabel = closeLabel, role = Role.Button, onClick = onDismiss),
            )
            val margin = with(density) { 12.dp.toPx() }
            val gap = with(density) { 4.dp.toPx() }
            val inset = with(density) { (if (showIcon) NiagaraMetrics.RowStart + 24.dp else NiagaraMetrics.RowStart).toPx() }
            val maxWidth = with(density) { 340.dp.toPx() }
            Layout(
                content = {
                    PopupCard(
                        shown, state, vm, titleSp, labelSp, iconSize, padding, showIcon, textAlignment, swipeToMenu, appDrag,
                        modifier = Modifier
                            .then(
                                if (reduceMotion) Modifier else Modifier.animateEnterExit(
                                    enter = scaleIn(tween(170), initialScale = 0.92f),
                                    exit = scaleOut(tween(120), targetScale = 0.96f),
                                ),
                            )
                            .graphicsLayer { alpha = left.value }
                            .onGloballyPositioned { if (open) drag.popupBounds = it.boundsInRoot() },
                    )
                },
            ) { measurables, constraints ->
                val row = anchor()
                val width = FolderPopupPlacement.width(
                    row?.width ?: constraints.maxWidth.toFloat(), constraints.maxWidth, if (row == null) 0f else inset, maxWidth, margin,
                )
                val card = measurables.single().measure(
                    Constraints(
                        minWidth = width,
                        maxWidth = width,
                        maxHeight = (constraints.maxHeight - 2 * margin).roundToInt().coerceAtLeast(0),
                    ),
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val position = if (row == null) {
                        IntOffset((constraints.maxWidth - card.width) / 2, (constraints.maxHeight - card.height) / 2)
                    } else {
                        FolderPopupPlacement.topLeft(
                            row, card.width, card.height, constraints.maxWidth, constraints.maxHeight, margin, gap, inset, textAlignment, rtl,
                        )
                    }
                    // Physical coordinates, as the anchor's are.
                    card.place(position)
                }
            }
        }
    }
}

@Composable
private fun PopupCard(
    group: VerticalFavorite.Group,
    state: UiState,
    vm: LauncherViewModel,
    titleSp: Float,
    labelSp: Float,
    iconSize: Dp,
    padding: Dp,
    showIcon: Boolean,
    textAlignment: VerticalTextAlignment,
    swipeToMenu: Boolean,
    appDrag: @Composable (VerticalFavorite.Group, AppEntry) -> FolderAppDrag?,
    modifier: Modifier,
) {
    val tokens = LocalStyleTokens.current
    val density = LocalDensity.current
    // Same panel as the Classic folder (FolderOverlay), so every style and Contrast Boost carry over.
    val corner = if (tokens.style == LauncherStyle.ANDROID) 28.dp else tokens.menuCorner.coerceAtLeast(16.dp)
    val shape = RoundedCornerShape(corner)
    val elevation = with(density) { (if (tokens.style == LauncherStyle.GLASS && !tokens.opaque) 0.dp else tokens.menuShadowElevation).toPx() }
    val autoColor = frostedContainerColor(tokens.menuContainer)
    val folderColor = group.folder.appearance.color
    val panelColor = if (folderColor == FolderColor.AUTO) autoColor else lerp(autoColor, folderContainerColor(tokens, folderColor), 0.3f)
    // The rows inside read the home label tokens; on the card they take the menu's content colour, without the
    // wallpaper shadow or backing pill.
    val cardTokens = remember(tokens) {
        tokens.copy(
            homeLabelColor = tokens.onContainer,
            onWallpaper = tokens.onContainer,
            labelShadow = false,
            labelBacking = null,
            labelBackingBorder = null,
        )
    }
    var renaming by remember(group.key) { mutableStateOf(false) }
    val renameLabel = stringResource(R.string.folder_rename_action)
    Box(
        modifier
            .graphicsLayer {
                shadowElevation = elevation
                this.shape = shape
                clip = true
            }
            .frostedPanel(shape, tokens.menuContainer)
            .drawBehind { drawRect(panelColor) }
            .let { m -> (tokens.menuBorder ?: tokens.settingsCardBorder)?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
            // Taps on the card's own space stay here rather than reaching the dim, which closes it.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { paneTitle = group.label },
    ) {
        CompositionLocalProvider(LocalStyleTokens provides cardTokens) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (renaming) {
                    InlineGroupName(group.label, renameLabel, titleSp, showIcon, textAlignment, Modifier) { name ->
                        renaming = false
                        vm.renameVerticalFolder(group.key, name)
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(start = NiagaraMetrics.RowStart, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            group.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = tokens.fontFamily,
                                fontWeight = if (tokens.contrastBoost) FontWeight.SemiBold else FontWeight.Medium,
                                color = tokens.onContainer,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        IconButton(onClick = { renaming = true }) {
                            Icon(LauncherIcons.EditPencil, contentDescription = renameLabel, tint = tokens.onContainer.copy(alpha = 0.85f))
                        }
                    }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    group.members.forEach { app ->
                        key(app.key) {
                            VerticalFolderAppRow(
                                app, group, state, vm, labelSp, iconSize, padding, showIcon,
                                held = appDrag(group, app),
                                swipeToMenu = swipeToMenu,
                                textAlignment = textAlignment,
                            )
                        }
                    }
                }
            }
        }
    }
}
