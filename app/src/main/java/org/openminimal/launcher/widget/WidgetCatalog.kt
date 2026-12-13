package org.openminimal.launcher.widget

import android.app.ActivityManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import org.openminimal.launcher.R
import java.text.Collator
import java.util.Locale

/** One provider as the picker shows it. */
data class PickerEntry(
    val provider: String,
    val packageName: String,
    val appLabel: String,
    val label: String,
    val description: String?,
    val sizing: ProviderSizing,
    /** Non-null for launcher-drawn widgets, which have no provider to bind. */
    val internal: InternalWidget? = null,
    /** Which profile the provider belongs to; the picker lists each profile on its own tab. */
    val tab: PickerTab = PickerTab.PERSONAL,
) {
    val workProfile: Boolean get() = tab == PickerTab.WORK
}

/** Picker tabs. Clone profiles list with Personal, as their apps do in the drawer. */
enum class PickerTab { PERSONAL, WORK, PRIVATE }

/** Providers of one app, sorted for display. */
data class PickerGroup(val appLabel: String, val packageName: String, val entries: List<PickerEntry>)

object WidgetPickerModel {
    /** Groups by app and sorts both levels with the locale's collation. Built-in OpenMinimal widgets appear first. */
    fun group(entries: List<PickerEntry>, locale: Locale = Locale.getDefault()): List<PickerGroup> {
        val collator = Collator.getInstance(locale)
        return entries
            .groupBy { it.packageName }
            .map { (pkg, items) ->
                val hasInternal = items.any { it.internal != null }
                PickerGroup(
                    appLabel = items.first().appLabel,
                    packageName = pkg,
                    entries = if (hasInternal) {
                        items.sortedWith(
                            compareBy<PickerEntry> { it.internal == null }
                                .thenBy { it.internal?.ordinal ?: Int.MAX_VALUE }
                                .thenComparator { a, b -> collator.compare(a.label, b.label) },
                        )
                    } else {
                        items.sortedWith { a, b -> collator.compare(a.label, b.label) }
                    },
                )
            }
            .sortedWith(
                compareBy<PickerGroup> { group -> group.entries.none { it.internal != null } }
                    .thenComparator { a, b -> collator.compare(a.appLabel, b.appLabel) },
            )
    }

    /** Tabs worth showing: Personal always, the others only when they hold widgets (Private only when [showPrivate]). */
    fun tabs(entries: List<PickerEntry>, showPrivate: Boolean): List<PickerTab> = PickerTab.entries.filter { tab ->
        tab == PickerTab.PERSONAL || (tab != PickerTab.PRIVATE || showPrivate) && entries.any { it.tab == tab }
    }

    /** The groups' entries that belong to [tab], without the groups left empty. */
    fun inTab(groups: List<PickerGroup>, tab: PickerTab): List<PickerGroup> = groups.mapNotNull { group ->
        group.entries.filter { it.tab == tab }.takeIf { it.isNotEmpty() }?.let { group.copy(entries = it) }
    }

    /** Label used for the spoken description of a default size. */
    fun spanOf(entry: PickerEntry, grid: WidgetGridSpec, sdkInt: Int): WidgetSpan =
        entry.internal?.let { InternalWidgets.defaultSpan(it, grid) } ?: WidgetSizing.defaultSpan(entry.sizing, grid, sdkInt)

    /**
     * Keeps the groups whose app name matches [query], and in the rest only the widgets whose label
     * matches. Matching is case-insensitive and ignores surrounding space; a blank query keeps everything.
     * A group that matches by its app name keeps all its widgets.
     */
    fun filter(groups: List<PickerGroup>, query: String, locale: Locale = Locale.getDefault()): List<PickerGroup> {
        val q = query.trim().lowercase(locale)
        if (q.isEmpty()) return groups
        return groups.mapNotNull { group ->
            if (group.appLabel.lowercase(locale).contains(q)) return@mapNotNull group
            val matching = group.entries.filter { it.label.lowercase(locale).contains(q) }
            if (matching.isEmpty()) null else group.copy(entries = matching)
        }
    }
}

/**
 * What the picker draws for one provider, best first, as Launcher3's `WidgetCell.applyPreview` chooses:
 * the preview the app generated (API 35+), its `previewLayout` (API 31+), its `previewImage`, its icon.
 */
