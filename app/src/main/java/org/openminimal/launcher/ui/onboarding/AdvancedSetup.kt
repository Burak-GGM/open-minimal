package org.openminimal.launcher.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.DrawerLayout
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.customize.CustomizeOption
import org.openminimal.launcher.ui.settings.*

internal enum class SetupTopic(val title: Int, val question: Int) {
    GRID(R.string.settings_home_screen, R.string.setup_question_grid),
    LIST(R.string.settings_home_screen, R.string.setup_question_list),
    SEARCH(R.string.settings_search, R.string.setup_question_search),
    DOCK(R.string.settings_dock, R.string.setup_question_dock),
    WIDGETS(R.string.settings_widgets, R.string.setup_question_widgets),
    ICONS(R.string.settings_icons, R.string.setup_question_icons),
    DRAWER(R.string.settings_drawer, R.string.setup_question_drawer),
    COMFORT(R.string.setup_comfort, R.string.setup_question_comfort),
}

internal fun setupTopics(layout: LayoutMode): List<SetupTopic> {
    val grid = layout == LayoutMode.GRID
    return listOf(if (grid) SetupTopic.GRID else SetupTopic.LIST, SetupTopic.SEARCH,
        if (grid) SetupTopic.DOCK else SetupTopic.WIDGETS, SetupTopic.ICONS, SetupTopic.DRAWER, SetupTopic.COMFORT)
}

/** The user can finish from any topic. No extra role or permission prompts on entering a topic. */
@Composable
internal fun AdvancedSetup(state: UiState, vm: LauncherViewModel, onDone: () -> Unit) {
    val settings = state.settings
    val topics = remember(settings.layoutMode) { setupTopics(settings.layoutMode) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val current = topics[index]
    val previous: () -> Unit = { if (index == 0) onDone() else index-- }
    BackHandler(onBack = previous)
    val tabs = rememberLazyListState()
    LaunchedEffect(index) { tabs.scrollToItem((index - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.setup_step_number, index + 1, topics.size),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onDone) { Text(stringResource(R.string.onboarding_pick_done)) }
        }
        LazyRow(
            state = tabs,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(topics.size) { i ->
                FilterChip(selected = i == index, onClick = { index = i }, label = { Text(stringResource(topics[i].title)) })
            }
        }
        key(current) {
            TopicPanel(state, current, vm, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(onClick = previous, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_back))
            }
            if (index < topics.lastIndex) {
                Button(onClick = { if (index < topics.lastIndex) index++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_next))
                }
            } else {
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.onboarding_pick_done))
                }
            }
        }
    }
}

@Composable
private fun TopicPanel(state: UiState, topic: SetupTopic, vm: LauncherViewModel, modifier: Modifier) {
    val s = state.settings
    var columns by remember(s.grid.columns) { mutableFloatStateOf(s.grid.columns.toFloat()) }
    var rows by remember(s.grid.rows) { mutableFloatStateOf(s.grid.rows.toFloat()) }
    var icon by remember(s.iconScale) { mutableFloatStateOf(s.iconScale) }
    var text by remember(s.textScale) { mutableFloatStateOf(s.textScale) }
    var drawer by remember(s.drawer.columns) { mutableFloatStateOf(s.drawer.columns.toFloat()) }
    var dock by remember(s.appearance.dockIconScale) { mutableFloatStateOf(s.appearance.dockIconScale) }
    val live = s.copy(
        grid = s.grid.copy(columns = columns.roundToInt(), rows = rows.roundToInt()),
        iconScale = icon, textScale = text,
        drawer = s.drawer.copy(columns = drawer.roundToInt()),
        appearance = s.appearance.copy(dockIconScale = dock),
    )
    val preview: @Composable () -> Unit = {
        Text(stringResource(topic.question), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = 8.dp).semantics { heading() })
        when (topic) {
            SetupTopic.ICONS -> IconsPreviewCard(state, previewSettings = live)
            SetupTopic.DRAWER -> DrawerPreviewCard(state, previewSettings = live)
            else -> AppearancePreviewCard(state, previewSettings = live)
        }
        Spacer(Modifier.height(12.dp))
    }
    BoxWithConstraints(modifier) {
        // Keep the preview in view on tall screens, but let it scroll away in landscape or at large font sizes.
        val pinned = maxHeight >= (if (s.layoutMode == LayoutMode.VERTICAL) 595.dp else 540.dp) && LocalDensity.current.fontScale <= 1.15f
        Column(Modifier.fillMaxSize()) {
            if (pinned) preview()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (!pinned) preview()
                SettingsCard {
                    when (topic) {
                        SetupTopic.GRID -> {
                            // Geometry alone must never mark a fresh layout configured and skip the starter apps.
                            GridColumnsOptionRow(s, columns, { columns = it }) { value ->
                                vm.update { it.copy(grid = it.grid.copy(columns = value.roundToInt())) }
                            }
                            SettingsDivider()
                            GridRowsOptionRow(rows, { rows = it }) { value ->
                                vm.update { it.copy(grid = it.grid.copy(rows = value.roundToInt())) }
                            }
                            SettingsDivider()
                            GridLabelsOptionRow(s, vm::update)
                            SettingsDivider()
                            GridTextOnlyOptionRow(s, vm::update)
                            SettingsDivider()
                            GridAddNewAppsOptionRow(s, vm::update)
                        }
                        SetupTopic.LIST -> {
                            ListPositionOptionRow(s, vm::update)
                            SettingsDivider()
                            ListIconsOptionRow(s, vm::update)
                            if (!s.vertical.showsIcons(s.style)) {
                                SettingsDivider()
                                ListTextAlignmentOptionRow(s, vm::update)
                            }
                            SettingsDivider()
                            ListDensityOptionRow(s, vm::update)
                            SettingsDivider()
                            ScrubberSideOptionRow(s, vm::update)
                            SettingsDivider()
                            ScrubberAutoHideOptionRow(s, vm::update)
                            SettingsDivider()
                            FolderStyleOptionRow(s, vm::update)
                        }
                        SetupTopic.WIDGETS -> {
                            VerticalClockOptionRow(CustomizeOption.CLOCK_SHOW, s, vm)
                            if (s.vertical.clock.visible) {
                                SettingsDivider()
                                VerticalClockOptionRow(CustomizeOption.CLOCK_FORMAT, s, vm)
                                SettingsDivider()
                                VerticalClockOptionRow(CustomizeOption.CLOCK_SIZE, s, vm)
                            }
                            SettingsDivider()
                            VerticalWidgetOptionRows(s, vm, vm::update)
                        }
                        SetupTopic.DOCK -> {
                            ShowDockOptionRow(s, vm::update)
                            if (s.appearance.showDock) {
                                SettingsDivider()
                                DockPositionOptionRow(s, vm::update)
                                if (s.appearance.barsShareEdge) {
                                    SettingsDivider()
                                    BarOrderOptionRow(s, vm::update)
                                }
                                SettingsDivider()
                                DockSurfaceOptionRow(s, vm::update)
                                SettingsDivider()
                                DockIconSizeOptionRow(dock, { dock = it }, { value ->
                                    vm.update { it.copy(appearance = it.appearance.copy(dockIconScale = value)) }
                                })
                                SettingsDivider()
                                DockLabelsOptionRow(s, vm::update)
                            }
                        }
                        SetupTopic.SEARCH -> SearchChoices(s, vm)
                        SetupTopic.ICONS -> {
                            IconTreatmentRow(s, vm)
                            SettingsDivider()
                            IconShapeRow(s, vm)
                            SettingsDivider()
                            HomeIconSizeOptionRow(icon, { icon = it }, { value -> vm.update { it.copy(iconScale = value) } })
                            SettingsDivider()
                            TextSizeOptionRow(text, { text = it }, { value -> vm.update { it.copy(textScale = value) } })
                            SettingsDivider()
                            LabelColorOptionRow(s, vm::update)
                        }
                        SetupTopic.DRAWER -> {
                            DrawerBehaviorRows(s, vm, drawer) { drawer = it }
                            if (s.effectiveDrawerLayout == DrawerLayout.GRID) {
                                SettingsDivider()
                                SwitchRow(stringResource(R.string.show_drawer_labels), null, s.appearance.showDrawerLabels,
                                    { show -> vm.update { it.copy(appearance = it.appearance.copy(showDrawerLabels = show)) } })
                            }
                        }
                        SetupTopic.COMFORT -> ComfortChoices(s, vm)
                    }
                }
                if (topic == SetupTopic.SEARCH) {
                    SectionLabel(stringResource(R.string.settings_section_search_behavior))
                    SettingsCard { SearchProviderSwitches(s, vm) }
                }
                NoteText(stringResource(R.string.setup_advanced_intro))
            }
        }
    }
}

