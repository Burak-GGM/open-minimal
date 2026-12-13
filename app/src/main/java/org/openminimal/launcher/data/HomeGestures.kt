package org.openminimal.launcher.data

/** What a home gesture does once the screen state and the lock-screen access are taken into account. */
enum class HomeGestureResult {
    NOTHING,
    OPEN_DRAWER,
    OPEN_SEARCH,
    OPEN_SETTINGS,
    OPEN_NOTIFICATIONS,
    LOCK_SCREEN,

    /** Lock was asked for without the accessibility service: say why once, with a button to its settings. */
    EXPLAIN_LOCK_ACCESS,
}

/**
 * Pure decisions for the empty-space gestures on home. Whether a touch lands on empty space at all is
 * decided by Compose (icons, widgets and folders consume their own touches before the home sees them);
 * [homeBusy] covers the states where even empty space must stay quiet (edit mode, a drag, an open folder).
 */
object HomeGesturePolicy {
    fun doubleTap(
        action: DoubleTapAction,
        homeBusy: Boolean,
        lockAccessConnected: Boolean,
        lockExplained: Boolean,
    ): HomeGestureResult {
        if (homeBusy) return HomeGestureResult.NOTHING
        return when (action) {
            DoubleTapAction.NONE -> HomeGestureResult.NOTHING
            DoubleTapAction.OPEN_DRAWER -> HomeGestureResult.OPEN_DRAWER
            DoubleTapAction.OPEN_SETTINGS -> HomeGestureResult.OPEN_SETTINGS
            DoubleTapAction.OPEN_NOTIFICATIONS -> HomeGestureResult.OPEN_NOTIFICATIONS
            DoubleTapAction.LOCK_SCREEN -> when {
                lockAccessConnected -> HomeGestureResult.LOCK_SCREEN
                // Never nag: the explanation appears once, later taps do nothing until access is granted.
                lockExplained -> HomeGestureResult.NOTHING
                else -> HomeGestureResult.EXPLAIN_LOCK_ACCESS
            }
        }
    }

    fun swipeDown(action: SwipeDownAction): HomeGestureResult = when (action) {
        SwipeDownAction.NONE -> HomeGestureResult.NOTHING
        SwipeDownAction.OPEN_NOTIFICATIONS -> HomeGestureResult.OPEN_NOTIFICATIONS
        SwipeDownAction.OPEN_SEARCH -> HomeGestureResult.OPEN_SEARCH
    }

    fun horizontalSwipe(action: HorizontalSwipeAction, homeBusy: Boolean): HomeGestureResult {
        if (homeBusy) return HomeGestureResult.NOTHING
        return when (action) {
            HorizontalSwipeAction.NONE -> HomeGestureResult.NOTHING
            HorizontalSwipeAction.OPEN_DRAWER -> HomeGestureResult.OPEN_DRAWER
            HorizontalSwipeAction.OPEN_SEARCH -> HomeGestureResult.OPEN_SEARCH
            HorizontalSwipeAction.OPEN_NOTIFICATIONS -> HomeGestureResult.OPEN_NOTIFICATIONS
            HorizontalSwipeAction.OPEN_SETTINGS -> HomeGestureResult.OPEN_SETTINGS
        }
    }

    /**
     * Checks whether [serviceComponent] (flattened, `pkg/cls`, short or full class name) is in Android's
     * colon-separated `enabled_accessibility_services` secure setting.
     */
    fun isServiceEnabledInSetting(enabledServicesFlat: String?, packageName: String, className: String): Boolean {
        if (enabledServicesFlat.isNullOrBlank()) return false
        val full = "$packageName/$className"
        val short = "$packageName/${className.removePrefix(packageName)}"
        return enabledServicesFlat.split(':').any { raw ->
            val entry = raw.trim()
            entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
        }
    }
}
