package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.BottomBarOrder
import org.openminimal.launcher.data.Density
import org.openminimal.launcher.data.DockPosition
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.LabelColor
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.data.OrientationPolicy
import org.openminimal.launcher.data.ScrubberSide
import org.openminimal.launcher.data.SearchBarCorner
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.SurfaceStyle
import org.openminimal.launcher.data.VerticalFolderStyle
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp

private typealias SettingsUpdater = ((LauncherSettings) -> LauncherSettings) -> Unit

@Composable
internal fun ShowDockOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.appearance_show_dock),
        summary = stringResource(
            if (settings.layoutMode == LayoutMode.GRID) R.string.appearance_show_dock_summary_grid
            else R.string.appearance_show_dock_summary_vertical,
        ),
        checked = settings.appearance.showDock,
        onCheckedChange = { show -> onUpdate { it.copy(appearance = it.appearance.copy(showDock = show)) } },
    )
}

@Composable
internal fun DockPositionOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.showDock,
) {
    ChoiceChips(
        title = stringResource(R.string.dock_position),
        options = listOf(
            DockPosition.BOTTOM to stringResource(R.string.dock_position_bottom),
            DockPosition.TOP to stringResource(R.string.dock_position_top),
        ),
        selected = settings.appearance.dockPosition,
        onSelect = { pos -> onUpdate { it.copy(appearance = it.appearance.copy(dockPosition = pos)) } },
        enabled = enabled,
    )
}

@Composable
internal fun BarOrderOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.barsShareEdge,
) {
    ChoiceChips(
        title = stringResource(R.string.bar_order),
        summary = stringResource(R.string.bar_order_summary),
        options = listOf(
            BottomBarOrder.DOCK_ABOVE_SEARCH to stringResource(R.string.bar_order_dock_above_search),
            BottomBarOrder.SEARCH_ABOVE_DOCK to stringResource(R.string.bar_order_search_above_dock),
        ),
        selected = settings.appearance.bottomBarOrder,
        onSelect = { order -> onUpdate { it.copy(appearance = it.appearance.copy(bottomBarOrder = order)) } },
        enabled = enabled,
    )
}

@Composable
internal fun DockMaxIconsOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    SliderRow(
        title = stringResource(R.string.dock_max_icons),
        valueLabel = value.roundToInt().toString(),
        value = value,
        range = AppearanceSettings.MIN_DOCK_MAX_ICONS.toFloat()..AppearanceSettings.MAX_DOCK_MAX_ICONS.toFloat(),
        steps = AppearanceSettings.MAX_DOCK_MAX_ICONS - AppearanceSettings.MIN_DOCK_MAX_ICONS - 1,
        enabled = enabled,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun DockIconSizeOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    SliderRow(
        title = stringResource(R.string.icon_size_dock),
        valueLabel = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        range = LauncherSettings.MIN_ICON_SCALE..LauncherSettings.MAX_ICON_SCALE,
        steps = 14,
        enabled = enabled,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun DockLabelsOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.showDock,
) {
    SwitchRow(
        title = stringResource(R.string.appearance_show_dock_labels),
        summary = stringResource(R.string.appearance_show_dock_labels_summary),
        checked = settings.appearance.showDockLabels,
        onCheckedChange = { show -> onUpdate { it.copy(appearance = it.appearance.copy(showDockLabels = show)) } },
        enabled = enabled,
    )
}

@Composable
internal fun DockSurfaceOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.showDock,
    onBeforeUpdate: () -> Unit = {},
) {
    ChoiceChips(
        title = stringResource(R.string.appearance_dock_surface),
        options = surfaceStyleOptions(),
        selected = settings.appearance.dockSurface,
        onSelect = { surface ->
            onBeforeUpdate()
            onUpdate {
                it.copy(
                    appearance = it.appearance.copy(
                        dockSurface = surface,
                        dockBackgroundOpacity = null,
                    ),
                )
            }
        },
        enabled = enabled,
    )
}

