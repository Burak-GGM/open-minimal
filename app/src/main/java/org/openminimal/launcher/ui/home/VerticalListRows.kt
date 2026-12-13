package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.MenuActions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.AppDrag
import org.openminimal.launcher.ui.components.AppTarget
import org.openminimal.launcher.ui.components.LocalNotificationDots
import org.openminimal.launcher.ui.components.rememberNotificationCount
import org.openminimal.launcher.ui.components.rememberNotificationPreviews
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.StyleTokens

/** Visual role of a row on the vertical home, driving the icons-off typographic hierarchy. */
internal enum class NiagaraRowRole { FAVORITE, FOLDER_APP, BROWSE }

/** Resolved typography for a Vertical app or folder label. Pure so it can be unit-tested. */
internal data class NiagaraLabelSpec(
    val fontSizeSp: Float,
    val lineHeightSp: Float,
    val fontWeight: FontWeight,
    val letterSpacingSp: Float?,
)

/**
 * Sizes of the Niagara-style list, in one place so the favorites and the A-Z list stay in proportion.
 * Text is large and light, rows are airy, and icons stay small so the names carry the screen.
 */
internal object NiagaraMetrics {
    /** Favorite names, relative to the list label size from settings (icons-on). */
    const val FAVORITE_TEXT_FACTOR = 1.5f

    /** A-Z names are one step smaller so a whole letter group is readable at a glance (icons-on). */
    const val BROWSE_TEXT_FACTOR = 1.25f

    /** Text-only favorites carry the whole screen: slightly larger hero scale than icons-on. */
    const val TEXT_ONLY_FAVORITE_FACTOR = 1.625f

    /** Text-only expanded folder members sit clearly one step below their folder heading. */
    const val TEXT_ONLY_FOLDER_APP_FACTOR = 0.82f

    /** Text-only A-Z names step down cleanly from favorites so alphabetical scanning stays brisk. */
    const val TEXT_ONLY_BROWSE_FACTOR = 1.1875f

    /** Icon edge relative to the base icon size, so the Icon size setting still scales it. */
    const val ICON_FACTOR = 0.52f

    /** Extra air between favorite rows, relative to the density's row padding. */
    const val FAVORITE_PADDING_FACTOR = 1.1f

    /** Accessible minimum row pitch; text-only favorites use a slightly taller uniform pitch. */
    const val ROW_MIN_HEIGHT_DP = 48f
    const val TEXT_ONLY_FAVORITE_MIN_HEIGHT_DP = 52f

    val RowStart = 16.dp
    val IconGap = 16.dp

    fun labelSp(baseListLabelSp: Float, role: NiagaraRowRole, showIcons: Boolean): Float =
        if (showIcons) {
            when (role) {
                NiagaraRowRole.FAVORITE -> baseListLabelSp * FAVORITE_TEXT_FACTOR
                NiagaraRowRole.FOLDER_APP -> baseListLabelSp * FAVORITE_TEXT_FACTOR * FOLDER_APP_TEXT_FACTOR
                NiagaraRowRole.BROWSE -> baseListLabelSp * BROWSE_TEXT_FACTOR
            }
        } else {
            when (role) {
                NiagaraRowRole.FAVORITE -> baseListLabelSp * TEXT_ONLY_FAVORITE_FACTOR
                NiagaraRowRole.FOLDER_APP -> baseListLabelSp * TEXT_ONLY_FAVORITE_FACTOR * TEXT_ONLY_FOLDER_APP_FACTOR
                NiagaraRowRole.BROWSE -> baseListLabelSp * TEXT_ONLY_BROWSE_FACTOR
            }
        }

