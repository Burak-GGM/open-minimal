package org.openminimal.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Metadata for an installed ADW / Nova / Lawnchair compatible icon pack. */
@Immutable
data class IconPackInfo(
    val packageName: String,
    val label: String,
    val lastUpdateTime: Long,
)

/**
 * Discovers installed third-party icon packs, parses and caches their `appfilter.xml` and
 * drawable catalogs off the main thread, and invalidates caches whenever packages change.
 */
class IconPackRepository(private val context: Context) {
    private val pm = context.packageManager

    private data class CachedFilter(val lastUpdateTime: Long, val filter: IconPackFilter)
    private data class CachedCatalog(val lastUpdateTime: Long, val drawables: List<String>)

    private val filterCache = ConcurrentHashMap<String, CachedFilter>()
    private val catalogCache = ConcurrentHashMap<String, CachedCatalog>()
    private val resourcesCache = ConcurrentHashMap<String, Resources>()
    private val revisionCounter = AtomicLong(1L)

    private val _packs = MutableStateFlow<List<IconPackInfo>>(emptyList())
    val packs: StateFlow<List<IconPackInfo>> = _packs.asStateFlow()

    private val _revision = MutableStateFlow(1L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    /** Refreshes the list of installed icon packs off the main thread. */
    suspend fun refreshPacks(): List<IconPackInfo> = withContext(Dispatchers.Default) {
        val discovered = discoverInstalledPacks()
        val installedByPkg = discovered.associateBy { it.packageName }
        // Evict stale cache entries for uninstalled or updated icon packs.
        filterCache.entries.removeIf { (pkg, cached) ->
            val current = installedByPkg[pkg]
            current == null || current.lastUpdateTime != cached.lastUpdateTime
        }
        catalogCache.entries.removeIf { (pkg, cached) ->
            val current = installedByPkg[pkg]
            current == null || current.lastUpdateTime != cached.lastUpdateTime
        }
        resourcesCache.entries.removeIf { (pkg, _) ->
            val current = installedByPkg[pkg]
            current == null || filterCache[pkg]?.lastUpdateTime != current.lastUpdateTime
        }
        val previous = _packs.value
        _packs.value = discovered
        if (previous != discovered) {
            _revision.value = revisionCounter.incrementAndGet()
        }
        discovered
    }

    /** True when [packageName] is currently cached or listed as an installed icon pack. */
    fun isKnownPack(packageName: String): Boolean =
        filterCache.containsKey(packageName) ||
            catalogCache.containsKey(packageName) ||
            resourcesCache.containsKey(packageName) ||
            _packs.value.any { it.packageName == packageName }

    /** Invalidates cached state after package add/remove/update events. */
    fun invalidate(packageName: String? = null) {
        if (packageName == null) {
            filterCache.clear()
            catalogCache.clear()
            resourcesCache.clear()
        } else {
            filterCache.remove(packageName)
            catalogCache.remove(packageName)
            resourcesCache.remove(packageName)
        }
        _revision.value = revisionCounter.incrementAndGet()
    }

    private fun packResources(packPackage: String): Resources? =
        resourcesCache[packPackage] ?: runCatching { pm.getResourcesForApplication(packPackage) }
            .getOrNull()
            ?.also { resourcesCache[packPackage] = it }

    /** Returns the parsed [IconPackFilter] for [packPackage], loading and caching off the main thread. */
    suspend fun getFilter(packPackage: String): IconPackFilter? = withContext(Dispatchers.Default) {
        filterCache[packPackage]?.let { return@withContext it.filter }
        val lastUpdate = packageLastUpdateTime(packPackage) ?: return@withContext null
        val res = packResources(packPackage) ?: return@withContext null
        val filter = loadFilterFromResources(res, packPackage) ?: IconPackFilter()
        filterCache[packPackage] = CachedFilter(lastUpdate, filter)
        filter
    }

    /** Lists all browsable drawable names in [packPackage] (combining `drawable.xml` and `appfilter.xml`). */
    suspend fun listPackDrawables(packPackage: String): List<String> = withContext(Dispatchers.Default) {
        catalogCache[packPackage]?.let { return@withContext it.drawables }
        val lastUpdate = packageLastUpdateTime(packPackage) ?: return@withContext emptyList()
        val res = packResources(packPackage) ?: return@withContext emptyList()
        val fromCatalog = loadDrawableCatalog(res, packPackage)
        val fromFilter = getFilter(packPackage)?.allDrawables.orEmpty()
        val merged = LinkedHashSet<String>(fromCatalog.size + fromFilter.size).apply {
            addAll(fromCatalog)
            addAll(fromFilter)
        }.toList()
        catalogCache[packPackage] = CachedCatalog(lastUpdate, merged)
        merged
    }

    /** Loads a named drawable from [packPackage]'s resources off the main thread. */
    @SuppressLint("DiscouragedApi")
    suspend fun loadPackDrawable(packPackage: String, drawableName: String): Drawable? =
        withContext(Dispatchers.Default) {
            if (packPackage.isBlank() || drawableName.isBlank()) return@withContext null
            val res = packResources(packPackage) ?: return@withContext null
            val id = res.getIdentifier(drawableName, "drawable", packPackage)
            if (id == 0) return@withContext null
            runCatching {
                res.getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null)
            }.getOrNull() ?: runCatching { res.getDrawable(id, null) }.getOrNull()
        }

