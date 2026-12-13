package org.openminimal.launcher.ui.widgets

import android.Manifest
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openminimal.launcher.R
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.widget.AtAGlanceFormat
import org.openminimal.launcher.widget.AtAGlanceInfo
import org.openminimal.launcher.widget.AtAGlanceSettings
import org.openminimal.launcher.widget.BatteryInfo
import org.openminimal.launcher.widget.CalendarEventInfo

private val glanceDateStyle = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal)

/**
 * Today's date, plus optional upcoming calendar event, alarm, or battery update. Everything comes
 * from the device clock, local calendar (only when opted in), and system broadcasts, offline.
 *
 * It follows the same touch protocol as a hosted widget: tap opens the calendar (when enabled),
 * a long press lifts it for drag and drop, and releasing without moving enters resize/settings mode.
 */
@Composable
internal fun AtAGlanceWidget(
    id: Int,
    controller: WidgetController,
    startPadding: Dp,
    settings: AtAGlanceSettings = AtAGlanceSettings(),
    hasCalendarPermission: Boolean = false,
    onOpenCalendar: (AppLaunchSource?) -> Unit,
) {
    val launch = rememberLaunchAnchor()
    val openCalendar = { if (settings.tapOpensCalendar) onOpenCalendar(launch.capture()) }
    val info = rememberAtAGlanceInfo(settings, hasCalendarPermission)
    val media = rememberGlanceMedia(settings)
    val tokens = LocalStyleTokens.current
    val colour = tokens.onWallpaper
    val date = wallpaperTextStyle(glanceDateStyle, colour)
    val detail = wallpaperTextStyle(
        TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontFamily = tokens.fontFamily),
        colour.copy(alpha = if (tokens.contrastBoost) 1f else 0.9f),
    )
    val calendarLabel = stringResource(R.string.widget_at_a_glance_open_calendar)
    Box(
        Modifier
            .fillMaxSize()
            .then(launch.targetModifier)
            .let { mod ->
                if (settings.tapOpensCalendar) {
                    // With media on, the line and button must stay separate nodes, so only the date and details merge.
                    mod.semantics(mergeDescendants = media == null) {
                        role = Role.Button
                        onClick(label = calendarLabel) { openCalendar(); true }
                    }
                } else {
                    mod
                }
            }
            .widgetTouch(
                onTap = openCalendar,
                controller = controller,
                id = id,
            ),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(start = startPadding, end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            // A one-row widget has no room for a third line, so the media line takes the details' place there
            // (Pixel swaps its Smartspace cards the same way); a taller one shows both.
            val roomForMediaLine = maxHeight >= MEDIA_LINE_MIN_HEIGHT
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f, fill = false).wallpaperLabelPill(horizontalPadding = 10.dp, verticalPadding = 4.dp, corner = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(info.dateText, style = date, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = launch.contentModifier)
                    val details = glanceDetails(info)
                    if (details.isNotEmpty() && (media == null || roomForMediaLine)) {
                        Text(details, style = detail, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    media?.let { GlanceMediaLine(it, detail) }
                }
                media?.takeIf { it.info.canPlayPause }?.let { GlanceMediaButton(it, colour) }
            }
        }
    }
}

private val MEDIA_LINE_MIN_HEIGHT = 104.dp

@Composable
private fun glanceDetails(info: AtAGlanceInfo): String {
    val parts = buildList {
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
    }
    return parts.joinToString(" · ")
}

