package org.openminimal.launcher.ui.widgets

import org.openminimal.launcher.ui.components.AppListCacheWindow
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.drawToBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.widget.PickerEntry
import org.openminimal.launcher.widget.PickerGroup
import org.openminimal.launcher.widget.PickerTab
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGridSpec
import org.openminimal.launcher.widget.WidgetPickerModel
import org.openminimal.launcher.widget.WidgetPreview
import org.openminimal.launcher.widget.WidgetPreviewSizing
import org.openminimal.launcher.widget.WidgetRuntime
import kotlin.math.roundToInt

/**
 * The widget picker, modelled on the stock launcher's (Launcher3 `WidgetsFullSheet` and `WidgetCell`): a bottom
 * sheet with a search field, Personal, Work and (when shown) Private space tabs for profiles that have widgets, and
 * one collapsed row per app that shows its icon, name and widget count. Expanding a row shows each widget's real
 * preview at its default size in cells; tapping a preview adds it on the first free cells. Bind consent and
 * configuration then run through the system screens. With [dragToGrid] (the Classic grid), holding a preview
 * closes the sheet and drags the widget onto the home, where it lands on the cells it is dropped on.
 * [grid] must be the grid the canvas draws with. Colours come from the style tokens, so the sheet is translucent
 * in Glass like every other menu.
 */
/** Saves the expanded package list as a plain list of strings. */
private val ExpandedSaver: Saver<List<String>, Any> = listSaver(save = { it.toList() }, restore = { it.toList() })

/** Previews decode images and talk to the system; two at a time keeps a fast fling from starving the UI's own work. */
private val PreviewDispatcher = Dispatchers.Default.limitedParallelism(2)

