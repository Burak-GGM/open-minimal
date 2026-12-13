package org.openminimal.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.data.HomeBar
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.data.ResolvedIconTreatment
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.StockHome
import org.openminimal.launcher.data.effectiveDockMaxIcons
import org.openminimal.launcher.data.metrics
import org.openminimal.launcher.ui.home.CLASSIC_DOCK_PAGE_GAP_DP
import org.openminimal.launcher.ui.home.CLASSIC_DOCK_SEARCH_BOTTOM_INSET_DP
import org.openminimal.launcher.ui.home.CLASSIC_DOCK_SEARCH_GAP_DP
import org.openminimal.launcher.ui.home.CLASSIC_PAGE_INDICATOR_HEIGHT_DP
import org.openminimal.launcher.ui.home.VerticalClockPreview
import org.openminimal.launcher.ui.home.classicDockIconDp
import org.openminimal.launcher.ui.theme.IconTile
import org.openminimal.launcher.ui.theme.StyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface

private val sampleColors = listOf(
    Color(0xFF4F8CFF), Color(0xFFFF7A59), Color(0xFF34C48B), Color(0xFFFFC145),
    Color(0xFFB36BFF), Color(0xFF2EC4D6), Color(0xFFFF5C93), Color(0xFF8A94A6),
)

/**
 * A miniature, non-interactive home screen drawn with a style's tokens. Used by onboarding and
 * settings so layout and style previews are honest about what they will look like.
 */
