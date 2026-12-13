package org.openminimal.launcher.system

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Wraps the Android 10+ home role so the UI can ask to become the default launcher. */
object HomeRole {
    fun isHeld(context: Context): Boolean {
        val manager = context.getSystemService(RoleManager::class.java) ?: return false
        return manager.isRoleAvailable(RoleManager.ROLE_HOME) && manager.isRoleHeld(RoleManager.ROLE_HOME)
    }

    /** The system role-request dialog, or the home settings page when the role cannot be requested. */
    fun requestIntent(context: Context): Intent {
        val manager = context.getSystemService(RoleManager::class.java)
        return if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_HOME)) {
            manager.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else {
            Intent(Settings.ACTION_HOME_SETTINGS)
        }
    }
}