/** Live glance info; re-read on date, time zone, locale, alarm, battery, and (opt-in) calendar changes. */
@Composable
internal fun rememberAtAGlanceInfo(
    settings: AtAGlanceSettings = AtAGlanceSettings(),
    hasCalendarPermission: Boolean = false,
): AtAGlanceInfo {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var tick by remember { mutableLongStateOf(0L) }
    var calendarRevision by remember { mutableLongStateOf(0L) }
    var battery by remember { mutableStateOf<BatteryInfo?>(null) }
    var events by remember { mutableStateOf<List<CalendarEventInfo>>(emptyList()) }

    DisposableEffect(context, settings.showBattery, settings.showAlarm) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) battery = readBattery(intent) else tick++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            if (settings.showAlarm) addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            if (settings.showBattery) addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        // The battery broadcast is sticky, so registering also delivers the current level when enabled.
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        battery = if (settings.showBattery) sticky?.let(::readBattery) else null
        onDispose { context.unregisterReceiver(receiver) }
    }

    val calendarActive = settings.showCalendarEvents && hasCalendarPermission
    DisposableEffect(context, calendarActive) {
        if (!calendarActive) {
            onDispose { }
        } else {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    calendarRevision++
                }
            }
            val registered = runCatching {
                context.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
            }.isSuccess
            onDispose {
                if (registered) runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    // A resume after midnight changes the date without a broadcast reaching a paused process.
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }

    val now = remember(tick) { System.currentTimeMillis() }
    val alarm = remember(tick, settings.showAlarm) {
        if (!settings.showAlarm) null
        else (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock?.triggerTime
    }

    LaunchedEffect(context, calendarActive, tick, calendarRevision) {
        events = if (calendarActive) {
            withContext(Dispatchers.IO) { queryUpcomingCalendarEvents(context, now) }
        } else {
            emptyList()
        }
    }

    val zone = TimeZone.getDefault()
    LaunchedEffect(now, alarm, events, settings, calendarActive, zone.id) {
        val waitMillis = AtAGlanceFormat.millisUntilNextUpdate(
            now = now,
            nextAlarmMillis = alarm,
            events = events,
            settings = settings,
            hasCalendarPermission = calendarActive,
            zone = zone,
        )
        delay(waitMillis)
        tick++
    }

    return remember(now, alarm, battery, locale, zone.id, settings, events, calendarActive) {
        AtAGlanceFormat.info(
            now = now,
            nextAlarmMillis = alarm,
            battery = battery,
            locale = locale,
            zone = zone,
            is24Hour = DateFormat.is24HourFormat(context),
            patternFor = { l, skeleton -> DateFormat.getBestDateTimePattern(l, skeleton) },
            settings = settings,
            events = events,
            hasCalendarPermission = calendarActive,
        )
    }
}

/**
 * Queries timed, non-declined, visible calendar instances within [AtAGlanceFormat.EVENT_LOOKAHEAD_MILLIS]
 * (plus slightly beyond so the next-update timer knows when the next event enters the window).
 */
internal fun queryUpcomingCalendarEvents(
    context: Context,
    now: Long,
    lookaheadMillis: Long = AtAGlanceFormat.EVENT_LOOKAHEAD_MILLIS + CALENDAR_PREFETCH_BUFFER_MILLIS,
    includeAllDay: Boolean = false,
): List<CalendarEventInfo> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val lookaheadEnd = now + lookaheadMillis
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
        ContentUris.appendId(this, now)
        ContentUris.appendId(this, lookaheadEnd)
    }.build()
    val projection = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
    )
    val allDayClause = if (includeAllDay) "" else "${CalendarContract.Instances.ALL_DAY} = 0 AND "
    val selection = "${CalendarContract.Instances.VISIBLE} = 1 AND " +
        allDayClause +
        "${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"
    return runCatching {
        buildList {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                while (cursor.moveToNext() && size < MAX_QUERIED_EVENTS) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else ""
                    val begin = if (beginIdx >= 0) cursor.getLong(beginIdx) else 0L
                    val end = if (endIdx >= 0) cursor.getLong(endIdx) else 0L
                    val allDay = allDayIdx >= 0 && cursor.getInt(allDayIdx) != 0
                    if (title.isNotBlank() && (allDay || end > now)) {
                        val eventId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getLong(idIdx) else null
                        add(CalendarEventInfo(title = title, startMillis = begin, endMillis = end, allDay = allDay, eventId = eventId))
                    }
                }
            }
        }
    }.getOrDefault(emptyList())
}

private const val CALENDAR_PREFETCH_BUFFER_MILLIS = 6 * 60 * 60 * 1000L
private const val MAX_QUERIED_EVENTS = 12

private fun readBattery(intent: Intent): BatteryInfo? {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
    return BatteryInfo.from(level, scale, charging)
}

/**
 * Tap, long-press lift, drag and release for a Compose-drawn widget, speaking the same
 * [WidgetController] protocol as the hosted widget view. Plain movement before the hold is left alone
 * so home swipes and page scrolling keep working.
 */