@Composable
internal fun DockOpacityOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    SliderRow(
        title = stringResource(R.string.dock_background_opacity),
        valueLabel = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        range = 0f..1f,
        steps = 19,
        enabled = enabled,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun DockCornerOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    SliderRow(
        title = stringResource(R.string.dock_corner_radius),
        valueLabel = stringResource(R.string.value_dp, value.roundToInt()),
        value = value,
        range = AppearanceSettings.MIN_DOCK_CORNER_DP.toFloat()..AppearanceSettings.MAX_DOCK_CORNER_DP.toFloat(),
        steps = 15,
        enabled = enabled,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun SearchShowOptionRow(
    settings: LauncherSettings,
    restorePosition: SearchBarPosition,
    onUpdate: SettingsUpdater,
) {
    val visible = settings.appearance.showSearchBar
    val targetWhenShown = if (restorePosition == SearchBarPosition.HIDDEN) SearchBarPosition.BOTTOM else restorePosition
    SwitchRow(
        title = stringResource(R.string.appearance_show_search_bar),
        summary = stringResource(R.string.appearance_show_search_bar_summary),
        checked = visible,
        onCheckedChange = { show ->
            val next = if (show) targetWhenShown else SearchBarPosition.HIDDEN
            onUpdate { it.copy(appearance = it.appearance.copy(searchBarPosition = next)) }
        },
    )
}

@Composable
internal fun SearchPositionOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    includeHidden: Boolean = true,
    enabled: Boolean = true,
) {
    val options = buildList {
        add(SearchBarPosition.BOTTOM to stringResource(R.string.search_position_bottom))
        add(SearchBarPosition.TOP to stringResource(R.string.search_position_top))
        if (includeHidden) add(SearchBarPosition.HIDDEN to stringResource(R.string.search_position_hidden))
    }
    ChoiceChips(
        title = stringResource(R.string.search_bar_position),
        summary = if (includeHidden) stringResource(R.string.appearance_show_search_bar_summary) else null,
        options = options,
        selected = settings.appearance.searchBarPosition,
        onSelect = { pos -> onUpdate { it.copy(appearance = it.appearance.copy(searchBarPosition = pos)) } },
        enabled = enabled,
    )
}

@Composable
internal fun SearchCornerOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.showSearchBar,
) {
    ChoiceChips(
        title = stringResource(R.string.search_bar_corner),
        options = listOf(
            SearchBarCorner.STYLE to stringResource(R.string.search_corner_style),
            SearchBarCorner.PILL to stringResource(R.string.search_corner_pill),
            SearchBarCorner.ROUNDED to stringResource(R.string.search_corner_rounded),
            SearchBarCorner.SQUARE to stringResource(R.string.search_corner_square),
        ),
        selected = settings.appearance.searchBarCorner,
        onSelect = { corner -> onUpdate { it.copy(appearance = it.appearance.copy(searchBarCorner = corner)) } },
        enabled = enabled,
    )
}

@Composable
internal fun SearchSurfaceOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = settings.appearance.showSearchBar,
) {
    ChoiceChips(
        title = stringResource(R.string.appearance_search_surface),
        options = surfaceStyleOptions(),
        selected = settings.appearance.searchSurface,
        onSelect = { surface -> onUpdate { it.copy(appearance = it.appearance.copy(searchSurface = surface)) } },
        enabled = enabled,
    )
}

@Composable
internal fun GridColumnsOptionRow(
    settings: LauncherSettings,
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
) {
    SliderRow(
        title = stringResource(R.string.grid_columns),
        valueLabel = value.roundToInt().toString(),
        value = value,
        range = GridLayoutState.MIN_COLUMNS.toFloat()..GridLayoutState.MAX_COLUMNS.toFloat(),
        steps = GridLayoutState.MAX_COLUMNS - GridLayoutState.MIN_COLUMNS - 1,
        onChange = onChange,
        onCommit = onCommit,
    )
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val safeDrawing = WindowInsets.safeDrawing
    val safeWidth = windowWidth - safeDrawing.getLeft(density, direction) - safeDrawing.getRight(density, direction)
    val selected = value.roundToInt()
    val effective = LauncherDeviceProfile.workspaceColumns(
        with(density) { safeWidth.toDp().value },
        rememberSmallestWidthDp(),
        settings.copy(grid = settings.grid.copy(columns = selected)),
    )
    if (windowWidth > 0 && effective < selected) {
        NoteText(pluralStringResource(R.plurals.grid_columns_capped, effective, effective))
    }
}

