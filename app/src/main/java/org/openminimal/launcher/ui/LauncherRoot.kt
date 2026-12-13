package org.openminimal.launcher.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openminimal.launcher.R
import org.openminimal.launcher.data.DynamicCalendarIcon
import org.openminimal.launcher.data.DynamicClockIcon
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.OrientationPolicy
import org.openminimal.launcher.data.folder
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.ui.components.AppEditorSheet
import org.openminimal.launcher.ui.components.FolderAddAppsDialog
import org.openminimal.launcher.ui.components.FolderEditorSheet
import org.openminimal.launcher.ui.components.ClockIconState
import org.openminimal.launcher.ui.components.IconOverlayConfig
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LauncherHaptics
import org.openminimal.launcher.ui.components.LocalClockIcon
import org.openminimal.launcher.ui.components.LocalIconOverrides
import org.openminimal.launcher.ui.components.LocalIconRepository
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalNotificationDots
import org.openminimal.launcher.ui.components.LocalOnShortcutLaunch
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.NotificationDotConfig
import org.openminimal.launcher.ui.components.LocalNotificationPreviews
import org.openminimal.launcher.ui.components.NotificationPreviewConfig
import org.openminimal.launcher.ui.components.rememberHomeRoleRequester
import org.openminimal.launcher.ui.components.rememberSmallestWidthDp
import org.openminimal.launcher.ui.customize.elementLabelRes
import org.openminimal.launcher.ui.drawer.DrawerScreen
import org.openminimal.launcher.ui.home.AddToFolderDialog
import org.openminimal.launcher.ui.home.HomeScreen
import org.openminimal.launcher.ui.home.layoutName
import org.openminimal.launcher.ui.home.rememberReduceMotion
import org.openminimal.launcher.ui.onboarding.OnboardingScreen
import org.openminimal.launcher.ui.settings.FocusOverlays
import org.openminimal.launcher.ui.settings.GestureOverlays
import org.openminimal.launcher.ui.components.FocusGrayscaleConfig
import org.openminimal.launcher.ui.components.LocalFocusGrayscale
import org.openminimal.launcher.ui.settings.SettingsScreen
import org.openminimal.launcher.ui.theme.GlassEffects
import org.openminimal.launcher.ui.theme.LauncherTheme
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.useLightSystemBars

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val state = ui ?: run { StartupHome(); return }
    val settings = state.settings
    val iconPacks by vm.iconPacks.collectAsStateWithLifecycle()
    val iconPackRevision by vm.iconPackRevision.collectAsStateWithLifecycle()
    // Not delegated: only the icons/folders/rows whose count or preview changes read these, so notification
    // updates never recompose LauncherRoot or invalidate static CompositionLocals.
    val notificationCounts = vm.notificationCounts.collectAsStateWithLifecycle()
    val notificationPreviews = vm.notificationPreviews.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshHomeRole()
        vm.refreshNotificationAccess()
        vm.refreshLockAccess()
    }

    val calendarDay = rememberCalendarDay()
    val clockIcon = rememberClockIcon(iconPackRevision)
    val iconOverrides = remember(
        settings.appearance.iconPackPackage,
        settings.appearance.iconPackMaskUnsupported,
        iconPackRevision,
        settings.appOverrides,
        calendarDay,
        settings.appearance.synthesizeMonochromeIcons,
    ) {
        IconOverlayConfig(
            iconPackPackage = settings.appearance.iconPackPackage,
            iconPackMaskUnsupported = settings.appearance.iconPackMaskUnsupported,
            iconPackRevision = iconPackRevision,
            perAppIcons = settings.appOverrides.mapNotNull { (k, v) -> v.icon?.let { k to it } }.toMap(),
            calendarDay = calendarDay,
            synthesizeMonochrome = settings.appearance.synthesizeMonochromeIcons,
        )
    }
    // Focus can ask for quiet or greyscale icons; state.focusActive already tracks schedule boundaries and expiry.
    val focusHidesDots = settings.focus.hideNotificationDots && state.focusActive
    val focusGrayscale = remember(state.focusActive, settings.focus.grayscale, settings.focus.apps) {
        FocusGrayscaleConfig(
            all = settings.focus.grayscale && state.focusActive,
            appKeys = if (state.focusActive) settings.focus.apps.filterValues { it.monochrome }.keys else emptySet(),
        )
    }
    val notificationDots = remember(
        settings.appearance.showNotificationDots,
        settings.appearance.showNotificationCount,
        settings.appearance.iconTintedDots,
        vm.hasNotificationAccess,
        focusHidesDots,
        notificationCounts,
    ) {
        NotificationDotConfig(
            enabled = settings.appearance.showNotificationDots && vm.hasNotificationAccess && !focusHidesDots,
            showCount = settings.appearance.showNotificationCount,
            counts = notificationCounts,
            iconTinted = settings.appearance.iconTintedDots,
        )
    }
    // Focus's quiet icons hide previews too: they show the same notifications in more detail.
    val previewsEnabled = settings.appearance.showNotificationPreviews && vm.hasNotificationAccess && !focusHidesDots
    val notificationPreviewConfig = remember(vm, previewsEnabled, notificationPreviews) {
        NotificationPreviewConfig(
            enabled = previewsEnabled,
            previews = notificationPreviews,
            open = vm::openNotification,
            dismiss = vm::dismissNotification,
            runAction = vm::runNotificationAction,
        )
    }

    val hiddenPlayers = remember(settings.hiddenApps) {
        org.openminimal.launcher.data.HiddenAppsModel.hiddenPlayers(settings.hiddenApps)
    }
    val mediaEnvironment = remember(vm, vm.hasNotificationAccess, settings.focus, state.focusActive, hiddenPlayers) {
        org.openminimal.launcher.ui.widgets.MediaCardEnvironment(
            hasNotificationAccess = vm.hasNotificationAccess,
            focus = settings.focus,
            focusActive = state.focusActive,
            hiddenPlayers = hiddenPlayers,
            open = { media, source -> vm.openMedia(media, source) },
        )
    }

    // Shortcuts dragged out of a popup land on the Classic grid only; the vertical list has no drop targets.
    val rootView = LocalView.current
    val classicHome = settings.layoutMode == org.openminimal.launcher.data.LayoutMode.GRID
    val shortcutDrag = remember(vm, rootView, classicHome) {
        if (!classicHome) null else org.openminimal.launcher.ui.components.ShortcutDragSource(
            screenToRoot = { screen ->
                val origin = IntArray(2).also(rootView::getLocationOnScreen)
                screen - androidx.compose.ui.geometry.Offset(origin[0].toFloat(), origin[1].toFloat())
            },
            dragOf = vm::shortcutDrag,
            pinToHome = vm::pinPopupShortcut,
        )
    }

    val drawerMotion = vm.drawerMotion
    val reduceMotion = rememberReduceMotion(settings.reduceMotion)
    val platformHaptics = LocalHapticFeedback.current
    val launcherHaptics = remember(platformHaptics) {
        LauncherHaptics(
            initialEnabled = settings.hapticsEnabled,
            sink = platformHaptics::performHapticFeedback,
        )
    }
    SideEffect {
        launcherHaptics.enabled = settings.hapticsEnabled
        vm.homeDrag.onHaptic = launcherHaptics::perform
        vm.verticalFavoriteDrag.onHaptic = launcherHaptics::perform
    }
    LauncherTheme(
        style = settings.style,
        themeMode = settings.themeMode,
        reduceTransparency = settings.reduceTransparency,
        appearance = settings.appearance,
        contrastBoost = settings.contrastBoost,
        homeBackdrop = settings.homeBackdrop,
    ) {
        GlassEffects(
            settings,
            fullScreen = ((vm.drawerOpen || drawerMotion.visible.value) && !vm.homeDrag.hidesDrawer) || vm.settingsPage != null ||
                (vm.openFolderId != null && !vm.homeDrag.hidesOpenFolder),
        ) {
        CompositionLocalProvider(
            LocalIconOverrides provides iconOverrides,
            LocalClockIcon provides clockIcon,
            LocalReduceMotion provides reduceMotion,
            LocalLauncherHaptics provides launcherHaptics,
            LocalFocusGrayscale provides focusGrayscale,
            LocalNotificationDots provides notificationDots,
            LocalNotificationPreviews provides notificationPreviewConfig,
            org.openminimal.launcher.ui.widgets.LocalMediaCardEnvironment provides mediaEnvironment,
            LocalOnShortcutLaunch provides vm::launchShortcut,
            org.openminimal.launcher.ui.components.LocalShortcutDrag provides shortcutDrag,
        ) {
        val onHome = settings.onboardingCompleted && !vm.drawerOpen && vm.settingsPage == null
        val tokens = LocalStyleTokens.current
        val lightBars = useLightSystemBars(
            onHome = onHome,
            drawerOpen = vm.drawerOpen,
            drawerOnWallpaper = tokens.drawerOnWallpaper,
            darkTheme = tokens.dark,
            wallpaperForeground = tokens.wallpaperForeground,
        )
        SystemBarIcons(
            lightBars = lightBars,
            hideStatusBar = settings.hideStatusBar && onHome,
            resetToken = vm.homeResetToken,
        )
        val reduceMotion = org.openminimal.launcher.ui.components.LocalReduceMotion.current
        val drawerScope = rememberCoroutineScope()
        val homeEntry = remember { Animatable(1f) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            if (vm.consumeAppReturn() && onHome && !reduceMotion) {
                drawerScope.launch {
                    homeEntry.snapTo(0f)
                    homeEntry.animateTo(1f, tween(220))
                }
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (!vm.drawerOpen) drawerMotion.finishClosing()
        }
        DisposableEffect(drawerMotion, drawerScope) {
            drawerMotion.attach(drawerScope, vm.drawerOpen)
            onDispose { drawerMotion.detach() }
        }
        val drawerCommitDistance = with(LocalDensity.current) { 96.dp.toPx() }
        SideEffect {
            drawerMotion.commitDistancePx = drawerCommitDistance
            drawerMotion.reduceMotion = reduceMotion
            drawerMotion.onCommitThresholdCrossed = { launcherHaptics.perform(LauncherHaptic.SWIPE_MENU_OPEN) }
        }
        // Warm the first viewport after the home has had an opportunity to draw.
        var drawerReady by remember { mutableStateOf(false) }
        LaunchedEffect(state.appsLoaded) {
            if (state.appsLoaded) {
                withFrameNanos { }
                withFrameNanos { }
                drawerReady = true
            }
        }
        val snackbarHost = remember { SnackbarHostState() }
        // Hosted above the onboarding/home branch so completing onboarding before launching
        // the RoleManager intent does not unregister the ActivityResultLauncher.
        val requestHomeRole = rememberHomeRoleRequester(vm)

        LaunchedEffect(Unit) {
            vm.events.collectLatest { event ->
                snackbarHost.currentSnackbarData?.dismiss()
                when (event) {
                    is UiEvent.Message -> {
                        snackbarHost.showSnackbar(resources.getString(event.resId), duration = SnackbarDuration.Short)
                    }
                    is UiEvent.FormattedMessage -> {
                        snackbarHost.showSnackbar(resources.getString(event.resId, event.arg), duration = SnackbarDuration.Short)
                    }
                    is UiEvent.Undoable -> {
                        val result = snackbarHost.showSnackbar(
                            message = formatUndoMessage(resources, event.kind),
                            actionLabel = resources.getString(R.string.action_undo),
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.undo(event.token)
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize().onSizeChanged { drawerMotion.distancePx = it.height.toFloat() }) {
            if (!settings.onboardingCompleted) {
                OnboardingScreen(state, vm, onRequestHomeRole = requestHomeRole)
            } else {
                settings.homeBackdrop?.let { org.openminimal.launcher.ui.settings.PresetBackdrop(it) }
                // Home fades out under the drawer and settings so translucent sheets show only the wallpaper.
                val settingsHomeAlpha = animateFloatAsState(
                    if (vm.settingsPage != null) 0f else 1f,
                    tween(if (reduceMotion) 0 else 200), label = "home-settings-alpha",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val entry = if (reduceMotion) 1f else homeEntry.value
                            val drawerAlpha = if (vm.homeDrag.hidesDrawer) 1f else 1f - drawerMotion.progress.value
                            alpha = settingsHomeAlpha.value * drawerAlpha * (0.65f + 0.35f * entry)
                            scaleX = 0.92f + 0.08f * entry
                            scaleY = scaleX
                        }
                        .then(if (!onHome && !vm.homeDrag.hidesDrawer) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
                ) { HomeScreen(state, vm, snackbarHost) }
                val slide = if (reduceMotion) {
                    fadeIn(tween(100)) to fadeOut(tween(100))
                } else {
                    (slideInVertically(tween(260)) { it / 5 } + fadeIn(tween(200))) to
                        (slideOutVertically(tween(200)) { it / 5 } + fadeOut(tween(160)))
                }
                if (drawerReady || vm.drawerOpen) {
                    // Hidden content stays measured/composed, but is not placed, hit-testable or accessible.
                    // Only the visibility boundary invalidates placement; progress updates only the layer.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .layout { measurable, constraints ->
                                val child = measurable.measure(constraints)
                                layout(child.width, child.height) {
                                    if (drawerMotion.visible.value || vm.drawerOpen) child.place(0, 0)
                                }
                            }
                            .graphicsLayer {
                                val progress = drawerMotion.progress.value
                                // Slide the intact sheet away instead of fading a copy of the icon grid over Home.
                                alpha = if (reduceMotion) progress else 1f
                                translationY = if (reduceMotion) 0f else size.height * (1f - progress)
                            }
                            .then(if (vm.settingsPage != null) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
                    ) {
                        BackHandler(enabled = vm.drawerOpen) { vm.closeDrawer() }
                        DrawerScreen(state, vm)
                    }
                }
                val page = vm.settingsPage
                AnimatedVisibility(page != null, enter = slide.first, exit = slide.second) {
                    // Keep showing the last page while the exit animation runs.
                    val lastPage = remember { arrayOf(SettingsPage.ROOT) }
                    if (page != null) lastPage[0] = page
                    SettingsScreen(lastPage[0], state, vm)
                }
            }
            // On the classic home the Undo message sits above the dock and search bar instead of covering them.
            // In phone landscape the dock moves to the side, so only a bottom search bar reserves bottom clearance.
            val windowSize = LocalWindowInfo.current.containerSize
            val sideDockActive = !OrientationPolicy.isLargeScreen(rememberSmallestWidthDp()) && windowSize.width > windowSize.height
            val homeBarsClearance = if (onHome && settings.layoutMode == org.openminimal.launcher.data.LayoutMode.GRID) {
                settings.appearance.bottomHomeBars().sumOf { bar ->
                    when {
                        bar == org.openminimal.launcher.data.HomeBar.DOCK && sideDockActive -> 0
                        bar == org.openminimal.launcher.data.HomeBar.DOCK -> DOCK_CLEARANCE_DP
                        else -> SEARCH_CLEARANCE_DP
                    }
                }
            } else {
                0
            }
            SnackbarHost(
                hostState = snackbarHost,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = (16 + homeBarsClearance).dp),
                snackbar = { data -> StyledSnackbar(data) },
            )
            FocusOverlays(state, vm)
            GestureOverlays(vm)
            val editor = vm.appEditor
            val editingKey = editor?.key
            val editingApp = remember(editingKey, state.apps, state.shortcuts, state.allApps) {
                editingKey?.let(state::editableApp)
            }
            if (editor != null && editingApp != null) {
                key(editor) {
                    AppEditorSheet(
                        app = editingApp,
                        currentOverride = settings.appOverrides[editingApp.key],
                        activeIconPackPackage = settings.appearance.iconPackPackage,
                        installedPacks = iconPacks,
                        galleryDraft = vm.galleryDraft,
                        importingGalleryIcon = vm.importingGalleryIcon,
                        galleryIconError = vm.galleryIconError,
                        onGalleryImage = { vm.importGalleryIcon(editor, it) },
                        onSave = { label, icon -> vm.saveAppOverride(editor, label, icon) },
                        onReset = { vm.resetAppOverride(editingApp.key) },
                        onDismiss = { vm.closeAppEditor() },
                    )
                }
            }

            vm.folderEditor?.let { editor ->
                val folder = if (editor.vertical) settings.vertical.folder(editor.key) else HomeFolder.idFromKey(editor.key)?.let(settings.grid.folders::get)
                if (folder != null) {
                    FolderEditorSheet(
                        folder = folder,
                        apps = state.resolve(folder.apps),
                        defaults = settings.appearance.defaultFolderAppearance,
                        onAddApps = if (settings.lockHomeLayout) null else ({ vm.requestAddAppsToFolder(editor.key, editor.vertical) }),
                        onSave = { vm.saveFolderAppearance(editor, it) },
                        onDismiss = vm::closeFolderEditor,
                    )
                }
            }

            vm.folderAddApps?.let { target ->
                val folder = if (target.vertical) settings.vertical.folder(target.key)
                else HomeFolder.idFromKey(target.key)?.let(settings.grid.folders::get)
                if (folder == null) {
                    vm.dismissAddAppsToFolder()
                } else {
                    FolderAddAppsDialog(
                        folderName = folder.name,
                        apps = state.apps,
                        folderApps = folder.apps,
                        onDismiss = vm::dismissAddAppsToFolder,
                        onAdd = { keys -> vm.addAppsToFolder(target, keys) },
                    )
                }
            }

            vm.addToFolderApp?.let { targetApp ->
                val existingFolders = settings.grid.folders.values
                    .filter { targetApp.key !in it.apps }
                    .mapNotNull { folder ->
                        val resolved = state.resolve(folder.apps)
                        if (resolved.size >= 2) folder to resolved else null
                    }
                val candidateApps = (settings.grid.pinned + settings.grid.dock)
                    .distinct()
                    .filter { !HomeFolder.isFolderKey(it) && it != targetApp.key }
                    .mapNotNull { state.app(it) }
                if (existingFolders.isEmpty() && candidateApps.isEmpty()) {
                    vm.dismissAddToFolder()
                } else {
                    AddToFolderDialog(
                        app = targetApp,
                        folders = existingFolders,
                        candidateApps = candidateApps,
                        onSelectFolder = { folder ->
                            vm.addAppToFolder(folder.id, targetApp.key)
                            vm.closeFolder()
                            vm.closeDrawer()
                        },
                        onCreateWithApp = { otherApp ->
                            vm.createFolder(otherApp.key, targetApp.key)
                            vm.closeFolder()
                            vm.closeDrawer()
                        },
                        onDismiss = vm::dismissAddToFolder,
                    )
                }
            }
        }
        }
        }
    }
}

/** Avoid flashing a fake search bar and the real wallpaper before setup state has loaded. */
@Composable
private fun StartupHome() {
    val defaults = remember { LauncherSettings() }
    LauncherTheme(defaults.style, defaults.themeMode, defaults.reduceTransparency, defaults.appearance) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
    }
}

private fun formatUndoMessage(resources: Resources, kind: UndoMessageKind): String = when (kind) {
    is UndoMessageKind.AppHidden -> resources.getString(R.string.message_app_hidden, kind.label)
    is UndoMessageKind.AppRemoved -> {
        val label = kind.label
        if (label.isNullOrBlank()) {
            resources.getString(R.string.message_app_removed_generic)
        } else {
            val resId = when (kind.placement) {
                Placement.GRID_HOME -> R.string.message_removed_from_home
                Placement.GRID_DOCK -> R.string.message_removed_from_dock
                Placement.VERTICAL_FAVORITES -> R.string.message_removed_from_favorites
            }
            resources.getString(resId, label)
        }
    }
    is UndoMessageKind.PresetApplied -> resources.getString(R.string.message_preset_applied, kind.name)
    UndoMessageKind.SectionReset -> resources.getString(R.string.message_section_reset)
    is UndoMessageKind.LayoutReset -> resources.getString(R.string.message_layout_reset, resources.getString(layoutName(kind.mode)))
    is UndoMessageKind.BackupRestored -> {
        if (kind.widgetsNeedingAttention > 0) {
            resources.getQuantityString(
                R.plurals.message_backup_restored_widgets_needing_attention,
                kind.widgetsNeedingAttention,
                kind.widgetsNeedingAttention,
            )
        } else {
            resources.getString(R.string.message_backup_restored)
        }
    }
    is UndoMessageKind.ElementCustomized -> resources.getString(
        R.string.inplace_message_customized,
        resources.getString(elementLabelRes(kind.element)),
    )
}

/** Style-aware snackbar consuming [LocalStyleTokens] so Minimal, Android, Glass, and Vivid each keep their chrome. */
@Composable
private fun StyledSnackbar(data: SnackbarData) {
    // Undo gets Material's short timeout, including Android's accessibility extension.
    // Plain confirmations can disappear sooner, respecting the same system preference.
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(data, accessibility) {
        if (data.visuals.actionLabel == null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 2200L, containsIcons = true, containsText = true, containsControls = true,
            ) ?: 2200L)
            data.dismiss()
        }
    }
    SwipeToDismissBox(
        state = rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.25f }),
        backgroundContent = {},
        onDismiss = { data.dismiss() },
    ) { MessageSurface(data) }
}

