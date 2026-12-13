package org.openminimal.launcher.data

/** What "Copy diagnostics" reports. Deliberately has no field that could hold an app, contact or account. */
data class DiagnosticsInfo(
    val versionName: String,
    val versionCode: Int,
    val isDevBuild: Boolean,
    val androidRelease: String,
    val sdkInt: Int,
    val deviceModel: String,
    val layout: LayoutMode,
    val style: LauncherStyle,
    val gridColumns: Int,
    val gridRows: Int,
)

/** Pure text for Settings > About, kept free of Android types so it unit-tests. */
object Diagnostics {
    /** Plain text, one fact per line, safe to paste into a bug report. */
    fun text(info: DiagnosticsInfo): String = buildString {
        appendLine("OpenMinimal diagnostics")
        appendLine("App version: ${AboutInfo.versionLabel(info.versionName, info.isDevBuild, "Dev")} (${info.versionCode})")
        appendLine("Android: ${info.androidRelease} (API ${info.sdkInt})")
        appendLine("Device: ${info.deviceModel}")
        appendLine("Layout: ${info.layout.name.lowercase()}")
        appendLine("Style: ${info.style.name.lowercase()}")
        append("Grid size: ${info.gridColumns} x ${info.gridRows}")
    }

    fun from(
        settings: LauncherSettings,
        versionName: String,
        versionCode: Int,
        isDevBuild: Boolean,
        androidRelease: String,
        sdkInt: Int,
        deviceModel: String,
    ): String = text(
        DiagnosticsInfo(
            versionName = versionName,
            versionCode = versionCode,
            isDevBuild = isDevBuild,
            androidRelease = androidRelease,
            sdkInt = sdkInt,
            deviceModel = deviceModel,
            layout = settings.layoutMode,
            style = settings.style,
            gridColumns = settings.grid.columns,
            gridRows = settings.grid.rows,
        ),
    )
}

object AboutInfo {
    /** The dev build's version name already ends in `-dev`; show it as "0.1.0 · Dev" next to the plain release name. */
    fun versionLabel(versionName: String, isDevBuild: Boolean, devLabel: String): String {
        if (!isDevBuild) return versionName
        return "${versionName.removeSuffix("-dev")} · $devLabel"
    }

    /** The side-by-side test build installs as `<release id>.dev`. */
    fun isDevBuild(applicationId: String): Boolean = applicationId.endsWith(".dev")

    /** Manufacturer plus model, without repeating the manufacturer when the model already starts with it. */
    fun deviceModel(manufacturer: String, model: String): String {
        val maker = manufacturer.trim()
        val name = model.trim()
        return when {
            name.isEmpty() -> maker.ifEmpty { "unknown" }
            maker.isEmpty() || name.startsWith(maker, ignoreCase = true) -> name
            else -> "$maker $name"
        }
    }
}
