package org.openminimal.launcher.system

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import org.openminimal.launcher.data.HomeGesturePolicy

/**
 * Opt-in service that only performs global actions for home gestures: lock screen (double-tap) and the
 * notification shade (swipe down). Its config requests no event types and no window content, so Android
 * never delivers anything to it; the callbacks below are empty on purpose. It is inert until the user
 * switches it on in Android's accessibility settings.
 */
class LauncherAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: LauncherAccessibilityService? = null

        /** True while Android has the service bound, so a global action can run right now. */
        val isConnected: Boolean get() = instance != null

        /** Locks the screen (API 28+; minSdk is 29). False when the service is off or Android refuses. */
        fun lockScreen(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false

        /** Pulls down the notification shade through the public API; false when the service is off. */
        fun openNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false
    }
}

/** Checks and opens Android's accessibility settings for [LauncherAccessibilityService]. */
object LockScreenAccess {
    private const val ENABLED_SERVICES_KEY = "enabled_accessibility_services"

    /** Whether the user switched the service on; also true for the moment before Android binds it. */
    fun isEnabled(context: Context): Boolean {
        if (LauncherAccessibilityService.isConnected) return true
        val flat = runCatching { Settings.Secure.getString(context.contentResolver, ENABLED_SERVICES_KEY) }.getOrNull()
        return HomeGesturePolicy.isServiceEnabledInSetting(flat, context.packageName, LauncherAccessibilityService::class.java.name)
    }

    fun openSettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