@Composable
private fun MessageSurface(data: SnackbarData) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.menuCorner)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = tokens.menuContainer,
        contentColor = tokens.colorScheme.onSurface,
        shadowElevation = tokens.menuShadowElevation,
        border = tokens.menuBorder?.let { BorderStroke(tokens.borderWidth, it) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = tokens.fontFamily),
                color = tokens.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
            )
            val actionLabel = data.visuals.actionLabel
            if (actionLabel != null) {
                TextButton(
                    onClick = { data.performAction() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = tokens.fontFamily,
                        ),
                        color = tokens.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = data::dismiss) {
                Icon(Icons.Filled.Close, contentDescription = androidx.compose.ui.res.stringResource(R.string.message_dismiss))
            }
        }
    }
}

/**
 * The resolved clock package name and minute stamp for the dynamic clock icon, resolved off the main thread
 * and advanced at each minute boundary only while the launcher is resumed and a clock app with hands exists.
 */
@Composable
private fun rememberClockIcon(packageRevision: Long): ClockIconState {
    val icons = LocalIconRepository.current
    val clockPackage = remember { mutableStateOf(icons.cachedClockPackage()) }
    val minute = remember { mutableLongStateOf(DynamicClockIcon.minuteStamp(System.currentTimeMillis())) }
    val state = remember(clockPackage, minute) { ClockIconState(clockPackage, minute) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(icons, lifecycle, packageRevision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val pkg = withContext(Dispatchers.Default) { icons.resolveClockPackage() }
            clockPackage.value = pkg
            if (pkg == null) return@repeatOnLifecycle
            while (true) {
                val now = System.currentTimeMillis()
                minute.longValue = DynamicClockIcon.minuteStamp(now)
                delay(DynamicClockIcon.millisUntilNextMinute(now))
            }
        }
    }
    return state
}

