package org.openminimal.launcher.ui.components

import androidx.compose.runtime.remember
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.effectiveDockMaxIcons
import org.openminimal.launcher.data.folderContaining
import org.openminimal.launcher.data.placements
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.home.FolderAnchor

/**
 * Builds the long-press actions for [app]. The popup shows exactly Pixel Launcher's set, in its order: App
 * info, Widgets (apps that offer widgets), Uninstall (removable apps) and Customize, plus Add / Remove
 * favorites in the vertical layout. Anything that can be done by dragging (placing,
 * removing, folders, reordering) or belongs on a settings screen (hiding, Focus) is a TalkBack custom action
 * only ([MenuAction.accessibilityOnly]). [homeSlot] is set when the item sits on the home screen.
 */
@Composable
fun appActions(app: AppEntry, state: UiState, vm: LauncherViewModel, homeSlot: Placement? = null): ImmutableList<MenuAction> =
    buildAppActions(LocalResources.current, app, state, vm, homeSlot)

/**
 * True for a long-press action that only rearranges the home: the moves, and the adding and removing a drag
 * would do. They are all TalkBack-only, so every visible row (App info, Uninstall, Customize, Add to
 * favorites) stays, and so does hiding, which belongs to the Hidden apps screen.
 */
internal fun MenuAction.rearrangesHome(): Boolean = accessibilityOnly && group != MenuActionGroup.DESTRUCTIVE

/**
 * [buildAppActions] for a cell, remembered and built lazily: keyed on everything it reads, so a cell that
 * recomposes for unrelated reasons keeps the same instance and skips, and a cell that is only scrolled past
 * never builds its actions at all. Every app's popup has App info, so its visibility is known up front.
 */
@Composable
fun rememberAppActions(
    app: AppEntry,
    state: UiState,
    vm: LauncherViewModel,
    homeSlot: Placement? = null,
    /** Appended actions; keep stable or key the call (they are read when the actions are first built). */
    extra: (Resources) -> List<MenuAction> = NoExtraActions,
): MenuActions {
    val resources = LocalResources.current
    val locked = state.settings.lockHomeLayout
    return remember(app, state.settings, state.apps, resources, vm, homeSlot, extra) {
        MenuActions(knownHasVisual = true) {
            val actions = buildAppActions(resources, app, state, vm, homeSlot) + extra(resources)
            if (locked) actions.filterNot(MenuAction::rearrangesHome) else actions
        }
    }
}

private val NoExtraActions: (Resources) -> List<MenuAction> = { emptyList() }

/**
 * Non-composable core of [appActions]: it reads nothing from composition, so a long grid can `remember` the
 * result per app and skip rebuilding the same eight actions whenever unrelated state changes.
 */
fun buildAppActions(resources: Resources, app: AppEntry, state: UiState, vm: LauncherViewModel, homeSlot: Placement? = null): ImmutableList<MenuAction> {
    val settings = state.settings
    val placed = settings.placements(app.key)
    val actions = mutableListOf<MenuAction>()

    actions += standardAppActions(resources, app, vm)

    when (settings.layoutMode) {
        LayoutMode.GRID -> {
            if (Placement.GRID_HOME in placed) {
                actions += MenuAction(
                    label = resources.getString(R.string.action_remove_from_home),
                    icon = LauncherIcons.RemoveCircle,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                    accessibilityOnly = true,
                ) { vm.unplace(app.key, Placement.GRID_HOME) }
            } else {
                actions += MenuAction(
                    label = resources.getString(R.string.action_add_to_home),
                    icon = Icons.Outlined.Home,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                    accessibilityOnly = true,
                ) { vm.place(app.key, Placement.GRID_HOME) }
            }
            if (Placement.GRID_DOCK in placed) {
                actions += MenuAction(
                    label = resources.getString(R.string.action_remove_from_dock),
                    icon = LauncherIcons.RemoveCircle,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                    accessibilityOnly = true,
                ) { vm.unplace(app.key, Placement.GRID_DOCK) }
            }
            actions += addToDockActions(resources, app.key, app, state, vm)
            val hasFolderTarget = settings.grid.folders.values.any { app.key !in it.apps } ||
                (settings.grid.pinned + settings.grid.dock).any {
                    !HomeFolder.isFolderKey(it) && it != app.key && state.app(it) != null
                }
            if (hasFolderTarget) {
                actions += MenuAction(
                    label = resources.getString(R.string.folder_add_to_action),
                    icon = LauncherIcons.Folder,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                    accessibilityOnly = true,
                ) { vm.requestAddToFolder(app) }
            }
        }
        LayoutMode.VERTICAL -> if (!settings.lockHomeLayout) {
            if (Placement.VERTICAL_FAVORITES in placed) {
                actions += MenuAction(
                    label = resources.getString(R.string.action_remove_from_favorites),
                    icon = Icons.Filled.Favorite,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                ) { vm.unplace(app.key, Placement.VERTICAL_FAVORITES) }
            } else {
                actions += MenuAction(
                    label = resources.getString(R.string.action_add_to_favorites),
                    icon = Icons.Outlined.FavoriteBorder,
                    group = MenuActionGroup.PLACEMENT,
                    subject = app,
                ) { vm.place(app.key, Placement.VERTICAL_FAVORITES) }
            }
        }
    }
    if (homeSlot != null) {
        val list = when (homeSlot) {
            Placement.GRID_DOCK -> settings.grid.dock
            Placement.GRID_HOME -> settings.grid.pinned
            Placement.VERTICAL_FAVORITES -> {
                settings.vertical.folders.values.firstOrNull { app.key in it.apps }?.apps
                    ?: settings.vertical.favorites
            }
        }
        val move = AccessibilitySemantics.listMoveAvailability(list.indexOf(app.key), list.size)
        if (move.canMoveEarlier) {
            actions += MenuAction(
                label = resources.getString(R.string.action_move_earlier),
                icon = Icons.Filled.KeyboardArrowUp,
                group = MenuActionGroup.REORDER,
                subject = app,
                accessibilityOnly = true,
            ) { vm.move(app.key, homeSlot, -1) }
        }
        if (move.canMoveLater) {
            actions += MenuAction(
                label = resources.getString(R.string.action_move_later),
                icon = Icons.Filled.KeyboardArrowDown,
                group = MenuActionGroup.REORDER,
                subject = app,
                accessibilityOnly = true,
            ) { vm.move(app.key, homeSlot, 1) }
        }
    }
    // A pinned shortcut is not an app: it is removed by dragging it to Remove, never hidden.
    if (!app.isShortcut && !app.isPresetStore) {
        actions += MenuAction(
            label = resources.getString(R.string.action_hide_app),
            icon = LauncherIcons.VisibilityOff,
            group = MenuActionGroup.DESTRUCTIVE,
            subject = app,
            accessibilityOnly = true,
        ) { vm.hide(app) }
    }
    return actions.toImmutableList()
}

