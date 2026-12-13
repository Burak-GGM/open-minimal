package org.openminimal.launcher.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.data.OnboardingSelection
import org.openminimal.launcher.data.StarterApps
import org.openminimal.launcher.data.ThemeMode
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.settings.PresetStorePage
import org.openminimal.launcher.ui.settings.StoreBanner
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.components.MiniHome
import org.openminimal.launcher.ui.home.layoutName
import org.openminimal.launcher.ui.settings.ChoiceCards
import org.openminimal.launcher.ui.settings.NavRow
import org.openminimal.launcher.ui.settings.PreviewChoiceCard
import org.openminimal.launcher.ui.settings.SettingsCard
import org.openminimal.launcher.ui.settings.StyleChoice
import org.openminimal.launcher.ui.settings.layoutDescription
import org.openminimal.launcher.ui.theme.LocalStyleTokens

private const val ADVANCED = 3
private const val STEP_COUNT = 3

/** Three steps: layout, style, then (optionally) the default-launcher role and starter favorites. */
@Composable
fun OnboardingScreen(state: UiState, vm: LauncherViewModel, onRequestHomeRole: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Null follows first-run suggestions. An explicit empty selection means no starter apps.
    var pickedApps by rememberSaveable(
        stateSaver = Saver<List<String>?, Any>(
            save = { it?.let { list -> ArrayList(list) } ?: "__unset__" },
            restore = { saved -> (saved as? ArrayList<*>)?.filterIsInstance<String>() },
        ),
    ) { mutableStateOf(null) }
    val settings = state.settings
    val reduceMotion = LocalReduceMotion.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val advanced = step == ADVANCED
    val isDefault = vm.isDefaultHome
    fun finish() = vm.completeOnboarding(pickedApps)
    val goBack = { step = (step - 1).coerceAtLeast(0) }
    if (vm.settingsPage == SettingsPage.PRESET_STORE) {
        PresetStorePage(state, vm, onBack = vm::settingsBack, onChosen = {
            pickedApps = null
            step = STEP_COUNT - 1
        })
        return
    }
    BackHandler(enabled = step > 0 && !advanced) { goBack() }

    // Draw edge to edge, including the system insets, even for translucent styles.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (advanced) {
                AdvancedSetup(state, vm, onDone = goBack)
                return@Column
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.onboarding_step, step + 1, STEP_COUNT),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (step < STEP_COUNT - 1) {
                    TextButton(onClick = ::finish, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_skip))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(STEP_COUNT) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                    } else {
                        val stepDirection = if (targetState > initialState) direction else -direction
                        (slideInHorizontally { stepDirection * it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -stepDirection * it / 4 } + fadeOut())
                    }
                },
                label = "onboarding-step",
            ) { current ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (current) {
                        0 -> LayoutStep(state, vm) { pickedApps = null }
                        1 -> StyleStep(state, vm)
                        else -> FinishStep(state, pickedApps, isDefault, onPick = { pickedApps = it.toList() }) {
                            step = ADVANCED
                        }
                    }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(onClick = goBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_back))
                    }
                }
                when {
                    step < STEP_COUNT - 1 -> Button(onClick = { step++ }) { Text(stringResource(R.string.action_next)) }
                    isDefault -> Button(onClick = ::finish) { Text(stringResource(R.string.setup_finish)) }
                    else -> {
                        TextButton(onClick = ::finish) { Text(stringResource(R.string.action_not_now)) }
                        Button(onClick = { vm.completeOnboarding(pickedApps, onComplete = onRequestHomeRole) }) {
                            Text(stringResource(R.string.action_set_default_launcher))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepHeader(title: String, body: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LayoutStep(state: UiState, vm: LauncherViewModel, onChange: () -> Unit) {
    val tokens = LocalStyleTokens.current
    StepHeader(stringResource(R.string.onboarding_layout_title), stringResource(R.string.onboarding_layout_body))
    if (vm.storeIconVisible) StoreBanner(setup = true) { vm.openSettings(SettingsPage.PRESET_STORE) }
    ChoiceCards(LayoutMode.entries) { mode, modifier ->
        PreviewChoiceCard(
            title = stringResource(layoutName(mode)),
            description = stringResource(layoutDescription(mode)),
            selected = state.settings.layoutMode == mode,
            onClick = {
                if (state.settings.layoutMode != mode) {
                    onChange()
                    vm.setLayout(mode)
                }
            },
            modifier = modifier,
        ) {
            MiniHome(
                mode, tokens, Modifier.fillMaxWidth(0.62f),
                settings = state.settings,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleStep(state: UiState, vm: LauncherViewModel) {
    val settings = state.settings
    val tokens = LocalStyleTokens.current
    val dark = tokens.dark
    StepHeader(stringResource(R.string.onboarding_style_title), stringResource(R.string.onboarding_style_body))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LauncherStyle.entries.chunked(2).forEach { pair ->
            ChoiceCards(pair) { style, modifier ->
                StyleChoice(style, settings, dark, modifier) { vm.update { it.copy(style = style) } }
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { vm.update { it.copy(themeMode = mode) } },
                    label = {
                        Text(
                            stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                },
                            ),
                        )
                    },
                )
            }
        }
        Text(stringResource(R.string.onboarding_style_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val PREVIEW_ICONS = 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishStep(
    state: UiState,
    picked: List<String>?,
    isDefault: Boolean,
    onPick: (List<String>) -> Unit,
    onAdvanced: () -> Unit,
) {
    val context = LocalContext.current
    val settings = state.settings
    val configured = OnboardingSelection.configured(settings)
    val available = remember(settings, state.apps) { OnboardingSelection.available(settings, state.apps) }
    val defaults by produceState<List<String>?>(null, available, configured) {
        value = if (configured) emptyList() else withContext(Dispatchers.IO) {
            OnboardingSelection.defaults(StarterApps.resolve(context, available), available)
        }
    }
    val selection = OnboardingSelection.resolve(picked, defaults.orEmpty(), available)
    val selectedApps = remember(selection, state.apps) { selection.mapNotNull { state.app(it) } }
    var picking by rememberSaveable { mutableStateOf(false) }
    StepHeader(
        stringResource(if (isDefault) R.string.setup_ready else R.string.onboarding_finish_title),
        stringResource(if (isDefault) R.string.setup_ready_body else R.string.onboarding_finish_body),
    )
    if (available.isNotEmpty() && !settings.lockHomeLayout && defaults != null) {
        SettingsCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(if (configured) R.string.setup_add_apps else R.string.onboarding_starters),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(when {
                        configured -> R.string.setup_keep_apps
                        selectedApps.isEmpty() -> R.string.onboarding_pick_none
                        picked != null -> R.string.setup_selected_apps
                        else -> R.string.onboarding_starters_summary
                    }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (selectedApps.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        selectedApps.take(PREVIEW_ICONS).forEach { app ->
                            AppIcon(app, 44.dp, modifier = Modifier.semantics { contentDescription = app.label }, showNotificationDot = false)
                        }
                    }
                }
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        stringResource(R.string.onboarding_pick_apps) + " · " +
                            pluralStringResource(R.plurals.onboarding_pick_count, selectedApps.size, selectedApps.size),
                    )
                }
            }
        }
    }
    SettingsCard {
        NavRow(stringResource(R.string.setup_advanced), stringResource(R.string.setup_advanced_summary),
            icon = LauncherIcons.StylePalette, onClick = onAdvanced)
    }
    Text(
        stringResource(R.string.onboarding_privacy),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Start,
    )
    if (picking) {
        PickAppsDialog(
            apps = available,
            selection = selection,
            onToggle = { key -> onPick(OnboardingSelection.toggle(selection, key)) },
            onDismiss = { picking = false },
        )
    }
}

/** A compact, searchable multi-select of the installed apps; every change applies at once, Done closes it. */
@Composable
private fun PickAppsDialog(apps: List<AppEntry>, selection: List<String>, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val shown = remember(apps, query, locale) { OnboardingSelection.candidates(apps, query, locale) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.onboarding_pick_apps)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.hidden_apps_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.key }) { app ->
                        val checked = app.key in selection
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle(app.key) })
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app, 32.dp, showNotificationDot = false)
                            Text(
                                app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Checkbox(checked = checked, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.onboarding_pick_done))
            }
        },
    )
}