/** Status/navigation bar icon contrast and optional home status-bar hiding. */
@Composable
private fun SystemBarIcons(lightBars: Boolean, hideStatusBar: Boolean, resetToken: Int) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
    }
    LaunchedEffect(hideStatusBar, resetToken) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

private const val DOCK_CLEARANCE_DP = 88
private const val SEARCH_CLEARANCE_DP = 64

/**
 * Tracks the local day of month (`1..31`) for dynamic calendar icons, refreshing at midnight and
 * whenever the date, clock, or time zone changes (or on resume if the day rolled over while paused).
 */
@Composable
private fun rememberCalendarDay(): Int {
    val context = LocalContext.current
    var day by remember { mutableIntStateOf(DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())) }
    // A conflated channel re-arms the midnight delay without recomposing LauncherRoot on every resume.
    val rearm = remember { Channel<Unit>(Channel.CONFLATED) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                day = DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())
                rearm.trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val current = DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())
        if (current != day) day = current
        rearm.trySend(Unit)
    }

    LaunchedEffect(rearm) {
        while (true) {
            val wait = DynamicCalendarIcon.millisUntilNextMidnight(System.currentTimeMillis())
            kotlinx.coroutines.withTimeoutOrNull(wait) { rearm.receive() }
            val current = DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())
            if (current != day) day = current
        }
    }

    return day
}
