package org.openminimal.launcher.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.MediaCardRules
import org.openminimal.launcher.system.ActiveMedia
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberActiveMedia
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface

/**
 * The card's place in the Vertical header: listens only while the switch and notification access allow it, and
 * drops the card while Focus hides the media app (the card would otherwise name an app the user blocked).
 */
@Composable
internal fun VerticalMediaSlot(state: UiState, vm: LauncherViewModel, modifier: Modifier = Modifier) {
    val enabled = MediaCardRules.enabled(state.settings.vertical.showMedia, vm.hasNotificationAccess)
    val media by rememberActiveMedia(enabled)
    if (!enabled) return
    val context = LocalContext.current
    // focusActive is what flips at a schedule boundary, so reading it here recomposes the card then.
    val shown = media
    val hidden = org.openminimal.launcher.ui.widgets.LocalMediaCardEnvironment.current?.hiddenPlayers.orEmpty()
    if (shown?.info?.packageName in hidden) return
    if (shown != null && state.focusActive &&
        MediaCardRules.hiddenByFocus(state.settings.focus, shown.info.packageName, System.currentTimeMillis())
    ) return
    val packageName = shown?.info?.packageName
    val app = remember(state.apps, packageName) {
        packageName?.let { pkg -> state.apps.firstOrNull { it.packageName == pkg && it.profileSerial == null } }
    }
    VerticalMediaCard(
        media = shown,
        app = app,
        onOpen = { playing, source ->
            if (!vm.openMedia(playing, source)) Toast.makeText(context, R.string.error_cannot_open_app, Toast.LENGTH_SHORT).show()
        },
        modifier = modifier,
    )
}

/**
 * Niagara's automatic media card under the Vertical clock: cover (or the app's icon), title and artist, and the
 * transport buttons the session actually supports. It exists only while [media] is non-null, so a silent home
 * is exactly as clean as before; with Reduce motion it appears without animating.
 *
 * Styling follows the tokens: plain text on the wallpaper in Minimal, a tonal container in Android and Glass,
 * the accented container in Vivid. TalkBack reads the card as one "Now playing" statement, with the buttons
 * (and the open action) reachable as their own labelled actions.
 */
@Composable
internal fun VerticalMediaCard(
    media: ActiveMedia?,
    app: AppEntry?,
    onOpen: (ActiveMedia, AppLaunchSource?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        if (media != null) MediaCardContent(media, app, onOpen, modifier)
    } else {
        // The last card is kept while it animates out, so the exit does not collapse to an empty frame.
        val shown = remember { arrayOfNulls<ActiveMedia>(1) }
        if (media != null) SideEffect { shown[0] = media }
        val displayed = media ?: shown[0]
        AnimatedVisibility(
            visible = media != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            displayed?.let { MediaCardContent(it, app, onOpen, modifier) }
        }
    }
}

@Composable
private fun MediaCardContent(
    media: ActiveMedia,
    app: AppEntry?,
    onOpen: (ActiveMedia, AppLaunchSource?) -> Unit,
    modifier: Modifier,
) {
    val tokens = LocalStyleTokens.current
    val info = media.info
    val launch = rememberLaunchAnchor()
    val fontScale = LocalDensity.current.fontScale

    val surface = mediaSurface()
    val content = surface.content
    val cardCorner = surface.corner
    val title = wallpaperTextStyleIf(
        surface.onWallpaper,
        TextStyle(fontSize = 15.sp, fontWeight = tokens.clockWeight, fontFamily = tokens.fontFamily),
        content,
    )
    val artist = wallpaperTextStyleIf(
        surface.onWallpaper,
        TextStyle(fontSize = 13.sp, fontWeight = tokens.labelWeight, fontFamily = tokens.fontFamily),
        content.copy(alpha = if (tokens.contrastBoost) 1f else 0.78f),
    )

    val label = info.artist?.let { stringResource(R.string.media_card_now_playing, info.title, it) }
        ?: stringResource(R.string.media_card_now_playing_no_artist, info.title)
    val openLabel = stringResource(R.string.media_card_open, app?.label ?: info.title)
    val playLabel = stringResource(if (info.playing) R.string.media_card_pause else R.string.media_card_play)
    val previousLabel = stringResource(R.string.media_card_previous)
    val nextLabel = stringResource(R.string.media_card_next)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(start = NiagaraMetrics.RowStart, end = 12.dp, top = 6.dp, bottom = 6.dp),
    ) {
        // Keep everything on one sleek horizontal row on normal phone widths; stack only on narrow screens or large fonts.
        val stacked = maxWidth < 256.dp || fontScale > 1.3f
        Column(
            Modifier
                .fillMaxWidth()
                .let { m ->
                    if (surface.hasBackground) m.homeSurface(surface, corner = cardCorner)
                    else m.wallpaperLabelPill(horizontalPadding = 10.dp, verticalPadding = 4.dp, corner = 14.dp)
                },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(end = if (stacked) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .then(launch.targetModifier)
                        .clickable(role = Role.Button, onClickLabel = openLabel) { onOpen(media, launch.capture()) }
                        // TalkBack reads the title and artist as one "Now playing" statement, not as loose texts.
                        .clearAndSetSemantics { contentDescription = label }
                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Cover(media, app, Modifier.then(launch.contentModifier))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(info.title, style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        info.artist?.let { Text(it, style = artist, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                if (!stacked) Controls(media, content, playLabel, previousLabel, nextLabel)
            }
            if (stacked) {
                Row(Modifier.align(Alignment.End).padding(end = 6.dp, bottom = 4.dp)) {
                    Controls(media, content, playLabel, previousLabel, nextLabel)
                }
            }
        }
    }
}

/** Cover art when the session has one, else the app's icon; the icon also marks which app is playing. */
@Composable
private fun Cover(media: ActiveMedia, app: AppEntry?, modifier: Modifier) {
    Box(modifier.size(COVER_SIZE), contentAlignment = Alignment.Center) {
        val art = media.art
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(COVER_SIZE).clip(RoundedCornerShape(10.dp)),
            )
            if (app != null) {
                AppIcon(app, 18.dp, Modifier.align(Alignment.BottomEnd), showNotificationDot = false)
            }
        } else if (app != null) {
            AppIcon(app, COVER_SIZE, showNotificationDot = false)
        }
    }
}

