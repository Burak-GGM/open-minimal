package org.openminimal.launcher.data

/** Checks the persisted settings again when applying an edit queued by the UI. */
internal fun LauncherSettings.editHomeLayout(edit: (LauncherSettings) -> LauncherSettings): LauncherSettings =
    if (lockHomeLayout) this else edit(this)