private fun addToDockActions(
    resources: Resources,
    key: String,
    subject: AppEntry?,
    state: UiState,
    vm: LauncherViewModel,
): List<MenuAction> {
    val settings = state.settings
    val dock = settings.grid.dock
    if (!settings.appearance.showDock || key in dock) return emptyList()
    if (dock.size < settings.effectiveDockMaxIcons()) {
        return listOf(
            MenuAction(
                label = resources.getString(R.string.action_add_to_dock),
                icon = Icons.Outlined.AddCircle,
                group = MenuActionGroup.PLACEMENT,
                subject = subject,
                accessibilityOnly = true,
            ) { vm.place(key, Placement.GRID_DOCK) },
        )
    }
    val origin = settings.grid.folderContaining(key)?.key
    return dock.mapNotNull { target ->
        if (target == origin) return@mapNotNull null
        val label = state.app(target)?.label ?: HomeFolder.idFromKey(target)?.let { settings.grid.folders[it]?.name }
            ?: return@mapNotNull null
        MenuAction(
            label = resources.getString(R.string.accessibility_replace_dock_item, label),
            icon = Icons.Outlined.AddCircle,
            group = MenuActionGroup.PLACEMENT,
            subject = subject,
            accessibilityOnly = true,
        ) { vm.replaceDockItem(key, target) }
    }
}

/** App info, Widgets, Uninstall and Customize: the visible popup rows for any app, in Pixel Launcher's order. */
private fun standardAppActions(resources: Resources, app: AppEntry, vm: LauncherViewModel): List<MenuAction> = buildList {
    add(
        MenuAction(
            label = resources.getString(R.string.action_app_info),
            icon = Icons.Outlined.Info,
            group = MenuActionGroup.MANAGE,
            subject = app,
        ) { vm.openAppInfo(app) },
    )
    if (app.packageName in vm.widgetPackages) {
        add(
            MenuAction(
                label = resources.getString(R.string.action_app_widgets),
                icon = LauncherIcons.LayoutGrid,
                group = MenuActionGroup.MANAGE,
                subject = app,
            ) { vm.openWidgetsFor(app) },
        )
    }
    if (!app.isSystem) {
        add(
            MenuAction(
                label = resources.getString(R.string.action_uninstall),
                icon = Icons.Outlined.Delete,
                group = MenuActionGroup.MANAGE,
                subject = app,
            ) { vm.uninstall(app) },
        )
    }
    add(
        MenuAction(
            label = resources.getString(R.string.inplace_menu_customize),
            icon = Icons.Outlined.Edit,
            group = MenuActionGroup.MANAGE,
            subject = app,
        ) { vm.openAppEditor(app.key) },
    )
}

/** Long-press and accessibility actions for a folder on the home grid or dock. */
@Composable
fun rememberFolderActions(
    folder: HomeFolder,
    state: UiState,
    vm: LauncherViewModel,
    homeSlot: Placement,
    /** Where the folder icon is, so a rename opens the folder out of it. Read when the action runs. */
    anchor: () -> FolderAnchor?,
    extra: (Resources) -> List<MenuAction> = NoExtraActions,
): MenuActions {
    val resources = LocalResources.current
    val locked = state.settings.lockHomeLayout
    return remember(folder.id, state.settings, state.apps, resources, vm, homeSlot, anchor, extra) {
        MenuActions(knownHasVisual = true) {
            val actions = buildFolderActions(resources, folder.id, state, vm, homeSlot, anchor) + extra(resources)
            if (locked) actions.filterNot(MenuAction::rearrangesHome) else actions
        }
    }
}

