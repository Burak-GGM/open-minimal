package org.openminimal.launcher.ui.widgets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.createBitmap
import org.openminimal.launcher.widget.WidgetCancelDecision
import org.openminimal.launcher.widget.WidgetGestureClassifier
import org.openminimal.launcher.widget.WidgetMoveDecision
import org.openminimal.launcher.widget.WidgetSizeDp
import org.openminimal.launcher.widget.WidgetSwipeDirection
import org.openminimal.launcher.widget.WidgetTouchMode
import org.openminimal.launcher.widget.WidgetUpDecision
import org.openminimal.launcher.widget.reportSize

private const val SWIPE_THRESHOLD_DP = 80f
private const val MIN_FLING_DISTANCE_DP = 36f
private const val MIN_FLING_VELOCITY_DP_PER_SEC = 400f

/**
 * Custom [AppWidgetHostView] implementing stock-launcher touch arbitration:
 *
 * - Taps pass straight through to the hosted widget.
 * - Vertical drags/flings past touch slop are deferred to the widget ONLY when a touched descendant
 *   can scroll vertically in that direction (`canScrollVertically`); otherwise the host view
 *   intercepts the stream (cancelling any pending widget click) and forwards the swipe to the home
 *   screen (drawer / notifications).
 * - Long-pressing lifts the widget for body drag-and-drop; releasing without moving past slop enters
 *   resize mode.
 */
