package org.openminimal.launcher.ui.theme

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.Alignment
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.util.function.Consumer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.openminimal.launcher.data.BlurStrength
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.LauncherStyle

private data class Backdrop(val image: ImageBitmap, val viewport: IntSize)
private data class GlassState(
    val enabled: Boolean = false,
    val liquid: Boolean = false,
    val backdrop: Backdrop? = null,
    val windowOrigin: IntOffset = IntOffset.Zero,
)
private val LocalGlassState = staticCompositionLocalOf { GlassState() }

/** Owns listeners, window flags and the one shared wallpaper sample for static panel chrome. */
@Composable
fun GlassEffects(settings: LauncherSettings, fullScreen: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(WindowManager::class.java) }
    val wallpaper = remember(context) { WallpaperManager.getInstance(context.applicationContext) }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    var crossWindow by remember { mutableStateOf(false) }
    var powerSave by remember { mutableStateOf(power.isPowerSaveMode) }
    var wallpaperRevision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val nextPowerSave = power.isPowerSaveMode
        if (powerSave != nextPowerSave) powerSave = nextPowerSave
        // Only sample wallpaper on resume when the platform actually permits reading it.
        if (Build.VERSION.SDK_INT < 33 || Environment.isExternalStorageManager()) {
            wallpaperRevision++ // The cache checks the id off-thread; unchanged wallpaper is never reprocessed.
        }
    }
    DisposableEffect(manager) {
        val listener = Consumer<Boolean> { crossWindow = it }
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
                crossWindow = manager.isCrossWindowBlurEnabled
            } catch (_: RuntimeException) {
                crossWindow = false
            }
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= 31) {
                runCatching { manager.removeCrossWindowBlurEnabledListener(listener) }
            }
        }
    }
    DisposableEffect(wallpaper, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                powerSave = power.isPowerSaveMode
            }
        }
        val listener = WallpaperManager.OnColorsChangedListener { _: WallpaperColors?, _: Int -> wallpaperRevision++ }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        wallpaper.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            context.unregisterReceiver(receiver)
            wallpaper.removeOnColorsChangedListener(listener)
        }
    }
    val forceOpaque = settings.reduceTransparency || settings.contrastBoost
    val enabled = settings.onboardingCompleted && blurAvailable(
        Build.VERSION.SDK_INT, settings.appearance.blurRequested(settings.style), forceOpaque,
        lowRam, crossWindow, powerSave,
    )
    val density = LocalDensity.current.density
    val windowSize = LocalWindowInfo.current.containerSize
    val bounds = remember(windowSize, manager) {
        // Include system bars; keep the window origin for popup alignment in multi-window mode.
        if (Build.VERSION.SDK_INT >= 30) manager.currentWindowMetrics.bounds
        else android.graphics.Rect(0, 0, windowSize.width, windowSize.height)
    }
    val viewport = IntSize(bounds.width(), bounds.height())
    val strength = settings.appearance.blurStrength
    val artwork = settings.homeBackdrop?.image
    val backdrop by produceState<Backdrop?>(null, enabled, wallpaperRevision, viewport, strength, density, artwork) {
        value = if (enabled && viewport.width > 0 && viewport.height > 0) {
            WallpaperBackdropCache.load(context, artwork, wallpaper, viewport, strength, density)
        } else {
            null
        }
    }
    val window = (context as? Activity)?.window
    DisposableEffect(window, enabled, fullScreen, strength, density) {
        if (window != null && Build.VERSION.SDK_INT >= 31) {
            val originalRadius = window.attributes.blurBehindRadius
            val originalFlag = window.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            val originalDimFlag = window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND
            val originalDimAmount = window.attributes.dimAmount
            val radius = if (enabled && fullScreen) (strength.radiusDp * density).roundToInt() else 0
            // Blur-behind covers the whole display (including the wallpaper surface) without
            // treating a transparent Compose view as an image. Keep FLAG_SHOW_WALLPAPER intact.
            window.attributes = window.attributes.apply {
                blurBehindRadius = radius
                flags = if (radius > 0) flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                else flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                // Keep Android's shared dim/blur surface visible on HOME tasks. With zero dim
                // alpha API 36 can cull this surface even while blurBehindRadius is nonzero.
                if (radius > 0) {
                    flags = flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
                    dimAmount = 0.01f
                }
            }
            onDispose {
                window.attributes = window.attributes.apply {
                    blurBehindRadius = originalRadius
                    flags = (flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()) or originalFlag
                    flags = (flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()) or originalDimFlag
                    dimAmount = originalDimAmount
                }
            }
        } else {
            onDispose { }
        }
    }
    CompositionLocalProvider(
        LocalGlassState provides GlassState(
            enabled, settings.style == LauncherStyle.GLASS && !forceOpaque, backdrop,
            IntOffset(bounds.left, bounds.top),
        ),
        content = content,
    )
}

/** True when the style's blur is on and this device can draw it now (Android 12+, no power saving). */
@Composable
fun backdropBlurEnabled(): Boolean = LocalGlassState.current.enabled

/** Suppress the framework fill only when [frostedPanel] supplies an actual tinted backdrop. */
@Composable
fun frostedContainerColor(tint: Color): Color = when {
    tint.alpha >= 1f -> tint
    LocalGlassState.current.enabled && LocalGlassState.current.backdrop != null -> Color.Transparent
    // Without a blurred backdrop the home (icons, widget text) shows through and fights the panel text.
    else -> tint.copy(alpha = maxOf(tint.alpha, MIN_UNBLURRED_PANEL_ALPHA))
}

private const val MIN_UNBLURRED_PANEL_ALPHA = 0.95f

