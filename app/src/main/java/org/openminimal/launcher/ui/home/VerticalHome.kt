package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.AppListCacheWindow
import org.openminimal.launcher.ui.components.rememberAppActions
import android.content.res.Resources
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import org.openminimal.launcher.ui.components.rememberNotificationPreviews
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppProfile
import org.openminimal.launcher.data.DrawerApps
import org.openminimal.launcher.data.DrawerSort
import org.openminimal.launcher.data.FavoritesFill
import org.openminimal.launcher.data.FavoritesPresentation
import org.openminimal.launcher.data.HiddenAppsModel
import org.openminimal.launcher.data.HorizontalSwipeAction
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LetterIndex
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.data.ProfileTab
import org.openminimal.launcher.data.RestoredWidgetPlaceholders
import org.openminimal.launcher.data.ScrubberSide
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.ListPosition
import org.openminimal.launcher.data.StarterApps
import org.openminimal.launcher.data.VerticalFolderStyle
import org.openminimal.launcher.data.favoriteAppKeys
import org.openminimal.launcher.data.folder
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.AppDrag
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LetterScrubber
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.SearchPill
import org.openminimal.launcher.ui.components.editModeOutline
import org.openminimal.launcher.ui.components.onVerticalHomeHorizontalSwipes
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.components.rememberVoiceSearch
import org.openminimal.launcher.ui.customize.HomeElement
import org.openminimal.launcher.ui.customize.elementCustomizeActionRes
import org.openminimal.launcher.ui.drawer.AppSections
import org.openminimal.launcher.ui.drawer.HiddenAppsDrawerSection
import org.openminimal.launcher.ui.drawer.SectionItem
import org.openminimal.launcher.ui.theme.FrostedSheetContent
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.widgets.WidgetController
import org.openminimal.launcher.ui.widgets.WidgetPicker
import org.openminimal.launcher.ui.widgets.exitWidgetEditOnTap
import org.openminimal.launcher.ui.widgets.rememberRestoredProviders

