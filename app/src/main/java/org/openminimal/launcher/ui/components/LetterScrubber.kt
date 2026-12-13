/*
 * Portions adapted from AOSP Launcher3 / Lawnchair, Copyright The Android Open Source Project / Lawnchair,
 * licensed under the Apache License 2.0 (views/RecyclerViewFastScroller.java, graphics/FastScrollThumbDrawable.java).
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.openminimal.launcher.R
import org.openminimal.launcher.data.ImmutableList
import kotlin.math.roundToInt

private const val DISABLED_ALPHA = 0.38f
private val EXCLUSION_HEIGHT = 200.dp
private val TRACK_INSET = 4.dp

/** The section on screen while the list scrolls by hand reads a little larger than its neighbours. */
private const val PASSIVE_SCALE = 1.2f

/** How long an auto-hidden strip lingers after the last scrub or scroll, and how it fades. */
private const val AUTO_HIDE_DELAY_MILLIS = 1500L
private const val AUTO_HIDE_FADE_IN_MILLIS = 120
private const val AUTO_HIDE_FADE_OUT_MILLIS = 450

/**
 * Edge index of letters. Touch or drag along it to jump; every jump is also an accessibility
 * custom action so the control works without precise dragging.
 */
@Composable
fun LetterScrubber(
    letters: ImmutableList<String>,
    onLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** The finger lifted (on any cell); the place to land the list exactly on the last section. */
    onRelease: () -> Unit = {},
    /** A cancelled scrub clears any pending landing without triggering an anchor. */
    onCancel: () -> Unit = {},
    /** Letter color; defaults to the theme's secondary text color. Use a wallpaper color on the home screen. */
    color: Color = Color.Unspecified,
    /** Whether the floating letter bubble appears left of the scrubber (absolute, not layout-direction relative). */
    bubbleOnLeft: Boolean = true,
    /**
     * Niagara's wave: the letters under the finger spring inward, clear of the thumb, and the touched one grows,
     * in place of the floating bubble. Off keeps the plain strip with the bubble (the app drawer).
     */
    wave: Boolean = false,
    /**
     * Off while the surface underneath is being edited: the strip ignores touches (no wave, no haptics, no jumps),
     * reads as dimmed and stops holding off the system Back gesture.
     */
    enabled: Boolean = true,
    /** Adds a ★ above the letters that jumps back to the favorites as the finger reaches it. Null: no ★ (the drawer). */
    onFavorites: (() -> Unit)? = null,
    /** Adds a search icon below the letters; letting go on it opens search. Null: no search anchor. */
    onSearch: (() -> Unit)? = null,
    /**
     * Section the list shows while it scrolls by hand, emphasised on the strip. Read in derived state only, so a
     * scroll that stays within one section recomposes nothing.
     */
    passiveLetter: (() -> String?)? = null,
    /** Fades the strip out when idle; a touch on the edge or a list scroll brings it back. */
    autoHide: Boolean = false,
    /** Whether the list is scrolling, read in a snapshot flow, to bring an auto-hidden strip back. */
    listScrolling: () -> Boolean = { false },
    waveSpec: ScrubberWaveSpec = ScrubberWaveSpec.Default,
) {
    if (letters.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val waving = wave && !reduceMotion
    val haptics = LocalLauncherHaptics.current
    val currentOnLetter by rememberUpdatedState(onLetter)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnFavorites by rememberUpdatedState(onFavorites)
    val currentOnSearch by rememberUpdatedState(onSearch)
    val currentPassiveLetter by rememberUpdatedState(passiveLetter)
    val currentListScrolling by rememberUpdatedState(listScrolling)
    val keyboard = LocalSoftwareKeyboardController.current
    val hasFavorites = onFavorites != null
    val hasSearch = onSearch != null
    val entries = remember(letters, hasFavorites, hasSearch) { ScrubberEntry.build(letters, hasFavorites, hasSearch) }
    val letterOffset = if (hasFavorites) 1 else 0
    // Plain state holders: only the cells and the bubble read `active`, so a cell change never recomposes the
    // whole scrubber, and the pointer loop never reads composition state. `active` indexes `entries`.
    val active = remember { mutableIntStateOf(-1) }
    // Where the finger is along the scrubber; only the bubble's placement reads it.
    val touchY = remember { mutableFloatStateOf(0f) }
    val wavePosition = remember { mutableFloatStateOf(0f) }
    val heightPx = remember { intArrayOf(1) }
    // Where the last scrub ended: the Back-gesture exclusion strip stays there, where the thumb comes back to.
    val exclusionCenter = remember { mutableFloatStateOf(-1f) }
    val ticks = remember { TickLimiter() }
    // One spring for the whole column, read by each cell at draw time: starting or ending a scrub then recomposes
    // no cell, and the wave still springs in and settles back (and follows `wavePosition` every frame).
    val waveAmount = remember { Animatable(0f) }
    val waveState = waveAmount.asState()
    LaunchedEffect(waving, waveSpec) {
        if (!waving) {
            waveAmount.snapTo(0f)
            return@LaunchedEffect
        }
        snapshotFlow { active.intValue >= 0 }.collectLatest { scrubbing ->
            waveAmount.animateTo(
                if (scrubbing) 1f else 0f,
                spring(
                    dampingRatio = if (scrubbing) waveSpec.enterDamping else waveSpec.exitDamping,
                    stiffness = waveSpec.stiffness,
                ),
            )
        }
    }
    val passive = remember(entries) {
        derivedStateOf { ScrubberEntry.indexOf(entries, currentPassiveLetter?.invoke()) }
    }
    // Shown unless auto-hide is on and nothing is happening; read in the layer only.
    val visibility = remember { Animatable(if (autoHide) 0f else 1f) }
    LaunchedEffect(autoHide, reduceMotion) {
        if (!autoHide) {
            visibility.snapTo(1f)
            return@LaunchedEffect
        }
        snapshotFlow { active.intValue >= 0 || currentListScrolling() }.collectLatest { shown ->
            if (shown) {
                visibility.animateTo(1f, tween(if (reduceMotion) 0 else AUTO_HIDE_FADE_IN_MILLIS))
            } else {
                delay(AUTO_HIDE_DELAY_MILLIS)
                visibility.animateTo(0f, tween(if (reduceMotion) 0 else AUTO_HIDE_FADE_OUT_MILLIS))
            }
        }
    }
    var selectedLetter by remember(letters) { mutableStateOf(letters.first()) }
    fun jumpTo(index: Int): Boolean {
        val letter = letters.getOrNull(index) ?: return false
        selectedLetter = letter
        currentOnLetter(letter)
        return true
    }
    val resources = LocalResources.current
    val actions = remember(letters, resources) {
        letters.mapIndexed { index, letter ->
            CustomAccessibilityAction(resources.getString(R.string.scrubber_jump_to_letter, letter)) { jumpTo(index) }
        }
    }
    val previousLabel = stringResource(R.string.scrubber_previous_letter)
    val nextLabel = stringResource(R.string.scrubber_next_letter)
    val favoritesLabel = stringResource(R.string.scrubber_favorites_action)
    val searchLabel = stringResource(R.string.scrubber_search_action)
    val indexDescription = stringResource(R.string.scrubber_content_description)
    val inactiveColor = if (color.isSpecified) color else MaterialTheme.colorScheme.onSurfaceVariant

    BoxWithConstraints(
        modifier
            .width(48.dp)
            .graphicsLayer { alpha = (if (enabled) 1f else DISABLED_ALPHA) * visibility.value },
    ) {
        val perCellDp = (maxHeight.value - 2 * TRACK_INSET.value) / entries.size.coerceAtLeast(1)
        val density = LocalDensity.current
        val letterDp = (perCellDp * 0.72f).coerceIn(1f, 11f)
        val letterSp = with(density) { letterDp.dp.toSp().value }
        val peakScale = waveSpec.peakScaleFor(letterDp)
        Column(
            Modifier
                .width(48.dp)
                .fillMaxHeight()
                .semantics {
                    contentDescription = indexDescription
                    stateDescription = selectedLetter
                    if (!enabled) {
                        disabled()
                        return@semantics
                    }
                    val index = letters.indexOf(selectedLetter)
                    customActions = buildList {
                        if (hasFavorites) add(CustomAccessibilityAction(favoritesLabel) { currentOnFavorites?.invoke(); true })
                        if (index > 0) add(CustomAccessibilityAction(previousLabel) { jumpTo(index - 1) })
                        if (index < letters.lastIndex) add(CustomAccessibilityAction(nextLabel) { jumpTo(index + 1) })
                        addAll(actions)
                        if (hasSearch) add(CustomAccessibilityAction(searchLabel) { currentOnSearch?.invoke(); true })
                    }
                    // The adjustable range covers the letters only: the anchors are actions, not positions.
                    if (letters.size > 1) {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            index.toFloat(), 0f..letters.lastIndex.toFloat(), letters.size - 2,
                        )
                        setProgress { requested ->
                            val target = ScrubberMath.progressIndex(requested, letters.size)
                            target != null && target != index && jumpTo(target)
                        }
                    }
                }
                .onSizeChanged { heightPx[0] = it.height.coerceAtLeast(1) }
                .pointerInput(entries, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var lastY = down.position.y
                        var hidKeyboard = false
                        ticks.reset()
                        fun select(y: Float, timeMillis: Long) {
                            touchY.floatValue = y
                            // Like Launcher3's fast scroller: scrubbing down the list puts the keyboard away.
                            if (y > lastY && !hidKeyboard) {
                                keyboard?.hide()
                                hidKeyboard = true
                            } else if (y < lastY) {
                                hidKeyboard = false
                            }
                            lastY = y
                            val inset = TRACK_INSET.roundToPx()
                            val trackHeight = (heightPx[0] - 2 * inset).coerceAtLeast(1)
                            val trackY = y - inset
                            wavePosition.floatValue = (trackY / trackHeight * entries.size - 0.5f)
                                .coerceIn(0f, entries.lastIndex.toFloat())
                            val index = ScrubberMath.indexAt(trackY, trackHeight, entries.size, current = active.intValue)
                            if (index != active.intValue) {
                                active.intValue = index
                                // Routed through LauncherHaptics -> View.performHapticFeedback, honouring both the
                                // launcher toggle and system touch feedback; TickLimiter keeps fast flings crisp.
                                if (ticks.tryTick(timeMillis)) haptics.perform(LauncherHaptic.SCRUBBER_TICK, timeMillis)
                                when (entries[index]) {
                                    ScrubberEntry.Favorites -> currentOnFavorites?.invoke()
                                    is ScrubberEntry.Letter -> jumpTo(index - letterOffset)
                                    // Only letting go on it opens search, so passing over it on the way back up does not.
                                    ScrubberEntry.Search -> Unit
                                }
                            }
                        }
                        var releasedOn: ScrubberEntry? = null
                        try {
                            select(down.position.y, down.uptimeMillis)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.singleOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || event.changes.size > 1) break
                                select(change.position.y, change.uptimeMillis)
                                change.consume()
                                if (!change.pressed) {
                                    releasedOn = entries[active.intValue]
                                    break
                                }
                            }
                        } finally {
                            active.intValue = -1
                            if (releasedOn == null) {
                                currentOnCancel()
                            } else {
                                exclusionCenter.floatValue = lastY
                                currentOnRelease()
                                if (releasedOn == ScrubberEntry.Search) currentOnSearch?.invoke()
                            }
                        }
                    }
                }
                .padding(vertical = TRACK_INSET),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val cell = remember(active, passive, wavePosition, waveState, heightPx) {
                ScrubberCellState(active, passive, wavePosition, waveState, heightPx)
            }
            entries.forEachIndexed { index, entry ->
                ScrubberCell(
                    entry = entry,
                    index = index,
                    count = entries.size,
                    state = cell,
                    inactiveColor = inactiveColor,
                    letterSp = letterSp,
                    letterDp = letterDp,
                    wave = waving,
                    spec = waveSpec,
                    peakScale = peakScale,
                    towardsLeft = bubbleOnLeft,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (enabled) {
            // The strip sits on the screen edge, where a scrub that drifts inwards would start the system Back
            // gesture and cancel it. Android honours at most 200dp of exclusion per edge (as in HomeDrag), so only
            // a band of the strip is excluded: the thumb zone at first, then wherever the last scrub ended.
            val bandHeight = minOf(maxHeight, EXCLUSION_HEIGHT)
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        val band = bandHeight.roundToPx()
                        val height = heightPx[0]
                        val center = exclusionCenter.floatValue.takeIf { it >= 0f } ?: (height - band / 2f)
                        IntOffset(0, ScrubberMath.exclusionTop(center, band, height))
                    }
                    .width(48.dp)
                    .height(bandHeight)
                    .systemGestureExclusion(),
            )
        }
        // Under Reduce motion the wave is off, so the bubble (popping in without a fade) keeps the touched letter
        // readable beside the thumb.
        if (!waving) ScrubberBubble(entries, active, touchY, heightPx, bubbleOnLeft, reduceMotion)
    }
}

