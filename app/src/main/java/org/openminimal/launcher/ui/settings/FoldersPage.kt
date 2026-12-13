package org.openminimal.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.FolderColor
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.FolderPreviewStyle
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.LauncherIcons

@Composable
internal fun FoldersPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val folders = remember(settings.layoutMode, settings.grid, settings.vertical) { foldersForSettings(settings) }
    val defaults = settings.appearance.defaultFolderAppearance
    fun setDefaults(transform: (org.openminimal.launcher.data.FolderAppearance) -> org.openminimal.launcher.data.FolderAppearance) =
        vm.update { it.copy(appearance = it.appearance.copy(defaultFolderAppearance = transform(it.appearance.defaultFolderAppearance))) }
    SettingsPageScaffold(stringResource(R.string.settings_folders), onBack) {
        item { SectionLabel(stringResource(R.string.folder_defaults_title)) }
        item { NoteText(stringResource(R.string.folder_defaults_note)) }
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.folder_background_color),
                    options = listOf(
                        FolderColor.AUTO to stringResource(R.string.folder_option_auto),
                        FolderColor.PRIMARY to stringResource(R.string.folder_color_primary),
                        FolderColor.SECONDARY to stringResource(R.string.folder_color_secondary),
                        FolderColor.TERTIARY to stringResource(R.string.folder_color_tertiary),
                    ),
                    selected = defaults.color,
                    onSelect = { value -> setDefaults { it.copy(color = value) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.folder_preview_style),
                    options = listOf(
                        FolderPreviewStyle.GRID to stringResource(R.string.folder_preview_grid),
                        FolderPreviewStyle.STACK to stringResource(R.string.folder_preview_stack),
                    ),
                    // An unset default draws as the grid.
                    selected = if (defaults.preview == FolderPreviewStyle.AUTO) FolderPreviewStyle.GRID else defaults.preview,
                    onSelect = { value -> setDefaults { it.copy(preview = value) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.folder_label_visibility),
                    options = listOf(
                        FolderLabel.AUTO to stringResource(R.string.folder_option_auto),
                        FolderLabel.SHOW to stringResource(R.string.folder_label_show),
                        FolderLabel.HIDE to stringResource(R.string.folder_label_hide),
                    ),
                    selected = defaults.label,
                    onSelect = { value -> setDefaults { it.copy(label = value) } },
                )
            }
        }
        if (folders.isNotEmpty()) item { SectionLabel(stringResource(R.string.settings_folders)) }
        if (folders.isEmpty()) {
            item { NoteText(stringResource(R.string.settings_folders_empty)) }
        } else {
            item(key = "folders_list") {
                SettingsCard {
                    folders.forEachIndexed { index, folder ->
                        if (index > 0) SettingsDivider(insetStart = 70.dp)
                        key(folder.key) {
                            NavRow(
                                title = folder.name,
                                summary = pluralStringResource(R.plurals.folder_app_count, folder.apps.size, folder.apps.size),
                                icon = LauncherIcons.Folder,
                            ) { vm.openFolderEditor(folder.key, vertical = settings.layoutMode == LayoutMode.VERTICAL) }
                        }
                    }
                }
            }
        }
    }
}

internal fun foldersForSettings(settings: LauncherSettings): List<HomeFolder> {
    val (placements, folders) = when (settings.layoutMode) {
        LayoutMode.GRID -> (settings.grid.pinned + settings.grid.dock) to settings.grid.folders
        LayoutMode.VERTICAL -> settings.vertical.favorites to settings.vertical.folders
    }
    return placements.asSequence()
        .mapNotNull(HomeFolder::idFromKey)
        .distinct()
        .mapNotNull(folders::get)
        .toList()
}