@Composable
private fun Controls(media: ActiveMedia, tint: Color, playLabel: String, previousLabel: String, nextLabel: String) {
    val info = media.info
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (info.canPrevious) MediaButton(MediaIcons.Previous, previousLabel, tint) { media.previous() }
        if (info.canPlayPause) MediaButton(if (info.playing) MediaIcons.Pause else MediaIcons.Play, playLabel, tint) { media.playPause() }
        if (info.canNext) MediaButton(MediaIcons.Next, nextLabel, tint) { media.next() }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

private val COVER_SIZE = 44.dp

/** Gives each LauncherStyle its own unmistakable media card identity (Minimal / Android / Glass / Vivid). */
@Composable
private fun mediaSurface(): SurfaceToken {
    val tokens = LocalStyleTokens.current
    val cs = tokens.colorScheme
    return when {
        tokens.contrastBoost -> SurfaceToken(
            container = tokens.container,
            content = tokens.onContainer,
            border = tokens.containerBorder,
            corner = tokens.containerCorner.coerceIn(10.dp, 24.dp),
            onWallpaper = false,
        )
        tokens.style == LauncherStyle.MINIMAL -> SurfaceToken(
            container = Color.Transparent,
            content = tokens.onWallpaper,
            border = tokens.onWallpaper.copy(alpha = 0.24f),
            corner = 8.dp,
            onWallpaper = true,
        )
        tokens.style == LauncherStyle.ANDROID -> SurfaceToken(
            container = cs.surfaceContainerHigh.copy(alpha = if (tokens.opaque) 1f else 0.88f),
            content = cs.onSurface,
            border = null,
            corner = 24.dp,
            onWallpaper = false,
        )
        tokens.style == LauncherStyle.GLASS -> SurfaceToken(
            container = tokens.container,
            content = if (tokens.opaque) tokens.onContainer else tokens.onWallpaper,
            border = tokens.containerBorder,
            corner = 24.dp,
            onWallpaper = !tokens.opaque,
        )
        else -> SurfaceToken( // VIVID
            container = tokens.highlightCardContainer,
            content = tokens.onHighlightCard,
            border = tokens.highlightCardBorder,
            corner = 22.dp,
            onWallpaper = false,
        )
    }
}

@Composable
private fun wallpaperTextStyleIf(onWallpaper: Boolean, style: TextStyle, color: Color): TextStyle =
    if (onWallpaper) wallpaperTextStyle(style, color) else style.copy(color = color)

/** Filled transport glyphs (Material path data); the extended icon set is not a dependency. */
internal object MediaIcons {
    val Play = glyph("MediaPlay", "M8,5v14l11,-7z")
    val Pause = glyph("MediaPause", "M6,19h4V5H6v14zM14,5v14h4V5h-4z")
    val Next = glyph("MediaNext", "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z")
    val Previous = glyph("MediaPrevious", "M6,6h2v12H6zM9.5,12l8.5,6V6z")

    private fun glyph(name: String, pathData: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
        }.build()
}
