package org.openminimal.launcher.ui.widgets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import org.openminimal.launcher.widget.WidgetPreview

/**
 * Renders a widget's `previewLayout` or generated preview the way Launcher3's `WidgetCell` does with a
 * `LauncherAppWidgetHostView`: a host view with no widget id, laid out at the widget's real size and scaled by
 * the caller. It never takes touches or focus, so the picker's own tap and long-press see every event, and
 * TalkBack reads the picker item instead of the preview's text.
 */
internal class WidgetPreviewHostView(context: Context) : AppWidgetHostView(context) {
    /** Called when the preview cannot be inflated; the caller falls back to the static image or icon. */
    var onFailed: (() -> Unit)? = null

    private var shown: WidgetPreview.Remote? = null

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isFocusable = false
        isClickable = false
        isLongClickable = false
        // Generated previews arrive as RemoteViews, which then inflate off the main thread.
        setExecutor(Dispatchers.Default.asExecutor())
    }

    fun show(preview: WidgetPreview.Remote) {
        if (shown === preview) return
        shown = preview
        try {
            val views = preview.views
            if (views != null) {
                setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, preview.info)
                updateAppWidget(views)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return fail() // previewLayout only exists on Android 12+; the catalog never asks for it earlier.
            } else {
                // Launcher3's own workaround: there is no API to render a previewLayout for another profile, so the
                // preview layout poses as the initial layout, which the host inflates from the provider's package.
                val info = preview.info.clone().apply { initialLayout = preview.info.previewLayout }
                setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, info)
                updateAppWidget(null)
            }
            // A preview fills its outline; the legacy default padding is for live widgets on old launchers.
            setPadding(0, 0, 0, 0)
        } catch (e: RuntimeException) {
            fail()
        }
    }

    /** Forgets the preview so a reused view never flashes the previous widget's content. */
    fun clear() {
        shown = null
        removeAllViews()
    }

    override fun getErrorView(): View {
        fail()
        return View(context)
    }

    private fun fail() {
        shown = null
        post { onFailed?.invoke() }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = false
}
