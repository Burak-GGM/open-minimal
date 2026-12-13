package org.openminimal.launcher.ui.drawer

import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Switch
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.data.ProfileTab
import org.openminimal.launcher.data.SearchResult
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.lazy.grid.LazyGridState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.HiddenAppsModel
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppSearch
import org.openminimal.launcher.data.DrawerApps
import org.openminimal.launcher.data.DrawerLayout
import org.openminimal.launcher.data.DrawerSearchPosition
import org.openminimal.launcher.data.DrawerSort
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LetterIndex
import org.openminimal.launcher.data.OrientationPolicy
import org.openminimal.launcher.data.ScrubberSide
import org.openminimal.launcher.data.SuggestedApps
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.PrefetchDrawerIcons
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.AppListCacheWindow
import org.openminimal.launcher.ui.components.AppTarget
import org.openminimal.launcher.ui.components.GridAppCell
import org.openminimal.launcher.ui.components.LetterScrubber
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.rememberAppActions
import org.openminimal.launcher.ui.components.MicIcon
import org.openminimal.launcher.ui.components.rememberHighlightedLabel
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.components.rememberVoiceSearch
import org.openminimal.launcher.ui.components.styledContainer
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.home.DragOrigin
import org.openminimal.launcher.ui.home.NiagaraLetterHeader
import org.openminimal.launcher.ui.home.NiagaraMetrics
import org.openminimal.launcher.ui.home.NiagaraRowRole
import org.openminimal.launcher.ui.home.VerticalProfilePauseRow
import org.openminimal.launcher.ui.home.VerticalProfileStrip
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.homeSurface

