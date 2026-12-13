package org.openminimal.launcher.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Locale

/**
 * Android 13+ keeps a per-app language in system settings, fed by the generated locale config
 * (`androidResources.generateLocaleConfig`). The launcher only links to that screen; it stores no language itself.
 */
object AppLanguageSettings {
    /** `Settings.ACTION_APP_LOCALE_SETTINGS` was added in API 33; older systems have no such screen. */
    fun isSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU

    /** The language the launcher currently draws in: the per-app choice, or the system one. */
    fun currentName(context: Context): String {
        val locale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    // The constant is inlined at compile time and only used behind [isSupported].
    @SuppressLint("InlinedApi")
    fun open(context: Context): Boolean {
        if (!isSupported()) return false
        return runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }
}
