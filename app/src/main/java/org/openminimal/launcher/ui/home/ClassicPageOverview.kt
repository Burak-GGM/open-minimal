package org.openminimal.launcher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ClassicPageEdit
import org.openminimal.launcher.data.ClassicPages
import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.ui.components.FolderIcon
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.MiniAppIcon
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.widget.CellRect
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class OverviewWidget(val rect: CellRect, val label: String?, val placeholder: Boolean = false)

/** The edit-mode strip uses lightweight thumbnails so it never creates extra widget host views. */
@Composable
internal fun ClassicPageOverview(
    pages: ClassicPages,
    initialPage: Int,
    defaultPage: Int,
    columns: Int,
    rows: Int,
    items: List<Pair<HomeSlotItem, GridCell>>,
    widgets: List<OverviewWidget>,
    onSetHome: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    onEdit: suspend (ClassicPageEdit) -> ClassicPlacement.PageRemap?,
) {
    val tokens = LocalStyleTokens.current
    val strip = rememberLazyListState(initialFirstVisibleItemIndex = initialPage)
    val scope = rememberCoroutineScope()
    val currentEdit by rememberUpdatedState(onEdit)
    val haptics = LocalLauncherHaptics.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val edge = with(density) { 40.dp.toPx() }
    val controls = 56.dp
    val controlsPx = with(density) { controls.toPx() }
    val pageItems = remember(items) { items.groupBy { it.second.page } }
    val pageWidgets = remember(widgets) { widgets.groupBy { it.rect.page } }
    val earlier = stringResource(R.string.pages_overview_move_earlier)
    val later = stringResource(R.string.pages_overview_move_later)
    val remove = stringResource(R.string.pages_overview_remove)
    val setHome = stringResource(R.string.home_page_set_default)
    val isHome = stringResource(R.string.home_page_is_default)
    val openPage = stringResource(R.string.pages_overview_open)
    var busy by remember { mutableStateOf(false) }
    var dragged by remember(pages) { mutableStateOf<Int?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var grabX by remember { mutableFloatStateOf(0f) }
    var overStrip by remember { mutableStateOf(false) }

    fun edit(request: ClassicPageEdit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val result = currentEdit(request) ?: return@launch
                if (request is ClassicPageEdit.Move) haptics.perform(LauncherHaptic.PAGE_SNAP)
                val target = when (request) {
                    ClassicPageEdit.Add -> result.addedPage
                    is ClassicPageEdit.Move -> result.page(request.from)
                    is ClassicPageEdit.Remove -> result.follow(request.page)
                }
                if (target != null && (request == ClassicPageEdit.Add || strip.layoutInfo.visibleItemsInfo.none { it.index == target })) {
                    strip.requestScrollToItem(target)
                }
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.pages_overview_title),
                modifier = Modifier.weight(1f),
                color = tokens.onWallpaper,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                enabled = pages.canAdd && !busy,
                onClick = { edit(ClassicPageEdit.Add) },
                modifier = Modifier.height(controls),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = tokens.onWallpaper.copy(alpha = if (pages.canAdd) 1f else 0.45f))
                Text(stringResource(R.string.pages_overview_add), color = tokens.onWallpaper.copy(alpha = if (pages.canAdd) 1f else 0.45f))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            // The source may leave the viewport as the edge scrolls. Pointer movement only lays out the ghost.
            val widthPx = with(density) { maxWidth.toPx() }
            val source = dragged
            val target by remember(source, pages, widthPx, rtl) {
                derivedStateOf {
                    if (source == null || !overStrip) null else {
                        val x = (if (rtl) widthPx - dragX else dragX) + strip.layoutInfo.viewportStartOffset
                        strip.pageAt(x, nearest = true)?.takeIf { pages.canMove(source, it) }
                    }
                }
            }
            val edgeDirection by remember(source, widthPx, rtl, edge) {
                derivedStateOf {
                    when {
                        source == null || !overStrip -> 0
                        dragX < edge -> if (rtl) 1 else -1
                        dragX > widthPx - edge -> if (rtl) -1 else 1
                        else -> 0
                    }
                }
            }
            LaunchedEffect(strip, edgeDirection) {
                if (edgeDirection == 0) return@LaunchedEffect
                val step = with(density) { 8.dp.toPx() } * edgeDirection
                while (strip.scrollBy(step) != 0f) delay(16)
            }
            val cardWidth = (maxWidth * 0.72f).coerceAtMost(290.dp)
            val previewHeight = (maxHeight - controls).coerceAtLeast(0.dp)
            val cardWidthPx = with(density) { cardWidth.toPx() }
            val shape = RoundedCornerShape(tokens.containerCorner)
            LazyRow(
                state = strip,
                contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().pointerInput(pages, rtl, busy, controlsPx) {
                    if (busy || pages.count < 2) return@pointerInput
                    fun position(x: Float): Float = (if (rtl) size.width - x else x) + strip.layoutInfo.viewportStartOffset
                    detectDragGesturesAfterLongPress(
                        onDragStart = { point ->
                            val page = strip.pageAt(position(point.x), nearest = false)
                            if (point.y >= controlsPx && page != null) {
                                val item = strip.layoutInfo.visibleItemsInfo.first { it.index == page }
                                val leading = item.offset - strip.layoutInfo.viewportStartOffset
                                val left = if (rtl) size.width - leading - item.size else leading
                                dragged = page
                                grabX = point.x - left
                                dragX = point.x
                                overStrip = true
                                haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                            }
                        },
                        onDrag = { change, _ ->
                            if (dragged != null) {
                                dragX = change.position.x
                                overStrip = change.position.y in controlsPx..size.height.toFloat()
                            }
                        },
                        onDragCancel = { dragged = null },
                        onDragEnd = {
                            val from = dragged
                            val to = strip.pageAt(position(dragX), nearest = true)
                            dragged = null
                            if (overStrip && from != null && to != null && pages.canMove(from, to)) {
                                edit(ClassicPageEdit.Move(from, to))
                            }
                        },
                    )
                },
            ) {
                items(pages.count) { page ->
                    val home = page == defaultPage
                    val removable = pages.canRemove(page)
                    val description = stringResource(R.string.home_page_indicator, page + 1, pages.count)
                    Column(
                        Modifier.width(cardWidth).fillMaxHeight().graphicsLayer {
                            alpha = if (dragged == page) 0.35f else 1f
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(controls),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(enabled = !home && !busy, onClick = { onSetHome(page) }, modifier = Modifier.size(controls)) {
                                Icon(
                                    if (home) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = if (home) isHome else setHome,
                                    tint = if (home) tokens.onWallpaper else tokens.onWallpaper.copy(alpha = 0.8f),
                                )
                            }
                            Text(
                                description,
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.onWallpaper,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clearAndSetSemantics { },
                            )
                            if (removable) {
                                IconButton(enabled = !busy, onClick = { edit(ClassicPageEdit.Remove(page)) }, modifier = Modifier.size(controls)) {
                                    Icon(Icons.Filled.Close, contentDescription = remove, tint = tokens.onWallpaper)
                                }
                            }
                        }
                        PageThumbnail(
                            items = pageItems[page].orEmpty(),
                            widgets = pageWidgets[page].orEmpty(),
                            columns = columns,
                            rows = rows,
                            empty = pages.isEmpty(page),
                            modifier = Modifier.fillMaxWidth().height(previewHeight)
                                .clip(shape)
                                .then(if (page == target) Modifier.border(2.dp, tokens.colorScheme.primary, shape) else Modifier)
                                .clickable(enabled = !busy, role = Role.Button, onClickLabel = openPage) { onOpen(page) }
                                .semantics {
                                    contentDescription = description
                                    if (home) stateDescription = isHome
                                    customActions = if (busy) emptyList() else buildList {
                                        if (!home) add(CustomAccessibilityAction(setHome) { onSetHome(page); true })
                                        if (pages.canMove(page, page - 1)) {
                                            add(CustomAccessibilityAction(earlier) { edit(ClassicPageEdit.Move(page, page - 1)); true })
                                        }
                                        if (pages.canMove(page, page + 1)) {
                                            add(CustomAccessibilityAction(later) { edit(ClassicPageEdit.Move(page, page + 1)); true })
                                        }
                                        if (removable) add(CustomAccessibilityAction(remove) { edit(ClassicPageEdit.Remove(page)); true })
                                    }
                                },
                        )
                    }
                }
            }
            if (source != null) {
                PageThumbnail(
                    items = pageItems[source].orEmpty(),
                    widgets = pageWidgets[source].orEmpty(),
                    columns = columns,
                    rows = rows,
                    empty = pages.isEmpty(source),
                    modifier = Modifier.absoluteOffset {
                        val halfWidth = cardWidthPx / 2f
                        val left = (dragX - grabX).coerceIn(-halfWidth, widthPx - halfWidth)
                        IntOffset(left.roundToInt(), controlsPx.roundToInt())
                    }.width(cardWidth).height(previewHeight).clearAndSetSemantics { },
                )
            }
        }
    }
}