@Composable
fun DrawerScreen(state: UiState, vm: LauncherViewModel) {
    val tokens = LocalStyleTokens.current
    val settings = state.settings
    val locale = LocalLocale.current.platformLocale
    val queryState = rememberTextFieldState()
    val query = queryState.text.toString()
    // Voice search from the home pill hands its transcript over here.
    LaunchedEffect(vm.pendingSearchText) {
        vm.pendingSearchText?.let {
            queryState.setTextAndPlaceCursorAtEnd(it)
            vm.pendingSearchText = null
        }
    }
    val allProfiles by vm.workProfiles.collectAsStateWithLifecycle()
    val profiles = remember(allProfiles, settings.drawer.showPrivateSpace) {
        if (settings.drawer.showPrivateSpace) allProfiles else allProfiles.filter { it.kind != ProfileKind.PRIVATE }
    }
    val profileKinds = remember(profiles) { profiles.associate { it.serial to it.kind } }
    val tabs = remember(profiles) { ProfileTab.available(profiles.map { it.kind }) }
    val startTab = vm.drawerStartsInProfile
    var selectedTab by remember(vm.drawerOpen, startTab) { mutableStateOf(startTab) }
    LaunchedEffect(tabs) { if (selectedTab !in tabs) selectedTab = ProfileTab.PERSONAL }
    val tabProfiles = remember(profiles, selectedTab) { profiles.filter { it.kind == selectedTab.kind } }
    val tabPaused = tabProfiles.isNotEmpty() && tabProfiles.all { it.paused }
    val relevantCounts = if (settings.drawer.sort == DrawerSort.MOST_USED) state.launchCounts else emptyMap()
    val unavailablePrivate = remember(allProfiles, settings.drawer.showPrivateSpace) {
        allProfiles.filter { it.kind == ProfileKind.PRIVATE && (it.paused || !settings.drawer.showPrivateSpace) }
            .mapTo(HashSet()) { it.serial }
    }
    val accessibleApps = remember(state.apps, unavailablePrivate) { state.apps.filterNot { it.profileSerial in unavailablePrivate } }
    val profileApps = remember(accessibleApps, profileKinds, selectedTab) {
        ProfileTab.filter(accessibleApps, profileKinds, selectedTab) { it.profileSerial }
            .filterNot { selectedTab == ProfileTab.PRIVATE && it.profilePaused }
            .toImmutableList()
    }
    // Drop the previous app snapshot immediately when its visibility or profile changes.
    val sortedAppsState = remember(profileApps) { mutableStateOf(profileApps) }
    val sortedApps by sortedAppsState
    LaunchedEffect(sortedAppsState, settings.drawer.sort, relevantCounts, locale) {
        sortedAppsState.value = withContext(Dispatchers.Default) {
            DrawerApps.sort(profileApps, settings.drawer.sort, relevantCounts, locale).toImmutableList()
        }
    }
    val results = if (query.isBlank()) sortedApps else emptyList<AppEntry>().toImmutableList()
    // Suggested apps: ranked while the drawer is out of sight, so the row never changes while it is seen.
    val suggestionsOn = settings.drawer.showsSuggestions(settings.style) && settings.drawer.sort == DrawerSort.ALPHABETICAL
    val drawerSeen = vm.drawerOpen || vm.drawerMotion.visible.value
    val frozenSuggestions = rememberFrozenSuggestionKeys(state, accessibleApps, drawerSeen, suggestionsOn)
    val suggestions = remember(frozenSuggestions, profileApps, query.isBlank()) {
        if (query.isNotBlank() || frozenSuggestions.isEmpty()) emptyList<AppEntry>().toImmutableList()
        else SuggestedApps.resolve(frozenSuggestions, profileApps, SuggestedApps.MAX_SUGGESTIONS).toImmutableList()
    }
    // Search covers every profile (paused ones are filtered out by the search itself), not only the open tab.
    val searchableApps = remember(accessibleApps) { accessibleApps.filterNot { it.profilePaused } }
    // The app index is normalized once per app list, off the main thread, and reused on every keystroke.
    val appIndexState = remember(searchableApps) { mutableStateOf<AppSearch.Index?>(null) }
    val appIndex by appIndexState
    LaunchedEffect(appIndexState) { appIndexState.value = vm.searchIndex(searchableApps) }
    // Apps live in memory, so they follow each keystroke at once. Only the providers that read
    // the device (shortcuts, contacts, settings) wait for the debounce below.
    val appMatches = remember(appIndex, query, settings.search.apps, state.launchCounts, state.launchHistory) {
        if (query.isBlank() || !settings.search.apps) emptyList<AppEntry>()
        else appIndex?.filter(query, state.launchCounts, state.launchHistory).orEmpty()
    }
    val searchState = remember(accessibleApps) { mutableStateOf(QueryResults()) }
    val searchSnapshot by searchState
    LaunchedEffect(searchState, query, settings.search, settings.webSearchAllowed,
        vm.hasContactsPermission, vm.isDefaultHome, locale) {
        searchState.value = QueryResults()
        if (query.isNotBlank()) {
            delay(80)
            searchState.value = QueryResults(query, vm.searchProviders(query, accessibleApps))
        }
    }
    // Apps come from the instant match above; the other sections arrive once their providers answer.
    val providerResults = if (searchSnapshot.query == query) searchSnapshot.results
        else emptyList<SearchResult>()
    val searchResults = remember(appMatches, providerResults) {
        (appMatches.map(SearchResult::App) + providerResults).toImmutableList()
    }
    // Check once per typed query after the index is ready. Package and history updates can re-rank
    // that query while it is on screen, but should not open an app by themselves.
    var autoCheckedQuery by remember { mutableStateOf<String?>(null) }
    val autoLaunch = settings.search.apps && settings.search.autoLaunchSingleMatch
    val indexReady = appIndex != null
    LaunchedEffect(appMatches, indexReady, query, autoLaunch, vm.drawerOpen) {
        if (query.isBlank()) {
            autoCheckedQuery = null
        } else if (vm.drawerOpen && autoLaunch && indexReady &&
            autoCheckedQuery != query && queryState.text.toString() == query
        ) {
            autoCheckedQuery = query
            AppSearch.singleMatch(appMatches, query)?.let { vm.activateSearchResult(SearchResult.App(it)) }
        }
    }
    PrefetchDrawerIcons(sortedApps)
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val motion = vm.drawerMotion
    val submit: () -> Unit = {
        scope.launch {
            val submittedQuery = queryState.text.toString()
            if (submittedQuery.isBlank()) {
                sortedApps.firstOrNull { !it.profilePaused }?.let {
                    vm.launch(it)
                    vm.closeDrawer()
                }
                return@launch
            }
            val topApp = when {
                !settings.search.apps -> null
                submittedQuery == query && indexReady -> appMatches.firstOrNull()
                else -> (appIndex ?: vm.searchIndex(searchableApps))
                    .filter(submittedQuery, state.launchCounts, state.launchHistory).firstOrNull()
            }
            val result = when {
                topApp != null -> SearchResult.App(topApp)
                searchSnapshot.query == submittedQuery -> searchSnapshot.results.firstOrNull()
                else -> vm.searchProviders(submittedQuery, accessibleApps).firstOrNull()
            }
            if (result != null && vm.drawerOpen && queryState.text.toString() == submittedQuery) {
                vm.activateSearchResult(result)
            }
        }
    }

    // Only unconsumed motion at the top belongs to the drawer; list scrolling keeps its fling.
    val dismissConnection = remember(vm) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || !motion.dragging) return Offset.Zero
                motion.dragBy(available.y)
                return Offset(0f, available.y)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                if (!motion.dragging) motion.begin()
                motion.dragBy(available.y)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!motion.dragging) return Velocity.Zero
                vm.finishDrawerPull(available.y)
                return available
            }
        }
    }

    LaunchedEffect(vm.drawerOpen, vm.drawerStartsWithSearch, settings.search.autoKeyboard) {
        if (vm.drawerOpen && (vm.drawerStartsWithSearch || settings.search.autoKeyboard)) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(vm.drawerOpen, vm.homeDrag.active) {
        if (!vm.drawerOpen && !vm.homeDrag.active) {
            // The warm drawer stays composed after closing. Release its text input immediately:
            // launching a result can pause the settle animation until the launcher resumes.
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            snapshotFlow { motion.visible.value }.first { !it }
            queryState.clearText()
            gridState.scrollToItem(0)
            listState.scrollToItem(0)
        }
    }

    // A short tab must not inherit the scroll offset of a long one.
    LaunchedEffect(selectedTab) {
        gridState.scrollToItem(0)
        listState.scrollToItem(0)
    }

    val isVerticalMode = settings.layoutMode == LayoutMode.VERTICAL
    val listSearchMode = isVerticalMode && vm.drawerStartsWithSearch
    val searchAtTop = if (listSearchMode && settings.appearance.searchBarPosition == org.openminimal.launcher.data.SearchBarPosition.BOTTOM) {
        false
    } else {
        settings.drawer.searchPosition == DrawerSearchPosition.TOP
    }
    val useGridLayout = !listSearchMode && settings.effectiveDrawerLayout == DrawerLayout.GRID
    // In Vertical List mode, keep the wallpaper subtly visible behind a refined translucent scrim so opening
    // Search matches the Vertical Home seamlessly instead of flashing to an opaque Classic drawer wall.
    val verticalTranslucent = isVerticalMode && !tokens.opaque && settings.appearance.drawerBackgroundOpacity == null
    val sheetBackdrop = if (verticalTranslucent) {
        val topAlpha = if (tokens.dark) 0.72f else 0.78f
        val bottomAlpha = if (tokens.dark) 0.82f else 0.86f
        Brush.verticalGradient(
            listOf(
                tokens.sheetColorFallback.copy(alpha = topAlpha),
                tokens.sheetColorFallback.copy(alpha = bottomAlpha),
            ),
        )
    } else {
        tokens.drawerSheet
    }
    val onWallpaperText = tokens.drawerOnWallpaper || verticalTranslucent
    val contentTextColor = if (verticalTranslucent) tokens.homeLabelColor else tokens.drawerContentColor

    Box(
        Modifier
            .fillMaxSize()
            // Held out of the drawer, an icon leaves it invisible but alive so the gesture keeps going.
            .graphicsLayer { alpha = if (vm.homeDrag.hidesDrawer) 0f else 1f }
            .background(sheetBackdrop)
            .nestedScroll(dismissConnection),
    ) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val chromeMaxWidth = Modifier.widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp).fillMaxWidth()
            if (searchAtTop) {
                SearchField(
                    query = queryState,
                    onClose = {
                        if (query.isNotEmpty()) queryState.clearText() else vm.closeDrawer()
                    },
                    onSubmit = submit,
                    focusRequester = focusRequester,
                    listSearchStyle = isVerticalMode,
                    modifier = chromeMaxWidth.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                )
            }
            if (tabs.isNotEmpty() && !(listSearchMode && query.isNotBlank())) {
                if (isVerticalMode) {
                    VerticalProfileStrip(
                        tabs = tabs,
                        selected = selectedTab,
                        onSelect = { selectedTab = it },
                        textAlignment = settings.vertical.effectiveTextAlignment(settings.style),
                        modifier = chromeMaxWidth,
                    )
                    val kind = selectedTab.kind
                    if (kind != null && tabProfiles.isNotEmpty()) {
                        VerticalProfilePauseRow(
                            tab = selectedTab,
                            paused = tabPaused,
                            onToggle = { vm.setProfilesPaused(kind, it) },
                            modifier = chromeMaxWidth,
                        )
                    }
                } else {
                    // Material 3 primary tabs: the indicator slides and resizes between tabs instead of jumping.
                    PrimaryTabRow(
                        selectedTabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
                        modifier = chromeMaxWidth,
                        containerColor = Color.Transparent,
                        contentColor = tokens.drawerContentColor,
                        indicator = {
                            TabRowDefaults.PrimaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabs.indexOf(selectedTab).coerceAtLeast(0), matchContentSize = true),
                                width = Dp.Unspecified,
                                color = if (tokens.drawerOnWallpaper) tokens.drawerContentColor else MaterialTheme.colorScheme.primary,
                            )
                        },
                        divider = {},
                    ) {
                        tabs.forEach { tab ->
                            val selected = tab == selectedTab
                            Tab(selected = selected, onClick = { selectedTab = tab },
                                text = {
                                    Text(
                                        stringResource(tab.titleRes),
                                        color = when {
                                            selected -> tokens.drawerContentColor
                                            tokens.contrastBoost -> tokens.colorScheme.onSurfaceVariant
                                            else -> tokens.drawerContentColor.copy(alpha = 0.65f)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                })
                        }
                    }
                    val kind = selectedTab.kind
                    if (kind != null && tabProfiles.isNotEmpty()) {
                        val pauseLabel = stringResource(selectedTab.pauseRes)
                        val haptics = LocalLauncherHaptics.current
                        Row(
                            chromeMaxWidth
                                .heightIn(min = 48.dp)
                                .toggleable(
                                    value = tabPaused,
                                    role = Role.Switch,
                                    onValueChange = {
                                        haptics.performToggle(it)
                                        vm.setProfilesPaused(kind, it)
                                    },
                                )
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(pauseLabel, modifier = Modifier.weight(1f).padding(end = 12.dp), color = tokens.drawerContentColor)
                            Switch(checked = tabPaused, onCheckedChange = null)
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    query.isNotBlank() -> UniversalSearchResults(
                        state = state,
                        vm = vm,
                        results = searchResults,
                        query = query,
                        bottomAnchored = !searchAtTop,
                        onWallpaper = onWallpaperText,
                        contentColor = contentTextColor,
                    )
                    tabPaused -> CenteredMessage(stringResource(selectedTab.pausedMessageRes))
                    profileApps.isEmpty() && state.appsLoaded -> CenteredMessage(stringResource(R.string.drawer_no_apps))
                    results.isEmpty() -> NoResults(query, vm, settings.webSearchAllowed)
                    useGridLayout -> GridResults(state, vm, results, query, gridState, suggestions)
                    else -> ListResults(
                        state = state,
                        vm = vm,
                        results = results,
                        query = query,
                        listState = listState,
                        suggestions = suggestions,
                        showScrubber = !listSearchMode,
                        onWallpaper = onWallpaperText,
                        contentColor = contentTextColor,
                    )
                }
            }
            if (!searchAtTop) {
                SearchField(
                    query = queryState,
                    onClose = {
                        if (query.isNotEmpty()) queryState.clearText() else vm.closeDrawer()
                    },
                    onSubmit = submit,
                    focusRequester = focusRequester,
                    listSearchStyle = isVerticalMode,
                    modifier = chromeMaxWidth.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private val ProfileTab.titleRes: Int
    get() = when (this) {
        ProfileTab.PERSONAL -> R.string.work_profile_personal
        ProfileTab.WORK -> R.string.work_profile_work
        ProfileTab.PRIVATE -> R.string.private_space_tab
    }

private val ProfileTab.pauseRes: Int
    get() = if (this == ProfileTab.PRIVATE) R.string.private_space_lock else R.string.work_profile_pause

private val ProfileTab.pausedMessageRes: Int
    get() = if (this == ProfileTab.PRIVATE) R.string.private_space_locked else R.string.work_profile_paused

@Composable
private fun CenteredMessage(text: String) {
    val tokens = LocalStyleTokens.current
    val color = if (tokens.drawerOnWallpaper) tokens.drawerContentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, textAlign = TextAlign.Center, fontSize = 16.sp)
    }
}

@Composable
private fun NoResults(query: String, vm: LauncherViewModel, webSearchAllowed: Boolean) {
    val tokens = LocalStyleTokens.current
    val color = if (tokens.drawerOnWallpaper) tokens.drawerContentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.drawer_no_results, query),
            color = color,
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
        )
        if (webSearchAllowed) WebSearchRow(query, vm)
    }
}