internal sealed interface WidgetPreview {
    /**
     * Rendered as a non-interactive host view: [views] is a generated preview, or null to inflate the
     * provider's `previewLayout` (see [org.openminimal.launcher.ui.widgets.WidgetPreviewHostView]).
     */
    class Remote(val info: AppWidgetProviderInfo, val views: RemoteViews?) : WidgetPreview

    /** The `previewImage`, rasterized no larger than the picker shows it. */
    class Image(val bitmap: Bitmap) : WidgetPreview

    /** No preview at all: the provider's icon, drawn small in the middle of the widget's outline. */
    class Icon(val bitmap: Bitmap) : WidgetPreview

    data object None : WidgetPreview
}

/** Lists installable providers and loads their previews. Previews are loaded lazily off the main thread. */
internal class WidgetCatalog(private val context: Context, private val platform: AndroidWidgetPlatform) {
    @Volatile
    private var infos: Map<String, AppWidgetProviderInfo> = emptyMap()

    /**
     * Previews survive closing the picker, so reopening it and scrolling back draw at once. Keys carry the
     * provider's APK path, which changes when the app updates, so a new version never shows an old preview.
     */
    private val previews = object : LruCache<String, WidgetPreview>(previewCacheBytes(context)) {
        override fun sizeOf(key: String, value: WidgetPreview): Int = when (value) {
            is WidgetPreview.Image -> value.bitmap.allocationByteCount
            is WidgetPreview.Icon -> value.bitmap.allocationByteCount
            // Generated previews may carry bitmaps of their own; the layout kind is just a reference.
            is WidgetPreview.Remote -> if (value.views != null) REMOTE_PREVIEW_BYTES else 1
            WidgetPreview.None -> 1
        }
    }

    /** Blocking; call from a background dispatcher. */
    fun load(verticalLayout: Boolean = false): List<PickerEntry> {
        val pm = context.packageManager
        val list = platform.installedWithKeys().filter {
            // Providers the app adds itself (pinning) ask hosts to keep them out of the picker.
            it.second.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
        }
        infos = list.toMap()
        // Skip any single provider whose metadata cannot be read instead of failing the whole list.
        return internalEntries(verticalLayout) + list.mapNotNull { (_, info) ->
            val tab = platform.pickerTabOf(info)
            val work = tab == PickerTab.WORK
            val snapshot = runCatching { platform.toSnapshot(info) }.getOrNull() ?: return@mapNotNull null
            if (verticalLayout && !VerticalWidgets.fitsVerticalHome(snapshot.sizing)) return@mapNotNull null
            PickerEntry(
                provider = snapshot.provider,
                packageName = info.provider.packageName,
                appLabel = if (work) workAppLabel(pm, info) else appLabel(pm, info.provider.packageName),
                label = snapshot.label,
                description = description(info),
                sizing = snapshot.sizing,
                tab = tab,
            )
        }
    }

    private fun internalEntries(verticalLayout: Boolean): List<PickerEntry> =
        InternalWidget.entries
            .filter { it.supportsLayout(verticalLayout) }
            .map { kind ->
                PickerEntry(
                    provider = kind.provider,
                    packageName = context.packageName,
                    appLabel = context.getString(R.string.app_name),
                    label = context.getString(org.openminimal.launcher.data.NativeWidgetData.labelRes(kind)),
                    description = context.getString(org.openminimal.launcher.data.NativeWidgetData.descriptionRes(kind)),
                    sizing = InternalWidgets.sizing(kind),
                    internal = kind,
                )
            }

    /** The cached preview of [provider] at this size, or null when it still has to be loaded. Cheap; any thread. */
    fun cachedPreview(provider: String, maxWidthPx: Int, maxHeightPx: Int): WidgetPreview? {
        val info = infos[provider] ?: return WidgetPreview.None
        return previews.get(previewKey(provider, info, maxWidthPx, maxHeightPx))
    }

    /**
     * Blocking; call from a background dispatcher. The best preview of [provider] for a box of [maxWidthPx] x
     * [maxHeightPx] (the widget's size at its default span), cached. Internal widgets draw their own and get [WidgetPreview.None].
     */
    fun preview(provider: String, maxWidthPx: Int, maxHeightPx: Int): WidgetPreview {
        val info = infos[provider] ?: return WidgetPreview.None
        val key = previewKey(provider, info, maxWidthPx, maxHeightPx)
        previews.get(key)?.let { return it }
        val loaded = loadPreview(info, maxWidthPx, maxHeightPx)
        previews.put(key, loaded)
        return loaded
    }