/** Clock, widgets, favorites and the alphabetical index share a single scroll surface. */
@Composable
internal fun VerticalHome(
    state: UiState,
    vm: LauncherViewModel,
    widgets: WidgetController,
    listState: LazyListState,
    onEditFavorites: () -> Unit,
    editMode: Boolean = false,
    activeEditElement: HomeElement? = null,
    onCustomizeElement: (HomeElement) -> Unit = {},
) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    val vertical = settings.vertical
    val profiles by vm.workProfiles.collectAsStateWithLifecycle()
    val profilesBySerial = remember(profiles) { profiles.associateBy { it.serial } }
    val profileInfos = remember(profiles) { profiles.map { it.toVerticalProfileInfo() } }
    val showPrivate = settings.drawer.showPrivateSpace
    val folderDefaults = settings.appearance.defaultFolderAppearance
    val availableProfileTabs = remember(profileInfos, showPrivate) {
        VerticalAllAppsProfiles.availableTabs(profileInfos, showPrivate)
    }
    var selectedProfileTab by remember(vm.homeResetToken) { mutableStateOf(ProfileTab.PERSONAL) }
    LaunchedEffect(availableProfileTabs) {
        val resolved = VerticalAllAppsProfiles.resolveTab(selectedProfileTab, availableProfileTabs)
        if (resolved != selectedProfileTab) selectedProfileTab = resolved
    }
    val activeProfileTab = VerticalAllAppsProfiles.resolveTab(selectedProfileTab, availableProfileTabs)
    val activeTabProfiles = remember(profileInfos, showPrivate, activeProfileTab) {
        VerticalAllAppsProfiles.profilesForTab(profileInfos, showPrivate, activeProfileTab)
    }
    val activeTabPaused = remember(profileInfos, showPrivate, activeProfileTab) {
        VerticalAllAppsProfiles.isTabPaused(profileInfos, showPrivate, activeProfileTab)
    }
    val personalApps = remember(state.apps, profileInfos, showPrivate) {
        VerticalAllAppsProfiles.appsForTab(state.apps, profileInfos, showPrivate, ProfileTab.PERSONAL)
    }
    val activeProfileApps = remember(state.apps, profileInfos, showPrivate, activeProfileTab, activeTabPaused) {
        if (activeTabPaused) emptyList()
        else VerticalAllAppsProfiles.appsForTab(state.apps, profileInfos, showPrivate, activeProfileTab)
    }
    val favoriteAppKeySet = remember(vertical.favorites, vertical.folders) {
        vertical.favoriteAppKeys().toHashSet()
    }
    val favorites = remember(vertical.favorites, vertical.folders, state.apps, state.shortcuts, profilesBySerial, showPrivate, folderDefaults) {
        fun visible(app: AppEntry) = app.canShowAsFavorite(profilesBySerial, showPrivate)
        vertical.favorites.mapNotNull { key ->
            val folder = vertical.folder(key)
            if (folder == null) {
                state.app(key)?.takeIf(::visible)?.let { VerticalFavorite.App(it) }
            } else {
                val members = state.resolve(folder.apps).filter(::visible)
                if (members.isEmpty()) null else VerticalFavorite.Group(folder.withDefaults(folderDefaults), members)
            }
        }
    }
    val favoriteOrder = remember(favorites) { favorites.map { it.key } }
    val drag = vm.verticalFavoriteDrag
    val haptics = LocalLauncherHaptics.current
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val onHome = !vm.drawerOpen && vm.settingsPage == null
    val canDrag = !editMode && !widgets.editing && onHome
    // Kept separate from canDrag: swiping only opens the app menu, so a locked layout still allows it.
    val canSwipeMenu = vertical.swipeAppActions && !editMode && !widgets.editing && onHome && !drag.active
    var expandedGroup by remember(vm.homeResetToken) { mutableStateOf<String?>(null) }
    val popupFolders = vertical.folderStyle == VerticalFolderStyle.POPUP
    var groupingFavorite by remember(vm.homeResetToken) { mutableStateOf<AppEntry?>(null) }
    val canGroup = favorites.size > 1
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val locale = LocalLocale.current.platformLocale
    val smallestWidthDp = rememberSmallestWidthDp()
    val activity = androidx.activity.compose.LocalActivity.current
    val classicWidgets by widgets.state.collectAsStateWithLifecycle()
    val verticalWidgets by widgets.verticalState.collectAsStateWithLifecycle()
    val restoredSetup = classicWidgets.restoredSetup
    val allWidgetPlacements = remember(classicWidgets.items, verticalWidgets.items) {
        (classicWidgets.items + verticalWidgets.items).map { it.placement }
    }
    val verticalPlaceholders = remember(restoredSetup, allWidgetPlacements) {
        RestoredWidgetPlaceholders.verticalPlaceholders(restoredSetup, allWidgetPlacements)
    }
    val resolvedVerticalProviders = rememberRestoredProviders(
        placeholders = verticalPlaceholders,
        allApps = state.allApps,
        refreshKey = verticalWidgets to vm.widgetProviderRevision,
    )
    val appsByPackageProfile = remember(state.allApps) {
        state.allApps.filterNot { it.isShortcut }.associateBy { it.packageName to it.profileSerial }
    }
    val sectionsState = remember(activeProfileApps, locale) { mutableStateOf(AppSections.empty()) }
    val sections = sectionsState.value
    LaunchedEffect(sectionsState) {
        sectionsState.value = withContext(Dispatchers.Default) {
            AppSections.build(DrawerApps.sort(activeProfileApps, DrawerSort.ALPHABETICAL, locale = locale), LetterIndex(locale))
        }
    }
    val scrubberOnLeft = when (vertical.scrubberSide) {
        ScrubberSide.LEFT -> true
        ScrubberSide.RIGHT -> false
        ScrubberSide.AUTO -> rtl
    }
    val context = LocalContext.current
    WallpaperOffsetEffect()
    val fill = FavoritesPresentation.fill(favorites.size)
    val starters by produceState(emptyList<String>(), fill, personalApps) {
        value = if (fill == FavoritesFill.EMPTY) {
            withContext(Dispatchers.Default) { StarterApps.resolve(context, personalApps) }
        } else emptyList()
    }
    val introCount = verticalIntroFavoriteCount(favorites.size)
    val firstPageFavorites = remember(favorites, introCount) { favorites.take(introCount) }
    val remainingFavorites = remember(favorites, introCount) { favorites.drop(introCount) }
    val hasProfileTabs = availableProfileTabs.isNotEmpty()
    val hasProfilePauseRow = activeProfileTab.kind != null && activeTabProfiles.isNotEmpty()
    val allAppsStart = VerticalListLayout.allAppsStart(remainingFavorites.size)
    val allAppsHeaderCount = VerticalListLayout.allAppsHeaderCount(hasProfileTabs, hasProfilePauseRow)
    val sectionsStart = VerticalListLayout.sectionsStart(remainingFavorites.size, allAppsHeaderCount)
    val scrolledIntoAllApps by remember(listState, allAppsStart) {
        derivedStateOf { VerticalListLayout.isScrolledIntoAllApps(listState.firstVisibleItemIndex, allAppsStart) }
    }
    val showHidden = HiddenAppsModel.showDrawerSection(settings, "")
    val allAppsLabel = stringResource(R.string.action_open_all_apps)
    val searchLabel = stringResource(R.string.search_apps)
    val customizeSearchLabel = stringResource(R.string.inplace_action_customize_search)
    val customizeListLabel = stringResource(R.string.inplace_action_customize_list)
    val showAllApps: () -> Unit = {
        if (canDrag && !drag.active && (sections.items.isNotEmpty() || hasProfileTabs || showHidden)) {
            listState.requestScrollToItem(allAppsStart)
        }
    }
    val openSearch: () -> Unit = { vm.openDrawer(focusSearch = true) }
    // Height of the search bar when it sits at the bottom, so the floating button rests above it, not on it.
    var bottomSearchPx by remember { mutableIntStateOf(0) }
    // Same recognizer as the drawer's own mic; without one the pill keeps its open-drawer arrow.
    val voice = rememberVoiceSearch(vm::searchByVoice)

    LaunchedEffect(drag, favoriteOrder, canDrag) {
        if (canDrag) drag.orderChanged(favoriteOrder) else drag.cancel()
        if (expandedGroup?.let { it !in favoriteOrder } == true) expandedGroup = null
    }
    SideEffect {
        drag.rtl = rtl
        drag.groupingLane = with(density) { 96.dp.toPx() }
        drag.removeSlack = with(density) { 24.dp.toPx() }
    }
    LaunchedEffect(drag, listState, density, drag.active) {
        if (!drag.active) return@LaunchedEffect
        val edge = with(density) { 56.dp.toPx() }
        val scrollSpeed = with(density) { 560.dp.toPx() }
        var previousFrame = withFrameNanos { it }
        while (drag.active) {
            val frame = withFrameNanos { it }
            val seconds = ((frame - previousFrame) / 1e9f).coerceIn(0f, 0.032f)
            previousFrame = frame
            val step = drag.edgeScroll(edge, scrollSpeed * seconds)
            // Recheck when edge scrolling moves rows under a stationary finger.
            if (step != 0f && listState.scrollBy(step) != 0f) drag.refreshDestination()
        }
    }
    LaunchedEffect(drag, haptics) {
        snapshotFlow { drag.destination }.collect {
            if (drag.active && it != null) haptics.perform(LauncherHaptic.DRAG_STEP)
        }
    }
    LaunchedEffect(listState, showHidden, vm.hiddenUnlocked) {
        if (!vm.hiddenUnlocked) return@LaunchedEffect
        snapshotFlow { showHidden && listState.layoutInfo.visibleItemsInfo.any { it.key == VERTICAL_HIDDEN_APPS } }
            .collect { visible -> if (!visible && !vm.drawerOpen) vm.lockHidden(leavingSection = true) }
    }
    DisposableEffect(drag) {
        onDispose {
            drag.cancel()
            drag.rows.clear()
            drag.childRows.clear()
            drag.groupHeaderHeights.clear()
            drag.viewport = null
            if (!vm.drawerOpen) vm.lockHidden(leavingSection = true)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        drag.cancel()
        // A pop-up folder is a transient card, like an app menu: launching from it (or leaving home) closes it.
        if (popupFolders) expandedGroup = null
    }
    BackHandler(enabled = expandedGroup != null && !drag.active && onHome) { expandedGroup = null }
    BackHandler(enabled = drag.active) { drag.cancel() }

    val scrubScope = rememberCoroutineScope()
    // Where the scrub last sent the list. Letting go lands it there exactly, even if a fling or a relayout (the
    // keyboard going away) moved it in between; a plain holder, as only the scrubber's callbacks use it.
    val scrubTarget = remember { intArrayOf(-1) }
    // The section at the top of the list while it scrolls by hand. Read only in the scrubber's derived state, so
    // scrolling within a section recomposes nothing here.
    val passiveLetter: () -> String? = remember(listState, sectionsState, sectionsStart) {
        {
            VerticalListLayout.sectionOffsetAt(listState.firstVisibleItemIndex, sectionsStart)
                ?.let { sectionsState.value.letterAt(it) }
        }
    }

    @Composable
    fun RowScope.Scrubber() {
        val scrubbable = canDrag && !drag.active
        LetterScrubber(
            letters = sections.letters,
            onLetter = { letter ->
                if (scrubbable) {
                    sections.positionOf(letter)?.let {
                        scrubTarget[0] = sectionsStart + it
                        listState.requestScrollToItem(sectionsStart + it)
                    }
                }
            },
            onFavorites = {
                if (scrubbable) {
                    scrubTarget[0] = 0
                    listState.requestScrollToItem(0)
                }
            },
            onSearch = if (vertical.scrubberSearchAnchor) ({ if (scrubbable) openSearch() }) else null,
            onRelease = {
                val target = scrubTarget[0]
                scrubTarget[0] = -1
                // scrollToItem takes the scroll mutex, so it also stops a fling the scrub started over.
                if (target >= 0 && scrubbable) scrubScope.launch { listState.scrollToItem(target) }
            },
            onCancel = { scrubTarget[0] = -1 },
            passiveLetter = passiveLetter,
            autoHide = vertical.scrubberAutoHide,
            listScrolling = { listState.isScrollInProgress },
            modifier = Modifier.fillMaxHeight(0.72f).align(Alignment.CenterVertically),
            bubbleOnLeft = !scrubberOnLeft,
            color = tokens.onWallpaper.copy(alpha = 0.7f),
            // The scrubber itself drops the wave under Reduce motion (settings or system animator scale).
            wave = true,
            // Home or widget edit mode, or a held favorite: the list does not move, so the strip must not wave or tick.
            enabled = scrubbable,
        )
    }

    @Composable
    fun HomeSearch(modifier: Modifier) {
        SearchPill(
            onSearch = if (editMode) ({ onCustomizeElement(HomeElement.SEARCH) }) else openSearch,
            onOpenDrawer = if (editMode) ({ onCustomizeElement(HomeElement.SEARCH) }) else showAllApps,
            onLongClick = if (editMode) null else ({ onCustomizeElement(HomeElement.SEARCH) }),
            longClickLabel = customizeSearchLabel,
            customizeActionLabel = customizeSearchLabel,
            onVoice = voice.takeUnless { editMode },
            listStyle = true,
            // While a widget is selected, the first tap anywhere else only leaves that mode.
            modifier = modifier.exitWidgetEditOnTap(widgets).editModeOutline(
                active = editMode,
                corner = tokens.homeSearchSurface.corner,
                selected = activeEditElement == HomeElement.SEARCH,
            ),
        )
    }

    val showIcons = vertical.showsIcons(settings.style)
    val textAlignment = vertical.effectiveTextAlignment(settings.style)

    @Composable
    fun EditableElement(element: HomeElement, content: @Composable () -> Unit) {
        Box(Modifier.fillMaxWidth().editModeOutline(active = editMode, selected = activeEditElement == element)) {
            content()
            if (editMode) {
                val label = stringResource(elementCustomizeActionRes(element))
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(role = Role.Button, onClickLabel = label, onClick = { onCustomizeElement(element) })
                        .semantics { contentDescription = label },
                )
            }
        }
    }

    LaunchedEffect(editMode) {
        if (editMode) listState.requestScrollToItem(0)
    }
    val gestures = settings.gestures
    val horizontalSwipeBusy = editMode || activeEditElement != null || widgets.editing || widgets.dragging || drag.active || !onHome
    val notificationsActionLabel = stringResource(R.string.gesture_action_notifications)
    val offerNotificationsAction = gestures.verticalSwipeLeft == HorizontalSwipeAction.OPEN_NOTIFICATIONS ||
        gestures.verticalSwipeRight == HorizontalSwipeAction.OPEN_NOTIFICATIONS
    val handleHorizontalLeft: (() -> Unit)? = if (gestures.verticalSwipeLeft == HorizontalSwipeAction.NONE) {
        null
    } else {
        { vm.onHomeHorizontalSwipe(gestures.verticalSwipeLeft, horizontalSwipeBusy) }
    }
    val handleHorizontalRight: (() -> Unit)? = if (gestures.verticalSwipeRight == HorizontalSwipeAction.NONE) {
        null
    } else {
        { vm.onHomeHorizontalSwipe(gestures.verticalSwipeRight, horizontalSwipeBusy) }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .onGloballyPositioned { overlayOrigin = it.positionInRoot() }
            .onVerticalHomeHorizontalSwipes(
                enabled = !horizontalSwipeBusy,
                scrubberOnLeft = scrubberOnLeft,
                onSwipeLeft = handleHorizontalLeft,
                onSwipeRight = handleHorizontalRight,
            ),
    ) {
        val profile = LauncherDeviceProfile.resolve(
            windowWidthDp = maxWidth.value,
            windowHeightDp = maxHeight.value,
            smallestWidthDp = smallestWidthDp,
            settings = settings,
            fontScale = density.fontScale,
        )
        val favoriteSp = NiagaraMetrics.labelSp(profile.listLabelSp, NiagaraRowRole.FAVORITE, showIcons)
        val folderAppSp = NiagaraMetrics.labelSp(profile.listLabelSp, NiagaraRowRole.FOLDER_APP, showIcons)
        val browseSp = NiagaraMetrics.labelSp(profile.listLabelSp, NiagaraRowRole.BROWSE, showIcons)
        val iconSize = (profile.preferredIconDp * NiagaraMetrics.ICON_FACTOR).dp
        val favoritePadding = (profile.rowPaddingDp * NiagaraMetrics.FAVORITE_PADDING_FACTOR).dp
        // Edit mode adds no content of its own: an empty widget area draws nothing even there, so a hidden clock
        // with no widgets must stay single-pane or the left pane would be blank.
        val hasHeaderPaneContent = verticalHeaderPaneHasContent(
            vertical.clock.visible,
            vertical.showWidgets,
            verticalWidgets.items.size + verticalPlaceholders.size,
        )
        val twoPane = profile.verticalHomeTwoPane && hasHeaderPaneContent

        // Rotating or resizing across the single/two-pane boundary moves the list node; cancel any active drag cleanly.
        LaunchedEffect(drag, twoPane) { drag.cancel() }

        /**
         * An app in the open folder [group] (inline or pop-up): held, it reorders within the folder while over it,
         * and otherwise leaves the folder (among the favorites) or goes to Remove.
         */
        @Composable
        fun folderAppDrag(group: VerticalFavorite.Group, app: AppEntry): FolderAppDrag {
            val folderKey = group.key
            val appKey = app.key
            val container = LocalPinnableContainer.current
            DisposableEffect(appKey) { onDispose { drag.childRows.remove(appKey) } }
            val childShift = animateFloatAsState(
                drag.childShift(appKey),
                if (reduceMotion) snap() else spring(stiffness = 750f),
                label = "folder-app-slot",
            )
            val reorder = if (canDrag) AppDrag(
                start = { finger, _ ->
                    drag.start(appKey, favoriteOrder, listOf(appKey), finger, container, folder = folderKey, folderApps = group.members.map { it.key })
                },
                move = { finger -> drag.move(appKey, finger) },
                finish = { released, cancelled ->
                    val rejected = released && !cancelled && drag.outsideStrip
                    // Dragged off the pop-up card, the app is done with it: the card closes after the drop.
                    val leftPopup = drag.leftPopup
                    when (val drop = drag.finish(appKey, released && !cancelled)) {
                        is FavoriteDrop.Reorder -> {
                            haptics.perform(LauncherHaptic.DROP_CONFIRM)
                            vm.moveVerticalFolderApp(appKey, drop.key)
                        }
                        is FavoriteDrop.MoveOut -> {
                            haptics.perform(LauncherHaptic.DROP_CONFIRM)
                            vm.moveVerticalFavoriteOut(appKey, drop.anchor, drop.after)
                        }
                        is FavoriteDrop.Group -> {
                            haptics.perform(LauncherHaptic.FOLDER_CREATE)
                            vm.groupVerticalFolderApp(appKey, drop.key)
                        }
                        FavoriteDrop.Remove -> {
                            haptics.perform(LauncherHaptic.DROP_CONFIRM)
                            vm.unplace(appKey, Placement.VERTICAL_FAVORITES)
                        }
                        is FavoriteDrop.Move, null -> if (rejected) haptics.perform(LauncherHaptic.INVALID_DROP)
                    }
                    if (leftPopup && expandedGroup == folderKey) expandedGroup = null
                },
            ) else null
            return FolderAppDrag(
                modifier = Modifier
                    .onPlaced { drag.childRows[appKey] = it }
                    .graphicsLayer {
                        translationY = childShift.value
                        alpha = if (drag.key == appKey) 0f else 1f
                    },
                drag = reorder,
            )
        }

        @Composable
        fun FavoriteRow(favorite: VerticalFavorite, index: Int) {
            val favoriteKey = favorite.key
            val container = LocalPinnableContainer.current
            val reorder = if (canDrag) AppDrag(
                start = { finger, _ ->
                    drag.start(favoriteKey, favoriteOrder, favorite.appKeys, finger, container)
                    // A held folder travels collapsed, as its ghost is drawn (see VerticalFavoriteDrag.start).
                    if (drag.key == favoriteKey && expandedGroup == favoriteKey) expandedGroup = null
                },
                move = { finger -> drag.move(favoriteKey, finger) },
                finish = { released, cancelled ->
                    val rejected = released && !cancelled && drag.outsideStrip
                    when (val drop = drag.finish(favoriteKey, released && !cancelled)) {
                        is FavoriteDrop.Move -> {
                            haptics.perform(LauncherHaptic.DROP_CONFIRM)
                            vm.moveVerticalFavorite(favoriteKey, drop.key)
                        }
                        is FavoriteDrop.Group -> {
                            haptics.perform(LauncherHaptic.FOLDER_CREATE)
                            vm.groupVerticalFavorite(favoriteKey, drop.key)
                        }
                        FavoriteDrop.Remove -> {
                            haptics.perform(LauncherHaptic.DROP_CONFIRM)
                            vm.unplace(favoriteKey, Placement.VERTICAL_FAVORITES)
                        }
                        is FavoriteDrop.MoveOut, is FavoriteDrop.Reorder, null -> if (rejected) haptics.perform(LauncherHaptic.INVALID_DROP)
                    }
                },
            ) else null
            DisposableEffect(favoriteKey) {
                onDispose {
                    drag.rows.remove(favoriteKey)
                    drag.groupHeaderHeights.remove(favoriteKey)
                }
            }
            // The drag measures rows from their coordinates when it needs them, so it only has to know them:
            // `onGloballyPositioned` here ran for every favorite on every scroll frame of the list.
            Box(Modifier.exitWidgetEditOnTap(widgets).onPlaced { drag.rows[favoriteKey] = it }) {
                val shift = key(index) {
                    animateFloatAsState(drag.shift(index), if (reduceMotion) snap() else spring(stiffness = 750f), label = "favorite-slot")
                }
                val lifted = drag.key == favoriteKey
                val grouping = (drag.destination as? FavoriteDrop.Group)?.key == favoriteKey
                Box(
                    Modifier.graphicsLayer {
                        translationY = shift.value
                        alpha = if (lifted) 0f else 1f
                    }.let { if (grouping) it.background(tokens.homeLabelColor.copy(alpha = 0.18f), RoundedCornerShape(14.dp)) else it },
                ) {
                    when (favorite) {
                        is VerticalFavorite.App -> {
                            val app = favorite.entry
                            val groupActions = remember(app, canGroup) {
                                { resources: Resources ->
                                    if (canGroup) listOf(
                                        MenuAction(
                                            resources.getString(R.string.folder_add_to_action),
                                            LauncherIcons.Folder,
                                            accessibilityOnly = true,
                                        ) { groupingFavorite = app },
                                    ) else emptyList()
                                }
                            }
                            Column {
                                NiagaraAppRow(
                                    app, favoriteSp, iconSize, favoritePadding, showIcons,
                                    onClick = { vm.launch(app, it) },
                                    actions = rememberAppActions(app, state, vm, Placement.VERTICAL_FAVORITES, groupActions),
                                    drag = reorder,
                                    swipeToMenu = canSwipeMenu,
                                    role = NiagaraRowRole.FAVORITE,
                                    textAlignment = textAlignment,
                                )
                                // Opt-in: off, this is null and the row keeps its count-only dot line.
                                val previews = rememberNotificationPreviews(app)
                                if (previews != null) {
                                    VerticalNotificationPreview(
                                        app,
                                        previews,
                                        indent = verticalPreviewIndent(showIcons, iconSize),
                                        textAlignment = textAlignment,
                                        modifier = Modifier.padding(bottom = favoritePadding / 2),
                                    )
                                }
                            }
                        }
                        is VerticalFavorite.Group -> VerticalFolderRow(
                            favorite, state, vm,
                            expanded = expandedGroup == favoriteKey,
                            onToggle = { expandedGroup = if (expandedGroup == favoriteKey) null else favoriteKey },
                            labelSp = favoriteSp, iconSize = iconSize, padding = favoritePadding, showIcon = showIcons,
                            modifier = Modifier.onSizeChanged { drag.groupHeaderHeights[favoriteKey] = it.height },
                            drag = reorder,
                            appDrag = { app -> folderAppDrag(favorite, app) },
                            swipeToMenu = canSwipeMenu,
                            folderAppLabelSp = folderAppSp,
                            textAlignment = textAlignment,
                            showMembers = !popupFolders,
                        )
                    }
                }
            }
        }

        @Composable
        fun HeaderContent(widgetWidthDp: Float) {
            Column {
                val clock = vertical.clock
                if (clock.visible) {
                    EditableElement(HomeElement.CLOCK) {
                        VerticalClockHeader(
                            modifier = Modifier.exitWidgetEditOnTap(widgets),
                            clock = clock,
                            hasCalendarPermission = vm.hasCalendarPermission,
                            onOpenClock = {
                                if (!vm.openClock(it)) {
                                    Toast.makeText(context, R.string.error_cannot_open_app, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenCalendar = vm::openCalendar,
                            onOpenEvent = { event, source -> vm.openCalendarEvent(event.eventId, event.startMillis, event.endMillis, source) },
                            onOpenAlarm = {
                                if (!vm.openClock(it)) {
                                    Toast.makeText(context, R.string.error_cannot_open_app, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCustomize = { onCustomizeElement(HomeElement.CLOCK) },
                            onToggleCollapsed = {
                                vm.update { it.copy(vertical = it.vertical.copy(clock = it.vertical.clock.copy(collapsed = !it.vertical.clock.collapsed))) }
                            },
                            textAlignment = textAlignment,
                        )
                    }
                }
                val hasNativeMediaWidget = vertical.showWidgets && verticalWidgets.items.any {
                    it.internal == org.openminimal.launcher.widget.InternalWidget.MEDIA_PLAYER
                }
                if (!hasNativeMediaWidget) {
                    VerticalMediaSlot(state, vm, Modifier.exitWidgetEditOnTap(widgets))
                }
                if (vertical.showWidgets && (verticalWidgets.items.isNotEmpty() || verticalPlaceholders.isNotEmpty())) {
                    EditableElement(HomeElement.WIDGETS) {
                        VerticalWidgetArea(
                            controller = widgets,
                            widthDp = widgetWidthDp,
                            state = state,
                            vm = vm,
                            onOpenSearch = openSearch,
                            modifier = Modifier.padding(start = NiagaraMetrics.RowStart, end = 12.dp, top = 8.dp, bottom = 4.dp),
                            placeholders = verticalPlaceholders,
                            resolvedProviders = resolvedVerticalProviders,
                            appsByPackageProfile = appsByPackageProfile,
                            onTapPlaceholder = { placeholder -> activity?.let { vm.setUpRestoredWidget(placeholder.id, it) } },
                            onDismissPlaceholder = { placeholder -> vm.dismissRestoredWidgetById(placeholder.id) },
                        )
                    }
                }
                if (editMode && !settings.lockHomeLayout) {
                    Box(Modifier.padding(start = NiagaraMetrics.RowStart, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
                        VerticalAddWidgetButton {
                            if (!vertical.showWidgets) vm.update { it.copy(vertical = it.vertical.copy(showWidgets = true)) }
                            widgets.showPicker()
                        }
                    }
                }
            }
        }

        @Composable
        fun FavoritesAndAppsList(includeHeader: Boolean, modifier: Modifier) {
            BoxWithConstraints(
                modifier.semantics {
                    customActions = buildList {
                        add(CustomAccessibilityAction(customizeListLabel) { onCustomizeElement(HomeElement.LIST); true })
                        add(CustomAccessibilityAction(allAppsLabel) { showAllApps(); true })
                        add(CustomAccessibilityAction(searchLabel) { openSearch(); true })
                        if (offerNotificationsAction) {
                            add(CustomAccessibilityAction(notificationsActionLabel) { vm.expandNotifications(); true })
                        }
                    }
                },
            ) {
                val viewportHeight = maxHeight
                val widthDp = maxWidth.value
                val widgetAreaWidthDp = (widthDp - NiagaraMetrics.RowStart.value - 12f).coerceAtLeast(1f)
                // In single-column mode the picker uses this column's aligned widget width; in two-pane mode the header pane reports its width.
                if (includeHeader) {
                    LaunchedEffect(widgets, widgetAreaWidthDp) { widgets.useVerticalArea(widgetAreaWidthDp) }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().onPlaced { drag.viewport = it },
                    userScrollEnabled = !editMode && !widgets.editing && !drag.active,
                    cacheWindow = AppListCacheWindow,
                ) {
                    item(key = "home", contentType = "home") {
                        // The favorites share the intro's alignment; only a very long list continues lazily below,
                        // and then the intro must not fill the screen or a gap would split the favorites.
                        // The intro can grow when the widgets or text need it.
                        Column(
                            Modifier.fillMaxWidth().let { if (remainingFavorites.isEmpty()) it.heightIn(min = viewportHeight) else it },
                            verticalArrangement = remember(vertical.listPosition) { FavoritesArrangement(vertical.listPosition) },
                        ) {
                            if (includeHeader) HeaderContent(widgetAreaWidthDp) else Spacer(Modifier.height(0.dp))
                            EditableElement(HomeElement.LIST) {
                                Column {
                                    if (fill == FavoritesFill.EMPTY) {
                                        Box(Modifier.exitWidgetEditOnTap(widgets)) {
                                            EmptyFavoritesPrompt(
                                                style = settings.style,
                                                onEdit = onEditFavorites,
                                                onSuggest = if (starters.isEmpty()) null else ({ vm.addStarterFavorites(starters) }),
                                                textAlignment = textAlignment,
                                            )
                                        }
                                    }
                                    firstPageFavorites.forEachIndexed { index, app -> key(app.key) { FavoriteRow(app, index) } }
                                }
                            }
                        }
                    }
                    itemsIndexed(remainingFavorites, key = { _, app -> "favorite-${app.key}" }, contentType = { _, _ -> "favorite" }) { index, app ->
                        FavoriteRow(app, firstPageFavorites.size + index)
                    }
                    if (hasProfileTabs) {
                        item(key = "vertical-profile-tabs", contentType = "profile-tabs") {
                            VerticalProfileStrip(
                                tabs = availableProfileTabs,
                                selected = activeProfileTab,
                                onSelect = { selectedProfileTab = it },
                                textAlignment = textAlignment,
                                modifier = Modifier.exitWidgetEditOnTap(widgets),
                            )
                        }
                    }
                    if (hasProfilePauseRow) {
                        val kind = activeProfileTab.kind
                        if (kind != null) {
                            item(key = "vertical-profile-pause", contentType = "profile-pause") {
                                VerticalProfilePauseRow(
                                    tab = activeProfileTab,
                                    paused = activeTabPaused,
                                    onToggle = { paused -> vm.setProfilesPaused(kind, paused) },
                                    modifier = Modifier.exitWidgetEditOnTap(widgets),
                                )
                            }
                        }
                    }
                    if (activeTabPaused) {
                        item(key = "vertical-profile-paused-message", contentType = "profile-paused-message") {
                            VerticalProfilePausedMessage(
                                tab = activeProfileTab,
                                textAlignment = textAlignment,
                                modifier = Modifier.exitWidgetEditOnTap(widgets),
                            )
                        }
                    } else {
                        items(
                            sections.items,
                            key = {
                                when (it) {
                                    is SectionItem.Header -> "letter-${activeProfileTab.name}-${it.letter}"
                                    is SectionItem.App -> "app-${it.app.key}"
                                }
                            },
                            contentType = { it::class },
                        ) { item ->
                            when (item) {
                                is SectionItem.Header -> NiagaraLetterHeader(
                                    item.letter,
                                    modifier = Modifier.semantics { heading() },
                                    textAlignment = textAlignment,
                                    showIcons = showIcons,
                                )
                                is SectionItem.App -> NiagaraAppRow(
                                    app = item.app,
                                    labelSp = browseSp,
                                    iconSize = iconSize * 0.85f,
                                    verticalPadding = (profile.rowPaddingDp / 2f).dp,
                                    showIcon = showIcons,
                                    onClick = { vm.launch(item.app, it) },
                                    actions = rememberAppActions(item.app, state, vm),
                                    swipeToMenu = canSwipeMenu,
                                    modifier = Modifier.exitWidgetEditOnTap(widgets),
                                    role = NiagaraRowRole.BROWSE,
                                    textAlignment = textAlignment,
                                    isFavorite = item.app.key in favoriteAppKeySet,
                                )
                            }
                        }
                    }
                    if (showHidden) item(key = VERTICAL_HIDDEN_APPS, contentType = "hidden-apps") {
                        Box(Modifier.exitWidgetEditOnTap(widgets)) {
                            HiddenAppsDrawerSection(
                                state,
                                vm,
                                colour = tokens.homeLabelColor,
                                showManage = !editMode && !widgets.editing,
                            )
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxSize()) {
            // The row's slots follow the layout direction, while the handedness setting is absolute.
            // Keep the scrubber on the outer screen edge in both single-column and two-pane layouts.
            val first = if (scrubberOnLeft) !rtl else rtl
            if (twoPane && first) Scrubber()
            if (twoPane) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier
                            .widthIn(max = 1040.dp)
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        BoxWithConstraints(
                            Modifier
                                .weight(0.42f)
                                .widthIn(max = 380.dp)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            val headerPaneWidthDp = (maxWidth.value - NiagaraMetrics.RowStart.value - 12f).coerceAtLeast(1f)
                            LaunchedEffect(widgets, headerPaneWidthDp) { widgets.useVerticalArea(headerPaneWidthDp) }
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState(), enabled = !widgets.editing && !drag.active)
                                    .padding(vertical = 12.dp),
                            ) {
                                HeaderContent(headerPaneWidthDp)
                            }
                        }
                        Box(Modifier.weight(0.58f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            Column(Modifier.widthIn(max = profile.verticalHomeMaxColumnWidthDp.dp).fillMaxSize()) {
                                if (settings.appearance.searchBarPosition == SearchBarPosition.TOP) {
                                    HomeSearch(Modifier.padding(top = 8.dp, bottom = 6.dp))
                                } else {
                                    Spacer(Modifier.height(8.dp))
                                }
                                FavoritesAndAppsList(includeHeader = false, modifier = Modifier.weight(1f).fillMaxWidth())
                                if (settings.appearance.searchBarPosition == SearchBarPosition.BOTTOM) {
                                    HomeSearch(Modifier.onSizeChanged { bottomSearchPx = it.height }.padding(top = 6.dp, bottom = 8.dp))
                                } else {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Single-column phone layout: HomeSearch spans full width cleanly above/below the list+scrubber row
                // so it aligns edge-to-edge with SearchField when tapped, with no lopsided gap over the scrubber.
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val searchMaxWidth = Modifier.widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp).fillMaxWidth()
                    if (settings.appearance.searchBarPosition == SearchBarPosition.TOP) {
                        HomeSearch(searchMaxWidth.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp))
                    } else {
                        Spacer(Modifier.height(12.dp))
                    }
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        if (first) Scrubber()
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            Column(
                                Modifier
                                    .widthIn(max = profile.verticalHomeMaxColumnWidthDp.dp)
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                            ) {
                                FavoritesAndAppsList(includeHeader = true, modifier = Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                        if (!first) Scrubber()
                    }
                    if (settings.appearance.searchBarPosition == SearchBarPosition.BOTTOM) {
                        HomeSearch(
                            searchMaxWidth
                                .onSizeChanged { bottomSearchPx = it.height }
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        )
                    } else {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            if (twoPane && !first) Scrubber()
        }
        // Niagara's floating button, on the side opposite the A–Z index so the two never share a corner. The
        // scrubber side is a physical edge (it already accounts for RTL), so the button mirrors with it.
        val searchAtBottom = settings.appearance.searchBarPosition == SearchBarPosition.BOTTOM
        val bottomFloatingPadding = if (searchAtBottom) with(density) { bottomSearchPx.toDp() } else 0.dp
        if (vertical.floatingSearchButton && canDrag && !drag.active) {
            FloatingSearchButton(
                onClick = openSearch,
                modifier = Modifier
                    .align(if (scrubberOnLeft) AbsoluteAlignment.BottomRight else AbsoluteAlignment.BottomLeft)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .padding(bottom = bottomFloatingPadding)
                    .zIndex(1f),
            )
        }
        if (popupFolders) {
            val open = expandedGroup?.let { key -> favorites.firstOrNull { it.key == key } as? VerticalFavorite.Group }
            VerticalFolderPopup(
                group = open?.takeIf { onHome && !editMode && !widgets.editing },
                anchor = {
                    expandedGroup?.let(drag.rows::get)?.takeIf { it.isAttached }?.let {
                        Rect(it.positionInRoot() - overlayOrigin, it.size.toSize())
                    }
                },
                state = state,
                vm = vm,
                drag = drag,
                titleSp = favoriteSp,
                labelSp = folderAppSp,
                iconSize = iconSize,
                padding = favoritePadding,
                showIcon = showIcons,
                textAlignment = textAlignment,
                swipeToMenu = canSwipeMenu,
                appDrag = { group, app -> folderAppDrag(group, app) },
                onDismiss = {
                    haptics.perform(LauncherHaptic.FOLDER_CLOSE)
                    expandedGroup = null
                },
                // Over the list and the floating button, under the held app's ghost and the Remove target.
                modifier = Modifier.matchParentSize().zIndex(1f),
            )
        }
        // Compact one-tap jump back to Favorites while browsing the A–Z list; horizontal inset keeps clear of both
        // the scrubber edge and the floating search button.
        AnimatedVisibility(
            visible = scrolledIntoAllApps && canDrag && !drag.active,
            enter = fadeIn(tween(if (reduceMotion) 0 else 160)),
            exit = fadeOut(tween(if (reduceMotion) 0 else 140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 76.dp, vertical = 16.dp)
                .padding(bottom = bottomFloatingPadding)
                .zIndex(1f),
        ) {
            ReturnToFavoritesButton(
                onClick = {
                    haptics.perform(LauncherHaptic.PAGE_SNAP)
                    scrubScope.launch {
                        if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                    }
                },
            )
        }
        val overlayWidthPx = constraints.maxWidth
        val heldFolder = drag.sourceFolder
        val held = drag.key?.let { key ->
            if (heldFolder == null) favorites.firstOrNull { it.key == key }
            else (favorites.firstOrNull { it.key == heldFolder } as? VerticalFavorite.Group)
                ?.members?.firstOrNull { it.key == key }?.let(VerticalFavorite::App)
        }
        if (held != null) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .zIndex(1f)
                    .width(with(density) { drag.origin.width.toDp() })
                    .graphicsLayer {
                        val position = drag.previewTopLeft - overlayOrigin
                        translationX = position.x
                        translationY = position.y
                        alpha = if (drag.destination == FavoriteDrop.Remove) 0.62f else 1f
                    }
                    .clearAndSetSemantics {},
            ) {
                when (held) {
                    is VerticalFavorite.App -> if (heldFolder == null) {
                        NiagaraAppRowContent(
                            held.entry,
                            favoriteSp,
                            iconSize,
                            favoritePadding,
                            showIcons,
                            role = NiagaraRowRole.FAVORITE,
                            textAlignment = textAlignment,
                        )
                    } else {
                        NiagaraAppRowContent(
                            held.entry,
                            folderAppSp,
                            iconSize * FOLDER_APP_ICON_FACTOR,
                            favoritePadding,
                            showIcons,
                            role = NiagaraRowRole.FOLDER_APP,
                            textAlignment = textAlignment,
                        )
                    }
                    is VerticalFavorite.Group -> VerticalFolderLabel(
                        held,
                        favoriteSp,
                        iconSize,
                        favoritePadding,
                        showIcons,
                        expanded = false,
                        textAlignment = textAlignment,
                    )
                }
            }
            DropTargetPill(
                label = stringResource(R.string.action_remove),
                icon = Icons.Filled.Close,
                hovered = drag.destination == FavoriteDrop.Remove,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // Physical, as the list's root bounds are: a layout-direction offset would mirror it in RTL.
                    .absoluteOffset {
                        // Over the favorites pane in two-pane landscape; phone portrait keeps the screen centre.
                        val shift = if (twoPane) drag.removeTargetShift(overlayOrigin.x, overlayWidthPx.toFloat()) else 0f
                        IntOffset(shift.roundToInt(), 0)
                    }
                    .zIndex(2f)
                    .padding(top = 8.dp)
                    .onGloballyPositioned {
                        drag.removeBounds = it.boundsInRoot()
                        drag.refreshDestination()
                    },
            )
        }
    }
    groupingFavorite?.let { app ->
        val targets = favorites.filterNot { it.key == app.key }
        if (targets.isNotEmpty() && app.key in favoriteOrder) {
            AddToFolderDialog(
                app = app,
                folders = targets.filterIsInstance<VerticalFavorite.Group>().map { it.folder to it.members },
                candidateApps = targets.filterIsInstance<VerticalFavorite.App>().map { it.entry },
                onSelectFolder = { vm.groupVerticalFavorite(app.key, it.key) },
                onCreateWithApp = { vm.groupVerticalFavorite(app.key, it.key) },
                onDismiss = { groupingFavorite = null },
            )
        }
    }
    widgets.grid?.let { WidgetPicker(widgets, it, settings.drawer.showPrivateSpace, verticalLayout = true) }
}

private const val VERTICAL_HIDDEN_APPS = "vertical-hidden-apps"

/**
 * Favorites drawn in the screen-tall intro block, which centres (or lowers) them under the clock as one list.
 * Enough to overflow any screen, so the alignment never matters past it; the rest of a very long list stays lazy.
 */
internal const val VERTICAL_INTRO_FAVORITES = 24

internal fun verticalIntroFavoriteCount(favorites: Int): Int = favorites.coerceIn(0, VERTICAL_INTRO_FAVORITES)

/** Whether the two-pane layout's left pane would show anything: the clock, or at least one widget while widgets are on. */
internal fun verticalHeaderPaneHasContent(clockVisible: Boolean, showWidgets: Boolean, widgetCount: Int): Boolean =
    clockVisible || (showWidgets && widgetCount > 0)

private fun AppEntry.canShowAsFavorite(profiles: Map<Long, AppProfile>, showPrivate: Boolean): Boolean {
    val serial = profileSerial ?: return true
    val profile = profiles[serial] ?: return false
    return profile.kind != ProfileKind.PRIVATE || (showPrivate && !profile.paused && !profilePaused)
}

/** Holds the header at the top and aligns the favorites in the space below it. */
internal class FavoritesArrangement(private val position: ListPosition) : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val headerHeight = sizes[0]
        val spare = (totalSize - headerHeight - sizes[1]).coerceAtLeast(0)
        outPositions[0] = 0
        outPositions[1] = headerHeight + when (position) {
            ListPosition.TOP -> 0
            ListPosition.CENTER -> spare / 2
            ListPosition.BOTTOM -> spare
        }
    }
}

/** Add, remove and reorder vertical favorites in one place, without depending on long-press discovery. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesEditorSheet(state: UiState, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val profiles by vm.workProfiles.collectAsStateWithLifecycle()
    val profilesBySerial = remember(profiles) { profiles.associateBy { it.serial } }
    val vertical = state.settings.vertical
    val showPrivate = state.settings.drawer.showPrivateSpace
    val favorites = remember(vertical.favorites, vertical.folders, state.apps, state.shortcuts, profilesBySerial, showPrivate) {
        state.resolve(vertical.favoriteAppKeys()).filter { it.canShowAsFavorite(profilesBySerial, showPrivate) }
    }
    val others = remember(state.apps, favorites, profilesBySerial, showPrivate) {
        val chosen = favorites.mapTo(HashSet()) { it.key }
        state.apps.filter { it.key !in chosen && it.canShowAsFavorite(profilesBySerial, showPrivate) }
    }
    val tokens = LocalStyleTokens.current
    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
    ) {
        FrostedSheetContent {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "title", contentType = "title") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.favorites_editor_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.favorites_editor_done))
                        }
                    }
                }
                item(key = "current-label", contentType = "editor-label") { EditorLabel(stringResource(R.string.favorites_editor_current)) }
                if (favorites.isNotEmpty()) item(key = "current-count", contentType = "editor-count") {
                    // Soft limit: adding past the comfortable count is allowed, but the editor says what happens.
                    val over = FavoritesPresentation.scrolls(favorites.size)
                    Text(
                        stringResource(
                            if (over) R.string.favorites_editor_count_over else R.string.favorites_editor_count,
                            favorites.size,
                            FavoritesPresentation.COMFORTABLE_MAX,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (favorites.isEmpty()) {
                    item(key = "current-empty", contentType = "empty-message") {
                        Text(
                            stringResource(R.string.favorites_editor_current_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                    }
                }
                items(favorites, key = { "f-${it.key}" }, contentType = { "favorite-editor" }) { app ->
                    val name = app.label
                    val folder = vertical.folders.values.firstOrNull { app.key in it.apps }
                    val order = folder?.apps ?: vertical.favorites
                    val position = order.indexOf(app.key)
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app, 36.dp)
                        Text(
                            name,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val earlier = stringResource(R.string.action_move_earlier)
                        val later = stringResource(R.string.action_move_later)
                        val remove = stringResource(R.string.action_remove_from_favorites)
                        IconButton(
                            onClick = { vm.move(app.key, Placement.VERTICAL_FAVORITES, -1) },
                            enabled = position > 0,
                            modifier = Modifier.semantics { contentDescription = "$earlier, $name" },
                        ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null) }
                        IconButton(
                            onClick = { vm.move(app.key, Placement.VERTICAL_FAVORITES, 1) },
                            enabled = position < order.lastIndex,
                            modifier = Modifier.semantics { contentDescription = "$later, $name" },
                        ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null) }
                        if (folder != null) {
                            IconButton(onClick = { vm.moveVerticalFavoriteOut(app.key) }) {
                                Icon(LauncherIcons.MoveOut, contentDescription = stringResource(R.string.folder_move_out_action))
                            }
                        }
                        IconButton(
                            onClick = { vm.unplace(app.key, Placement.VERTICAL_FAVORITES) },
                            modifier = Modifier.semantics { contentDescription = "$remove, $name" },
                        ) { Icon(Icons.Filled.Close, contentDescription = null) }
                    }
                }
                item(key = "available-label", contentType = "editor-label") { EditorLabel(stringResource(R.string.favorites_editor_available)) }
                items(others, key = { "a-${it.key}" }, contentType = { "available-app" }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.action_add_to_favorites),
                            ) { vm.place(app.key, Placement.VERTICAL_FAVORITES) }
                            .padding(horizontal = 24.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app, 36.dp)
                        Text(
                            app.label,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}