@Composable
fun MiniHome(
    mode: LayoutMode,
    tokens: StyleTokens,
    modifier: Modifier = Modifier,
    settings: LauncherSettings = LauncherSettings(),
) {
    val appearance = settings.appearance
    val verticalClock = settings.vertical.clock
    // Abstract backdrops only. The setup previews never read the user's wallpaper.
    val wallpaper = remember(tokens.dark, tokens.style) {
        val dark = tokens.dark
        Brush.linearGradient(when (tokens.style) {
            LauncherStyle.MINIMAL -> if (dark) listOf(Color(0xFF282828), Color(0xFF101010))
                else listOf(Color(0xFFFAFAFA), Color(0xFFDDDDDD))
            LauncherStyle.ANDROID -> if (dark) listOf(Color(0xFF13494A), Color(0xFF18283F))
                else listOf(Color(0xFFC5EFE1), Color(0xFFBCD7FF))
            LauncherStyle.GLASS -> if (dark) listOf(Color(0xFF122454), Color(0xFF573881), Color(0xFF073047))
                else listOf(Color(0xFFA8CCFF), Color(0xFFE0C9FF), Color(0xFFA2F0EA))
            LauncherStyle.VIVID -> if (dark) listOf(Color(0xFF762557), Color(0xFF491885), Color(0xFF242961))
                else listOf(Color(0xFFFFDC98), Color(0xFFFFB8CC), Color(0xFFCCB7FF))
        })
    }
    val frame = RoundedCornerShape(14.dp)
    val density = LocalDensity.current
    var previewWidthDp by remember { mutableFloatStateOf(100f) }
    Box(
        modifier
            .clearAndSetSemantics {}
            .aspectRatio(0.56f)
            .onSizeChanged { size -> previewWidthDp = with(density) { size.width.toDp().value } }
            .clip(frame)
            .background(wallpaper)
            .border(1.dp, tokens.colorScheme.outlineVariant, frame),
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tokens.scrimTop, tokens.scrimBottom))))
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            if (mode == LayoutMode.GRID) {
                val simulatedGridWidth = 370f
                val scale = (previewWidthDp - 16f).coerceAtLeast(1f) / simulatedGridWidth
                val metrics = settings.metrics(simulatedGridWidth)
                val dockCount = settings.grid.dock.size.takeIf { it > 0 }
                    ?.coerceAtMost(settings.effectiveDockMaxIcons())
                    ?: minOf(StockHome.DOCK_SIZE, settings.effectiveDockMaxIcons())
                val iconDp = classicDockIconDp(metrics.iconDp, appearance.dockIconScale, simulatedGridWidth / dockCount)
                val renderBar: @Composable (HomeBar) -> Unit = { bar ->
                    MiniHomeBar(bar, tokens, settings, scale, dockCount, iconDp)
                }
                val topBars = appearance.topHomeBars()
                val bottomBars = appearance.bottomHomeBars()
                if (topBars.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                } else {
                    topBars.forEach { bar ->
                        renderBar(bar)
                        Spacer(Modifier.height((8f * scale).dp))
                    }
                }
                repeat(3) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = (18f * scale).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(metrics.columns) { col ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (appearance.homeTextOnly) {
                                    Box(
                                        Modifier
                                            .width((56f * scale).dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(tokens.homeLabelColor.copy(alpha = 0.8f)),
                                    )
                                } else {
                                    val color = sampleColors[(row * metrics.columns + col) % sampleColors.size]
                                    MiniIcon(tokens, color, size = (metrics.iconDp * scale).dp)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (HomeBar.DOCK in bottomBars) {
                    ClassicPageDotsPreview(tokens.onWallpaper, scale)
                    Spacer(Modifier.height((CLASSIC_DOCK_PAGE_GAP_DP * scale).dp))
                }
                bottomBars.forEachIndexed { index, bar ->
                    if (index > 0) Spacer(Modifier.height((CLASSIC_DOCK_SEARCH_GAP_DP * scale).dp))
                    renderBar(bar)
                }
                if (bottomBars.size == 2) Spacer(Modifier.height((CLASSIC_DOCK_SEARCH_BOTTOM_INSET_DP * scale).dp))
            } else {
                if (appearance.searchBarPosition == SearchBarPosition.TOP) {
                    MiniSurfaceBar(tokens.homeSearchSurface, Modifier.fillMaxWidth().height(12.dp))
                    Spacer(Modifier.height(6.dp))
                }
                VerticalClockPreview(verticalClock, tokens, scale = 0.28f, modifier = Modifier.padding(bottom = 4.dp))
                if (settings.vertical.listPosition != ListPosition.TOP) Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(if (verticalClock.visible) 3 else 5) { i ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (settings.vertical.showsIcons(tokens.style)) MiniIcon(tokens, sampleColors[i], size = 14.dp)
                                Box(Modifier.width((26 + (i * 7) % 20).dp).height(4.dp).clip(CircleShape).background(tokens.homeLabelColor.copy(alpha = 0.75f)))
                            }
                        }
                    }
                    Column(Modifier.padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(7) { Box(Modifier.size(width = 4.dp, height = 3.dp).clip(CircleShape).background(tokens.onWallpaper.copy(alpha = 0.55f))) }
                    }
                }
                if (settings.vertical.listPosition != ListPosition.BOTTOM) Spacer(Modifier.weight(1f))
                if (appearance.searchBarPosition == SearchBarPosition.BOTTOM) {
                    Spacer(Modifier.height(8.dp))
                    MiniSurfaceBar(tokens.homeSearchSurface, Modifier.fillMaxWidth().height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun MiniHomeBar(
    bar: HomeBar,
    tokens: StyleTokens,
    settings: LauncherSettings,
    scale: Float,
    dockCount: Int,
    dockIconDp: Float,
) {
    val appearance = settings.appearance
    when (bar) {
        HomeBar.DOCK -> MiniSurfaceBar(
            surface = tokens.homeDockSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(((dockIconDp + if (appearance.showDockLabels) 24f else 8f) * scale).dp),
        ) {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(dockCount) { i ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy((4f * scale).dp),
                    ) {
                        MiniIcon(tokens, sampleColors[(i + 4) % sampleColors.size], size = (dockIconDp * scale).dp)
                        if (appearance.showDockLabels) {
                            Box(
                                Modifier
                                    .width((40f * scale).dp)
                                    .height((6f * scale).dp)
                                    .clip(CircleShape)
                                    .background(tokens.homeDockSurface.content.copy(alpha = 0.72f)),
                            )
                        }
                    }
                }
            }
        }
        HomeBar.SEARCH -> MiniSurfaceBar(tokens.homeSearchSurface, Modifier.fillMaxWidth().height((52f * scale).dp))
    }
}

@Composable
private fun MiniIcon(tokens: StyleTokens, color: Color, size: Dp) {
    val shape = tokens.iconShape.composeShape()
    if (tokens.iconTreatment == ResolvedIconTreatment.MONOCHROME) {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(tokens.monochromeIconBackground, shape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(size * 0.44f)
                    .clip(CircleShape)
                    .background(tokens.monochromeIconForeground),
            )
        }
        return
    }
    var modifier = Modifier.size(size).clip(shape)
    modifier = when (tokens.iconTile) {
        IconTile.NONE -> modifier.background(color)
        IconTile.GLASS -> modifier.background(tokens.container).padding(2.dp).background(color, shape)
        IconTile.RING -> modifier.border(1.5.dp, tokens.ringBrush, shape).padding(2.5.dp).background(color, shape)
    }
    Box(modifier)
}

@Composable
internal fun ClassicPageDotsPreview(color: Color, scale: Float) {
    Row(
        Modifier.fillMaxWidth().height((CLASSIC_PAGE_INDICATOR_HEIGHT_DP * scale).dp),
        horizontalArrangement = Arrangement.spacedBy((8f * scale).dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size((8f * scale).dp).background(color, CircleShape))
        Box(Modifier.size((6f * scale).dp).background(color.copy(alpha = 0.5f), CircleShape))
    }
}

@Composable
private fun MiniSurfaceBar(surface: SurfaceToken, modifier: Modifier, content: @Composable () -> Unit = {}) {
    val corner = minOf(surface.corner, 12.dp)
    Box(
        modifier
            .homeSurface(surface, corner, blur = false)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) { content() }
}
