package org.openminimal.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.ui.theme.homeSurface
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken

/**
 * Niagara's floating search button: a round, icon-only target that opens search with the keyboard up.
 *
 * It wears the home search bar's surface so it follows the style (Minimal, Android, Glass, Vivid) and Contrast
 * Boost. A style whose search bar is bare text on the wallpaper (Minimal) falls back to the plain container,
 * because a bare icon floating over the list would be unreadable. The size is fixed in dp (56, above the
 * 48 minimum), so large font scales never grow it into the list.
 */
@Composable
internal fun FloatingSearchButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    val searchSurface = tokens.homeSearchSurface
    val surface = if (searchSurface.hasBackground) searchSurface else {
        SurfaceToken(tokens.container, tokens.onContainer, tokens.containerBorder, tokens.containerCorner, onWallpaper = false)
    }
    val label = stringResource(R.string.search_apps)
    Box(
        modifier
            .size(FLOATING_SEARCH_BUTTON_SIZE)
            // Fully round whatever the style's corner radius is.
            .homeSurface(surface, corner = FLOATING_SEARCH_BUTTON_SIZE / 2)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Search, contentDescription = label, tint = surface.content, modifier = Modifier.size(24.dp))
    }
}

internal val FLOATING_SEARCH_BUTTON_SIZE = 56.dp
