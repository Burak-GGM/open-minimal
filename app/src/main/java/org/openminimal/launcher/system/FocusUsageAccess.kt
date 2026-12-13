package org.openminimal.launcher.system

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import org.openminimal.launcher.data.FocusPolicy
import org.openminimal.launcher.data.FocusUsage
import org.openminimal.launcher.data.FocusUsageEvent
import org.openminimal.launcher.data.FocusUsageSnapshot

/** Queried only for opted-in tools. No service, alarm, network or continuous tracking. */
class FocusUsageAccess(private val context: Context) {
    fun isGranted(): Boolean = runCatching {
        context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName,
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun openSettings(): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** Null means unavailable, so denied access never masquerades as zero usage. */
    fun today(now: Long = System.currentTimeMillis()): FocusUsageSnapshot? {
        if (!isGranted()) return null
        return runCatching {
            val start = FocusPolicy.dayStart(now)
            val usage = context.getSystemService(UsageStatsManager::class.java)
            // Look back to seed sessions spanning midnight. Android retains usage events for several days.
            val raw = usage.queryEvents(start - 2 * FocusPolicy.DAY_MILLIS, now) ?: return null
            val event = UsageEvents.Event()
            val events = mutableListOf<FocusUsageEvent>()
            while (raw.hasNextEvent()) {
                raw.getNextEvent(event)
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> events += FocusUsageEvent(event.packageName, event.timeStamp, true, event.className.orEmpty())
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED ->
                        events += FocusUsageEvent(event.packageName, event.timeStamp, false, event.className.orEmpty())
                    UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.SCREEN_NON_INTERACTIVE ->
                        events += FocusUsageEvent("", event.timeStamp, false, clearAll = true)
                }
            }
            FocusUsage.calculate(events, start, now)
        }.getOrNull()
    }
}
