package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.IconPackInfo
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.IconOverlayConfig
import org.openminimal.launcher.ui.components.LocalIconPackRepository
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * Style-aware bottom sheet for picking an installed ADW / Nova / Lawnchair icon pack
 * (with live icon previews) or reverting to "System default".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IconPackPickerSheet(
    installedPacks: List<IconPackInfo>,
    selectedPackage: String?,
    sampleApps: List<AppEntry>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val sheetShape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)

    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = sheetShape,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
    ) {
        FrostedSheetContent {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.icon_pack_picker_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.favorites_editor_done))
                        }
                    }
                }
                item(key = "system-default") {
                    IconPackOptionCard(
                        title = stringResource(R.string.icon_pack_system_default),
                        subtitle = stringResource(R.string.icon_pack_system_default_summary),
                        selected = selectedPackage == null,
                        onClick = {
                            onSelect(null)
                            onDismiss()
                        },
                        preview = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                sampleApps.take(4).forEach { app ->
                                    AppIcon(
                                        app = app,
                                        size = 32.dp,
                                        showNotificationDot = false,
                                        iconOverrides = IconOverlayConfig(),
                                    )
                                }
                            }
                        },
                    )
                }
                if (installedPacks.isEmpty()) {
                    item(key = "empty") {
                        NoteText(
                            text = stringResource(R.string.icon_pack_none_installed),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                } else {
                    items(installedPacks, key = { it.packageName }) { pack ->
                        InstalledPackRow(
                            pack = pack,
                            sampleApps = sampleApps,
                            selected = selectedPackage == pack.packageName,
                            onSelect = {
                                onSelect(pack.packageName)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledPackRow(
    pack: IconPackInfo,
    sampleApps: List<AppEntry>,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val packRepo = LocalIconPackRepository.current
    val previews by produceState<List<ImageBitmap>>(emptyList(), pack.packageName, pack.lastUpdateTime, sampleApps) {
        val icons = packRepo?.loadPackPreviews(pack.packageName, sampleApps, count = 4).orEmpty()
        value = icons.ifEmpty {
            listOfNotNull(packRepo?.loadPackAppIcon(pack.packageName))
        }
    }

    IconPackOptionCard(
        title = pack.label,
        subtitle = pack.packageName,
        selected = selected,
        onClick = onSelect,
        preview = {
            if (previews.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    previews.forEach { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun IconPackOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 18.dp))
    val borderColor = if (selected) scheme.primary else tokens.settingsCardBorder ?: scheme.outlineVariant.copy(alpha = 0.6f)
    val bgColor = if (selected) tokens.highlightCardContainer else tokens.settingsCardContainer
    val titleColor = if (selected) tokens.onHighlightCard else scheme.onSurface
    val subColor = if (selected) tokens.onHighlightCard.copy(alpha = 0.8f) else scheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        preview()
    }
}
