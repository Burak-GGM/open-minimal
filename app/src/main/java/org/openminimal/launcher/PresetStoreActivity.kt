package org.openminimal.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle

/** Optional app drawer entry. Turning it off leaves Home and the in-app store available. */
class PresetStoreActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).setAction(ACTION_OPEN))
        finish()
    }

    companion object {
        const val ACTION_OPEN = "org.openminimal.launcher.OPEN_PRESET_STORE"

        fun isVisible(context: Context): Boolean =
            context.packageManager.getComponentEnabledSetting(ComponentName(context, PresetStoreActivity::class.java)) !=
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED

        fun setVisible(context: Context, visible: Boolean) {
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, PresetStoreActivity::class.java),
                if (visible) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
