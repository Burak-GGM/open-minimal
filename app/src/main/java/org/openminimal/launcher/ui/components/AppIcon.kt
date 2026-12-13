package org.openminimal.launcher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import org.openminimal.launcher.data.ImmutableList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.IconRenderRequest
import org.openminimal.launcher.data.IconRepository
import org.openminimal.launcher.data.ResolvedIconShape
import org.openminimal.launcher.data.NotificationDotAggregator
import org.openminimal.launcher.ui.theme.IconTile
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.StyleTokens

/** Which icons Focus draws in greyscale right now: all of them, or only the apps chosen one by one. */
@Immutable
data class FocusGrayscaleConfig(val all: Boolean = false, val appKeys: Set<String> = emptySet()) {
    fun applies(appKey: String): Boolean = all || appKey in appKeys
}

val LocalFocusGrayscale = staticCompositionLocalOf { FocusGrayscaleConfig() }

val LocalIconRepository = staticCompositionLocalOf<IconRepository> { error("IconRepository not provided") }

/**
 * The rendered icon as a state that cells read only while drawing. A cache hit costs one `remember` and no
 * coroutine; a miss launches one load, and its late result invalidates just the draw of the fixed-size
 * icon box, never composition or layout of the cell.
 */
@Composable
private fun rememberAppIconState(
    app: AppEntry,
    tokens: StyleTokens,
    iconOverrides: IconOverlayConfig = LocalIconOverrides.current,
): State<ImageBitmap?> {
    val icons = LocalIconRepository.current
    val customIcon = iconOverrides.perAppIcons[app.key]
    // Only the default clock app's icon follows the minute tick; non-clock cells never subscribe to it or do IPC.
    val clockState = LocalClockIcon.current
    val clockMinute by remember(clockState, app.packageName, app.isShortcut) {
        derivedStateOf { if (!app.isShortcut) clockState.minuteFor(app.packageName) else 0L }
    }
    val request = remember(
        tokens.iconTreatment,
        tokens.iconShape,
        tokens.monochromeIconBackground,
        tokens.monochromeIconForeground,
        iconOverrides.iconPackPackage,
        iconOverrides.iconPackMaskUnsupported,
        iconOverrides.iconPackRevision,
        iconOverrides.calendarDay,
        iconOverrides.synthesizeMonochrome,
        customIcon,
        clockMinute,
    ) {
        iconRenderRequest(app.key, tokens, iconOverrides).copy(clockMinute = clockMinute)
    }
    val cached = remember(icons, app.key, app.iconRevision, request) { icons.cached(app.key, request, app.iconRevision) }
    val bitmap = remember(icons, app.key, app.iconRevision, request) { mutableStateOf(cached) }
    if (cached == null) {
        LaunchedEffect(icons, app.key, app.iconRevision, request) {
            bitmap.value = icons.icon(app.key, request, app.iconRevision)
        }
    }
    return bitmap
}

private val GrayscaleFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Launcher3 draws disabled icons at half opacity on top of the desaturation. */
private const val DISABLED_ICON_ALPHA = 0.5f

/** Draws [icon] (or a rounded placeholder while it loads) filling the box, reading the state in the draw phase only. */
private fun Modifier.drawAppIcon(
    icon: State<ImageBitmap?>,
    placeholder: Color,
    iconShape: ResolvedIconShape,
    grayscale: Boolean,
    alpha: Float = 1f,
): Modifier =
    drawWithCache {
        var cachedOutline: Outline? = null
        onDrawBehind {
            val image = icon.value
            if (image == null) {
                val outline = cachedOutline ?: iconShape.composeShape().createOutline(size, layoutDirection, this)
                    .also { cachedOutline = it }
                drawOutline(outline, placeholder)
            } else {
                drawImage(
                    image,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    alpha = alpha,
                    colorFilter = if (grayscale) GrayscaleFilter else null,
                )
            }
        }
    }

