package org.openminimal.launcher.ui

import android.Manifest
import android.app.Application
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.openminimal.launcher.data.LaunchStats
import org.openminimal.launcher.data.AboutInfo
import org.openminimal.launcher.data.CustomizedApps
import org.openminimal.launcher.data.Diagnostics
import org.openminimal.launcher.data.OnboardingSelection
import org.openminimal.launcher.data.SearchResult
import org.openminimal.launcher.data.SearchSettings
import org.openminimal.launcher.data.WebSearch
import org.openminimal.launcher.data.UniversalSearchRepository
import org.openminimal.launcher.data.ProfileKind
import org.openminimal.launcher.data.ProfileTab
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.text.Collator
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withLock
import org.openminimal.launcher.BuildConfig
import org.openminimal.launcher.LauncherApplication
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppFocusOptions
import org.openminimal.launcher.data.DoubleTapAction
import org.openminimal.launcher.data.FocusPolicy
import org.openminimal.launcher.data.FocusSchedule
import org.openminimal.launcher.data.HomeGesturePolicy
import androidx.core.content.edit
import org.openminimal.launcher.data.editHomeLayout
import org.openminimal.launcher.data.HomeGestureResult
import org.openminimal.launcher.data.HorizontalSwipeAction
import org.openminimal.launcher.data.SwipeDownAction
import org.openminimal.launcher.data.FocusUsageSnapshot
import org.openminimal.launcher.system.AppLanguageSettings
import org.openminimal.launcher.system.FocusUsageAccess
import kotlinx.coroutines.flow.MutableStateFlow
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.AppSearch
import org.openminimal.launcher.data.AppOverride
import org.openminimal.launcher.data.AppProfileKey
import org.openminimal.launcher.data.AppShortcutItem
import org.openminimal.launcher.data.BackupCodec
import org.openminimal.launcher.data.BackupImportResult
import org.openminimal.launcher.data.CustomIconRef
import org.openminimal.launcher.data.ClassicPageEdit
import org.openminimal.launcher.data.ClassicPages
import org.openminimal.launcher.data.ClassicPlacement
import org.openminimal.launcher.data.GridCell
import org.openminimal.launcher.data.GridContext
import org.openminimal.launcher.data.GridLayoutState
import org.openminimal.launcher.data.IconPackInfo
import org.openminimal.launcher.data.LauncherBackupPayload
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.NewAppPlacement
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.NotificationDotStore
import org.openminimal.launcher.data.AppNotificationPreviews
import org.openminimal.launcher.data.NotificationPreview
import org.openminimal.launcher.data.NotificationPreviewAction
import org.openminimal.launcher.data.NotificationPreviewStore
import org.openminimal.launcher.data.HiddenAppsModel
import org.openminimal.launcher.data.FolderAppearance
import org.openminimal.launcher.data.GalleryIconData
import org.openminimal.launcher.data.galleryIconIds
import org.openminimal.launcher.data.withoutGalleryIcons
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.system.HiddenAppsLock
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.PresetImportResult
import org.openminimal.launcher.data.PinSync
import org.openminimal.launcher.data.PinnedShortcut
import org.openminimal.launcher.data.PinnedShortcutKey
import org.openminimal.launcher.data.effectiveDockMaxIcons
import org.openminimal.launcher.data.folderContaining
import org.openminimal.launcher.data.pinnedShortcutEntries
import org.openminimal.launcher.data.PinOutcome
import org.openminimal.launcher.data.withPinnedShortcut
import org.openminimal.launcher.data.referencedShortcutKeys
import org.openminimal.launcher.data.StarterApps
import org.openminimal.launcher.data.StockHome
import org.openminimal.launcher.PresetStoreActivity
import org.openminimal.launcher.data.HomePreset
import org.openminimal.launcher.data.StylePreset
import org.openminimal.launcher.data.UndoTracker
import org.openminimal.launcher.data.WidgetBackupMetadata
import org.openminimal.launcher.data.RestoredWidgetPlaceholders
import org.openminimal.launcher.data.RestoredWidgetSetup
import org.openminimal.launcher.data.withActiveLayoutReset
import org.openminimal.launcher.data.withAppAddedToFolder
import org.openminimal.launcher.data.withAppMovedOutOfFolder
import org.openminimal.launcher.data.withDockDrop
import org.openminimal.launcher.data.withFavoritesAppended
import org.openminimal.launcher.data.withFavoriteMovedTo
import org.openminimal.launcher.data.folder
import org.openminimal.launcher.data.withVerticalFavoriteGrouped
import org.openminimal.launcher.data.withVerticalFavoriteMovedOut
import org.openminimal.launcher.data.withVerticalFolderAppGrouped
import org.openminimal.launcher.data.withVerticalFolderAppMovedTo
import org.openminimal.launcher.data.withVerticalFolderRenamed
import org.openminimal.launcher.data.withAppsAddedToFolder
import org.openminimal.launcher.data.withAppsAddedToVerticalFolder
import org.openminimal.launcher.data.withFolderAppDroppedToDock
import org.openminimal.launcher.data.withFolderAppDroppedToGrid
import org.openminimal.launcher.data.withFolderAppMoved
import org.openminimal.launcher.data.withFolderAppReordered
import org.openminimal.launcher.data.withFolderCreated
import org.openminimal.launcher.data.folderRemovalPlacement
import org.openminimal.launcher.data.withFolderRemoved
import org.openminimal.launcher.data.withFolderRenamed
import org.openminimal.launcher.data.withGridCells
import org.openminimal.launcher.data.withGridIconDropped
import org.openminimal.launcher.data.withGridIconsMoved
import org.openminimal.launcher.data.withGridIconPaged
import org.openminimal.launcher.data.withGridIconShifted
import org.openminimal.launcher.data.withGridIconStepped
import org.openminimal.launcher.data.withHidden
import org.openminimal.launcher.data.withInstalledApps
import org.openminimal.launcher.data.withLayoutChoice
import org.openminimal.launcher.data.withMoved
import org.openminimal.launcher.data.withPlacement
import org.openminimal.launcher.data.withoutPlacement
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.BackupFiles
import org.openminimal.launcher.system.HomeRole
import org.openminimal.launcher.system.LauncherAccessibilityService
import org.openminimal.launcher.system.LockScreenAccess
import org.openminimal.launcher.system.NotificationAccess
import org.openminimal.launcher.system.SystemActions
import org.openminimal.launcher.system.systemAnimationsDisabled
import org.openminimal.launcher.system.launchOptions
import org.openminimal.launcher.ui.customize.CustomizeUndoSession
import org.openminimal.launcher.ui.customize.CustomizeOptions
import org.openminimal.launcher.ui.customize.HomeElement
import org.openminimal.launcher.ui.home.DockTarget
import org.openminimal.launcher.ui.home.DragAction
import org.openminimal.launcher.ui.home.DragOrigin
import org.openminimal.launcher.ui.home.FolderAnchor
import org.openminimal.launcher.ui.home.FolderDropAction
import org.openminimal.launcher.ui.home.HomeDragState
import org.openminimal.launcher.pin.HomePinTargets
import org.openminimal.launcher.widget.BackupWidgetRestore
import org.openminimal.launcher.widget.CellRect
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.InternalWidgetRestore
import org.openminimal.launcher.widget.VerticalWidgets
import org.openminimal.launcher.widget.WidgetGrid
import org.openminimal.launcher.widget.WidgetRuntime

data class UiState(
    val settings: LauncherSettings,
    /** Launchable apps that are not hidden, sorted by label. */
    val apps: List<AppEntry>,
    val hiddenApps: List<AppEntry>,
    val appsLoaded: Boolean,
    val allApps: List<AppEntry> = apps + hiddenApps,
    val launchCounts: Map<String, Int> = emptyMap(),
    /** Last-launch time and time-of-day counts; only the drawer's suggested apps read this. */
    val launchHistory: Map<String, LaunchStats> = emptyMap(),
    val presets: List<StylePreset> = emptyList(),
    /** Pinned shortcuts placed on a home, keyed by [org.openminimal.launcher.data.PinnedShortcutKey]. Never in the drawer. */
    val shortcuts: Map<String, AppEntry> = emptyMap(),
    /**
     * Whether Focus applies at the moment this state was built. It changes at a schedule boundary while the
     * settings do not, so reading it (instead of the clock) is what makes the UI update then.
     */
    val focusActive: Boolean = false,
) {
    private val byKey = apps.associateBy { it.key } + shortcuts

    /** Resolves stored keys to installed, visible apps, silently skipping uninstalled ones. */
    fun resolve(keys: List<String>): ImmutableList<AppEntry> = keys.mapNotNull { byKey[it] }.toImmutableList()

    fun app(key: String): AppEntry? = byKey[key]

    /** Resolves an app or shortcut for the editor sheet, including hidden and Focus-hidden apps. */
    fun editableApp(key: String): AppEntry? = byKey[key] ?: allApps.firstOrNull { it.key == key }
}

sealed interface UndoMessageKind {
    data class AppHidden(val label: String) : UndoMessageKind
    data class AppRemoved(val label: String?, val placement: Placement) : UndoMessageKind
    data class PresetApplied(val name: String) : UndoMessageKind
    data object SectionReset : UndoMessageKind
    data class LayoutReset(val mode: LayoutMode) : UndoMessageKind
    data class BackupRestored(val widgetsNeedingAttention: Int) : UndoMessageKind
    data class ElementCustomized(val element: HomeElement) : UndoMessageKind
}

internal data class BackupWidgetReport(val setup: RestoredWidgetSetup) {
    val builtInPositionsMissed: Int get() = setup.builtInMissed
    val size: Int get() = setup.actions.size + builtInPositionsMissed
}

sealed interface UiEvent {
    data class Message(@StringRes val resId: Int) : UiEvent
    data class FormattedMessage(@StringRes val resId: Int, val arg: Any) : UiEvent
    data class Undoable(val token: Long, val kind: UndoMessageKind) : UiEvent
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LauncherApplication
    private val settingsRepository = app.settingsRepository
    private val appRepository = app.appRepository
    private val iconPackRepository = app.iconPackRepository
    private val iconRepository = app.iconRepository
    private val galleryStore = app.galleryIconStore
    private val galleryMutex = galleryStore.mutex
    private var galleryImportJob: Job? = null

    class GalleryDraft(val icon: CustomIconRef.Gallery)

