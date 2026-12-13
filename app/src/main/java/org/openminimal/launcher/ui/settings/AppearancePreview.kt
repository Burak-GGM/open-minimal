package org.openminimal.launcher.ui.settings

import org.openminimal.launcher.ui.components.composeShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.DrawerApps
import org.openminimal.launcher.data.DrawerLayout
import org.openminimal.launcher.data.DrawerSearchPosition
import org.openminimal.launcher.data.HomeBar
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.ui.home.horizontalAlignment
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.drawerMetrics
import org.openminimal.launcher.data.effectiveDockMaxIcons
import org.openminimal.launcher.data.favoriteAppKeys
import org.openminimal.launcher.data.metrics
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.ClassicPageDotsPreview
import org.openminimal.launcher.ui.components.MicIcon
import org.openminimal.launcher.ui.home.CLASSIC_DOCK_PAGE_GAP_DP
import org.openminimal.launcher.ui.home.CLASSIC_DOCK_SEARCH_GAP_DP
import org.openminimal.launcher.ui.home.VerticalClockPreview
import org.openminimal.launcher.ui.home.classicDockIconDp
import org.openminimal.launcher.ui.home.layoutName
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.StyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface

private val previewFallbackColors = listOf(
    Color(0xFF4F8CFF),
    Color(0xFFFF7A59),
    Color(0xFF34C48B),
    Color(0xFFB36BFF),
)

/**
 * Live visual preview for home customization pages (Home screen, Dock, Search, Fonts & colors).
 * Reuses the user's installed apps and reflects style, theme, wallpaper dimming, icons, text-only
 * mode, label color/shadow/font, dock opacity/corners/size, and search bar position/corners in real time.
 */