internal fun Modifier.widgetTouch(onTap: () -> Unit, controller: WidgetController, id: Int): Modifier =
    widgetCardTouch(
        key = id,
        controller = controller,
        onTap = onTap,
        onLift = { finger, center -> controller.liftWidget(id, finger, center, null) },
        onDragStart = { finger -> controller.startDraggingWidget(id, finger) },
        onDragMove = { finger -> controller.moveDraggedWidget(id, finger) },
        onDragDrop = { finger ->
            controller.moveDraggedWidget(id, finger)
            controller.dropDraggedWidget(id)
        },
        onDragCancel = { controller.cancelDrag() },
        onReleaseWithoutMove = { controller.releaseWithoutMoving(id) },
    )

/**
 * Shared tap / long-press-drag gesture recognizer for Compose-drawn widget surfaces (internal
 * widgets, unavailable fallbacks, and restored widget placeholders).
 */
internal fun Modifier.widgetCardTouch(
    key: Any,
    controller: WidgetController,
    onTap: () -> Unit,
    onLift: (fingerWindow: Offset, centerWindow: Offset) -> Unit,
    onDragStart: (fingerWindow: Offset) -> Unit,
    onDragMove: (fingerWindow: Offset) -> Unit,
    onDragDrop: (fingerWindow: Offset) -> Unit,
    onDragCancel: () -> Unit,
    onReleaseWithoutMove: () -> Unit,
): Modifier = composed {
    val haptics = LocalLauncherHaptics.current
    val tap by rememberUpdatedState(onTap)
    val lift by rememberUpdatedState(onLift)
    val dragStart by rememberUpdatedState(onDragStart)
    val dragMove by rememberUpdatedState(onDragMove)
    val dragDrop by rememberUpdatedState(onDragDrop)
    val dragCancel by rememberUpdatedState(onDragCancel)
    val releaseWithoutMove by rememberUpdatedState(onReleaseWithoutMove)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    this
        .onPlaced { coordinates = it }
        .pointerInput(controller, key) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (controller.editing || controller.dragging) return@awaitEachGesture
                down.consume()
                val endedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.singleOrNull { it.id == down.id }
                        if (change == null || event.changes.size > 1 || change.isConsumed) break
                        if (!change.pressed) {
                            // An ancestor may consume this lift later in the Main pass.
                            val liftEvent = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull { it.id == down.id }
                            if (liftEvent.consumeWidgetRelease()) tap()
                            break
                        }
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) break
                    }
                    true
                }
                if (endedBeforeHold == true) return@awaitEachGesture
                if (!controller.layoutLocked) haptics.perform(LauncherHaptic.LONG_PRESS_LIFT)
                fun window(p: Offset): Offset = coordinates?.takeIf { it.isAttached }?.localToWindow(p) ?: p
                val size = coordinates?.size
                val center = size?.let { window(Offset(it.width / 2f, it.height / 2f)) } ?: window(down.position)
                lift(window(down.position), center)
                var dragging = false
                var released = false
                var lastWindow = window(down.position)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull { it.id == down.id }
                        if (change == null || event.changes.size > 1) break
                        if (!change.pressed) {
                            released = change.consumeWidgetRelease()
                            if (released && dragging) lastWindow = window(change.position)
                            break
                        }
                        if (change.isConsumed) break
                        change.consume()
                        if (dragging) {
                            lastWindow = window(change.position)
                            dragMove(lastWindow)
                        } else if ((change.position - down.position).getDistance() >= viewConfiguration.touchSlop) {
                            dragging = true
                            lastWindow = window(change.position)
                            dragStart(lastWindow)
                        }
                    }
                } finally {
                    when {
                        !released -> dragCancel()
                        dragging -> dragDrop(lastWindow)
                        else -> releaseWithoutMove()
                    }
                }
            }
        }
}

/** Compose delivers system cancellation as a consumed lift. Only claim an ordinary release. */
internal fun PointerInputChange?.consumeWidgetRelease(): Boolean {
    if (this == null || !changedToUp()) return false
    consume()
    return true
}

/** What the picker shows for At a Glance: today's date as it will appear on the home screen. */
@Composable
internal fun AtAGlancePreview(modifier: Modifier = Modifier) {
    val tokens = LocalStyleTokens.current
    val info = rememberAtAGlanceInfo()
    Box(
        modifier
            .fillMaxWidth()
            .background(tokens.onContainer.copy(alpha = 0.06f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(
            info.dateText,
            style = glanceDateStyle.copy(fontFamily = tokens.fontFamily, color = tokens.onContainer),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
