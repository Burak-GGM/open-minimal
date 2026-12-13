package org.openminimal.launcher.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.FolderAppearance
import org.openminimal.launcher.data.FolderColor
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.FolderPreviewStyle
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.ui.settings.ChoiceChips
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FolderEditorSheet(
    folder: HomeFolder,
    apps: ImmutableList<AppEntry>,
    defaults: FolderAppearance,
    onAddApps: (() -> Unit)?,
    onSave: (FolderAppearance) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    var appearance by remember(folder.key, folder.appearance) { mutableStateOf(folder.appearance) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner),
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
    ) {
        FrostedSheetContent {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Text(
                    stringResource(R.string.folder_customize_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
                )
                FolderIcon(
                    apps, 64.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
                    appearance = appearance.resolved(defaults),
                )
                if (appearance.resolved(defaults).label.isVisible(true)) {
                    Text(
                        folder.name,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ChoiceChips(
                    title = stringResource(R.string.folder_background_color),
                    options = listOf(
                        FolderColor.AUTO to stringResource(R.string.folder_option_auto),
                        FolderColor.PRIMARY to stringResource(R.string.folder_color_primary),
                        FolderColor.SECONDARY to stringResource(R.string.folder_color_secondary),
                        FolderColor.TERTIARY to stringResource(R.string.folder_color_tertiary),
                    ),
                    selected = appearance.color,
                    onSelect = { appearance = appearance.copy(color = it) },
                )
                ChoiceChips(
                    title = stringResource(R.string.folder_preview_style),
                    options = listOf(
                        FolderPreviewStyle.AUTO to stringResource(R.string.folder_option_default),
                        FolderPreviewStyle.GRID to stringResource(R.string.folder_preview_grid),
                        FolderPreviewStyle.STACK to stringResource(R.string.folder_preview_stack),
                    ),
                    selected = appearance.preview,
                    onSelect = { appearance = appearance.copy(preview = it) },
                )
                ChoiceChips(
                    title = stringResource(R.string.folder_label_visibility),
                    options = listOf(
                        FolderLabel.AUTO to stringResource(R.string.folder_option_auto),
                        FolderLabel.SHOW to stringResource(R.string.folder_label_show),
                        FolderLabel.HIDE to stringResource(R.string.folder_label_hide),
                    ),
                    selected = appearance.label,
                    onSelect = { appearance = appearance.copy(label = it) },
                )
                if (onAddApps != null) {
                    OutlinedButton(
                        onClick = onAddApps,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.folder_add_apps))
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(onClick = { onSave(appearance) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}
