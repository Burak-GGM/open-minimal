package org.openminimal.launcher.data

import java.io.IOException

/**
 * Single choke point for launcher-owned network access. The launcher currently performs no
 * network requests of its own (the only online-adjacent feature is handing a search query to the
 * user's browser); any future networking must go through [requireNetwork] so the Offline Mode
 * switch is respected. This cannot affect third-party apps the user launches.
 */
fun interface NetworkGate {
    fun isNetworkAllowed(): Boolean
}

class OfflineModeException : IOException("Offline mode is enabled")

fun NetworkGate.requireNetwork() {
    if (!isNetworkAllowed()) throw OfflineModeException()
}

suspend inline fun <T> NetworkGate.guarded(block: () -> T): T {
    requireNetwork()
    return block()
}

fun LauncherSettings.networkGate(): NetworkGate = NetworkGate { !offlineMode }
