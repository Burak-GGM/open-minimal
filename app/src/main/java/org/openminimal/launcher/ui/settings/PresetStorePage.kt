package org.openminimal.launcher.ui.settings

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openminimal.launcher.R
import org.openminimal.launcher.data.HomeBackdrop
import org.openminimal.launcher.data.HomePreset
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.PresetCatalog
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.home.layoutName

// Decode only visible items. A card needs a fraction of the full-screen preview's memory.
@Composable
private fun Artwork(@DrawableRes id: Int, modifier: Modifier, sample: Int = 1, scale: ContentScale = ContentScale.Crop) {
    val resources = LocalResources.current
    val image by produceState<ImageBitmap?>(null, id, sample) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.asImageBitmap()?.also { it.prepareToDraw() }
        }
    }
    Box(modifier) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = scale) }
    }
}

@Composable
internal fun PresetBackdrop(backdrop: HomeBackdrop) {
    key(backdrop) {
        Artwork(backdrop.image, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
    }
}

@Composable
internal fun StoreBanner(setup: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(scheme.secondaryContainer)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(if (setup) R.string.store_setup else R.string.store_title),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSecondaryContainer)
            Text(stringResource(if (setup) R.string.store_setup_body else R.string.store_summary),
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer)
        }
        Box(Modifier.width(88.dp).height(78.dp)) {
            listOf(HomeBackdrop.TERRACE, HomeBackdrop.PRISM, HomeBackdrop.DUSK).forEachIndexed { index, wall ->
                val shape = RoundedCornerShape(9.dp)
                Artwork(wall.image, Modifier.offset(x = (index * 24).dp, y = (index * 4).dp)
                    .size(40.dp, 70.dp).clip(shape).border(2.dp, scheme.secondaryContainer, shape), sample = 8)
            }
        }
    }
}

@Composable
internal fun StoreIconRow(vm: LauncherViewModel) {
    SwitchRow(stringResource(R.string.store_show_icon), stringResource(R.string.store_icon_summary),
        vm.storeIconVisible, vm::changeStoreIconVisibility)
}

private data class Guide(val id: String, val title: Int, val description: Int, val preview: Int)

private val guides = listOf(
    Guide("customize", R.string.store_custom, R.string.store_custom_note, R.drawable.store_preview_settings),
    Guide("source", R.string.store_source, R.string.store_source_note, R.drawable.store_preview_source),
)

@Composable
internal fun PresetStorePage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit, onChosen: () -> Unit = {}) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf<LayoutMode?>(null) }
    var options by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable(selected) { mutableStateOf(false) }
    val preset = PresetCatalog.entries.firstOrNull { it.id == selected }
    val guide = guides.firstOrNull { it.id == selected }
    val grid = rememberLazyGridState()
    val scheme = MaterialTheme.colorScheme
    val back: () -> Unit = {
        when {
            expanded -> expanded = false
            selected != null -> selected = null
            else -> onBack()
        }
    }
    BackHandler(onBack = back)
    val title = preset?.title ?: guide?.title ?: R.string.store_title
    Surface(Modifier.fillMaxSize(), color = scheme.surface) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.widthIn(max = 860.dp).fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() })
                IconButton(onClick = { options = true }) { Icon(Icons.Filled.Settings, stringResource(R.string.store_preferences)) }
            }
            if (preset != null || guide != null) {
                val setup = !state.settings.onboardingCompleted
                val locked = preset != null && state.settings.lockHomeLayout && preset.layout != state.settings.layoutMode
                val previewTitle = stringResource(title)
                val window = LocalWindowInfo.current.containerSize
                val width = with(LocalDensity.current) { (window.height.toDp() * .20f).coerceIn(152.dp, 248.dp) }
                var wallpaper by rememberSaveable(selected) { mutableStateOf(true) }
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().weight(1f)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Artwork(preset?.preview ?: requireNotNull(guide).preview,
                        Modifier.widthIn(max = if (expanded) 360.dp else width).fillMaxWidth().aspectRatio(1080f / 2424f)
                            .clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHigh)
                            .semantics { contentDescription = previewTitle }
                            .clickable(onClickLabel = stringResource(if (expanded) R.string.store_shrink else R.string.store_expand)) {
                                expanded = !expanded
                            })
                    Text(stringResource(preset?.description ?: requireNotNull(guide).description),
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
                    if (preset != null) {
                        Surface(color = scheme.surfaceContainer, shape = RoundedCornerShape(22.dp)) {
                            SwitchRow(stringResource(R.string.store_wallpaper), stringResource(R.string.store_wallpaper_body),
                                wallpaper, { wallpaper = it })
                        }
                        Text(stringResource(when {
                            locked -> R.string.home_layout_locked_message
                            setup -> R.string.store_setup_note
                            else -> R.string.store_keep
                        }), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                if (preset != null) {
                    Button(
                        onClick = { vm.applyHomePreset(preset, wallpaper); onChosen() },
                        enabled = !locked,
                        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(16.dp).heightIn(min = 54.dp),
                    ) {
                        Text(stringResource(if (setup) R.string.store_continue else R.string.store_apply))
                    }
                }
            } else {
                LazyRow(Modifier.widthIn(max = 860.dp).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mode in listOf(null, LayoutMode.GRID, LayoutMode.VERTICAL)) {
                        item {
                            FilterChip(
                                selected = filter == mode,
                                onClick = { filter = mode; grid.requestScrollToItem(0) },
                                label = { Text(stringResource(mode?.let(::layoutName) ?: R.string.store_all)) },
                            )
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(146.dp), state = grid,
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(PresetCatalog.entries.filter { filter == null || it.layout == filter }, key = { it.id }) { item ->
                        PreviewTile(item.preview, item.title, layoutName(item.layout), item.matches(state.settings)) {
                            selected = item.id
                        }
                    }
                    if (filter == null) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.store_guides)) }
                        items(guides, key = { it.id }) { item ->
                            PreviewTile(item.preview, item.title, null, false) { selected = item.id }
                        }
                    }
                }
            }
        }
    }
    if (options) {
        AlertDialog(
            onDismissRequest = { options = false },
            title = { Text(stringResource(R.string.store_preferences)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StoreIconRow(vm)
                    if (state.settings.homeBackdrop != null) {
                        SettingsDivider()
                        NavRow(stringResource(R.string.store_restore), stringResource(R.string.store_restore_note)) {
                            vm.useDeviceWallpaper()
                            options = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { options = false }) { Text(stringResource(R.string.onboarding_pick_done)) } },
        )
    }
}

@Composable
private fun PreviewTile(@DrawableRes image: Int, title: Int, subtitle: Int?, active: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainer)
            .then(if (active) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
            .clickable(onClick = onClick).padding(7.dp),
    ) {
        Box {
            Artwork(image, Modifier.fillMaxWidth().aspectRatio(1080f / 2424f)
                .clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerHigh), sample = 2)
            if (active) {
                Text(stringResource(R.string.store_active), color = scheme.onPrimary, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(scheme.primary, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        Column(Modifier.padding(horizontal = 7.dp, vertical = 7.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}
