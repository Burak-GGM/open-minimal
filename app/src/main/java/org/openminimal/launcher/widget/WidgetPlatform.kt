package org.openminimal.launcher.widget

/** Size handed to the provider while binding, in dp. */
data class WidgetSizeDp(val width: Float, val height: Float)

/**
 * The slice of `AppWidgetHost` and `AppWidgetManager` the launcher uses. The coordinator is written
 * against this so the whole bind/configure/cleanup protocol is unit-tested with a fake.
 *
 * Every id passed in or returned belongs to this launcher's single host id. Implementations must
 * never touch ids of other hosts and must never call `AppWidgetHost.deleteAllHosts()` or `deleteHost()`.
 */
interface WidgetPlatform {
    val sdkInt: Int

    /** An installed provider, or null when its package is gone or the component is disabled. */
    fun provider(provider: String): WidgetProviderSnapshot?

    /** The provider a bound id currently resolves to; null when unbound or the provider is unavailable. */
    fun boundProvider(appWidgetId: Int): WidgetProviderSnapshot?

    fun allocateId(): Int

    /** Releases an id allocated by this host. Must tolerate ids that are already gone. */
    fun deleteId(appWidgetId: Int)

    /** Ids currently held by this launcher's host, or null when the system could not be asked. */
    fun hostIds(): Set<Int>?

    /** Binds without UI. True only when the system already allows it. */
    fun tryBind(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean

    /** Starts the system bind-consent screen. False when it could not be launched. */
    fun launchBindConsent(appWidgetId: Int, provider: String, size: WidgetSizeDp): Boolean

    /** Starts the provider's configuration activity through the host. False when it could not be launched. */
    fun launchConfigure(appWidgetId: Int): Boolean
}
