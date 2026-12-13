package org.openminimal.launcher.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.BuiltInPreset
import org.openminimal.launcher.data.StylePreset
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.theme.LocalStyleTokens

private val JSON_OPEN_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StylePresetsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current

    var saveDialogOpen by remember { mutableStateOf(false) }
    var presetToRename by remember { mutableStateOf<StylePreset?>(null) }
    var presetToDelete by remember { mutableStateOf<StylePreset?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPreset(uri)
    }

    SettingsPageScaffold(stringResource(R.string.settings_style_presets), onBack) {
        item { StoreBanner { vm.openSettings(org.openminimal.launcher.ui.SettingsPage.PRESET_STORE) } }
        item { AppearancePreviewCard(state = state) }
        item {
            SettingsCard {
                FlowRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { saveDialogOpen = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(stringResource(R.string.presets_save_current))
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(JSON_OPEN_MIME_TYPES) },
                        shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 16.dp)),
                        border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.presets_import_action))
                    }
                }
            }
        }
        item { NoteText(stringResource(R.string.presets_look_only_note)) }

        item { SectionLabel(stringResource(R.string.presets_section_saved)) }
        if (state.presets.isEmpty()) {
            item { NoteText(stringResource(R.string.presets_saved_empty)) }
        } else {
            item {
                SettingsCard {
                    state.presets.forEachIndexed { index, preset ->
                        if (index > 0) SettingsDivider()
                        val summary = stringResource(
                            R.string.summary_fonts_colors,
                            stringResource(styleName(preset.style)),
                            themeModeName(preset.themeMode),
                            densityName(preset.density),
                        )
                        SavedPresetRow(
                            preset = preset,
                            summary = summary,
                            active = preset.matches(settings),
                            onApply = { vm.applyPreset(preset) },
                            onShare = { vm.sharePreset(preset) },
                            onRename = { presetToRename = preset },
                            onDelete = { presetToDelete = preset },
                        )
                    }
                }
            }
        }

        item { SectionLabel(stringResource(R.string.presets_section_builtin)) }
        item {
            SettingsCard {
                BuiltInPreset.entries.forEachIndexed { index, kind ->
                    if (index > 0) SettingsDivider()
                    val preset = StylePreset.builtIn(kind)
                    val title = stringResource(builtInPresetTitle(kind))
                    val desc = stringResource(builtInPresetDescription(kind))
                    BuiltInPresetRow(
                        title = title,
                        description = desc,
                        active = preset.matches(settings),
                        onApply = { vm.applyPreset(preset, displayName = title) },
                        onShare = { vm.sharePreset(preset, displayName = title) },
                    )
                }
            }
        }
    }

    if (saveDialogOpen) {
        PresetNameDialog(
            title = stringResource(R.string.preset_save_dialog_title),
            initialName = "",
            onDismiss = { saveDialogOpen = false },
            onConfirm = { name ->
                saveDialogOpen = false
                vm.saveCurrentAsPreset(name)
            },
        )
    }

    val renaming = presetToRename
    if (renaming != null) {
        PresetNameDialog(
            title = stringResource(R.string.preset_rename_dialog_title),
            initialName = renaming.name,
            onDismiss = { presetToRename = null },
            onConfirm = { name ->
                presetToRename = null
                vm.renamePreset(renaming.id, name)
            },
        )
    }

    val deleting = presetToDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { presetToDelete = null },
            shape = RoundedCornerShape(tokens.settingsCardCorner),
            containerColor = if (tokens.opaque) MaterialTheme.colorScheme.surfaceContainerHigh else tokens.menuContainer,
            title = { Text(stringResource(R.string.preset_delete_dialog_title)) },
            text = { Text(stringResource(R.string.preset_delete_dialog_body, deleting.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        presetToDelete = null
                        vm.deletePreset(deleting)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { presetToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

internal fun builtInPresetTitle(kind: BuiltInPreset): Int = when (kind) {
    BuiltInPreset.STOCK_ANDROID -> R.string.preset_builtin_stock_android
    BuiltInPreset.MINIMAL_TEXT -> R.string.preset_builtin_minimal_text
    BuiltInPreset.GLASS -> R.string.preset_builtin_glass
    BuiltInPreset.DENSE_WIDGETS -> R.string.preset_builtin_dense_widgets
}

internal fun builtInPresetDescription(kind: BuiltInPreset): Int = when (kind) {
    BuiltInPreset.STOCK_ANDROID -> R.string.preset_builtin_stock_android_desc
    BuiltInPreset.MINIMAL_TEXT -> R.string.preset_builtin_minimal_text_desc
    BuiltInPreset.GLASS -> R.string.preset_builtin_glass_desc
    BuiltInPreset.DENSE_WIDGETS -> R.string.preset_builtin_dense_widgets_desc
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltInPresetRow(
    title: String,
    description: String,
    active: Boolean,
    onApply: () -> Unit,
    onShare: () -> Unit,
) {
    val shareDesc = "${stringResource(R.string.action_share_preset)}, $title"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (active) ActivePresetBadge(Modifier.align(Alignment.CenterVertically))
            }
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onShare,
            modifier = Modifier.semantics { contentDescription = shareDesc },
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(
            onClick = onApply,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.action_apply_preset))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPresetRow(
    preset: StylePreset,
    summary: String,
    active: Boolean,
    onApply: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val shareDesc = "${stringResource(R.string.action_share_preset)}, ${preset.name}"
    val renameDesc = "${stringResource(R.string.action_rename_preset)}, ${preset.name}"
    val deleteDesc = "${stringResource(R.string.action_delete_preset)}, ${preset.name}"

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        preset.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    if (active) ActivePresetBadge(Modifier.align(Alignment.CenterVertically))
                }
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onApply,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_apply_preset))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.semantics { contentDescription = shareDesc },
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onRename,
                modifier = Modifier.semantics { contentDescription = renameDesc },
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.semantics { contentDescription = deleteDesc },
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ActivePresetBadge(modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.iconBadgeContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            stringResource(R.string.preset_active_badge),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.iconBadgeContent,
        )
    }
}

@Composable
private fun PresetNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val tokens = LocalStyleTokens.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    val valid = name.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(tokens.settingsCardCorner),
        containerColor = if (tokens.opaque) MaterialTheme.colorScheme.surfaceContainerHigh else tokens.menuContainer,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= StylePreset.MAX_NAME_LENGTH) name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.preset_name_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (valid) onConfirm(name.trim()) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
