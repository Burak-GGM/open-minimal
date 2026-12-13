package org.openminimal.launcher.ui.home

import org.openminimal.launcher.ui.components.MenuActions
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.toImmutableList
import org.openminimal.launcher.data.FolderLabel
import org.openminimal.launcher.data.HomeFolder
import org.openminimal.launcher.data.Placement
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AccessibilitySemantics
import org.openminimal.launcher.ui.components.AppDrag
import org.openminimal.launcher.ui.components.AppTarget
import org.openminimal.launcher.ui.components.ListMoveAvailability
import org.openminimal.launcher.ui.components.FolderIcon
import org.openminimal.launcher.ui.components.folderUnreadStateDescription
import org.openminimal.launcher.ui.components.rememberAppActions
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.LocalNotificationDots
import org.openminimal.launcher.ui.components.rememberFolderNotificationCount
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.MenuAction
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.theme.LocalStyleTokens

internal sealed interface VerticalFavorite {
    val key: String
    val label: String
    val appKeys: List<String>

    data class App(val entry: AppEntry) : VerticalFavorite {
        override val key get() = entry.key
        override val label get() = entry.label
        override val appKeys get() = listOf(key)
    }

    data class Group(val folder: HomeFolder, val members: List<AppEntry>) : VerticalFavorite {
        override val key get() = folder.key
        override val label get() = folder.name
        override val appKeys get() = folder.apps
    }
}

/** Sizes of the apps listed in an expanded folder, relative to the favorites' (shared with their drag ghost). */
internal const val FOLDER_APP_TEXT_FACTOR = 0.84f
internal const val FOLDER_APP_ICON_FACTOR = 0.9f

/** How an app inside an expanded folder joins the favorites drag: where it is, how it looks held, and its gesture. */
internal class FolderAppDrag(val modifier: Modifier, val drag: AppDrag?)

@Composable
internal fun VerticalFolderRow(
    group: VerticalFavorite.Group,
    state: UiState,
    vm: LauncherViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    labelSp: Float,
    iconSize: Dp,
    padding: Dp,
    showIcon: Boolean,
    modifier: Modifier,
    drag: AppDrag?,
    appDrag: @Composable (AppEntry) -> FolderAppDrag? = { null },
    swipeToMenu: Boolean = false,
    folderAppLabelSp: Float = labelSp * if (showIcon) FOLDER_APP_TEXT_FACTOR else NiagaraMetrics.TEXT_ONLY_FOLDER_APP_FACTOR,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
    /** False when the folder opens as a pop-up: [expanded] then only flips the chevron and the TalkBack state. */
    showMembers: Boolean = true,
) {
    var editing by remember { mutableStateOf(false) }
    val motion = !LocalReduceMotion.current
    val haptics = LocalLauncherHaptics.current
    val rename = stringResource(R.string.folder_rename_action)
    val resources = LocalResources.current
    val locked = state.settings.lockHomeLayout
    val favorites = state.settings.vertical.favorites
    val move = AccessibilitySemantics.listMoveAvailability(favorites.indexOf(group.key), favorites.size)
    val actions = remember(group.key, move, resources, rename, locked, vm) {
        MenuActions(knownHasVisual = true) {
            buildList {
                add(MenuAction(rename, LauncherIcons.EditPencil) { editing = true })
                add(MenuAction(resources.getString(R.string.inplace_menu_customize), LauncherIcons.StylePalette) {
                    vm.openFolderEditor(group.key, vertical = true)
                })
                if (!locked) {
                    add(MenuAction(resources.getString(R.string.folder_remove_action), LauncherIcons.RemoveCircle, accessibilityOnly = true) {
                        vm.unplace(group.key, Placement.VERTICAL_FAVORITES)
                    })
                    if (move.canMoveEarlier) {
                        add(MenuAction(resources.getString(R.string.action_move_earlier), Icons.Filled.KeyboardArrowUp, accessibilityOnly = true) {
                            vm.move(group.key, Placement.VERTICAL_FAVORITES, -1)
                        })
                    }
                    if (move.canMoveLater) {
                        add(MenuAction(resources.getString(R.string.action_move_later), Icons.Filled.KeyboardArrowDown, accessibilityOnly = true) {
                            vm.move(group.key, Placement.VERTICAL_FAVORITES, 1)
                        })
                    }
                }
            }
        }
    }
    val description = pluralStringResource(R.plurals.folder_content_description, group.members.size, group.label, group.members.size)
    val unreadState = folderUnreadStateDescription(remember(group.members) { group.members.toImmutableList() })
    val stateLabel = AccessibilitySemantics.combineStateDescriptions(
        stringResource(if (expanded) R.string.vertical_group_expanded else R.string.vertical_group_collapsed),
        unreadState,
    )
    Column {
        if (editing) {
            InlineGroupName(group.label, rename, labelSp, showIcon, textAlignment, modifier) { name ->
                editing = false
                vm.renameVerticalFolder(group.key, name)
            }
        } else {
            AppTarget(
                onClick = {
                    haptics.perform(if (expanded) LauncherHaptic.FOLDER_CLOSE else LauncherHaptic.FOLDER_OPEN)
                    onToggle()
                },
                actions = actions,
                modifier = modifier.fillMaxWidth().semantics { stateLabel?.let { stateDescription = it } },
                accessibilityLabel = description,
                longClickLabel = stringResource(R.string.folder_options_label),
                drag = drag,
            ) {
                VerticalFolderLabel(group, labelSp, iconSize, padding, showIcon, expanded, textAlignment)
            }
        }
        AnimatedVisibility(
            visible = expanded && showMembers,
            enter = if (motion) expandVertically(tween(190), expandFrom = Alignment.Top) + fadeIn(tween(150)) else fadeIn(tween(0)),
            exit = if (motion) shrinkVertically(tween(170), shrinkTowards = Alignment.Top) + fadeOut(tween(110)) else fadeOut(tween(0)),
        ) {
            val childIndent = when {
                showIcon -> Modifier.padding(start = 24.dp)
                textAlignment == VerticalTextAlignment.START -> Modifier.padding(start = 16.dp)
                textAlignment == VerticalTextAlignment.END -> Modifier.padding(end = 16.dp)
                else -> Modifier
            }
            Column(childIndent) {
                group.members.forEach { app ->
                    key(app.key) {
                        VerticalFolderAppRow(
                            app, group, state, vm, folderAppLabelSp, iconSize, padding, showIcon,
                            held = appDrag(app),
                            swipeToMenu = swipeToMenu,
                            textAlignment = textAlignment,
                        )
                    }
                }
            }
        }
    }
}

