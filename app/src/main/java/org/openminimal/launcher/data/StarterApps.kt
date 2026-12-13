package org.openminimal.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings

/** Picks sensible first-run favorites (phone, messages, browser, camera, ...) from the installed apps. */
object StarterApps {
    private class Role(val intent: Intent, val knownPackages: List<String> = emptyList())

    /** The four essentials first, then a few extras. Order matters. */
    fun resolve(context: Context, apps: List<AppEntry>): List<String> {
        val pm = context.packageManager
        val essentials = listOf(
            Role(
                Intent(Intent.ACTION_DIAL),
                listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"),
            ),
            Role(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
                listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "com.android.mms"),
            ),
            Role(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
                listOf("org.mozilla.firefox", "org.mozilla.fenix", "com.android.chrome", "com.brave.browser", "com.sec.android.app.sbrowser"),
            ),
            Role(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                listOf("com.google.android.GoogleCamera", "com.android.camera2", "com.android.camera", "com.sec.android.app.camera"),
            ),
        )
        val extras = listOf(
            Role(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY), listOf("com.google.android.apps.photos", "com.android.gallery3d")),
            Role(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)),
            Role(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS), listOf("com.google.android.apps.maps")),
            Role(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)),
            Role(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)),
            Role(Intent(Settings.ACTION_SETTINGS), listOf("com.android.settings")),
        )
        val candidates = (essentials + extras).map { role ->
            // Resolve the selector itself: the outer MAIN/LAUNCHER intent would match every app.
            val query = role.intent.selector ?: role.intent
            val matched = buildList {
                for (flags in intArrayOf(PackageManager.MATCH_DEFAULT_ONLY, 0)) {
                    pm.queryIntentActivities(query, flags).forEach { add(it.activityInfo.packageName) }
                    if (isNotEmpty()) break
                }
            }
            matched + role.knownPackages
        }
        return pick(candidates, apps)
    }

    /**
     * For each role (ordered candidate package names) takes the first installed, visible app that
     * matches, skipping roles nothing matches and apps already taken by an earlier role.
     */
    fun pick(candidatesPerRole: List<List<String>>, apps: List<AppEntry>): List<String> {
        val byPackage = apps.groupBy { it.packageName }
        val taken = linkedSetOf<String>()
        for (packages in candidatesPerRole) {
            val key = packages.firstNotNullOfOrNull { pkg -> byPackage[pkg]?.firstOrNull { it.key !in taken }?.key }
            if (key != null) taken += key
        }
        return taken.toList()
    }
}
