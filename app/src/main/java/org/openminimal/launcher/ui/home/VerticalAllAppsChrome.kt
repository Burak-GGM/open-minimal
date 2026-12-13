package org.openminimal.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ProfileTab
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface

/**
 * Inline Personal / Work / Private switcher placed at the top of the Vertical A–Z section so work and
 * private apps stay reachable in place without scrolling past Z or jumping to the Classic drawer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VerticalProfileStrip(
    tabs: List<ProfileTab>,
    selected: ProfileTab,
    onSelect: (ProfileTab) -> Unit,
    textAlignment: VerticalTextAlignment,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val haptics = LocalLauncherHaptics.current
    val baseSurface = floatingPillSurface()
    val selectedSurface = SurfaceToken(
        container = MaterialTheme.colorScheme.primaryContainer,
        content = MaterialTheme.colorScheme.onPrimaryContainer,
        border = if (tokens.contrastBoost) MaterialTheme.colorScheme.onPrimaryContainer else baseSurface.border,
        corner = 24.dp,
        onWallpaper = false,
    )
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = 8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, textAlignment.horizontalAlignment()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selected
            val surface = if (isSelected) selectedSurface else baseSurface
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .homeSurface(surface, corner = 24.dp)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = {
                            if (!isSelected) {
                                haptics.perform(LauncherHaptic.TOGGLE_ON)
                                onSelect(tab)
                            }
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.verticalTitleRes),
                    color = surface.content,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        fontFamily = tokens.fontFamily,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Inline Pause Work / Lock Private switch right under [VerticalProfileStrip] when that profile is active. */
@Composable
internal fun VerticalProfilePauseRow(
    tab: ProfileTab,
    paused: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val haptics = LocalLauncherHaptics.current
    val label = stringResource(tab.verticalPauseRes)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = paused,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.performToggle(next)
                    onToggle(next)
                },
            )
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = wallpaperTextStyle(
                TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = tokens.fontFamily),
                tokens.homeLabelColor,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 4.dp),
        )
        Switch(checked = paused, onCheckedChange = null)
    }
}

/** Inline notice shown in place of the A–Z list while Work is paused or Private Space is locked. */
@Composable
internal fun VerticalProfilePausedMessage(
    tab: ProfileTab,
    textAlignment: VerticalTextAlignment,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = 20.dp),
        contentAlignment = textAlignment.boxAlignment(),
    ) {
        Text(
            text = stringResource(tab.verticalPausedMessageRes),
            style = wallpaperTextStyle(
                TextStyle(fontSize = 15.sp, fontFamily = tokens.fontFamily),
                tokens.homeLabelColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.82f),
            ),
            textAlign = textAlignment.textAlign(),
            modifier = Modifier.wallpaperLabelPill(horizontalPadding = 10.dp, verticalPadding = 6.dp),
        )
    }
}

/**
 * Compact style-aware pill shown while scrolled into the A–Z list so users can jump straight back to
 * Favorites with one tap (complementing the ★ anchor on the scrubber and the Back gesture).
 */
@Composable
internal fun ReturnToFavoritesButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val surface = floatingPillSurface()
    val label = stringResource(R.string.vertical_back_to_favorites)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .homeSurface(surface, corner = 24.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.KeyboardArrowUp,
            contentDescription = null,
            tint = surface.content,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = surface.content,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = tokens.fontFamily),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Style-aware opaque/frosted pill surface matching [FloatingSearchButton] across all 4 launcher styles. */
@Composable
private fun floatingPillSurface(): SurfaceToken {
    val tokens = LocalStyleTokens.current
    val searchSurface = tokens.homeSearchSurface
    return if (searchSurface.hasBackground) searchSurface else {
        SurfaceToken(tokens.container, tokens.onContainer, tokens.containerBorder, tokens.containerCorner, onWallpaper = false)
    }
}

private val ProfileTab.verticalTitleRes: Int
    get() = when (this) {
        ProfileTab.PERSONAL -> R.string.work_profile_personal
        ProfileTab.WORK -> R.string.work_profile_work
        ProfileTab.PRIVATE -> R.string.private_space_tab
    }

private val ProfileTab.verticalPauseRes: Int
    get() = if (this == ProfileTab.PRIVATE) R.string.private_space_lock else R.string.work_profile_pause

private val ProfileTab.verticalPausedMessageRes: Int
    get() = if (this == ProfileTab.PRIVATE) R.string.private_space_locked else R.string.work_profile_paused
