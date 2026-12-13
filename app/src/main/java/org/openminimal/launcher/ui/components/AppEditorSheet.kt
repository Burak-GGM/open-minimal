package org.openminimal.launcher.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppOverride
import org.openminimal.launcher.data.CustomIconRef
import org.openminimal.launcher.data.IconPackInfo
import org.openminimal.launcher.data.IconSuggestions
import org.openminimal.launcher.ui.LauncherViewModel.GalleryDraft
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * Style-aware bottom sheet for per-app customization:
 * rename the app label (launcher-only), pick a custom icon from any installed icon pack,
 * or reset to defaults.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppEditorSheet(
    app: AppEntry,
    currentOverride: AppOverride?,
    activeIconPackPackage: String?,
    installedPacks: List<IconPackInfo>,
    galleryDraft: GalleryDraft?,
    importingGalleryIcon: Boolean,
    galleryIconError: Boolean,
    onGalleryImage: (Uri) -> Unit,
    onSave: (label: String?, icon: CustomIconRef?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val baseOverrides = LocalIconOverrides.current
    val sheetShape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)

    var labelText by remember(app.key) { mutableStateOf(currentOverride?.label ?: app.originalLabel) }
    var selectedIcon by remember(app.key, galleryDraft) { mutableStateOf(galleryDraft?.icon ?: currentOverride?.icon) }
    var pickingIcon by remember(app.key) { mutableStateOf(false) }
    val galleryPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        uri?.let(onGalleryImage)
    }

    val draftLabel = labelText.trim().takeIf { it.isNotEmpty() && it != app.originalLabel }
    val hasAnyOverride = draftLabel != null || selectedIcon != null || currentOverride != null

    val previewOverrides = remember(baseOverrides, app.key, selectedIcon) {
        val map = baseOverrides.perAppIcons.toMutableMap()
        if (selectedIcon != null) map[app.key] = selectedIcon!! else map.remove(app.key)
        baseOverrides.copy(perAppIcons = map)
    }

    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !pickingIcon),
        shape = sheetShape,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
    ) {
        FrostedSheetContent {
            BackHandler(enabled = pickingIcon) { pickingIcon = false }
            if (pickingIcon) {
                AppIconPickerContent(
                    app = app,
                    activeIconPackPackage = activeIconPackPackage,
                    installedPacks = installedPacks,
                    currentSelection = selectedIcon as? CustomIconRef.Pack,
                    onSelect = { chosen ->
                        selectedIcon = chosen
                        pickingIcon = false
                    },
                    onBack = { pickingIcon = false },
                )
            } else {
                val saveAction = { if (!importingGalleryIcon) onSave(draftLabel, selectedIcon) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.edit_app_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        if (hasAnyOverride) {
                            TextButton(
                                onClick = {
                                    labelText = app.originalLabel
                                    selectedIcon = null
                                    onReset()
                                    onDismiss()
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.edit_app_reset_default))
                            }
                        }
                    }

                    // Live icon + label preview card
                    val cardShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 18.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(tokens.settingsCardContainer, cardShape)
                            .let { m -> tokens.settingsCardBorder?.let { m.border(tokens.borderWidth, it, cardShape) } ?: m }
                            .clickable(
                                enabled = !importingGalleryIcon,
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.edit_app_choose_icon),
                            ) { pickingIcon = true }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AppIcon(
                            app = app,
                            size = 56.dp,
                            showNotificationDot = false,
                            iconOverrides = previewOverrides,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = labelText.trim().ifEmpty { app.originalLabel },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val iconSubtitle = when (val icon = selectedIcon) {
                                is CustomIconRef.Gallery -> stringResource(R.string.edit_app_gallery_summary)
                                is CustomIconRef.Pack -> {
                                    val packLabel = installedPacks.firstOrNull { it.packageName == icon.packPackage }?.label
                                        ?: icon.packPackage
                                    stringResource(R.string.edit_app_icon_custom_summary, packLabel)
                                }
                                null -> stringResource(R.string.edit_app_icon_default_summary)
                            }
                            Text(
                                text = iconSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { pickingIcon = true },
                            enabled = !importingGalleryIcon,
                            shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp)),
                            border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.edit_app_choose_icon))
                        }
                    }

                    OutlinedButton(
                        onClick = { galleryPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                        enabled = !importingGalleryIcon,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(if (importingGalleryIcon) R.string.edit_app_gallery_loading else R.string.edit_app_choose_gallery))
                    }
                    if (galleryIconError) {
                        Text(stringResource(R.string.edit_app_gallery_error), color = MaterialTheme.colorScheme.error)
                    }

                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text(stringResource(R.string.edit_app_label_field)) },
                        placeholder = { Text(app.originalLabel) },
                        supportingText = {
                            Text(stringResource(R.string.edit_app_original_label_hint, app.originalLabel))
                        },
                        singleLine = true,
                        trailingIcon = if (labelText != app.originalLabel) {
                            {
                                IconButton(onClick = { labelText = app.originalLabel }) {
                                    Icon(
                                        Icons.Filled.Clear,
                                        contentDescription = stringResource(R.string.edit_app_reset_label),
                                    )
                                }
                            }
                        } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { saveAction() }),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (selectedIcon != null) {
                        TextButton(
                            onClick = { selectedIcon = null },
                            modifier = Modifier.align(Alignment.Start).heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.edit_app_use_default_icon))
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = tokens.dividerColor)

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 14.dp)),
                            border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Button(
                            onClick = saveAction,
                            enabled = !importingGalleryIcon,
                            shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 14.dp)),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.edit_app_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconPickerContent(
    app: AppEntry,
    activeIconPackPackage: String?,
    installedPacks: List<IconPackInfo>,
    currentSelection: CustomIconRef.Pack?,
    onSelect: (CustomIconRef?) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val packRepo = LocalIconPackRepository.current

    // Order packs with active icon pack first, then remaining installed packs alphabetically.
    val orderedPacks = remember(installedPacks, activeIconPackPackage) {
        if (activeIconPackPackage == null) installedPacks
        else {
            val active = installedPacks.filter { it.packageName == activeIconPackPackage }
            val others = installedPacks.filter { it.packageName != activeIconPackPackage }
            active + others
        }
    }

    var selectedPackPkg by remember(orderedPacks, currentSelection, activeIconPackPackage) {
        mutableStateOf(
            currentSelection?.packPackage?.takeIf { pkg -> orderedPacks.any { it.packageName == pkg } }
                ?: activeIconPackPackage?.takeIf { pkg -> orderedPacks.any { it.packageName == pkg } }
                ?: orderedPacks.firstOrNull()?.packageName,
        )
    }
    var searchQuery by remember { mutableStateOf("") }

    val drawables by produceState<List<String>>(emptyList(), selectedPackPkg, packRepo) {
        val pkg = selectedPackPkg
        value = if (pkg != null && packRepo != null) packRepo.listPackDrawables(pkg) else emptyList()
    }
    // Names closest to the app on top (the pack's own mapping first), so the right icon needs no scrolling.
    val suggestions by produceState<List<String>>(emptyList(), selectedPackPkg, drawables, packRepo, app.key) {
        val pkg = selectedPackPkg
        val mapped = if (pkg != null && packRepo != null) packRepo.getFilter(pkg)?.findDrawable(app.key) else null
        value = IconSuggestions.rank(
            label = app.originalLabel,
            packageName = app.packageName,
            drawables = drawables,
            mapped = listOfNotNull(mapped),
        )
    }
    val filteredDrawables = remember(drawables, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) drawables
        else drawables.filter { it.lowercase().contains(q) }
    }

    val chipShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp))

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.edit_app_pick_icon_title, app.label),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }

        // Source chips: Default + active pack + other installed packs
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val isDefaultSelected = currentSelection == null && selectedPackPkg == null
            FilterChip(
                selected = isDefaultSelected,
                onClick = { onSelect(null) },
                shape = chipShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = tokens.iconBadgeContainer,
                    selectedLabelColor = tokens.iconBadgeContent,
                    selectedLeadingIconColor = tokens.iconBadgeContent,
                ),
                label = { Text(stringResource(R.string.icon_pack_system_default)) },
                leadingIcon = if (currentSelection == null) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
            )
            orderedPacks.forEach { pack ->
                val isSelected = pack.packageName == selectedPackPkg
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedPackPkg = pack.packageName },
                    shape = chipShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.iconBadgeContainer,
                        selectedLabelColor = tokens.iconBadgeContent,
                        selectedLeadingIconColor = tokens.iconBadgeContent,
                    ),
                    label = { Text(pack.label) },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                )
            }
        }

        if (orderedPacks.isEmpty()) {
            Text(
                text = stringResource(R.string.edit_app_no_icon_packs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.edit_app_search_icons_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear_search))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            val activePkg = selectedPackPkg
            if (activePkg == null || filteredDrawables.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (drawables.isEmpty()) {
                            stringResource(R.string.edit_app_pack_empty)
                        } else {
                            stringResource(R.string.edit_app_no_matching_icons)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                if (suggestions.isNotEmpty() && searchQuery.isBlank()) {
                    Text(
                        text = stringResource(R.string.edit_app_icons_suggested),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() },
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.forEach { drawableName ->
                            PackDrawableTile(
                                packPackage = activePkg,
                                drawableName = drawableName,
                                selected = currentSelection?.packPackage == activePkg &&
                                    currentSelection.drawableName == drawableName,
                                onClick = { onSelect(CustomIconRef.Pack(activePkg, drawableName)) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.edit_app_icons_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 68.dp),
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredDrawables, key = { "$activePkg/$it" }) { drawableName ->
                        val isChosen = currentSelection?.packPackage == activePkg &&
                            currentSelection.drawableName == drawableName
                        PackDrawableTile(
                            packPackage = activePkg,
                            drawableName = drawableName,
                            selected = isChosen,
                            onClick = { onSelect(CustomIconRef.Pack(activePkg, drawableName)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackDrawableTile(
    packPackage: String,
    drawableName: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val packRepo = LocalIconPackRepository.current
    val bitmap by produceState<ImageBitmap?>(null, packPackage, drawableName, packRepo) {
        value = packRepo?.loadPackBitmap(packPackage, drawableName)
    }
    val shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 14.dp))
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val bgColor = if (selected) tokens.highlightCardContainer else tokens.settingsCardContainer

    Box(
        Modifier
            .size(64.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(if (selected) 2.dp else 0.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = drawableName }
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
            )
        } else {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.colorScheme.surfaceVariant),
            )
        }
    }
}