private fun LazyListState.pageAt(x: Float, nearest: Boolean): Int? {
    val items = layoutInfo.visibleItemsInfo
    val containing = items.firstOrNull { x >= it.offset && x < it.offset + it.size }
    return containing?.index ?: if (nearest) items.minByOrNull { abs(x - it.offset - it.size / 2f) }?.index else null
}

@Composable
private fun PageThumbnail(
    items: List<Pair<HomeSlotItem, GridCell>>,
    widgets: List<OverviewWidget>,
    columns: Int,
    rows: Int,
    empty: Boolean,
    modifier: Modifier,
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.containerCorner)
    BoxWithConstraints(
        modifier
            .clip(shape)
            .background(tokens.menuContainer)
            .border(1.dp, tokens.menuBorder ?: tokens.dividerColor, shape)
            .padding(8.dp),
    ) {
        val cellWidth = maxWidth / columns
        val cellHeight = maxHeight / rows
        val iconSize = minOf(cellWidth, cellHeight) * 0.68f
        val widgetShape = RoundedCornerShape(tokens.containerCorner / 2)
        widgets.forEach { widget ->
            val rect = widget.rect
            Box(
                Modifier.offset(cellWidth * rect.x, cellHeight * rect.y)
                    .size(cellWidth * rect.spanX, cellHeight * rect.spanY)
                    .padding(1.dp)
                    .clip(widgetShape)
                    .background(tokens.colorScheme.surfaceVariant)
                    .then(if (widget.placeholder) Modifier.border(1.dp, tokens.dividerColor, widgetShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (cellHeight * rect.spanY >= 20.dp) {
                    Text(
                        widget.label ?: stringResource(R.string.widget_default_label),
                        modifier = Modifier.padding(horizontal = 3.dp).clearAndSetSemantics { },
                        color = tokens.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        items.forEach { (item, cell) ->
            Box(
                Modifier.offset(cellWidth * cell.x, cellHeight * cell.y).size(cellWidth, cellHeight).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                when (item) {
                    is HomeSlotItem.App -> MiniAppIcon(item.app, iconSize)
                    is HomeSlotItem.Folder -> FolderIcon(item.apps, iconSize, appearance = item.folder.appearance)
                }
            }
        }
        if (empty) {
            Text(
                stringResource(R.string.pages_overview_empty),
                modifier = Modifier.align(Alignment.Center),
                color = tokens.onContainer,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
