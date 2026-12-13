/*
 * Adapted from AOSP Launcher3's util/WallpaperOffsetInterpolator.java,
 * Copyright The Android Open Source Project, licensed under Apache License 2.0.
 * See the NOTICE file at the repository root.
 */
package org.openminimal.launcher.ui.home

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.view.View
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MIN_PARALLAX_PAGE_SPAN = 4
private const val PAGE_COUNT_ANIMATION_MILLIS = 250
private val wallpaperDispatcher = Dispatchers.IO.limitedParallelism(1)
private val pageCountEasing = Easing { t -> 1f - (1f - t) * (1f - t) * (1f - t) }

internal data class WallpaperOffset(val x: Float, val step: Float)

/** Launcher3 spreads a static image over at least four pages, while live wallpapers get the full range. */
internal fun wallpaperOffset(
    pagePosition: Float,
    pageCount: Int,
    rtl: Boolean,
    live: Boolean,
    enabled: Boolean,
): WallpaperOffset {
    if (!enabled || pageCount <= 1) return WallpaperOffset(x = 0.5f, step = 1f)
    val intervals = (if (live) pageCount else maxOf(pageCount, MIN_PARALLAX_PAGE_SPAN)) - 1
    val position = pagePosition.coerceIn(0f, (pageCount - 1).toFloat()) / intervals
    return WallpaperOffset(x = if (rtl) 1f - position else position, step = 1f / intervals)
}

// Launcher3 rechecks the live-wallpaper type on wallpaper changes, even when its colors match.
@Suppress("DEPRECATION")
@Composable
internal fun WallpaperOffsetEffect(pager: PagerState? = null, pageCount: Int = 1, enabled: Boolean = false) {
    val view = LocalView.current
    val context = view.context.applicationContext
    val wallpaper = remember(view) { WallpaperManager.getInstance(view.context) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pages by rememberUpdatedState(pageCount)
    var token by remember(view) { mutableStateOf<IBinder?>(view.windowToken) }
    var wallpaperRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(view) {
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { token = v.windowToken }
            override fun onViewDetachedFromWindow(v: View) { token = null }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { wallpaperRevision++ }
        }
        view.addOnAttachStateChangeListener(listener)
        token = view.windowToken
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose {
            view.removeOnAttachStateChangeListener(listener)
            context.unregisterReceiver(receiver)
        }
    }

    LaunchedEffect(token, pager, enabled, rtl, wallpaperRevision) {
        val windowToken = token ?: return@LaunchedEffect
        val offsets = if (pager == null || !enabled) {
            flowOf(wallpaperOffset(0f, 1, rtl, live = false, enabled = false))
        } else {
            val live = withContext(wallpaperDispatcher) {
                runCatching { wallpaper.wallpaperInfo != null }.getOrDefault(false)
            }
            channelFlow {
                var oldCount = 0
                var lastX = 0.5f
                var target = WallpaperOffset(lastX, 1f)
                var animation: Job? = null
                snapshotFlow { pages to pager.currentPage + pager.currentPageOffsetFraction }
                    .collect { (count, position) ->
                        target = wallpaperOffset(position, count, rtl, live, enabled = true)
                        if (oldCount != 0 && count != oldCount) {
                            animation?.cancel()
                            val start = lastX
                            // Keep following the pager while easing the crop change caused by adding/removing a page.
                            animation = launch {
                                val spec = tween<Float>(PAGE_COUNT_ANIMATION_MILLIS, easing = pageCountEasing)
                                animate(0f, 1f, animationSpec = spec) { progress, _ ->
                                    lastX = start + (target.x - start) * progress
                                    trySend(target.copy(x = lastX))
                                }
                            }
                        } else if (animation?.isActive != true) {
                            lastX = target.x
                            send(target)
                        }
                        oldCount = count
                    }
            }
        }
        // Offset writes go through WindowManager IPC. Conflate while it is busy and keep writes ordered
        // across switches between Classic and Vertical or changes to Reduce Motion.
        offsets.conflate().collect { offset ->
            withContext(wallpaperDispatcher) {
                runCatching {
                    wallpaper.setWallpaperOffsetSteps(offset.step, 1f)
                    wallpaper.setWallpaperOffsets(windowToken, offset.x, 0.5f)
                }
            }
        }
    }
}