private const val MAX_PREVIEW_HEIGHT_DP = 220f
private const val SHEET_HIDE_MILLIS = 150
private val GroupCorner = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPicker(
    controller: WidgetController,
    grid: WidgetGridSpec,
    showPrivateSpace: Boolean = false,
    dragToGrid: Boolean = false,
    verticalLayout: Boolean = false,
) {
    if (!controller.pickerVisible) return
    val tokens = LocalStyleTokens.current
    val runtime = remember { controller.runtimeForPicker() }
    val classicState by controller.state.collectAsStateWithLifecycle()
    val verticalState by runtime.coordinator.verticalState.collectAsStateWithLifecycle()
    val placedInternalIds = remember(classicState.items, verticalState.items, verticalLayout) {
        val items = if (verticalLayout) verticalState.items else classicState.items
        items.mapNotNullTo(HashSet()) { it.internal?.id }
    }
    val locale = LocalConfiguration.current.locales[0]
    val ownPackage = androidx.compose.ui.platform.LocalContext.current.packageName
    val loaded by produceState<List<PickerGroup>?>(null, locale, verticalLayout) {
        // Listing providers loads labels from every installed app, so it stays off the main thread.
        value = withContext(Dispatchers.Default) { WidgetPickerModel.group(runtime.catalog.load(verticalLayout), locale) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    // In List mode, auto-expand OpenMinimal's native widgets group so users discover Agenda, Media, AI & Screen Time immediately.
    var expanded by rememberSaveable(verticalLayout, stateSaver = ExpandedSaver) {
        mutableStateOf(if (verticalLayout) listOf(ownPackage) else listOf())
    }
    var tabName by rememberSaveable { mutableStateOf(PickerTab.PERSONAL.name) }

    val all = loaded
    val tabs = remember(all, showPrivateSpace) {
        WidgetPickerModel.tabs(all.orEmpty().flatMap { it.entries }, showPrivateSpace)
    }
    // A tab that vanished (Private space switched off, profile removed) falls back to Personal.
    val tab = PickerTab.entries.firstOrNull { it.name == tabName }?.takeIf { it in tabs } ?: PickerTab.PERSONAL
    val onlyPackage = controller.pickerPackage
    val visible = remember(all, query, tab, locale, onlyPackage) {
        all?.let { everything ->
            val groups = if (onlyPackage == null) everything else everything.filter { it.packageName == onlyPackage }
            WidgetPickerModel.filter(WidgetPickerModel.inTab(groups, tab), query, locale)
        }
    }
    // While a preview is dragged onto the home the sheet stays composed, because its window owns the gesture,
    // but it is invisible and lets the home show through.
    val dragging = controller.pickerDragging
    val reduceMotion = LocalReduceMotion.current
    val shown = animateFloatAsState(if (dragging) 0f else 1f, tween(if (reduceMotion) 0 else SHEET_HIDE_MILLIS), label = "pickerShown")
    val keyboard = LocalSoftwareKeyboardController.current
    val drag = if (!dragToGrid) null else remember(controller, keyboard) {
        PickerDrag(controller) { keyboard?.hide() }
    }

    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = controller::hidePicker,
        modifier = Modifier.graphicsLayer {
            alpha = shown.value
            translationY = (1f - shown.value) * size.height / 4f
        },
        sheetGesturesEnabled = !dragging,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
        scrimColor = if (dragging) Color.Transparent else BottomSheetDefaults.ScrimColor,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        org.openminimal.launcher.ui.theme.FrostedSheetContent {
            Text(
                stringResource(R.string.widget_picker_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
            )
            SearchField(query, onChange = { query = it })
            if (tabs.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    tabs.forEachIndexed { index, candidate ->
                        SegmentedButton(
                            selected = tab == candidate,
                            onClick = { tabName = candidate.name },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                        ) {
                            Text(
                                stringResource(
                                    when (candidate) {
                                        PickerTab.PERSONAL -> R.string.widget_picker_tab_personal
                                        PickerTab.WORK -> R.string.widget_picker_tab_work
                                        PickerTab.PRIVATE -> R.string.private_space_tab
                                    },
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            val groups = visible
            when {
                groups == null -> Message(stringResource(R.string.widget_picker_loading))
                all.isNullOrEmpty() -> Message(stringResource(R.string.widget_picker_empty))
                groups.isEmpty() -> Message(stringResource(R.string.widget_picker_no_matches))
                else -> BoxWithConstraints(Modifier.imePadding().navigationBarsPadding()) {
                    // Every preview shares the list's width, measured once here instead of per item.
                    val previewMaxWidth = (maxWidth.value - 2 * (LIST_PADDING_DP + CARD_PADDING_DP)).coerceAtLeast(1f)
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = LIST_PADDING_DP.dp, vertical = 8.dp),
                        // Previews (and their views) are built in idle time ahead of a fling, not in the frame.
                        cacheWindow = AppListCacheWindow,
                    ) {
                        groups.forEachIndexed { index, group ->
                            // Searching opens what matched; otherwise the user's own expand/collapse stands.
                            val open = query.isNotBlank() || group.packageName in expanded || group.packageName == onlyPackage
                            pickerGroup(
                                group = group,
                                first = index == 0,
                                open = open,
                                canToggle = query.isBlank(),
                                onToggle = {
                                    expanded = if (group.packageName in expanded) expanded - group.packageName else expanded + group.packageName
                                },
                                grid = grid,
                                previewMaxWidth = previewMaxWidth,
                                runtime = runtime,
                                placedInternalIds = placedInternalIds,
                                verticalLayout = verticalLayout,
                                onAdd = controller::add,
                                drag = drag,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val LIST_PADDING_DP = 16f
private const val CARD_PADDING_DP = 16f

/**
 * One app as lazy items: its header row and, when open, one item per widget, so a long list only composes
 * (and only inflates previews for) what is on screen. Together they draw as one rounded card.
 */
private fun LazyListScope.pickerGroup(
    group: PickerGroup,
    first: Boolean,
    open: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
    grid: WidgetGridSpec,
    previewMaxWidth: Float,
    runtime: WidgetRuntime,
    placedInternalIds: Set<Int>,
    verticalLayout: Boolean,
    onAdd: (PickerEntry) -> Unit,
    drag: PickerDrag?,
) {
    item(key = "app:${group.packageName}", contentType = "header") {
        val shape = if (open) {
            RoundedCornerShape(topStart = GroupCorner, topEnd = GroupCorner)
        } else {
            RoundedCornerShape(GroupCorner)
        }
        GroupHeader(group, open, canToggle, onToggle, runtime, shape, Modifier.padding(top = if (first) 0.dp else 8.dp))
    }
    if (!open) return
    itemsIndexed(
        group.entries,
        key = { _, entry -> "widget:${group.packageName}:${entry.provider}" },
        contentType = { _, entry -> if (entry.internal != null) "internal" else "preview" },
    ) { index, entry ->
        val last = index == group.entries.lastIndex
        val shape = if (last) RoundedCornerShape(bottomStart = GroupCorner, bottomEnd = GroupCorner) else RectangleShape
        val alreadyPlaced = entry.internal?.id in placedInternalIds
        PreviewItem(
            entry = entry,
            grid = grid,
            previewMaxWidth = previewMaxWidth,
            runtime = runtime,
            shape = shape,
            last = last,
            verticalLayout = verticalLayout,
            alreadyPlaced = alreadyPlaced,
            onAdd = { onAdd(entry) },
            drag = drag,
        )
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val tokens = LocalStyleTokens.current
    TextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.widget_picker_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.widget_picker_clear_search))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(),
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = tokens.onContainer.copy(alpha = 0.10f),
            unfocusedContainerColor = tokens.onContainer.copy(alpha = 0.08f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = tokens.onContainer,
            unfocusedTextColor = tokens.onContainer,
            focusedPlaceholderColor = tokens.onContainer.copy(alpha = 0.6f),
            unfocusedPlaceholderColor = tokens.onContainer.copy(alpha = 0.6f),
            focusedLeadingIconColor = tokens.onContainer.copy(alpha = 0.7f),
            unfocusedLeadingIconColor = tokens.onContainer.copy(alpha = 0.7f),
            focusedTrailingIconColor = tokens.onContainer.copy(alpha = 0.7f),
            unfocusedTrailingIconColor = tokens.onContainer.copy(alpha = 0.7f),
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.padding(horizontal = 24.dp, vertical = 24.dp), style = MaterialTheme.typography.bodyMedium)
}

/** The app's row: collapsed it is the whole card; open it is the card's top. */
@Composable
private fun GroupHeader(
    group: PickerGroup,
    open: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
    runtime: WidgetRuntime,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val icon by produceState<ImageBitmap?>(null, group.packageName) {
        value = withContext(PreviewDispatcher) {
            runtime.catalog.appIcon(group.entries.first().provider)?.let { drawable ->
                val (w, h) = WidgetPreviewSizing.rasterSize(drawable.intrinsicWidth, drawable.intrinsicHeight, 192, 192, 192)
                drawable.toBitmap(w, h).asImageBitmap()
            }
        }
    }
    val count = pluralStringResource(R.plurals.widget_picker_count, group.entries.size, group.entries.size)
    val toggleLabel = stringResource(if (open) R.string.widget_picker_collapse else R.string.widget_picker_expand)
    val expandedState = stringResource(if (open) R.string.vertical_group_expanded else R.string.vertical_group_collapsed)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.onContainer.copy(alpha = 0.07f), shape)
            .heightIn(min = 72.dp)
            .let { if (canToggle) it.clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggle) else it }
            .semantics(mergeDescendants = true) {
                heading()
                if (canToggle) stateDescription = expandedState
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(group.appLabel, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(count, style = MaterialTheme.typography.bodySmall, color = tokens.onContainer.copy(alpha = 0.7f))
        }
        if (canToggle) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.rotate(if (open) 180f else 0f),
            )
        }
    }
}

/**
 * A widget's preview with its name, size in cells and description underneath. Tapping adds it; holding it
 * (with [drag]) lifts it onto the home. The preview box has its final size before anything loads, so items never
 * jump while a list is flung.
 */
@Composable
private fun PreviewItem(
    entry: PickerEntry,
    grid: WidgetGridSpec,
    previewMaxWidth: Float,
    runtime: WidgetRuntime,
    shape: Shape,
    last: Boolean,
    verticalLayout: Boolean,
    alreadyPlaced: Boolean,
    onAdd: () -> Unit,
    drag: PickerDrag?,
) {
    val tokens = LocalStyleTokens.current
    val density = LocalDensity.current
    val span = WidgetPickerModel.spanOf(entry, grid, Build.VERSION.SDK_INT)
    val full = WidgetPreviewSizing.layoutSize(span, grid)
    val scale = WidgetPreviewSizing.fitScale(full.width, full.height, previewMaxWidth, MAX_PREVIEW_HEIGHT_DP)
    val boxWidthPx = with(density) { (full.width * scale).dp.roundToPx() }.coerceAtLeast(1)
    val boxHeightPx = with(density) { (full.height * scale).dp.roundToPx() }.coerceAtLeast(1)
    val verticalRows = if (verticalLayout) {
        VerticalWidgets.clampHomeSpan(span.spanY, if (entry.internal == null) entry.sizing else null, entry.internal)
    } else 0
    val sizeText = if (verticalLayout) {
        pluralStringResource(R.plurals.widget_picker_vertical_rows, verticalRows, verticalRows)
    } else {
        stringResource(R.string.widget_size_cells, span.spanX, span.spanY)
    }
    val spoken = if (alreadyPlaced) {
        "${entry.label}, ${stringResource(R.string.widget_picker_added)}"
    } else if (verticalLayout) {
        "${entry.label}, $sizeText"
    } else {
        stringResource(R.string.widget_picker_item_description, entry.label, span.spanX, span.spanY)
    }
    val catalog = runtime.catalog
    var remoteFailed by remember(entry.provider) { mutableStateOf(false) }
    val preview by produceState(
        remember(entry.provider, boxWidthPx, boxHeightPx) { catalog.cachedPreview(entry.provider, boxWidthPx, boxHeightPx) },
        entry.provider, boxWidthPx, boxHeightPx, remoteFailed,
    ) {
        val cached = value
        if (cached == null || remoteFailed && cached is WidgetPreview.Remote) {
            value = withContext(PreviewDispatcher) {
                if (remoteFailed) catalog.staticPreview(entry.provider, boxWidthPx, boxHeightPx)
                else catalog.preview(entry.provider, boxWidthPx, boxHeightPx)
            }
        }
    }
    // Read only when a drag starts, so plain holders: nothing here should recompose the item.
    val held = remember { PreviewHandles() }
    val current = preview
    // The ghost the drag starts with: the rendered preview, or null for a card with the widget's name.
    val snapshot: () -> Bitmap? = {
        when (current) {
            is WidgetPreview.Remote -> held.hostView?.takeIf { it.isLaidOut && it.width > 0 && it.height > 0 }
                ?.let { runCatching { it.drawToBitmap() }.getOrNull() }
            is WidgetPreview.Image -> current.bitmap
            else -> null
        }
    }
    val dragModifier = if (drag == null || alreadyPlaced) Modifier else Modifier.dragOutOfPicker(drag) { finger ->
        val box = held.box?.takeIf { it.isAttached } ?: return@dragOutOfPicker false
        val centre = box.localToScreen(Offset(box.size.width / 2f, box.size.height / 2f))
        // At a Glance draws its own preview at the list's width rather than at the widget's scaled size.
        val shown = if (entry.internal != null) box.size.width / (full.width * density.density) else scale
        drag.start(entry, finger, centre, shown, snapshot())
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.onContainer.copy(alpha = 0.07f), shape)
            .padding(start = CARD_PADDING_DP.dp, end = CARD_PADDING_DP.dp, bottom = if (last) 12.dp else 0.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(dragModifier)
            .clickable(enabled = !alreadyPlaced, onClickLabel = stringResource(R.string.widget_picker_add_label), role = Role.Button, onClick = onAdd)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val internalKind = entry.internal
        if (internalKind != null) {
            org.openminimal.launcher.ui.home.InternalWidgetPreview(
                kind = internalKind,
                modifier = Modifier.clearAndSetSemantics {}.onPlaced { held.box = it },
            )
        } else {
            Box(
                Modifier
                    .size(with(density) { boxWidthPx.toDp() }, with(density) { boxHeightPx.toDp() })
                    .onPlaced { held.box = it },
                contentAlignment = Alignment.Center,
            ) {
                when (current) {
                    is WidgetPreview.Remote -> AndroidView(
                        factory = { WidgetPreviewHostView(it).also { view -> held.hostView = view } },
                        onReset = { it.clear() },
                        onRelease = { if (held.hostView === it) held.hostView = null },
                        update = { view ->
                            held.hostView = view
                            view.onFailed = { remoteFailed = true }
                            view.show(current)
                        },
                        // Laid out at the widget's real size, then scaled as a whole, as Launcher3 scales WidgetCell's preview.
                        modifier = Modifier
                            .requiredSize(full.width.dp, full.height.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                    is WidgetPreview.Image -> {
                        val image = remember(current) { current.bitmap.asImageBitmap() }
                        Image(image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                    is WidgetPreview.Icon -> {
                        val image = remember(current) { current.bitmap.asImageBitmap() }
                        Box(
                            Modifier.fillMaxSize().background(tokens.onContainer.copy(alpha = 0.06f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(image, contentDescription = null, modifier = Modifier.size(48.dp))
                        }
                    }
                    // Loading, or nothing to show: the widget's outline holds its place.
                    else -> Box(Modifier.fillMaxSize().background(tokens.onContainer.copy(alpha = 0.06f), RoundedCornerShape(16.dp)))
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                entry.label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics {},
            )
            if (alreadyPlaced) {
                Text(
                    stringResource(R.string.widget_picker_added),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.iconBadgeContent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(tokens.iconBadgeContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clearAndSetSemantics {},
                )
            }
        }
        Text(
            sizeText,
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodySmall,
            color = tokens.onContainer.copy(alpha = 0.7f),
        )
        entry.description?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onContainer.copy(alpha = 0.7f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Views and positions a preview item needs only at the moment a drag starts. */
private class PreviewHandles {
    var hostView: WidgetPreviewHostView? = null
    var box: LayoutCoordinates? = null
}

/**
 * Hands a held preview to the home's widget drag. The picker is its own window, so positions go through the
 * screen into the activity's window, which the drag works in (as the app popup does for shortcuts).
 */
private class PickerDrag(private val controller: WidgetController, private val onStarted: () -> Unit) {
    fun start(entry: PickerEntry, fingerScreen: Offset, previewCentreScreen: Offset, previewScale: Float, snapshot: Bitmap?): Boolean {
        val started = controller.startPickerDrag(
            entry,
            controller.screenToWindow(fingerScreen),
            controller.screenToWindow(previewCentreScreen),
            previewScale,
            snapshot,
        )
        if (started) onStarted()
        return started
    }

    fun move(fingerScreen: Offset) = controller.movePickerDrag(controller.screenToWindow(fingerScreen))

    fun end(dropped: Boolean) = if (dropped) controller.dropPickerDrag() else controller.cancelPickerDrag()
}

/**
 * Holding a preview still for the long-press timeout lifts it out of the picker, as Launcher3's
 * `WidgetsFullSheet` hands a `WidgetCell` to `PendingItemDragHelper`. A lift or a move before then is a tap or a
 * scroll. Once lifted the gesture is claimed in the initial pass, so neither the list nor the tap sees it again.
 */
@Composable
private fun Modifier.dragOutOfPicker(drag: PickerDrag, onLift: (fingerScreen: Offset) -> Boolean): Modifier {
    val haptics = LocalLauncherHaptics.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val lift by rememberUpdatedState(onLift)
    return onPlaced { coordinates = it }.pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var last = down.position
            val endedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed) break
                    last = change.position
                    if ((last - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (endedBeforeHold == true) return@awaitEachGesture
            fun screen(position: Offset): Offset? = coordinates?.takeIf { it.isAttached }?.localToScreen(position)
            val start = screen(last) ?: return@awaitEachGesture
            if (!lift(start)) return@awaitEachGesture
            haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
            var dropped = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        dropped = !change.isConsumed
                        change.consume()
                        break
                    }
                    change.consume()
                    screen(change.position)?.let(drag::move)
                }
            } finally {
                drag.end(dropped)
            }
        }
    }
}