    fun labelSpec(
        labelSp: Float,
        role: NiagaraRowRole,
        showIcons: Boolean,
        baseWeight: FontWeight,
        contrastBoost: Boolean,
    ): NiagaraLabelSpec {
        if (showIcons) {
            val weight = if (baseWeight == FontWeight.Normal) FontWeight.Light else baseWeight
            return NiagaraLabelSpec(
                fontSizeSp = labelSp,
                lineHeightSp = labelSp * 1.15f,
                fontWeight = weight,
                letterSpacingSp = null,
            )
        }
        // In text-only mode, favorites stay light and airy (unless Contrast Boost needs full stroke weight),
        // while A-Z rows keep the style's normal/medium weight so browsing contrasts clearly with hero favorites.
        val weight = when {
            contrastBoost -> baseWeight
            role == NiagaraRowRole.BROWSE -> baseWeight
            baseWeight == FontWeight.Normal -> FontWeight.Light
            else -> baseWeight
        }
        val (lineHeightFactor, letterSpacing) = when (role) {
            NiagaraRowRole.FAVORITE -> 1.16f to -0.25f
            NiagaraRowRole.FOLDER_APP -> 1.18f to -0.1f
            NiagaraRowRole.BROWSE -> 1.2f to 0.1f
        }
        return NiagaraLabelSpec(
            fontSizeSp = labelSp,
            lineHeightSp = labelSp * lineHeightFactor,
            fontWeight = weight,
            letterSpacingSp = letterSpacing,
        )
    }

    fun minRowHeightDp(role: NiagaraRowRole, showIcons: Boolean): Float =
        if (!showIcons && role == NiagaraRowRole.FAVORITE) TEXT_ONLY_FAVORITE_MIN_HEIGHT_DP else ROW_MIN_HEIGHT_DP

    /**
     * When icons are hidden, folders only show a preview icon if their label is explicitly hidden
     * (so the folder never disappears), never merely because a tint or stack preview was chosen.
     */
    fun shouldShowFolderIcon(showIcons: Boolean, folderLabel: FolderLabel): Boolean =
        showIcons || folderLabel == FolderLabel.HIDE

    /** Compact count shown beside the inline dot in text-only mode. */
    fun formatInlineNotificationCount(count: Int): String = if (count > 99) "99+" else count.toString()

    /** True when [color] has no chromatic tint (used to keep Minimal monochrome accents wallpaper-aware). */
    fun isAchromatic(color: Color): Boolean {
        val maxChannel = maxOf(color.red, color.green, color.blue)
        val minChannel = minOf(color.red, color.green, color.blue)
        return abs(maxChannel - minChannel) < 0.04f
    }

    /** Wallpaper-aware accent for text-only notification dots and letter headers. */
    fun textOnlyAccentColor(tokens: StyleTokens, candidate: Color): Color = when {
        tokens.contrastBoost -> tokens.homeLabelColor
        tokens.style == LauncherStyle.MINIMAL && isAchromatic(candidate) -> tokens.homeLabelColor
        else -> candidate
    }
}

internal fun VerticalTextAlignment.horizontalAlignment(): Alignment.Horizontal = when (this) {
    VerticalTextAlignment.START -> Alignment.Start
    VerticalTextAlignment.CENTER -> Alignment.CenterHorizontally
    VerticalTextAlignment.END -> Alignment.End
}

internal fun VerticalTextAlignment.horizontalArrangement(): Arrangement.Horizontal = when (this) {
    VerticalTextAlignment.START -> Arrangement.Start
    VerticalTextAlignment.CENTER -> Arrangement.Center
    VerticalTextAlignment.END -> Arrangement.End
}

internal fun VerticalTextAlignment.textAlign(): TextAlign = when (this) {
    VerticalTextAlignment.START -> TextAlign.Start
    VerticalTextAlignment.CENTER -> TextAlign.Center
    VerticalTextAlignment.END -> TextAlign.End
}

internal fun VerticalTextAlignment.boxAlignment(): Alignment = when (this) {
    VerticalTextAlignment.START -> Alignment.CenterStart
    VerticalTextAlignment.CENTER -> Alignment.Center
    VerticalTextAlignment.END -> Alignment.CenterEnd
}

/**
 * One app on the vertical home. Plain text on the wallpaper with an optional small icon: no card, no
 * background box. With icons on, unread notifications show under the name so the icon stays clean;
 * with icons off, a compact dot (and optional count) sits inline beside the name so every row keeps
 * the same typographic rhythm.
 */