@Composable
fun AppearancePreviewCard(
    state: UiState,
    modifier: Modifier = Modifier,
    wallpaperDim: Float = state.settings.wallpaperDim,
    previewSettings: LauncherSettings = state.settings,
    tokens: StyleTokens = LocalStyleTokens.current,
) {
    val appearance = previewSettings.appearance
    val metrics = previewSettings.metrics(320f)
    val previewScale = 0.78f
    val homeIconDp = (metrics.iconDp * previewScale).coerceIn(28f, 54f).dp
    val labelSp = (metrics.gridLabelSp * 0.92f).coerceIn(9.5f, 17f)
    val wallpaper = Brush.linearGradient(
        if (tokens.dark) listOf(Color(0xFF123B52), Color(0xFF3A1F5C), Color(0xFF0E1B3A))
        else listOf(Color(0xFFBFE3F5), Color(0xFFE8D2F7), Color(0xFFCFE0FA)),
    )
    val dimColor = if (tokens.dark) Color.Black else Color.White
    val canvasCorner = minOf(tokens.settingsCardCorner, 18.dp)
    val canvasShape = RoundedCornerShape(canvasCorner)

    SettingsCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewPillBadge(stringResource(R.string.appearance_preview_title), tokens)
                if (previewSettings.layoutMode == LayoutMode.GRID) {
                    val cols = previewSettings.grid.columns
                    val rows = previewSettings.grid.rows
                    val ink = MaterialTheme.colorScheme.primary
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$cols × $rows", style = MaterialTheme.typography.labelLarge, color = ink)
                        Canvas(Modifier.size(28.dp)) {
                            val pitch = size.minDimension / maxOf(cols, rows)
                            repeat(rows) { y -> repeat(cols) { x ->
                                drawCircle(ink, pitch * 0.33f, Offset(
                                    size.width - (cols - x - 0.5f) * pitch,
                                    center.y + (y + 0.5f - rows / 2f) * pitch,
                                ))
                            } }
                        }
                    }
                } else {
                    Text(stringResource(layoutName(previewSettings.layoutMode)),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .clip(canvasShape)
                    .background(wallpaper)
                    .background(Brush.verticalGradient(listOf(tokens.scrimTop, tokens.scrimBottom)))
                    .background(dimColor.copy(alpha = wallpaperDim))
                    .border(1.dp, tokens.dividerColor, canvasShape)
                    .padding(14.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (previewSettings.layoutMode) {
                        LayoutMode.GRID -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val homeCount = previewSettings.grid.columns
                            val dockLimit = previewSettings.effectiveDockMaxIcons()
                            val homeApps = state.resolve(previewSettings.grid.pinned).take(homeCount).ifEmpty { state.apps.take(homeCount) }
                            val dockApps = state.resolve(previewSettings.grid.dock).take(dockLimit).ifEmpty {
                                state.apps.drop(4).take(dockLimit).ifEmpty { state.apps.take(dockLimit) }
                            }
                            val fittedHomeIcon = minOf(homeIconDp, (maxWidth / homeCount - 4.dp).coerceAtLeast(1.dp))
                            val dockCount = dockApps.size.takeUnless { it == 0 } ?: dockLimit
                            val dockIcon = classicDockIconDp(fittedHomeIcon.value, appearance.dockIconScale, maxWidth.value / dockCount).dp
                            val topBars = appearance.topHomeBars()
                            val bottomBars = appearance.bottomHomeBars()
                            val renderBar: @Composable (HomeBar) -> Unit = { bar ->
                                when (bar) {
                                    HomeBar.DOCK -> PreviewDock(
                                        apps = dockApps,
                                        fallbackCount = dockCount,
                                        iconSize = dockIcon,
                                        labelSp = (labelSp * 0.92f).coerceIn(9f, 15f),
                                        showLabels = appearance.showDockLabels,
                                        surface = tokens.homeDockSurface,
                                        tokens = tokens,
                                    )
                                    HomeBar.SEARCH -> PreviewSearchBar(tokens.homeSearchSurface, tokens)
                                }
                            }
                            Column(Modifier.fillMaxWidth()) {
                                topBars.forEach { bar ->
                                    renderBar(bar)
                                    Spacer(Modifier.height(8.dp))
                                }
                                PreviewGridRow(
                                    apps = homeApps,
                                    iconSize = fittedHomeIcon,
                                    labelSp = labelSp,
                                    showIcons = !appearance.homeTextOnly,
                                    showLabels = previewSettings.grid.showLabels || appearance.homeTextOnly,
                                    labelColor = tokens.homeLabelColor,
                                    onWallpaper = true,
                                    tokens = tokens,
                                    fallbackCount = homeCount,
                                    slotCount = homeCount,
                                )
                                if (HomeBar.DOCK in bottomBars) {
                                    Spacer(Modifier.height(8.dp))
                                    ClassicPageDotsPreview(tokens.onWallpaper, previewScale)
                                    Spacer(Modifier.height((CLASSIC_DOCK_PAGE_GAP_DP * previewScale).dp))
                                } else if (bottomBars.isNotEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                }
                                bottomBars.forEachIndexed { index, bar ->
                                    if (index > 0) Spacer(Modifier.height((CLASSIC_DOCK_SEARCH_GAP_DP * previewScale).dp))
                                    renderBar(bar)
                                }
                                if (topBars.isEmpty() && bottomBars.isEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        stringResource(R.string.appearance_preview_no_bars),
                                        style = previewTextStyle(tokens, tokens.homeLabelColor.copy(alpha = 0.72f), onWallpaper = true, fontSizeSp = 12f),
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                    )
                                }
                            }
                        }
                        LayoutMode.VERTICAL -> {
                            if (appearance.searchBarPosition == SearchBarPosition.TOP) {
                                PreviewSearchBar(tokens.homeSearchSurface, tokens, listStyle = true)
                            }
                            if (previewSettings.vertical.clock.visible) {
                                VerticalClockPreview(previewSettings.vertical.clock, tokens, scale = 0.6f)
                            }
                            val listPosition = previewSettings.vertical.listPosition
                            val favs = state.resolve(previewSettings.vertical.favoriteAppKeys()).take(3).ifEmpty { state.apps.take(3) }
                            Box(Modifier.fillMaxWidth().padding(
                                top = when (listPosition) { ListPosition.TOP -> 0.dp; ListPosition.CENTER -> 12.dp; ListPosition.BOTTOM -> 24.dp },
                                bottom = when (listPosition) { ListPosition.TOP -> 24.dp; ListPosition.CENTER -> 12.dp; ListPosition.BOTTOM -> 0.dp },
                            )) {
                                PreviewVerticalList(
                                    apps = favs,
                                    alignment = previewSettings.vertical.effectiveTextAlignment(previewSettings.style).horizontalAlignment(),
                                    iconSize = (homeIconDp.value * 0.8f).coerceIn(24f, 44f).dp,
                                    labelSp = (metrics.listLabelSp * 0.92f).coerceIn(12f, 22f),
                                    showIcons = previewSettings.vertical.showsIcons(previewSettings.style),
                                    labelColor = tokens.homeLabelColor,
                                    onWallpaper = true,
                                    tokens = tokens,
                                )
                            }
                            if (appearance.searchBarPosition == SearchBarPosition.BOTTOM) {
                                PreviewSearchBar(tokens.homeSearchSurface, tokens, listStyle = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Live preview of the App Drawer reflecting layout, columns, opacity, labels, sort, search position, and font. */
@Composable
fun DrawerPreviewCard(
    state: UiState,
    modifier: Modifier = Modifier,
    previewSettings: LauncherSettings = state.settings,
    tokens: StyleTokens = LocalStyleTokens.current,
) {
    val appearance = previewSettings.appearance
    val drawerMetrics = previewSettings.drawerMetrics(320f)
    val drawerIconDp = (drawerMetrics.iconDp * 0.78f).coerceIn(22f, 54f).dp
    val labelSp = (drawerMetrics.gridLabelSp * 0.92f).coerceIn(9f, 17f)
    val sorted = DrawerApps.sort(state.apps, previewSettings.drawer.sort, state.launchCounts)
    val gridCount = drawerMetrics.columns
    val sample = sorted.take(gridCount)
    val wallpaper = Brush.linearGradient(
        if (tokens.dark) listOf(Color(0xFF123B52), Color(0xFF3A1F5C), Color(0xFF0E1B3A))
        else listOf(Color(0xFFBFE3F5), Color(0xFFE8D2F7), Color(0xFFCFE0FA)),
    )
    val canvasCorner = minOf(tokens.settingsCardCorner, 18.dp)
    val canvasShape = RoundedCornerShape(canvasCorner)

    SettingsCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewPillBadge(stringResource(R.string.appearance_preview_title), tokens)
                Text(
                    stringResource(R.string.preview_drawer),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .clip(canvasShape)
                    .background(wallpaper)
                    .background(tokens.drawerSheet)
                    .border(1.dp, tokens.dividerColor, canvasShape)
                    .padding(14.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val isListDrawer = previewSettings.effectiveDrawerLayout == DrawerLayout.LIST
                    if (previewSettings.drawer.searchPosition == DrawerSearchPosition.TOP) {
                        PreviewSearchBar(tokens.homeSearchSurface, tokens, listStyle = isListDrawer)
                    }
                    if (!isListDrawer) {
                        PreviewGridRow(
                            apps = sample,
                            iconSize = drawerIconDp,
                            labelSp = labelSp,
                            showIcons = true,
                            showLabels = appearance.showDrawerLabels,
                            labelColor = tokens.drawerContentColor,
                            onWallpaper = tokens.drawerOnWallpaper,
                            tokens = tokens,
                            fallbackCount = gridCount,
                        )
                    } else {
                        PreviewVerticalList(
                            apps = sorted.take(3),
                            iconSize = (drawerIconDp.value * 0.8f).coerceIn(24f, 44f).dp,
                            labelSp = (drawerMetrics.listLabelSp * 0.92f).coerceIn(12f, 22f),
                            showIcons = if (previewSettings.layoutMode == LayoutMode.VERTICAL) previewSettings.vertical.showsIcons(previewSettings.style) else true,
                            labelColor = tokens.drawerContentColor,
                            onWallpaper = tokens.drawerOnWallpaper,
                            tokens = tokens,
                        )
                    }
                    if (previewSettings.drawer.searchPosition == DrawerSearchPosition.BOTTOM) {
                        PreviewSearchBar(tokens.homeSearchSurface, tokens, listStyle = isListDrawer)
                    }
                }
            }
        }
    }
}

/** Live icons & labels preview comparing Home (on wallpaper) and App Drawer (on sheet surface). */
@Composable
fun IconsPreviewCard(
    state: UiState,
    modifier: Modifier = Modifier,
    previewSettings: LauncherSettings = state.settings,
    tokens: StyleTokens = LocalStyleTokens.current,
) {
    val appearance = previewSettings.appearance
    val homeMetrics = previewSettings.metrics(320f)
    val drawerMetrics = previewSettings.copy(iconScale = appearance.drawerIconScale).metrics(320f)
    val homeIconDp = (homeMetrics.iconDp * 0.78f).coerceIn(28f, 54f).dp
    val drawerIconDp = (drawerMetrics.iconDp * 0.78f).coerceIn(28f, 54f).dp
    val labelSp = (homeMetrics.gridLabelSp * 0.92f).coerceIn(9.5f, 17f)
    val homeApps = state.resolve(previewSettings.grid.pinned).take(4).ifEmpty { state.apps.take(4) }
    val drawerApps = state.apps.take(4)
    val wallpaper = Brush.linearGradient(
        if (tokens.dark) listOf(Color(0xFF123B52), Color(0xFF3A1F5C), Color(0xFF0E1B3A))
        else listOf(Color(0xFFBFE3F5), Color(0xFFE8D2F7), Color(0xFFCFE0FA)),
    )
    val dimColor = if (tokens.dark) Color.Black else Color.White
    val canvasCorner = minOf(tokens.settingsCardCorner, 18.dp)
    val canvasShape = RoundedCornerShape(canvasCorner)

    SettingsCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreviewPillBadge(stringResource(R.string.appearance_preview_title), tokens)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .clip(canvasShape)
                    .background(wallpaper)
                    .background(Brush.verticalGradient(listOf(tokens.scrimTop, tokens.scrimBottom)))
                    .background(dimColor.copy(alpha = previewSettings.wallpaperDim))
                    .border(1.dp, tokens.dividerColor, canvasShape)
                    .padding(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.preview_home),
                        style = previewTextStyle(tokens, tokens.homeLabelColor.copy(alpha = 0.78f), onWallpaper = true, fontSizeSp = 11f),
                    )
                    PreviewGridRow(
                        apps = homeApps,
                        iconSize = homeIconDp,
                        labelSp = labelSp,
                        showIcons = !appearance.homeTextOnly,
                        showLabels = previewSettings.grid.showLabels || appearance.homeTextOnly,
                        labelColor = tokens.homeLabelColor,
                        onWallpaper = true,
                        tokens = tokens,
                        sampleNotificationDot = appearance.showNotificationDots,
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .clip(canvasShape)
                    .background(tokens.sheet)
                    .border(1.dp, tokens.dividerColor, canvasShape)
                    .padding(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.preview_drawer),
                        style = previewTextStyle(tokens, tokens.colorScheme.onSurfaceVariant, onWallpaper = false, fontSizeSp = 11f),
                    )
                    PreviewGridRow(
                        apps = drawerApps,
                        iconSize = drawerIconDp,
                        labelSp = labelSp,
                        showIcons = true,
                        showLabels = appearance.showDrawerLabels,
                        labelColor = tokens.colorScheme.onSurface,
                        onWallpaper = false,
                        tokens = tokens,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewPillBadge(text: String, tokens: StyleTokens) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.iconBadgeContainer)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.iconBadgeContent,
        )
    }
}