@Composable
internal fun GridRowsOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
) {
    SliderRow(
        title = stringResource(R.string.grid_rows),
        valueLabel = value.roundToInt().toString(),
        value = value,
        range = GridLayoutState.MIN_ROWS.toFloat()..GridLayoutState.MAX_ROWS.toFloat(),
        steps = GridLayoutState.MAX_ROWS - GridLayoutState.MIN_ROWS - 1,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun HomeIconSizeOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    SliderRow(
        title = stringResource(R.string.icon_size_home),
        valueLabel = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        range = LauncherSettings.MIN_ICON_SCALE..LauncherSettings.MAX_ICON_SCALE,
        steps = 14,
        enabled = enabled,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun GridTextOnlyOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.home_text_only),
        summary = stringResource(R.string.home_text_only_summary),
        checked = settings.appearance.homeTextOnly,
        onCheckedChange = { textOnly -> onUpdate { it.copy(appearance = it.appearance.copy(homeTextOnly = textOnly)) } },
    )
}

@Composable
internal fun GridLabelsOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = !settings.appearance.homeTextOnly,
) {
    SwitchRow(
        title = stringResource(R.string.show_home_labels),
        summary = stringResource(R.string.show_home_labels_summary),
        checked = settings.grid.showLabels || settings.appearance.homeTextOnly,
        onCheckedChange = { show -> onUpdate { it.copy(grid = it.grid.copy(showLabels = show)) } },
        enabled = enabled,
    )
}

@Composable
internal fun GridAddNewAppsOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.add_new_apps_title),
        summary = stringResource(R.string.add_new_apps_summary),
        checked = settings.grid.addNewApps,
        onCheckedChange = { on -> onUpdate { it.copy(grid = it.grid.copy(addNewApps = on)) } },
    )
}

@Composable
internal fun AllowHomeRotationOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    val largeScreen = OrientationPolicy.isLargeScreen(rememberSmallestWidthDp())
    SwitchRow(
        title = stringResource(R.string.allow_home_rotation),
        summary = stringResource(
            if (largeScreen) R.string.allow_home_rotation_large_screen else R.string.allow_home_rotation_summary,
        ),
        checked = largeScreen || settings.allowHomeRotation,
        onCheckedChange = { allow -> onUpdate { it.copy(allowHomeRotation = allow) } },
        enabled = !largeScreen,
    )
}

@Composable
internal fun LabelColorOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    ChoiceChips(
        title = stringResource(R.string.label_color),
        options = listOf(
            LabelColor.AUTO to stringResource(R.string.label_color_auto),
            LabelColor.WHITE to stringResource(R.string.label_color_white),
            LabelColor.BLACK to stringResource(R.string.label_color_black),
            LabelColor.ACCENT to stringResource(R.string.label_color_accent),
        ),
        selected = settings.appearance.labelColor,
        onSelect = { color -> onUpdate { it.copy(appearance = it.appearance.copy(labelColor = color)) } },
    )
}

@Composable
internal fun ListIconsOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.show_icons),
        summary = stringResource(R.string.appearance_vertical_show_icons_summary),
        checked = settings.vertical.showsIcons(settings.style),
        onCheckedChange = { show -> onUpdate { it.copy(vertical = it.vertical.withIcons(it.style, show)) } },
    )
}

@Composable
internal fun ListPositionOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    ChoiceChips(
        title = stringResource(R.string.list_position),
        options = listOf(
            ListPosition.TOP to stringResource(R.string.list_position_top),
            ListPosition.CENTER to stringResource(R.string.list_position_center),
            ListPosition.BOTTOM to stringResource(R.string.list_position_bottom),
        ),
        selected = settings.vertical.listPosition,
        onSelect = { pos -> onUpdate { it.copy(vertical = it.vertical.copy(listPosition = pos)) } },
    )
}

/** Row spacing for the Vertical list. Density is one shared setting (Classic and the drawer follow it too). */
@Composable
internal fun ListDensityOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    ChoiceChips(
        title = stringResource(R.string.row_spacing),
        summary = stringResource(R.string.density_shared_summary),
        options = Density.entries.map { it to densityName(it) },
        selected = settings.density,
        onSelect = { d -> onUpdate { it.copy(density = d) } },
    )
}