private fun buildFolderActions(
    resources: Resources,
    id: String,
    state: UiState,
    vm: LauncherViewModel,
    homeSlot: Placement,
    anchor: () -> FolderAnchor?,
): List<MenuAction> {
    val actions = mutableListOf<MenuAction>()
    actions += MenuAction(
        label = resources.getString(R.string.folder_rename_action),
        icon = LauncherIcons.EditPencil,
        group = MenuActionGroup.MANAGE,
    ) { vm.requestRenameFolder(id, anchor()) }
    actions += MenuAction(
        label = resources.getString(R.string.inplace_menu_customize),
        icon = LauncherIcons.StylePalette,
        group = MenuActionGroup.MANAGE,
    ) { vm.openFolderEditor(HomeFolder.keyFor(id), vertical = false) }
    // Removing a folder is done by dragging it onto Remove.
    actions += MenuAction(
        label = resources.getString(R.string.folder_remove_action),
        icon = LauncherIcons.RemoveCircle,
        group = MenuActionGroup.MANAGE,
        accessibilityOnly = true,
    ) { vm.removeFolder(id) }
    if (homeSlot == Placement.GRID_HOME) {
        actions += addToDockActions(resources, HomeFolder.keyFor(id), null, state, vm)
    } else {
        actions += MenuAction(
            label = resources.getString(R.string.action_add_to_home),
            icon = Icons.Outlined.Home,
            group = MenuActionGroup.PLACEMENT,
            accessibilityOnly = true,
        ) { vm.place(HomeFolder.keyFor(id), Placement.GRID_HOME) }
        val dock = state.settings.grid.dock
        val move = AccessibilitySemantics.listMoveAvailability(dock.indexOf(HomeFolder.keyFor(id)), dock.size)
        if (move.canMoveEarlier) {
            actions += MenuAction(
                label = resources.getString(R.string.action_move_earlier),
                icon = Icons.Filled.KeyboardArrowUp,
                group = MenuActionGroup.REORDER,
                accessibilityOnly = true,
            ) { vm.move(HomeFolder.keyFor(id), Placement.GRID_DOCK, -1) }
        }
        if (move.canMoveLater) {
            actions += MenuAction(
                label = resources.getString(R.string.action_move_later),
                icon = Icons.Filled.KeyboardArrowDown,
                group = MenuActionGroup.REORDER,
                accessibilityOnly = true,
            ) { vm.move(HomeFolder.keyFor(id), Placement.GRID_DOCK, 1) }
        }
    }
    return actions
}

/** Long-press and accessibility actions for an app inside an open folder. */
@Composable
fun rememberFolderChildActions(
    app: AppEntry,
    folder: HomeFolder,
    indexInFolder: Int,
    totalInFolder: Int,
    state: UiState,
    vm: LauncherViewModel,
): MenuActions {
    val resources = LocalResources.current
    val locked = state.settings.lockHomeLayout
    return remember(app, folder.id, indexInFolder, totalInFolder, state.settings, state.apps, resources, vm) {
        MenuActions(knownHasVisual = true) {
            val actions = buildFolderChildActions(resources, app, folder.id, indexInFolder, totalInFolder, state, vm)
            if (locked) actions.filterNot(MenuAction::rearrangesHome) else actions
        }
    }
}

private fun buildFolderChildActions(
    resources: Resources,
    app: AppEntry,
    folderId: String,
    indexInFolder: Int,
    totalInFolder: Int,
    state: UiState,
    vm: LauncherViewModel,
): List<MenuAction> {
    val actions = mutableListOf<MenuAction>()
    actions += buildAppActions(resources, app, state, vm).filterNot {
        it.label == resources.getString(R.string.action_add_to_home)
    }
    // Moving out of the folder and reordering are done by dragging; hiding lives on the Hidden apps screen.
    actions += MenuAction(
        label = resources.getString(R.string.folder_move_out_action),
        icon = LauncherIcons.MoveOut,
        group = MenuActionGroup.PLACEMENT,
        subject = app,
        accessibilityOnly = true,
    ) { vm.moveAppOutOfFolder(folderId, app.key) }
    if (indexInFolder > 0) {
        actions += MenuAction(
            label = resources.getString(R.string.action_move_earlier),
            icon = Icons.Filled.KeyboardArrowUp,
            group = MenuActionGroup.REORDER,
            subject = app,
            accessibilityOnly = true,
        ) { vm.moveFolderApp(folderId, app.key, -1) }
    }
    if (indexInFolder < totalInFolder - 1) {
        actions += MenuAction(
            label = resources.getString(R.string.action_move_later),
            icon = Icons.Filled.KeyboardArrowDown,
            group = MenuActionGroup.REORDER,
            subject = app,
            accessibilityOnly = true,
        ) { vm.moveFolderApp(folderId, app.key, 1) }
    }
    return actions
}