/** Clip and frost inside Material's translated sheet, never on its pre-offset outer modifier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrostedSheetContent(content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(topStart = tokens.settingsCardCorner, topEnd = tokens.settingsCardCorner)
    Column(
        Modifier
            .fillMaxWidth()
            .frostedPanel(shape, tokens.menuContainer)
            .let { m ->
                val border = if (tokens.contrastBoost) tokens.menuBorder else null
                if (border != null) m.border(tokens.borderWidth, border, shape) else m
            },
    ) {
        BottomSheetDefaults.DragHandle(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = tokens.onContainer.copy(alpha = if (tokens.contrastBoost) 0.75f else 0.28f),
        )
        content()
    }
}

/**
 * A real, wallpaper-aligned backdrop, below the sharp foreground. Never put RenderEffect on the
 * panel's content layer: that blurs its own text/icons, not the wallpaper. No bitmap work here.
 */
@Composable
fun Modifier.frostedPanel(shape: Shape, tint: Color): Modifier {
    val state = LocalGlassState.current
    if ((!state.enabled && !state.liquid) || tint.alpha == 0f) return this
    val backdrop = if (state.enabled && tint.alpha < 1f) state.backdrop else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .clip(shape)
        // Only track screen position when an actual wallpaper backdrop is drawn (never on Android 13+ without storage access).
        .then(if (backdrop != null) Modifier.onGloballyPositioned { origin = it.positionOnScreen() } else Modifier)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val sheen = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent, Color.White.copy(alpha = 0.02f)))
            val edge = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.20f)))
            val stroke = Stroke(1.dp.toPx())
            onDrawWithContent {
                if (backdrop != null) {
                    drawImage(
                        backdrop.image,
                        dstOffset = IntOffset(state.windowOrigin.x - origin.x.roundToInt(), state.windowOrigin.y - origin.y.roundToInt()),
                        dstSize = backdrop.viewport,
                    )
                    drawRect(tint.copy(alpha = max(tint.alpha, 0.55f)))
                }
                drawContent()
                if (state.liquid && tint.alpha < 1f) {
                    drawOutline(outline, sheen)
                    drawOutline(outline, edge, style = stroke)
                }
            }
        }
}

/**
 * At most one downscaled source and three blurred variants. Key includes wallpaper id, viewport
 * and density; scroll/drag/positions never enter it. All wallpaper/bitmap work runs off main.
 */
private object WallpaperBackdropCache {
    private data class Key(val id: Int, val artwork: Int?, val viewport: IntSize, val density: Float)
    private val lock = Mutex()
    private var key: Key? = null
    private var source: Bitmap? = null
    private val variants = mutableMapOf<BlurStrength, Backdrop>()

    @SuppressLint("MissingPermission") // A best-effort read, guarded by SecurityException fallback; no permission request.
    suspend fun load(context: Context, artwork: Int?, manager: WallpaperManager, viewport: IntSize, strength: BlurStrength, density: Float): Backdrop? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                // Android 13 may return a DIFFERENT (default) wallpaper. Never mistake it for
                // the user's wallpaper. Android 14+ denies reads. No broad storage permission.
                if (artwork == null && Build.VERSION.SDK_INT >= 33 && !Environment.isExternalStorageManager()) return@withLock null
                try {
                    if (artwork == null && manager.wallpaperInfo != null) return@withLock null // live wallpaper cannot be sampled faithfully
                    val next = Key(if (artwork == null) manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) else 0, artwork, viewport, density)
                    if (next != key) {
                        key = next
                        source = null
                        variants.clear()
                        // peekDrawable can throw SecurityException even on Android 12. Do not
                        // cache a built-in fallback, request storage access, or block the UI.
                        @Suppress("DEPRECATION")
                        val drawable = (if (artwork == null) manager.peekDrawable() else context.getDrawable(artwork)) ?: return@withLock null
                        val scale = minOf(1f, 320f / max(viewport.width, viewport.height))
                        val width = (viewport.width * scale).roundToInt().coerceAtLeast(1)
                        val height = (viewport.height * scale).roundToInt().coerceAtLeast(1)
                        val sample = createBitmap(width, height)
                        val cover = max(width.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1), height.toFloat() / drawable.intrinsicHeight.coerceAtLeast(1))
                        val w = (drawable.intrinsicWidth.coerceAtLeast(1) * cover).roundToInt()
                        val h = (drawable.intrinsicHeight.coerceAtLeast(1) * cover).roundToInt()
                        drawable.setBounds((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
                        drawable.draw(Canvas(sample))
                        source = sample
                    }
                    variants[strength]?.let { return@withLock it }
                    val original = source ?: return@withLock null
                    withContext(Dispatchers.Default) {
                        val pixels = IntArray(original.width * original.height)
                        original.getPixels(pixels, 0, original.width, 0, 0, original.width, original.height)
                        val sampleScale = original.width.toFloat() / viewport.width
                        val radius = (strength.radiusDp * density * sampleScale / 2f).roundToInt().coerceAtLeast(1)
                        val blurred = Bitmap.createBitmap(
                            blurPixels(pixels, original.width, original.height, radius), original.width, original.height, Bitmap.Config.ARGB_8888,
                        )
                        // Boost only the backdrop chroma; foreground icons and labels stay untouched.
                        val saturated = createBitmap(original.width, original.height)
                        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                            colorFilter = ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(1.12f) })
                        }
                        Canvas(saturated).drawBitmap(blurred, 0f, 0f, paint)
                        blurred.recycle()
                        Backdrop(saturated.asImageBitmap(), viewport).also { variants[strength] = it }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: RuntimeException) {
                    key = null
                    null // Unsupported/OEM-restricted wallpaper: retain the existing translucent panels.
                }
            }
        }
}