@Composable
internal fun ListTextAlignmentOptionRow(
    settings: LauncherSettings,
    onUpdate: SettingsUpdater,
    enabled: Boolean = true,
) {
    ChoiceChips(
        title = stringResource(R.string.list_text_alignment),
        summary = stringResource(R.string.list_text_alignment_summary),
        options = listOf(
            VerticalTextAlignment.START to stringResource(R.string.list_text_alignment_start),
            VerticalTextAlignment.CENTER to stringResource(R.string.list_text_alignment_center),
            VerticalTextAlignment.END to stringResource(R.string.list_text_alignment_end),
        ),
        selected = settings.vertical.textAlignment,
        enabled = enabled,
        onSelect = { align -> onUpdate { it.copy(vertical = it.vertical.copy(textAlignment = align)) } },
    )
}

@Composable
internal fun FolderStyleOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    ChoiceChips(
        title = stringResource(R.string.vertical_folder_style),
        summary = stringResource(R.string.vertical_folder_style_summary),
        options = listOf(
            VerticalFolderStyle.INLINE to stringResource(R.string.vertical_folder_style_inline),
            VerticalFolderStyle.POPUP to stringResource(R.string.vertical_folder_style_popup),
        ),
        selected = settings.vertical.folderStyle,
        onSelect = { style -> onUpdate { it.copy(vertical = it.vertical.copy(folderStyle = style)) } },
    )
}

@Composable
internal fun TextSizeOptionRow(
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    titleRes: Int = R.string.label_size,
) {
    SliderRow(
        title = stringResource(titleRes),
        valueLabel = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        range = LauncherSettings.MIN_TEXT_SCALE..LauncherSettings.MAX_TEXT_SCALE,
        steps = 12,
        onChange = onChange,
        onCommit = onCommit,
    )
}

@Composable
internal fun ScrubberSideOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    ChoiceChips(
        title = stringResource(R.string.scrubber_side),
        options = listOf(
            ScrubberSide.AUTO to stringResource(R.string.scrubber_auto),
            ScrubberSide.LEFT to stringResource(R.string.scrubber_left),
            ScrubberSide.RIGHT to stringResource(R.string.scrubber_right),
        ),
        selected = settings.vertical.scrubberSide,
        onSelect = { side -> onUpdate { it.copy(vertical = it.vertical.copy(scrubberSide = side)) } },
    )
}

@Composable
internal fun ScrubberSearchAnchorOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.scrubber_search_anchor),
        summary = stringResource(R.string.scrubber_search_anchor_summary),
        checked = settings.vertical.scrubberSearchAnchor,
        onCheckedChange = { on -> onUpdate { it.copy(vertical = it.vertical.copy(scrubberSearchAnchor = on)) } },
    )
}

@Composable
internal fun FloatingSearchButtonOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.floating_search_button),
        summary = stringResource(R.string.floating_search_button_summary),
        checked = settings.vertical.floatingSearchButton,
        onCheckedChange = { on -> onUpdate { it.copy(vertical = it.vertical.copy(floatingSearchButton = on)) } },
    )
}

@Composable
internal fun ScrubberAutoHideOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.scrubber_auto_hide),
        summary = stringResource(R.string.scrubber_auto_hide_summary),
        checked = settings.vertical.scrubberAutoHide,
        onCheckedChange = { on -> onUpdate { it.copy(vertical = it.vertical.copy(scrubberAutoHide = on)) } },
    )
}

@Composable
internal fun SwipeAppActionsOptionRow(settings: LauncherSettings, onUpdate: SettingsUpdater) {
    SwitchRow(
        title = stringResource(R.string.vertical_swipe_app_actions),
        summary = stringResource(R.string.vertical_swipe_app_actions_summary),
        checked = settings.vertical.swipeAppActions,
        onCheckedChange = { on -> onUpdate { it.copy(vertical = it.vertical.copy(swipeAppActions = on)) } },
    )
}

@Composable
private fun surfaceStyleOptions(): List<Pair<SurfaceStyle, String>> = listOf(
    SurfaceStyle.STYLE to stringResource(R.string.surface_style_default),
    SurfaceStyle.SOLID to stringResource(R.string.surface_style_solid),
    SurfaceStyle.TRANSPARENT to stringResource(R.string.surface_style_transparent),
)
