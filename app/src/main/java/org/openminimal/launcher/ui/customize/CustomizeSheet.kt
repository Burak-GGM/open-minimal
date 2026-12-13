package org.openminimal.launcher.ui.customize

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.settings.SettingsCard
import org.openminimal.launcher.ui.settings.SettingsDivider
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedContainerColor
import org.openminimal.launcher.ui.theme.FrostedSheetContent

/** Short name of an editable home element, used in edit-mode chips and Undo snackbars. */
fun elementLabelRes(element: HomeElement): Int = when (element) {
    HomeElement.DOCK -> R.string.inplace_element_dock
    HomeElement.SEARCH -> R.string.inplace_element_search
    HomeElement.GRID -> R.string.inplace_element_grid
    HomeElement.LIST -> R.string.inplace_element_list
    HomeElement.CLOCK -> R.string.vertical_clock_section
    HomeElement.WIDGETS -> R.string.vertical_widgets_section
}

/** Accessibility custom action label for customizing [element]. */
fun elementCustomizeActionRes(element: HomeElement): Int = when (element) {
    HomeElement.DOCK -> R.string.inplace_action_customize_dock
    HomeElement.SEARCH -> R.string.inplace_action_customize_search
    HomeElement.GRID -> R.string.inplace_action_customize_grid
    HomeElement.LIST -> R.string.inplace_action_customize_list
    HomeElement.CLOCK -> R.string.inplace_action_customize_clock
    HomeElement.WIDGETS -> R.string.inplace_action_customize_widgets
}

private fun elementSheetTitleRes(element: HomeElement): Int = when (element) {
    HomeElement.DOCK -> R.string.inplace_sheet_dock_title
    HomeElement.SEARCH -> R.string.inplace_sheet_search_title
    HomeElement.GRID -> R.string.inplace_sheet_grid_title
    HomeElement.LIST -> R.string.inplace_sheet_list_title
    HomeElement.CLOCK, HomeElement.WIDGETS -> elementCustomizeActionRes(element)
}

/**
 * Compact style-aware bottom sheet for editing a home element directly over the live home screen.
 * All edits write to persisted settings immediately; closing the sheet records one Undo snapshot
 * for the whole sheet session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeSheet(
    element: HomeElement,
    state: UiState,
    vm: LauncherViewModel,
    onMoreSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val settings = state.settings
    val sheetShape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = CustomizeOptions.optionsFor(element, settings)
    val windowHeightDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxBodyHeight = (windowHeightDp * 0.40f).coerceIn(220.dp, 360.dp)

    var lastVisibleSearchPos by remember(element) {
        mutableStateOf(
            settings.appearance.searchBarPosition.takeIf { it != SearchBarPosition.HIDDEN }
                ?: SearchBarPosition.BOTTOM,
        )
    }
    val currentPos = settings.appearance.searchBarPosition
    if (currentPos != SearchBarPosition.HIDDEN && currentPos != lastVisibleSearchPos) {
        lastVisibleSearchPos = currentPos
    }

    ModalBottomSheet(
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = frostedContainerColor(tokens.menuContainer),
        contentColor = tokens.onContainer,
        scrimColor = Color.Black.copy(alpha = 0.08f),
    ) {
        FrostedSheetContent {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(elementSheetTitleRes(element)),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = tokens.fontFamily,
                        ),
                        color = tokens.onContainer,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.inplace_done),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = tokens.fontFamily,
                            ),
                        )
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxBodyHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SettingsCard {
                        options.forEachIndexed { index, option ->
                            if (index > 0) SettingsDivider()
                            ElementOptionRow(
                                option = option,
                                settings = settings,
                                restoreSearchPosition = lastVisibleSearchPos,
                                vm = vm,
                            )
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(minOf(tokens.settingsCardCorner, 14.dp)))
                        .clickable(role = Role.Button, onClick = onMoreSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.inplace_more_settings),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFamily = tokens.fontFamily,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
