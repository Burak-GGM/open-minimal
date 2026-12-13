package org.openminimal.launcher.widget

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.util.SizeF
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.openminimal.launcher.ui.widgets.LauncherAppWidgetHostView

private const val TAG = "OpenMinimalWidgets"

private val Context.widgetDataStore by preferencesDataStore(
    name = "launcher_widgets",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Process-wide widget state. It does not depend on any activity or composition, so an activity result
 * that arrives while the UI is being rebuilt after process death is handled exactly like any other.
 * Obtain it with [WidgetRuntime.get]; no `Application` changes are needed.
 */
class WidgetRuntime private constructor(app: Application) {
    internal val platform = AndroidWidgetPlatform(app)
    internal val catalog = WidgetCatalog(app, platform)
    val store = WidgetStore(app.widgetDataStore)
    val coordinator = WidgetCoordinator(store, platform)

    /** Outlives every activity. Main-immediate so call order is preserved into the coordinator's mutex. */
    internal val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.w(TAG, "widget operation failed", e) },
    )

    /** Records the activity system screens are launched from. Call before starting a flow. */
    fun attach(activity: Activity) = platform.attach(activity)

    /**
     * Routes the result of a bind-consent or configure screen. Call it from `Activity.onActivityResult`.
     * Returns true when the request code belonged to a widget flow.
     */
    fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_WIDGET_BIND && requestCode != REQUEST_WIDGET_CONFIGURE) return false
        platform.attach(activity)
        val ok = resultCode == Activity.RESULT_OK
        // INVALID_APPWIDGET_ID is 0; a result without the extra says nothing about which id it is for.
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
        scope.launch {
            if (requestCode == REQUEST_WIDGET_BIND) coordinator.onBindResult(ok, id)
            else coordinator.onConfigureResult(ok, id)
        }
        return true
    }

    companion object {
        @Volatile
        private var instance: WidgetRuntime? = null

        fun get(context: Context): WidgetRuntime = instance ?: synchronized(this) {
            instance ?: WidgetRuntime(context.applicationContext as Application).also { instance = it }
        }
    }
}

/**
 * The `AppWidgetHost` that listens and creates views. One lives per activity composition: it is the only
 * object that holds widget views, so they are released together with the activity. It uses the same
 * host id as [AndroidWidgetPlatform], which is what ties its views to the ids the coordinator manages.
 */
internal class WidgetViewHost(
    context: Context,
    private val onChanged: () -> Unit,
) : AppWidgetHost(context, WIDGET_HOST_ID) {

    fun listen() {
        try {
            startListening()
        } catch (e: RuntimeException) {
            // Some OEM builds throw when the system server is busy; the next onStart retries.
            Log.w(TAG, "startListening failed", e)
        }
    }

    fun stop() {
        try {
            stopListening()
        } catch (e: RuntimeException) {
            Log.w(TAG, "stopListening failed", e)
        }
    }

    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?,
    ): AppWidgetHostView = LauncherAppWidgetHostView(context)

    override fun onProvidersChanged() {
        super.onProvidersChanged()
        onChanged()
    }

    override fun onProviderChanged(appWidgetId: Int, appWidget: AppWidgetProviderInfo?) {
        super.onProviderChanged(appWidgetId, appWidget)
        onChanged()
    }

    fun create(context: Context, appWidgetId: Int): AppWidgetHostView? {
        val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId) ?: return null
        return try {
            createView(context, appWidgetId, info)
        } catch (e: RuntimeException) {
            Log.w(TAG, "createView failed for $appWidgetId", e)
            null
        }
    }
}

/** Tells the provider how large its host view is. Idempotent; call whenever the drawn size changes. */
internal fun AppWidgetHostView.reportSize(size: WidgetSizeDp) {
    val options = widgetOptions(size)
    try {
        if (Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS) {
            updateAppWidgetSize(options, listOf(SizeF(size.width, size.height)))
        } else {
            @Suppress("DEPRECATION")
            updateAppWidgetSize(options, size.width.toInt(), size.height.toInt(), size.width.toInt(), size.height.toInt())
        }
    } catch (e: RuntimeException) {
        Log.w(TAG, "updateAppWidgetSize failed", e)
    }
}
