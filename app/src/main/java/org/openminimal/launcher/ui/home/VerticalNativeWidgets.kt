package org.openminimal.launcher.ui.home

import android.Manifest
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.FocusPolicy
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.MediaCardRules
import org.openminimal.launcher.data.NativeWidgetData
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberActiveMedia
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.LauncherViewModel
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.UiState
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.MicIcon
import org.openminimal.launcher.ui.components.rememberMinuteClock
import org.openminimal.launcher.ui.components.rememberVoiceSearch
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.SurfaceToken
import org.openminimal.launcher.ui.theme.homeSurface
import org.openminimal.launcher.ui.widgets.WidgetController
import org.openminimal.launcher.ui.widgets.queryUpcomingCalendarEvents
import org.openminimal.launcher.ui.widgets.rememberAtAGlanceInfo
import org.openminimal.launcher.widget.CalendarEventInfo
import org.openminimal.launcher.widget.InternalWidget
import org.openminimal.launcher.widget.WidgetItem

/** Renders one of OpenMinimal's native List-mode widget cards inside [VerticalWidgetArea]. */
@Composable
internal fun NativeVerticalWidget(
    kind: InternalWidget,
    item: WidgetItem,
    state: UiState,
    vm: LauncherViewModel,
    controller: WidgetController,
    onOpenSearch: () -> Unit,
) {
    val haptics = LocalLauncherHaptics.current
    val id = item.placement.appWidgetId
    val spanY = org.openminimal.launcher.widget.VerticalWidgets.clampHomeSpan(item.placement.rect.spanY, item.sizing, kind)
    val onLongPress: () -> Unit = {
        if (!controller.editing) {
            if (!controller.layoutLocked) haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
            controller.select(id)
        }
    }
    when (kind) {
        InternalWidget.AT_A_GLANCE -> NativeAtAGlanceCard(state, vm, onLongPress)
        InternalWidget.AGENDA -> NativeAgendaCard(spanY, vm, onLongPress)
        InternalWidget.MEDIA_PLAYER -> NativeMediaPlayerCard(spanY, state, vm, onLongPress)
        InternalWidget.AI_HUB -> NativeAiHubCard(spanY, state, vm, onOpenSearch, onLongPress)
        InternalWidget.SCREEN_TIME -> NativeScreenTimeCard(spanY, state, vm, onLongPress)
    }
}

private data class NativeCardColors(
    val surface: SurfaceToken,
    val content: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val chipContainer: Color,
)

@Composable
private fun rememberNativeCardColors(): NativeCardColors {
    val tokens = LocalStyleTokens.current
    val cs = tokens.colorScheme
    // Each LauncherStyle has its own distinct card identity so switching Minimal / Android / Glass / Vivid
    // transforms the home screen immediately, even when Search Bar surface is customized separately.
    val surface = when {
        tokens.contrastBoost -> SurfaceToken(
            container = cs.surface,
            content = cs.onSurface,
            border = cs.outline,
            corner = tokens.containerCorner.coerceIn(10.dp, 24.dp),
            onWallpaper = false,
        )
        tokens.style == LauncherStyle.MINIMAL -> SurfaceToken(
            container = Color.Transparent,
            content = tokens.onWallpaper,
            border = tokens.onWallpaper.copy(alpha = 0.24f),
            corner = 8.dp,
            onWallpaper = true,
        )
        tokens.style == LauncherStyle.ANDROID -> SurfaceToken(
            container = cs.surfaceContainerHigh.copy(alpha = if (tokens.opaque) 1f else 0.88f),
            content = cs.onSurface,
            border = null,
            corner = 24.dp,
            onWallpaper = false,
        )
        tokens.style == LauncherStyle.GLASS -> SurfaceToken(
            // This card contains multi-line text. Match text to its tint, even on an opposite-tone wallpaper.
            container = if (tokens.opaque) tokens.container else cs.surface.copy(alpha = 0.80f),
            content = cs.onSurface,
            border = tokens.containerBorder,
            corner = 24.dp,
            onWallpaper = false,
        )
        else -> SurfaceToken( // VIVID
            container = tokens.highlightCardContainer,
            content = tokens.onHighlightCard,
            border = tokens.highlightCardBorder,
            corner = 22.dp,
            onWallpaper = false,
        )
    }
    val content = surface.content
    val muted = content.copy(alpha = if (tokens.contrastBoost) 0.88f else 0.72f)
    val accent = when (tokens.style) {
        LauncherStyle.MINIMAL -> content
        LauncherStyle.ANDROID -> cs.primary
        LauncherStyle.GLASS -> if (tokens.dark && !tokens.opaque) Color(0xFFB6D8FF) else cs.primary
        LauncherStyle.VIVID -> cs.primary
    }
    val onAccent = when {
        accent == cs.primary -> cs.onPrimary
        accent.luminance() > 0.5f -> Color(0xFF111114)
        else -> Color.White
    }
    val chipContainer = when (tokens.style) {
        LauncherStyle.MINIMAL -> content.copy(alpha = 0.10f)
        LauncherStyle.ANDROID -> cs.secondaryContainer.copy(alpha = 0.85f)
        LauncherStyle.GLASS -> Color.White.copy(alpha = if (tokens.dark) 0.16f else 0.55f)
        LauncherStyle.VIVID -> cs.surface.copy(alpha = 0.35f)
    }
    return NativeCardColors(surface, content, muted, accent, onAccent, chipContainer)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NativeCardShell(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: () -> Unit,
    content: @Composable (NativeCardColors) -> Unit,
) {
    val colors = rememberNativeCardColors()
    Box(
        modifier
            .fillMaxSize()
            .homeSurface(colors.surface, corner = colors.surface.corner)
            .combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp),
    ) {
        content(colors)
    }
}