    /** Blocking; [preview] without the rendered kinds, for a preview whose layout failed to inflate. Replaces the cached one. */
    fun staticPreview(provider: String, maxWidthPx: Int, maxHeightPx: Int): WidgetPreview {
        val info = infos[provider] ?: return WidgetPreview.None
        val loaded = loadPreview(info, maxWidthPx, maxHeightPx, rendered = false)
        previews.put(previewKey(provider, info, maxWidthPx, maxHeightPx), loaded)
        return loaded
    }

    private fun previewKey(provider: String, info: AppWidgetProviderInfo, w: Int, h: Int): String {
        // Before API 31 the provider's APK path is not exposed; an updated app's preview then refreshes with the process.
        val apk = if (Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS) info.activityInfo.applicationInfo?.sourceDir else null
        return "$provider|$apk|${w}x$h"
    }

    private fun loadPreview(info: AppWidgetProviderInfo, maxWidthPx: Int, maxHeightPx: Int, rendered: Boolean = true): WidgetPreview {
        if (rendered) {
            generatedPreview(info)?.let { return WidgetPreview.Remote(info, it) }
            if (Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS && info.previewLayout != 0) {
                return WidgetPreview.Remote(info, null)
            }
        }
        val dpi = context.resources.displayMetrics.densityDpi
        try {
            info.loadPreviewImage(context, dpi)?.let { return WidgetPreview.Image(it.rasterize(maxWidthPx, maxHeightPx)) }
        } catch (e: RuntimeException) {
            // A broken preview resource falls through to the icon.
        }
        val iconPx = (ICON_PREVIEW_DP * context.resources.displayMetrics.density).toInt()
        return try {
            info.loadIcon(context, dpi)?.let { WidgetPreview.Icon(it.rasterize(iconPx, iconPx)) } ?: WidgetPreview.None
        } catch (e: RuntimeException) {
            WidgetPreview.None
        }
    }

    /** API 35+: the preview the app generated for the home screen, which Launcher3 prefers over every static one. */
    private fun generatedPreview(info: AppWidgetProviderInfo): RemoteViews? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        if (info.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0) return null
        return try {
            AppWidgetManager.getInstance(context)
                .getWidgetPreview(info.provider, info.profile, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        } catch (e: RuntimeException) {
            // Only the default home may ask; a launcher that is not (yet) default falls back to the static preview.
            null
        }
    }

    private fun Drawable.rasterize(maxWidthPx: Int, maxHeightPx: Int): Bitmap {
        val (w, h) = WidgetPreviewSizing.rasterSize(intrinsicWidth, intrinsicHeight, maxWidthPx, maxHeightPx, RASTER_FALLBACK_PX)
        return toBitmap(w, h)
    }

    /** Blocking; the app icon shown on a group header: the provider's own icon, which defaults to its app's. */
    fun appIcon(provider: String): Drawable? {
        if (InternalWidget.fromProvider(provider) != null) {
            return try {
                context.packageManager.getApplicationIcon(context.packageName)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }
        val info = infos[provider] ?: return null
        return try {
            info.loadIcon(context, context.resources.displayMetrics.densityDpi)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun description(info: AppWidgetProviderInfo): String? =
        if (Build.VERSION.SDK_INT >= WidgetSizing.API_TARGET_CELLS) {
            try {
                info.loadDescription(context)?.toString()?.takeIf { it.isNotBlank() }
            } catch (e: RuntimeException) {
                null
            }
        } else {
            null
        }

    /** The app may exist only in the work profile, so ask the launcher service for that profile. */
    private fun workAppLabel(pm: PackageManager, info: AppWidgetProviderInfo): String = try {
        val apps = context.getSystemService(android.content.pm.LauncherApps::class.java)
        apps.getApplicationInfo(info.provider.packageName, 0, info.profile).loadLabel(pm).toString()
    } catch (e: Exception) {
        info.provider.packageName
    }

    private fun appLabel(pm: PackageManager, packageName: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        // Package visibility can hide the app itself even though the system lists its widget.
        packageName
    }
}

private const val ICON_PREVIEW_DP = 48f
private const val RASTER_FALLBACK_PX = 256
private const val REMOTE_PREVIEW_BYTES = 64 * 1024

/** One sixteenth of the app's memory class, between 4 and 16 MiB: previews are big but only a screenful is visible. */
private fun previewCacheBytes(context: Context): Int {
    val memoryClassMb = context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 128
    return (memoryClassMb / 16).coerceIn(4, 16) * 1024 * 1024
}
