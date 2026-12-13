package org.openminimal.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import androidx.compose.ui.text.style.TextOverflow
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.Density
import org.openminimal.launcher.data.DrawerLayout
import org.openminimal.launcher.data.DrawerSearchPosition
import org.openminimal.launcher.data.DrawerSettings
import org.openminimal.launcher.data.DrawerSort
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.LauncherFont
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.data.ScrubberSide
import org.openminimal.launcher.data.ThemeMode
import org.openminimal.launcher.data.VerticalClockSettings
import org.openminimal.launcher.data.VerticalLayoutState
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.folder
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.ui.components.FolderIcon
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.MiniHome
import org.openminimal.launcher.ui.components.rememberHomeRoleRequester
import org.openminimal.launcher.ui.home.layoutName
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.rememberStyleTokens
import org.openminimal.launcher.widget.AtAGlanceSettings

@Composable
fun SettingsScreen(page: SettingsPage, state: UiState, vm: LauncherViewModel) {
    BackHandler { vm.settingsBack() }
    val onBack = { vm.settingsBack() }
    when (page.forLayout(state.settings.layoutMode)) {
        SettingsPage.ROOT -> RootPage(state, vm, onBack)
        SettingsPage.PRESET_STORE -> PresetStorePage(state, vm, onBack)
        SettingsPage.HOME_SCREEN -> HomeScreenPage(state, vm, onBack)
        SettingsPage.DOCK -> DockPage(state, vm, onBack)
        SettingsPage.DRAWER -> DrawerPage(state, vm, onBack)
        SettingsPage.FOLDERS -> FoldersPage(state, vm, onBack)
        SettingsPage.ICONS_AND_STYLE -> IconsAndStylePage(state, vm, onBack)
        SettingsPage.WIDGETS -> WidgetsPage(state, vm, onBack)
        SettingsPage.SEARCH -> SearchPage(state, vm, onBack)
        SettingsPage.ICONS -> IconsPage(state, vm, onBack)
        SettingsPage.FONTS_AND_COLORS -> FontsAndColorsPage(state, vm, onBack)
        SettingsPage.STYLE_PRESETS -> StylePresetsPage(state, vm, onBack)
        SettingsPage.GESTURES -> GesturesPage(state, vm, onBack)
        SettingsPage.FOCUS -> FocusPage(state, vm, onBack)
        SettingsPage.ACCESSIBILITY -> AccessibilityPage(state, vm, onBack)
        SettingsPage.BACKUP -> BackupPage(vm, state.settings.hiddenApps.isNotEmpty(), onBack)
        SettingsPage.ABOUT -> AboutPage(vm, onBack)
        SettingsPage.HIDDEN_APPS -> HiddenAppsPage(state, vm, onBack)
        SettingsPage.CUSTOMIZED_APPS -> CustomizedAppsPage(state, vm, onBack)
        SettingsPage.ABOUT_LICENSES -> LicensesPage(onBack)
    }
}

@Composable
internal fun themeModeName(mode: ThemeMode) = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

fun styleName(style: LauncherStyle): Int = when (style) {
    LauncherStyle.MINIMAL -> R.string.style_minimal
    LauncherStyle.ANDROID -> R.string.style_android
    LauncherStyle.GLASS -> R.string.style_glass
    LauncherStyle.VIVID -> R.string.style_vivid
}

fun styleDescription(style: LauncherStyle): Int = when (style) {
    LauncherStyle.MINIMAL -> R.string.style_minimal_desc
    LauncherStyle.ANDROID -> R.string.style_android_desc
    LauncherStyle.GLASS -> R.string.style_glass_desc
    LauncherStyle.VIVID -> R.string.style_vivid_desc
}

fun layoutDescription(mode: LayoutMode): Int = when (mode) {
    LayoutMode.GRID -> R.string.layout_grid_desc
    LayoutMode.VERTICAL -> R.string.layout_vertical_desc
}

@Composable
internal fun densityName(density: Density) = stringResource(
    when (density) {
        Density.COMPACT -> R.string.density_compact
        Density.COMFORTABLE -> R.string.density_comfortable
        Density.SPACIOUS -> R.string.density_spacious
    },
)

@Composable
internal fun fontName(font: LauncherFont) = stringResource(
    when (font) {
        LauncherFont.SYSTEM -> R.string.font_system
        LauncherFont.SANS -> R.string.font_sans
        LauncherFont.SERIF -> R.string.font_serif
        LauncherFont.MONOSPACE -> R.string.font_monospace
        LauncherFont.ROUNDED -> R.string.font_rounded
        LauncherFont.CONDENSED -> R.string.font_condensed
    },
)