@Composable
internal fun NiagaraAppRow(
    app: AppEntry,
    labelSp: Float,
    iconSize: Dp,
    verticalPadding: Dp,
    showIcon: Boolean,
    onClick: (AppLaunchSource?) -> Unit,
    actions: MenuActions,
    modifier: Modifier = Modifier,
    drag: AppDrag? = null,
    swipeToMenu: Boolean = false,
    role: NiagaraRowRole = NiagaraRowRole.FAVORITE,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
    isFavorite: Boolean = false,
) {
    val accessibilityLabel = if (isFavorite) {
        stringResource(R.string.vertical_favorite_row_description, app.label)
    } else {
        app.label
    }
    AppTarget(
        onClick = onClick,
        actions = actions,
        modifier = modifier.fillMaxWidth(),
        headerApp = app,
        drag = drag,
        swipeToMenu = swipeToMenu,
        accessibilityLabel = accessibilityLabel,
    ) {
        NiagaraAppRowContent(
            app = app,
            labelSp = labelSp,
            iconSize = iconSize,
            verticalPadding = verticalPadding,
            showIcon = showIcon,
            modifier = it,
            role = role,
            textAlignment = textAlignment,
            isFavorite = isFavorite,
        )
    }
}

@Composable
internal fun NiagaraAppRowContent(
    app: AppEntry,
    labelSp: Float,
    iconSize: Dp,
    verticalPadding: Dp,
    showIcon: Boolean,
    modifier: Modifier = Modifier,
    role: NiagaraRowRole = NiagaraRowRole.FAVORITE,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
    isFavorite: Boolean = false,
) {
    val tokens = LocalStyleTokens.current
    val notifications = LocalNotificationDots.current
    // A pinned shortcut is not its app: the app's unread count stays on the app's own row.
    val unread = rememberNotificationCount(app, config = notifications)
    // A favorite with a notification preview under it (opt-in) needs no "N notifications" line as well.
    val previewed = role == NiagaraRowRole.FAVORITE && rememberNotificationPreviews(app) != null
    val labelColor = if (app.disabled) tokens.homeLabelColor.copy(alpha = tokens.homeLabelColor.alpha * 0.5f)
    else tokens.homeLabelColor
    val label = niagaraLabelStyle(labelSp, labelColor, role = role, showIcons = showIcon)
    if (showIcon) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = NiagaraMetrics.ROW_MIN_HEIGHT_DP.dp)
                .padding(horizontal = NiagaraMetrics.RowStart, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NiagaraMetrics.IconGap),
        ) {
            // The dot is drawn under the name instead of on the icon, so the icon stays clean.
            AppIcon(app, iconSize, modifier = modifier, showNotificationDot = false)
            Column(Modifier.weight(1f)) {
                Column(Modifier.wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = app.label,
                            // A disabled pinned shortcut reads as unavailable even without its icon.
                            style = label,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isFavorite) {
                            FavoriteStarIndicator(size = 12.dp)
                        }
                    }
                    if (unread > 0 && !previewed) NotificationLine(unread, notifications.showCount)
                }
            }
        }
        return
    }
    val minHeight = NiagaraMetrics.minRowHeightDp(role, showIcons = false).dp
    val leadingBadge = textAlignment == VerticalTextAlignment.END
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = textAlignment.horizontalArrangement(),
    ) {
        Row(
            Modifier.wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (unread > 0 && leadingBadge) InlineNotificationBadge(unread, notifications.showCount)
            if (isFavorite && leadingBadge) FavoriteStarIndicator(size = 12.dp)
            Text(
                text = app.label,
                style = label,
                textAlign = textAlignment.textAlign(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).then(modifier),
            )
            if (isFavorite && !leadingBadge) FavoriteStarIndicator(size = 12.dp)
            if (unread > 0 && !leadingBadge) InlineNotificationBadge(unread, notifications.showCount)
        }
    }
}

/** Subtle star marking apps in the A–Z list that are already pinned to Favorites. */
@Composable
private fun FavoriteStarIndicator(size: Dp) {
    val tokens = LocalStyleTokens.current
    Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = null,
        tint = tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 0.95f else 0.55f),
        modifier = Modifier.size(size).clearAndSetSemantics {},
    )
}

@Composable
internal fun niagaraLabelStyle(
    labelSp: Float,
    color: Color,
    role: NiagaraRowRole = NiagaraRowRole.FAVORITE,
    showIcons: Boolean = true,
): TextStyle {
    val tokens = LocalStyleTokens.current
    val spec = NiagaraMetrics.labelSpec(
        labelSp = labelSp,
        role = role,
        showIcons = showIcons,
        baseWeight = tokens.labelWeight,
        contrastBoost = tokens.contrastBoost,
    )
    val style = TextStyle(
        fontSize = spec.fontSizeSp.sp,
        lineHeight = spec.lineHeightSp.sp,
        fontWeight = spec.fontWeight,
        letterSpacing = spec.letterSpacingSp?.sp ?: TextUnit.Unspecified,
        fontFamily = tokens.fontFamily,
    )
    return wallpaperTextStyle(style, color)
}

