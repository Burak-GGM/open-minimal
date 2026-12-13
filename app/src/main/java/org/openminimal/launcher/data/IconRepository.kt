package org.openminimal.launcher.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import androidx.compose.runtime.Immutable

/** Rendering parameters for [IconRepository.icon]. */
@Immutable
data class IconRenderRequest(
    val treatment: ResolvedIconTreatment = ResolvedIconTreatment.NATIVE,
    val shape: ResolvedIconShape = ResolvedIconShape.SYSTEM,
    val monochromeBackgroundArgb: Int = 0,
    val monochromeForegroundArgb: Int = 0,
    val iconPackPackage: String? = null,
    val iconPackMaskUnsupported: Boolean = true,
    val iconPackRevision: Long = 0,
    val customIcon: CustomIconRef? = null,
    /** Local day of month (`1..31`) used by dynamic calendar icons; `0` disables date suffixing. */
    val calendarDay: Int = 0,
    /** Themed icons: synthesize a monochrome icon for apps without a monochrome layer; off keeps their colours. */
    val synthesizeMonochrome: Boolean = true,
    /**
     * [DynamicClockIcon.minuteStamp] for the default clock app's icon, or `0` for every other icon and for none.
     * Only the clock's own cells carry it, so the others are not re-rendered once a minute.
     */
    val clockMinute: Long = 0,
) {
    /** True when this request turns artwork without a monochrome layer into a tinted mask. */
    val synthesizesMonochrome: Boolean get() = treatment == ResolvedIconTreatment.MONOCHROME && synthesizeMonochrome

    fun cacheKey(appKey: String, revision: Long): String = buildString {
        append(appKey).append('|').append(revision)
        append('|').append(treatment.name)
        append('|').append(shape.name)
        if (treatment == ResolvedIconTreatment.MONOCHROME) {
            append('|').append(monochromeBackgroundArgb)
            append('|').append(monochromeForegroundArgb)
            if (!synthesizeMonochrome) append("|nosynth")
        }
        if (iconPackPackage != null) {
            append("|pack=").append(iconPackPackage)
            append(':').append(iconPackRevision)
            append(':').append(if (iconPackMaskUnsupported) '1' else '0')
        }
        when (val icon = customIcon) {
            is CustomIconRef.Pack -> append("|custom=").append(icon.packPackage)
                .append('/').append(icon.drawableName).append(':').append(iconPackRevision)
            is CustomIconRef.Gallery -> append("|gallery=").append(icon.id)
            null -> Unit
        }
        if (calendarDay > 0) {
            append("|day=").append(calendarDay)
        }
        if (clockMinute > 0) {
            append("|min=").append(clockMinute)
        }
    }
}

/**
 * Renders app icons into cached bitmaps according to [IconRenderRequest].
 *
 * - Per-app [CustomIconRef] overrides take highest priority.
 * - Active ADW / Nova / Lawnchair icon packs theme matched apps and optionally mask unthemed apps
 *   using `iconback`, `iconmask`, `iconupon`, and `scale`.
 * - [ResolvedIconTreatment.NATIVE] + [ResolvedIconShape.SYSTEM] renders original Android icons
 *   as-is (using the system adaptive mask and leaving non-adaptive icons unboxed).
 * - [ResolvedIconTreatment.STYLED] masks icons to the chosen shape with a neutral legacy backdrop.
 * - [ResolvedIconTreatment.MONOCHROME] uses Android 13+ [AdaptiveIconDrawable.getMonochrome]
 *   tinted with theme colors when available, otherwise synthesizes a tinted monochrome mask from
 *   the icon's foreground luminance (see [MonochromeIconSynthesizer]).
 */
