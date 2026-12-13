package org.openminimal.launcher.ui.settings

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppFocusOptions
import org.openminimal.launcher.data.FocusPolicy
import org.openminimal.launcher.ui.FocusLaunch
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.home.formatScreenTimeCompact
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/** Hosted once above home, drawer and settings, so every app entry point shares the same gates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusOverlays(state: UiState, vm: LauncherViewModel) {
    val tokens = LocalStyleTokens.current
    vm.focusAppKey?.let { key ->
        val app = state.allApps.firstOrNull { it.key == key }
        if (app != null) {
            val original = state.settings.focus.apps[key] ?: AppFocusOptions()
            var pause by remember(key) { mutableIntStateOf(original.pauseSeconds) }
            var minutes by remember(key) { mutableStateOf(original.dailyLimitMinutes.toString()) }
            var launchLimit by remember(key) { mutableIntStateOf(original.dailyLaunchLimit) }
            var distracting by remember(key) { mutableStateOf(original.distracting) }
            var monochrome by remember(key) { mutableStateOf(original.monochrome) }
            val limit = minutes.toIntOrNull()?.takeIf { it in 0..1440 }
            AlertDialog(
                onDismissRequest = vm::closeFocusOptions,
                containerColor = tokens.sheetColorFallback,
                shape = RoundedCornerShape(tokens.settingsCardCorner),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppIcon(app, 32.dp, showNotificationDot = false)
                        Text(app.label, maxLines = 1)
                    }
                },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChoiceChips(
                            stringResource(R.string.focus_pause),
                            listOf(0, 3, 5, 10).map {
                                it to if (it == 0) stringResource(R.string.focus_off) else stringResource(R.string.focus_seconds, it)
                            },
                            pause,
                            { pause = it },
                        )
                        SettingsDivider(insetStart = 0.dp)
                        ChoiceChips(
                            stringResource(R.string.focus_daily_launch_limit),
                            listOf(0, 5, 10, 20).map {
                                it to if (it == 0) stringResource(R.string.focus_off) else stringResource(R.string.focus_opens_short, it)
                            },
                            launchLimit,
                            { launchLimit = it },
                        )
                        SettingsDivider(insetStart = 0.dp)
                        if (app.profileSerial == null) {
                            ChoiceChips(
                                stringResource(R.string.focus_daily_limit),
                                listOf(0, 15, 30, 60).map {
                                    it to if (it == 0) stringResource(R.string.focus_off) else stringResource(R.string.focus_minutes, it)
                                },
                                limit?.takeIf { it in listOf(0, 15, 30, 60) } ?: -1,
                                { minutes = it.toString() },
                            )
                            OutlinedTextField(
                                value = minutes,
                                onValueChange = { minutes = it.take(4) },
                                label = { Text(stringResource(R.string.focus_daily_limit_custom)) },
                                supportingText = { Text(stringResource(R.string.focus_limit_hint)) },
                                isError = limit == null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else Text(stringResource(R.string.focus_work_usage_unavailable))
                        SettingsDivider(insetStart = 0.dp)
                        SwitchRow(stringResource(R.string.focus_distracting), stringResource(R.string.focus_distracting_summary), distracting, { distracting = it })
                        SwitchRow(stringResource(R.string.focus_monochrome), stringResource(R.string.focus_monochrome_summary), monochrome, { monochrome = it })
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = app.profileSerial != null || limit != null,
                        onClick = {
                            vm.closeFocusOptions()
                            vm.setAppFocus(
                                key,
                                original.copy(
                                    pauseSeconds = pause,
                                    dailyLimitMinutes = if (app.profileSerial == null) limit!! else 0,
                                    dailyLaunchLimit = launchLimit,
                                    distracting = distracting,
                                    monochrome = monochrome,
                                ),
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.focus_save)) }
                },
                dismissButton = {
                    TextButton(onClick = vm::closeFocusOptions, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.focus_cancel))
                    }
                },
            )
        }
    }
    if (vm.showUsageExplanation) AlertDialog(
        onDismissRequest = vm::dismissUsageExplanation,
        containerColor = tokens.sheetColorFallback,
        shape = RoundedCornerShape(tokens.settingsCardCorner),
        title = { Text(stringResource(R.string.focus_usage_required)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.focus_usage_explanation))
            }
        },
        confirmButton = {
            TextButton(onClick = vm::openUsageAccessSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.focus_grant_access))
            }
        },
        dismissButton = {
            TextButton(onClick = vm::dismissUsageExplanation, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.focus_not_now))
            }
        },
    )
    val target = vm.pendingFocusLaunch
    if (target != null) {
        if (target.limitReached) {
            FocusLimitSheet(target, vm)
        } else {
            MindfulPauseDialog(target, vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusLimitSheet(target: FocusLaunch, vm: LauncherViewModel) {
    val tokens = LocalStyleTokens.current
    ModalBottomSheet(
        onDismissRequest = vm::honorMindfulPause,
        containerColor = tokens.sheetColorFallback,
        shape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(target.entry, 56.dp, showNotificationDot = false)
            Text(
                stringResource(
                    if (target.launchLimitReached) R.string.focus_launch_limit_reached else R.string.focus_limit_reached,
                    target.entry.label,
                ),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            val contextLine = if (target.launchLimitReached) {
                pluralStringResource(R.plurals.focus_opens_today_context, target.opensToday, target.opensToday)
            } else {
                stringResource(R.string.focus_used_today_context, formatScreenTimeCompact(target.usedMillis))
            }
            Text(
                contextLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = vm::honorMindfulPause,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.focus_stay_focused))
            }
            OutlinedButton(
                onClick = vm::extendFocusLimit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    stringResource(
                        if (target.launchLimitReached) R.string.focus_three_more_opens else R.string.focus_five_more,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MindfulPauseDialog(target: FocusLaunch, vm: LauncherViewModel) {
    val tokens = LocalStyleTokens.current
    val reduceMotion = LocalReduceMotion.current
    val totalMillis = (target.pauseSeconds * 1000L).coerceAtLeast(1000L)
    var remainingMillis by remember(target) { mutableLongStateOf(totalMillis) }
    val seconds = ((remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(0)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(target, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val left = (target.pauseEndsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                remainingMillis = left
                if (left == 0L) {
                    if (!target.strictPause) {
                        vm.completeMindfulLaunch()
                    }
                    break
                }
                delay(100)
            }
        }
    }

    val progressTarget = (1f - remainingMillis.toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(if (reduceMotion) 0 else 150),
        label = "pause-progress",
    )
    val breatheScale = if (reduceMotion) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "breathe")
        infinite.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe-scale",
        ).value
    }

    Dialog(onDismissRequest = vm::honorMindfulPause, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(tokens.sheetColorFallback)
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Serene breathing halo + circular progress ring around the app icon.
            Box(Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(144.dp)
                        .graphicsLayer {
                            scaleX = breatheScale
                            scaleY = breatheScale
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)),
                )
                CircularProgressIndicator(
                    progress = { smoothProgress },
                    modifier = Modifier.size(136.dp),
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    color = MaterialTheme.colorScheme.primary,
                )
                AppIcon(target.entry, 56.dp, showNotificationDot = false)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(if (target.mindfulPrompt) R.string.focus_mindful_question else R.string.focus_breathe),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    target.entry.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (target.mindfulPrompt && target.opensToday > 0) {
                    Text(
                        pluralStringResource(R.plurals.focus_opens_today_context, target.opensToday, target.opensToday),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                if (seconds > 0) stringResource(R.string.focus_seconds, seconds) else stringResource(R.string.focus_ready),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Light,
                color = tokens.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )

            Spacer(Modifier.height(8.dp))

            // Primary action is the calm choice ("Not now"); opening anyway is secondary (and locked during strict pause).
            Button(
                onClick = vm::honorMindfulPause,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text(stringResource(R.string.focus_not_now))
            }
            val canOpen = !target.strictPause || seconds == 0
            TextButton(
                onClick = vm::completeMindfulLaunch,
                enabled = canOpen,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    if (canOpen) stringResource(R.string.focus_open_anyway)
                    else stringResource(R.string.focus_wait_seconds, seconds),
                )
            }
        }
    }
}
