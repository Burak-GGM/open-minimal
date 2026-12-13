package org.openminimal.launcher.ui.customize

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.ui.settings.BarOrderOptionRow
import org.openminimal.launcher.ui.settings.DockCornerOptionRow
import org.openminimal.launcher.ui.settings.DockIconSizeOptionRow
import org.openminimal.launcher.ui.settings.DockLabelsOptionRow
import org.openminimal.launcher.ui.settings.DockMaxIconsOptionRow
import org.openminimal.launcher.ui.settings.DockOpacityOptionRow
import org.openminimal.launcher.ui.settings.DockPositionOptionRow
import org.openminimal.launcher.ui.settings.DockSurfaceOptionRow
import org.openminimal.launcher.ui.settings.GridColumnsOptionRow
import org.openminimal.launcher.ui.settings.GridLabelsOptionRow
import org.openminimal.launcher.ui.settings.GridRowsOptionRow
import org.openminimal.launcher.ui.settings.GridTextOnlyOptionRow
import org.openminimal.launcher.ui.settings.HomeIconSizeOptionRow
import org.openminimal.launcher.ui.settings.LabelColorOptionRow
import org.openminimal.launcher.ui.settings.ListDensityOptionRow
import org.openminimal.launcher.ui.settings.ListIconsOptionRow
import org.openminimal.launcher.ui.settings.ListPositionOptionRow
import org.openminimal.launcher.ui.settings.ListTextAlignmentOptionRow
import org.openminimal.launcher.ui.settings.ScrubberAutoHideOptionRow
import org.openminimal.launcher.ui.settings.ScrubberSearchAnchorOptionRow
import org.openminimal.launcher.ui.settings.ScrubberSideOptionRow
import org.openminimal.launcher.ui.settings.SearchCornerOptionRow
import org.openminimal.launcher.ui.settings.SearchPositionOptionRow
import org.openminimal.launcher.ui.settings.SearchShowOptionRow
import org.openminimal.launcher.ui.settings.SearchSurfaceOptionRow
import org.openminimal.launcher.ui.settings.ShowDockOptionRow
import org.openminimal.launcher.ui.settings.TextSizeOptionRow
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.settings.VerticalClockOptionRow
import org.openminimal.launcher.ui.settings.VerticalWidgetOptionRows
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * Renders one [CustomizeOption] row for an in-place customization sheet, reusing the shared rows
 * from `ui/settings` and dispatching live updates directly into persisted [LauncherSettings].
 */