internal class LauncherAppWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onSwipeUp: (() -> Unit)? = null
    var onSwipeDown: (() -> Unit)? = null
    var swipesEnabled: () -> Boolean = { true }
    var longPressEnabled: () -> Boolean = { true }
    /** Routed through LauncherHaptics so the global Haptic feedback setting governs widgets too. */
    var onLongPressHaptic: (() -> Unit)? = null
    var onLongPressLift: ((fingerWindow: Offset, centerWindow: Offset, snapshot: Bitmap?) -> Unit)? = null
    var onDragStart: ((fingerWindow: Offset) -> Unit)? = null
    var onDragMove: ((fingerWindow: Offset) -> Unit)? = null
    var onDragDrop: ((fingerWindow: Offset) -> Unit)? = null
    var onDragCancel: (() -> Unit)? = null
    var onLongPressReleaseWithoutMove: (() -> Unit)? = null

    private val density = context.resources.displayMetrics.density
    private val viewConfig = ViewConfiguration.get(context)
    private val slop = viewConfig.scaledTouchSlop.toFloat()
    private val classifier = WidgetGestureClassifier(
        touchSlopPx = slop,
        swipeThresholdPx = SWIPE_THRESHOLD_DP * density,
        minFlingDistancePx = maxOf(slop * 2f, MIN_FLING_DISTANCE_DP * density),
        minFlingVelocityPxPerSec = maxOf(
            viewConfig.scaledMinimumFlingVelocity.toFloat(),
            MIN_FLING_VELOCITY_DP_PER_SEC * density,
        ),
    )

    private val windowLoc = IntArray(2)
    private val screenLoc = IntArray(2)
    private var windowOffsetX = 0f
    private var windowOffsetY = 0f
    private var downLocalX = 0f
    private var downLocalY = 0f
    private var lastFingerWindowX = 0f
    private var lastFingerWindowY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var handlingDirectly = false
    private var velocityTracker: VelocityTracker? = null

    /**
     * When hosted inside a vertically scrolling container (such as the Vertical List home), release
     * vertical drags on non-scrollable regions back to the parent scrollable instead of trapping them.
     */
    var deferVerticalScrollToParent: Boolean = false

    private val longPressCheck = Runnable {
        if (!classifier.onLongPressTimeout(lastFingerWindowX, lastFingerWindowY, longPressEnabled())) return@Runnable
        onLongPressHaptic?.invoke()
        parent?.requestDisallowInterceptTouchEvent(true)
        getLocationInWindow(windowLoc)
        val center = Offset(windowLoc[0] + width / 2f, windowLoc[1] + height / 2f)
        val finger = Offset(lastFingerWindowX, lastFingerWindowY)
        val snapshot = if (onDragStart != null) captureSnapshot() else null
        onLongPressLift?.invoke(finger, center, snapshot)
    }

    /** Software snapshot for the floating drag ghost; null falls back to a styled card in Compose. */
    fun captureSnapshot(): Bitmap? {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            createBitmap(w, h).also { bmp ->
                draw(Canvas(bmp))
            }
        }.getOrNull()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(longPressCheck)
                handlingDirectly = false
                activePointerId = ev.getPointerId(0)
                getLocationInWindow(windowLoc)
                getLocationOnScreen(screenLoc)
                windowOffsetX = (screenLoc[0] - windowLoc[0]).toFloat()
                windowOffsetY = (screenLoc[1] - windowLoc[1]).toFloat()
                downLocalX = ev.x
                downLocalY = ev.y
                lastFingerWindowX = ev.rawX - windowOffsetX
                lastFingerWindowY = ev.rawY - windowOffsetY
                resetVelocityTracker(ev)
                classifier.onDown(lastFingerWindowX, lastFingerWindowY)
                if (longPressEnabled()) {
                    postDelayed(longPressCheck, ViewConfiguration.getLongPressTimeout().toLong())
                }
                return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                removeCallbacks(longPressCheck)
                return classifier.isIntercepting
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = resolvePointerIndex(ev) ?: return classifier.isIntercepting
                updateFingerWindow(ev, idx)
                velocityTracker?.addMovement(ev)
                handleMove(lastFingerWindowX, lastFingerWindowY)
                return classifier.isIntercepting
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressCheck)
                if (classifier.isIntercepting) {
                    val idx = resolvePointerIndex(ev)
                    if (idx != null) {
                        updateFingerWindow(ev, idx)
                        velocityTracker?.addMovement(ev)
                    }
                    // ViewGroup will send ACTION_CANCEL to the child and will NOT call our onTouchEvent
                    // for this ACTION_UP, so settle the gesture here.
                    handleUp(lastFingerWindowX, lastFingerWindowY)
                    return true
                }
                classifier.reset()
                recycleVelocityTracker()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return false
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressCheck)
                handleCancel()
                return false
            }
        }
        return classifier.isIntercepting
    }

    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(appWidgetId, info)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Compose slots handle spacing themselves; stripping system default widget padding keeps small 1-row widgets from clipping.
            setPadding(0, 0, 0, 0)
        }
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // No child claimed ACTION_DOWN (e.g. blank area inside widget); keep tracking so
                // long-press and vertical swipes still work here.
                handlingDirectly = true
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                removeCallbacks(longPressCheck)
                return handlingDirectly || classifier.isIntercepting
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = resolvePointerIndex(ev) ?: return handlingDirectly || classifier.isIntercepting
                updateFingerWindow(ev, idx)
                velocityTracker?.addMovement(ev)
                handleMove(lastFingerWindowX, lastFingerWindowY)
                if (handlingDirectly && classifier.mode == WidgetTouchMode.DEFERRED_TO_WIDGET) {
                    // Horizontal drag (or vertical scroll in List mode) on a non-clickable part of the widget: release to parent.
                    return false
                }
                return handlingDirectly || classifier.isIntercepting
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressCheck)
                val tap = handlingDirectly && classifier.mode == WidgetTouchMode.PENDING && ev.pointerCount == 1
                val wasIntercepting = classifier.isIntercepting
                val idx = resolvePointerIndex(ev)
                if (idx != null) {
                    updateFingerWindow(ev, idx)
                    velocityTracker?.addMovement(ev)
                }
                handleUp(lastFingerWindowX, lastFingerWindowY)
                if (tap && isClickable) performClick()
                val handled = handlingDirectly || wasIntercepting
                handlingDirectly = false
                return handled
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressCheck)
                handleCancel()
                val handled = handlingDirectly
                handlingDirectly = false
                return handled
            }
        }
        return handlingDirectly || classifier.isIntercepting
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longPressCheck)
        handleCancel()
        super.onDetachedFromWindow()
    }

    private fun handleMove(fingerX: Float, fingerY: Float) {
        val swipesAllowed = swipesEnabled() && !deferVerticalScrollToParent
        val decision = classifier.onMove(
            x = fingerX,
            y = fingerY,
            canWidgetScroll = { dir -> canChildScrollVertically(this, downLocalX, downLocalY, dir.androidScrollDirection()) },
            swipeUpEnabled = swipesAllowed && onSwipeUp != null,
            swipeDownEnabled = swipesAllowed && onSwipeDown != null,
        )
        when (decision) {
            WidgetMoveDecision.KeepWaiting -> Unit
            WidgetMoveDecision.CancelLongPressAndDefer -> removeCallbacks(longPressCheck)
            WidgetMoveDecision.InterceptSwipe -> {
                removeCallbacks(longPressCheck)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            is WidgetMoveDecision.InterceptAndFireSwipe -> {
                removeCallbacks(longPressCheck)
                parent?.requestDisallowInterceptTouchEvent(true)
                fireSwipe(decision.direction)
            }
            WidgetMoveDecision.ContinueSwipe -> Unit
            is WidgetMoveDecision.FireSwipe -> fireSwipe(decision.direction)
            WidgetMoveDecision.HoldLongPress -> Unit
            WidgetMoveDecision.StartWidgetDrag -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                onDragStart?.invoke(Offset(fingerX, fingerY))
            }
            WidgetMoveDecision.MoveWidgetDrag -> onDragMove?.invoke(Offset(fingerX, fingerY))
            WidgetMoveDecision.Ignore -> Unit
        }
    }

    private fun handleUp(fingerX: Float, fingerY: Float) {
        val velocityY = velocityTracker?.let { vt ->
            vt.computeCurrentVelocity(1000)
            vt.yVelocity
        } ?: 0f
        recycleVelocityTracker()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        val swipesAllowed = swipesEnabled()
        when (val decision = classifier.onUp(
            x = fingerX,
            y = fingerY,
            velocityYPxPerSec = velocityY,
            swipeUpEnabled = swipesAllowed && onSwipeUp != null,
            swipeDownEnabled = swipesAllowed && onSwipeDown != null,
        )) {
            is WidgetUpDecision.FireSwipe -> fireSwipe(decision.direction)
            WidgetUpDecision.SwipeEnded -> Unit
            WidgetUpDecision.SelectForResize -> onLongPressReleaseWithoutMove?.invoke()
            WidgetUpDecision.DropWidget -> onDragDrop?.invoke(Offset(fingerX, fingerY))
            WidgetUpDecision.None -> Unit
        }
    }

    private fun handleCancel() {
        recycleVelocityTracker()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        if (classifier.onCancel() == WidgetCancelDecision.CANCEL_WIDGET_DRAG) {
            onDragCancel?.invoke()
        }
    }

    private fun fireSwipe(direction: WidgetSwipeDirection) {
        when (direction) {
            WidgetSwipeDirection.UP -> onSwipeUp?.invoke()
            WidgetSwipeDirection.DOWN -> onSwipeDown?.invoke()
        }
    }

    private fun resolvePointerIndex(ev: MotionEvent): Int? {
        if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
            val idx = ev.findPointerIndex(activePointerId)
            if (idx >= 0) return idx
        }
        return if (ev.pointerCount > 0) 0 else null
    }

    private fun updateFingerWindow(ev: MotionEvent, pointerIndex: Int) {
        lastFingerWindowX = ev.getRawX(pointerIndex) - windowOffsetX
        lastFingerWindowY = ev.getRawY(pointerIndex) - windowOffsetY
    }

    private fun resetVelocityTracker(downEvent: MotionEvent) {
        velocityTracker?.recycle()
        velocityTracker = VelocityTracker.obtain().also { it.addMovement(downEvent) }
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}