@Composable
private fun WebSearchRow(query: String, vm: LauncherViewModel) {
    val launch = rememberLaunchAnchor()
    TextButton(
        onClick = { vm.webSearch(query, launch.capture()) },
        modifier = launch.contentModifier.heightIn(min = 48.dp),
    ) {
        Text(
            stringResource(R.string.drawer_search_web, query),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GridResults(
    state: UiState,
    vm: LauncherViewModel,
    results: ImmutableList<AppEntry>,
    query: String,
    gridState: LazyGridState,
    suggestions: ImmutableList<AppEntry>,
) {
    val tokens = LocalStyleTokens.current
    val settings = state.settings
    val locale = LocalLocale.current.platformLocale
    val sectioned = query.isBlank() && settings.drawer.sort == DrawerSort.ALPHABETICAL
    val lettersState = remember(results, sectioned, locale) { mutableStateOf(GridLetters.empty()) }
    val gridLetters by lettersState
    LaunchedEffect(lettersState) {
        if (sectioned) lettersState.value = withContext(Dispatchers.Default) { GridLetters.build(results, LetterIndex(locale)) }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scrubberOnLeft = when (settings.vertical.scrubberSide) {
        ScrubberSide.LEFT -> true
        ScrubberSide.RIGHT -> false
        ScrubberSide.AUTO -> rtl
    }
    val scrubberFirst = scrubberOnLeft != rtl
    val showScrubber = sectioned && gridLetters.letters.size > 1
    // The suggestions header is one extra item ahead of the apps, so the scrubber's positions shift by it.
    val headerItems = if (sectioned && suggestions.isNotEmpty()) 1 else 0
    val isTablet = OrientationPolicy.isLargeScreen(rememberSmallestWidthDp())
    Row(Modifier.fillMaxSize()) {
        if (showScrubber && scrubberFirst) GridScrubber(gridLetters, gridState, scrubberOnLeft, headerItems)
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            // The scrubber is a full 48 dp touch strip (UX-SPEC 7.3); the grid gives back that room on its side.
            val scrubberGap = if (showScrubber) 4f else 16f
            val startPad = if (showScrubber && scrubberFirst) scrubberGap else 16f
            val endPad = if (showScrubber && !scrubberFirst) scrubberGap else 16f
            val gridContentWidth = (maxWidth.value - startPad - endPad)
                .coerceAtMost(LauncherDeviceProfile.MAX_TABLET_WORKSPACE_WIDTH_DP)
                .coerceAtLeast(1f)
            val metrics = LauncherDeviceProfile.resolveDrawerGrid(gridContentWidth, settings, isTablet)
            val labelSp = metrics.gridLabelSp
            val iconSize = metrics.iconDp.dp
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(metrics.columns),
                contentPadding = PaddingValues(start = startPad.dp, end = endPad.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.spacingDp.dp),
                modifier = Modifier
                    .widthIn(max = (LauncherDeviceProfile.MAX_TABLET_WORKSPACE_WIDTH_DP + startPad + endPad).dp)
                    .fillMaxSize(),
                cacheWindow = AppListCacheWindow,
            ) {
                if (headerItems > 0) {
                    item(key = "suggested-apps", contentType = "suggested-apps", span = { GridItemSpan(maxLineSpan) }) {
                        SuggestedAppsRow(
                            apps = remember(suggestions, metrics.columns) { suggestions.take(SuggestedApps.limitFor(metrics.columns)) },
                            state = state,
                            vm = vm,
                            iconSize = iconSize,
                            labelSp = labelSp,
                        )
                    }
                }
                items(results, key = { it.key }, contentType = { "app" }) { app ->
                    GridAppCell(
                        app = app,
                        iconSize = iconSize,
                        labelSp = labelSp,
                        showLabel = state.settings.appearance.showDrawerLabels,
                        contentColor = tokens.drawerContentColor,
                        onWallpaper = tokens.drawerOnWallpaper,
                        onClick = remember(app, vm) { { source: AppLaunchSource? -> vm.launch(app, source); vm.closeDrawer() } },
                        actions = rememberAppActions(app, state, vm),
                        // Hold and drag an app out of the drawer onto the home or the dock.
                        drag = remember(app, vm) { vm.homeDrag.dragOf(app, DragOrigin.DRAWER, onDropped = vm::closeDrawer) },
                    )
                }
                if (query.isNotBlank() && state.settings.webSearchAllowed) {
                    item(key = "web-search", contentType = "web-search", span = { GridItemSpan(maxLineSpan) }) { WebSearchRow(query, vm) }
                }
                if (HiddenAppsModel.showDrawerSection(state.settings, query)) {
                    item(key = "hidden-apps", contentType = "hidden-apps", span = { GridItemSpan(maxLineSpan) }) { HiddenAppsDrawerSection(state, vm) }
                }
            }
        }
        if (showScrubber && !scrubberFirst) GridScrubber(gridLetters, gridState, scrubberOnLeft, headerItems)
    }
}

/** Pixel's "Suggested apps": one row above the A-Z grid, set apart by a hairline. Greying follows the normal cells. */
@Composable
private fun SuggestedAppsRow(
    apps: List<AppEntry>,
    state: UiState,
    vm: LauncherViewModel,
    iconSize: Dp,
    labelSp: Float,
) {
    val tokens = LocalStyleTokens.current
    val labelColor = if (tokens.drawerOnWallpaper) tokens.drawerContentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.drawer_suggested_apps),
            color = labelColor,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            apps.forEach { app ->
                Box(Modifier.weight(1f)) {
                    GridAppCell(
                        app = app,
                        iconSize = iconSize,
                        labelSp = labelSp,
                        showLabel = state.settings.appearance.showDrawerLabels,
                        contentColor = tokens.drawerContentColor,
                        onWallpaper = tokens.drawerOnWallpaper,
                        onClick = remember(app, vm) { { source: AppLaunchSource? -> vm.launch(app, source); vm.closeDrawer() } },
                        actions = rememberAppActions(app, state, vm),
                        drag = remember(app, vm) { vm.homeDrag.dragOf(app, DragOrigin.DRAWER, onDropped = vm::closeDrawer) },
                    )
                }
            }
        }
        SuggestionDivider(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SuggestionDivider(modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    Box(modifier.fillMaxWidth().height(1.dp).background(tokens.drawerContentColor.copy(alpha = 0.12f)))
}

/**
 * Ranks the suggestions while the drawer is out of sight (warm-up, after each launch, each return home) and
 * keeps that order while it is open or sliding, so the row is in place before the first frame of an opening: ranking on open
 * inserted the row a few frames into the animation, composing it and shifting the grid mid-slide, and could
 * reshuffle it under the finger.
 */
@Composable
private fun rememberFrozenSuggestionKeys(state: UiState, accessibleApps: List<AppEntry>, drawerSeen: Boolean, enabled: Boolean): List<String> {
    var keys by remember { mutableStateOf<List<String>>(emptyList()) }
    // Each return home re-ranks, so time-of-day suggestions follow the clock between launches.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(drawerSeen, enabled, state.appsLoaded, accessibleApps, state.launchCounts, state.launchHistory, resumed) {
        if (!enabled) {
            keys = emptyList()
        } else if (state.appsLoaded && SuggestedApps.mayRerank(drawerSeen, showing = keys.isNotEmpty())) {
            keys = withContext(Dispatchers.Default) {
                SuggestedApps.rank(
                    candidates = accessibleApps.filterNot { it.profilePaused },
                    counts = state.launchCounts,
                    history = state.launchHistory,
                    nowMillis = System.currentTimeMillis(),
                    limit = accessibleApps.size,
                ).map { it.key }
            }
        }
    }
    return if (enabled) keys else emptyList()
}

/** Slim edge scrubber for the alphabetical grid: touch or drag along it to jump straight to a letter. */
@Composable
private fun RowScope.GridScrubber(letters: GridLetters, gridState: LazyGridState, onLeft: Boolean, headerItems: Int) {
    val tokens = LocalStyleTokens.current
    LetterScrubber(
        letters = letters.letters,
        onLetter = { letter -> letters.positionOf(letter)?.let { gridState.requestScrollToItem(it + headerItems) } },
        modifier = Modifier.fillMaxHeight(0.8f).align(Alignment.CenterVertically),
        bubbleOnLeft = !onLeft,
        color = if (tokens.drawerOnWallpaper) tokens.drawerContentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ListResults(
    state: UiState,
    vm: LauncherViewModel,
    results: ImmutableList<AppEntry>,
    query: String,
    listState: LazyListState,
    suggestions: ImmutableList<AppEntry>,
    showScrubber: Boolean = true,
    onWallpaper: Boolean = false,
    contentColor: Color = LocalStyleTokens.current.drawerContentColor,
) {
    val tokens = LocalStyleTokens.current
    val settings = state.settings
    val vertical = settings.vertical
    val isVerticalMode = settings.layoutMode == LayoutMode.VERTICAL
    val smallestWidthDp = rememberSmallestWidthDp()
    val isTablet = OrientationPolicy.isLargeScreen(smallestWidthDp)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val locale = LocalLocale.current.platformLocale
    val searching = query.isNotBlank()
    val sectioned = !searching && settings.drawer.sort == DrawerSort.ALPHABETICAL
    val sectionsState = remember(results, sectioned, locale) { mutableStateOf(AppSections.empty()) }
    val sections by sectionsState
    LaunchedEffect(sectionsState) {
        sectionsState.value = withContext(Dispatchers.Default) {
            if (!sectioned) AppSections(results.map { SectionItem.App(it) }, emptyMap()) else AppSections.build(results, LetterIndex(locale))
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scrubberOnLeft = when (vertical.scrubberSide) {
        ScrubberSide.LEFT -> true
        ScrubberSide.RIGHT -> false
        ScrubberSide.AUTO -> rtl
    }
    val scrubberFirst = scrubberOnLeft != rtl
    val showIcons = if (isVerticalMode) vertical.showsIcons(settings.style) else true
    val textAlignment = vertical.effectiveTextAlignment(settings.style)
    val headerColor = if (onWallpaper) contentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary
    // A short "Suggested" section ahead of the alphabet: a header plus a few rows shift the scrubber's positions.
    val suggestedRows = remember(sectioned, suggestions) {
        if (sectioned) suggestions.take(SuggestedApps.LIST_LIMIT) else emptyList()
    }
    val headerItems = if (suggestedRows.isEmpty()) 0 else suggestedRows.size + 1
    val renderScrubber = showScrubber && sectioned

    Row(Modifier.fillMaxSize()) {
        if (renderScrubber && scrubberFirst) DrawerScrubber(sections, listState, scrubberOnLeft, headerItems)
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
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
            // In Vertical List mode, match VerticalHome's exact Niagara icon size & airy typography pixel-for-pixel.
            val rowIconDp = if (isVerticalMode) profile.preferredIconDp * NiagaraMetrics.ICON_FACTOR * 0.85f else metrics.iconDp * 0.8f
            val rowLabelSp = if (isVerticalMode) {
                NiagaraMetrics.labelSp(profile.listLabelSp, NiagaraRowRole.BROWSE, showIcons)
            } else {
                metrics.listLabelSp
            }
            val rowPadDp = if (isVerticalMode) profile.rowPaddingDp / 2f else metrics.rowPaddingDp / 2f
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = if (isVerticalMode) 12.dp else 8.dp, vertical = 8.dp),
                cacheWindow = AppListCacheWindow,
            ) {
                if (suggestedRows.isNotEmpty()) {
                    item(key = "suggested-header", contentType = "header") {
                        Text(
                            stringResource(R.string.drawer_suggested_section),
                            color = headerColor.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontFamily = tokens.fontFamily,
                            modifier = Modifier.padding(start = if (isVerticalMode) NiagaraMetrics.RowStart else 12.dp, top = 6.dp, bottom = 2.dp),
                        )
                    }
                    items(suggestedRows, key = { "suggested-${it.key}" }, contentType = { "app" }) { app ->
                        DrawerListAppRow(
                            app = app,
                            state = state,
                            vm = vm,
                            iconSizeDp = rowIconDp,
                            labelSp = rowLabelSp,
                            verticalPaddingDp = rowPadDp,
                            showIcon = showIcons,
                            niagaraStyle = isVerticalMode,
                            onWallpaper = onWallpaper,
                            contentColor = contentColor,
                        )
                    }
                }
                items(
                    sections.items,
                    contentType = { if (it is SectionItem.Header) "header" else "app" },
                    key = {
                        when (it) {
                            is SectionItem.Header -> "h-${it.letter}"
                            is SectionItem.App -> it.app.key
                        }
                    },
                ) { item ->
                    when (item) {
                        is SectionItem.Header -> if (isVerticalMode) {
                            NiagaraLetterHeader(
                                letter = item.letter,
                                modifier = Modifier.semantics { heading() },
                                textAlignment = textAlignment,
                                showIcons = showIcons,
                            )
                        } else {
                            Text(
                                item.letter,
                                color = headerColor,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .padding(start = 12.dp, top = 14.dp, bottom = 2.dp)
                                    .semantics { heading() },
                            )
                        }
                        is SectionItem.App -> DrawerListAppRow(
                            app = item.app,
                            state = state,
                            vm = vm,
                            iconSizeDp = rowIconDp,
                            labelSp = rowLabelSp,
                            verticalPaddingDp = rowPadDp,
                            showIcon = showIcons,
                            niagaraStyle = isVerticalMode,
                            onWallpaper = onWallpaper,
                            contentColor = contentColor,
                        )
                    }
                }
                if (searching && settings.webSearchAllowed) {
                    item(key = "web-search", contentType = "web-search") { WebSearchRow(query, vm) }
                }
                if (HiddenAppsModel.showDrawerSection(settings, query)) {
                    item(key = "hidden-apps", contentType = "hidden-apps") {
                        HiddenAppsDrawerSection(state, vm, colour = contentColor)
                    }
                }
            }
        }
        if (renderScrubber && !scrubberFirst) DrawerScrubber(sections, listState, scrubberOnLeft, headerItems)
    }
}

@Composable
internal fun DrawerListAppRow(
    app: AppEntry,
    state: UiState,
    vm: LauncherViewModel,
    iconSizeDp: Float,
    labelSp: Float,
    verticalPaddingDp: Float,
    showIcon: Boolean,
    /** The search text in the box; the part of the label it matched is bolded. Empty outside search. */
    highlightQuery: String = "",
    /** Matches VerticalHome's airy Niagara typography & padding when in List mode. */
    niagaraStyle: Boolean = false,
    onWallpaper: Boolean = LocalStyleTokens.current.drawerOnWallpaper,
    contentColor: Color = LocalStyleTokens.current.drawerContentColor,
) {
    val tokens = LocalStyleTokens.current
    val base = if (niagaraStyle) {
        val spec = NiagaraMetrics.labelSpec(
            labelSp = labelSp,
            role = NiagaraRowRole.BROWSE,
            showIcons = showIcon,
            baseWeight = tokens.labelWeight,
            contrastBoost = tokens.contrastBoost,
        )
        TextStyle(
            fontSize = spec.fontSizeSp.sp,
            lineHeight = spec.lineHeightSp.sp,
            fontWeight = spec.fontWeight,
            fontFamily = tokens.fontFamily,
            letterSpacing = spec.letterSpacingSp?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
        )
    } else {
        TextStyle(fontSize = labelSp.sp, fontWeight = tokens.labelWeight, fontFamily = tokens.fontFamily)
    }
    val drag = if (state.settings.layoutMode == LayoutMode.GRID) {
        remember(app, vm) { vm.homeDrag.dragOf(app, DragOrigin.DRAWER, onDropped = vm::closeDrawer) }
    } else {
        null
    }
    AppTarget(
        onClick = remember(app, vm) { { source: AppLaunchSource? -> vm.launch(app, source); vm.closeDrawer() } },
        actions = rememberAppActions(app, state, vm),
        modifier = Modifier.fillMaxWidth(),
        headerApp = app,
        drag = drag,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = if (niagaraStyle) NiagaraMetrics.RowStart else 12.dp, vertical = verticalPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NiagaraMetrics.IconGap),
        ) {
            if (showIcon) AppIcon(app, iconSizeDp.dp, modifier = it)
            Text(
                text = rememberHighlightedLabel(app.label, highlightQuery),
                style = if (onWallpaper) wallpaperTextStyle(base, contentColor) else base.copy(color = contentColor),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).then(if (showIcon) Modifier else it),
            )
        }
    }
}