class IconRepository(
    private val apps: AppRepository,
    private val iconPacks: IconPackRepository? = null,
    memoryClassMb: Int = 128,
    private val shortcuts: PinnedShortcutRepository? = null,
    private val calendarIcons: DynamicCalendarIconProvider? = null,
    private val loadGalleryIcon: ((String) -> Bitmap?)? = null,
    private val clockIcons: DynamicClockIconProvider? = null,
) {
    private val cache = object : LruCache<String, ImageBitmap>(iconCacheBytes(memoryClassMb)) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }

    private val renderLocks = Array(32) { Mutex() }
    private val generation = AtomicLong()
    private val cacheWrites = Any()

    /** Fast cache-only lookup for a newly composed cell; never loads a drawable on the UI thread. */
    fun cached(appKey: String, request: IconRenderRequest, revision: Long): ImageBitmap? =
        cache.get(request.cacheKey(appKey, revision))

    suspend fun icon(appKey: String, request: IconRenderRequest, revision: Long = 0): ImageBitmap? {
        val cacheKey = request.cacheKey(appKey, revision)
        cache.get(cacheKey)?.let { return it }
        val epoch = generation.get()
        return withContext(Dispatchers.Default) {
            // Coalesce a preview, a visible cell and prefetch requesting the same rendered icon.
            renderLocks[(cacheKey.hashCode() and Int.MAX_VALUE) % renderLocks.size].withLock {
                cache.get(cacheKey)?.let { return@withLock it }
                val renderedBitmap = resolveAndRender(appKey, request) ?: return@withLock null
                // Upload the texture now, on this worker, so the first frame that draws the icon does not
                // pay for it on the RenderThread in the middle of a fling.
                val badgeKey = PinnedShortcutKey.decode(appKey)?.let { apps.appKeyFor(it.packageName, it.serial) } ?: appKey
                val image = apps.badgeIcon(badgeKey, renderedBitmap).also { it.prepareToDraw() }.asImageBitmap()
                synchronized(cacheWrites) { if (epoch == generation.get()) cache.put(cacheKey, image) }
                image
            }
        }
    }

    /** Non-blocking read of the resolved dynamic clock package name, safe during composition. */
    fun cachedClockPackage(): String? = clockIcons?.cachedClockPackage()

    /** Resolves the dynamic clock package name off the main thread, or null when unavailable. */
    fun resolveClockPackage(): String? = clockIcons?.resolveClockPackage()

    /** True when [appKey] is the default clock app and its icon can show hands (see [IconRenderRequest.clockMinute]). */
    fun isDynamicClock(appKey: String): Boolean = clockIcons?.isClock(appKey) == true

    /** True when a clock app that can draw hands is installed, so a once-a-minute tick is worth running. */
    fun hasDynamicClock(): Boolean = clockIcons?.available() == true

    private suspend fun resolveAndRender(appKey: String, request: IconRenderRequest): Bitmap? {
        val packs = iconPacks
        when (val custom = request.customIcon) {
            is CustomIconRef.Gallery -> {
                val bitmap = loadGalleryIcon?.invoke(custom.id)
                if (bitmap != null) return renderGalleryIcon(bitmap, request)
            }
            is CustomIconRef.Pack -> {
                val drawable = packs?.loadPackDrawable(custom.packPackage, custom.drawableName)
                if (drawable != null) return renderPackDrawable(drawable, request)
            }
            null -> Unit
        }

        PinnedShortcutKey.decode(appKey)?.let { return renderShortcut(appKey, it, request) }

        val day = request.calendarDay.takeIf { it in 1..31 }
            ?: DynamicCalendarIcon.dayOfMonth(System.currentTimeMillis())

        val activePack = request.iconPackPackage
        if (activePack != null && packs != null) {
            val filter = packs.getFilter(activePack)
            if (filter != null) {
                val calendarPrefix = filter.findCalendarPrefix(appKey)
                if (calendarPrefix != null) {
                    for (candidate in DynamicCalendarIcon.packDrawableCandidates(calendarPrefix, day)) {
                        val packDrawable = packs.loadPackDrawable(activePack, candidate)
                        if (packDrawable != null) {
                            return renderPackDrawable(packDrawable, request)
                        }
                    }
                }
                val mappedDrawableName = filter.findDrawable(appKey)
                if (mappedDrawableName != null) {
                    val packDrawable = packs.loadPackDrawable(activePack, mappedDrawableName)
                    if (packDrawable != null) {
                        return renderPackDrawable(packDrawable, request)
                    }
                }
                if (request.iconPackMaskUnsupported && filter.hasMasking) {
                    val baseDrawable = loadBaseAppDrawable(appKey, day) ?: return null
                    val masked = renderPackMasked(appKey, baseDrawable, activePack, filter, packs)
                    return if (request.synthesizesMonochrome) {
                        desaturateBitmap(masked, request)
                    } else {
                        masked
                    }
                }
            }
        }

        // The default clock app, hands set to the minute asked for; any miss falls through to its ordinary icon.
        if (request.clockMinute > 0) {
            clockIcons?.loadIcon(appKey, DynamicClockIcon.millisOfStamp(request.clockMinute))
                ?.let { return render(it, request, isolated = true) }
        }

        val drawable = loadBaseAppDrawable(appKey, day) ?: return null
        return render(drawable, request)
    }

    private fun loadBaseAppDrawable(appKey: String, dayOfMonth: Int): Drawable? =
        calendarIcons?.loadIcon(appKey, dayOfMonth) ?: apps.loadIcon(appKey)

    /**
     * A pinned shortcut: its own icon in the current treatment with the owning app's icon as a badge in the
     * bottom corner, as Launcher3's `BaseIconFactory.badgeWithDrawable` draws deep shortcuts. Without any
     * shortcut icon (never seen on this device) the app's icon stands in, unbadged.
     */
    private fun renderShortcut(key: String, decoded: PinnedShortcutKey.Decoded, request: IconRenderRequest): Bitmap? {
        val ownerKey = apps.appKeyFor(decoded.packageName, decoded.serial)
        val ownerIcon = ownerKey?.let(apps::loadIcon)
        val own = shortcuts?.loadIcon(key) ?: return ownerIcon?.let { render(it, request) }
        val bitmap = render(own, request)
        if (ownerIcon == null) return bitmap
        val badge = render(ownerIcon, request.copy(iconPackPackage = null, customIcon = null))
        val size = bitmap.width
        val badgeSize = (size * SHORTCUT_BADGE_SCALE).toInt()
        val result = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(result).drawBitmap(
            badge,
            null,
            android.graphics.Rect(size - badgeSize, size - badgeSize, size, size),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
        )
        return result
    }

    /**
     * Renders and caches every icon of [requests] (typically the whole drawer, in display order) on worker
     * threads, a few at a time, so scrolling only ever finds finished bitmaps. The cache grows to hold them
     * all: a launcher whose icons are evicted while the user flings re-renders them on every pass.
     */
    suspend fun preload(requests: List<Pair<String, Long>>, requestFor: (String) -> IconRenderRequest) {
        ensureCapacityFor(requests.size)
        for (chunk in requests.chunked(PRELOAD_PARALLELISM)) {
            coroutineScope {
                for ((key, revision) in chunk) launch { icon(key, requestFor(key), revision) }
            }
        }
    }

    private fun ensureCapacityFor(iconCount: Int) {
        val wanted = (iconCount.toLong() * RENDER_PX * RENDER_PX * 4 * 5 / 4).coerceAtMost(MAX_PRELOAD_CACHE_BYTES).toInt()
        if (wanted > cache.maxSize()) cache.resize(wanted)
    }

    fun clear() {
        calendarIcons?.invalidate()
        clockIcons?.invalidate()
        synchronized(cacheWrites) {
            generation.incrementAndGet()
            cache.evictAll()
        }
    }

    /**
     * Evicts only cached icons belonging to [packageName] (its activities, pinned shortcuts, or custom pack icons),
     * keeping every other cached bitmap warm when a single app updates in the background.
     */
    fun evictPackage(packageName: String) {
        calendarIcons?.invalidate()
        clockIcons?.invalidate()
        synchronized(cacheWrites) {
            generation.incrementAndGet()
            val keysToRemove = cache.snapshot().keys.filter { key ->
                key.startsWith("$packageName/") ||
                    key.contains("@$packageName/") ||
                    key.contains("|$packageName/") ||
                    key.contains(":$packageName:") ||
                    key.contains("|pack=$packageName:") ||
                    key.contains("|custom=$packageName/")
            }
            for (k in keysToRemove) cache.remove(k)
        }
    }

    private fun renderGalleryIcon(source: Bitmap, request: IconRenderRequest): Bitmap {
        val size = RENDER_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        if (request.treatment != ResolvedIconTreatment.MONOCHROME && request.shape != ResolvedIconShape.SYSTEM) {
            canvas.clipPath(shapeMaskPath(size, request.shape))
        }
        canvas.drawBitmap(source, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        source.recycle()
        return if (request.synthesizesMonochrome) desaturateBitmap(bitmap, request) else bitmap
    }

    private fun renderPackDrawable(drawable: Drawable, request: IconRenderRequest): Bitmap {
        val size = RENDER_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val safe = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        if (request.treatment == ResolvedIconTreatment.MONOCHROME) {
            renderMonochrome(canvas, safe, size, request)
            return bitmap
        }
        if (request.shape != ResolvedIconShape.SYSTEM) {
            canvas.clipPath(shapeMaskPath(size, request.shape))
        }
        when {
            safe !is AdaptiveIconDrawable -> drawNormalized(canvas, safe, size)
            request.shape == ResolvedIconShape.SYSTEM -> drawFitted(canvas, safe, inset = 0, extent = size)
            else -> drawAdaptiveLayers(canvas, safe, size)
        }
        return bitmap
    }

    private suspend fun renderPackMasked(
        appKey: String,
        original: Drawable,
        packPackage: String,
        filter: IconPackFilter,
        packs: IconPackRepository,
    ): Bitmap {
        val size = RENDER_PX
        val result = createBitmap(size, size)
        val canvas = Canvas(result)

        // 1. Background card (deterministic selection per appKey).
        if (filter.iconBacks.isNotEmpty()) {
            val backIndex = abs(appKey.hashCode()) % filter.iconBacks.size
            val backDrawable = packs.loadPackDrawable(packPackage, filter.iconBacks[backIndex])
            if (backDrawable != null) {
                val safeBack = backDrawable.constantState?.newDrawable()?.mutate() ?: backDrawable
                drawFitted(canvas, safeBack, inset = 0, extent = size)
            }
        }

        // 2. Scaled original icon, optionally masked by iconmask.
        val iconLayer = createBitmap(size, size)
        val iconCanvas = Canvas(iconLayer)
        val safeOrig = original.constantState?.newDrawable()?.mutate() ?: original
        val scaledExtent = (size * filter.scale).roundToInt().coerceIn(size / 4, size)
        val inset = (size - scaledExtent) / 2
        drawFitted(iconCanvas, safeOrig, inset = inset, extent = scaledExtent)

        val maskName = filter.iconMask
        if (maskName != null) {
            val maskDrawable = packs.loadPackDrawable(packPackage, maskName)
            if (maskDrawable != null) {
                val maskBitmap = createBitmap(size, size)
                val maskCanvas = Canvas(maskBitmap)
                val safeMask = maskDrawable.constantState?.newDrawable()?.mutate() ?: maskDrawable
                drawFitted(maskCanvas, safeMask, inset = 0, extent = size)
                // Standard ADW iconmask has opaque pixels outside and transparent center (DST_OUT);
                // inverted packs have opaque center and transparent corners (DST_IN).
                val centerAlpha = Color.alpha(maskBitmap[size / 2, size / 2])
                val cornerAlpha = Color.alpha(maskBitmap[0, 0])
                val mode = if (centerAlpha > 128 && cornerAlpha < 128) PorterDuff.Mode.DST_IN else PorterDuff.Mode.DST_OUT
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(mode)
                }
                iconCanvas.drawBitmap(maskBitmap, 0f, 0f, maskPaint)
                maskBitmap.recycle()
            }
        }

        canvas.drawBitmap(iconLayer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        iconLayer.recycle()

        // 3. Foreground overlay (glass sheen, rim, shadow).
        val uponName = filter.iconUpon
        if (uponName != null) {
            val uponDrawable = packs.loadPackDrawable(packPackage, uponName)
            if (uponDrawable != null) {
                val safeUpon = uponDrawable.constantState?.newDrawable()?.mutate() ?: uponDrawable
                drawFitted(canvas, safeUpon, inset = 0, extent = size)
            }
        }
        return result
    }

    private fun desaturateBitmap(source: Bitmap, request: IconRenderRequest): Bitmap {
        val size = source.width
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        if (request.shape != ResolvedIconShape.SYSTEM) {
            canvas.clipPath(shapeMaskPath(size, request.shape))
        }
        canvas.drawColor(request.monochromeBackgroundArgb)
        val pixels = IntArray(size * size)
        source.getPixels(pixels, 0, size, 0, 0, size, size)
        source.recycle()
        val monoPixels = MonochromeIconSynthesizer.toMonochromePixels(
            pixels = pixels,
            width = size,
            height = size,
            foregroundArgb = request.monochromeForegroundArgb,
        )
        val tinted = createBitmap(size, size)
        tinted.setPixels(monoPixels, 0, size, 0, 0, size, size)
        canvas.drawBitmap(tinted, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        tinted.recycle()
        return out
    }

    /** [isolated]: the drawable is freshly loaded and owned here, and its state (the clock's levels) must not be copied away. */
    private fun render(drawable: Drawable, request: IconRenderRequest, isolated: Boolean = false): Bitmap {
        val size = RENDER_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val safe = if (isolated) drawable else drawable.constantState?.newDrawable()?.mutate() ?: drawable
        when (request.treatment) {
            ResolvedIconTreatment.NATIVE -> renderNative(canvas, safe, size, request.shape)
            ResolvedIconTreatment.STYLED -> renderStyled(canvas, safe, size, request.shape)
            ResolvedIconTreatment.MONOCHROME -> renderMonochrome(canvas, safe, size, request)
        }
        return bitmap
    }

    private fun renderNative(canvas: Canvas, drawable: Drawable, size: Int, shape: ResolvedIconShape) {
        if (shape == ResolvedIconShape.SYSTEM) {
            if (drawable is AdaptiveIconDrawable) {
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
            } else {
                drawNormalized(canvas, drawable, size)
            }
            return
        }
        canvas.clipPath(shapeMaskPath(size, shape))
        if (drawable is AdaptiveIconDrawable) {
            drawAdaptiveLayers(canvas, drawable, size)
        } else {
            drawNormalized(canvas, drawable, size)
        }
    }

    /**
     * Draws a legacy (non-adaptive) icon as large as an adaptive one looks, with Launcher3's normalization: its
     * visible area is measured and scaled to Launcher3's target. Launcher3 draws adaptive icons at
     * [IconNormalizer.ICON_VISIBLE_AREA_FACTOR] of the box and ours fill it, so the scale is taken relative to that.
     */
    private fun drawNormalized(canvas: Canvas, drawable: Drawable, size: Int) {
        val extent = (size * legacyScale(drawable, size)).roundToInt().coerceIn(1, size)
        drawFitted(canvas, drawable, inset = (size - extent) / 2, extent = extent)
    }

    private fun legacyScale(drawable: Drawable, size: Int): Float {
        val mask = createBitmap(size, size)
        drawFitted(Canvas(mask), drawable, inset = 0, extent = size)
        val pixels = IntArray(size * size)
        mask.getPixels(pixels, 0, size, 0, 0, size, size)
        mask.recycle()
        val alpha = ByteArray(pixels.size) { (pixels[it] ushr 24).toByte() }
        val scale = IconNormalizer.scale(alpha, size, size) / IconNormalizer.ICON_VISIBLE_AREA_FACTOR
        return scale.coerceAtMost(1f)
    }

    private fun renderStyled(canvas: Canvas, drawable: Drawable, size: Int, shape: ResolvedIconShape) {
        if (shape == ResolvedIconShape.SYSTEM && drawable is AdaptiveIconDrawable) {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            return
        }
        canvas.clipPath(shapeMaskPath(size, shape))
        if (drawable is AdaptiveIconDrawable) {
            drawAdaptiveLayers(canvas, drawable, size)
        } else {
            canvas.drawColor(LEGACY_BACKDROP)
            val inset = (size * LEGACY_INSET).toInt()
            drawFitted(canvas, drawable, inset = inset, extent = size - inset * 2)
        }
    }

    private fun renderMonochrome(canvas: Canvas, drawable: Drawable, size: Int, request: IconRenderRequest) {
        val hasMonochromeLayer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            drawable is AdaptiveIconDrawable && drawable.monochrome != null
        if (!hasMonochromeLayer && !request.synthesizeMonochrome) {
            // Like the Pixel Launcher's themed icons: an app that does not ship a monochrome layer stays as it is.
            renderNative(canvas, drawable, size, request.shape)
            return
        }
        val mask = if (request.shape == ResolvedIconShape.SYSTEM && drawable is AdaptiveIconDrawable) {
            drawable.setBounds(0, 0, size, size)
            val systemMask = Path(drawable.iconMask)
            if (!systemMask.isEmpty) systemMask else shapeMaskPath(size, ResolvedIconShape.CIRCLE)
        } else {
            shapeMaskPath(size, request.shape)
        }
        canvas.clipPath(mask)

        val monoLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable is AdaptiveIconDrawable) {
            drawable.monochrome
        } else {
            null
        }

        if (monoLayer != null) {
            canvas.drawColor(request.monochromeBackgroundArgb)
            val tinted = monoLayer.constantState?.newDrawable()?.mutate() ?: monoLayer.mutate()
            tinted.colorFilter = PorterDuffColorFilter(request.monochromeForegroundArgb, PorterDuff.Mode.SRC_IN)
            val layer = (size * 108f / 72f).toInt()
            val offset = -(layer - size) / 2
            drawLayer(canvas, tinted, offset, layer)
        } else {
            canvas.drawColor(request.monochromeBackgroundArgb)
            val source = createBitmap(size, size)
            val sourceCanvas = Canvas(source)
            val pixels = IntArray(size * size)
            if (drawable is AdaptiveIconDrawable) {
                val fg = drawable.foreground
                if (fg != null) {
                    val layer = (size * 108f / 72f).toInt()
                    val offset = -(layer - size) / 2
                    drawLayer(sourceCanvas, fg, offset, layer)
                    source.getPixels(pixels, 0, size, 0, 0, size, size)
                }
                if (!MonochromeIconSynthesizer.hasVisiblePixels(pixels)) {
                    source.eraseColor(Color.TRANSPARENT)
                    drawAdaptiveLayers(sourceCanvas, drawable, size)
                    source.getPixels(pixels, 0, size, 0, 0, size, size)
                }
            } else {
                val inset = (size * LEGACY_INSET).toInt()
                drawFitted(sourceCanvas, drawable, inset = inset, extent = size - inset * 2)
                source.getPixels(pixels, 0, size, 0, 0, size, size)
            }
            source.recycle()
            val monoPixels = MonochromeIconSynthesizer.toMonochromePixels(
                pixels = pixels,
                width = size,
                height = size,
                foregroundArgb = request.monochromeForegroundArgb,
            )
            val tinted = createBitmap(size, size)
            tinted.setPixels(monoPixels, 0, size, 0, 0, size, size)
            canvas.drawBitmap(tinted, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
            tinted.recycle()
        }
    }

    private fun shapeMaskPath(size: Int, shape: ResolvedIconShape): Path = Path().apply {
        if (shape == ResolvedIconShape.SQUIRCLE || shape == ResolvedIconShape.TEARDROP) {
            moveTo(size / 2f, 0f)
            for (curve in IconOutline.forShape(shape)) {
                cubicTo(
                    curve.control1X * size, curve.control1Y * size,
                    curve.control2X * size, curve.control2Y * size,
                    curve.endX * size, curve.endY * size,
                )
            }
            close()
        } else {
            val radius = size * shape.cornerFraction
            addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, Path.Direction.CW)
        }
    }

    private fun drawAdaptiveLayers(canvas: Canvas, drawable: AdaptiveIconDrawable, size: Int) {
        // Adaptive layers are 108dp with a 72dp visible window in the centre.
        val layer = (size * 108f / 72f).toInt()
        val offset = -(layer - size) / 2
        drawable.background?.let { drawLayer(canvas, it, offset, layer) }
        drawable.foreground?.let { drawLayer(canvas, it, offset, layer) }
    }

    private fun drawFitted(canvas: Canvas, drawable: Drawable, inset: Int, extent: Int) {
        val iw = drawable.intrinsicWidth
        val ih = drawable.intrinsicHeight
        if (iw > 0 && ih > 0 && iw != ih) {
            val scale = extent.toFloat() / maxOf(iw, ih)
            val w = (iw * scale).roundToInt().coerceAtLeast(1)
            val h = (ih * scale).roundToInt().coerceAtLeast(1)
            val left = inset + (extent - w) / 2
            val top = inset + (extent - h) / 2
            drawable.setBounds(left, top, left + w, top + h)
            drawable.draw(canvas)
        } else {
            drawLayer(canvas, drawable, inset, extent)
        }
    }

    private fun drawLayer(canvas: Canvas, layer: Drawable, offset: Int, extent: Int) {
        layer.setBounds(offset, offset, offset + extent, offset + extent)
        layer.draw(canvas)
    }

    private companion object {
        const val RENDER_PX = 160

        /** Launcher3 `BaseIconFactory.ICON_BADGE_SCALE`: the app badge on a deep shortcut icon. */
        const val SHORTCUT_BADGE_SCALE = 0.444f
        const val PRELOAD_PARALLELISM = 3
        const val MAX_PRELOAD_CACHE_BYTES = 64L * 1024 * 1024
        const val LEGACY_INSET = 0.1f
        const val LEGACY_BACKDROP = 0xFFF4F4F6.toInt()
    }
}

/** One eighth of the ordinary app heap, clamped to 4–32 MiB for small and large heaps. */
internal fun iconCacheBytes(memoryClassMb: Int): Int = (memoryClassMb / 8).coerceIn(4, 32) * 1024 * 1024
