package org.openminimal.launcher.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.ThemeMode

/** Tokens for [style] with [appearance] overrides, using Material You colors where available. */
@Composable
fun rememberStyleTokens(
    style: LauncherStyle,
    dark: Boolean,
    reduceTransparency: Boolean = false,
    appearance: AppearanceSettings = AppearanceSettings(),
    contrastBoost: Boolean = false,
    wallpaperColorHints: Int? = null,
    wallpaperRevision: Int? = null,
): StyleTokens {
    val context = LocalContext.current
    val needsDynamic = style == LauncherStyle.ANDROID || appearance.accentColor == AccentColor.WALLPAPER
    // MainActivity handles config changes itself, so a new wallpaper never recreates it. Without this key the
    // Material You scheme stays on the old palette. Reuse the parent snapshot's revision when provided.
    val effectiveRevision = wallpaperRevision ?: if (needsDynamic) rememberWallpaperSnapshot().revision else 0
    return remember(style, dark, reduceTransparency, appearance, contrastBoost, wallpaperColorHints, effectiveRevision) {
        val dynamic = if (needsDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
        styleTokens(
            style = style,
            dark = dark,
            dynamic = dynamic,
            opaque = reduceTransparency,
            appearance = appearance,
            wallpaperColorHints = wallpaperColorHints,
            contrastBoost = contrastBoost,
        )
    }
}

private fun launcherTypography(fontFamily: FontFamily): Typography {
    if (fontFamily == FontFamily.Default) return Typography()
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily),
    )
}

@Composable
fun LauncherTheme(
    style: LauncherStyle,
    themeMode: ThemeMode,
    reduceTransparency: Boolean = false,
    appearance: AppearanceSettings = AppearanceSettings(),
    contrastBoost: Boolean = false,
    homeBackdrop: org.openminimal.launcher.data.HomeBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val wallpaper = rememberWallpaperSnapshot()
    val tokens = rememberStyleTokens(
        style = style,
        dark = dark,
        reduceTransparency = reduceTransparency,
        appearance = appearance,
        contrastBoost = contrastBoost,
        wallpaperColorHints = when (homeBackdrop?.light) {
            true -> WallpaperColorHints.SUPPORTS_DARK_TEXT
            false -> WallpaperColorHints.SUPPORTS_DARK_THEME
            null -> wallpaper.colorHints
        },
        wallpaperRevision = wallpaper.revision,
    )
    val corner = tokens.containerCorner
    val shapes = remember(corner) {
        Shapes(
            extraSmall = RoundedCornerShape(minOf(corner, 8.dp)),
            small = RoundedCornerShape(minOf(corner, 12.dp)),
            medium = RoundedCornerShape(minOf(corner, 16.dp)),
            large = RoundedCornerShape(minOf(corner, 22.dp)),
            extraLarge = RoundedCornerShape(corner),
        )
    }
    val typography = remember(tokens.fontFamily) { launcherTypography(tokens.fontFamily) }
    CompositionLocalProvider(
        LocalStyleTokens provides tokens,
        // Nothing here sits on a Surface, so set the default content color explicitly.
        LocalContentColor provides tokens.colorScheme.onSurface,
    ) {
        MaterialTheme(
            colorScheme = tokens.colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}

internal data class WallpaperSnapshot(
    val revision: Int = 0,
    val colorHints: Int? = null,
)

/**
 * Tracks system wallpaper palette changes and color hints live via
 * [WallpaperManager.OnColorsChangedListener], plus an `ON_RESUME` re-read when the wallpaper
 * changed while the launcher was in the background.
 */
@Composable
internal fun rememberWallpaperSnapshot(): WallpaperSnapshot {
    val context = LocalContext.current
    val manager = remember(context) { WallpaperManager.getInstance(context.applicationContext) }
    var snapshot by remember(manager) {
        mutableStateOf(
            WallpaperSnapshot(
                revision = 0,
                colorHints = extractWallpaperColorHints(
                    runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull(),
                ),
            ),
        )
    }
    var lastId by remember(manager) {
        mutableIntStateOf(runCatching { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val id = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(lastId)
        val hints = extractWallpaperColorHints(
            runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull(),
        )
        if (id != lastId || hints != snapshot.colorHints) {
            val nextRevision = if (id != lastId) snapshot.revision + 1 else snapshot.revision
            lastId = id
            snapshot = WallpaperSnapshot(revision = nextRevision, colorHints = hints)
        }
    }
    DisposableEffect(manager) {
        val listener = WallpaperManager.OnColorsChangedListener { colors: WallpaperColors?, which: Int ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                val nextHints = extractWallpaperColorHints(colors)
                    ?: extractWallpaperColorHints(
                        runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull(),
                    )
                lastId = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(lastId)
                snapshot = WallpaperSnapshot(revision = snapshot.revision + 1, colorHints = nextHints)
            }
        }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    return snapshot
}
