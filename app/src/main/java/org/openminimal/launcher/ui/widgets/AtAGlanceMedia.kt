package org.openminimal.launcher.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.FocusSettings
import org.openminimal.launcher.data.MediaCardRules
import org.openminimal.launcher.system.ActiveMedia
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberActiveMedia
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.home.MediaIcons
import org.openminimal.launcher.widget.AtAGlanceSettings

/**
 * What the media card needs from the app shell: whether notification access is granted, Focus, and how to open the
 * player. The Classic widgets are built deep inside the grid, so this travels as a local instead of a parameter chain.
 */
internal class MediaCardEnvironment(
    val hasNotificationAccess: Boolean,
    val focus: FocusSettings,
    val focusActive: Boolean,
    val hiddenPlayers: Set<String>,
    val open: (ActiveMedia, AppLaunchSource?) -> Unit,
)

internal val LocalMediaCardEnvironment = compositionLocalOf<MediaCardEnvironment?> { null }

/** The active media for At a Glance, or null when switched off, not permitted, or hidden by Focus. */
@Composable
internal fun rememberGlanceMedia(settings: AtAGlanceSettings): ActiveMedia? {
    val env = LocalMediaCardEnvironment.current
    val enabled = env != null && MediaCardRules.enabled(settings.showMedia, env.hasNotificationAccess)
    val raw by rememberActiveMedia(enabled)
    if (!enabled) return null
    return raw?.takeUnless {
        it.info.packageName in env.hiddenPlayers ||
            env.focusActive && MediaCardRules.hiddenByFocus(env.focus, it.info.packageName, System.currentTimeMillis())
    }
}

/** "♪ Title · Artist": one line, read by TalkBack as the same "Now playing" sentence as the Vertical card. */
@Composable
internal fun GlanceMediaLine(media: ActiveMedia, style: TextStyle, modifier: Modifier = Modifier) {
    val env = LocalMediaCardEnvironment.current
    val launch = rememberLaunchAnchor()
    val info = media.info
    val text = listOfNotNull(info.title, info.artist).joinToString(" · ")
    val label = info.artist?.let { stringResource(R.string.media_card_now_playing, info.title, it) }
        ?: stringResource(R.string.media_card_now_playing_no_artist, info.title)
    Text(
        text = "♪ $text",
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .heightIn(min = 24.dp)
            .then(launch.targetModifier)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.media_card_open, info.title)) {
                env?.open?.invoke(media, launch.capture())
            }
            .clearAndSetSemantics { contentDescription = label },
    )
}

/** Play/pause at the widget's end edge; a 48 dp target that sits beside the text, not in a third row. */
@Composable
internal fun GlanceMediaButton(media: ActiveMedia, tint: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val playing = media.info.playing
    IconButton(onClick = { media.playPause() }, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(
            imageVector = if (playing) MediaIcons.Pause else MediaIcons.Play,
            contentDescription = stringResource(if (playing) R.string.media_card_pause else R.string.media_card_play),
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}