@Composable
private fun RowScope.DrawerScrubber(
    sections: AppSections,
    listState: LazyListState,
    onLeft: Boolean,
    headerItems: Int,
) {
    val tokens = LocalStyleTokens.current
    LetterScrubber(
        letters = sections.letters,
        onLetter = { letter -> sections.positionOf(letter)?.let { listState.requestScrollToItem(it + headerItems) } },
        modifier = Modifier.fillMaxHeight(0.7f).align(Alignment.CenterVertically),
        bubbleOnLeft = !onLeft,
        color = if (tokens.drawerOnWallpaper) tokens.drawerContentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SearchField(
    query: TextFieldState,
    onClose: () -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    listSearchStyle: Boolean = false,
) {
    val tokens = LocalStyleTokens.current
    val hint = stringResource(R.string.search_everything)
    // Only offered when the device has something to answer it (a recognizer or the assistant).
    val voice = rememberVoiceSearch { query.setTextAndPlaceCursorAtEnd(it) }
    val searchSurface = tokens.homeSearchSurface
    val foreground = if (listSearchStyle) searchSurface.content else tokens.onContainer
    val containerMod = if (listSearchStyle) {
        Modifier.homeSurface(searchSurface)
    } else {
        Modifier.styledContainer(searchSurface.corner)
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (listSearchStyle) 46.dp else 52.dp)
            .then(containerMod)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = foreground.copy(alpha = if (tokens.contrastBoost) 1f else 0.78f),
            modifier = Modifier.size(if (listSearchStyle) 20.dp else 22.dp),
        )
        BasicTextField(
            state = query,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(color = foreground, fontSize = if (listSearchStyle) 15.sp else 16.sp, fontFamily = tokens.fontFamily),
            cursorBrush = SolidColor(if (listSearchStyle) foreground else MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
                autoCorrectEnabled = false,
            ),
            onKeyboardAction = KeyboardActionHandler { onSubmit() },
            decorator = { innerTextField ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.text.isEmpty()) {
                        Text(
                            hint,
                            color = foreground.copy(alpha = if (tokens.contrastBoost) 1f else 0.72f),
                            fontSize = if (listSearchStyle) 15.sp else 16.sp,
                            fontFamily = tokens.fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .semantics { contentDescription = hint },
        )
        if (voice != null && query.text.isEmpty()) {
            IconButton(onClick = voice) {
                Icon(MicIcon, contentDescription = stringResource(R.string.action_voice_search), tint = foreground)
            }
        }
        IconButton(onClick = onClose) {
            if (query.text.isEmpty()) {
                Icon(
                    if (listSearchStyle) Icons.Filled.Clear else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.action_close_drawer),
                    tint = foreground,
                )
            } else {
                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear_search), tint = foreground)
            }
        }
    }
}

private data class QueryResults(
    val query: String = "",
    val results: ImmutableList<SearchResult> = emptyList<SearchResult>().toImmutableList(),
)