/**
 * An app inside an open folder, inline or in the pop-up. Dragging it (within the folder, out among the favorites,
 * or to Remove) is the touch path; moving it within or out of the folder and removing it stay accessibility actions.
 */
@Composable
internal fun VerticalFolderAppRow(
    app: AppEntry,
    group: VerticalFavorite.Group,
    state: UiState,
    vm: LauncherViewModel,
    labelSp: Float,
    iconSize: Dp,
    padding: Dp,
    showIcon: Boolean,
    held: FolderAppDrag?,
    swipeToMenu: Boolean,
    textAlignment: VerticalTextAlignment,
) {
    val move = AccessibilitySemantics.listMoveAvailability(group.folder.apps.indexOf(app.key), group.folder.apps.size)
    NiagaraAppRow(
        app,
        labelSp,
        iconSize * FOLDER_APP_ICON_FACTOR,
        padding,
        showIcon,
        onClick = { vm.launch(app, it) },
        actions = rememberAppActions(app, state, vm, Placement.VERTICAL_FAVORITES, rememberFolderAppActions(app.key, move, vm)),
        modifier = held?.modifier ?: Modifier,
        drag = held?.drag,
        swipeToMenu = swipeToMenu,
        role = NiagaraRowRole.FOLDER_APP,
        textAlignment = textAlignment,
    )
}

/**
 * A grouped favorite's extra TalkBack actions (reorder within the folder, move out), kept stable so its remembered
 * actions survive recomposition. A locked layout drops them with the other rearranging actions.
 */
@Composable
private fun rememberFolderAppActions(
    key: String,
    move: ListMoveAvailability,
    vm: LauncherViewModel,
): (Resources) -> List<MenuAction> =
    remember(key, move, vm) {
        { resources ->
            buildList {
                if (move.canMoveEarlier) {
                    add(MenuAction(resources.getString(R.string.action_move_earlier), Icons.Filled.KeyboardArrowUp, accessibilityOnly = true) {
                        vm.move(key, Placement.VERTICAL_FAVORITES, -1)
                    })
                }
                if (move.canMoveLater) {
                    add(MenuAction(resources.getString(R.string.action_move_later), Icons.Filled.KeyboardArrowDown, accessibilityOnly = true) {
                        vm.move(key, Placement.VERTICAL_FAVORITES, 1)
                    })
                }
                add(MenuAction(resources.getString(R.string.folder_move_out_action), LauncherIcons.MoveOut, accessibilityOnly = true) {
                    vm.moveVerticalFavoriteOut(key)
                })
            }
        }
    }

