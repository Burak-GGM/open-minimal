package org.openminimal.launcher.ui.home

import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ClockPatterns
import org.openminimal.launcher.data.ClockSize
import org.openminimal.launcher.data.VerticalClockSettings
import org.openminimal.launcher.data.VerticalTextAlignment
import org.openminimal.launcher.system.AppLaunchSource
import org.openminimal.launcher.system.rememberLaunchAnchor
import org.openminimal.launcher.ui.components.wallpaperLabelPill
import org.openminimal.launcher.ui.components.wallpaperTextStyle
import org.openminimal.launcher.ui.components.LocalReduceMotion
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.StyleTokens
import org.openminimal.launcher.ui.widgets.rememberAtAGlanceInfo
import org.openminimal.launcher.widget.VerticalGlance
import org.openminimal.launcher.widget.VerticalGlanceLine

/**
 * Time, date and (opt-in) glance lines at the top of the Vertical List home, start-aligned with the list.
 * Niagara-style, each line is its own tap target: the time opens the clock app, the date opens the
 * calendar, the next event opens that event, and the next alarm opens the alarms. Long-press anywhere on
 * the time or date opens the Customize sheet, and with [VerticalClockSettings.collapsible] a small chevron
 * folds it into one line. It reads the time once per minute (or second) and only while the launcher is
 * visible.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VerticalClockHeader(
    clock: VerticalClockSettings,
    hasCalendarPermission: Boolean,
    onOpenClock: (AppLaunchSource?) -> Unit,
    onOpenCalendar: (AppLaunchSource?) -> Unit,
    onOpenEvent: (VerticalGlanceLine.Event, AppLaunchSource?) -> Unit,
    onOpenAlarm: (AppLaunchSource?) -> Unit,
    onCustomize: () -> Unit,
    onToggleCollapsed: () -> Unit,
    modifier: Modifier = Modifier,
    textAlignment: VerticalTextAlignment = VerticalTextAlignment.START,
) {
    val tokens = LocalStyleTokens.current
    val collapsed = clock.effectivelyCollapsed
    val now = rememberClockNow(clock.showSeconds && !collapsed)
    val text = verticalClockText(clock, now)
    val clockLaunch = rememberLaunchAnchor()
    val calendarLaunch = rememberLaunchAnchor()

    val color = tokens.onWallpaper
    val openLabel = stringResource(R.string.clock_open_action)
    val openCalendarLabel = stringResource(R.string.widget_at_a_glance_open_calendar)
    val customizeLabel = stringResource(R.string.inplace_action_customize_clock)
    val toggleLabel = stringResource(if (collapsed) R.string.clock_expand else R.string.clock_collapse)
    val size: ClockSize = clock.size
    val fontScale = LocalDensity.current.fontScale
    val timeSp = ClockScaling.timeSp(size.timeSp, fontScale)
    val resize = if (LocalReduceMotion.current) Modifier else Modifier.animateContentSize(tween(180))
    val secondaryAlpha = if (tokens.contrastBoost) 1f else 0.85f
    val dateStyle = wallpaperTextStyle(
        TextStyle(fontSize = size.dateSp.sp, fontWeight = tokens.labelWeight, fontFamily = tokens.fontFamily),
        color.copy(alpha = secondaryAlpha),
    )

    val horizontalAlign = textAlignment.horizontalAlignment()
    val textAlign = textAlignment.textAlign()
    val endPadding = if (clock.collapsible) 4.dp else NiagaraMetrics.RowStart

    Row(
        modifier.fillMaxWidth().then(resize).padding(start = NiagaraMetrics.RowStart, end = endPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .padding(vertical = if (collapsed) 4.dp else 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = horizontalAlign,
        ) {
            Column(
                Modifier.wallpaperLabelPill(horizontalPadding = 10.dp, verticalPadding = 4.dp, corner = 12.dp),
                horizontalAlignment = horizontalAlign,
            ) {
                if (collapsed) {
                    // One calm line: the date (a calendar target), or the time when the date is switched off.
                    val dateShown = text.date != null
                    Text(
                        text = text.date ?: text.timeWithMarker,
                        style = wallpaperTextStyle(
                            TextStyle(fontSize = 16.sp, fontWeight = tokens.clockWeight, fontFamily = tokens.fontFamily),
                            color,
                        ),
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = (if (dateShown) calendarLaunch else clockLaunch).let { anchor ->
                            Modifier
                                .heightIn(min = 40.dp)
                                .then(anchor.targetModifier)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClickLabel = if (dateShown) openCalendarLabel else openLabel,
                                    onLongClickLabel = customizeLabel,
                                    onClick = {
                                        if (dateShown) onOpenCalendar(anchor.capture()) else onOpenClock(anchor.capture())
                                    },
                                    onLongClick = onCustomize,
                                )
                                .then(anchor.contentModifier)
                                .wrapContentHeight(Alignment.CenterVertically)
                        },
                    )
                } else {
                    Row(
                        Modifier
                            .then(clockLaunch.targetModifier)
                            .combinedClickable(
                                role = Role.Button,
                                onClickLabel = openLabel,
                                onLongClickLabel = customizeLabel,
                                onClick = { onOpenClock(clockLaunch.capture()) },
                                onLongClick = onCustomize,
                            ),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, horizontalAlign),
                    ) {
                        Text(
                            text = text.time,
                            style = wallpaperTextStyle(
                                TextStyle(
                                    fontSize = timeSp.sp,
                                    lineHeight = (timeSp * 1.08f).sp,
                                    fontWeight = tokens.clockWeight,
                                    fontFamily = tokens.fontFamily,
                                ),
                                color,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = clockLaunch.contentModifier.semantics { heading() },
                        )
                        if (text.marker != null) {
                            Text(
                                text = text.marker,
                                style = wallpaperTextStyle(
                                    TextStyle(fontSize = size.dateSp.sp, fontWeight = tokens.labelWeight, fontFamily = tokens.fontFamily),
                                    color.copy(alpha = secondaryAlpha),
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(bottom = (size.timeSp * 0.12f).dp),
                            )
                        }
                    }
                    if (text.date != null) {
                        Text(
                            text = text.date,
                            style = dateStyle,
                            textAlign = textAlign,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .then(calendarLaunch.targetModifier)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClickLabel = openCalendarLabel,
                                    onLongClickLabel = customizeLabel,
                                    onClick = { onOpenCalendar(calendarLaunch.capture()) },
                                    onLongClick = onCustomize,
                                )
                                .then(calendarLaunch.contentModifier)
                                .wrapContentHeight(Alignment.CenterVertically),
                        )
                    }
                    if (VerticalGlance.active(clock)) {
                        VerticalGlanceLines(
                            clock = clock,
                            hasCalendarPermission = hasCalendarPermission,
                            style = dateStyle,
                            textAlignment = textAlignment,
                            onOpenEvent = onOpenEvent,
                            onOpenCalendar = onOpenCalendar,
                            onOpenAlarm = onOpenAlarm,
                        )
                    }
                }
            }
        }
        if (clock.collapsible) {
            IconButton(onClick = onToggleCollapsed, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (collapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    contentDescription = toggleLabel,
                    tint = color.copy(alpha = if (tokens.contrastBoost) 1f else 0.7f),
                )
            }
        }
    }
}

/**
 * The event, alarm and battery lines under the date. The facts come from the same [rememberAtAGlanceInfo]
 * as the Classic At a Glance widget; only composed while at least one line is enabled so a header with
 * all of them off registers no receivers and never touches the calendar.
 *
 * Each line is read once by TalkBack: the event and alarm are buttons with their action, the battery is
 * plain text. Lines wrap (FlowRow, up to two text lines each) so large font sizes never clip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerticalGlanceLines(
    clock: VerticalClockSettings,
    hasCalendarPermission: Boolean,
    style: TextStyle,
    textAlignment: VerticalTextAlignment,
    onOpenEvent: (VerticalGlanceLine.Event, AppLaunchSource?) -> Unit,
    onOpenCalendar: (AppLaunchSource?) -> Unit,
    onOpenAlarm: (AppLaunchSource?) -> Unit,
) {
    val info = rememberAtAGlanceInfo(VerticalGlance.glanceSettings(clock), hasCalendarPermission)
    val lines = VerticalGlance.lines(info)
    if (lines.isEmpty()) return
    val eventLaunch = rememberLaunchAnchor()
    val alarmLaunch = rememberLaunchAnchor()
    val openEventLabel = stringResource(R.string.vertical_glance_open_event)
    val openCalendarLabel = stringResource(R.string.widget_at_a_glance_open_calendar)
    val openAlarmsLabel = stringResource(R.string.vertical_glance_open_alarms)
    val textAlign = textAlignment.textAlign()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp, textAlignment.horizontalAlignment()),
        verticalArrangement = Arrangement.Center,
    ) {
        lines.forEach { line ->
            val label = glanceLineText(line)
            when (line) {
                is VerticalGlanceLine.Event -> Text(
                    text = label,
                    style = style,
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(eventLaunch.targetModifier)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (line.eventId != null) openEventLabel else openCalendarLabel,
                            onClick = { onOpenEvent(line, eventLaunch.capture()) },
                        )
                        .then(eventLaunch.contentModifier)
                        .wrapContentHeight(Alignment.CenterVertically),
                )
                is VerticalGlanceLine.Alarm -> Text(
                    text = label,
                    style = style,
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(alarmLaunch.targetModifier)
                        .clickable(role = Role.Button, onClickLabel = openAlarmsLabel, onClick = { onOpenAlarm(alarmLaunch.capture()) })
                        .then(alarmLaunch.contentModifier)
                        .wrapContentHeight(Alignment.CenterVertically),
                )
                is VerticalGlanceLine.Battery -> Text(
                    text = label,
                    style = style,
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }
    }
}

@Composable
private fun glanceLineText(line: VerticalGlanceLine): String = when (line) {
    is VerticalGlanceLine.Event ->
        if (line.inProgress) stringResource(R.string.widget_at_a_glance_event_now, line.title)
        else stringResource(R.string.widget_at_a_glance_event, line.title, line.timeText)
    is VerticalGlanceLine.Alarm -> stringResource(R.string.widget_at_a_glance_alarm, line.text)
    is VerticalGlanceLine.Battery -> stringResource(
        if (line.charging) R.string.widget_at_a_glance_charging else R.string.widget_at_a_glance_battery_low,
        line.percent,
    )
}

/** A compact, non-interactive snapshot that uses the same formatting as the home clock. */
@Composable
internal fun VerticalClockPreview(
    clock: VerticalClockSettings,
    tokens: StyleTokens,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    if (!clock.visible) return
    val text = verticalClockText(clock, remember { System.currentTimeMillis() })
    val collapsed = clock.effectivelyCollapsed
    Column(modifier) {
        Text(
            text = if (collapsed) text.date ?: text.timeWithMarker else text.timeWithMarker,
            style = wallpaperTextStyle(
                TextStyle(
                    fontSize = ((if (collapsed) 16f else clock.size.timeSp) * scale).coerceAtLeast(9f).sp,
                    fontWeight = tokens.clockWeight,
                    fontFamily = tokens.fontFamily,
                ),
                tokens.onWallpaper,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!collapsed && text.date != null) {
            Text(
                text = text.date,
                style = wallpaperTextStyle(
                    TextStyle(
                        fontSize = (clock.size.dateSp * scale).coerceAtLeast(8f).sp,
                        fontWeight = tokens.labelWeight,
                        fontFamily = tokens.fontFamily,
                    ),
                    tokens.onWallpaper.copy(alpha = 0.85f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class VerticalClockText(val time: String, val marker: String?, val date: String?) {
    val timeWithMarker: String
        get() = if (marker == null) time else "$time $marker"
}

@Composable
private fun verticalClockText(clock: VerticalClockSettings, now: Long): VerticalClockText {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val use24Hour = ClockPatterns.use24Hour(clock.format, DateFormat.is24HourFormat(context))
    val collapsed = clock.effectivelyCollapsed
    val timeFormat = remember(locale, use24Hour, clock.showSeconds) {
        SimpleDateFormat(ClockPatterns.timePattern(use24Hour, clock.showSeconds), locale)
    }
    val markerFormat = remember(locale) { SimpleDateFormat("a", locale) }
    val dateFormat = remember(locale, collapsed) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (collapsed) "EEEMMMd" else "EEEEMMMMd"), locale)
    }
    return remember(now, timeFormat, dateFormat, markerFormat, use24Hour, clock.showDate) {
        val date = Date(now)
        VerticalClockText(
            time = timeFormat.format(date),
            marker = if (ClockPatterns.amPmMarker(use24Hour)) markerFormat.format(date) else null,
            date = if (clock.showDate) dateFormat.format(date) else null,
        )
    }
}

/**
 * Wall-clock millis that advance once per displayed minute (or second). The loop runs only while the
 * launcher is at least started, and a resume refreshes it straight away, so the time is never stale
 * after the screen was off or the time zone changed.
 */
@Composable
private fun rememberClockNow(perSecond: Boolean): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(perSecond, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(ClockPatterns.millisUntilNextChange(now, perSecond))
            }
        }
    }
    return now
}

/**
 * The display-size digits stop growing at [MAX_FONT_SCALE]: at 200% an 80 sp time is 160 sp and no longer fits the
 * screen width, so it clips. The date, marker and every other text keep scaling freely (UX-SPEC 7.2).
 */
internal object ClockScaling {
    const val MAX_FONT_SCALE = 1.3f

    /** The sp value to lay the time out at so that its on-screen size is [baseSp] * min(fontScale, cap). */
    fun timeSp(baseSp: Float, fontScale: Float, maxFontScale: Float = MAX_FONT_SCALE): Float {
        val scale = fontScale.coerceAtLeast(0.01f)
        return baseSp * minOf(scale, maxFontScale) / scale
    }
}