/** The scrubber-wide state each cell reads at draw time; one holder so the cells take a single stable argument. */
@androidx.compose.runtime.Stable
private class ScrubberCellState(
    val active: IntState,
    val passive: State<Int>,
    val wavePosition: FloatState,
    val waveAmount: State<Float>,
    val heightPx: IntArray,
)

@Composable
private fun ScrubberCell(
    entry: ScrubberEntry,
    index: Int,
    count: Int,
    state: ScrubberCellState,
    inactiveColor: Color,
    letterSp: Float,
    letterDp: Float,
    wave: Boolean,
    spec: ScrubberWaveSpec,
    peakScale: Float,
    towardsLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val selected by remember(index, state) { derivedStateOf { state.active.intValue == index } }
    // Only while not scrubbing: the touched cell is the one to read then.
    val emphasised by remember(index, state) {
        derivedStateOf { state.active.intValue < 0 && state.passive.value == index }
    }
    val tint = when {
        selected -> MaterialTheme.colorScheme.primary
        emphasised -> inactiveColor.copy(alpha = 1f)
        else -> inactiveColor
    }
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                val base = if (emphasised) PASSIVE_SCALE else 1f
                val amount = if (wave) state.waveAmount.value.coerceAtLeast(0f) else 0f
                if (amount == 0f) {
                    translationX = 0f
                    translationY = 0f
                    scaleX = base
                    scaleY = base
                    return@graphicsLayer
                }
                val distance = index - state.wavePosition.floatValue
                translationX = (if (towardsLeft) -1f else 1f) * spec.push(distance) * amount * spec.pushDp.dp.toPx()
                val cellPx = (state.heightPx[0] - 2 * TRACK_INSET.toPx()) / count
                translationY = spec.shift(distance, peakScale) * amount * cellPx
                val scale = maxOf(base, 1f + (spec.scale(distance, peakScale) - 1f) * amount)
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        when (entry) {
            is ScrubberEntry.Letter -> Text(
                text = entry.letter,
                style = TextStyle(
                    fontSize = letterSp.sp,
                    lineHeight = letterSp.sp,
                    fontWeight = if (selected || emphasised) FontWeight.Bold else FontWeight.Medium,
                    color = tint,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
            ScrubberEntry.Favorites, ScrubberEntry.Search -> Icon(
                imageVector = entry.icon(),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size((letterDp * 1.05f).dp),
            )
        }
    }
}

private fun ScrubberEntry.icon(): ImageVector = when (this) {
    ScrubberEntry.Favorites -> Icons.Filled.Star
    else -> Icons.Filled.Search
}

/** Launcher3's fast-scroll popup: [BUBBLE_SIZE_DP] across, its tip pointing at the scrubber. */
private const val BUBBLE_SIZE_DP = 62f
private const val BUBBLE_TEXT_DP = 32f
private const val BUBBLE_FADE_IN_MILLIS = 200
private const val BUBBLE_FADE_OUT_MILLIS = 150

/** How far the bubble's centre sits from the scrubber's centre, so its tip clears the letters as on Launcher3. */
private const val BUBBLE_CENTER_OFFSET_DP = 60f

/**
 * The cell under the finger, in Launcher3's fast-scroll popup: a tear drop whose sharp corner points at the
 * scrubber, following the finger along it (kept inside it) and fading in and out instead of popping.
 */
@Composable
private fun BoxScope.ScrubberBubble(
    entries: List<ScrubberEntry>,
    active: IntState,
    touchY: FloatState,
    heightPx: IntArray,
    bubbleOnLeft: Boolean,
    reduceMotion: Boolean,
) {
    val index = active.intValue
    // The last cell shown stays in the bubble while it fades out; a plain holder, as `active` drives recomposition.
    val last = remember(entries) { intArrayOf(-1) }
    if (index in entries.indices) last[0] = index
    val shown = last[0]
    val visible = index in entries.indices
    val alpha = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else if (visible) BUBBLE_FADE_IN_MILLIS else BUBBLE_FADE_OUT_MILLIS),
        label = "scrubber-bubble",
    )
    val entry = entries.getOrNull(shown) ?: return
    val textSp = with(LocalDensity.current) { BUBBLE_TEXT_DP.dp.toSp() }
    // The sharp corner is the bottom right one (bottom left when mirrored), turned a quarter of the way round to point sideways at the scrubber.
    val sharp = (BUBBLE_SIZE_DP / 2f / 5f).dp
    val round = (BUBBLE_SIZE_DP / 2f).dp
    // Absolute corners: bubbleOnLeft and the rotation are physical, so a start/end shape would flip in RTL
    // and point the tip away from the scrubber.
    val shape = if (bubbleOnLeft) {
        AbsoluteRoundedCornerShape(topLeft = round, topRight = round, bottomRight = sharp, bottomLeft = round)
    } else {
        AbsoluteRoundedCornerShape(topLeft = round, topRight = round, bottomRight = round, bottomLeft = sharp)
    }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .absoluteOffset(x = (if (bubbleOnLeft) -BUBBLE_CENTER_OFFSET_DP else BUBBLE_CENTER_OFFSET_DP).dp)
            .offset {
                val size = BUBBLE_SIZE_DP.dp.toPx()
                val y = ScrubberMath.bubbleTop(touchY.floatValue, size, heightPx[0].toFloat())
                IntOffset(0, y.roundToInt())
            }
            .size(BUBBLE_SIZE_DP.dp)
            .graphicsLayer { this.alpha = alpha.value },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(BUBBLE_SIZE_DP.dp)
                .graphicsLayer { rotationZ = if (bubbleOnLeft) -45f else 45f }
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        when (entry) {
            is ScrubberEntry.Letter -> Text(
                entry.letter,
                fontSize = textSp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.clearAndSetSemantics {},
            )
            ScrubberEntry.Favorites, ScrubberEntry.Search -> Icon(
                imageVector = entry.icon(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(BUBBLE_TEXT_DP.dp),
            )
        }
    }
}

