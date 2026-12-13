package org.openminimal.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.BlurStrength
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.DoubleTapAction
import org.openminimal.launcher.data.GestureSettings
import org.openminimal.launcher.data.HorizontalSwipeAction
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.IconShape
import org.openminimal.launcher.data.IconTreatment
import org.openminimal.launcher.data.LauncherFont
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.ResolvedIconShape
import org.openminimal.launcher.data.ResolvedIconTreatment
import org.openminimal.launcher.data.SearchBarPosition
import org.openminimal.launcher.data.SwipeDownAction
import org.openminimal.launcher.data.SwipeUpAction
import org.openminimal.launcher.data.ThemeMode
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.toFontFamily

@Composable
internal fun SearchPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val appearance = settings.appearance
    val visible = appearance.searchBarPosition != SearchBarPosition.HIDDEN

    SettingsPageScaffold(stringResource(R.string.settings_search), onBack) {
        item { AppearancePreviewCard(state = state) }
        item { SectionLabel(stringResource(R.string.settings_section_search_bar)) }
        item {
            SettingsCard {
                SearchPositionOptionRow(settings, vm::update, includeHidden = true)
                SettingsDivider()
                SearchCornerOptionRow(settings, vm::update, enabled = visible)
                SettingsDivider()
                SearchSurfaceOptionRow(settings, vm::update, enabled = visible)
                if (settings.layoutMode == LayoutMode.VERTICAL) {
                    SettingsDivider()
                    FloatingSearchButtonOptionRow(settings, vm::update)
                }
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_search_behavior)) }
        item {
            SettingsCard {
                SearchProviderSwitches(settings, vm)
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_privacy)) }
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.offline_mode),
                    summary = stringResource(R.string.offline_mode_summary),
                    checked = settings.offlineMode,
                    onCheckedChange = { value -> vm.update { it.copy(offlineMode = value) } },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.web_search_handoff),
                    summary = stringResource(R.string.web_search_handoff_summary),
                    checked = settings.webSearchHandoff && !settings.offlineMode,
                    onCheckedChange = { value -> vm.update { it.copy(webSearchHandoff = value) } },
                    enabled = !settings.offlineMode,
                )
                SettingsDivider()
                WebSearchEngineRows(settings, vm)
            }
        }
        item { NoteText(stringResource(R.string.privacy_note)) }
        item { NoteText(stringResource(R.string.privacy_scope_note)) }
        if (settings.offlineMode) {
            item { NoteText(stringResource(R.string.search_offline_note)) }
        }
        item {
            val defaults = AppearanceSettings()
            val defaultsVertical = org.openminimal.launcher.data.VerticalLayoutState()
            ResetSectionButton(
                label = stringResource(R.string.settings_reset_search),
                onClick = {
                    vm.resetSection {
                        it.copy(
                            webSearchHandoff = LauncherSettings().webSearchHandoff,
                            search = org.openminimal.launcher.data.SearchSettings(),
                            vertical = it.vertical.copy(floatingSearchButton = defaultsVertical.floatingSearchButton),
                            appearance = it.appearance.copy(
                                searchBarPosition = defaults.searchBarPosition,
                                bottomBarOrder = defaults.bottomBarOrder,
                                searchBarCorner = defaults.searchBarCorner,
                                searchSurface = defaults.searchSurface,
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun IconsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val appearance = settings.appearance
    val installedPacks by vm.iconPacks.collectAsStateWithLifecycle()
    var showPackPicker by remember { mutableStateOf(false) }

    val activePackLabel = appearance.iconPackPackage?.let { pkg ->
        installedPacks.firstOrNull { it.packageName == pkg }?.label ?: pkg
    } ?: stringResource(R.string.icon_pack_system_default)
    val dotsActive = appearance.showNotificationDots && vm.hasNotificationAccess
    val dotsSummary = when {
        dotsActive && appearance.showNotificationPreviews -> stringResource(R.string.notification_dots_summary_active_previews)
        dotsActive -> stringResource(R.string.notification_dots_summary_active)
        vm.hasNotificationAccess -> stringResource(R.string.notification_dots_summary_granted_off)
        else -> stringResource(R.string.notification_dots_summary_needs_access)
    }

    SettingsPageScaffold(stringResource(R.string.settings_icons), onBack) {
        item { IconsPreviewCard(state = state, previewSettings = settings) }
        item { SectionLabel(stringResource(R.string.settings_section_icon_style)) }
        item {
            SettingsCard {
                IconTreatmentRow(settings, vm)
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.icon_synthesize_monochrome),
                    summary = stringResource(R.string.icon_synthesize_monochrome_summary),
                    checked = appearance.synthesizeMonochromeIcons,
                    onCheckedChange = { synth ->
                        vm.update { it.copy(appearance = it.appearance.copy(synthesizeMonochromeIcons = synth)) }
                    },
                    enabled = appearance.resolveIconTreatment(settings.style) == ResolvedIconTreatment.MONOCHROME,
                )
                SettingsDivider()
                IconShapeRow(settings, vm)
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_icon_pack)) }
        item {
            SettingsCard {
                NavRow(
                    title = stringResource(R.string.icon_pack_title),
                    summary = activePackLabel,
                ) {
                    vm.refreshIconPacks()
                    showPackPicker = true
                }
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.icon_pack_mask_unsupported),
                    summary = stringResource(R.string.icon_pack_mask_unsupported_summary),
                    checked = appearance.iconPackMaskUnsupported,
                    onCheckedChange = { mask ->
                        vm.update { it.copy(appearance = it.appearance.copy(iconPackMaskUnsupported = mask)) }
                    },
                    enabled = appearance.iconPackPackage != null,
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_notification_dots)) }
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.notification_dots_title),
                    summary = dotsSummary,
                    checked = dotsActive,
                    onCheckedChange = { enable ->
                        vm.requestNotificationFeature(enable) { it.copy(appearance = it.appearance.copy(showNotificationDots = enable)) }
                    },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.notification_dots_count_title),
                    summary = stringResource(R.string.notification_dots_count_summary),
                    checked = appearance.showNotificationCount,
                    onCheckedChange = { showCount ->
                        vm.update { it.copy(appearance = it.appearance.copy(showNotificationCount = showCount)) }
                    },
                    enabled = dotsActive,
                )
                SettingsDivider()
                IconTintedDotsOptionRow(settings, vm, enabled = dotsActive)
                SettingsDivider()
                NotificationPreviewsOptionRow(settings, vm)
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.notification_access_title),
                    summary = stringResource(
                        if (vm.hasNotificationAccess) R.string.notification_access_granted
                        else R.string.notification_access_not_granted,
                    ),
                ) { vm.openNotificationAccessSettings() }
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_labels)) }
        item {
            SettingsCard {
                LabelColorOptionRow(settings, vm::update)
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.label_shadow),
                    summary = stringResource(R.string.label_shadow_summary),
                    checked = appearance.labelShadow,
                    onCheckedChange = { shadow -> vm.update { it.copy(appearance = it.appearance.copy(labelShadow = shadow)) } },
                )
            }
        }
        item {
            val defaults = AppearanceSettings()
            val settingsDefaults = LauncherSettings()
            ResetSectionButton(
                label = stringResource(R.string.settings_reset_icons),
                onClick = {
                    vm.resetSection {
                        it.copy(
                            iconScale = settingsDefaults.iconScale,
                            textScale = settingsDefaults.textScale,
                            grid = it.grid.copy(showLabels = true),
                            appearance = it.appearance.copy(
                                iconTreatment = defaults.iconTreatment,
                                glassIconFrame = defaults.glassIconFrame,
                                iconShape = defaults.iconShape,
                                drawerIconScale = defaults.drawerIconScale,
                                showDrawerLabels = defaults.showDrawerLabels,
                                labelColor = defaults.labelColor,
                                labelShadow = defaults.labelShadow,
                                homeTextOnly = defaults.homeTextOnly,
                                iconPackPackage = defaults.iconPackPackage,
                                iconPackMaskUnsupported = defaults.iconPackMaskUnsupported,
                                synthesizeMonochromeIcons = defaults.synthesizeMonochromeIcons,
                                showNotificationDots = defaults.showNotificationDots,
                                showNotificationCount = defaults.showNotificationCount,
                                showNotificationPreviews = defaults.showNotificationPreviews,
                                iconTintedDots = defaults.iconTintedDots,
                            ),
                        )
                    }
                },
            )
        }
    }
    if (showPackPicker) {
        IconPackPickerSheet(
            installedPacks = installedPacks,
            selectedPackage = appearance.iconPackPackage,
            sampleApps = state.apps.take(8),
            onSelect = { packPkg ->
                vm.update { it.copy(appearance = it.appearance.copy(iconPackPackage = packPkg)) }
            },
            onDismiss = { showPackPicker = false },
        )
    }
}

