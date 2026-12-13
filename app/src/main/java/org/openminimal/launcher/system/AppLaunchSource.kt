package org.openminimal.launcher.system

import android.app.ActivityOptions
import android.content.Context
import android.graphics.Rect as AndroidRect
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntRect
import kotlin.math.ceil
import kotlin.math.floor

/** A tap's origin and animation, captured before a drawer, popup, or Focus gate can move the icon. */
class AppLaunchSource internal constructor(val bounds: AndroidRect, internal val reveal: Bundle)

/** An icon (or equivalent visible content), with the whole touch target as a fallback. */
internal class LaunchAnchor(private val view: View) {
    private var content: LayoutCoordinates? = null
    private var target: LayoutCoordinates? = null

    // Coordinates are live objects queried only at tap time. `onPlaced` hands them over once per placement
    // without the global-position dispatch `onGloballyPositioned` repeats for every cell on every scroll frame.
    val contentModifier = Modifier.onPlaced { content = it }
    val targetModifier = Modifier.onPlaced { target = it }

    fun capture(): AppLaunchSource? {
        if (!view.isAttachedToWindow) return null
        val bounds = content.windowBounds() ?: target.windowBounds() ?: return null
        val inWindow = IntArray(2).also(view::getLocationInWindow)
        val onScreen = IntArray(2).also(view::getLocationOnScreen)
        // The reveal takes View-relative coordinates. Intent/LauncherApps source bounds are on screen.
        val reveal = ActivityOptions.makeClipRevealAnimation(
            view, bounds.left - inWindow[0], bounds.top - inWindow[1], bounds.width, bounds.height,
        )
        val screenBounds = AndroidRect(
            bounds.left + onScreen[0] - inWindow[0], bounds.top + onScreen[1] - inWindow[1],
            bounds.right + onScreen[0] - inWindow[0], bounds.bottom + onScreen[1] - inWindow[1],
        )
        return AppLaunchSource(screenBounds, reveal.toBundle())
    }

    private fun LayoutCoordinates?.windowBounds(): IntRect? =
        this?.takeIf { it.isAttached }?.boundsInWindow()?.let(::roundLaunchBounds)
}

@Composable
internal fun rememberLaunchAnchor(): LaunchAnchor {
    val view = LocalView.current
    return remember(view) { LaunchAnchor(view) }
}

internal fun roundLaunchBounds(bounds: Rect): IntRect? {
    if (!bounds.isFinite || bounds.isEmpty) return null
    return IntRect(
        floor(bounds.left).toInt(), floor(bounds.top).toInt(),
        ceil(bounds.right).toInt(), ceil(bounds.bottom).toInt(),
    )
}

internal fun systemAnimationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

internal fun launchOptions(context: Context, source: AppLaunchSource?, reduceMotion: Boolean): Bundle? =
    if (reduceMotion) ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle() else source?.reveal