/**
 * Checks whether any visible descendant under ([x], [y]) in [group]-local coordinates can scroll
 * vertically in [direction] (`+1` for finger dragging up / content scrolling down, `-1` for finger
 * dragging down / content scrolling up).
 */
internal fun canChildScrollVertically(group: ViewGroup, x: Float, y: Float, direction: Int): Boolean {
    for (i in group.childCount - 1 downTo 0) {
        val child = group.getChildAt(i)
        if (child.visibility != View.VISIBLE) continue
        val childLeft = child.left + child.translationX - group.scrollX
        val childTop = child.top + child.translationY - group.scrollY
        val childRight = childLeft + child.width
        val childBottom = childTop + child.height
        if (x < childLeft || x >= childRight || y < childTop || y >= childBottom) continue
        if (child.canScrollVertically(direction)) return true
        if (child is ViewGroup && canChildScrollVertically(child, x - childLeft, y - childTop, direction)) {
            return true
        }
    }
    return false
}

/**
 * Thin Compose `AndroidView` container that safely attaches an [AppWidgetHostView] across
 * recompositions and deduplicates size updates. Touch interception lives on [LauncherAppWidgetHostView].
 */
internal class WidgetFrame(context: Context) : FrameLayout(context) {
    private var lastSize: WidgetSizeDp? = null
    private var hostView: AppWidgetHostView? = null

    fun attachHost(view: AppWidgetHostView) {
        if (hostView === view && view.parent === this) return
        (view.parent as? ViewGroup)?.removeView(view)
        removeAllViews()
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        lastSize = null
        hostView = view
    }

    /** Tells the provider the size it is drawn at. Skipped when unchanged. */
    fun reportSize(size: WidgetSizeDp) {
        if (size == lastSize) return
        lastSize = size
        hostView?.reportSize(size)
    }

    fun host(): LauncherAppWidgetHostView? = hostView as? LauncherAppWidgetHostView
}
