package org.openminimal.launcher.ui.drawer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.OrientationPolicy
import org.openminimal.launcher.data.SearchResult
import org.openminimal.launcher.data.SearchSection
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.home.NiagaraMetrics
import org.openminimal.launcher.ui.home.NiagaraRowRole
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * [bottomAnchored] lays the list out from the bottom up, so with the search field at the bottom the best
 * match is the one nearest the keyboard, like Niagara.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UniversalSearchResults(
    state: UiState,
    vm: LauncherViewModel,
    results: ImmutableList<SearchResult>,
    query: String,
    bottomAnchored: Boolean = false,
    onWallpaper: Boolean = LocalStyleTokens.current.drawerOnWallpaper,
    contentColor: Color = LocalStyleTokens.current.drawerContentColor,
) {
    val tokens = LocalStyleTokens.current
    val settings = state.settings
    val isVerticalMode = settings.layoutMode == LayoutMode.VERTICAL
    val showAppIcons = if (isVerticalMode) {
        settings.vertical.showsIcons(settings.style)
    } else {
        true
    }
    val sectionColor = if (onWallpaper) {
        contentColor.copy(alpha = if (tokens.contrastBoost) 1f else 0.72f)
    } else {
        MaterialTheme.colorScheme.primary
    }
    val sections = remember(results) { results.groupBy { it.section } }
    val listState = rememberLazyListState()
    LaunchedEffect(query) {
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.requestScrollToItem(0)
        }
    }
    val smallestWidthDp = rememberSmallestWidthDp()
    val isTablet = OrientationPolicy.isLargeScreen(smallestWidthDp)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(
        Modifier.fillMaxSize(),
        contentAlignment = if (bottomAnchored) Alignment.BottomCenter else Alignment.TopCenter,
    ) {
        val profile = LauncherDeviceProfile.resolve(
            windowWidthDp = maxWidth.value,
            windowHeightDp = maxHeight.value,
            smallestWidthDp = smallestWidthDp,
            settings = settings,
            fontScale = fontScale,
        )
        val metrics = LauncherDeviceProfile.resolveDrawerGrid(
            maxWidth.value.coerceAtMost(LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP),
            settings,
            isTablet,
        )
        val rowIconDp = if (isVerticalMode) profile.preferredIconDp * NiagaraMetrics.ICON_FACTOR * 0.85f else metrics.iconDp * 0.8f
        val rowLabelSp = if (isVerticalMode) {
            NiagaraMetrics.labelSp(profile.listLabelSp, NiagaraRowRole.BROWSE, showAppIcons)
        } else {
            metrics.listLabelSp
        }
        val rowPadDp = if (isVerticalMode) profile.rowPaddingDp / 2f else metrics.rowPaddingDp / 2f
        LazyColumn(
            Modifier.widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp).fillMaxSize(),
            state = listState,
            reverseLayout = bottomAnchored,
            contentPadding = PaddingValues(horizontal = if (isVerticalMode) 12.dp else 8.dp, vertical = 8.dp),
        ) {
            if (results.isEmpty()) item(key = "empty", contentType = "empty") {
                Text(
                    stringResource(R.string.search_no_results, query),
                    color = contentColor.copy(alpha = 0.8f),
                    fontFamily = tokens.fontFamily,
                    modifier = Modifier.padding(24.dp),
                )
            }
            SearchSection.entries.forEach { section ->
                val entries = sections[section].orEmpty()
                if (entries.isNotEmpty()) {
                    item(key = "heading:$section", contentType = "heading") {
                        Text(
                            stringResource(section.title),
                            color = sectionColor,
                            fontFamily = tokens.fontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                        )
                    }
                    items(entries, key = { it.key }, contentType = { it.section }) { result ->
                        if (result is SearchResult.App) {
                            DrawerListAppRow(
                                app = result.entry,
                                state = state,
                                vm = vm,
                                iconSizeDp = rowIconDp,
                                labelSp = rowLabelSp,
                                verticalPaddingDp = rowPadDp,
                                showIcon = showAppIcons,
                                highlightQuery = query,
                                niagaraStyle = isVerticalMode,
                                onWallpaper = onWallpaper,
                                contentColor = contentColor,
                            )
                        } else {
                            val launch = rememberLaunchAnchor()
                            val rowShape = RoundedCornerShape(14.dp)
                            val highlightBg = if (result is SearchResult.Calculation) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                            } else {
                                null
                            }
                            Row(
                                launch.targetModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .clip(rowShape)
                                    .let { if (highlightBg != null) it.background(highlightBg) else it }
                                    .heightIn(min = 52.dp)
                                    .clickable(role = Role.Button) { vm.activateSearchResult(result, source = launch.capture()) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (result is SearchResult.Shortcut) result.item.icon?.let { bitmap ->
                                    Image(bitmap, contentDescription = null, modifier = launch.contentModifier.size(rowIconDp.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        result.label,
                                        color = contentColor,
                                        fontFamily = tokens.fontFamily,
                                        fontWeight = if (result is SearchResult.Calculation) FontWeight.SemiBold else tokens.labelWeight,
                                        fontSize = metrics.listLabelSp.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val subtitle = when (result) {
                                        is SearchResult.Shortcut -> result.item.appLabel
                                        is SearchResult.Contact -> result.number
                                        is SearchResult.Calculation -> stringResource(R.string.search_copy_result)
                                        else -> null
                                    }
                                    if (subtitle != null) Text(
                                        subtitle,
                                        color = contentColor.copy(alpha = if (tokens.contrastBoost) 0.9f else 0.72f),
                                        fontFamily = tokens.fontFamily,
                                        fontSize = (metrics.listLabelSp * 0.8f).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (result is SearchResult.Contact) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(top = 6.dp),
                                        ) {
                                            val call = rememberLaunchAnchor()
                                            val message = rememberLaunchAnchor()
                                            FilledTonalButton(
                                                onClick = { vm.activateSearchResult(result, source = call.capture()) },
                                                modifier = call.contentModifier.heightIn(min = 40.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            ) {
                                                Text(stringResource(R.string.search_contact_call))
                                            }
                                            FilledTonalButton(
                                                onClick = { vm.activateSearchResult(result, messageContact = true, source = message.capture()) },
                                                modifier = message.contentModifier.heightIn(min = 40.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            ) {
                                                Text(stringResource(R.string.search_contact_message))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