private fun iconRenderRequest(key: String, tokens: StyleTokens, overrides: IconOverlayConfig) = IconRenderRequest(
    treatment = tokens.iconTreatment,
    shape = tokens.iconShape,
    monochromeBackgroundArgb = tokens.monochromeIconBackground.toArgb(),
    monochromeForegroundArgb = tokens.monochromeIconForeground.toArgb(),
    iconPackPackage = overrides.iconPackPackage,
    iconPackMaskUnsupported = overrides.iconPackMaskUnsupported,
    iconPackRevision = overrides.iconPackRevision,
    customIcon = overrides.perAppIcons[key],
    calendarDay = overrides.calendarDay,
    synthesizeMonochrome = overrides.synthesizeMonochrome,
)

/**
 * Render every drawer icon off the main thread, in display order, with exactly the same request/cache as
 * app and folder cells, so a fling only ever finds finished bitmaps.
 */
@Composable
fun PrefetchDrawerIcons(apps: ImmutableList<AppEntry>) {
    val icons = LocalIconRepository.current
    val tokens = LocalStyleTokens.current
    val overrides = LocalIconOverrides.current
    val clockState = LocalClockIcon.current
    LaunchedEffect(icons, apps, tokens.iconTreatment, tokens.iconShape,
        tokens.monochromeIconBackground, tokens.monochromeIconForeground, overrides) {
        val clockPkg = icons.resolveClockPackage()
        val minute = clockState.minute.value
        val byKey = apps.associate { it.key to it.packageName }
        icons.preload(apps.map { it.key to it.iconRevision }) { key ->
            val base = iconRenderRequest(key, tokens, overrides)
            if (clockPkg != null && byKey[key] == clockPkg) base.copy(clockMinute = minute) else base
        }
    }
}

/**
 * An app icon rendered with [tokens]'s resolved treatment, shape, tile framing, active icon pack,
 * per-app custom icon override, and optional notification dot. Decorative: the label carries the meaning.
 */