    /** Renders a single drawable from [packPackage] into a thumbnail [ImageBitmap] for icon pickers. */
    suspend fun loadPackBitmap(packPackage: String, drawableName: String, sizePx: Int = PREVIEW_PX): ImageBitmap? =
        withContext(Dispatchers.Default) {
            val drawable = loadPackDrawable(packPackage, drawableName) ?: return@withContext null
            renderDrawable(drawable, sizePx)
        }

    /** Loads the icon pack application's own launcher icon as a bitmap. */
    suspend fun loadPackAppIcon(packPackage: String, sizePx: Int = PREVIEW_PX): ImageBitmap? =
        withContext(Dispatchers.Default) {
            val drawable = runCatching { pm.getApplicationIcon(packPackage) }.getOrNull() ?: return@withContext null
            renderDrawable(drawable, sizePx)
        }

    /**
     * Loads up to [count] preview icons for [packPackage], preferring themed icons for the user's
     * [sampleApps] and falling back to drawables listed in the pack.
     */
    suspend fun loadPackPreviews(
        packPackage: String,
        sampleApps: List<AppEntry>,
        count: Int = 4,
    ): List<ImageBitmap> = withContext(Dispatchers.Default) {
        val filter = getFilter(packPackage) ?: return@withContext emptyList()
        val chosenNames = LinkedHashSet<String>()
        val day = DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())
        for (app in sampleApps) {
            if (chosenNames.size >= count) break
            filter.findDrawable(app.key, day)?.let(chosenNames::add)
        }
        if (chosenNames.size < count) {
            for (name in filter.allDrawables) {
                if (chosenNames.size >= count) break
                chosenNames.add(name)
            }
        }
        chosenNames.mapNotNull { name -> loadPackBitmap(packPackage, name, PREVIEW_PX) }
    }

    private fun discoverInstalledPacks(): List<IconPackInfo> {
        val seenPackages = LinkedHashMap<String, ResolveInfo>()
        for (action in ICON_PACK_ACTIONS) {
            val matches = queryIntentActivitiesCompat(Intent(action))
            for (info in matches) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                seenPackages.putIfAbsent(pkg, info)
            }
        }
        val collator = Collator.getInstance(Locale.getDefault())
        return seenPackages.entries
            .mapNotNull { (pkg, resolveInfo) ->
                val lastUpdate = packageLastUpdateTime(pkg) ?: return@mapNotNull null
                val label = runCatching { resolveInfo.loadLabel(pm).toString() }.getOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { pkg }
                IconPackInfo(
                    packageName = pkg,
                    label = label,
                    lastUpdateTime = lastUpdate,
                )
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    @SuppressLint("DiscouragedApi")
    private fun loadFilterFromResources(res: Resources, packPackage: String): IconPackFilter? {
        val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
        if (xmlId != 0) {
            val parsed = runCatching {
                val parser = res.getXml(xmlId)
                try {
                    AppFilterParser.parse(parser)
                } finally {
                    parser.close()
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        val fromAssets = runCatching {
            res.assets.open("appfilter.xml").use { AppFilterParser.parseStream(it) }
        }.getOrNull()
        if (fromAssets != null) return fromAssets

        val rawId = res.getIdentifier("appfilter", "raw", packPackage)
        if (rawId != 0) {
            return runCatching {
                res.openRawResource(rawId).use { AppFilterParser.parseStream(it) }
            }.getOrNull()
        }
        return null
    }

    @SuppressLint("DiscouragedApi")
    private fun loadDrawableCatalog(res: Resources, packPackage: String): List<String> {
        val xmlId = res.getIdentifier("drawable", "xml", packPackage)
        if (xmlId != 0) {
            val parsed = runCatching {
                val parser = res.getXml(xmlId)
                try {
                    AppFilterParser.parseDrawableCatalog(parser)
                } finally {
                    parser.close()
                }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return runCatching {
            res.assets.open("drawable.xml").use { AppFilterParser.parseDrawableCatalogStream(it) }
        }.getOrDefault(emptyList())
    }

    private fun queryIntentActivitiesCompat(intent: Intent): List<ResolveInfo> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())

    private fun packageLastUpdateTime(packageName: String): Long? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L)).lastUpdateTime
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0).lastUpdateTime
        }
    }.getOrNull()

    private fun renderDrawable(drawable: Drawable, size: Int): ImageBitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val safe = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        val iw = safe.intrinsicWidth
        val ih = safe.intrinsicHeight
        if (iw > 0 && ih > 0 && iw != ih) {
            val scale = size.toFloat() / maxOf(iw, ih)
            val w = (iw * scale).roundToInt().coerceAtLeast(1)
            val h = (ih * scale).roundToInt().coerceAtLeast(1)
            val left = (size - w) / 2
            val top = (size - h) / 2
            safe.setBounds(left, top, left + w, top + h)
        } else {
            safe.setBounds(0, 0, size, size)
        }
        safe.draw(canvas)
        return bitmap.asImageBitmap()
    }

    companion object {
        private const val PREVIEW_PX = 112

        val ICON_PACK_ACTIONS: List<String> = listOf(
            "org.adw.launcher.THEMES",
            "org.adw.launcher.icons.ACTION_PICK_ICON",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
            "ch.deletescape.lawnchair.ICONPACK",
            "com.fede.launcher.THEME_ICONPACK",
        )
    }
}