@Composable
private fun SearchChoices(s: LauncherSettings, vm: LauncherViewModel) {
    val position = s.appearance.searchBarPosition
    var restore by rememberSaveable { mutableStateOf(SearchBarPosition.BOTTOM) }
    LaunchedEffect(position) { if (position != SearchBarPosition.HIDDEN) restore = position }
    SearchShowOptionRow(s, restore, vm::update)
    if (s.appearance.showSearchBar) {
        SettingsDivider()
        SearchPositionOptionRow(s, vm::update, includeHidden = false)
        SettingsDivider()
        SearchCornerOptionRow(s, vm::update)
        SettingsDivider()
        SearchSurfaceOptionRow(s, vm::update)
    }
    if (s.layoutMode == LayoutMode.VERTICAL) {
        SettingsDivider()
        FloatingSearchButtonOptionRow(s, vm::update)
        SettingsDivider()
        ScrubberSearchAnchorOptionRow(s, vm::update)
    }
}

@Composable
private fun ComfortChoices(s: LauncherSettings, vm: LauncherViewModel) {
    SwitchRow(stringResource(R.string.offline_mode), stringResource(R.string.offline_mode_summary), s.offlineMode,
        { value -> vm.update { it.copy(offlineMode = value) } })
    SettingsDivider()
    SwitchRow(stringResource(R.string.web_search_handoff), stringResource(R.string.web_search_handoff_summary),
        !s.offlineMode && s.webSearchHandoff, { value -> vm.update { it.copy(webSearchHandoff = value) } }, enabled = !s.offlineMode)
    SettingsDivider()
    SwitchRow(stringResource(R.string.reduce_motion), null, s.reduceMotion, { value -> vm.update { it.copy(reduceMotion = value) } })
    SettingsDivider()
    SwitchRow(stringResource(R.string.reduce_transparency), null, s.reduceTransparency, { value -> vm.update { it.copy(reduceTransparency = value) } })
    SettingsDivider()
    SwitchRow(stringResource(R.string.contrast_boost), null, s.contrastBoost, { value -> vm.update { it.copy(contrastBoost = value) } })
    SettingsDivider()
    SwitchRow(stringResource(R.string.gesture_haptic_feedback), null, s.hapticsEnabled,
        { value -> vm.update { it.copy(hapticsEnabled = value) } }, hapticFeedback = false)
    SettingsDivider()
    SwitchRow(stringResource(R.string.hide_status_bar), null, s.hideStatusBar, { value -> vm.update { it.copy(hideStatusBar = value) } })
    SettingsDivider()
    AllowHomeRotationOptionRow(s, vm::update)
}