@Composable
fun AppIcon(
    app: AppEntry,
    size: Dp,
    modifier: Modifier = Modifier,
    tokens: StyleTokens = LocalStyleTokens.current,
    showNotificationDot: Boolean = true,
    iconOverrides: IconOverlayConfig = LocalIconOverrides.current,
    notificationDots: NotificationDotConfig = LocalNotificationDots.current,
    notificationCountOverride: Int? = null,
) {
    val bitmap = rememberAppIconState(app, tokens, iconOverrides)
    val unreadCount = notificationCountOverride ?: rememberNotificationCount(
        app = app,
        config = notificationDots,
        enabled = showNotificationDot,
    )
    // A disabled pinned shortcut is greyed out and faded, like Launcher3's FastBitmapDrawable disabled state.
    val grayscale = LocalFocusGrayscale.current.applies(app.key) || app.disabled
    Box(modifier.size(size)) {
        IconFrame(Modifier, size, tokens) { inner ->
            Spacer(
                Modifier
                    .size(inner)
                    .drawAppIcon(
                        bitmap,
                        tokens.colorScheme.surfaceVariant,
                        tokens.iconShape,
                        grayscale,
                        if (app.disabled) DISABLED_ICON_ALPHA else 1f,
                    ),
            )
        }
        if (unreadCount > 0) {
            // Read in its own scope: the tint follows the icon bitmap without recomposing the icon.
            if (notificationDots.iconTinted && !grayscale) {
                TintedNotificationDot(bitmap, unreadCount, notificationDots.showCount, size, tokens, Modifier.align(Alignment.TopEnd))
            } else {
                NotificationDotBadge(
                    count = unreadCount,
                    showCount = notificationDots.showCount,
                    iconSize = size,
                    tokens = tokens,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
private fun TintedNotificationDot(
    icon: State<ImageBitmap?>,
    count: Int,
    showCount: Boolean,
    iconSize: Dp,
    tokens: StyleTokens,
    modifier: Modifier,
) {
    val tint = rememberDotTint(icon)
    NotificationDotBadge(
        count = count,
        showCount = showCount,
        iconSize = iconSize,
        tokens = tokens,
        modifier = modifier,
        container = tint ?: tokens.notificationDotContainer,
        content = tint?.let { Color(IconDotTint.contentColorFor(it.toArgb())) } ?: tokens.notificationDotContent,
    )
}

/** Style-aware notification dot (or count pill) scaled proportionally with [iconSize]. */
@Composable
fun NotificationDotBadge(
    count: Int,
    showCount: Boolean,
    iconSize: Dp,
    tokens: StyleTokens,
    modifier: Modifier = Modifier,
    container: Color = tokens.notificationDotContainer,
    content: Color = tokens.notificationDotContent,
) {
    if (count <= 0) return
    val borderWidth = if (iconSize >= 44.dp) 1.5.dp else 1.dp
    if (showCount) {
        val label = NotificationDotAggregator.formatBadgeCount(count)
        val badgeHeight = (iconSize * 0.34f).coerceIn(14.dp, 20.dp)
        val fontSizeSp = (badgeHeight.value * 0.6f).coerceIn(8.5f, 11.5f)
        val pillShape = RoundedCornerShape(999.dp)
        Box(
            modifier = modifier
                .defaultMinSize(minWidth = badgeHeight, minHeight = badgeHeight)
                .clip(pillShape)
                .background(container, pillShape)
                .border(borderWidth, tokens.notificationDotBorder, pillShape)
                .padding(horizontal = if (label.length > 1) 4.dp else 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = content,
                fontSize = fontSizeSp.sp,
                lineHeight = fontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    } else {
        val dotSize = (iconSize * 0.24f).coerceIn(8.dp, 13.dp)
        Box(
            modifier = modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(container, CircleShape)
                .border(borderWidth, tokens.notificationDotBorder, CircleShape),
        )
    }
}

/** Draws [tokens]'s icon tile around [content] and passes it the available inner size. */
@Composable
fun IconFrame(
    modifier: Modifier,
    size: Dp,
    tokens: StyleTokens = LocalStyleTokens.current,
    content: @Composable (inner: Dp) -> Unit,
) {
    val shape = tokens.iconShape.composeShape()
    when (tokens.iconTile) {
        IconTile.NONE -> Box(modifier.size(size)) { content(size) }
        IconTile.GLASS -> {
            val inset = size * 0.1f
            Box(
                modifier
                    .size(size)
                    .clip(shape)
                    .background(tokens.container, shape)
                    .let { m -> tokens.containerBorder?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
                    .padding(inset),
            ) { content(size - inset * 2) }
        }
        IconTile.RING -> {
            val inset = size * 0.07f
            Box(
                modifier
                    .size(size)
                    .border(2.dp, tokens.ringBrush, shape)
                    .padding(inset + 2.dp),
            ) { content(size - inset * 2 - 4.dp) }
        }
    }
}

/** Compact unframed icon used inside a 2x2 folder preview so style tile borders never crowd tiny previews. */
@Composable
fun MiniAppIcon(
    app: AppEntry,
    size: Dp,
    modifier: Modifier = Modifier,
    tokens: StyleTokens = LocalStyleTokens.current,
) {
    val bitmap = rememberAppIconState(app, tokens).value
    val shape = tokens.iconShape.composeShape()
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            alpha = if (app.disabled) DISABLED_ICON_ALPHA else 1f,
            colorFilter = if (LocalFocusGrayscale.current.applies(app.key) || app.disabled) GrayscaleFilter else null,
            contentDescription = null,
            // The repository already applies the chosen mask. A second clip crops native legacy icons.
            modifier = modifier.size(size),
        )
    } else {
        Box(
            modifier
                .size(size)
                .clip(shape)
                .background(tokens.colorScheme.surfaceVariant),
        )
    }
}
