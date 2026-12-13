package org.openminimal.launcher.system

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.os.Build
import android.os.Bundle
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.net.toUri
import org.openminimal.launcher.data.WebSearchTarget

/** Hand-offs to other apps. Each returns false when no activity could handle the request. */
object SystemActions {
    fun uninstall(context: Context, packageName: String): Boolean =
        start(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)))

    /**
     * Hands [query] to the user's browser or search app, as [target] decides: the system web search
     * intent, or the chosen engine's results page. The launcher itself makes no network request.
     */
    fun webSearch(
        context: Context,
        query: String,
        target: WebSearchTarget,
        source: AppLaunchSource?,
        reduceMotion: Boolean,
    ): Boolean {
        val intent = when (target) {
            WebSearchTarget.System -> Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
            is WebSearchTarget.Url -> Intent(Intent.ACTION_VIEW, target.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        }
        return start(context, intent, source, reduceMotion)
    }

    fun chooseWallpaper(context: Context): Boolean =
        start(
            context,
            Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null),
        )

    /** Opens the user's calendar app, or the system calendar view for today when none claims the category. */
    fun openCalendar(context: Context, source: AppLaunchSource?, reduceMotion: Boolean): Boolean =
        start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), source, reduceMotion) ||
            start(
                context,
                Intent(Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                    .appendPath(System.currentTimeMillis().toString()).build()),
                source,
                reduceMotion,
            )

    /**
     * Opens one calendar event in the user's calendar app (the provider's event URI is what Google Calendar
     * and AOSP Calendar both resolve). Falls back to [openCalendar] when the id is unknown or nothing handles it.
     */
    fun openCalendarEvent(
        context: Context,
        eventId: Long?,
        beginMillis: Long,
        endMillis: Long,
        source: AppLaunchSource?,
        reduceMotion: Boolean,
    ): Boolean {
        if (eventId != null) {
            val uri = android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, eventId)
            val intent = Intent(Intent.ACTION_VIEW, uri)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            if (start(context, intent, source, reduceMotion)) return true
        }
        return openCalendar(context, source, reduceMotion)
    }

    fun openClock(context: Context, source: AppLaunchSource?, reduceMotion: Boolean): Boolean =
        start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS), source, reduceMotion)

    /**
     * Opens the media app behind the now-playing card: the session's own activity when it gave one (it lands on
     * the player screen), else the app's launcher activity.
     */
    fun openMedia(
        context: Context,
        sessionActivity: android.app.PendingIntent?,
        packageName: String,
        source: AppLaunchSource?,
        reduceMotion: Boolean,
    ): Boolean {
        if (sessionActivity != null && sendNotificationIntent(context, sessionActivity, source, reduceMotion)) {
            return true
        }
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return start(context, launch, source, reduceMotion)
    }

    /**
     * Sends a notification's content or action intent as the shade would. The launcher is in front, so like
     * Launcher3's NotificationInfo it lends the app its right to start an activity (Android 14+ no longer does
     * that unasked); without it most apps' intents would be blocked as background starts.
     */
    fun sendNotificationIntent(
        context: Context,
        intent: android.app.PendingIntent,
        source: AppLaunchSource?,
        reduceMotion: Boolean,
    ): Boolean = runCatching {
        val options = Bundle(launchOptions(context, source, reduceMotion) ?: Bundle.EMPTY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            options.putAll(ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle())
        }
        intent.send(context, 0, null, null, null, null, options)
    }.isSuccess

    fun systemSettings(context: Context): Boolean = start(context, Intent(Settings.ACTION_SETTINGS))

    /**
     * Opens the notification shade. With the opt-in accessibility service on, the public
     * GLOBAL_ACTION_NOTIFICATIONS is used; otherwise (or if it is refused) the hidden StatusBarManager
     * call, which some OEMs and Android versions block. False when both fail.
     */
    fun expandNotifications(context: Context): Boolean =
        LauncherAccessibilityService.openNotifications() || expandNotificationsViaStatusBar(context)

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandNotificationsViaStatusBar(context: Context): Boolean = runCatching {
        val service = context.getSystemService("statusbar") ?: return@runCatching false
        val manager = Class.forName("android.app.StatusBarManager")
        val expand = manager.getMethod("expandNotificationsPanel")
        expand.invoke(service)
        true
    }.getOrDefault(false)

    internal fun start(
        context: Context,
        intent: Intent,
        source: AppLaunchSource? = null,
        reduceMotion: Boolean = false,
    ): Boolean = runCatching {
        if (source != null) intent.sourceBounds = source.bounds
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), launchOptions(context, source, reduceMotion))
    }.isSuccess
}