@Composable
internal fun ElementOptionRow(
    option: CustomizeOption,
    settings: LauncherSettings,
    restoreSearchPosition: SearchBarPosition,
    vm: LauncherViewModel,
) {
    val onUpdate = vm::update
    val appearance = settings.appearance
    val tokens = LocalStyleTokens.current

    when (option) {
        CustomizeOption.DOCK_SHOW -> ShowDockOptionRow(settings, onUpdate)
        CustomizeOption.DOCK_POSITION -> DockPositionOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.BAR_ORDER -> BarOrderOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.DOCK_MAX_ICONS -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = appearance.dockMaxIcons.toFloat(),
                snap = { it.roundToInt().toFloat() },
                onPersist = { snapped ->
                    val maxIcons = snapped.roundToInt()
                    onUpdate { it.copy(appearance = it.appearance.copy(dockMaxIcons = maxIcons)) }
                },
            )
            DockMaxIconsOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.DOCK_ICON_SIZE -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = appearance.dockIconScale,
                snap = { (it * 20f).roundToInt() / 20f },
                onPersist = { snapped ->
                    onUpdate { it.copy(appearance = it.appearance.copy(dockIconScale = snapped)) }
                },
            )
            DockIconSizeOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.DOCK_LABELS -> DockLabelsOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.DOCK_SURFACE -> DockSurfaceOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.DOCK_OPACITY -> {
            val baseOpacity = appearance.dockBackgroundOpacity ?: tokens.homeDockSurface.container.alpha
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = baseOpacity,
                snap = { (it * 20f).roundToInt() / 20f },
                onPersist = { snapped ->
                    onUpdate { it.copy(appearance = it.appearance.copy(dockBackgroundOpacity = snapped)) }
                },
            )
            DockOpacityOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.DOCK_CORNER -> {
            val baseCorner = (appearance.dockCornerRadiusDp ?: tokens.homeDockSurface.corner.value.roundToInt()).toFloat()
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = baseCorner,
                snap = { it.roundToInt().toFloat() },
                onPersist = { snapped ->
                    val dp = snapped.roundToInt()
                    onUpdate { it.copy(appearance = it.appearance.copy(dockCornerRadiusDp = dp)) }
                },
            )
            DockCornerOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }

        CustomizeOption.SEARCH_SHOW -> SearchShowOptionRow(settings, restoreSearchPosition, onUpdate)
        CustomizeOption.SEARCH_POSITION -> SearchPositionOptionRow(
            settings = settings,
            onUpdate = onUpdate,
            includeHidden = false,
            enabled = true,
        )
        CustomizeOption.SEARCH_CORNER -> SearchCornerOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.SEARCH_SURFACE -> SearchSurfaceOptionRow(settings, onUpdate, enabled = true)

        CustomizeOption.GRID_COLUMNS -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = settings.grid.columns.toFloat(),
                snap = { it.roundToInt().toFloat() },
                onPersist = { snapped ->
                    val cols = snapped.roundToInt()
                    onUpdate { it.copy(grid = it.grid.copy(columns = cols, configured = true)) }
                },
            )
            GridColumnsOptionRow(settings = settings, value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.GRID_ROWS -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = settings.grid.rows.toFloat(),
                snap = { it.roundToInt().toFloat() },
                onPersist = { snapped ->
                    val rows = snapped.roundToInt()
                    onUpdate { it.copy(grid = it.grid.copy(rows = rows, configured = true)) }
                },
            )
            GridRowsOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.HOME_ICON_SIZE -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = settings.iconScale,
                snap = { (it * 20f).roundToInt() / 20f },
                onPersist = { snapped ->
                    onUpdate { it.copy(iconScale = snapped) }
                },
            )
            HomeIconSizeOptionRow(value = value, onChange = onChange, onCommit = onCommit)
        }
        CustomizeOption.GRID_TEXT_ONLY -> GridTextOnlyOptionRow(settings, onUpdate)
        CustomizeOption.GRID_LABELS -> GridLabelsOptionRow(settings, onUpdate, enabled = true)
        CustomizeOption.LABEL_COLOR -> LabelColorOptionRow(settings, onUpdate)

        CustomizeOption.LIST_POSITION -> ListPositionOptionRow(settings, onUpdate)
        CustomizeOption.LIST_ICONS -> ListIconsOptionRow(settings, onUpdate)
        CustomizeOption.LIST_TEXT_ALIGNMENT -> ListTextAlignmentOptionRow(settings, onUpdate)
        CustomizeOption.TEXT_SIZE -> {
            val (value, onChange, onCommit) = rememberLiveSlider(
                persistedValue = settings.textScale,
                snap = { (it * 20f).roundToInt() / 20f },
                onPersist = { snapped ->
                    onUpdate { it.copy(textScale = snapped) }
                },
            )
            TextSizeOptionRow(
                value = value,
                onChange = onChange,
                onCommit = onCommit,
                titleRes = R.string.text_size,
            )
        }
        CustomizeOption.LIST_DENSITY -> ListDensityOptionRow(settings, onUpdate)
        CustomizeOption.SCRUBBER_SIDE -> ScrubberSideOptionRow(settings, onUpdate)
        CustomizeOption.SCRUBBER_SEARCH_ANCHOR -> ScrubberSearchAnchorOptionRow(settings, onUpdate)
        CustomizeOption.SCRUBBER_AUTO_HIDE -> ScrubberAutoHideOptionRow(settings, onUpdate)

        CustomizeOption.CLOCK_SHOW, CustomizeOption.CLOCK_FORMAT, CustomizeOption.CLOCK_SIZE,
        CustomizeOption.CLOCK_DATE, CustomizeOption.CLOCK_SECONDS, CustomizeOption.CLOCK_COLLAPSIBLE,
        CustomizeOption.CLOCK_EVENT, CustomizeOption.CLOCK_ALARM, CustomizeOption.CLOCK_BATTERY,
        -> VerticalClockOptionRow(option, settings, vm)
        CustomizeOption.WIDGETS_SHOW -> VerticalWidgetOptionRows(settings, vm, onUpdate)
    }
}

@Composable
private fun rememberLiveSlider(
    persistedValue: Float,
    snap: (Float) -> Float,
    onPersist: (Float) -> Unit,
): Triple<Float, (Float) -> Unit, (Float) -> Unit> {
    var localValue by remember { mutableFloatStateOf(persistedValue) }
    var dragging by remember { mutableStateOf(false) }
    var lastSent by remember { mutableFloatStateOf(snap(persistedValue)) }
    LaunchedEffect(persistedValue) {
        if (!dragging) {
            localValue = persistedValue
            lastSent = snap(persistedValue)
        }
    }
    val onChange: (Float) -> Unit = { raw ->
        dragging = true
        localValue = raw
        val snapped = snap(raw)
        if (snapped != lastSent) {
            lastSent = snapped
            onPersist(snapped)
        }
    }
    val onCommit: (Float) -> Unit = { raw ->
        dragging = false
        val snapped = snap(raw)
        if (snapped != lastSent) {
            lastSent = snapped
            onPersist(snapped)
        }
    }
    return Triple(localValue, onChange, onCommit)
}
