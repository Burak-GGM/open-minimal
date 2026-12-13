package org.openminimal.launcher.ui.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.remember
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.FolderAppearance
import org.openminimal.launcher.data.FolderColor
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.FolderPreviewStyle
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.StyleTokens

/** The folder background's fill for [tokens]: Glass a translucent frosted container, Android a Material 3 tonal one. */
internal fun folderContainerColor(tokens: StyleTokens, color: FolderColor = FolderColor.AUTO): Color = when (color) {
    FolderColor.PRIMARY -> tokens.colorScheme.primaryContainer
    FolderColor.SECONDARY -> tokens.colorScheme.secondaryContainer
    FolderColor.TERTIARY -> tokens.colorScheme.tertiaryContainer
    FolderColor.AUTO -> when (tokens.style) {
        LauncherStyle.ANDROID -> tokens.colorScheme.surfaceContainerHighest.copy(alpha = if (tokens.opaque) 1f else 0.90f)
        LauncherStyle.GLASS, LauncherStyle.MINIMAL, LauncherStyle.VIVID -> tokens.container
    }
}

/**
 * A folder icon as on Pixel Launcher: up to four of its apps laid out by [FolderPreviewLayout] (side by side,
 * a triangle or a square) over a background in [tokens]'s icon shape. The apps are clipped by that background, so
 * none of them shows past its rounded edge, and the outline (Vivid, Glass, opaque Android) is drawn over them.
 */