@Composable
private fun NativeChip(
    label: String,
    colors: NativeCardColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val bg = if (highlighted) colors.accent else colors.chipContainer
    val fg = if (highlighted) colors.onAccent else colors.content
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(
            label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// region 1. Native At a Glance (Vertical)

@Composable
private fun NativeAtAGlanceCard(state: UiState, vm: LauncherViewModel, onLongPress: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val launch = rememberLaunchAnchor()
    val info = rememberAtAGlanceInfo(state.settings.atAGlance, vm.hasCalendarPermission)
    NativeCardShell(
        onClick = { if (state.settings.atAGlance.tapOpensCalendar) vm.openCalendar(launch.capture()) },
        onLongClick = onLongPress,
        modifier = launch.targetModifier,
    ) { colors ->
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                info.dateText,
                color = colors.content,
                fontFamily = tokens.fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = launch.contentModifier,
            )
            val sub = buildList {
                info.event?.let { ev ->
                    add(
                        if (ev.inProgress) stringResource(R.string.widget_at_a_glance_event_now, ev.title)
                        else stringResource(R.string.widget_at_a_glance_event, ev.title, ev.timeText),
                    )
                }
                info.alarmText?.let { add(stringResource(R.string.widget_at_a_glance_alarm, it)) }
                info.battery?.let {
                    add(
                        stringResource(
                            if (it.charging) R.string.widget_at_a_glance_charging else R.string.widget_at_a_glance_battery_low,
                            it.percent,
                        ),
                    )
                }
            }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    color = colors.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

// endregion

// region 2. Native Calendar & Agenda

@Composable
private fun NativeAgendaCard(spanY: Int, vm: LauncherViewModel, onLongPress: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val tokens = LocalStyleTokens.current
    val launch = rememberLaunchAnchor()
    val hasCalendarPermission = vm.hasCalendarPermission
    val requestCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refreshCalendarPermission()
        if (!granted) Toast.makeText(context, R.string.widget_native_agenda_permission_needed, Toast.LENGTH_SHORT).show()
    }

    var revision by remember { mutableLongStateOf(0L) }
    var events by remember { mutableStateOf<List<CalendarEventInfo>>(emptyList()) }
    DisposableEffect(context, hasCalendarPermission) {
        if (!hasCalendarPermission) {
            onDispose { }
        } else {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { revision++ }
            }
            val registered = runCatching {
                context.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
            }.isSuccess
            onDispose {
                if (registered) runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }
    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }
    LaunchedEffect(context, hasCalendarPermission, revision) {
        events = if (hasCalendarPermission) {
            withContext(Dispatchers.IO) {
                queryUpcomingCalendarEvents(
                    context = context,
                    now = System.currentTimeMillis(),
                    lookaheadMillis = 48 * 60 * 60 * 1000L,
                    includeAllDay = true,
                )
            }
        } else emptyList()
    }

    val now = rememberMinuteClock()
    val todayDate = remember(now) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate() }
    val dayNumber = remember(now, locale) { SimpleDateFormat("d", locale).format(Date(now)) }
    val dayHeader = remember(now, locale, hasCalendarPermission) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (hasCalendarPermission) "EEEEMMMMd" else "EEEMMMd"), locale).format(Date(now))
    }
    val timeFormatter = remember(context, locale) {
        val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
    val maxEvents = if (spanY <= 2) 2 else 3
    val eventTimeLabel: @Composable (CalendarEventInfo) -> String = { ev ->
        val raw = timeFormatter.format(Date(ev.startMillis))
        val evDate = Instant.ofEpochMilli(ev.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        when {
            ev.allDay -> stringResource(R.string.widget_native_agenda_all_day)
            now in ev.startMillis until ev.endMillis -> stringResource(R.string.widget_native_agenda_now)
            evDate.isAfter(todayDate) -> stringResource(R.string.widget_native_agenda_tomorrow, raw)
            else -> raw
        }
    }

    NativeCardShell(
        modifier = launch.targetModifier,
        compact = spanY <= 1,
        onClick = { vm.openCalendar(launch.capture()) },
        onLongClick = onLongPress,
    ) { colors ->
        if (spanY <= 1) {
            val nextEvent = if (hasCalendarPermission) events.firstOrNull() else null
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dayNumber,
                        color = colors.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFamily = tokens.fontFamily,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        nextEvent?.title ?: dayHeader,
                        color = colors.content,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = launch.contentModifier,
                    )
                    Text(
                        when {
                            !hasCalendarPermission -> stringResource(R.string.widget_native_agenda_permission_needed)
                            nextEvent != null -> dayHeader
                            else -> stringResource(R.string.widget_native_agenda_empty)
                        },
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!hasCalendarPermission) {
                    NativeChip(
                        label = stringResource(R.string.widget_native_agenda_enable),
                        colors = colors,
                        onClick = { requestCalendar.launch(Manifest.permission.READ_CALENDAR) },
                    )
                } else if (nextEvent != null) {
                    val eventLaunch = rememberLaunchAnchor()
                    NativeChip(
                        label = eventTimeLabel(nextEvent),
                        colors = colors,
                        onClick = {
                            vm.openCalendarEvent(nextEvent.eventId, nextEvent.startMillis, nextEvent.endMillis, eventLaunch.capture())
                        },
                        modifier = eventLaunch.targetModifier,
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            dayNumber,
                            color = colors.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            fontFamily = tokens.fontFamily,
                        )
                    }
                    Text(
                        dayHeader,
                        color = colors.content,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).then(launch.contentModifier),
                    )
                    if (!hasCalendarPermission) {
                        NativeChip(
                            label = stringResource(R.string.widget_native_agenda_enable),
                            colors = colors,
                            onClick = { requestCalendar.launch(Manifest.permission.READ_CALENDAR) },
                        )
                    }
                }

                if (!hasCalendarPermission) {
                    Text(
                        stringResource(R.string.widget_native_agenda_permission_hint),
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (events.isEmpty()) {
                    Text(
                        stringResource(R.string.widget_native_agenda_empty),
                        color = colors.muted,
                        fontSize = 13.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        events.take(maxEvents).forEach { ev ->
                            androidx.compose.runtime.key(ev.eventId, ev.startMillis) {
                                val eventLaunch = rememberLaunchAnchor()
                                val timeLabel = eventTimeLabel(ev)
                                Row(
                                    eventLaunch.targetModifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.chipContainer.copy(alpha = 0.65f))
                                        .clickable(role = Role.Button) {
                                            vm.openCalendarEvent(ev.eventId, ev.startMillis, ev.endMillis, eventLaunch.capture())
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .width(3.dp)
                                            .height(16.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                    )
                                    Text(
                                        ev.title,
                                        color = colors.content,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = tokens.fontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).then(eventLaunch.contentModifier),
                                    )
                                    Text(
                                        timeLabel,
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = tokens.fontFamily,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// endregion

// region 3. Native Media & Music Player

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeMediaPlayerCard(
    spanY: Int,
    state: UiState,
    vm: LauncherViewModel,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val hasAccess = vm.hasNotificationAccess
    val media by rememberActiveMedia(hasAccess)
    val minuteNow = rememberMinuteClock()
    val hidden = org.openminimal.launcher.ui.widgets.LocalMediaCardEnvironment.current?.hiddenPlayers.orEmpty()
    val active = media?.takeUnless { m ->
        m.info.packageName in hidden || state.focusActive && MediaCardRules.hiddenByFocus(state.settings.focus, m.info.packageName, minuteNow)
    }
    val playingApp = remember(state.apps, active?.info?.packageName) {
        active?.info?.packageName?.let { pkg -> state.apps.firstOrNull { it.packageName == pkg && it.profileSerial == null } }
    }
    val musicApps = remember(state.apps) { NativeWidgetData.discoverMusicApps(state.apps, limit = 4) }
    val launch = rememberLaunchAnchor()

    NativeCardShell(
        modifier = launch.targetModifier,
        compact = spanY <= 1,
        onClick = {
            if (active != null) {
                if (!vm.openMedia(active, launch.capture())) {
                    Toast.makeText(context, R.string.error_cannot_open_app, Toast.LENGTH_SHORT).show()
                }
            } else if (musicApps.isNotEmpty()) {
                vm.launch(musicApps.first(), launch.capture())
            } else if (!hasAccess) {
                vm.openNotificationAccessSettings()
            }
        },
        onLongClick = onLongPress,
    ) { colors ->
        if (active != null) {
            val info = active.info
            Column(Modifier.fillMaxSize(), verticalArrangement = if (spanY <= 1) Arrangement.Center else Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(if (spanY <= 1) 42.dp else 52.dp).then(launch.contentModifier), contentAlignment = Alignment.Center) {
                        val art = active.art
                        if (art != null) {
                            Image(
                                bitmap = art,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            )
                            if (playingApp != null) {
                                AppIcon(playingApp, 18.dp, Modifier.align(Alignment.BottomEnd), showNotificationDot = false)
                            }
                        } else if (playingApp != null) {
                            AppIcon(playingApp, if (spanY <= 1) 42.dp else 52.dp, showNotificationDot = false)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            info.title,
                            color = colors.content,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = tokens.fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        info.artist?.let {
                            Text(
                                it,
                                color = colors.muted,
                                fontSize = 13.sp,
                                fontFamily = tokens.fontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (spanY <= 1 && info.canPlayPause) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { active.playPause() }, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    if (info.playing) MediaIcons.Pause else MediaIcons.Play,
                                    contentDescription = stringResource(if (info.playing) R.string.media_card_pause else R.string.media_card_play),
                                    tint = colors.content,
                                )
                            }
                            if (info.canNext) {
                                IconButton(onClick = { active.next() }, modifier = Modifier.size(38.dp)) {
                                    Icon(MediaIcons.Next, contentDescription = stringResource(R.string.media_card_next), tint = colors.content)
                                }
                            }
                        }
                    }
                }
                if (spanY >= 2) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            playingApp?.label ?: stringResource(R.string.widget_native_media_label),
                            color = colors.muted,
                            fontSize = 12.sp,
                            fontFamily = tokens.fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (info.canPrevious) {
                                IconButton(onClick = { active.previous() }, modifier = Modifier.size(40.dp)) {
                                    Icon(MediaIcons.Previous, contentDescription = stringResource(R.string.media_card_previous), tint = colors.content)
                                }
                            }
                            if (info.canPlayPause) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent.copy(alpha = 0.2f))
                                        .clickable(role = Role.Button) { active.playPause() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (info.playing) MediaIcons.Pause else MediaIcons.Play,
                                        contentDescription = stringResource(if (info.playing) R.string.media_card_pause else R.string.media_card_play),
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            if (info.canNext) {
                                IconButton(onClick = { active.next() }, modifier = Modifier.size(40.dp)) {
                                    Icon(MediaIcons.Next, contentDescription = stringResource(R.string.media_card_next), tint = colors.content)
                                }
                            }
                        }
                    }
                }
            }
        } else if (spanY <= 1) {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.widget_native_media_label),
                        color = colors.content,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                    )
                    Text(
                        stringResource(
                            if (hasAccess) R.string.widget_native_media_idle
                            else R.string.widget_native_media_connect_hint,
                        ),
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!hasAccess) {
                    NativeChip(
                        label = stringResource(R.string.widget_native_media_connect),
                        colors = colors,
                        onClick = vm::openNotificationAccessSettings,
                    )
                } else if (musicApps.isNotEmpty()) {
                    musicApps.take(2).forEach { app ->
                        androidx.compose.runtime.key(app.key) {
                            val appLaunch = rememberLaunchAnchor()
                            NativeChip(
                                label = app.label,
                                colors = colors,
                                onClick = { vm.launch(app, appLaunch.capture()) },
                                modifier = appLaunch.targetModifier,
                                leading = {
                                    AppIcon(app, 18.dp, modifier = appLaunch.contentModifier, showNotificationDot = false)
                                },
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.widget_native_media_label),
                            color = colors.content,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = tokens.fontFamily,
                            maxLines = 1,
                        )
                        Text(
                            stringResource(
                                if (hasAccess) R.string.widget_native_media_idle
                                else R.string.widget_native_media_connect_hint,
                            ),
                            color = colors.muted,
                            fontSize = 12.sp,
                            fontFamily = tokens.fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!hasAccess) {
                        NativeChip(
                            label = stringResource(R.string.widget_native_media_connect),
                            colors = colors,
                            onClick = vm::openNotificationAccessSettings,
                        )
                    }
                }
                if (musicApps.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        musicApps.forEach { app ->
                            androidx.compose.runtime.key(app.key) {
                                val appLaunch = rememberLaunchAnchor()
                                NativeChip(
                                    label = app.label,
                                    colors = colors,
                                    onClick = { vm.launch(app, appLaunch.capture()) },
                                    modifier = appLaunch.targetModifier,
                                    leading = {
                                        AppIcon(app, 18.dp, modifier = appLaunch.contentModifier, showNotificationDot = false)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// endregion

// region 4. Native AI Assistant Hub

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeAiHubCard(
    spanY: Int,
    state: UiState,
    vm: LauncherViewModel,
    onOpenSearch: () -> Unit,
    onLongPress: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val aiApps = remember(state.apps) { NativeWidgetData.discoverAiApps(state.apps, limit = 6) }
    val voice = rememberVoiceSearch(vm::searchByVoice)
    val maxApps = if (spanY <= 1) 2 else if (spanY == 2) 4 else 6

    NativeCardShell(
        compact = spanY <= 1,
        onClick = {
            if (aiApps.isNotEmpty()) vm.launch(aiApps.first())
            else onOpenSearch()
        },
        onLongClick = onLongPress,
    ) { colors ->
        if (spanY <= 1) {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                if (aiApps.isNotEmpty()) {
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        aiApps.take(2).forEach { app ->
                            androidx.compose.runtime.key(app.key) {
                                val appLaunch = rememberLaunchAnchor()
                                NativeChip(
                                    label = app.label,
                                    colors = colors,
                                    onClick = { vm.launch(app, appLaunch.capture()) },
                                    modifier = Modifier.weight(1f, fill = false).then(appLaunch.targetModifier),
                                    leading = {
                                        AppIcon(app, 18.dp, modifier = appLaunch.contentModifier, showNotificationDot = false)
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        stringResource(R.string.widget_native_ai_label),
                        color = colors.content,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (voice != null) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.chipContainer)
                            .clickable(role = Role.Button, onClick = voice),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MicIcon,
                            contentDescription = stringResource(R.string.widget_native_ai_voice),
                            tint = colors.content,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.chipContainer)
                        .clickable(role = Role.Button, onClick = onOpenSearch),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = stringResource(R.string.search_apps),
                        tint = colors.content,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        stringResource(R.string.widget_native_ai_label),
                        color = colors.content,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (voice != null) {
                        NativeChip(
                            label = stringResource(R.string.widget_native_ai_voice),
                            colors = colors,
                            onClick = voice,
                            leading = { Icon(MicIcon, contentDescription = null, tint = colors.content, modifier = Modifier.size(14.dp)) },
                        )
                    }
                    NativeChip(
                        label = stringResource(R.string.search_apps),
                        colors = colors,
                        onClick = onOpenSearch,
                        leading = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.content, modifier = Modifier.size(14.dp)) },
                    )
                }
                if (aiApps.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        aiApps.take(maxApps).forEach { app ->
                            androidx.compose.runtime.key(app.key) {
                                val appLaunch = rememberLaunchAnchor()
                                NativeChip(
                                    label = app.label,
                                    colors = colors,
                                    onClick = { vm.launch(app, appLaunch.capture()) },
                                    modifier = appLaunch.targetModifier,
                                    leading = {
                                        AppIcon(app, 18.dp, modifier = appLaunch.contentModifier, showNotificationDot = false)
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        stringResource(R.string.widget_native_ai_empty),
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// endregion

// region 5. Native Screen Time & Focus Card

@Composable
private fun NativeScreenTimeCard(
    spanY: Int,
    state: UiState,
    vm: LauncherViewModel,
    onLongPress: () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val focus = state.settings.focus
    val focusActive = state.focusActive
    val hasUsage = vm.hasUsageAccess
    val snapshot = vm.usageSnapshot
    val skipsToday = vm.mindfulSkipsToday
    val now = rememberMinuteClock()
    val opensToday = vm.totalOpensToday(now)
    val haptics = LocalLauncherHaptics.current
    val fontScale = LocalDensity.current.fontScale

    LaunchedEffect(hasUsage) {
        if (hasUsage && snapshot == null) vm.refreshUsageGlance()
    }
    LifecycleResumeEffect(hasUsage) {
        if (hasUsage) vm.refreshUsageGlance()
        onPauseOrDispose { }
    }

    val totalMillis = snapshot?.let { FocusPolicy.totalUsedToday(it, now) } ?: 0L
    val goalMinutes = focus.dailyGoalMinutes
    val progress = if (goalMinutes > 0 && hasUsage) {
        (totalMillis.toFloat() / (goalMinutes * FocusPolicy.MINUTE_MILLIS)).coerceIn(0f, 1f)
    } else null
    val overGoal = goalMinutes > 0 && hasUsage && totalMillis > goalMinutes * FocusPolicy.MINUTE_MILLIS

    val maxTopApps = if (fontScale > 1.15f) 2 else 3
    val topApps = remember(snapshot, state.apps, maxTopApps) {
        if (snapshot == null) emptyList()
        else {
            val personal = state.apps.filter { it.profileSerial == null }.associateBy { it.packageName }
            snapshot.packages.entries.asSequence()
            .filter { it.value >= FocusPolicy.MINUTE_MILLIS }
            .sortedByDescending { it.value }
            .mapNotNull { (pkg, ms) ->
                personal[pkg]?.let { it to ms }
            }
            .take(maxTopApps).toList()
        }
    }

    NativeCardShell(
        compact = spanY <= 1,
        onClick = { vm.openSettings(SettingsPage.FOCUS) },
        onLongClick = onLongPress,
    ) { colors ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (hasUsage && snapshot != null) formatScreenTimeCompact(totalMillis)
                        else pluralStringResource(R.plurals.widget_native_screen_time_opens, opensToday, opensToday),
                        color = colors.content,
                        fontSize = if (spanY <= 1) 16.sp else 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                    )
                    val subtitle = when {
                        focusActive -> stringResource(R.string.focus_widget_active)
                        skipsToday > 0 -> pluralStringResource(R.plurals.focus_mindful_skips_badge, skipsToday, skipsToday)
                        goalMinutes > 0 && hasUsage -> stringResource(R.string.focus_daily_goal_of, formatScreenTimeCompact(goalMinutes * FocusPolicy.MINUTE_MILLIS))
                        !hasUsage -> stringResource(R.string.widget_native_screen_time_grant_hint)
                        else -> stringResource(R.string.widget_native_screen_time_label)
                    }
                    Text(
                        subtitle,
                        color = if (focusActive) colors.accent else colors.muted,
                        fontSize = 12.sp,
                        fontFamily = tokens.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NativeChip(
                    label = stringResource(if (focusActive) R.string.focus_turn_off_short else R.string.focus_turn_on_short),
                    colors = colors,
                    highlighted = focusActive,
                    onClick = {
                        haptics.performToggle(!focusActive)
                        vm.toggleFocus()
                    },
                )
            }

            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(if (spanY <= 1) 3.dp else 5.dp).clip(CircleShape),
                    color = if (overGoal) MaterialTheme.colorScheme.error else colors.accent,
                    trackColor = colors.chipContainer,
                )
            }

            if (spanY >= 2) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(15, 30, 60).forEach { mins ->
                        NativeChip(
                            label = stringResource(R.string.focus_quick_minutes, mins),
                            colors = colors,
                            onClick = {
                                haptics.performToggle(true)
                                vm.startQuickFocus(mins)
                            },
                        )
                    }
                    if (!hasUsage) {
                        Spacer(Modifier.weight(1f))
                        NativeChip(
                            label = stringResource(R.string.focus_usage_grant_short),
                            colors = colors,
                            onClick = vm::openUsageAccessSettings,
                        )
                    }
                }
            }

            if (spanY >= 3 && topApps.isNotEmpty()) {
                val maxAppMs = topApps.first().second.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    topApps.forEach { (app, ms) ->
                        androidx.compose.runtime.key(app.key) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppIcon(app, 18.dp, showNotificationDot = false)
                                Text(
                                    app.label,
                                    color = colors.content,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier
                                        .width(56.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colors.chipContainer),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth((ms.toFloat() / maxAppMs).coerceIn(0.08f, 1f))
                                            .background(colors.accent, CircleShape),
                                    )
                                }
                                Text(
                                    formatScreenTimeCompact(ms),
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun formatScreenTimeCompact(millis: Long): String {
    val totalMinutes = (millis / FocusPolicy.MINUTE_MILLIS).toInt().coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> stringResource(R.string.focus_duration_hm, hours, minutes)
        hours > 0 -> stringResource(R.string.focus_duration_h, hours)
        else -> stringResource(R.string.focus_duration_m, minutes)
    }
}

// endregion

// region Picker Previews for all InternalWidgets

/** Crisp Compose preview drawn inside [org.openminimal.launcher.ui.widgets.WidgetPicker] for built-in widgets. */
@Composable
internal fun InternalWidgetPreview(kind: InternalWidget, modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    val cs = tokens.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.onContainer.copy(alpha = 0.06f), shape)
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.4f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        when (kind) {
            InternalWidget.AT_A_GLANCE -> {
                val info = rememberAtAGlanceInfo()
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(info.dateText, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = tokens.onContainer, maxLines = 1)
                    Text(stringResource(R.string.widget_at_a_glance_description), fontSize = 12.sp, color = tokens.onContainer.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            InternalWidget.AGENDA -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(cs.primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("14", color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(stringResource(R.string.widget_native_agenda_label), color = tokens.onContainer, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(tokens.onContainer.copy(alpha = 0.06f)).padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.widget_native_agenda_preview_event), color = tokens.onContainer, fontSize = 12.sp)
                        Text("15:00", color = tokens.onContainer.copy(alpha = 0.65f), fontSize = 11.sp)
                    }
                }
            }
            InternalWidget.MEDIA_PLAYER -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(cs.primary.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Icon(MediaIcons.Play, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.widget_native_media_label), color = tokens.onContainer, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(stringResource(R.string.widget_native_media_preview_sub), color = tokens.onContainer.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            InternalWidget.AI_HUB -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.widget_native_ai_label), color = tokens.onContainer, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ChatGPT", "Gemini", "Claude").forEach { name ->
                            Text(
                                name,
                                color = tokens.onContainer,
                                fontSize = 11.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tokens.onContainer.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
            InternalWidget.SCREEN_TIME -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("1h 24m", color = tokens.onContainer, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(stringResource(R.string.widget_native_screen_time_label), color = tokens.onContainer.copy(alpha = 0.65f), fontSize = 12.sp)
                        }
                        Text(
                            stringResource(R.string.focus_turn_on_short),
                            color = cs.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(cs.primary.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { 0.45f },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = cs.primary,
                        trackColor = tokens.onContainer.copy(alpha = 0.1f),
                    )
                }
            }
        }
    }
}

// endregion