/** Compact dot (and optional numeric count) placed inline next to a text-only row label. */
@Composable
internal fun InlineNotificationBadge(count: Int, showCount: Boolean) {
    val tokens = LocalStyleTokens.current
    val dotColor = NiagaraMetrics.textOnlyAccentColor(tokens, tokens.notificationDotContainer)
    Row(
        Modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        if (showCount) {
            Text(
                text = NiagaraMetrics.formatInlineNotificationCount(count),
                style = wallpaperTextStyle(
                    TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = tokens.fontFamily),
                    tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.78f),
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun NotificationLine(count: Int, showCount: Boolean) {
    val tokens = LocalStyleTokens.current
    Row(
        Modifier.padding(top = 2.dp).clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.notificationDotContainer))
        if (showCount) {
            Text(
                text = pluralStringResource(R.plurals.vertical_notifications_count, count, count),
                style = wallpaperTextStyle(
                    TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, fontFamily = tokens.fontFamily),
                    tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.72f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Letter heading of the A-Z list: small, tinted with the accent and aligned with the names. */
@Composable
internal fun NiagaraLetterHeader(
    letter: String,
    modifier: Modifier = Modifier,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
    showIcons: Boolean = true,
) {
    val tokens = LocalStyleTokens.current
    val color = if (showIcons) {
        if (tokens.contrastBoost) tokens.homeLabelColor else MaterialTheme.colorScheme.primary
    } else {
        NiagaraMetrics.textOnlyAccentColor(tokens, MaterialTheme.colorScheme.primary)
    }
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = NiagaraMetrics.RowStart, end = NiagaraMetrics.RowStart, top = 16.dp, bottom = 2.dp),
        contentAlignment = textAlignment.boxAlignment(),
    ) {
        Text(
            text = letter,
            style = wallpaperTextStyle(
                TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = tokens.fontFamily, letterSpacing = 1.sp),
                color,
            ),
            textAlign = textAlignment.textAlign(),
            modifier = Modifier.wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp),
        )
    }
}

/**
 * Prompt shown while there are no favorites yet. The quiet styles show plain text; only Glass and Vivid,
 * which are built on panels, keep the card.
 */
@Composable
internal fun EmptyFavoritesPrompt(
    style: LauncherStyle,
    onEdit: () -> Unit,
    onSuggest: (() -> Unit)?,
    modifier: Modifier = Modifier,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
) {
    val tokens = LocalStyleTokens.current
    if (style == LauncherStyle.GLASS || style == LauncherStyle.VIVID) {
        org.openminimal.launcher.ui.components.FavoritesCard(
            title = stringResource(R.string.home_favorites_card_title),
            body = stringResource(R.string.home_favorites_card_body_empty),
            editLabel = stringResource(R.string.action_edit_favorites),
            onEdit = onEdit,
            contentColor = tokens.onContainer,
            suggestLabel = if (onSuggest == null) null else stringResource(R.string.action_add_common_apps),
            onSuggest = onSuggest ?: {},
            modifier = modifier.padding(vertical = 8.dp),
        )
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = 8.dp)
            .wallpaperLabelPill(horizontalPadding = 12.dp, verticalPadding = 8.dp, corner = 12.dp),
        horizontalAlignment = textAlignment.horizontalAlignment(),
    ) {
        Text(
            text = stringResource(R.string.home_favorites_card_title),
            style = wallpaperTextStyle(
                TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Light, fontFamily = tokens.fontFamily),
                tokens.homeLabelColor,
            ),
            textAlign = textAlignment.textAlign(),
        )
        Text(
            text = stringResource(R.string.home_favorites_card_body_empty),
            style = wallpaperTextStyle(
                TextStyle(fontSize = 15.sp, fontFamily = tokens.fontFamily),
                tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.78f),
            ),
            textAlign = textAlignment.textAlign(),
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp, textAlignment.horizontalAlignment())) {
            TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_edit_favorites))
            }
            if (onSuggest != null) {
                TextButton(onClick = onSuggest, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_add_common_apps))
                }
            }
        }
    }
}