@Composable
internal fun VerticalFolderLabel(
    group: VerticalFavorite.Group,
    labelSp: Float,
    iconSize: Dp,
    padding: Dp,
    showIcon: Boolean,
    expanded: Boolean,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
) {
    val color = LocalStyleTokens.current.homeLabelColor
    val appearance = group.folder.appearance
    val showFolderIcon = NiagaraMetrics.shouldShowFolderIcon(showIcon, appearance.label)
    // `folderCount` is 0 whenever dots are off (setting, access or Focus).
    val notifications = LocalNotificationDots.current
    val unread = rememberFolderNotificationCount(group.members, config = notifications, enabled = !expanded)
    val showLabel = appearance.label.isVisible(true)
    val labelStyle = niagaraLabelStyle(labelSp, color, role = NiagaraRowRole.FAVORITE, showIcons = showIcon)

    @Composable
    fun Chevron() {
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
    }

    if (showIcon) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = NiagaraMetrics.ROW_MIN_HEIGHT_DP.dp).padding(horizontal = NiagaraMetrics.RowStart, vertical = padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NiagaraMetrics.IconGap),
        ) {
            FolderIcon(remember(group.members) { group.members.toImmutableList() }, iconSize, appearance = appearance)
            // Like an app row, the unread dot (and count) sits under the name; once expanded, each app shows its own.
            Box(Modifier.weight(1f)) {
                if (showLabel || unread > 0) {
                    Column(Modifier.wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp)) {
                        if (showLabel) Text(
                            group.label,
                            style = labelStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (unread > 0) NotificationLine(unread, notifications.showCount)
                    }
                }
            }
            Chevron()
        }
        return
    }

    val minHeight = NiagaraMetrics.minRowHeightDp(NiagaraRowRole.FAVORITE, showIcons = false).dp
    val leadingBadge = textAlignment == VerticalTextAlignment.END

    @Composable
    fun LabelAndBadge(modifier: Modifier = Modifier) {
        if (!showLabel && unread <= 0) return
        Row(
            modifier.wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (unread > 0 && leadingBadge) InlineNotificationBadge(unread, notifications.showCount)
            if (showLabel) Text(
                group.label,
                style = labelStyle,
                textAlign = textAlignment.textAlign(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (unread > 0 && !leadingBadge) InlineNotificationBadge(unread, notifications.showCount)
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(horizontal = NiagaraMetrics.RowStart, vertical = padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (textAlignment == VerticalTextAlignment.START) {
            Arrangement.spacedBy(NiagaraMetrics.IconGap)
        } else {
            Arrangement.spacedBy(8.dp, textAlignment.horizontalAlignment())
        },
    ) {
        when (textAlignment) {
            VerticalTextAlignment.START -> {
                if (showFolderIcon) {
                    FolderIcon(remember(group.members) { group.members.toImmutableList() }, iconSize, appearance = appearance)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    LabelAndBadge()
                }
                Chevron()
            }
            VerticalTextAlignment.CENTER -> {
                if (showFolderIcon) {
                    FolderIcon(remember(group.members) { group.members.toImmutableList() }, iconSize, appearance = appearance)
                }
                LabelAndBadge(Modifier.weight(1f, fill = false))
                Chevron()
            }
            VerticalTextAlignment.END -> {
                Chevron()
                LabelAndBadge(Modifier.weight(1f, fill = false))
                if (showFolderIcon) {
                    FolderIcon(remember(group.members) { group.members.toImmutableList() }, iconSize, appearance = appearance)
                }
            }
        }
    }
}

@Composable
internal fun InlineGroupName(
    name: String,
    label: String,
    labelSp: Float,
    showIcon: Boolean,
    textAlignment: VerticalTextAlignment,
    modifier: Modifier,
    onDone: (String) -> Unit,
) {
    val state = rememberTextFieldState(name)
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val color = LocalStyleTokens.current.homeLabelColor
    var hadFocus by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val finish = {
        if (!finished) {
            finished = true
            keyboard?.hide()
            onDone(state.text.toString())
        }
    }
    BackHandler(onBack = finish)
    LaunchedEffect(requester) {
        state.setTextAndSelectAll(name)
        requester.requestFocus()
        keyboard?.show()
    }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = NiagaraMetrics.minRowHeightDp(NiagaraRowRole.FAVORITE, showIcon).dp)
            .padding(horizontal = NiagaraMetrics.RowStart),
        contentAlignment = textAlignment.boxAlignment(),
    ) {
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth()
                .focusRequester(requester)
                .onFocusChanged {
                    if (it.isFocused) hadFocus = true else if (hadFocus) finish()
                }
                .semantics { contentDescription = label }
                .wallpaperLabelPill(horizontalPadding = 8.dp, verticalPadding = 4.dp),
            inputTransformation = InputTransformation.maxLengthTrim(HomeFolder.MAX_NAME_LENGTH),
            textStyle = niagaraLabelStyle(labelSp, color, role = NiagaraRowRole.FAVORITE, showIcons = showIcon)
                .copy(textAlign = textAlignment.textAlign()),
            cursorBrush = SolidColor(color),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { finish() },
            lineLimits = TextFieldLineLimits.SingleLine,
        )
    }
}
