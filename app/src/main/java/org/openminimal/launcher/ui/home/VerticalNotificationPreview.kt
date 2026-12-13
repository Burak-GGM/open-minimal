package org.openminimal.launcher.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppNotificationPreviews
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.components.LocalNotificationPreviews
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.notificationAgeLabel
import org.openminimal.launcher.ui.components.rememberMinuteClock
import org.openminimal.launcher.ui.components.swipeToDismissNotification
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * Niagara's line under a favorite: the newest notification's sender and text, its age and a quiet `+N`. Tap opens
 * it, a sideways swipe dismisses it, and a long press shows its one-tap actions. It is a sibling of the app row,
 * not part of it, so the row keeps its own tap, hold-to-drag and swipe-to-menu, and [indent] lines it up under
 * the app's name.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VerticalNotificationPreview(
    app: AppEntry,
    previews: AppNotificationPreviews,
    indent: Dp,
    textAlignment: VerticalTextAlignment,
    modifier: Modifier = Modifier,
) {
    val config = LocalNotificationPreviews.current
    val tokens = LocalStyleTokens.current
    val reduceMotion = LocalReduceMotion.current
    val preview = previews.newest
    val now = rememberMinuteClock()
    val age = notificationAgeLabel(preview.postTime, now)
    val more = previews.more
    val moreLabel = if (more > 0) stringResource(R.string.notification_more, more) else null
    val dismissLabel = stringResource(R.string.notification_preview_dismiss)
    val actionsLabel = stringResource(R.string.notification_preview_show_actions)
    val description = stringResource(
        R.string.notification_preview_description,
        listOf(preview.title, preview.text).filter { it.isNotBlank() }.joinToString(", "),
        age,
    )
    val base = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = tokens.fontFamily)
    val color = tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.78f)
    val quiet = tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.56f)
    val line = buildAnnotatedString {
        if (preview.title.isNotBlank()) {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(preview.title) }
            if (preview.text.isNotBlank()) append(" · ")
        }
        append(preview.text)
    }
    key(preview.key) {
        var showActions by rememberSaveable { mutableStateOf(false) }
        val launch = rememberLaunchAnchor()
        val dismiss = if (preview.isClearable) ({ config.dismiss(preview) }) else null
        Column(
            modifier
                .fillMaxWidth()
                .padding(start = indent, end = NiagaraMetrics.RowStart)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    customActions = buildList {
                        if (dismiss != null) add(CustomAccessibilityAction(dismissLabel) { dismiss(); true })
                        preview.actions.forEach { action ->
                            add(CustomAccessibilityAction(action.title) { config.runAction(action); true })
                        }
                    }
                },
            horizontalAlignment = textAlignment.horizontalAlignment(),
        ) {
            Row(
                Modifier
                    .then(launch.targetModifier)
                    .heightIn(min = 32.dp)
                    .swipeToDismissNotification(dismiss, reduceMotion)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { config.open(app, preview, launch.capture()) },
                        onLongClick = if (preview.actions.isNotEmpty()) ({ showActions = !showActions }) else null,
                        onLongClickLabel = if (preview.actions.isNotEmpty()) actionsLabel else null,
                    )
                    .wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(NiagaraMetrics.textOnlyAccentColor(tokens, tokens.notificationDotContainer)))
                Text(
                    text = line,
                    style = wallpaperTextStyle(base, color),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = if (moreLabel != null) "$age  $moreLabel" else age,
                    style = wallpaperTextStyle(base.copy(fontSize = 12.sp), quiet),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (showActions && preview.actions.isNotEmpty()) {
                Row(
                    Modifier.padding(top = 2.dp, start = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    preview.actions.forEach { action ->
                        Text(
                            text = action.title,
                            style = wallpaperTextStyle(base.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), color),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clickable(role = Role.Button) {
                                    showActions = false
                                    config.runAction(action)
                                }
                                .wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Start padding that puts the preview under the favorite's name rather than under its icon. */
internal fun verticalPreviewIndent(showIcon: Boolean, iconSize: Dp): Dp =
    if (showIcon) NiagaraMetrics.RowStart + iconSize + NiagaraMetrics.IconGap else NiagaraMetrics.RowStart