/** Touch-to-cell mapping, separate so it can be unit-tested. */
object ScrubberMath {
    fun progressIndex(progress: Float, count: Int): Int? =
        if (count <= 0 || !progress.isFinite()) null else progress.roundToInt().coerceIn(0, count - 1)

    /** How far past its own cell, in letters, the finger may stray before the next letter takes over. */
    const val HYSTERESIS = 0.2f

    /**
     * Index of the letter under [y] in a column of [heightPx] holding [count] evenly spaced letters. With the
     * [current] letter given, it holds until the finger is [HYSTERESIS] of a letter past its edge, so a finger
     * resting on a boundary does not flicker between two letters (and jump the list back and forth).
     */
    fun indexAt(y: Float, heightPx: Int, count: Int, current: Int = -1): Int {
        if (count <= 0) return 0
        val position = y / heightPx.coerceAtLeast(1) * count
        if (current in 0 until count && position >= current - HYSTERESIS && position < current + 1 + HYSTERESIS) {
            return current
        }
        return position.toInt().coerceIn(0, count - 1)
    }

    /**
     * Top of a bubble [size] tall centred on the finger at [touchY], kept within a scrubber [trackHeight] tall,
     * as Launcher3 bounds its fast-scroll popup to the scroll bar's track.
     */
    fun bubbleTop(touchY: Float, size: Float, trackHeight: Float): Float =
        (touchY - size / 2f).coerceIn(0f, (trackHeight - size).coerceAtLeast(0f))

    /** Top of the [band]-tall Back-gesture exclusion centred on [center], kept inside a scrubber [height] tall. */
    fun exclusionTop(center: Float, band: Int, height: Int): Int =
        (center - band / 2f).roundToInt().coerceIn(0, (height - band).coerceAtLeast(0))
}