    var galleryDraft by mutableStateOf<GalleryDraft?>(null)
        private set
    var importingGalleryIcon by mutableStateOf(false)
        private set
    var galleryIconError by mutableStateOf(false)
        private set
    private val shortcutRepository = app.shortcutRepository
    private val pinnedShortcuts = app.pinnedShortcuts
    private val searchRepository = UniversalSearchRepository(app, shortcutRepository)
    val workProfiles = appRepository.workProfiles
    private val usageAccess = FocusUsageAccess(app)
    private var focusLaunchJob: Job? = null
    private val focusClock = MutableStateFlow(System.currentTimeMillis())
    /** Bumped when the wall clock or zone changes, so the Focus timer is armed again against the new time. */
    private val focusRearm = MutableStateFlow(0)
    private val focusTimeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshFocus()
        }
    }
    private val undoTracker = UndoTracker()
    private val customizeSession = CustomizeUndoSession(undoTracker)

    val iconPacks: StateFlow<List<IconPackInfo>> = iconPackRepository.packs
    val iconPackRevision: StateFlow<Long> = iconPackRepository.revision
    val notificationCounts: StateFlow<Map<String, Int>> = NotificationDotStore.counts

    /** Opt-in notification content, in memory only; empty unless previews are on (see [NotificationPreviewStore]). */
    val notificationPreviews: StateFlow<Map<String, AppNotificationPreviews>> = NotificationPreviewStore.previews

    /** Packages that offer home screen widgets, for the popup's Widgets action. Loaded off the main thread. */
    var widgetPackages by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The package the home widget picker should open filtered to. */
    var widgetPickerPackage by mutableStateOf<String?>(null)
        private set

    /**
     * Bumped after every package change so restored-widget cards and placeholders re-check which providers are
     * installed. A provider app with no launcher icon never reaches the app list, so the list alone cannot signal it.
     */
    var widgetProviderRevision by mutableIntStateOf(0)
        private set

    private fun refreshWidgetPackages() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val packages = runCatching {
                android.appwidget.AppWidgetManager.getInstance(getApplication())
                    .installedProviders.mapTo(HashSet()) { it.provider.packageName }
            }.getOrDefault(emptySet())
            widgetPackages = packages
        }
    }

    /** The popup's Widgets action: back to the home with the widget picker showing only [app]'s widgets. */
    fun openWidgetsFor(app: AppEntry) {
        closeDrawer()
        val settings = state.value?.settings
        if (settings?.layoutMode == LayoutMode.VERTICAL && !settings.vertical.showWidgets) {
            update { it.copy(vertical = it.vertical.copy(showWidgets = true)) }
        }
        widgetPickerPackage = app.packageName
    }

    fun consumeWidgetPickerPackage() {
        widgetPickerPackage = null
    }

    /** Number of times the user chose "Not now" during a mindful launch pause today (positive reinforcement). */
    var mindfulSkipsToday by mutableIntStateOf(0)
        private set
    private var dailyCountersHydrated = false
    private var launchCounterDay: String = ""
    private var todayAppOpens by mutableStateOf<Map<String, Int>>(emptyMap())
    private val lastAppLaunchMillis = HashMap<String, Long>()

    init {
        refreshWidgetPackages()
        viewModelScope.launch { iconPackRepository.refreshPacks() }
        // System broadcasts, so a context-registered receiver needs no export flag. Not TIME_TICK: a boundary timer is enough.
        ContextCompat.registerReceiver(
            app,
            focusTimeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        viewModelScope.launch {
            // The counters above must exist before a cached DataStore can emit synchronously.
            settingsRepository.dailyFocusCounters.collect { saved ->
                val now = System.currentTimeMillis()
                val today = ensureLaunchCounterDay(now)
                val forToday = saved.forDay(today, now)
                if (!dailyCountersHydrated) {
                    dailyCountersHydrated = true
                    val mergedOpens = HashMap(forToday.opens)
                    todayAppOpens.forEach { (k, v) -> mergedOpens[k] = maxOf(mergedOpens[k] ?: 0, v) }
                    todayAppOpens = mergedOpens
                    forToday.lastLaunched.forEach { (k, ts) ->
                        val cur = lastAppLaunchMillis[k] ?: 0L
                        if (ts > cur) lastAppLaunchMillis[k] = ts
                    }
                    mindfulSkipsToday = maxOf(forToday.mindfulSkips, mindfulSkipsToday)
                } else {
                    todayAppOpens = forToday.opens
                    lastAppLaunchMillis.clear()
                    lastAppLaunchMillis.putAll(forToday.lastLaunched)
                    mindfulSkipsToday = forToday.mindfulSkips
                }
            }
        }
        viewModelScope.launch {
            galleryMutex.withLock {
                try {
                    val overrides = settingsRepository.settings.first().appOverrides
                    val keys = overrides.filterValues { it.icon is CustomIconRef.Gallery }.keys
                    val removed = withContext(Dispatchers.IO) { appRepository.uninstalledGalleryApps(keys) }
                    if (removed.isNotEmpty()) {
                        settingsRepository.update {
                            it.copy(appOverrides = it.appOverrides.withoutGalleryIcons(removed::contains))
                        }
                    }
                } catch (error: IOException) {
                    android.util.Log.w("OpenMinimal", "Gallery icon owner cleanup failed", error)
                }
            }
            settingsRepository.galleryIconIds.collect {
                galleryMutex.withLock { pruneGalleryIcons() }
            }
        }
        // Keep Focus exact while the launcher stays in the foreground: a timed session ends on time and a scheduled
        // window starts and ends on time. A coroutine delay instead of an alarm, so no exact-alarm permission is
        // needed; resume ([refreshFocus]) and a clock or zone change ([focusTimeReceiver]) re-evaluate what a sleeping
        // device or a changed clock made the timer miss. Restarted whenever Focus changes, so new times re-arm it.
        viewModelScope.launch {
            combine(settingsRepository.settings.map { it.focus }.distinctUntilChanged(), focusRearm) { focus, _ -> focus }
                .collectLatest { focus ->
                    while (true) {
                        delay(focus.millisUntilNextBoundary(System.currentTimeMillis()) ?: return@collectLatest)
                        val now = System.currentTimeMillis()
                        focusClock.value = now
                        // A changed state re-arms through the settings flow; an unchanged one is a schedule
                        // boundary, so wait for the next.
                        if (focus.expired(now) != focus) {
                            settingsRepository.update { it.copy(focus = it.focus.expired(now)) }
                            return@collectLatest
                        }
                    }
                }
        }
        // The listener reads notification content only while the user has opted in to previews.
        viewModelScope.launch {
            settingsRepository.settings.map { it.appearance.showNotificationPreviews }.distinctUntilChanged()
                .collect(NotificationPreviewStore::setEnabled)
        }
        // Keep Android's pinned shortcuts equal to what the homes show; see PinSync.
        viewModelScope.launch {
            val sync = PinSync()
            var settleJob: Job? = null
            settingsRepository.settings.map { it.referencedShortcutKeys() }.distinctUntilChanged().collect { current ->
                pinnedShortcuts.applyPins(sync.onHomeChanged(current))
                settleJob?.cancel()
                settleJob = if (sync.hasRemovals(current)) launch {
                    delay(UNPIN_DELAY_MILLIS)
                    pinnedShortcuts.applyPins(sync.settle(current))
                    pinnedShortcuts.pruneIcons(current)
                } else null
            }
        }
        viewModelScope.launch {
            appRepository.packageChanges.collect { changedPackage ->
                refreshWidgetPackages()
                widgetProviderRevision++
                // AppWidgetManager learns of a new provider from its own package broadcast, which can land after
                // LauncherApps tells us, so look again shortly after.
                viewModelScope.launch {
                    delay(PROVIDER_RECHECK_MILLIS)
                    widgetProviderRevision++
                }
                val affectsPack = changedPackage == null || iconPackRepository.isKnownPack(changedPackage)
                iconPackRepository.invalidate(changedPackage)
                val packsBefore = iconPackRepository.packs.value
                val packsAfter = iconPackRepository.refreshPacks()
                if (changedPackage == null || affectsPack || packsAfter != packsBefore) {
                    iconRepository.clear()
                } else {
                    iconRepository.evictPackage(changedPackage)
                }
            }
        }
    }

    /**
     * Pixel Launcher's "Add app icons to Home screen" for apps that were just installed ([keys], see
     * [AppRepository.newApps]). Never runs for updates, restores or first-run seeding; [NewAppPlacement] decides.
     */
    private suspend fun addNewAppsToHome(keys: List<String>) {
        val privateSerials = appRepository.workProfiles.value.filter { it.kind == ProfileKind.PRIVATE }.mapTo(HashSet()) { it.serial }
        val candidates = keys.filterNot { AppProfileKey.decode(it)?.serial in privateSerials }
        if (candidates.isEmpty()) return
        // The list the UI works from lags the repository's, and placements of unknown apps are trimmed away.
        withTimeoutOrNull(NEW_APP_WAIT_MILLIS) {
            state.first { it != null && it.appsLoaded && candidates.all { key -> it.allApps.any { app -> app.key == key } } }
        } ?: return
        try {
            // Use the committed widget positions if an overview reorder is writing both stores.
            WidgetRuntime.get(app).coordinator.withPinPlacementWidgets { widgetRects ->
                settingsRepository.update { current ->
                    val rows = current.grid.rows
                    val columns = gridContext?.columns ?: current.grid.columns
                    val blocked = widgetRects.filter {
                        !VerticalWidgets.isVertical(it) && WidgetGrid.inBounds(it, columns, rows)
                    }
                    NewAppPlacement.withNewApps(resolveInstalled(current), candidates, privateSerials, columns, rows, blocked)
                }
            }
        } catch (_: IOException) {
            return
        }
    }

    /** Launcher3's `stripEmptyScreens` after a drop. The pager follows any page that was renumbered. */
    internal suspend fun compactHomePages(columns: Int, rows: Int): ClassicPlacement.PageRemap? =
        remapHomePages(columns, rows)

    internal suspend fun editHomePages(
        edit: ClassicPageEdit,
        expectedGrid: GridLayoutState,
        columns: Int,
        rows: Int,
    ): ClassicPlacement.PageRemap? {
        if (refusedByLock()) return null
        return remapHomePages(columns, rows, edit, expectedGrid)
    }

    private suspend fun remapHomePages(
        columns: Int,
        rows: Int,
        edit: ClassicPageEdit? = null,
        expectedGrid: GridLayoutState? = null,
    ): ClassicPlacement.PageRemap? = galleryMutex.withLock {
        var planned: GridLayoutState? = null
        var resolved: Map<String, GridCell> = emptyMap()
        var blocked: List<CellRect> = emptyList()
        WidgetRuntime.get(app).coordinator.remapClassicPages(
            plan = { widgetRects, allPlacements, restoredSetup ->
                val current = resolveInstalled(settingsRepository.settings.first())
                if (current.layoutMode != LayoutMode.GRID || current.lockHomeLayout ||
                    (expectedGrid != null && current.grid != expectedGrid)
                ) return@remapClassicPages null
                val blockedReal = widgetRects.filter { WidgetGrid.inBounds(it, columns, rows) }
                val placeholderRects = RestoredWidgetPlaceholders.classicPlaceholders(
                    setup = restoredSetup,
                    currentPlacements = allPlacements,
                    columns = columns,
                    rows = rows,
                    pinnedKeys = current.grid.pinned,
                    storedIconCells = current.grid.cells,
                ).map { it.rect }
                blocked = blockedReal + placeholderRects
                val cells = ClassicPlacement.resolve(columns, current.grid.pinned, current.grid.cells, blocked, rows)
                val widgetPages = widgetRects + placeholderRects
                val remap = if (edit == null) {
                    ClassicPlacement.compactPages(cells, widgetPages, current.grid.keptPages)
                } else {
                    ClassicPages(cells, widgetPages, current.grid.keptPages).plan(edit)
                }
                remap?.also {
                    planned = current.grid
                    resolved = cells
                }
            },
            persistIcons = { remap ->
                var saved = false
                var undoToken: Long? = null
                settingsRepository.update { current ->
                    val installed = resolveInstalled(current)
                    // The drag or edit was planned for an older grid; roll the widget write back.
                    if (installed.lockHomeLayout || installed.layoutMode != LayoutMode.GRID || installed.grid != planned) {
                        return@update current
                    }
                    saved = true
                    undoToken = undoTracker.current?.token
                    installed.copy(grid = remap.applyTo(installed.grid, resolved))
                }
                if (saved) undoToken?.let { undoTracker.remapClassicPages(it, remap, GridContext(columns, rows, blocked)) }
                saved
            },
        )
    }

    /** Makes [page] the one that Home returns to. */
    fun setDefaultPage(page: Int) {
        if (refusedByLock()) return
        updateHomeLayout { it.copy(grid = it.grid.copy(defaultPage = page.coerceAtLeast(0))) }
    }

    internal fun showLayoutLocked() {
        _events.tryEmit(UiEvent.Message(R.string.home_layout_locked_message))
    }

    private fun refusedByLock(): Boolean {
        if (state.value?.settings?.lockHomeLayout != true) return false
        showLayoutLocked()
        return true
    }

    private fun updateHomeLayout(transform: (LauncherSettings) -> LauncherSettings) =
        update { it.editHomeLayout(transform) }

    val state: StateFlow<UiState?> = run {
        // Memoize expensive app-list sorting/partitioning across unrelated emissions (such as launch-count updates),
        // keeping identical list references so downstream Compose remembers skip in O(1).
        var lastRawApps: List<AppEntry>? = null
        var lastPrivateSerials: Set<Long> = emptySet()
        var lastLabelOverrides: Map<String, String> = emptyMap()
        var lastLocale: Locale? = null
        var lastCustomized: List<AppEntry> = emptyList()

        var lastHiddenKeys: List<String>? = null
        var lastHiddenApps: List<AppEntry> = emptyList()
        var lastUnfocusedVisible: List<AppEntry> = emptyList()

        var lastFocusActive = false
        var lastDistractingKeys: Set<String> = emptySet()
        var lastVisibleApps: List<AppEntry> = emptyList()

        combine(
            settingsRepository.settings,
            combine(
                appRepository.apps.map { it to true }.onStart { emit(emptyList<AppEntry>() to false) },
                pinnedShortcuts.live,
            ) { appSnapshot, live -> Triple(appSnapshot.first, appSnapshot.second, live) },
            settingsRepository.launchUsage.onStart { emit(emptyMap<String, Int>() to emptyMap<String, LaunchStats>()) },
            settingsRepository.presets.onStart { emit(emptyList()) },
            focusClock,
        ) { settings, appSnapshot, (counts, history), presets, _ ->
            // focusClock only triggers a recompute; always filter against the current time.
            val now = System.currentTimeMillis()
            val (apps, appsLoaded, liveShortcuts) = appSnapshot
            // The repository publishes profiles before the apps they belong to, so this read is current.
            val privateSerials = if (settings.drawer.showPrivateSpace) emptySet()
            else appRepository.workProfiles.value.filter { it.kind == ProfileKind.PRIVATE }.mapTo(HashSet()) { it.serial }
            val labelOverrides = if (settings.appOverrides.isEmpty()) emptyMap()
            else buildMap {
                for ((k, v) in settings.appOverrides) {
                    if (v.label != null) put(k, v.label)
                }
            }
            val locale = Locale.getDefault()
            val customizedChanged = lastRawApps !== apps ||
                lastPrivateSerials != privateSerials ||
                lastLabelOverrides != labelOverrides ||
                lastLocale != locale
            if (customizedChanged) {
                val filtered = if (privateSerials.isEmpty()) apps else apps.filterNot { it.profileSerial in privateSerials }
                lastCustomized = if (labelOverrides.isEmpty()) {
                    // AppRepository already sorted apps with Collator.getInstance(Locale.getDefault()).
                    filtered
                } else {
                    val collator = Collator.getInstance(locale)
                    filtered.map { entry ->
                        val customLabel = labelOverrides[entry.key]
                        if (customLabel != null) entry.copy(label = customLabel, originalLabel = entry.originalLabel)
                        else entry
                    }.sortedWith { a, b -> collator.compare(a.label, b.label) }
                }
                lastRawApps = apps
                lastPrivateSerials = privateSerials
                lastLabelOverrides = labelOverrides
                lastLocale = locale
                lastHiddenKeys = null
            }

            if (lastHiddenKeys != settings.hiddenApps) {
                if (settings.hiddenApps.isEmpty()) {
                    lastHiddenApps = emptyList()
                    lastUnfocusedVisible = lastCustomized
                } else {
                    val hidden = settings.hiddenApps.toHashSet()
                    val (hiddenList, visibleList) = lastCustomized.partition { it.key in hidden }
                    lastHiddenApps = hiddenList
                    lastUnfocusedVisible = visibleList
                }
                lastHiddenKeys = settings.hiddenApps
                lastDistractingKeys = emptySet()
                lastFocusActive = false
                lastVisibleApps = lastUnfocusedVisible
            }

            val focusActive = settings.focus.isActive(now)
            val distractingKeys = if (!focusActive) emptySet()
            else buildSet {
                for ((k, v) in settings.focus.apps) {
                    if (v.distracting) add(k)
                }
            }
            if (focusActive != lastFocusActive || distractingKeys != lastDistractingKeys) {
                lastVisibleApps = if (distractingKeys.isEmpty()) lastUnfocusedVisible
                else lastUnfocusedVisible.filterNot { it.key in distractingKeys }
                lastFocusActive = focusActive
                lastDistractingKeys = distractingKeys
            }

            val shownSettings = if (appsLoaded) settings.withInstalledApps(installedKeys(settings, apps, liveShortcuts.keys)) else settings
            UiState(
                settings = shownSettings,
                focusActive = focusActive,
                apps = lastVisibleApps,
                allApps = lastCustomized,
                hiddenApps = lastHiddenApps,
                appsLoaded = appsLoaded,
                launchCounts = counts,
                launchHistory = history,
                presets = presets,
                shortcuts = pinnedShortcutEntries(shownSettings, apps, liveShortcuts, privateSerials) {
                    focusActive && it in distractingKeys
                },
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

    init {
        viewModelScope.launch {
            appRepository.newApps.collect { keys -> addNewAppsToHome(keys) }
        }
    }

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events

    // Navigation state. Compose state so the UI reacts directly; not persisted across process death.
    var drawerOpen by mutableStateOf(false)
        private set
    var drawerStartsWithSearch by mutableStateOf(false)
        private set
    internal var drawerStartsInProfile by mutableStateOf(ProfileTab.PERSONAL)
        private set
    var settingsPage: SettingsPage? by mutableStateOf(null)
        private set
    private var settingsReturnPage: SettingsPage? = null
    var openFolderId: String? by mutableStateOf(null)
        private set

    /** The icon the open folder grew out of, which it closes back into; null when opened without one. */
    var openFolderAnchor: FolderAnchor? by mutableStateOf(null)
        private set

    /** The folder whose panel currently covers its icon, so the icon hides while its apps are in the panel. */
    var coveredFolderId: String? by mutableStateOf(null)

    /** The folder whose name should open in inline edit mode as soon as its panel is open, see [requestRenameFolder]. */
    var folderRenameRequest: String? by mutableStateOf(null)
        private set
    var addToFolderApp: AppEntry? by mutableStateOf(null)
        private set
    var isDefaultHome by mutableStateOf(HomeRole.isHeld(application))
        private set
    var hasContactsPermission by mutableStateOf(searchRepository.hasContactsPermission())
        private set
    var hasCalendarPermission by mutableStateOf(
        ContextCompat.checkSelfPermission(application, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED,
    )
        private set
    var atAGlanceSheetOpen by mutableStateOf(false)
        private set
    var hasNotificationAccess by mutableStateOf(NotificationAccess.isGranted(application))
        private set
    class AppEditor(val key: String)

    var appEditor by mutableStateOf<AppEditor?>(null)
        private set
    var homeEditMode by mutableStateOf(false)
        private set
    var customizeElement: HomeElement? by mutableStateOf(null)
        private set

    /** Validated backup waiting on user confirmation before overwriting settings. */
    var pendingRestore: BackupImportResult.Success? by mutableStateOf(null)
        private set
    var focusAppKey: String? by mutableStateOf(null)
        private set
    var pendingFocusLaunch: FocusLaunch? by mutableStateOf(null)
        private set
    var hasUsageAccess by mutableStateOf(false)
        private set
    var usageSnapshot: FocusUsageSnapshot? by mutableStateOf(null)
        private set
    var usageLoading by mutableStateOf(false)
        private set

    private fun ensureLaunchCounterDay(now: Long): String {
        val today = FocusPolicy.day(now).toString()
        if (launchCounterDay != today) {
            launchCounterDay = today
            todayAppOpens = emptyMap()
            mindfulSkipsToday = 0
        }
        return today
    }

    fun opensTodayFor(key: String, now: Long = System.currentTimeMillis()): Int {
        ensureLaunchCounterDay(now)
        return todayAppOpens[key] ?: 0
    }

    fun totalOpensToday(now: Long = System.currentTimeMillis()): Int {
        ensureLaunchCounterDay(now)
        return todayAppOpens.values.sum()
    }
    var showUsageExplanation by mutableStateOf(false)
        private set

    /** Whether the opt-in lock-screen accessibility service is switched on; refreshed on resume. */
    var lockAccessEnabled by mutableStateOf(LockScreenAccess.isEnabled(application))
        private set
    var showLockExplanation by mutableStateOf(false)
        private set

    fun refreshLockAccess() {
        viewModelScope.launch {
            val enabled = withContext(Dispatchers.IO) { LockScreenAccess.isEnabled(getApplication()) }
            if (lockAccessEnabled != enabled) lockAccessEnabled = enabled
        }
    }

    /** The explanation sheet is shown once ever; a later double-tap without access stays quiet. */
    private val hintPrefs = application.getSharedPreferences("hints", Context.MODE_PRIVATE)
    private var lockExplained: Boolean
        get() = hintPrefs.getBoolean(HINT_LOCK_EXPLAINED, false)
        set(value) { hintPrefs.edit { putBoolean(HINT_LOCK_EXPLAINED, value) } }

    fun manageGestureAccess() {
        if (lockAccessEnabled) openAccessibilitySettings() else showLockExplanation = true
    }

    fun dismissLockExplanation() { showLockExplanation = false }
    fun openAccessibilitySettings() {
        showLockExplanation = false
        if (!LockScreenAccess.openSettings(getApplication())) _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_accessibility))
    }

    /** Runs a double-tap on empty home space; [homeBusy] is true while edit mode, a drag or a folder owns the screen. */
    fun onHomeDoubleTap(action: DoubleTapAction, homeBusy: Boolean) {
        when (HomeGesturePolicy.doubleTap(action, homeBusy, LauncherAccessibilityService.isConnected, lockExplained)) {
            HomeGestureResult.NOTHING, HomeGestureResult.OPEN_SEARCH -> Unit
            HomeGestureResult.OPEN_DRAWER -> openDrawer()
            HomeGestureResult.OPEN_SETTINGS -> openSettings()
            HomeGestureResult.OPEN_NOTIFICATIONS -> expandNotifications()
            HomeGestureResult.LOCK_SCREEN -> if (!LauncherAccessibilityService.lockScreen()) {
                // Android unbound the service between the check and the call: treat it as off.
                refreshLockAccess()
            }
            HomeGestureResult.EXPLAIN_LOCK_ACCESS -> {
                lockExplained = true
                showLockExplanation = true
            }
        }
    }

    fun onHomeSwipeDown(action: SwipeDownAction) {
        when (HomeGesturePolicy.swipeDown(action)) {
            HomeGestureResult.OPEN_NOTIFICATIONS -> expandNotifications()
            HomeGestureResult.OPEN_SEARCH -> openDrawer(focusSearch = true)
            else -> Unit
        }
    }

    /** Runs a horizontal swipe on Vertical List home; [homeBusy] is true while editing, dragging or overlayed. */
    fun onHomeHorizontalSwipe(action: HorizontalSwipeAction, homeBusy: Boolean) {
        when (HomeGesturePolicy.horizontalSwipe(action, homeBusy)) {
            HomeGestureResult.OPEN_DRAWER -> openDrawer()
            HomeGestureResult.OPEN_SEARCH -> openDrawer(focusSearch = true)
            HomeGestureResult.OPEN_NOTIFICATIONS -> expandNotifications()
            HomeGestureResult.OPEN_SETTINGS -> openSettings()
            else -> Unit
        }
    }

    fun openFocusOptions(key: String) { focusAppKey = key }
    fun closeFocusOptions() { focusAppKey = null }
    fun explainUsageAccess() { showUsageExplanation = true }
    fun dismissUsageExplanation() { showUsageExplanation = false }
    fun openUsageAccessSettings() {
        showUsageExplanation = false
        if (!usageAccess.openSettings()) _events.tryEmit(UiEvent.Message(R.string.focus_usage_settings_unavailable))
    }
    fun setAppFocus(key: String, options: AppFocusOptions) {
        update { current ->
            val previous = current.focus.apps[key] ?: AppFocusOptions()
            var updated = if (previous.dailyLimitMinutes != options.dailyLimitMinutes) {
                options.copy(extensionDay = null, extendedUsageMillis = 0)
            } else options
            if (previous.dailyLaunchLimit != options.dailyLaunchLimit) {
                updated = updated.copy(launchExtensionDay = null, extendedLaunchLimit = 0)
            }
            current.copy(focus = current.focus.copy(apps = current.focus.apps + (key to updated.normalized())))
        }
        if (options.dailyLimitMinutes > 0 && !usageAccess.isGranted()) explainUsageAccess()
    }
    fun toggleFocus() = update { current ->
        current.copy(focus = current.focus.toggled(System.currentTimeMillis()))
    }
    /** Starts Focus for [durationMinutes] (or until turned off when null) in one tap. */
    fun startQuickFocus(durationMinutes: Int?) = update { current ->
        current.copy(focus = current.focus.startTimed(durationMinutes, System.currentTimeMillis()))
    }
    /** Replaces the recurring Focus windows; a skip of an earlier window no longer applies to the new set. */
    fun setFocusSchedules(schedules: List<FocusSchedule>) = update { current ->
        current.copy(focus = current.focus.copy(schedules = schedules, scheduleSkippedUntil = null).normalized())
    }
    fun refreshFocus() {
        val currentState = state.value
        val knownFocus = currentState?.settings?.focus
        val now = System.currentTimeMillis()
        if (knownFocus != null) {
            val hasScheduledOrTimed = knownFocus.active || knownFocus.schedules.isNotEmpty() || knownFocus.scheduleSkippedUntil != null
            val hasUsageTools = knownFocus.screenTimeGlance || knownFocus.dailyGoalMinutes > 0 ||
                knownFocus.apps.values.any { it.dailyLimitMinutes > 0 }
            if (!hasScheduledOrTimed && !hasUsageTools) return
            if (knownFocus.isActive(now) != currentState.focusActive) {
                focusClock.value = now
            }
            if (knownFocus.millisUntilNextBoundary(now) != null) {
                focusRearm.update { it + 1 }
            }
        } else {
            focusClock.value = now
            focusRearm.update { it + 1 }
        }
        viewModelScope.launch {
            val focus = knownFocus ?: settingsRepository.settings.first().focus
            val expiredNow = System.currentTimeMillis()
            if (focus != focus.expired(expiredNow)) {
                settingsRepository.update { it.copy(focus = it.focus.expired(expiredNow)) }
            }
            if (focus.screenTimeGlance || focus.dailyGoalMinutes > 0 || focus.apps.values.any { it.dailyLimitMinutes > 0 }) {
                hasUsageAccess = withContext(Dispatchers.IO) { usageAccess.isGranted() }
                if (focus.screenTimeGlance || focus.dailyGoalMinutes > 0) refreshUsageGlance()
            }
        }
    }
    fun refreshUsageGlance() {
        viewModelScope.launch {
            usageLoading = true
            usageSnapshot = withContext(Dispatchers.IO) { usageAccess.today() }
            hasUsageAccess = usageAccess.isGranted()
            usageLoading = false
        }
    }

    override fun onCleared() {
        runCatching { app.unregisterReceiver(focusTimeReceiver) }
    }

    val drawerMotion = DrawerMotion(viewModelScope)

    fun beginDrawerSwipe() {
        openFolderId = null
        drawerStartsWithSearch = false
        drawerStartsInProfile = ProfileTab.PERSONAL
        drawerOpen = true
        drawerMotion.begin()
    }

    fun finishDrawerSwipe(velocityY: Float, cancelled: Boolean = false) {
        val open = !cancelled && drawerMotion.shouldOpen(velocityY)
        drawerOpen = open
        if (open) drawerStartsWithSearch = state.value?.settings?.gestures?.swipeUp == org.openminimal.launcher.data.SwipeUpAction.OPEN_SEARCH
        drawerMotion.settle(open, velocityY)
    }

    fun finishDrawerPull(velocityY: Float) {
        drawerOpen = drawerMotion.shouldOpen(velocityY)
        if (!drawerOpen) hiddenUnlocked = false
        drawerMotion.settle(drawerOpen, velocityY)
    }

    fun openDrawer(focusSearch: Boolean = false, profile: ProfileTab = ProfileTab.PERSONAL) {
        openFolderId = null
        if (!drawerOpen) lockHidden(leavingSection = true)
        drawerStartsWithSearch = focusSearch
        drawerStartsInProfile = profile
        drawerOpen = true
        drawerMotion.settle(true)
    }

    /** Text from voice search waiting for the drawer's search field to take it; null once consumed. */
    var pendingSearchText by mutableStateOf<String?>(null)

    /** Opens the drawer search with what the user said. Matching stays local; nothing is sent anywhere. */
    fun searchByVoice(text: String) {
        pendingSearchText = text
        openDrawer(focusSearch = true)
    }

    /** True while the drawer's Hidden apps section is unlocked; it locks again when the drawer closes or the launcher pauses. */
    var hiddenUnlocked by mutableStateOf(false)
        private set
    private var hiddenAuthInFlight = false
    private var hiddenAuthGeneration = 0

    fun unlockHidden(activity: android.app.Activity, title: String) {
        if (hiddenAuthInFlight) return
        hiddenAuthInFlight = true
        val generation = hiddenAuthGeneration
        HiddenAppsLock.authenticate(activity, title) { ok ->
            hiddenAuthInFlight = false
            if (ok && generation == hiddenAuthGeneration) hiddenUnlocked = true
        }
    }

    /** The PIN fallback pauses the launcher while it asks, so a pause during the prompt does not count. */
    fun lockHidden(leavingSection: Boolean = false) {
        if (leavingSection) hiddenAuthGeneration++
        if (leavingSection || !hiddenAuthInFlight) hiddenUnlocked = false
    }

    fun hideAll(keys: Collection<String>) {
        if (keys.isEmpty()) return
        update { HiddenAppsModel.hideAll(it, keys) }
    }

    fun closeDrawer() {
        lockHidden(leavingSection = true)
        drawerOpen = false
        drawerMotion.settle(false)
    }

    fun openSettings(page: SettingsPage = SettingsPage.ROOT) {
        val origin = settingsPage
        openFolderId = null
        atAGlanceSheetOpen = false
        if (customizeElement != null) closeCustomizeSheet()
        homeEditMode = false
        closeDrawer()
        settingsReturnPage = if (page == SettingsPage.PRESET_STORE) origin
            else org.openminimal.launcher.ui.home.SettingsReturnPolicy.returnOverride(origin, page)
        settingsPage = page
    }

    fun enterHomeEditMode() {
        if (refusedByLock()) return
        openFolderId = null
        homeEditMode = true
    }

    fun exitHomeEditMode() {
        if (customizeElement != null) closeCustomizeSheet()
        homeEditMode = false
    }

    fun openCustomizeSheet(element: HomeElement) {
        atAGlanceSheetOpen = false
        if (customizeElement == element) return
        if (customizeElement != null) {
            commitDetachedCustomizeSession()
        }
        openFolderId = null
        customizeElement = element
        val snapshot = state.value?.settings
        if (snapshot != null) {
            customizeSession.begin(element, resolveInstalled(snapshot).normalized())
            captureWidgetRectsForUndo(element)
        } else {
            viewModelScope.launch {
                val current = resolveInstalled(settingsRepository.settings.first()).normalized()
                if (customizeElement == element && customizeSession.activeElement == null) {
                    customizeSession.begin(element, current)
                    captureWidgetRectsForUndo(element)
                }
            }
        }
    }

    /** Only the grid sheet changes columns/rows, which re-fits (narrows) widgets; remember where they were. */
    private fun captureWidgetRectsForUndo(element: HomeElement) {
        if (element != HomeElement.GRID) return
        val rects = viewModelScope.async {
            WidgetRuntime.get(app).store.read().placements.associate { it.appWidgetId to it.rect }
        }
        customizeSession.attachWidgetRects(element, rects)
    }

    fun closeCustomizeSheet() {
        if (customizeElement == null) return
        customizeElement = null
        commitDetachedCustomizeSession()
    }

    fun openMoreSettingsFromSheet(element: HomeElement) {
        closeCustomizeSheet()
        homeEditMode = false
        openSettings(CustomizeOptions.settingsPageFor(element))
    }

    private fun commitDetachedCustomizeSession() {
        val pendingRects = customizeSession.takeWidgetRects()
        val (element, baseline) = customizeSession.detach() ?: return
        viewModelScope.launch {
            // Wait for the capture so a quickly closed Grid sheet still records where widgets were.
            val widgetRects = pendingRects?.await()
            var emitted: UiEvent? = null
            settingsRepository.update { current ->
                val resolved = resolveInstalled(current).normalized()
                val committed = customizeSession.commitDetached(element, baseline, resolved, widgetRects)
                if (committed != null) {
                    emitted = UiEvent.Undoable(committed.second, UndoMessageKind.ElementCustomized(committed.first))
                }
                resolved
            }
            emitted?.let(_events::tryEmit)
        }
    }

    fun openFolder(folderId: String, anchor: FolderAnchor? = null) {
        openFolderAnchor = anchor
        openFolderId = folderId
    }

    fun closeFolder() {
        openFolderId = null
        folderRenameRequest = null
    }

    /** Opens the folder with its title already being edited in place, the way tapping the title does. */
    fun requestRenameFolder(folderId: String, anchor: FolderAnchor? = null) {
        folderRenameRequest = folderId
        openFolder(folderId, anchor)
    }

    fun consumeFolderRenameRequest() {
        folderRenameRequest = null
    }

    fun requestAddToFolder(app: AppEntry) {
        if (refusedByLock()) return
        addToFolderApp = app
    }

    fun dismissAddToFolder() {
        addToFolderApp = null
    }

    /** The folder whose batch "Add apps" picker is open: [key] is its `folder:<id>` key. */
    data class FolderAddApps(val key: String, val vertical: Boolean)

    var folderAddApps: FolderAddApps? by mutableStateOf(null)
        private set

    fun requestAddAppsToFolder(key: String, vertical: Boolean) {
        if (refusedByLock()) return
        folderAddApps = FolderAddApps(key, vertical)
    }

    fun dismissAddAppsToFolder() {
        folderAddApps = null
    }

    /** Adds the checked [appKeys] to the folder the picker is for, then closes the picker. */
    fun addAppsToFolder(target: FolderAddApps, appKeys: Collection<String>) {
        folderAddApps = null
        if (appKeys.isEmpty() || refusedByLock()) return
        if (target.vertical) {
            updateHomeLayout { it.withAppsAddedToVerticalFolder(target.key, appKeys) }
        } else {
            val id = HomeFolder.idFromKey(target.key) ?: return
            val context = gridContext ?: return
            updateHomeLayout { it.withAppsAddedToFolder(id, appKeys, context) }
        }
    }

    /** Steps back inside settings; leaves settings from the root page. */
    fun settingsBack() {
        val next = if (settingsPage == SettingsPage.PRESET_STORE) settingsReturnPage
            else org.openminimal.launcher.ui.home.SettingsReturnPolicy.backTarget(settingsPage, settingsReturnPage)
        settingsReturnPage = null
        settingsPage = next
    }

    /** Home button pressed while the launcher is already visible: return to the home surface. */
    var homeResetToken by mutableIntStateOf(0)
        private set

    fun openAtAGlanceSheet() {
        openFolderId = null
        if (customizeElement != null) closeCustomizeSheet()
        atAGlanceSheetOpen = true
    }

    fun closeAtAGlanceSheet() {
        atAGlanceSheetOpen = false
    }

    fun onHomeReselected() {
        homeResetToken++
        dismissLockExplanation()
        dismissNotificationExplanation()
        dismissUsageExplanation()
        closeDrawer()
        settingsPage = null
        settingsReturnPage = null
        closeAppEditor()
        closeFolderEditor()
        focusAppKey = null
        dismissFocusLaunch()
        openFolderId = null
        folderRenameRequest = null
        addToFolderApp = null
        folderAddApps = null
        atAGlanceSheetOpen = false
        if (customizeElement != null) closeCustomizeSheet()
        homeEditMode = false
    }

    private var previousWallpaperId: Int? = null

    private fun systemWallpaperId(): Int? = runCatching {
        WallpaperManager.getInstance(app).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    }.getOrNull()

    fun refreshHomeRole() {
        previousWallpaperId?.let { before ->
            previousWallpaperId = null
            // A cancelled system picker must leave the local artwork alone.
            if (systemWallpaperId()?.let { it != before } == true) useDeviceWallpaper()
        }
        refreshFocus()
        hasContactsPermission = searchRepository.hasContactsPermission()
        hasCalendarPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        viewModelScope.launch {
            val held = withContext(Dispatchers.IO) { HomeRole.isHeld(getApplication()) }
            if (isDefaultHome != held) isDefaultHome = held
        }
    }

    fun refreshNotificationAccess() {
        viewModelScope.launch {
            val granted = withContext(Dispatchers.IO) { NotificationAccess.isGranted(getApplication()) }
            if (hasNotificationAccess != granted) hasNotificationAccess = granted
            if (!granted) {
                NotificationDotStore.clear()
                NotificationPreviewStore.clear()
            }
        }
    }

    fun refreshIconPacks() {
        viewModelScope.launch { iconPackRepository.refreshPacks() }
    }

    // Stage a change until the user accepts the disclosure. Dismissing it must not enable previews later.
    private var notificationChange: ((LauncherSettings) -> LauncherSettings)? = null
    var showNotificationExplanation by mutableStateOf(false)
        private set

    fun requestNotificationFeature(enable: Boolean, change: (LauncherSettings) -> LauncherSettings) {
        if (!enable || hasNotificationAccess) return update(change)
        notificationChange = change
        showNotificationExplanation = true
    }

    fun openNotificationAccessSettings() {
        if (hasNotificationAccess) launchNotificationSettings() else showNotificationExplanation = true
    }

    fun dismissNotificationExplanation() {
        notificationChange = null
        showNotificationExplanation = false
    }

    fun confirmNotificationExplanation() {
        val change = notificationChange
        dismissNotificationExplanation()
        if (change != null) update(change)
        launchNotificationSettings()
    }

    private fun launchNotificationSettings() {
        if (!NotificationAccess.openSettings(getApplication())) {
            _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_notification_access))
        }
    }

    /** Opens the system's per-app language screen for this launcher (Android 13+). */
    fun openAppLanguageSettings() {
        if (!AppLanguageSettings.open(getApplication())) {
            _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_language_settings))
        }
    }

    data class FolderEditor(val key: String, val vertical: Boolean)

    var folderEditor by mutableStateOf<FolderEditor?>(null)
        private set

    fun openFolderEditor(key: String, vertical: Boolean) {
        folderEditor = FolderEditor(key, vertical)
    }

    fun closeFolderEditor() {
        folderEditor = null
    }

    fun saveFolderAppearance(editor: FolderEditor, appearance: FolderAppearance) {
        val id = HomeFolder.idFromKey(editor.key) ?: return
        update { settings ->
            val folders = if (editor.vertical) settings.vertical.folders else settings.grid.folders
            val folder = folders[id] ?: return@update settings
            val updated = folders + (id to folder.copy(appearance = appearance))
            if (editor.vertical) settings.copy(vertical = settings.vertical.copy(folders = updated))
            else settings.copy(grid = settings.grid.copy(folders = updated))
        }
        closeFolderEditor()
    }

    fun openAppEditor(key: String) {
        closeAppEditor()
        appEditor = AppEditor(key)
    }

    fun closeAppEditor() {
        appEditor = null
        val hadImport = galleryImportJob?.isActive == true
        galleryImportJob?.cancel()
        galleryImportJob = null
        importingGalleryIcon = false
        galleryIconError = false
        if (galleryDraft != null || hadImport) {
            galleryDraft = null
            viewModelScope.launch { galleryMutex.withLock { pruneGalleryIcons() } }
        }
    }

    fun importGalleryIcon(editor: AppEditor, uri: Uri) {
        if (appEditor !== editor || importingGalleryIcon) return
        importingGalleryIcon = true
        galleryIconError = false
        galleryImportJob = viewModelScope.launch {
            try {
                val (id, bytes) = withContext(Dispatchers.IO) {
                    val bytes = galleryStore.prepare(app, uri)
                    GalleryIconData.id(bytes) to bytes
                }
                galleryMutex.withLock {
                    try {
                        withContext(Dispatchers.IO) { galleryStore.write(id, bytes) }
                        galleryDraft = GalleryDraft(CustomIconRef.Gallery(id))
                    } finally {
                        withContext(NonCancellable) { pruneGalleryIcons() }
                    }
                }
            } catch (_: IOException) {
                if (appEditor === editor) galleryIconError = true
            } catch (_: IllegalArgumentException) {
                if (appEditor === editor) galleryIconError = true
            } catch (_: SecurityException) {
                if (appEditor === editor) galleryIconError = true
            } finally {
                if (galleryImportJob === coroutineContext[Job]) importingGalleryIcon = false
            }
        }
    }

    /** Called with the gallery lock held so cleanup cannot race a save or restore. */
    private suspend fun pruneGalleryIcons() {
        val retained = undoTracker.current?.settings?.appOverrides?.galleryIconIds().orEmpty() +
            listOfNotNull(galleryDraft?.icon?.id)
        try {
            withContext(Dispatchers.IO) { galleryStore.prune(settingsRepository.persistedGalleryIconIds() + retained) }
        } catch (error: IOException) {
            android.util.Log.w("OpenMinimal", "Gallery icon cleanup could not read settings", error)
        }
    }

    fun saveAppOverride(editor: AppEditor, label: String?, icon: CustomIconRef?) {
        val key = editor.key
        val override = AppOverride(label = label, icon = icon).normalized()
        viewModelScope.launch {
            galleryMutex.withLock {
                if (appEditor !== editor) return@launch
                try {
                    if (icon is CustomIconRef.Gallery) {
                        // The file may have been pruned while this editor was waiting to save.
                        val exists = withContext(Dispatchers.IO) { galleryStore.contains(icon.id) }
                        if (appEditor !== editor) return@launch
                        if (!exists) throw IOException("Gallery icon is missing")
                    }
                    var replacedGallery = false
                    settingsRepository.update { stored ->
                        val current = resolveInstalled(stored)
                        val updated = current.appOverrides.toMutableMap()
                        val previous = updated[key]?.icon
                        replacedGallery = previous is CustomIconRef.Gallery && previous != override.icon
                        if (override.isEmpty) updated.remove(key) else updated[key] = override
                        current.copy(appOverrides = updated)
                    }
                    if (replacedGallery) undoTracker.forgetGalleryIcons { it == key }
                    iconRepository.clear()
                    if (appEditor === editor) closeAppEditor()
                    pruneGalleryIcons()
                } catch (_: IOException) {
                    _events.tryEmit(UiEvent.Message(R.string.edit_app_save_error))
                }
            }
        }
    }

    /** Clears every custom label and icon at once; each app goes back to its own name and the active icon pack. */
    fun resetAllAppOverrides() = resetAppOverrides(null)

    private fun resetAppOverrides(key: String?) {
        viewModelScope.launch {
            galleryMutex.withLock {
                try {
                    settingsRepository.update { stored ->
                        val current = resolveInstalled(stored)
                        if (key == null) CustomizedApps.resetAll(current) else CustomizedApps.reset(current, key)
                    }
                    undoTracker.forgetGalleryIcons { key == null || it == key }
                    iconRepository.clear()
                    pruneGalleryIcons()
                } catch (_: IOException) {
                    _events.tryEmit(UiEvent.Message(R.string.edit_app_save_error))
                }
            }
        }
    }

    /** Copies the PII-free diagnostics text (versions, device model, layout, style, grid size) to the clipboard. */
    fun copyDiagnostics() {
        val settings = state.value?.settings ?: return
        val text = Diagnostics.from(
            settings = settings,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            isDevBuild = AboutInfo.isDevBuild(BuildConfig.APPLICATION_ID),
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            deviceModel = AboutInfo.deviceModel(Build.MANUFACTURER, Build.MODEL),
        )
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        val copied = runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("OpenMinimal diagnostics", text)) }.isSuccess
        _events.tryEmit(UiEvent.Message(if (copied) R.string.about_diagnostics_copied else R.string.about_diagnostics_failed))
    }

    fun resetAppOverride(key: String) = resetAppOverrides(key)

    fun launchShortcut(shortcut: AppShortcutItem, source: AppLaunchSource?) {
        val apps = state.value?.allApps ?: return
        // A pinned shortcut's popup lists its app's shortcuts; they launch as that app's.
        val entry = apps.firstOrNull { it.key == shortcut.appKey }
            ?: PinnedShortcutKey.decode(shortcut.appKey)?.let { owner ->
                apps.firstOrNull { it.packageName == owner.packageName && it.profileSerial == owner.serial }
            }
            ?: return
        requestFocusLaunch(entry, source, shortcut)
    }

    /**
     * The home drag for [shortcut] held in an app popup. It travels like an app from the drawer and is pinned
     * where it lands (see [commitHomeDrop]); a shortcut that is already on the home moves there instead.
     */
    fun shortcutDrag(shortcut: AppShortcutItem): org.openminimal.launcher.ui.components.AppDrag? {
        // An open folder covers the home, and closing it would take the popup (and the gesture) with it.
        if (openFolderId != null) return null
        val serial = pinnedShortcuts.serialOf(shortcut.info.userHandle)
        val key = pinnedShortcuts.keyOf(shortcut.info, serial) ?: return null
        pinnedShortcuts.prime(key, shortcut.info)
        val entry = state.value?.shortcuts?.get(key) ?: AppEntry(
            key = key,
            packageName = shortcut.packageName,
            label = shortcut.label,
            isSystem = true,
            iconRevision = shortcut.info.lastChangedTimestamp * 31,
            profileSerial = serial,
        )
        return homeDrag.dragOf(entry, DragOrigin.DRAWER, onDropped = ::closeDrawer)
    }

    /** The shortcut popup's non-drag path uses the same free-cell placement as a confirmed pin request. */
    fun pinPopupShortcut(shortcut: AppShortcutItem): Boolean {
        if (refusedByLock()) return false
        val serial = pinnedShortcuts.serialOf(shortcut.info.userHandle)
        val key = pinnedShortcuts.keyOf(shortcut.info, serial) ?: return false
        pinnedShortcuts.prime(key, shortcut.info)
        viewModelScope.launch {
            var message = R.string.pin_failed
            try {
                settingsRepository.update { current ->
                    if (current.lockHomeLayout) {
                        message = R.string.home_layout_locked_message
                        return@update current
                    }
                    val result = resolveInstalled(current).withPinnedShortcut(key, shortcut.label, gridContext)
                    if (result.outcome == PinOutcome.NO_ROOM) {
                        message = R.string.pin_no_room
                        current
                    } else {
                        pinnedShortcuts.expect(key, shortcut.label)
                        message = R.string.pin_added
                        result.settings
                    }
                }
            } catch (_: IOException) {
                message = R.string.pin_failed
            }
            if (message == R.string.pin_added) {
                closeFolder()
                closeDrawer()
            }
            _events.tryEmit(UiEvent.Message(message))
        }
        return true
    }

    private fun resolveInstalled(current: LauncherSettings): LauncherSettings {
        val snapshot = state.value?.takeIf { it.appsLoaded } ?: return current
        val installed = installedKeys(current, snapshot.allApps, pinnedShortcuts.live.value.keys)
        return current.withInstalledApps(installed)
    }

    /** Installed app keys, kept placements of paused profiles and the pinned shortcuts Android reports. */
    private fun installedKeys(settings: LauncherSettings, apps: List<AppEntry>, liveShortcuts: Set<String>): Set<String> =
        appRepository.installedKeys(settings, apps) + liveShortcuts

    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            settingsRepository.update { current ->
                transform(resolveInstalled(current))
            }
        }
    }

    private fun updateUndoable(
        kind: (previous: LauncherSettings, updated: LauncherSettings) -> UndoMessageKind,
        unchangedFallback: UiEvent? = null,
        requiresUnlockedLayout: Boolean = false,
        transform: (LauncherSettings) -> LauncherSettings,
    ) {
        viewModelScope.launch {
            var emitted: UiEvent? = null
            var clearIcons = false
            settingsRepository.update { current ->
                if (requiresUnlockedLayout && current.lockHomeLayout) return@update current
                val previous = resolveInstalled(current).normalized()
                val updated = transform(previous).normalized()
                clearIcons = previous.appearance.iconPackPackage != updated.appearance.iconPackPackage ||
                    previous.appearance.iconPackMaskUnsupported != updated.appearance.iconPackMaskUnsupported ||
                    previous.appOverrides != updated.appOverrides
                val token = undoTracker.recordIfChanged(previous, updated)
                emitted = if (token != null) {
                    UiEvent.Undoable(token, kind(previous, updated))
                } else {
                    unchangedFallback
                }
                updated
            }
            if (clearIcons) iconRepository.clear()
            emitted?.let(_events::tryEmit)
        }
    }

    fun undo(token: Long) {
        viewModelScope.launch {
            val snapshot = galleryMutex.withLock {
                val previous = undoTracker.consume(token) ?: return@launch
                val restoredSettings = if (previous.previousRestoredWidgetSetup != null) {
                    previous.settings
                } else {
                    previous.settings.copy(lockHomeLayout = settingsRepository.settings.first().lockHomeLayout)
                }
                settingsRepository.restoreSnapshot(
                    settings = restoredSettings,
                    launchCounts = previous.launchCounts,
                    presets = previous.presets,
                )
                pruneGalleryIcons()
                previous
            }
            val internalRects = snapshot.restoredInternalWidgetRects
            val previousRestored = snapshot.previousRestoredWidgetSetup
            val grid = snapshot.settings.grid
            if (snapshot.widgetRects != null || !internalRects.isNullOrEmpty() || previousRestored != null) {
                if (snapshot.widgetRects != null || !internalRects.isNullOrEmpty()) {
                    // Let the restored grid reach the UI first, so re-fit uses the previous geometry.
                    withTimeoutOrNull(2_000) {
                        state.first { it?.settings?.grid?.let { g -> g.columns == grid.columns && g.rows == grid.rows } == true }
                    }
                }
                val coordinator = WidgetRuntime.get(app).coordinator
                snapshot.widgetRects?.let { coordinator.restoreRects(it, grid.columns, grid.rows) }
                if (previousRestored != null) {
                    val restored = try {
                        coordinator.undoBackupRestore(
                            internalTargets = internalRects.orEmpty(),
                            previousRestoredSetup = previousRestored,
                            columns = grid.columns,
                            rows = grid.rows,
                        )
                    } catch (e: IOException) {
                        InternalWidgetRestore(missedPositions = internalRects?.keys.orEmpty())
                    }
                    if (restored.missedPositions.isNotEmpty()) {
                        _events.tryEmit(UiEvent.Message(R.string.message_backup_widgets_undo_incomplete))
                    }
                } else if (!internalRects.isNullOrEmpty()) {
                    val restored = try {
                        coordinator.restoreInternalPlacements(internalRects, grid.columns, grid.rows, relocateIfBlocked = false)
                    } catch (e: IOException) {
                        InternalWidgetRestore(missedPositions = internalRects.keys)
                    }
                    if (restored.missedPositions.isNotEmpty()) {
                        _events.tryEmit(UiEvent.Message(R.string.message_backup_widgets_undo_incomplete))
                    }
                }
            }
            iconRepository.clear()
        }
    }

    fun setLayout(mode: LayoutMode) = update { it.withLayoutChoice(mode) }

    fun place(key: String, placement: Placement) {
        if (refusedByLock()) return
        updateHomeLayout { it.withPlacement(key, placement) }
    }

    internal fun addStarterFavorites(keys: List<String>) {
        if (refusedByLock()) return
        updateHomeLayout { it.withFavoritesAppended(keys) }
    }

    /** Replaces the dock item named by the accessibility action, even if its slot has since moved. */
    fun replaceDockItem(key: String, displacedKey: String) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        updateHomeLayout { current ->
            val dock = current.grid.dock
            val index = dock.indexOf(displacedKey)
            if (index < 0 || key in dock || dock.size < current.effectiveDockMaxIcons()) return@updateHomeLayout current
            val folder = current.grid.folderContaining(key)
            if (folder == null) current.withDockDrop(key, index, replace = true, context)
            else current.withFolderAppDroppedToDock(folder.id, key, index, replace = true, context)
        }
    }

    fun unplace(key: String, placement: Placement) {
        if (refusedByLock()) return
        val snapshot = state.value
        val label = snapshot?.app(key)?.label ?: snapshot?.hiddenApps?.firstOrNull { it.key == key }?.label
            ?: snapshot?.settings?.vertical?.folder(key)?.name?.takeIf { placement == Placement.VERTICAL_FAVORITES }
            ?: HomeFolder.idFromKey(key)?.let { snapshot?.settings?.grid?.folders?.get(it)?.name }
                ?.takeIf { placement == Placement.GRID_HOME || placement == Placement.GRID_DOCK }
        updateUndoable(requiresUnlockedLayout = true, kind = { _, _ -> UndoMessageKind.AppRemoved(label, placement) }) {
            it.withoutPlacement(key, placement)
        }
    }

    fun resetSection(transform: (LauncherSettings) -> LauncherSettings) {
        updateUndoable(kind = { _, _ -> UndoMessageKind.SectionReset }, transform = transform)
    }

    /**
     * Steps [key] along its list. On the classic home the "list" is reading order of the grid cells
     * across pages, so the step skips widgets and honors gaps; it needs the geometry the grid last reported.
     */
    fun move(key: String, placement: Placement, offset: Int) {
        if (refusedByLock()) return
        val context = gridContext
        if (placement == Placement.GRID_HOME && context != null) {
            updateHomeLayout { it.withGridIconShifted(key, offset, context) }
        } else {
            updateHomeLayout { it.withMoved(key, placement, offset) }
        }
    }

    // Written by the classic grid every composition so the non-drag move actions use what is on screen.
    @Volatile
    private var gridContext: GridContext? = null

    /** The classic grid reports its effective column count, rows per page and the widget rects it keeps clear. */
    fun reportGridGeometry(columns: Int, rows: Int, blocked: List<CellRect>) {
        gridContext = GridContext(columns, rows, blocked)
    }

    /** Saves the cells previewed during a widget drag, provided the home grid still matches it. */
    internal suspend fun persistWidgetIconCells(expectedGrid: GridLayoutState, cells: Map<String, GridCell>): Boolean {
        var saved = false
        settingsRepository.update { current ->
            val installed = resolveInstalled(current)
            if (installed.lockHomeLayout || installed.layoutMode != LayoutMode.GRID || installed.grid != expectedGrid ||
                !expectedGrid.pinned.containsAll(cells.keys)
            ) return@update current
            saved = true
            installed.withGridCells(expectedGrid.cells + cells)
        }
        return saved
    }

    /**
     * Everything an icon or folder drag needs to land: the home grid, dock, or folder it was dropped on,
     * the drag state that carries the held item between surfaces, and what to commit.
     */
    val homeDrag = HomeDragState(
        commit = { key, origin, originFolderId, cell, dock, folderAction, reflow ->
            commitHomeDrop(key, origin, originFolderId, cell, dock, folderAction, reflow)
        },
        commitFolderReorder = { folderId, appKey, toIndex ->
            reorderFolderApp(folderId, appKey, toIndex)
            true
        },
        commitAction = { key, origin, action -> commitDragAction(key, origin, action) },
    )
    internal val verticalFavoriteDrag = org.openminimal.launcher.ui.home.VerticalFavoriteDrag()

    internal fun moveVerticalFavorite(key: String, target: String) {
        if (refusedByLock()) return
        updateHomeLayout { it.withFavoriteMovedTo(key, target) }
    }

    internal fun groupVerticalFavorite(key: String, target: String) {
        if (refusedByLock()) return
        val defaultName = app.getString(R.string.folder_default_name)
        updateHomeLayout { it.withVerticalFavoriteGrouped(key, target, defaultName) }
    }

    internal fun renameVerticalFolder(key: String, name: String) {
        val defaultName = app.getString(R.string.folder_default_name)
        update { it.withVerticalFolderRenamed(key, name, defaultName) }
    }

    internal fun moveVerticalFavoriteOut(key: String, anchor: String? = null, after: Boolean = true) {
        if (refusedByLock()) return
        updateHomeLayout { it.withVerticalFavoriteMovedOut(key, anchor, after) }
    }

    /** An app dragged to another app's place inside the same Vertical folder. */
    internal fun moveVerticalFolderApp(key: String, target: String) {
        if (refusedByLock()) return
        updateHomeLayout { it.withVerticalFolderAppMovedTo(key, target) }
    }

    /** A folder app dropped onto another favorite: out of its folder and into a folder with that favorite. */
    internal fun groupVerticalFolderApp(key: String, target: String) {
        if (refusedByLock()) return
        val defaultName = app.getString(R.string.folder_default_name)
        updateHomeLayout { it.withVerticalFolderAppGrouped(key, target, defaultName) }
    }

    init {
        viewModelScope.launch {
            appRepository.removedPackages.collect { removal ->
                if (homeDrag.app?.key?.let(removal::owns) == true || homeDrag.folderApps.any { removal.owns(it.key) }) {
                    homeDrag.reset()
                }
                if (verticalFavoriteDrag.heldApps.any(removal::owns)) verticalFavoriteDrag.cancel()
                if (appEditor?.key?.let(removal::owns) == true) closeAppEditor()
                galleryMutex.withLock {
                    undoTracker.removePackage(removal)
                    try {
                        settingsRepository.removePackage(removal)
                        pruneGalleryIcons()
                    } catch (error: IOException) {
                        android.util.Log.w("OpenMinimal", "Package removal cleanup could not be saved", error)
                    }
                }
            }
        }
    }

    /** Remove takes the held home or dock item off the home (with Undo); Uninstall hands over to the system dialog. */
    private fun commitDragAction(key: String, origin: DragOrigin, action: DragAction): Boolean {
        if (action == DragAction.REMOVE && refusedByLock()) return false
        val folderId = HomeFolder.idFromKey(key)
        return when (action) {
            DragAction.REMOVE -> when {
                // An app dragged out of a folder leaves the folder, which turns back into an app if one is left.
                origin == DragOrigin.FOLDER -> {
                    val grid = state.value?.settings?.grid ?: return false
                    val folder = grid.folderContaining(key) ?: return false
                    unplace(key, if (folder.key in grid.dock) Placement.GRID_DOCK else Placement.GRID_HOME)
                    true
                }
                origin != DragOrigin.HOME && origin != DragOrigin.DOCK -> false
                folderId != null -> {
                    removeFolder(folderId)
                    true
                }
                else -> {
                    unplace(key, if (origin == DragOrigin.DOCK) Placement.GRID_DOCK else Placement.GRID_HOME)
                    true
                }
            }
            DragAction.UNINSTALL -> {
                state.value?.app(key)?.takeIf { !it.isSystem }?.let(::uninstall)
                false
            }
        }
    }

    private fun commitHomeDrop(
        key: String,
        origin: DragOrigin,
        originFolderId: String?,
        cell: GridCell?,
        dock: DockTarget?,
        folderAction: FolderDropAction?,
        reflow: Map<String, GridCell> = emptyMap(),
    ): Boolean {
        if (refusedByLock()) return false
        val context = gridContext ?: return false
        // Read now: the drag forgets the held item once its drop settles, before the update below runs.
        val shortcutLabel = homeDrag.app?.takeIf { it.key == key && it.isShortcut && origin == DragOrigin.DRAWER }?.label
        if (shortcutLabel != null) pinnedShortcuts.expect(key, shortcutLabel)
        when {
            folderAction is FolderDropAction.CreateFolder -> {
                val defaultName = getApplication<Application>().getString(R.string.folder_default_name)
                updateHomeLayout { it.withDroppedShortcut(key, shortcutLabel).withFolderCreated(folderAction.targetKey, key, context, defaultName) }
                if (origin == DragOrigin.FOLDER) closeFolder()
            }
            folderAction is FolderDropAction.AddToFolder -> {
                updateHomeLayout { it.withDroppedShortcut(key, shortcutLabel).withAppAddedToFolder(folderAction.folderId, key, context) }
                if (origin == DragOrigin.FOLDER) closeFolder()
            }
            dock != null -> {
                if (origin == DragOrigin.FOLDER && originFolderId != null) {
                    updateHomeLayout { it.withDroppedShortcut(key, shortcutLabel).withFolderAppDroppedToDock(originFolderId, key, dock.index, dock.replace, context) }
                    closeFolder()
                } else {
                    updateHomeLayout { it.withDroppedShortcut(key, shortcutLabel).withDockDrop(key, dock.index, dock.replace, context) }
                }
            }
            cell != null -> {
                // The icons that shifted to open a gap move first, in the same undoable change, so the drop
                // lands on a free cell.
                if (origin == DragOrigin.FOLDER && originFolderId != null) {
                    updateHomeLayout { it.withDroppedShortcut(key, shortcutLabel).withGridIconsMoved(reflow, context).withFolderAppDroppedToGrid(originFolderId, key, cell, context) }
                    closeFolder()
                } else {
                    updateHomeLayout {
                        it.withDroppedShortcut(key, shortcutLabel).withGridIconsMoved(reflow, context, held = key, heldTo = cell)
                            .withGridIconDropped(key, cell, context.columns, context.blocked, context.rows)
                    }
                }
            }
            else -> return false
        }
        return true
    }

    fun createFolder(targetKey: String, draggedKey: String) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        val defaultName = getApplication<Application>().getString(R.string.folder_default_name)
        updateHomeLayout { it.withFolderCreated(targetKey, draggedKey, context, defaultName) }
    }

    fun addAppToFolder(folderId: String, appKey: String) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        updateHomeLayout { it.withAppAddedToFolder(folderId, appKey, context) }
    }

    fun renameFolder(folderId: String, name: String) {
        val defaultName = getApplication<Application>().getString(R.string.folder_default_name)
        update { it.withFolderRenamed(folderId, name, defaultName) }
    }

    fun removeFolder(folderId: String) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        if (openFolderId == folderId) closeFolder()
        updateUndoable(
            requiresUnlockedLayout = true,
            kind = { previous, _ ->
                val folder = previous.grid.folders[folderId]
                UndoMessageKind.AppRemoved(folder?.name, previous.grid.folderRemovalPlacement(folderId))
            },
        ) { it.withFolderRemoved(folderId, context) }
    }

    fun reorderFolderApp(folderId: String, appKey: String, toIndex: Int) {
        if (refusedByLock()) return
        updateHomeLayout { it.withFolderAppReordered(folderId, appKey, toIndex) }
    }

    fun moveFolderApp(folderId: String, appKey: String, offset: Int) {
        if (refusedByLock()) return
        updateHomeLayout { it.withFolderAppMoved(folderId, appKey, offset) }
    }

    fun moveAppOutOfFolder(folderId: String, appKey: String) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        updateHomeLayout { it.withAppMovedOutOfFolder(folderId, appKey, context) }
    }

    /** Non-drag move of a classic-home icon by one cell in logical direction ([dx], [dy]) on its page. */
    fun stepGridIcon(key: String, dx: Int, dy: Int) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        updateHomeLayout { it.withGridIconStepped(key, dx, dy, context) }
    }

    /** Non-drag move of a classic-home icon to the next ([delta] = 1) or previous (-1) page. */
    fun moveGridIconPage(key: String, delta: Int) {
        if (refusedByLock()) return
        val context = gridContext ?: return
        updateHomeLayout { it.withGridIconPaged(key, delta, context) }
    }

    fun resetActiveLayout() {
        if (refusedByLock()) return
        openFolderId = null
        updateUndoable(kind = { previous, _ -> UndoMessageKind.LayoutReset(previous.layoutMode) }, requiresUnlockedLayout = true) {
            it.withActiveLayoutReset()
        }
    }

    fun hide(entry: AppEntry) {
        updateUndoable(kind = { _, _ -> UndoMessageKind.AppHidden(entry.label) }) {
            it.withHidden(entry.key, true)
        }
    }


    fun unhide(key: String) = update { it.withHidden(key, false) }

    var storeIconVisible by mutableStateOf(PresetStoreActivity.isVisible(app))
        private set

    /** The drawer routes locally. The exported icon is also usable from other launchers. */
    fun openStoreFromIcon() {
        if (!storeIconVisible) return
        onHomeReselected()
        openSettings(SettingsPage.PRESET_STORE)
    }

    fun changeStoreIconVisibility(visible: Boolean) {
        try {
            PresetStoreActivity.setVisible(app, visible)
            storeIconVisible = PresetStoreActivity.isVisible(app)
            appRepository.refresh()
        } catch (_: SecurityException) {
            _events.tryEmit(UiEvent.Message(R.string.store_icon_error))
        }
    }

    fun useDeviceWallpaper() = update { it.copy(homeBackdrop = null) }

    fun applyHomePreset(preset: HomePreset, includeWallpaper: Boolean) {
        val current = state.value?.settings ?: return
        if (current.layoutMode != preset.layout && refusedByLock()) return
        if (!current.onboardingCompleted) {
            update { preset.applyTo(it, includeWallpaper) }
            settingsBack()
            return
        }
        val title = app.getString(preset.title)
        updateUndoable(
            kind = { _, _ -> UndoMessageKind.PresetApplied(title) },
            unchangedFallback = UiEvent.FormattedMessage(R.string.message_preset_applied, title),
        ) { preset.applyTo(it, includeWallpaper) }
        onHomeReselected()
    }

    // region Style presets

    fun applyPreset(preset: StylePreset, displayName: String = preset.name) {
        updateUndoable(
            kind = { _, _ -> UndoMessageKind.PresetApplied(displayName) },
            unchangedFallback = UiEvent.FormattedMessage(R.string.message_preset_applied, displayName),
        ) { current ->
            preset.applyTo(current)
        }
    }

    fun saveCurrentAsPreset(name: String) {
        val trimmed = name.trim().take(StylePreset.MAX_NAME_LENGTH)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            val preset = StylePreset.fromSettings(UUID.randomUUID().toString(), trimmed, current)
            settingsRepository.savePreset(preset)
            _events.tryEmit(UiEvent.FormattedMessage(R.string.message_preset_saved, preset.name))
        }
    }

    fun renamePreset(id: String, name: String) {
        val trimmed = name.trim().take(StylePreset.MAX_NAME_LENGTH)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            settingsRepository.renamePreset(id, trimmed)
            _events.tryEmit(UiEvent.FormattedMessage(R.string.message_preset_renamed, trimmed))
        }
    }

    fun deletePreset(preset: StylePreset) {
        if (preset.builtIn) return
        viewModelScope.launch {
            settingsRepository.deletePreset(preset.id)
            _events.tryEmit(UiEvent.FormattedMessage(R.string.message_preset_deleted, preset.name))
        }
    }

    fun sharePreset(preset: StylePreset, displayName: String = preset.name) {
        viewModelScope.launch {
            val chooserTitle = app.getString(R.string.preset_share_chooser_title)
            val shared = withContext(Dispatchers.IO) {
                BackupFiles.sharePreset(app, preset.copy(name = displayName), chooserTitle)
            }
            if (!shared) {
                _events.tryEmit(UiEvent.Message(R.string.message_preset_share_failed))
            }
        }
    }

    fun importPreset(uri: Uri) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) { BackupFiles.readText(app, uri) }
            if (raw == null) {
                _events.tryEmit(UiEvent.Message(R.string.message_preset_invalid))
                return@launch
            }
            when (val decoded = BackupCodec.decodePreset(raw, UUID.randomUUID().toString())) {
                is PresetImportResult.Success -> {
                    settingsRepository.savePreset(decoded.preset)
                    _events.tryEmit(UiEvent.FormattedMessage(R.string.message_preset_imported, decoded.preset.name))
                }
                is PresetImportResult.VersionMismatch -> {
                    _events.tryEmit(UiEvent.FormattedMessage(R.string.message_preset_version_mismatch, decoded.foundVersion))
                }
                is PresetImportResult.InvalidFormat -> {
                    _events.tryEmit(UiEvent.Message(R.string.message_preset_invalid))
                }
            }
        }
    }

    // endregion

    // region Backup & restore

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val (currentSettings, galleryIcons) = galleryMutex.withLock {
                    val settings = settingsRepository.settings.first()
                    val icons = try {
                        buildMap<String, ByteArray> {
                            for (id in settings.appOverrides.galleryIconIds()) {
                                galleryStore.read(id)?.let { put(id, it) }
                            }
                        }
                    } catch (_: IOException) {
                        return@withContext false
                    }
                    settings to icons
                }
                val counts = settingsRepository.launchCounts.first()
                val savedPresets = settingsRepository.presets.first()
                val runtime = WidgetRuntime.get(app)
                val widgets = runtime.store.read().placements.map { placement ->
                    val label = if (InternalWidget.isInternalId(placement.appWidgetId)) null
                    else runtime.platform.boundProvider(placement.appWidgetId)?.label
                    WidgetBackupMetadata.fromPlacement(placement, label)
                }
                val payload = LauncherBackupPayload(
                    settings = currentSettings,
                    widgets = widgets,
                    launchCounts = counts,
                    presets = savedPresets,
                    appVersion = BuildConfig.VERSION_NAME,
                    exportedAt = System.currentTimeMillis(),
                    galleryIcons = galleryIcons,
                )
                val json = BackupCodec.encodeBackup(payload)
                BackupFiles.writeText(app, uri, json)
            }
            _events.tryEmit(
                UiEvent.Message(if (ok) R.string.message_backup_exported else R.string.message_backup_export_failed),
            )
        }
    }

    fun prepareRestoreBackup(uri: Uri) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) { BackupFiles.readText(app, uri, includesGalleryIcons = true) }
            if (raw == null) {
                _events.tryEmit(UiEvent.Message(R.string.message_backup_invalid))
                return@launch
            }
            val snapshot = state.value
            val installedKeys = snapshot?.let { appRepository.installedKeys(it.settings, it.allApps) }
            val result = withContext(Dispatchers.Default) {
                BackupCodec.decodeBackup(raw, installedKeys, workProfiles.value.filter { it.paused }.mapTo(HashSet()) { it.serial })
            }
            when (result) {
                is BackupImportResult.Success -> {
                    pendingRestore = result
                }
                is BackupImportResult.VersionMismatch -> {
                    _events.tryEmit(UiEvent.FormattedMessage(R.string.message_backup_version_mismatch, result.foundVersion))
                }
                is BackupImportResult.InvalidFormat -> {
                    _events.tryEmit(UiEvent.Message(R.string.message_backup_invalid))
                }
            }
        }
    }

    /**
     * The one-tap setup of a third-party widget a restore could not bring back: the normal bind-consent and
     * configure flow ([WidgetCoordinator.addRestored]) at the widget's saved cells, or the first free spot.
     * Placed from here like a pin request is, so it needs the home geometry the home last drew ([HomePinTargets]).
     * [activity] hosts the system screens. The row settles by itself once the widget appears on the home.
     */
    internal fun setUpRestoredWidget(entryId: Int, activity: android.app.Activity) {
        if (refusedByLock()) return
        val settings = state.value?.settings ?: return
        val runtime = WidgetRuntime.get(app)
        val metrics = activity.resources.configuration
        runtime.attach(activity)
        runtime.scope.launch {
            val snapshot = runtime.store.read()
            val widget = snapshot.restoredSetup.actionForSetup(entryId)?.widget ?: return@launch
            if (widget.isVertical) {
                runtime.coordinator.addRestored(
                    widget.provider, widget.rect, HomePinTargets.verticalWidgetGrid(metrics.screenWidthDp.toFloat()),
                    maxPages = WidgetGrid.MAX_PAGES,
                    restoreEntryId = entryId,
                )
            } else {
                val grid = HomePinTargets.classicWidgetGrid(settings, metrics.screenWidthDp.toFloat(), metrics.screenHeightDp.toFloat())
                val widgets = snapshot.placements
                val activePlaceholders = RestoredWidgetPlaceholders.classicPlaceholders(
                    setup = snapshot.restoredSetup,
                    currentPlacements = widgets,
                    columns = grid.columns,
                    rows = grid.rows,
                    pinnedKeys = settings.grid.pinned,
                    storedIconCells = settings.grid.cells,
                )
                val realBlocked = widgets.map { it.rect }
                    .filter { !VerticalWidgets.isVertical(it) && WidgetGrid.inBounds(it, grid.columns, grid.rows) }
                val iconRects = ClassicPlacement.resolve(
                    grid.columns, settings.grid.pinned, settings.grid.cells,
                    realBlocked + activePlaceholders.map { it.rect }, grid.rows,
                ).values.map { CellRect(it.x, it.y, 1, 1, it.page) }
                val otherPlaceholderRects = activePlaceholders
                    .filterNot { it.id == entryId }
                    .map { it.rect }
                runtime.coordinator.addRestored(
                    widget.provider, widget.rect, grid,
                    occupiedExtra = iconRects + otherPlaceholderRects,
                    maxPages = WidgetGrid.MAX_PAGES,
                    restoreEntryId = entryId,
                )
            }
        }
    }

    internal fun dismissRestoredWidgetById(entryId: Int) {
        if (refusedByLock()) return
        val runtime = WidgetRuntime.get(app)
        runtime.scope.launch { runtime.coordinator.dismissRestoredWidgetById(entryId) }
    }

    fun dismissPendingRestore() {
        pendingRestore = null
    }

    fun confirmRestore() {
        val pending = pendingRestore ?: return
        pendingRestore = null
        openFolderId = null
        viewModelScope.launch {
            galleryMutex.withLock {
                try {
                    applyBackup(pending)
                } catch (_: IOException) {
                    _events.tryEmit(UiEvent.Message(R.string.message_backup_restore_failed))
                } finally {
                    // A partial write or a cancelled restore may leave files with no persisted owner.
                    withContext(NonCancellable) { pruneGalleryIcons() }
                }
            }
        }
    }

    private suspend fun applyBackup(pending: BackupImportResult.Success) {
        val prevSettings = resolveInstalled(settingsRepository.settings.first()).normalized()
        val prevCounts = settingsRepository.launchCounts.first()
        val prevPresets = settingsRepository.presets.first()
        val restoredSettings = pending.settings.copy(onboardingCompleted = true).normalized()
        val mergedPresets = if (pending.presets.isEmpty()) {
            prevPresets
        } else {
            val incomingIds = pending.presets.mapTo(HashSet()) { it.id }
            prevPresets.filterNot { it.id in incomingIds } + pending.presets
        }
        withContext(Dispatchers.IO) {
            for ((id, bytes) in pending.galleryIcons) galleryStore.write(id, bytes)
        }
        settingsRepository.restoreSnapshot(
            settings = restoredSettings,
            launchCounts = pending.launchCounts,
            presets = mergedPresets,
        )

        val runtime = WidgetRuntime.get(app)
        val builtIns = pending.widgets.mapNotNull { widget ->
            InternalWidget.fromProvider(widget.provider)?.let { it to widget.rect }
        }.toMap()
        val grid = restoredSettings.grid
        val widgetRestore = try {
            runtime.coordinator.applyBackupRestore(builtIns, pending.widgets, grid.columns, grid.rows)
        } catch (_: IOException) {
            val fallbackPreviousSetup = runtime.coordinator.state.value.restoredSetup
            BackupWidgetRestore(
                missedPositions = builtIns.keys,
                restoredSetup = fallbackPreviousSetup,
                previousRestoredSetup = fallbackPreviousSetup,
            )
        }
        val report = BackupWidgetReport(widgetRestore.restoredSetup.copy(builtInMissed = widgetRestore.missedPositions.size))
        val token = undoTracker.record(
            previous = prevSettings,
            previousLaunchCounts = prevCounts,
            previousPresets = prevPresets,
            previousInternalWidgetRects = widgetRestore.previousRects,
            previousRestoredWidgetSetup = widgetRestore.previousRestoredSetup,
        )
        iconRepository.clear()
        _events.tryEmit(UiEvent.Undoable(token = token, kind = UndoMessageKind.BackupRestored(report.size)))
    }

    // endregion

    /**
     * [chosen] is the user's "Pick apps" selection in order; null when they never opened the picker, which
     * keeps the common-apps suggestion (resolved now, so apps that loaded late are included).
     */
    fun completeOnboarding(chosen: List<String>?, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val snapshot = withTimeoutOrNull(3_000) { state.first { it?.appsLoaded == true } } ?: state.value ?: return@launch
            val apps = OnboardingSelection.available(snapshot.settings, snapshot.apps)
            val suggested = if (chosen == null && !OnboardingSelection.configured(snapshot.settings)) {
                withContext(Dispatchers.IO) { StarterApps.resolve(getApplication(), apps) }
            } else emptyList()
            var seedWidget = false
            var completed = false
            settingsRepository.update { current ->
                if (current.onboardingCompleted) return@update current
                completed = true
                seedWidget = current.layoutMode == LayoutMode.GRID && !current.grid.configured && !current.lockHomeLayout
                val picked = chosen?.let { OnboardingSelection.resolve(it, emptyList(), apps) }
                OnboardingSelection.finish(current, picked, suggested)
            }
            if (!completed) return@launch
            if (seedWidget) seedStockWidgets()
            onComplete()
        }
    }

    /** Puts the built-in At a Glance date on the first row of page 1 of a fresh Classic grid. */
    private suspend fun seedStockWidgets() {
        val grid = (settingsRepository.settings.first()).grid
        WidgetRuntime.get(getApplication()).coordinator
            .seedInternal(StockHome.glance, StockHome.glanceRect(grid.columns), grid.columns, grid.rows)
    }

    fun reopenOnboarding() {
        settingsPage = null
        settingsReturnPage = null
        update { it.copy(onboardingCompleted = false) }
    }

    // App actions

    fun launch(entry: AppEntry, source: AppLaunchSource? = null) =
        if (entry.isShortcut) launchPinnedShortcut(entry, source) else requestFocusLaunch(entry, source)

    private val reduceLaunchMotion: Boolean
        get() = state.value?.settings?.reduceMotion == true || systemAnimationsDisabled(app)

    private var awaitingAppReturn = false

    fun consumeAppReturn(): Boolean {
        val returning = awaitingAppReturn
        awaitingAppReturn = false
        return returning
    }

    /**
     * A pinned shortcut launches through `LauncherApps.startShortcut`, gated by Focus like its app. A disabled one
     * explains itself instead, with the app's own message when it gave one, as Launcher3's `ItemClickHandler` does.
     */
    private fun launchPinnedShortcut(entry: AppEntry, source: AppLaunchSource?) {
        val decoded = PinnedShortcutKey.decode(entry.key) ?: return
        val live = pinnedShortcuts.live.value[entry.key]
        if (entry.profilePaused) {
            _events.tryEmit(UiEvent.Message(R.string.pinned_shortcut_profile_paused))
            return
        }
        if (live == null || !live.enabled) {
            val message = live?.disabledMessage
            _events.tryEmit(
                if (message != null) UiEvent.FormattedMessage(R.string.pinned_shortcut_disabled_message, message)
                else UiEvent.Message(R.string.pinned_shortcut_unavailable),
            )
            return
        }
        val owner = state.value?.allApps?.firstOrNull {
            it.packageName == decoded.packageName && it.profileSerial == decoded.serial
        }
        if (owner != null) {
            requestFocusLaunch(owner, source, pinnedShortcutKey = entry.key)
        } else if (pinnedShortcuts.start(entry.key, source?.bounds, launchOptions(app, source, reduceLaunchMotion))) {
            awaitingAppReturn = true
            closeDrawer()
        } else {
            _events.tryEmit(UiEvent.Message(R.string.pinned_shortcut_unavailable))
        }
    }

    /**
     * A shortcut dragged out of an app's popup and dropped on the home: it is pinned like a confirmed pin request
     * (the home's pin sync calls `LauncherApps.pinShortcuts`), keeping its label for when Android stops reporting it.
     */
    private fun LauncherSettings.withDroppedShortcut(key: String, label: String?): LauncherSettings =
        if (label == null || key in pinnedShortcuts) this
        else copy(pinnedShortcuts = pinnedShortcuts + (key to PinnedShortcut(label).normalized()))

    private fun launchNow(target: FocusLaunch) {
        if (target.entry.isPresetStore && target.pinnedShortcutKey == null && target.shortcut == null) {
            openStoreFromIcon()
            return
        }
        val reduceMotion = reduceLaunchMotion
        val success = when {
            target.pinnedShortcutKey != null -> pinnedShortcuts.start(
                target.pinnedShortcutKey, target.source?.bounds, launchOptions(app, target.source, reduceMotion),
            )
            target.shortcut != null -> shortcutRepository.startShortcut(target.shortcut, target.source, reduceMotion)
            else -> appRepository.launch(target.entry.key, target.source, reduceMotion)
        }
        if (success) {
            awaitingAppReturn = true
            closeDrawer()
            val launchedAt = System.currentTimeMillis()
            val today = ensureLaunchCounterDay(launchedAt)
            todayAppOpens = todayAppOpens + (target.entry.key to ((todayAppOpens[target.entry.key] ?: 0) + 1))
            lastAppLaunchMillis[target.entry.key] = launchedAt
            viewModelScope.launch {
                settingsRepository.recordLaunch(target.entry.key)
                settingsRepository.recordDailyAppOpen(target.entry.key, launchedAt, today)
            }
        } else _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_app))
    }

    private fun requestFocusLaunch(
        entry: AppEntry,
        source: AppLaunchSource?,
        shortcut: AppShortcutItem? = null,
        pinnedShortcutKey: String? = null,
    ) {
        dismissFocusLaunch()
        val now = System.currentTimeMillis()
        focusClock.value = now
        val focus = state.value?.settings?.focus ?: return
        if (focus.hides(entry.key, now)) return
        val options = focus.apps[entry.key] ?: AppFocusOptions()
        val opensToday = opensTodayFor(entry.key, now)
        val pauseSeconds = FocusPolicy.effectivePauseSeconds(focus, options, lastAppLaunchMillis[entry.key], now)
        val target = FocusLaunch(
            entry = entry,
            shortcut = shortcut,
            pauseSeconds = pauseSeconds,
            opensToday = opensToday,
            strictPause = focus.strictPause,
            mindfulPrompt = focus.mindfulPrompt,
            source = source,
            pinnedShortcutKey = pinnedShortcutKey,
        )
        // Check local daily open-count limit first (zero IPC, works even without Usage Access).
        if (FocusPolicy.launchLimitReached(options, opensToday, now)) {
            pendingFocusLaunch = target.copy(
                limitReached = true,
                launchLimitReached = true,
                usageDayStart = FocusPolicy.dayStart(now),
            )
            return
        }
        // The default path remains immediate and never queries usage access or statistics.
        if (options.dailyLimitMinutes == 0) {
            continueMindfulLaunch(target)
            return
        }
        focusLaunchJob = viewModelScope.launch {
            val usage = if (entry.profileSerial == null) withContext(Dispatchers.IO) { usageAccess.today() } else null
            hasUsageAccess = usageAccess.isGranted()
            if (usage == null) _events.tryEmit(UiEvent.Message(R.string.focus_limits_unavailable))
            val checkedAt = System.currentTimeMillis()
            val used = usage?.let { FocusPolicy.usedToday(it, entry.packageName, checkedAt) } ?: 0L
            if (usage != null && FocusPolicy.limitReached(options, used, checkedAt)) {
                pendingFocusLaunch = target.copy(limitReached = true, usedMillis = used, usageDayStart = usage.dayStart)
            } else continueMindfulLaunch(target)
        }
    }

    private fun continueMindfulLaunch(target: FocusLaunch) {
        if (target.pauseSeconds > 0) pendingFocusLaunch = target.copy(
            limitReached = false,
            launchLimitReached = false,
            pauseEndsAt = android.os.SystemClock.elapsedRealtime() + target.pauseSeconds * 1000L,
        ) else launchNow(target)
    }

    /** Called when the user deliberately chooses "Not now" during a mindful pause or limit gate. */
    fun honorMindfulPause() {
        val current = pendingFocusLaunch
        if (current != null) {
            val now = System.currentTimeMillis()
            val today = ensureLaunchCounterDay(now)
            mindfulSkipsToday += 1
            viewModelScope.launch { settingsRepository.recordMindfulSkip(today, now) }
        }
        dismissFocusLaunch()
    }

    fun dismissFocusLaunch() {
        focusLaunchJob?.cancel()
        focusLaunchJob = null
        pendingFocusLaunch = null
    }

    fun completeMindfulLaunch() {
        val target = pendingFocusLaunch?.takeUnless { it.limitReached } ?: return
        pendingFocusLaunch = null
        if (state.value?.settings?.focus?.hides(target.entry.key, System.currentTimeMillis()) != true) launchNow(target)
    }

    fun extendFocusLimit() {
        val target = pendingFocusLaunch?.takeIf { it.limitReached } ?: return
        pendingFocusLaunch = null
        focusLaunchJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            // A sheet left open overnight must not carry yesterday’s usage into a new allowance.
            if (target.usageDayStart != FocusPolicy.dayStart(now)) {
                continueMindfulLaunch(target)
                return@launch
            }
            var updatedOptions = AppFocusOptions()
            settingsRepository.update { current ->
                val options = current.focus.apps[target.entry.key] ?: AppFocusOptions()
                val updated = if (target.launchLimitReached) {
                    FocusPolicy.extendLaunchLimit(options, target.opensToday, now)
                } else {
                    FocusPolicy.extend(options, target.usedMillis, now)
                }
                updatedOptions = updated
                current.copy(focus = current.focus.copy(apps = current.focus.apps + (target.entry.key to updated)))
            }
            if (target.launchLimitReached && updatedOptions.dailyLimitMinutes > 0 && target.entry.profileSerial == null) {
                val usage = withContext(Dispatchers.IO) { usageAccess.today() }
                hasUsageAccess = usageAccess.isGranted()
                val checkedAt = System.currentTimeMillis()
                val used = usage?.let { FocusPolicy.usedToday(it, target.entry.packageName, checkedAt) } ?: 0L
                if (usage != null && FocusPolicy.limitReached(updatedOptions, used, checkedAt)) {
                    pendingFocusLaunch = target.copy(
                        limitReached = true,
                        launchLimitReached = false,
                        usedMillis = used,
                        usageDayStart = usage.dayStart,
                    )
                    return@launch
                }
            }
            continueMindfulLaunch(target)
        }
    }

    fun openAppInfo(entry: AppEntry) {
        // A pinned shortcut's App info is its app's.
        val key = PinnedShortcutKey.decode(entry.key)?.let { appRepository.appKeyFor(it.packageName, it.serial) } ?: entry.key
        if (!appRepository.openAppInfo(key)) _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_app))
    }

    fun uninstall(entry: AppEntry) {
        if (!appRepository.uninstall(entry.key)) {
            _events.tryEmit(UiEvent.Message(R.string.error_cannot_uninstall))
        }
    }

    internal suspend fun searchProviders(query: String, apps: List<AppEntry>): ImmutableList<SearchResult> {
        val snapshot = state.value ?: return emptyList<SearchResult>().toImmutableList()
        return searchRepository.searchProviders(query, apps, snapshot.settings)
    }

    /** The pre-normalized index the drawer matches apps against on each keystroke; built off the main thread. */
    suspend fun searchIndex(apps: List<AppEntry>): AppSearch.Index = withContext(Dispatchers.Default) {
        searchRepository.appIndex(apps)
    }

    fun setContactsSearchEnabled(enabled: Boolean) {
        hasContactsPermission = searchRepository.hasContactsPermission()
        val allowed = enabled && hasContactsPermission
        update { it.copy(search = it.search.copy(contacts = allowed)) }
        if (enabled && !allowed) _events.tryEmit(UiEvent.Message(R.string.search_contacts_permission_denied))
    }

    fun setAtAGlanceCalendarEnabled(enabled: Boolean) {
        val allowed = enabled && refreshCalendarPermission()
        update { it.copy(atAGlance = it.atAGlance.copy(showCalendarEvents = allowed)) }
        if (enabled && !allowed) _events.tryEmit(UiEvent.Message(R.string.at_a_glance_calendar_permission_denied))
    }

    /** The Vertical clock's event line shares At a Glance's READ_CALENDAR flow and its denial message. */
    fun setVerticalClockEventEnabled(enabled: Boolean) {
        val allowed = enabled && refreshCalendarPermission()
        update { it.copy(vertical = it.vertical.copy(clock = it.vertical.clock.copy(showEvent = allowed))) }
        if (enabled && !allowed) _events.tryEmit(UiEvent.Message(R.string.at_a_glance_calendar_permission_denied))
    }

    internal fun refreshCalendarPermission(): Boolean {
        hasCalendarPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return hasCalendarPermission
    }

    fun setProfilesPaused(kind: ProfileKind, paused: Boolean) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.Default) { appRepository.setProfilesPaused(kind, paused) }
            if (!success) _events.tryEmit(UiEvent.Message(R.string.work_profile_pause_denied))
        }
    }

    fun activateSearchResult(result: SearchResult, messageContact: Boolean = false, source: AppLaunchSource? = null) {
        when (result) {
            is SearchResult.App -> { launch(result.entry, source); closeDrawer() }
            is SearchResult.Shortcut -> launchShortcut(result.item, source)
            is SearchResult.Web -> webSearch(result.query, source)
            is SearchResult.Calculation -> {
                app.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                    ClipData.newPlainText(result.expression, result.answer),
                )
                _events.tryEmit(UiEvent.Message(R.string.search_calculation_copied))
            }
            is SearchResult.SettingsPage -> startSearchIntent(Intent(result.action), source)
            is SearchResult.Contact -> {
                if (state.value?.settings?.search?.contacts != true || !searchRepository.hasContactsPermission()) return
                val intent = if (messageContact) Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", result.number, null))
                    else Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", result.number, null))
                startSearchIntent(intent, source)
            }
        }
    }

    private fun startSearchIntent(intent: Intent, source: AppLaunchSource?) {
        if (SystemActions.start(app, intent, source, reduceLaunchMotion)) {
            awaitingAppReturn = true
            closeDrawer()
        } else _events.tryEmit(UiEvent.Message(R.string.search_action_unavailable))
    }

    fun openCalendar(source: AppLaunchSource?) {
        if (SystemActions.openCalendar(app, source, reduceLaunchMotion)) awaitingAppReturn = true
    }

    fun openCalendarEvent(eventId: Long?, beginMillis: Long, endMillis: Long, source: AppLaunchSource?) {
        if (SystemActions.openCalendarEvent(app, eventId, beginMillis, endMillis, source, reduceLaunchMotion)) awaitingAppReturn = true
    }

    fun openClock(source: AppLaunchSource?): Boolean {
        val started = SystemActions.openClock(app, source, reduceLaunchMotion)
        if (started) awaitingAppReturn = true
        return started
    }

    /** Opens the player behind the now-playing card. */
    /**
     * Opens a previewed notification where the shade would (its content intent), and dismisses it when the app
     * asked for that. An app Focus pauses, limits or hides opens through the normal launch instead, so a
     * notification is never a way around Focus.
     */
    fun openNotification(entry: AppEntry, preview: NotificationPreview, source: AppLaunchSource?) {
        val now = System.currentTimeMillis()
        val focus = state.value?.settings?.focus
        val options = focus?.apps?.get(entry.key)
        val pause = if (focus != null && options != null) {
            FocusPolicy.effectivePauseSeconds(focus, options, lastAppLaunchMillis[entry.key], now)
        } else 0
        val gated = focus != null && (focus.hides(entry.key, now) || pause > 0 ||
            (options != null && (options.dailyLimitMinutes > 0 || options.dailyLaunchLimit > 0)))
        val intent = preview.contentIntent
        if (gated || intent == null || !SystemActions.sendNotificationIntent(app, intent, source, reduceLaunchMotion)) {
            launch(entry, source)
            return
        }
        awaitingAppReturn = true
        if (preview.autoCancel) NotificationPreviewStore.dismiss(preview.key)
    }

    /** Fires a notification button that needs no typed reply (Mark as read, Archive). */
    fun runNotificationAction(action: NotificationPreviewAction) {
        if (!SystemActions.sendNotificationIntent(app, action.intent, source = null, reduceMotion = true)) {
            _events.tryEmit(UiEvent.Message(R.string.notification_action_failed))
        }
    }

    fun dismissNotification(preview: NotificationPreview) {
        if (preview.isClearable) NotificationPreviewStore.dismiss(preview.key)
    }

    fun openMedia(media: org.openminimal.launcher.system.ActiveMedia, source: AppLaunchSource?): Boolean {
        val started = SystemActions.openMedia(app, media.sessionActivity, media.info.packageName, source, reduceLaunchMotion)
        if (started) awaitingAppReturn = true
        return started
    }

    /** Hands a query to the user's browser. Refused while Offline Mode is on or the handoff is disabled. */
    fun webSearch(query: String, source: AppLaunchSource? = null) {
        val settings = state.value?.settings
        val allowed = settings?.webSearchAllowed == true
        val target = WebSearch.target(settings?.search ?: SearchSettings(), query)
        if (allowed && SystemActions.webSearch(app, query, target, source, reduceLaunchMotion)) {
            awaitingAppReturn = true
        } else {
            _events.tryEmit(UiEvent.Message(R.string.error_no_browser))
        }
    }

    fun chooseWallpaper() {
        previousWallpaperId = state.value?.settings?.homeBackdrop?.let { systemWallpaperId() }
        if (!SystemActions.chooseWallpaper(getApplication())) {
            previousWallpaperId = null
            _events.tryEmit(UiEvent.Message(R.string.error_no_wallpaper_picker))
        }
    }

    fun expandNotifications() {
        if (!SystemActions.expandNotifications(getApplication())) {
            _events.tryEmit(UiEvent.Message(R.string.error_cannot_open_notifications))
        }
    }
}

private const val HINT_LOCK_EXPLAINED = "lock_access_explained"

/** How long a shortcut taken off the home stays pinned, so Undo can still bring it back. */
private const val UNPIN_DELAY_MILLIS = 15_000L
/** Second look at widget providers after a package change; see [LauncherViewModel.widgetProviderRevision]. */
private const val PROVIDER_RECHECK_MILLIS = 1_500L

/** Starter apps that go to the dock on first setup; the rest go to the home grid. */

/** How long a freshly installed app may take to reach the list the UI works from. */
private const val NEW_APP_WAIT_MILLIS = 10_000L

/** A launch intent retained while an optional gate is visible. */
data class FocusLaunch(
    val entry: AppEntry,
    val shortcut: AppShortcutItem? = null,
    val pauseSeconds: Int = 0,
    val limitReached: Boolean = false,
    val launchLimitReached: Boolean = false,
    val opensToday: Int = 0,
    val strictPause: Boolean = false,
    val mindfulPrompt: Boolean = false,
    val usedMillis: Long = 0,
    val usageDayStart: Long = 0,
    val pauseEndsAt: Long = 0,
    val source: AppLaunchSource? = null,
    val pinnedShortcutKey: String? = null,
)