@Composable
private fun RootPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    val requestRole = rememberHomeRoleRequester(vm)
    val categories = remember(settings.layoutMode) { SettingsPage.categories(settings.layoutMode) }
    val lookGroup = remember(categories) {
        categories.filter {
            it in setOf(
                SettingsPage.PRESET_STORE,
                SettingsPage.HOME_SCREEN,
                SettingsPage.ICONS_AND_STYLE,
                SettingsPage.WIDGETS,
                SettingsPage.DOCK,
                SettingsPage.DRAWER,
                SettingsPage.FOLDERS,
            )
        }
    }
    val experienceGroup = remember(categories) {
        categories.filter {
            it in setOf(SettingsPage.FOCUS, SettingsPage.SEARCH, SettingsPage.GESTURES)
        }
    }
    val systemGroup = remember(categories) {
        categories.filter { it !in lookGroup && it !in experienceGroup }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = searchQuery.isNotEmpty()) { searchQuery = "" }
    val searchResults = if (searchQuery.isBlank()) {
        emptyList()
    } else {
        val resolvedTitles = SETTINGS_SEARCH_CATALOG.associate { it.titleRes to stringResource(it.titleRes) }
        val resolvedSummaries = SETTINGS_SEARCH_CATALOG.mapNotNull { it.summaryRes }.associateWith { stringResource(it) }
        remember(searchQuery, settings.layoutMode, resolvedTitles, resolvedSummaries) {
            filterSettingsEntries(
                entries = SETTINGS_SEARCH_CATALOG,
                query = searchQuery,
                layout = settings.layoutMode,
                resolveTitle = { resolvedTitles[it].orEmpty() },
                resolveSummary = { resolvedSummaries[it].orEmpty() },
            )
        }
    }

    SettingsPageScaffold(stringResource(R.string.settings_title), onBack) {
        item(key = "settings_search") {
            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
            )
        }
        if (searchQuery.isNotBlank()) {
            if (searchResults.isEmpty()) {
                item(key = "settings_search_empty") {
                    NoteText(stringResource(R.string.settings_search_empty, searchQuery.trim()))
                }
            } else {
                item(key = "settings_search_results") {
                    SettingsCard {
                        searchResults.forEachIndexed { index, entry ->
                            if (index > 0) SettingsDivider(insetStart = 70.dp)
                            NavRow(
                                title = stringResource(entry.titleRes),
                                summary = entry.summaryRes?.let { stringResource(it) }.orEmpty(),
                                icon = settingsSearchIcon(entry.page),
                            ) { vm.openSettings(entry.page) }
                        }
                    }
                }
            }
        } else {
        if (!vm.isDefaultHome) {
            item {
                SettingsHighlightCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Outlined.Home,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.default_home_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.onHighlightCard,
                                )
                                Text(
                                    stringResource(R.string.default_home_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.onHighlightCard.copy(alpha = if (tokens.contrastBoost) 1f else 0.84f),
                                )
                            }
                        }
                        Button(onClick = requestRole) { Text(stringResource(R.string.action_set_default_launcher)) }
                    }
                }
            }
        }
        // Quick Look card: instant 1-tap Layout & Style switching for everyday users.
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.settings_section_layout_mode),
                    options = LayoutMode.entries.map { it to stringResource(layoutName(it)) },
                    selected = settings.layoutMode,
                    onSelect = vm::setLayout,
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.settings_section_base_style),
                    options = LauncherStyle.entries.map { it to stringResource(styleName(it)) },
                    selected = settings.style,
                    onSelect = { chosen ->
                        vm.update {
                            it.copy(
                                style = chosen,
                                appearance = it.appearance.copy(
                                    searchSurface = org.openminimal.launcher.data.SurfaceStyle.STYLE,
                                    dockSurface = org.openminimal.launcher.data.SurfaceStyle.STYLE,
                                ),
                            )
                        }
                    },
                )
            }
        }
        if (lookGroup.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.settings_group_appearance)) }
            item {
                SettingsCard {
                    lookGroup.forEachIndexed { index, page ->
                        if (index > 0) SettingsDivider(insetStart = 70.dp)
                        CategoryRow(page, state) { vm.openSettings(page) }
                    }
                }
            }
        }
        if (experienceGroup.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.settings_group_experience)) }
            item {
                SettingsCard {
                    experienceGroup.forEachIndexed { index, page ->
                        if (index > 0) SettingsDivider(insetStart = 70.dp)
                        CategoryRow(page, state) { vm.openSettings(page) }
                    }
                }
            }
        }
        if (systemGroup.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.settings_group_system)) }
            item {
                SettingsCard {
                    systemGroup.forEachIndexed { index, page ->
                        if (index > 0) SettingsDivider(insetStart = 70.dp)
                        CategoryRow(page, state) { vm.openSettings(page) }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CategoryRow(page: SettingsPage, state: UiState, onClick: () -> Unit) {
    val layout = state.settings.layoutMode
    val category = when (page) {
        SettingsPage.PRESET_STORE -> Category(R.string.store_title, R.string.store_summary, SettingsIcons.Presets)
        SettingsPage.HOME_SCREEN -> Category(R.string.settings_home_screen, layoutName(layout), Icons.Outlined.Home)
        SettingsPage.DOCK -> Category(R.string.settings_dock, R.string.category_dock_summary, SettingsIcons.Dock)
        SettingsPage.DRAWER -> Category(R.string.settings_drawer, R.string.category_drawer_summary, LauncherIcons.AppsGrid)
        SettingsPage.FOLDERS -> Category(R.string.settings_folders, R.string.category_folders_summary, LauncherIcons.Folder)
        SettingsPage.ICONS_AND_STYLE -> Category(R.string.settings_icons_and_style, R.string.category_style_summary, LauncherIcons.StylePalette)
        SettingsPage.WIDGETS -> Category(
            R.string.settings_widgets,
            if (layout == LayoutMode.GRID) R.string.category_glance_summary else R.string.category_widgets_summary,
            SettingsIcons.Widgets,
        )
        SettingsPage.SEARCH -> Category(R.string.settings_search, R.string.category_search_summary, Icons.Filled.Search)
        SettingsPage.GESTURES -> Category(R.string.settings_gestures, R.string.category_gestures_summary, SettingsIcons.Gestures)
        SettingsPage.FOCUS -> Category(
            R.string.focus_title,
            when {
                state.focusActive -> R.string.focus_active
                state.settings.focus.apps.isNotEmpty() || state.settings.focus.screenTimeGlance -> R.string.focus_configured
                else -> R.string.focus_off
            },
            LauncherIcons.Hourglass,
        )
        SettingsPage.BACKUP -> Category(R.string.settings_section_backup_restore, R.string.category_backup_summary, SettingsIcons.Backup)
        SettingsPage.ABOUT -> Category(R.string.settings_section_about, R.string.category_about_summary, Icons.Outlined.Info)
        else -> error("Settings page ${page.name} is not a top-level category")
    }
    NavRow(stringResource(category.title), stringResource(category.summary), category.icon, onClick)
}

private data class Category(@StringRes val title: Int, @StringRes val summary: Int, val icon: ImageVector)

@Composable
private fun HomeScreenPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    var confirmResetLayout by remember { mutableStateOf(false) }
    var columns by remember(settings.grid.columns) { mutableFloatStateOf(settings.grid.columns.toFloat()) }
    var rows by remember(settings.grid.rows) { mutableFloatStateOf(settings.grid.rows.toFloat()) }
    var iconScale by remember(settings.iconScale) { mutableFloatStateOf(settings.iconScale) }
    val previewSettings = settings.copy(
        grid = settings.grid.copy(columns = columns.roundToInt()),
        iconScale = iconScale,
    )

    SettingsPageScaffold(stringResource(R.string.settings_home_screen), onBack) {
        item { AppearancePreviewCard(state = state, previewSettings = previewSettings, tokens = tokens) }
        item { SectionLabel(stringResource(R.string.settings_section_layout_mode)) }
        item {
            ChoiceCards(LayoutMode.entries) { mode, modifier ->
                PreviewChoiceCard(
                    title = stringResource(layoutName(mode)),
                    description = stringResource(layoutDescription(mode)),
                    selected = settings.layoutMode == mode,
                    onClick = { vm.setLayout(mode) },
                    modifier = modifier,
                ) {
                    MiniHome(
                        mode = mode,
                        tokens = tokens,
                        modifier = Modifier.fillMaxWidth(0.62f),
                        settings = settings,
                    )
                }
            }
        }
        item { NoteText(stringResource(R.string.layout_preserved_note)) }
        item {
            SectionLabel(
                stringResource(
                    if (settings.layoutMode == LayoutMode.GRID) R.string.settings_section_home_grid
                    else R.string.settings_section_home_list,
                ),
            )
        }
        item {
            SettingsCard {
                when (settings.layoutMode) {
                    LayoutMode.GRID -> {
                        GridColumnsOptionRow(
                            settings = settings,
                            value = columns,
                            onChange = { columns = it },
                            onCommit = { value -> vm.update { it.copy(grid = it.grid.copy(columns = value.roundToInt(), configured = true)) } },
                        )
                        SettingsDivider()
                        GridRowsOptionRow(
                            value = rows,
                            onChange = { rows = it },
                            onCommit = { value -> vm.update { it.copy(grid = it.grid.copy(rows = value.roundToInt(), configured = true)) } },
                        )
                        SettingsDivider()
                        GridLabelsOptionRow(settings, vm::update)
                    }
                    LayoutMode.VERTICAL -> {
                        ListIconsOptionRow(settings, vm::update)
                        SettingsDivider()
                        ListPositionOptionRow(settings, vm::update)
                        SettingsDivider()
                        FolderStyleOptionRow(settings, vm::update)
                        SettingsDivider()
                        NotificationPreviewsOptionRow(settings, vm)
                    }
                }
            }
        }
        item {
            AdvancedSection(
                title = stringResource(R.string.settings_advanced_options),
                summary = stringResource(R.string.settings_advanced_home_summary),
            ) {
                when (settings.layoutMode) {
                    LayoutMode.GRID -> {
                        GridTextOnlyOptionRow(settings, vm::update)
                        SettingsDivider()
                        val reduceMotion = LocalReduceMotion.current
                        SwitchRow(
                            title = stringResource(R.string.scroll_wallpaper),
                            summary = stringResource(R.string.scroll_wallpaper_summary),
                            checked = !reduceMotion && settings.grid.scrollsWallpaper(settings.style),
                            onCheckedChange = { scroll -> vm.update { it.copy(grid = it.grid.copy(scrollWallpaper = scroll)) } },
                            enabled = !reduceMotion,
                        )
                        SettingsDivider()
                        GridAddNewAppsOptionRow(settings, vm::update)
                    }
                    LayoutMode.VERTICAL -> {
                        ListTextAlignmentOptionRow(
                            settings = settings,
                            onUpdate = vm::update,
                            enabled = !settings.vertical.showsIcons(settings.style),
                        )
                        SettingsDivider()
                        ScrubberSideOptionRow(settings, vm::update)
                        SettingsDivider()
                        ScrubberSearchAnchorOptionRow(settings, vm::update)
                        SettingsDivider()
                        ScrubberAutoHideOptionRow(settings, vm::update)
                        SettingsDivider()
                        SwipeAppActionsOptionRow(settings, vm::update)
                    }
                }
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.lock_home_layout),
                    summary = stringResource(R.string.lock_home_layout_summary),
                    checked = settings.lockHomeLayout,
                    onCheckedChange = { lock -> vm.update { it.copy(lockHomeLayout = lock) } },
                )
                SettingsDivider()
                AllowHomeRotationOptionRow(settings, vm::update)
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.hide_status_bar),
                    summary = stringResource(R.string.hide_status_bar_summary),
                    checked = settings.hideStatusBar,
                    onCheckedChange = { hide -> vm.update { it.copy(hideStatusBar = hide) } },
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_display_system)) }
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.density),
                    summary = stringResource(R.string.density_shared_summary),
                    options = Density.entries.map { it to densityName(it) },
                    selected = settings.density,
                    onSelect = { d -> vm.update { it.copy(density = d) } },
                )
                SettingsDivider()
                HomeIconSizeOptionRow(
                    value = iconScale,
                    enabled = when (settings.layoutMode) {
                        LayoutMode.GRID -> !settings.appearance.homeTextOnly
                        LayoutMode.VERTICAL -> settings.vertical.showsIcons(settings.style)
                    },
                    onChange = { iconScale = it },
                    onCommit = { value -> vm.update { it.copy(iconScale = value) } },
                )
            }
        }
        when (settings.layoutMode) {
            LayoutMode.GRID -> appListSection(
                R.string.apps_on_home,
                homeListRows(settings.grid.pinned, { HomeFolder.idFromKey(it)?.let(settings.grid.folders::get) }, state::app, listFolderApps = false),
                Placement.GRID_HOME,
                vm,
            )
            LayoutMode.VERTICAL -> {
                appListSection(
                    R.string.apps_favorites,
                    homeListRows(settings.vertical.favorites, settings.vertical::folder, state::app, listFolderApps = true),
                    Placement.VERTICAL_FAVORITES,
                    vm,
                )
                item { SectionLabel(stringResource(R.string.settings_section_manage_apps)) }
                item { AppManagementRows(state, vm) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NoteText(stringResource(R.string.settings_reset_home_widgets_note))
                ResetSectionButton(
                    label = stringResource(R.string.settings_reset_home_widgets),
                    onClick = {
                        vm.resetSection {
                            it.copy(
                                density = Density.COMFORTABLE,
                                allowHomeRotation = false,
                                appearance = it.appearance.copy(homeTextOnly = false),
                                grid = it.grid.copy(
                                    columns = GridLayoutState.DEFAULT_COLUMNS,
                                    rows = GridLayoutState.DEFAULT_ROWS,
                                    showLabels = true,
                                    scrollWallpaper = null,
                                    addNewApps = GridLayoutState().addNewApps,
                                ),
                                vertical = it.vertical.copy(
                                    showIcons = true,
                                    showIconsInMinimal = false,
                                    listPosition = ListPosition.CENTER,
                                    textAlignment = VerticalLayoutState().textAlignment,
                                    scrubberSide = ScrubberSide.AUTO,
                                    scrubberSearchAnchor = VerticalLayoutState().scrubberSearchAnchor,
                                    floatingSearchButton = VerticalLayoutState().floatingSearchButton,
                                    scrubberAutoHide = VerticalLayoutState().scrubberAutoHide,
                                    swipeAppActions = VerticalLayoutState().swipeAppActions,
                                    folderStyle = VerticalLayoutState().folderStyle,
                                    clock = VerticalClockSettings(),
                                    showWidgets = true,
                                ),
                                atAGlance = AtAGlanceSettings(),
                            )
                        }
                    },
                )
                OutlinedButton(
                    onClick = { confirmResetLayout = true },
                    shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 16.dp)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.reset_layout, stringResource(layoutName(settings.layoutMode))))
                }
            }
        }
    }
    if (confirmResetLayout) {
        AlertDialog(
            onDismissRequest = { confirmResetLayout = false },
            shape = RoundedCornerShape(tokens.settingsCardCorner),
            containerColor = if (tokens.opaque) MaterialTheme.colorScheme.surfaceContainerHigh else tokens.menuContainer,
            title = { Text(stringResource(R.string.reset_layout_title)) },
            text = { Text(stringResource(R.string.reset_layout_body, stringResource(layoutName(settings.layoutMode)))) },
            confirmButton = {
                TextButton(
                    onClick = { confirmResetLayout = false; vm.resetActiveLayout() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.action_reset)) }
            },
            dismissButton = { TextButton(onClick = { confirmResetLayout = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun WidgetsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    SettingsPageScaffold(stringResource(R.string.settings_widgets), onBack) {
        when (settings.layoutMode) {
            LayoutMode.GRID -> {
                item { SectionLabel(stringResource(R.string.widget_at_a_glance_label)) }
                item { SettingsCard { AtAGlanceOptionRows(settings, vm) } }
            }
            LayoutMode.VERTICAL -> {
                item { SectionLabel(stringResource(R.string.vertical_clock_section)) }
                item { SettingsCard { VerticalClockOptionRows(settings, vm) } }
                item { NoteText(stringResource(R.string.vertical_clock_note)) }
                item { SectionLabel(stringResource(R.string.vertical_widgets_section)) }
                item { SettingsCard { VerticalWidgetOptionRows(settings, vm, vm::update) } }
                item { NoteText(stringResource(R.string.vertical_widgets_note)) }
            }
        }
    }
}

@Composable
private fun DockPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val appearance = settings.appearance
    val currentTokens = LocalStyleTokens.current
    val baseOpacity = appearance.dockBackgroundOpacity ?: currentTokens.homeDockSurface.container.alpha
    val baseCorner = (appearance.dockCornerRadiusDp ?: currentTokens.homeDockSurface.corner.value.roundToInt()).toFloat()

    var liveOpacity by remember(appearance.dockBackgroundOpacity, appearance.dockSurface, settings.style, currentTokens.dark) {
        mutableFloatStateOf(baseOpacity)
    }
    var opacityEdited by remember(appearance.dockBackgroundOpacity, appearance.dockSurface, settings.style, currentTokens.dark) {
        mutableStateOf(appearance.dockBackgroundOpacity != null)
    }
    var liveCorner by remember(appearance.dockCornerRadiusDp, settings.style) {
        mutableFloatStateOf(baseCorner)
    }
    var cornerEdited by remember(appearance.dockCornerRadiusDp, settings.style) {
        mutableStateOf(appearance.dockCornerRadiusDp != null)
    }
    var liveIconScale by remember(appearance.dockIconScale) {
        mutableFloatStateOf(appearance.dockIconScale)
    }
    var liveMaxIcons by remember(appearance.dockMaxIcons) {
        mutableFloatStateOf(appearance.dockMaxIcons.toFloat())
    }

    val previewAppearance = appearance.copy(
        dockBackgroundOpacity = if (opacityEdited) liveOpacity else appearance.dockBackgroundOpacity,
        dockCornerRadiusDp = if (cornerEdited) liveCorner.roundToInt() else appearance.dockCornerRadiusDp,
        dockIconScale = liveIconScale,
        dockMaxIcons = liveMaxIcons.roundToInt(),
    )
    val previewSettings = settings.copy(appearance = previewAppearance)
    val previewTokens = rememberStyleTokens(
        settings.style,
        currentTokens.dark,
        settings.reduceTransparency,
        previewAppearance,
        contrastBoost = settings.contrastBoost,
    )

    SettingsPageScaffold(stringResource(R.string.settings_dock), onBack) {
        item { AppearancePreviewCard(state = state, previewSettings = previewSettings, tokens = previewTokens) }
        item { SectionLabel(stringResource(R.string.settings_section_dock_visibility)) }
        item {
            SettingsCard {
                ShowDockOptionRow(settings, vm::update)
                SettingsDivider()
                DockPositionOptionRow(settings, vm::update)
                SettingsDivider()
                BarOrderOptionRow(settings, vm::update)
                SettingsDivider()
                DockMaxIconsOptionRow(
                    value = liveMaxIcons,
                    onChange = { liveMaxIcons = it },
                    onCommit = { value -> vm.update { it.copy(appearance = it.appearance.copy(dockMaxIcons = value.roundToInt())) } },
                    enabled = appearance.showDock,
                )
                SettingsDivider()
                DockLabelsOptionRow(settings, vm::update)
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_dock_style)) }
        item {
            SettingsCard {
                DockIconSizeOptionRow(
                    value = liveIconScale,
                    onChange = { liveIconScale = it },
                    onCommit = { value -> vm.update { it.copy(appearance = it.appearance.copy(dockIconScale = value)) } },
                    enabled = appearance.showDock,
                )
                SettingsDivider()
                DockSurfaceOptionRow(
                    settings = settings,
                    onUpdate = vm::update,
                    onBeforeUpdate = { opacityEdited = false },
                )
                SettingsDivider()
                DockOpacityOptionRow(
                    value = liveOpacity,
                    enabled = appearance.showDock,
                    onChange = {
                        opacityEdited = true
                        liveOpacity = it
                    },
                    onCommit = { value ->
                        val snapped = (value * 20f).roundToInt() / 20f
                        vm.update { it.copy(appearance = it.appearance.copy(dockBackgroundOpacity = snapped)) }
                    },
                )
                SettingsDivider()
                DockCornerOptionRow(
                    value = liveCorner,
                    enabled = appearance.showDock,
                    onChange = {
                        cornerEdited = true
                        liveCorner = it
                    },
                    onCommit = { value ->
                        vm.update { it.copy(appearance = it.appearance.copy(dockCornerRadiusDp = value.roundToInt())) }
                    },
                )
            }
        }
        appListSection(
            R.string.apps_in_dock,
            homeListRows(settings.grid.dock, { HomeFolder.idFromKey(it)?.let(settings.grid.folders::get) }, state::app, listFolderApps = false),
            Placement.GRID_DOCK,
            vm,
        )
        item {
            val defaults = AppearanceSettings()
            ResetSectionButton(
                onClick = {
                    opacityEdited = false
                    cornerEdited = false
                    vm.resetSection {
                        it.copy(
                            appearance = it.appearance.copy(
                                showDock = defaults.showDock,
                                showDockLabels = defaults.showDockLabels,
                                dockPosition = defaults.dockPosition,
                                bottomBarOrder = defaults.bottomBarOrder,
                                dockMaxIcons = defaults.dockMaxIcons,
                                dockSurface = defaults.dockSurface,
                                dockBackgroundOpacity = defaults.dockBackgroundOpacity,
                                dockCornerRadiusDp = defaults.dockCornerRadiusDp,
                                dockIconScale = defaults.dockIconScale,
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun DrawerPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val appearance = settings.appearance
    val drawer = settings.drawer
    val currentTokens = LocalStyleTokens.current
    val effectiveLayout = settings.effectiveDrawerLayout
    val profiles by vm.workProfiles.collectAsStateWithLifecycle()
    val hasPrivateSpace = profiles.any { it.kind == org.openminimal.launcher.data.ProfileKind.PRIVATE }
    val baseOpacity = appearance.drawerBackgroundOpacity ?: currentTokens.defaultDrawerAlpha

    var drawerIconScale by remember(appearance.drawerIconScale) { mutableFloatStateOf(appearance.drawerIconScale) }
    var drawerColumns by remember(drawer.columns) { mutableFloatStateOf(drawer.columns.toFloat()) }
    var liveOpacity by remember(appearance.drawerBackgroundOpacity, settings.style, currentTokens.dark, settings.reduceTransparency, settings.contrastBoost) {
        mutableFloatStateOf(baseOpacity)
    }
    var opacityEdited by remember(appearance.drawerBackgroundOpacity, settings.style, currentTokens.dark, settings.reduceTransparency, settings.contrastBoost) {
        mutableStateOf(appearance.drawerBackgroundOpacity != null)
    }

    val previewAppearance = appearance.copy(
        drawerIconScale = drawerIconScale,
        drawerBackgroundOpacity = if (opacityEdited) liveOpacity else appearance.drawerBackgroundOpacity,
    )
    val previewSettings = settings.copy(
        appearance = previewAppearance,
        drawer = drawer.copy(columns = drawerColumns.roundToInt()),
    )
    val previewTokens = rememberStyleTokens(
        settings.style,
        currentTokens.dark,
        settings.reduceTransparency,
        previewAppearance,
        contrastBoost = settings.contrastBoost,
    )

    SettingsPageScaffold(stringResource(R.string.settings_drawer), onBack) {
        item { DrawerPreviewCard(state = state, previewSettings = previewSettings, tokens = previewTokens) }
        item { SectionLabel(stringResource(R.string.settings_section_drawer_behavior)) }
        item {
            SettingsCard {
                DrawerBehaviorRows(settings, vm, drawerColumns) { drawerColumns = it }
                SettingsDivider()
                StoreIconRow(vm)
                if (hasPrivateSpace) {
                    SettingsDivider()
                    SwitchRow(
                        title = stringResource(R.string.drawer_show_private_space),
                        summary = stringResource(R.string.drawer_show_private_space_summary),
                        checked = drawer.showPrivateSpace,
                        onCheckedChange = { on -> vm.update { it.copy(drawer = it.drawer.copy(showPrivateSpace = on)) } },
                    )
                }
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_drawer_display)) }
        item {
            SettingsCard {
                SliderRow(
                    title = stringResource(R.string.icon_size_drawer),
                    valueLabel = stringResource(R.string.value_percent, (drawerIconScale * 100).roundToInt()),
                    value = drawerIconScale,
                    range = LauncherSettings.MIN_ICON_SCALE..LauncherSettings.MAX_ICON_SCALE,
                    steps = 14,
                    onChange = { drawerIconScale = it },
                    onCommit = { value -> vm.update { it.copy(appearance = it.appearance.copy(drawerIconScale = value)) } },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.show_drawer_labels),
                    summary = stringResource(R.string.show_drawer_labels_summary),
                    checked = appearance.showDrawerLabels,
                    onCheckedChange = { show -> vm.update { it.copy(appearance = it.appearance.copy(showDrawerLabels = show)) } },
                    enabled = effectiveLayout == DrawerLayout.GRID,
                )
                SettingsDivider()
                SliderRow(
                    title = stringResource(R.string.drawer_background_opacity),
                    valueLabel = stringResource(R.string.value_percent, (liveOpacity * 100).roundToInt()),
                    value = liveOpacity,
                    range = 0f..1f,
                    steps = 19,
                    onChange = {
                        opacityEdited = true
                        liveOpacity = it
                    },
                    onCommit = { value ->
                        val snapped = (value * 20f).roundToInt() / 20f
                        vm.update { it.copy(appearance = it.appearance.copy(drawerBackgroundOpacity = snapped)) }
                    },
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_manage_apps)) }
        item { AppManagementRows(state, vm) }
        item {
            val defaults = AppearanceSettings()
            val drawerDefaults = DrawerSettings()
            ResetSectionButton(
                onClick = {
                    opacityEdited = false
                    vm.resetSection {
                        it.copy(
                            drawer = drawerDefaults,
                            appearance = it.appearance.copy(
                                drawerIconScale = defaults.drawerIconScale,
                                showDrawerLabels = defaults.showDrawerLabels,
                                drawerBackgroundOpacity = defaults.drawerBackgroundOpacity,
                            ),
                        )
                    }
                },
            )
        }
    }
}

internal fun LazyListScope.appListSection(
    titleRes: Int,
    rows: List<HomeListRow<AppEntry>>,
    placement: Placement,
    vm: LauncherViewModel,
) {
    item { SectionLabel(stringResource(titleRes)) }
    if (rows.isEmpty()) {
        item { NoteText(stringResource(R.string.apps_empty_hint)) }
    } else {
        item {
            SettingsCard {
                rows.forEachIndexed { i, row ->
                    val inFolder = (row as? HomeListRow.App)?.folder != null
                    if (i > 0) SettingsDivider(insetStart = if (inFolder) 88.dp else 64.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = if (inFolder) 40.dp else 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (row) {
                            is HomeListRow.App -> {
                                AppIcon(row.app, 36.dp)
                                Text(
                                    row.app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            is HomeListRow.Folder -> {
                                FolderIcon(remember(row.apps) { row.apps.toImmutableList() }, 36.dp, appearance = row.folder.appearance)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(
                                        row.folder.name.ifBlank { stringResource(R.string.folder_default_name) },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        row.apps.joinToString { it.label },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        // A folder moves as one item; an app listed in a folder moves within it.
                        IconButton(onClick = { vm.move(row.key, placement, -1) }, enabled = row.canMoveEarlier) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.action_move_earlier))
                        }
                        IconButton(onClick = { vm.move(row.key, placement, 1) }, enabled = row.canMoveLater) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.action_move_later))
                        }
                        if (inFolder) {
                            IconButton(onClick = { vm.moveVerticalFavoriteOut(row.key) }) {
                                Icon(LauncherIcons.MoveOut, contentDescription = stringResource(R.string.folder_move_out_action))
                            }
                        }
                        if (row is HomeListRow.Folder) {
                            // As dropping it on Remove does: a Classic folder dissolves onto the home grid.
                            IconButton(
                                onClick = {
                                    if (placement == Placement.VERTICAL_FAVORITES) vm.unplace(row.key, placement)
                                    else vm.removeFolder(row.folder.id)
                                },
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.folder_remove_action))
                            }
                        } else {
                            IconButton(onClick = { vm.unplace(row.key, placement) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_remove))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Cards side by side, stacked when the width is tight or the system font is large. */
@Composable
fun <T> ChoiceCards(options: List<T>, card: @Composable (T, Modifier) -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 340.dp || fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                options.forEach { card(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                options.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
fun StyleChoice(style: LauncherStyle, settings: LauncherSettings, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tokens = rememberStyleTokens(style, dark, settings.reduceTransparency, settings.appearance, contrastBoost = settings.contrastBoost)
    PreviewChoiceCard(
        title = stringResource(styleName(style)),
        description = stringResource(styleDescription(style)),
        selected = settings.style == style,
        onClick = onClick,
        modifier = modifier,
    ) {
        MiniHome(
            mode = settings.layoutMode,
            tokens = tokens,
            modifier = Modifier.widthIn(max = 160.dp).fillMaxWidth(0.62f),
            settings = settings,
        )
    }
}


/** The drawer behaves the same when configured from first run and later from Settings. */
@Composable
internal fun DrawerBehaviorRows(
    settings: LauncherSettings,
    vm: LauncherViewModel,
    drawerColumns: Float,
    onColumnsChange: (Float) -> Unit,
) {
    val drawer = settings.drawer
    val effectiveLayout = settings.effectiveDrawerLayout
    ChoiceChips(
        title = stringResource(R.string.drawer_layout_title),
        options = listOf(
            DrawerLayout.GRID to stringResource(R.string.drawer_layout_grid),
            DrawerLayout.LIST to stringResource(R.string.drawer_layout_list),
        ),
        selected = effectiveLayout,
        onSelect = { chosen -> vm.update { it.copy(drawer = it.drawer.copy(layout = chosen)) } },
    )
    SettingsDivider()
    SliderRow(
        title = stringResource(R.string.drawer_columns_title),
        valueLabel = drawerColumns.roundToInt().toString(),
        value = drawerColumns,
        range = DrawerSettings.MIN_COLUMNS.toFloat()..DrawerSettings.MAX_COLUMNS.toFloat(),
        steps = DrawerSettings.MAX_COLUMNS - DrawerSettings.MIN_COLUMNS - 1,
        enabled = effectiveLayout == DrawerLayout.GRID,
        onChange = onColumnsChange,
        onCommit = { value -> vm.update { it.copy(drawer = it.drawer.copy(columns = value.roundToInt())) } },
    )
    SettingsDivider()
    ChoiceChips(
        title = stringResource(R.string.drawer_sort_title),
        summary = stringResource(R.string.drawer_sort_most_used_summary),
        options = listOf(
            DrawerSort.ALPHABETICAL to stringResource(R.string.drawer_sort_alphabetical),
            DrawerSort.MOST_USED to stringResource(R.string.drawer_sort_most_used),
        ),
        selected = drawer.sort,
        onSelect = { sort -> vm.update { it.copy(drawer = it.drawer.copy(sort = sort)) } },
    )
    SettingsDivider()
    ChoiceChips(
        title = stringResource(R.string.drawer_search_position_title),
        options = listOf(
            DrawerSearchPosition.TOP to stringResource(R.string.drawer_search_top),
            DrawerSearchPosition.BOTTOM to stringResource(R.string.drawer_search_bottom),
        ),
        selected = drawer.searchPosition,
        onSelect = { pos -> vm.update { it.copy(drawer = it.drawer.copy(searchPosition = pos)) } },
    )
    SettingsDivider()
    SwitchRow(
        title = stringResource(R.string.drawer_show_suggestions),
        summary = stringResource(R.string.drawer_show_suggestions_summary),
        checked = drawer.showsSuggestions(settings.style),
        onCheckedChange = { on -> vm.update { it.copy(drawer = it.drawer.copy(showSuggestions = on)) } },
        enabled = drawer.sort == DrawerSort.ALPHABETICAL,
    )
}