@Composable
private fun PreviewGridRow(
    apps: List<AppEntry>,
    iconSize: Dp,
    labelSp: Float,
    showIcons: Boolean,
    showLabels: Boolean,
    labelColor: Color,
    onWallpaper: Boolean,
    tokens: StyleTokens,
    fallbackCount: Int = previewFallbackColors.size,
    slotCount: Int = apps.size,
    sampleNotificationDot: Boolean = false,
) {
    val textOnly = !showIcons
    val effectiveLabelSp = if (textOnly) labelSp * 1.15f else labelSp
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = if (textOnly) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (apps.isNotEmpty()) {
            apps.forEachIndexed { idx, app ->
                Column(
                    Modifier
                        .weight(1f)
                        .let { if (textOnly) it.heightIn(min = 38.dp) else it }
                        .padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (textOnly) Arrangement.Center else Arrangement.spacedBy(5.dp),
                ) {
                    if (showIcons) {
                        AppIcon(
                            app = app,
                            size = iconSize,
                            tokens = tokens,
                            showNotificationDot = sampleNotificationDot && idx == 0,
                            notificationCountOverride = if (sampleNotificationDot && idx == 0) 3 else 0,
                        )
                    }
                    if (showLabels) {
                        Text(
                            app.label,
                            style = previewTextStyle(tokens, labelColor, onWallpaper, fontSizeSp = effectiveLabelSp),
                            maxLines = if (textOnly) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            repeat((slotCount - apps.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        } else {
            repeat(fallbackCount) { idx ->
                val color = previewFallbackColors[idx % previewFallbackColors.size]
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (showIcons) {
                        Box(
                            Modifier
                                .size(iconSize)
                                .clip(tokens.iconShape.composeShape())
                                .background(color),
                        )
                    }
                    if (showLabels) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.7f)
                                .heightIn(min = 8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(labelColor.copy(alpha = 0.72f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewDock(
    apps: List<AppEntry>,
    fallbackCount: Int,
    iconSize: Dp,
    labelSp: Float,
    showLabels: Boolean,
    surface: SurfaceToken,
    tokens: StyleTokens,
) {
    val verticalPad = if (surface.hasBackground) 10.dp else 4.dp
    Box(
        Modifier
            .fillMaxWidth()
            .homeSurface(surface, blur = false)
            .padding(vertical = verticalPad),
    ) {
        PreviewGridRow(
            apps = apps,
            iconSize = iconSize,
            labelSp = labelSp,
            showIcons = true,
            showLabels = showLabels,
            labelColor = surface.content,
            onWallpaper = surface.onWallpaper,
            tokens = tokens,
            fallbackCount = fallbackCount,
        )
    }
}

@Composable
private fun PreviewVerticalList(
    apps: List<AppEntry>,
    iconSize: Dp,
    labelSp: Float,
    showIcons: Boolean,
    labelColor: Color,
    onWallpaper: Boolean,
    tokens: StyleTokens,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (apps.isNotEmpty()) {
            apps.forEach { app ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, alignment),
                ) {
                    if (showIcons) AppIcon(app, iconSize, tokens = tokens, showNotificationDot = false)
                    Text(
                        app.label,
                        style = previewTextStyle(tokens, labelColor, onWallpaper, fontSizeSp = labelSp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            repeat(3) { i ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, alignment),
                ) {
                    if (showIcons) {
                        Box(
                            Modifier
                                .size(iconSize)
                                .clip(tokens.iconShape.composeShape())
                                .background(previewFallbackColors[i % previewFallbackColors.size]),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(0.45f)
                            .heightIn(min = 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(labelColor.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewSearchBar(
    surface: SurfaceToken,
    tokens: StyleTokens,
    listStyle: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .homeSurface(surface, blur = false)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = surface.content.copy(alpha = 0.82f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.search_apps),
            style = previewTextStyle(tokens, surface.content.copy(alpha = 0.78f), surface.onWallpaper, fontSizeSp = 14f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (listStyle) MicIcon else Icons.Filled.KeyboardArrowUp,
            contentDescription = null,
            tint = surface.content.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun previewTextStyle(
    tokens: StyleTokens,
    color: Color,
    onWallpaper: Boolean,
    fontSizeSp: Float,
): TextStyle {
    val base = TextStyle(
        fontSize = fontSizeSp.sp,
        fontWeight = tokens.labelWeight,
        fontFamily = tokens.fontFamily,
        color = color,
    )
    return if (onWallpaper && tokens.labelShadow && color.luminance() > 0.35f) {
        base.copy(shadow = Shadow(Color(0x99000000), Offset(0f, 1.5f), 5f))
    } else {
        base
    }
}