@Composable
internal fun IconsAndStylePage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    SettingsPageScaffold(stringResource(R.string.settings_icons_and_style), onBack) {
        item {
            val savedCount = state.presets.size
            val presetsSummary = if (savedCount == 0) {
                stringResource(R.string.summary_style_presets_builtin_only)
            } else {
                pluralStringResource(R.plurals.summary_style_presets_with_saved, savedCount, savedCount)
            }
            SettingsCard {
                NavRow(
                    title = stringResource(R.string.settings_icons),
                    summary = stringResource(R.string.settings_icons_summary),
                    icon = SettingsIcons.IconsShape,
                ) { vm.openSettings(SettingsPage.ICONS) }
                SettingsDivider(insetStart = 70.dp)
                NavRow(
                    title = stringResource(R.string.settings_fonts_and_colors),
                    summary = stringResource(
                        R.string.summary_fonts_colors,
                        stringResource(styleName(state.settings.style)),
                        themeModeName(state.settings.themeMode),
                        fontName(state.settings.appearance.font),
                    ),
                    icon = LauncherIcons.StylePalette,
                ) { vm.openSettings(SettingsPage.FONTS_AND_COLORS) }
                SettingsDivider(insetStart = 70.dp)
                NavRow(
                    title = stringResource(R.string.settings_style_presets),
                    summary = presetsSummary,
                    icon = SettingsIcons.Presets,
                ) { vm.openSettings(SettingsPage.STYLE_PRESETS) }
                SettingsDivider(insetStart = 70.dp)
                NavRow(
                    title = stringResource(R.string.settings_section_accessibility),
                    summary = stringResource(R.string.settings_accessibility_summary),
                    icon = LauncherIcons.Accessibility,
                ) { vm.openSettings(SettingsPage.ACCESSIBILITY) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FontsAndColorsPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    val appearance = settings.appearance
    val current = LocalStyleTokens.current
    var wallpaperDim by remember(settings.wallpaperDim) { mutableFloatStateOf(settings.wallpaperDim) }
    var textScale by remember(settings.textScale) { mutableFloatStateOf(settings.textScale) }
    val previewSettings = settings.copy(wallpaperDim = wallpaperDim, textScale = textScale)

    val swatchLabels = listOf(
        AccentColor.VIOLET to stringResource(R.string.accent_violet),
        AccentColor.BLUE to stringResource(R.string.accent_blue),
        AccentColor.TEAL to stringResource(R.string.accent_teal),
        AccentColor.GREEN to stringResource(R.string.accent_green),
        AccentColor.AMBER to stringResource(R.string.accent_amber),
        AccentColor.CORAL to stringResource(R.string.accent_coral),
        AccentColor.ROSE to stringResource(R.string.accent_rose),
        AccentColor.SLATE to stringResource(R.string.accent_slate),
    )

    SettingsPageScaffold(stringResource(R.string.settings_fonts_and_colors), onBack) {
        item {
            AppearancePreviewCard(
                state = state,
                wallpaperDim = wallpaperDim,
                previewSettings = previewSettings,
                tokens = current,
            )
        }
        item { SectionLabel(stringResource(R.string.settings_section_base_style)) }
        item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 2,
            ) {
                LauncherStyle.entries.forEach { style ->
                    StyleChoice(style, settings, current.dark, Modifier.weight(1f)) {
                        vm.update {
                            it.copy(
                                style = style,
                                appearance = it.appearance.copy(
                                    searchSurface = org.openminimal.launcher.data.SurfaceStyle.STYLE,
                                    dockSurface = org.openminimal.launcher.data.SurfaceStyle.STYLE,
                                ),
                            )
                        }
                    }
                }
            }
        }
        item { NoteText(stringResource(R.string.appearance_style_overrides_note)) }
        item { SectionLabel(stringResource(R.string.settings_section_colors)) }
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.theme_mode),
                    options = ThemeMode.entries.map { it to themeModeName(it) },
                    selected = settings.themeMode,
                    onSelect = { mode -> vm.update { it.copy(themeMode = mode) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.accent_color),
                    summary = stringResource(R.string.accent_wallpaper_note),
                    options = listOf(
                        AccentColor.STYLE to stringResource(R.string.accent_style),
                        AccentColor.WALLPAPER to stringResource(R.string.accent_wallpaper),
                    ),
                    selected = appearance.accentColor,
                    onSelect = { accent -> vm.update { it.copy(appearance = it.appearance.copy(accentColor = accent)) } },
                )
                SettingsDivider()
                AccentSwatchRow(
                    title = stringResource(R.string.accent_palette_label),
                    swatches = swatchLabels,
                    selected = appearance.accentColor,
                    dark = current.dark,
                    onSelect = { accent -> vm.update { it.copy(appearance = it.appearance.copy(accentColor = accent)) } },
                )
                SettingsDivider()
                SliderRow(
                    title = stringResource(R.string.wallpaper_dim),
                    valueLabel = stringResource(R.string.value_percent, (wallpaperDim * 100).roundToInt()),
                    value = wallpaperDim,
                    range = 0f..LauncherSettings.MAX_WALLPAPER_DIM,
                    steps = 5,
                    onChange = { wallpaperDim = it },
                    onCommit = { value -> vm.update { it.copy(wallpaperDim = value) } },
                )
            }
        }
        item { SectionLabel(stringResource(R.string.glass_effects)) }
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.glass_blur),
                    summary = stringResource(R.string.glass_blur_summary),
                    checked = appearance.blurRequested(settings.style),
                    onCheckedChange = { enabled -> vm.update { it.copy(appearance = it.appearance.copy(blurEnabled = enabled)) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.glass_blur_strength),
                    options = listOf(
                        BlurStrength.LIGHT to stringResource(R.string.glass_blur_light),
                        BlurStrength.MEDIUM to stringResource(R.string.glass_blur_medium),
                        BlurStrength.STRONG to stringResource(R.string.glass_blur_strong),
                    ),
                    selected = appearance.blurStrength,
                    onSelect = { strength -> vm.update { it.copy(appearance = it.appearance.copy(blurStrength = strength)) } },
                    enabled = appearance.blurRequested(settings.style) && !settings.reduceTransparency && !settings.contrastBoost,
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_typography)) }
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.font_family),
                    summary = stringResource(R.string.font_device_note),
                    options = LauncherFont.entries.map { it to fontName(it) },
                    selected = appearance.font,
                    onSelect = { font -> vm.update { it.copy(appearance = it.appearance.copy(font = font)) } },
                    chipFontFamily = { it.toFontFamily() },
                )
                SettingsDivider()
                TextSizeOptionRow(
                    value = textScale,
                    onChange = { textScale = it },
                    onCommit = { value -> vm.update { it.copy(textScale = value) } },
                )
            }
        }
        item { NoteText(stringResource(R.string.display_shared_note)) }
        item {
            val defaults = LauncherSettings()
            val appearanceDefaults = AppearanceSettings()
            ResetSectionButton(
                onClick = {
                    vm.resetSection {
                        it.copy(
                            style = defaults.style,
                            themeMode = defaults.themeMode,
                            wallpaperDim = defaults.wallpaperDim,
                            textScale = defaults.textScale,
                            appearance = it.appearance.copy(
                                blurEnabled = appearanceDefaults.blurEnabled,
                                blurStrength = appearanceDefaults.blurStrength,
                                font = appearanceDefaults.font,
                                accentColor = appearanceDefaults.accentColor,
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun GesturesPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val gestures = state.settings.gestures
    SettingsPageScaffold(stringResource(R.string.settings_gestures), onBack) {
        item { SectionLabel(stringResource(R.string.settings_section_gestures_home)) }
        item {
            SettingsCard {
                ChoiceChips(
                    title = stringResource(R.string.gesture_double_tap),
                    options = listOf(
                        DoubleTapAction.NONE to stringResource(R.string.gesture_action_none),
                        DoubleTapAction.OPEN_DRAWER to stringResource(R.string.gesture_action_drawer),
                        DoubleTapAction.OPEN_SETTINGS to stringResource(R.string.gesture_action_settings),
                        DoubleTapAction.OPEN_NOTIFICATIONS to stringResource(R.string.gesture_action_notifications),
                        DoubleTapAction.LOCK_SCREEN to stringResource(R.string.gesture_action_lock_screen),
                    ),
                    selected = gestures.doubleTap,
                    onSelect = { action -> vm.update { it.copy(gestures = it.gestures.copy(doubleTap = action)) } },
                )
                SettingsDivider()
                ChoiceChips(
                    title = stringResource(R.string.gesture_swipe_down),
                    options = listOf(
                        SwipeDownAction.NONE to stringResource(R.string.gesture_action_none),
                        SwipeDownAction.OPEN_NOTIFICATIONS to stringResource(R.string.gesture_action_notifications),
                        SwipeDownAction.OPEN_SEARCH to stringResource(R.string.gesture_action_search),
                    ),
                    selected = gestures.swipeDown,
                    onSelect = { action -> vm.update { it.copy(gestures = it.gestures.copy(swipeDown = action)) } },
                )
                SettingsDivider()
                if (state.settings.layoutMode == LayoutMode.GRID) {
                    ChoiceChips(
                        title = stringResource(R.string.gesture_swipe_up),
                        options = listOf(
                            SwipeUpAction.OPEN_DRAWER to stringResource(R.string.gesture_action_drawer),
                            SwipeUpAction.OPEN_SEARCH to stringResource(R.string.gesture_action_search),
                        ),
                        selected = gestures.swipeUp,
                        onSelect = { action -> vm.update { it.copy(gestures = it.gestures.copy(swipeUp = action)) } },
                    )
                } else {
                    val horizontalOptions = listOf(
                        HorizontalSwipeAction.NONE to stringResource(R.string.gesture_action_none),
                        HorizontalSwipeAction.OPEN_DRAWER to stringResource(R.string.gesture_action_drawer),
                        HorizontalSwipeAction.OPEN_SEARCH to stringResource(R.string.gesture_action_search),
                        HorizontalSwipeAction.OPEN_NOTIFICATIONS to stringResource(R.string.gesture_action_notifications),
                        HorizontalSwipeAction.OPEN_SETTINGS to stringResource(R.string.gesture_action_settings),
                    )
                    ChoiceChips(
                        title = stringResource(R.string.gesture_vertical_swipe_left),
                        options = horizontalOptions,
                        selected = gestures.verticalSwipeLeft,
                        onSelect = { action -> vm.update { it.copy(gestures = it.gestures.copy(verticalSwipeLeft = action)) } },
                    )
                    SettingsDivider()
                    ChoiceChips(
                        title = stringResource(R.string.gesture_vertical_swipe_right),
                        options = horizontalOptions,
                        selected = gestures.verticalSwipeRight,
                        onSelect = { action -> vm.update { it.copy(gestures = it.gestures.copy(verticalSwipeRight = action)) } },
                    )
                    SettingsDivider()
                    SwipeAppActionsOptionRow(state.settings, vm::update)
                }
            }
        }
        if (state.settings.layoutMode == LayoutMode.VERTICAL) {
            item { NoteText(stringResource(R.string.gesture_vertical_scroll_note)) }
            item { NoteText(stringResource(R.string.gesture_vertical_horizontal_note)) }
        }
        item { SectionLabel(stringResource(R.string.settings_section_feedback)) }
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.gesture_haptic_feedback),
                    summary = stringResource(R.string.gesture_haptic_feedback_summary),
                    checked = state.settings.hapticsEnabled,
                    onCheckedChange = { enabled -> vm.update { it.copy(hapticsEnabled = enabled) } },
                    hapticFeedback = false,
                )
            }
        }
        item {
            // Always visible so the privacy trade-off is readable before anyone chooses Lock screen.
            SettingsCard {
                NavRow(
                    stringResource(R.string.gesture_lock_access_title),
                    stringResource(if (vm.lockAccessEnabled) R.string.gesture_lock_access_on else R.string.gesture_lock_access_off),
                ) { vm.manageGestureAccess() }
            }
        }
        item { NoteText(stringResource(R.string.gesture_lock_note)) }
        item { NoteText(stringResource(R.string.gesture_long_press_note)) }
        item { NoteText(stringResource(R.string.gesture_notifications_note)) }
        item {
            ResetSectionButton(
                onClick = {
                    vm.resetSection {
                        it.copy(
                            gestures = GestureSettings(),
                            vertical = it.vertical.copy(swipeAppActions = org.openminimal.launcher.data.VerticalLayoutState().swipeAppActions),
                            hapticsEnabled = LauncherSettings().hapticsEnabled,
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun AccessibilityPage(state: UiState, vm: LauncherViewModel, onBack: () -> Unit) {
    val settings = state.settings
    SettingsPageScaffold(stringResource(R.string.settings_section_accessibility), onBack) {
        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.contrast_boost),
                    summary = stringResource(R.string.contrast_boost_summary),
                    checked = settings.contrastBoost,
                    onCheckedChange = { value -> vm.update { it.copy(contrastBoost = value) } },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.reduce_transparency),
                    summary = stringResource(R.string.reduce_transparency_summary),
                    checked = settings.reduceTransparency,
                    onCheckedChange = { value -> vm.update { it.copy(reduceTransparency = value) } },
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.reduce_motion),
                    summary = stringResource(R.string.reduce_motion_summary),
                    checked = settings.reduceMotion,
                    onCheckedChange = { value -> vm.update { it.copy(reduceMotion = value) } },
                )
            }
        }
        item { NoteText(stringResource(R.string.accessibility_note)) }
    }
}

@Composable
internal fun AppManagementRows(state: UiState, vm: LauncherViewModel) {
    SettingsCard {
        NavRow(
            title = stringResource(R.string.hidden_apps_title),
            summary = if (state.hiddenApps.isEmpty()) stringResource(R.string.hidden_apps_none)
            else pluralStringResource(R.plurals.summary_hidden_apps, state.hiddenApps.size, state.hiddenApps.size),
            onClick = { vm.openSettings(SettingsPage.HIDDEN_APPS) },
        )
        SettingsDivider()
        val customized = org.openminimal.launcher.data.CustomizedApps.visibleCount(state.settings)
        NavRow(
            title = stringResource(R.string.customized_apps_title),
            summary = if (customized == 0) stringResource(R.string.customized_apps_none_short)
            else pluralStringResource(R.plurals.customized_apps_summary, customized, customized),
            onClick = { vm.openSettings(SettingsPage.CUSTOMIZED_APPS) },
        )
    }
}


@Composable
internal fun IconTreatmentRow(settings: LauncherSettings, vm: LauncherViewModel) {
    val appearance = settings.appearance
    val treatmentSummary = when (appearance.iconTreatment) {
        IconTreatment.STYLE -> stringResource(
            when (settings.style) {
                LauncherStyle.ANDROID -> R.string.icon_treatment_desc_android_style
                LauncherStyle.MINIMAL -> R.string.icon_treatment_desc_monochrome
                else -> R.string.icon_treatment_desc_other_style
            },
        )
        IconTreatment.NATIVE -> stringResource(R.string.icon_treatment_desc_native)
        IconTreatment.MONOCHROME -> stringResource(R.string.icon_treatment_desc_monochrome)
    }
    ChoiceChips(
        title = stringResource(R.string.appearance_icon_treatment),
        summary = treatmentSummary,
        options = listOf(
            IconTreatment.STYLE to stringResource(R.string.icon_treatment_style),
            IconTreatment.NATIVE to stringResource(R.string.icon_treatment_native),
            IconTreatment.MONOCHROME to stringResource(R.string.icon_treatment_monochrome),
        ),
        selected = appearance.iconTreatment,
        onSelect = { treatment -> vm.update { it.copy(appearance = it.appearance.copy(iconTreatment = treatment)) } },
    )
    if (settings.style == LauncherStyle.GLASS && appearance.iconTreatment == IconTreatment.STYLE) {
        SettingsDivider()
        SwitchRow(
            title = stringResource(R.string.glass_icon_frame),
            summary = stringResource(R.string.glass_icon_frame_summary),
            checked = appearance.glassIconFrame,
            onCheckedChange = { show -> vm.update { it.copy(appearance = it.appearance.copy(glassIconFrame = show)) } },
        )
    }
}

@Composable
internal fun IconShapeRow(settings: LauncherSettings, vm: LauncherViewModel) {
    val appearance = settings.appearance
    val shapeSummary = if (appearance.resolveIconShape(settings.style) == ResolvedIconShape.SYSTEM) {
        stringResource(R.string.icon_shape_desc_system)
    } else {
        null
    }

    ChoiceChips(
        title = stringResource(R.string.appearance_icon_shape),
        summary = shapeSummary,
        options = listOf(
            IconShape.STYLE to stringResource(R.string.icon_shape_style),
            IconShape.SYSTEM to stringResource(R.string.icon_shape_system),
            IconShape.CIRCLE to stringResource(R.string.icon_shape_circle),
            IconShape.SQUIRCLE to stringResource(R.string.icon_shape_squircle),
            IconShape.TEARDROP to stringResource(R.string.icon_shape_teardrop),
            IconShape.ROUNDED_SQUARE to stringResource(R.string.icon_shape_rounded_square),
            IconShape.SQUARE to stringResource(R.string.icon_shape_square),
        ),
        selected = appearance.iconShape,
        onSelect = { shape -> vm.update { it.copy(appearance = it.appearance.copy(iconShape = shape)) } },
    )
}