@Composable
fun FolderIcon(
    apps: ImmutableList<AppEntry>,
    size: Dp,
    modifier: Modifier = Modifier,
    tokens: StyleTokens = LocalStyleTokens.current,
    /** Off for menu headers and overlays; on for the folder as it sits on the home grid and dock. */
    showNotificationDot: Boolean = false,
    notificationDots: NotificationDotConfig = LocalNotificationDots.current,
    appearance: FolderAppearance = FolderAppearance(),
) {
    val shape = tokens.iconShape.composeShape()
    val color = folderContainerColor(tokens, appearance.color)
    val stack = appearance.preview == FolderPreviewStyle.STACK
    // Offsets follow the layout direction, so the left-to-right layout mirrors itself in RTL.
    val items = remember(apps.size, appearance.preview) {
        FolderPreviewLayout.items(apps.size, rtl = false, appearance.preview).map(FolderPreviewLayout::art)
    }
    Box(modifier.size(size)) {
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(color, shape),
        ) {
            items.forEachIndexed { index, art ->
                val frame = if (stack) {
                    Modifier.zIndex(-index.toFloat())
                        .background(color, shape)
                        .border(1.dp, tokens.colorScheme.outlineVariant, shape)
                } else {
                    Modifier
                }
                MiniAppIcon(
                    apps[index], size * art.size,
                    Modifier.offset(size * art.left, size * art.top).then(frame),
                    tokens = tokens,
                )
            }
        }
        val outline = when (tokens.style) {
            LauncherStyle.VIVID -> Modifier.border(maxOf(1.5.dp, tokens.borderWidth), tokens.ringBrush, shape)
            LauncherStyle.ANDROID -> if (tokens.opaque) Modifier.border(tokens.borderWidth, tokens.containerBorder ?: tokens.colorScheme.outlineVariant, shape) else null
            LauncherStyle.GLASS, LauncherStyle.MINIMAL -> tokens.containerBorder?.let { Modifier.border(tokens.borderWidth, it, shape) }
        }
        if (outline != null) Box(Modifier.size(size).then(outline))
        // Pixel Launcher shows a folder's dot when any app inside has one; the count is their sum.
        val unread = rememberFolderNotificationCount(apps, config = notificationDots, enabled = showNotificationDot)
        if (unread > 0) {
            NotificationDotBadge(
                count = unread,
                showCount = notificationDots.showCount,
                iconSize = size,
                tokens = tokens,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/**
 * Launcher3's folder-accept feedback behind an app or folder that a held icon may drop into: a folder
 * background in the icon's shape, hidden behind it at rest, that grows to [FolderPreviewLayout.ACCEPT_SCALE]
 * while [active] and shrinks back away when the icon leaves.
 */
@Composable
fun FolderPreviewRing(
    iconSize: Dp,
    active: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    color: FolderColor = FolderColor.AUTO,
) {
    val tokens = LocalStyleTokens.current
    // Starts at rest even when first composed already active (cells mount the ring on first use), so it grows.
    val accept = remember { Animatable(0f) }
    LaunchedEffect(active, reduceMotion) {
        accept.animateTo(
            if (active) 1f else 0f,
            tween(if (reduceMotion) 0 else FolderPreviewLayout.ACCEPT_MILLIS, easing = FastOutSlowInEasing),
        )
    }
    val shape = tokens.iconShape.composeShape()
    Box(
        modifier
            .size(iconSize)
            .graphicsLayer {
                val progress = accept.value
                val scale = 1f + (FolderPreviewLayout.ACCEPT_SCALE - 1f) * progress
                scaleX = scale
                scaleY = scale
                // At rest it would only peek out from behind icons that do not fill their box.
                alpha = if (progress > 0f) 1f else 0f
            }
            .clip(shape)
            .background(folderContainerColor(tokens, color), shape),
    )
}

/** TalkBack state of a folder whose apps have notifications, e.g. "3 notifications"; null when none or dots are off. */
@Composable
fun folderUnreadStateDescription(apps: ImmutableList<AppEntry>): String? {
    val unread = rememberFolderNotificationCount(apps)
    return if (unread > 0) pluralStringResource(R.plurals.folder_unread_state, unread, unread) else null
}

@Composable
fun GridFolderCell(
    folder: HomeFolder,
    apps: ImmutableList<AppEntry>,
    iconSize: Dp,
    labelSp: Float,
    showLabel: Boolean,
    contentColor: Color,
    onWallpaper: Boolean,
    onClick: () -> Unit,
    actions: MenuActions,
    modifier: Modifier = Modifier,
    drag: AppDrag? = null,
    fillHeight: Boolean = false,
    folderPreview: Boolean = false,
    reduceMotion: Boolean = false,
    labelLines: Int = 2,
    iconModifier: Modifier = Modifier,
) {
    val description = pluralStringResource(R.plurals.folder_content_description, apps.size, folder.name, apps.size)
    val unreadState = folderUnreadStateDescription(apps)
    AppTarget(
        onClick = { onClick() },
        actions = actions,
        modifier = modifier.semantics {
            unreadState?.let { stateDescription = it }
        },
        accessibilityLabel = description,
        headerContent = { FolderMenuHeader(folder, apps) },
        longClickLabel = stringResource(R.string.folder_options_label),
        drag = drag,
    ) {
        GridFolderCellContent(
            folder = folder,
            apps = apps,
            iconSize = iconSize,
            labelSp = labelSp,
            showLabel = showLabel,
            contentColor = contentColor,
            onWallpaper = onWallpaper,
            fillHeight = fillHeight,
            modifier = iconModifier,
            folderPreview = folderPreview,
            reduceMotion = reduceMotion,
            labelLines = labelLines,
        )
    }
}

@Composable
fun GridFolderCellContent(
    folder: HomeFolder,
    apps: ImmutableList<AppEntry>,
    iconSize: Dp,
    labelSp: Float,
    showLabel: Boolean,
    contentColor: Color,
    onWallpaper: Boolean,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    folderPreview: Boolean = false,
    reduceMotion: Boolean = false,
    labelLines: Int = 2,
) {
    val tokens = LocalStyleTokens.current
    val base = TextStyle(fontSize = labelSp.sp, fontWeight = tokens.labelWeight, textAlign = TextAlign.Center, lineHeight = (labelSp * 1.2f).sp)
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
            .padding(vertical = if (fillHeight && labelLines == 1) 2.dp else 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (fillHeight) Arrangement.Center else Arrangement.Top,
    ) {
        val textOnly = tokens.homeTextOnly && onWallpaper && folder.appearance.label != FolderLabel.HIDE
        if (!textOnly) {
            val ringUsed = remember { booleanArrayOf(false) }
            if (folderPreview) ringUsed[0] = true
            Box(modifier, contentAlignment = Alignment.Center) {
                if (ringUsed[0]) {
                    FolderPreviewRing(iconSize, active = folderPreview, reduceMotion = reduceMotion, color = folder.appearance.color)
                }
                FolderIcon(apps, iconSize, showNotificationDot = true, appearance = folder.appearance)
            }
        }
        if (folder.appearance.label.isVisible(showLabel || textOnly)) {
            Text(
                text = folder.name,
                style = if (onWallpaper) wallpaperTextStyle(base, contentColor) else base.copy(color = contentColor),
                maxLines = labelLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = if (onWallpaper && tokens.labelBacking != null) 4.dp else 6.dp)
                    .let { m -> if (onWallpaper) m.wallpaperLabelPill() else m },
            )
        }
    }
}

@Composable
fun FolderMenuHeader(folder: HomeFolder, apps: ImmutableList<AppEntry>) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderIcon(apps, 28.dp, appearance = folder.appearance)
        Column(Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = pluralStringResource(R.plurals.folder_app_count, apps.size, apps.size),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
