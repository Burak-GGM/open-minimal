package org.openminimal.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.AppearanceSettings
import org.openminimal.launcher.data.LabelColor
import org.openminimal.launcher.data.LauncherFont
import org.openminimal.launcher.data.LauncherStyle
import org.openminimal.launcher.data.ResolvedIconShape
import org.openminimal.launcher.data.ResolvedIconTreatment
import org.openminimal.launcher.data.SearchBarCorner
import org.openminimal.launcher.data.SurfaceStyle

enum class IconTile {
    /** The masked icon is drawn as-is. */
    NONE,

    /** Icon floats on a translucent tile with a light edge. */
    GLASS,

    /** Icon is circled by a gradient ring. */
    RING,
}

/**
 * Resolved surface chrome for a home-screen bar (dock or home search pill).
 * [onWallpaper] is true when content sits directly over the wallpaper with no opaque fill.
 */
@Immutable
data class SurfaceToken(
    val container: Color,
    val content: Color,
    val border: Color?,
    val corner: Dp,
    val onWallpaper: Boolean,
) {
    /** True when the surface draws either a background fill or a visible outline border. */
    val hasBackground: Boolean get() = container.alpha > 0f || border != null
}

/** Applies a resolved [SurfaceToken] to a home bar (dock or search pill) without adding box chrome when transparent. */
@Composable
fun Modifier.homeSurface(surface: SurfaceToken, corner: Dp = surface.corner, blur: Boolean = true): Modifier {
    if (!surface.hasBackground) return this
    val borderWidth = LocalStyleTokens.current.borderWidth
    val shape = RoundedCornerShape(corner)
    return this
        .clip(shape)
        .let { if (surface.container.alpha > 0f) it.background(surface.container, shape) else it }
        .let { if (blur && surface.container.alpha > 0f) it.frostedPanel(shape, surface.container) else it }
        .let { m -> surface.border?.let { m.border(borderWidth, it, shape) } ?: m }
}

private val roundedDeviceFontFamily: FontFamily = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-rounded"), FontWeight.Light),
    Font(DeviceFontFamilyName("sans-serif-rounded"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif-rounded"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-rounded"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("sans-serif-rounded"), FontWeight.Bold),
    Font(DeviceFontFamilyName("casual"), FontWeight.Normal),
    Font(DeviceFontFamilyName("casual"), FontWeight.Medium),
    Font(DeviceFontFamilyName("casual"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("casual"), FontWeight.Bold),
)

private val condensedDeviceFontFamily: FontFamily = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Light),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
)

/** Resolves a [LauncherFont] using only Compose built-in and on-device Android system font families. */
fun LauncherFont.toFontFamily(): FontFamily = when (this) {
    LauncherFont.SYSTEM -> FontFamily.Default
    LauncherFont.SANS -> FontFamily.SansSerif
    LauncherFont.SERIF -> FontFamily.Serif
    LauncherFont.MONOSPACE -> FontFamily.Monospace
    LauncherFont.ROUNDED -> roundedDeviceFontFamily
    LauncherFont.CONDENSED -> condensedDeviceFontFamily
}

private data class AccentPalette(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
)

private fun accentPalette(accent: AccentColor, dark: Boolean): AccentPalette? = when (accent) {
    AccentColor.STYLE, AccentColor.WALLPAPER -> null
    AccentColor.VIOLET -> if (dark) {
        AccentPalette(
            primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF381E72),
            primaryContainer = Color(0xFF4F378B), onPrimaryContainer = Color(0xFFEADDFF),
            secondary = Color(0xFFCCC2DC), onSecondary = Color(0xFF332D41),
            secondaryContainer = Color(0xFF4A4458), onSecondaryContainer = Color(0xFFE8DEF8),
            tertiary = Color(0xFFEFB8C8), onTertiary = Color(0xFF492532),
        )
    } else {
        AccentPalette(
            primary = Color(0xFF6D28D9), onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE9FE), onPrimaryContainer = Color(0xFF2E1065),
            secondary = Color(0xFF625B71), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF1D192B),
            tertiary = Color(0xFF7D5260), onTertiary = Color.White,
        )
    }
    AccentColor.BLUE -> if (dark) {
        AccentPalette(
            primary = Color(0xFF93C5FD), onPrimary = Color(0xFF0A2558),
            primaryContainer = Color(0xFF1E3A8A), onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = Color(0xFFB4C8E6), onSecondary = Color(0xFF1B3149),
            secondaryContainer = Color(0xFF2C4260), onSecondaryContainer = Color(0xFFD6E8FF),
            tertiary = Color(0xFF7DD3FC), onTertiary = Color(0xFF082F49),
        )
    } else {
        AccentPalette(
            primary = Color(0xFF1D4ED8), onPrimary = Color.White,
            primaryContainer = Color(0xFFDBEAFE), onPrimaryContainer = Color(0xFF1E3A8A),
            secondary = Color(0xFF475569), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE2E8F0), onSecondaryContainer = Color(0xFF1E293B),
            tertiary = Color(0xFF0369A1), onTertiary = Color.White,
        )
    }
    AccentColor.TEAL -> if (dark) {
        AccentPalette(
            primary = Color(0xFF5EEAD4), onPrimary = Color(0xFF003733),
            primaryContainer = Color(0xFF115E59), onPrimaryContainer = Color(0xFFCCFBF1),
            secondary = Color(0xFF99F6E4), onSecondary = Color(0xFF042F2E),
            secondaryContainer = Color(0xFF134E4A), onSecondaryContainer = Color(0xFFCCFBF1),
            tertiary = Color(0xFF67E8F9), onTertiary = Color(0xFF083344),
        )
    } else {
        AccentPalette(
            primary = Color(0xFF0F766E), onPrimary = Color.White,
            primaryContainer = Color(0xFFCCFBF1), onPrimaryContainer = Color(0xFF114540),
            secondary = Color(0xFF3F6260), onSecondary = Color.White,
            secondaryContainer = Color(0xFFD7ECEA), onSecondaryContainer = Color(0xFF103735),
            tertiary = Color(0xFF0E7490), onTertiary = Color.White,
        )
    }
    AccentColor.GREEN -> if (dark) {
        AccentPalette(
            primary = Color(0xFF86EFAC), onPrimary = Color(0xFF05381A),
            primaryContainer = Color(0xFF166534), onPrimaryContainer = Color(0xFFDCFCE7),
            secondary = Color(0xFFA7F3D0), onSecondary = Color(0xFF064E3B),
            secondaryContainer = Color(0xFF1E5631), onSecondaryContainer = Color(0xFFD1FAE5),
            tertiary = Color(0xFFBEF264), onTertiary = Color(0xFF1A2E05),
        )
    } else {
        AccentPalette(
            primary = Color(0xFF15803D), onPrimary = Color.White,
            primaryContainer = Color(0xFFDCFCE7), onPrimaryContainer = Color(0xFF052E16),
            secondary = Color(0xFF3F624D), onSecondary = Color.White,
            secondaryContainer = Color(0xFFDCEEE2), onSecondaryContainer = Color(0xFF10301C),
            tertiary = Color(0xFF4D7C0F), onTertiary = Color.White,
        )
    }
    AccentColor.AMBER -> if (dark) {
        AccentPalette(
            primary = Color(0xFFFCD34D), onPrimary = Color(0xFF451A03),
            primaryContainer = Color(0xFF78350F), onPrimaryContainer = Color(0xFFFEF3C7),
            secondary = Color(0xFFFDE68A), onSecondary = Color(0xFF422006),
            secondaryContainer = Color(0xFF663B14), onSecondaryContainer = Color(0xFFFEF3C7),
            tertiary = Color(0xFFFDBA74), onTertiary = Color(0xFF431407),
        )
    } else {
        AccentPalette(
            primary = Color(0xFFB45309), onPrimary = Color.White,
            primaryContainer = Color(0xFFFEF3C7), onPrimaryContainer = Color(0xFF451A03),
            secondary = Color(0xFF785A32), onSecondary = Color.White,
            secondaryContainer = Color(0xFFF5E6D0), onSecondaryContainer = Color(0xFF3D2709),
            tertiary = Color(0xFFC2410C), onTertiary = Color.White,
        )
    }
    AccentColor.CORAL -> if (dark) {
        AccentPalette(
            primary = Color(0xFFFDBA74), onPrimary = Color(0xFF4A1804),
            primaryContainer = Color(0xFF7C2D12), onPrimaryContainer = Color(0xFFFFEDD5),
            secondary = Color(0xFFFECACA), onSecondary = Color(0xFF450A0A),
            secondaryContainer = Color(0xFF6D2B1B), onSecondaryContainer = Color(0xFFFFE4D6),
            tertiary = Color(0xFFFDE047), onTertiary = Color(0xFF422006),
        )
    } else {
        AccentPalette(
            primary = Color(0xFFC2410C), onPrimary = Color.White,
            primaryContainer = Color(0xFFFFEDD5), onPrimaryContainer = Color(0xFF431407),
            secondary = Color(0xFF7C4D3B), onSecondary = Color.White,
            secondaryContainer = Color(0xFFF7E0D7), onSecondaryContainer = Color(0xFF3A1A0E),
            tertiary = Color(0xFFB45309), onTertiary = Color.White,
        )
    }
    AccentColor.ROSE -> if (dark) {
        AccentPalette(
            primary = Color(0xFFFDA4AF), onPrimary = Color(0xFF4C0519),
            primaryContainer = Color(0xFF881337), onPrimaryContainer = Color(0xFFFFE4E6),
            secondary = Color(0xFFF5B8D0), onSecondary = Color(0xFF4A102A),
            secondaryContainer = Color(0xFF6B2142), onSecondaryContainer = Color(0xFFFFDCEB),
            tertiary = Color(0xFFC4B5FD), onTertiary = Color(0xFF2E1065),
        )
    } else {
        AccentPalette(
            primary = Color(0xFFBE123C), onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE4E6), onPrimaryContainer = Color(0xFF4C0519),
            secondary = Color(0xFF7A4557), onSecondary = Color.White,
            secondaryContainer = Color(0xFFF8DDE6), onSecondaryContainer = Color(0xFF3D1322),
            tertiary = Color(0xFF7E22CE), onTertiary = Color.White,
        )
    }
    AccentColor.SLATE -> if (dark) {
        AccentPalette(
            primary = Color(0xFFCBD5E1), onPrimary = Color(0xFF0F172A),
            primaryContainer = Color(0xFF334155), onPrimaryContainer = Color(0xFFF1F5F9),
            secondary = Color(0xFF94A3B8), onSecondary = Color(0xFF0F172A),
            secondaryContainer = Color(0xFF293548), onSecondaryContainer = Color(0xFFE2E8F0),
            tertiary = Color(0xFFE2E8F0), onTertiary = Color(0xFF1E293B),
        )
    } else {
        AccentPalette(
            primary = Color(0xFF334155), onPrimary = Color.White,
            primaryContainer = Color(0xFFE2E8F0), onPrimaryContainer = Color(0xFF0F172A),
            secondary = Color(0xFF475569), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE5EAF0), onSecondaryContainer = Color(0xFF1E293B),
            tertiary = Color(0xFF1E293B), onTertiary = Color.White,
        )
    }
}

/** Preview swatch color for displaying [accent] in the accent picker UI. */
fun accentSwatchColor(accent: AccentColor, dark: Boolean): Color =
    accentPalette(accent, dark)?.primary ?: Color(0xFF7C3AED)

/**
 * Semantic design tokens. Screens read these instead of branching on [LauncherStyle], so a style
 * never forks layout logic.
 */
@Immutable
data class StyleTokens(
    val style: LauncherStyle,
    val dark: Boolean,
    val colorScheme: ColorScheme,
    val iconCornerFraction: Float,
    val iconTile: IconTile,
    /** Text and glyphs drawn directly on the wallpaper. */
    val onWallpaper: Color,
    /** Cards, search field and dock. */
    val container: Color,
    val onContainer: Color,
    val containerBorder: Color?,
    val containerCorner: Dp,
    /** Backdrop of the drawer and settings. Opaque unless the style is translucent. */
    val sheet: Brush,
    val sheetColorFallback: Color,
    /** Resolved app drawer backdrop, honoring [AppearanceSettings.drawerBackgroundOpacity] and Reduce transparency. */
    val drawerSheet: Brush = sheet,
    val defaultDrawerAlpha: Float = 1f,
    val drawerContentColor: Color = colorScheme.onSurface,
    val drawerOnWallpaper: Boolean = false,
    val scrimTop: Color,
    val scrimBottom: Color,
    val ringBrush: Brush,
    val labelWeight: FontWeight,
    val clockWeight: FontWeight,
    /** True when Reduce transparency or Contrast boost forces fully opaque surfaces. */
    val opaque: Boolean = false,
    /** True when Accessibility Contrast boost is enabled (WCAG AAA >= 7:1, solid surfaces, stronger borders, label pills). */
    val contrastBoost: Boolean = false,
    /** Resolved foreground polarity for raw wallpaper elements (home labels, At a Glance, page dots, home bars). */
    val wallpaperForeground: WallpaperForeground = if (dark) WallpaperForeground.LIGHT else WallpaperForeground.DARK,
    /** Stroke width for panel, card, menu, and surface borders (stronger when [contrastBoost] is on). */
    val borderWidth: Dp = 1.dp,
    /** Subtle opaque backing pill behind home wallpaper labels when [contrastBoost] is on; null otherwise. */
    val labelBacking: Color? = null,
    /** Subtle border around [labelBacking] pills when [contrastBoost] is on. */
    val labelBackingBorder: Color? = null,
    /** Contextual app menu panel container, outline, corner radius and elevation. */
    val menuContainer: Color = container,
    val menuBorder: Color? = containerBorder,
    val menuCorner: Dp = containerCorner,
    val menuShadowElevation: Dp = 6.dp,
    /** Grouped card chrome inside settings pages. */
    val settingsCardContainer: Color = container,
    val settingsCardBorder: Color? = containerBorder,
    val settingsCardCorner: Dp = containerCorner,
    /** Highlighted banner / selected choice surface in settings. */
    val highlightCardContainer: Color = colorScheme.primaryContainer,
    val onHighlightCard: Color = colorScheme.onPrimaryContainer,
    val highlightCardBorder: Color? = colorScheme.primary.copy(alpha = 0.4f),
    /** Hairline divider inside menus and grouped settings cards. */
    val dividerColor: Color = colorScheme.outlineVariant.copy(alpha = 0.5f),
    /** Subtle tonal badge for settings row icons and value pills. */
    val iconBadgeContainer: Color = colorScheme.secondaryContainer,
    val iconBadgeContent: Color = colorScheme.onSecondaryContainer,
    /** Style-aware notification dot fill, count text, and separating outline on app icons. */
    val notificationDotContainer: Color = colorScheme.primary,
    val notificationDotContent: Color = colorScheme.onPrimary,
    val notificationDotBorder: Color = colorScheme.surface.copy(alpha = 0.88f),
    /** Resolved icon rendering treatment and shape after applying [AppearanceSettings]. */
    val iconTreatment: ResolvedIconTreatment = ResolvedIconTreatment.NATIVE,
    val iconShape: ResolvedIconShape = ResolvedIconShape.SYSTEM,
    /** Palette used when [iconTreatment] is [ResolvedIconTreatment.MONOCHROME]. */
    val monochromeIconBackground: Color = colorScheme.primaryContainer,
    val monochromeIconForeground: Color = colorScheme.onPrimaryContainer,
    /** Active font family for labels and UI chrome. */
    val fontFamily: FontFamily = FontFamily.Default,
    /** Resolved label color for app labels drawn directly over the wallpaper. */
    val homeLabelColor: Color = onWallpaper,
    /** Whether soft drop shadows are drawn under light wallpaper labels. */
    val labelShadow: Boolean = true,
    /** When true, home grid cells render text labels without icons. */
    val homeTextOnly: Boolean = false,
    /** Home-screen dock surface chrome; never affects dialogs, sheets, or menus. */
    val homeDockSurface: SurfaceToken = SurfaceToken(container, onContainer, containerBorder, containerCorner, onWallpaper = false),
    /** Home-screen search pill surface chrome; never affects dialogs, sheets, or menus. */
    val homeSearchSurface: SurfaceToken = SurfaceToken(
        container,
        onContainer,
        containerBorder,
        containerCorner.coerceAtMost(28.dp),
        onWallpaper = false,
    ),
)

val LocalStyleTokens = staticCompositionLocalOf<StyleTokens> { error("LauncherTheme missing") }

private fun gradient(vararg colors: Long): Brush = Brush.linearGradient(colors.map { Color(it) })

private fun vertical(top: Color, bottom: Color): Brush = Brush.verticalGradient(listOf(top, bottom))

/**
 * @param dynamic Material You scheme when available on Android 12+, or null for static fallback.
 * @param opaque forces fully opaque surfaces (Reduce transparency).
 * @param appearance fine-grained user overrides layered on top of [style].
 * @param wallpaperColorHints Android `WallpaperColors.colorHints` bitmask, or null when unavailable.
 * @param contrastBoost Accessibility Contrast boost (WCAG AAA >= 7:1, opaque surfaces, stronger borders, label pills).
 */
fun styleTokens(
    style: LauncherStyle,
    dark: Boolean,
    dynamic: ColorScheme? = null,
    opaque: Boolean = false,
    appearance: AppearanceSettings = AppearanceSettings(),
    wallpaperColorHints: Int? = null,
    contrastBoost: Boolean = false,
): StyleTokens {
    val forceOpaque = opaque || contrastBoost
    val wallpaperForeground = resolveWallpaperForeground(wallpaperColorHints, dark)
    val base = when (style) {
        LauncherStyle.MINIMAL -> minimal(dark, forceOpaque, wallpaperForeground)
        LauncherStyle.ANDROID -> android(dark, dynamic, forceOpaque, wallpaperForeground)
        LauncherStyle.GLASS -> glass(dark, forceOpaque, wallpaperForeground)
        LauncherStyle.VIVID -> vivid(dark, forceOpaque, wallpaperForeground)
    }
    val styled = base.withAppearance(appearance, dynamic)
    return if (contrastBoost) styled.withContrastBoost(appearance) else styled
}

private fun StyleTokens.withAppearance(
    appearance: AppearanceSettings,
    dynamic: ColorScheme?,
): StyleTokens {
    val accented = withAccent(appearance.accentColor, dynamic)
    val resolvedTreatment = appearance.resolveIconTreatment(style)
    val resolvedShape = appearance.resolveIconShape(style)
    val resolvedTile = when {
        resolvedTreatment != ResolvedIconTreatment.STYLED -> IconTile.NONE
        style == LauncherStyle.GLASS && !appearance.glassIconFrame -> IconTile.NONE
        else -> accented.iconTile
    }
    val resolvedLabelColor = when (appearance.labelColor) {
        LabelColor.AUTO -> accented.onWallpaper
        LabelColor.WHITE -> Color.White
        LabelColor.BLACK -> darkText
        LabelColor.ACCENT -> accented.colorScheme.primary
    }
    val withLabels = accented.copy(
        iconCornerFraction = resolvedShape.cornerFraction,
        iconTile = resolvedTile,
        iconTreatment = resolvedTreatment,
        iconShape = resolvedShape,
        fontFamily = appearance.font.toFontFamily(),
        homeLabelColor = resolvedLabelColor,
        labelShadow = appearance.labelShadow,
        homeTextOnly = appearance.homeTextOnly,
    )
    return withLabels.copy(
        homeDockSurface = withLabels.resolveDockSurface(
            surface = appearance.dockSurface,
            opacityOverride = appearance.dockBackgroundOpacity,
            cornerOverrideDp = appearance.dockCornerRadiusDp,
        ),
        homeSearchSurface = withLabels.resolveSearchSurface(
            surface = appearance.searchSurface,
            cornerStyle = appearance.searchBarCorner,
        ),
        drawerSheet = withLabels.resolveDrawerSheet(appearance.drawerBackgroundOpacity),
        drawerContentColor = withLabels.resolveDrawerContentColor(appearance.drawerBackgroundOpacity),
        drawerOnWallpaper = withLabels.isDrawerOverWallpaper(appearance.drawerBackgroundOpacity),
    )
}

private fun StyleTokens.effectiveDrawerAlpha(opacityOverride: Float?): Float? {
    val raw = opacityOverride ?: return null
    return if (opaque && raw > 0f) 1f else raw.coerceIn(0f, 1f)
}

private fun StyleTokens.isDrawerOverWallpaper(opacityOverride: Float?): Boolean {
    val alpha = effectiveDrawerAlpha(opacityOverride) ?: return false
    return alpha < 0.45f
}

private fun StyleTokens.resolveDrawerContentColor(opacityOverride: Float?): Color =
    if (isDrawerOverWallpaper(opacityOverride)) homeLabelColor else colorScheme.onSurface

private fun StyleTokens.resolveDrawerSheet(opacityOverride: Float?): Brush {
    val alpha = effectiveDrawerAlpha(opacityOverride) ?: return sheet
    if (alpha <= 0f) return Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    if (style == LauncherStyle.GLASS) {
        val top = (if (dark) Color(0xFF111B31) else Color(0xFFF6F9FF)).copy(alpha = alpha)
        val bottom = (if (dark) Color(0xFF0A101D) else Color(0xFFE9F0FD)).copy(alpha = alpha)
        return vertical(top, bottom)
    }
    val fill = sheetColorFallback.copy(alpha = alpha)
    return Brush.linearGradient(listOf(fill, fill))
}

private fun StyleTokens.withAccent(accent: AccentColor, dynamic: ColorScheme?): StyleTokens {
    if (accent == AccentColor.STYLE) return this
    if (accent == AccentColor.WALLPAPER && style == LauncherStyle.ANDROID) return this

    val scheme = when {
        accent == AccentColor.WALLPAPER && dynamic != null -> colorScheme.copy(
            primary = dynamic.primary,
            onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer,
            onPrimaryContainer = dynamic.onPrimaryContainer,
            secondary = dynamic.secondary,
            onSecondary = dynamic.onSecondary,
            secondaryContainer = dynamic.secondaryContainer,
            onSecondaryContainer = dynamic.onSecondaryContainer,
            tertiary = dynamic.tertiary,
            onTertiary = dynamic.onTertiary,
        )
        else -> {
            val palette = accentPalette(
                if (accent == AccentColor.WALLPAPER) AccentColor.VIOLET else accent,
                dark,
            ) ?: return this
            colorScheme.copy(
                primary = palette.primary,
                onPrimary = palette.onPrimary,
                primaryContainer = palette.primaryContainer,
                onPrimaryContainer = palette.onPrimaryContainer,
                secondary = palette.secondary,
                onSecondary = palette.onSecondary,
                secondaryContainer = palette.secondaryContainer,
                onSecondaryContainer = palette.onSecondaryContainer,
                tertiary = palette.tertiary,
                onTertiary = palette.onTertiary,
            )
        }
    }

    val updatedHighlightContainer = when (style) {
        LauncherStyle.ANDROID -> scheme.primaryContainer.copy(alpha = if (opaque) 1f else if (dark) 0.42f else 0.65f)
        LauncherStyle.GLASS -> when {
            opaque -> scheme.primaryContainer
            dark -> scheme.primaryContainer.copy(alpha = 0.45f)
            else -> scheme.primaryContainer.copy(alpha = 0.68f)
        }
        LauncherStyle.VIVID -> scheme.primaryContainer.copy(alpha = if (opaque) 1f else 0.68f)
        LauncherStyle.MINIMAL -> scheme.primaryContainer.copy(alpha = if (opaque) 1f else if (dark) 0.55f else 0.72f)
    }
    val updatedHighlightBorder = when (style) {
        LauncherStyle.ANDROID -> scheme.primary.copy(alpha = if (opaque) 0.6f else 0.3f)
        LauncherStyle.GLASS -> when {
            opaque -> scheme.primary.copy(alpha = 0.7f)
            dark -> scheme.primary.copy(alpha = 0.42f)
            else -> scheme.primary.copy(alpha = 0.35f)
        }
        LauncherStyle.VIVID -> scheme.primary.copy(alpha = 0.65f)
        LauncherStyle.MINIMAL -> scheme.primary.copy(alpha = 0.55f)
    }
    val updatedIconBadgeContainer = when (style) {
        LauncherStyle.GLASS -> when {
            opaque -> scheme.secondaryContainer
            dark -> Color.White.copy(alpha = 0.11f)
            else -> scheme.primaryContainer.copy(alpha = 0.72f)
        }
        LauncherStyle.VIVID -> scheme.primaryContainer
        LauncherStyle.ANDROID, LauncherStyle.MINIMAL -> scheme.secondaryContainer
    }
    val updatedIconBadgeContent = when (style) {
        LauncherStyle.GLASS -> if (dark && !opaque) scheme.primary else scheme.onPrimaryContainer
        LauncherStyle.VIVID -> scheme.onPrimaryContainer
        LauncherStyle.ANDROID, LauncherStyle.MINIMAL -> scheme.onSecondaryContainer
    }
    val updatedRingBrush = when (style) {
        LauncherStyle.VIVID -> Brush.linearGradient(listOf(scheme.primary, scheme.secondary, scheme.tertiary))
        LauncherStyle.ANDROID -> Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))
        LauncherStyle.GLASS -> ringBrush
        LauncherStyle.MINIMAL -> Brush.linearGradient(listOf(scheme.primary, scheme.secondary))
    }

    return copy(
        colorScheme = scheme,
        containerBorder = if (style == LauncherStyle.VIVID) scheme.primary.copy(alpha = 0.55f) else containerBorder,
        menuBorder = if (style == LauncherStyle.VIVID) scheme.primary.copy(alpha = if (opaque) 0.7f else 0.5f) else menuBorder,
        settingsCardBorder = if (style == LauncherStyle.VIVID) scheme.primary.copy(alpha = if (opaque) 0.65f else 0.38f) else settingsCardBorder,
        highlightCardContainer = updatedHighlightContainer,
        onHighlightCard = scheme.onPrimaryContainer,
        highlightCardBorder = updatedHighlightBorder,
        iconBadgeContainer = updatedIconBadgeContainer,
        iconBadgeContent = updatedIconBadgeContent,
        notificationDotContainer = scheme.primary,
        notificationDotContent = scheme.onPrimary,
        notificationDotBorder = scheme.surface.copy(alpha = 0.88f),
        monochromeIconBackground = scheme.primaryContainer,
        monochromeIconForeground = scheme.onPrimaryContainer,
        ringBrush = updatedRingBrush,
    )
}

private fun StyleTokens.solidHomeBorder(): Color? = when (style) {
    LauncherStyle.ANDROID -> null
    LauncherStyle.MINIMAL -> colorScheme.outlineVariant
    LauncherStyle.GLASS -> colorScheme.outline
    LauncherStyle.VIVID -> colorScheme.primary.copy(alpha = 0.55f)
}

private fun StyleTokens.resolveDockSurface(
    surface: SurfaceStyle,
    opacityOverride: Float?,
    cornerOverrideDp: Int?,
): SurfaceToken {
    val base = when (surface) {
        SurfaceStyle.STYLE -> when {
            style == LauncherStyle.ANDROID -> SurfaceToken(
                container = Color.Transparent,
                content = homeLabelColor,
                border = null,
                corner = containerCorner,
                onWallpaper = true,
            )
            // Glass dark mode uses a 14% translucent tint over the wallpaper; switch to dark tint on light wallpapers.
            !opaque && container.alpha < 0.45f && wallpaperForeground == WallpaperForeground.DARK -> SurfaceToken(
                container = darkText.copy(alpha = 0.12f),
                content = homeLabelColor,
                border = darkText.copy(alpha = 0.28f),
                corner = containerCorner,
                onWallpaper = true,
            )
            else -> SurfaceToken(
                container = container,
                content = onContainer,
                border = containerBorder,
                corner = containerCorner,
                onWallpaper = false,
            )
        }
        SurfaceStyle.SOLID -> SurfaceToken(
            container = colorScheme.surfaceContainerHigh,
            content = colorScheme.onSurface,
            border = solidHomeBorder(),
            corner = containerCorner,
            onWallpaper = false,
        )
        SurfaceStyle.TRANSPARENT -> SurfaceToken(
            container = Color.Transparent,
            content = homeLabelColor,
            border = null,
            corner = containerCorner,
            onWallpaper = true,
        )
    }
    val corner = cornerOverrideDp?.dp ?: base.corner
    if (opacityOverride == null) return base.copy(corner = corner)

    val effectiveAlpha = if (opaque && opacityOverride > 0f) 1f else opacityOverride.coerceIn(0f, 1f)
    if (effectiveAlpha <= 0f) {
        return SurfaceToken(
            container = Color.Transparent,
            content = homeLabelColor,
            border = null,
            corner = corner,
            onWallpaper = true,
        )
    }
    val fillBase = when {
        base.container.alpha > 0f -> base.container
        container.alpha > 0f -> container
        else -> colorScheme.surfaceContainerHigh
    }
    val overWallpaper = effectiveAlpha < 0.45f
    val border = when {
        base.border != null -> base.border
        style == LauncherStyle.GLASS || style == LauncherStyle.MINIMAL || style == LauncherStyle.VIVID -> containerBorder
        else -> null
    }
    return SurfaceToken(
        container = fillBase.copy(alpha = effectiveAlpha),
        content = if (overWallpaper) homeLabelColor else colorScheme.onSurface,
        border = border,
        corner = corner,
        onWallpaper = overWallpaper,
    )
}

private fun StyleTokens.resolveSearchSurface(
    surface: SurfaceStyle,
    cornerStyle: SearchBarCorner,
): SurfaceToken {
    val corner = when (cornerStyle) {
        SearchBarCorner.STYLE -> containerCorner.coerceAtMost(28.dp)
        SearchBarCorner.PILL -> 28.dp
        SearchBarCorner.ROUNDED -> 14.dp
        SearchBarCorner.SQUARE -> 4.dp
    }
    return when (surface) {
        SurfaceStyle.STYLE -> when {
            !opaque && style == LauncherStyle.MINIMAL -> SurfaceToken(
                container = Color.Transparent,
                content = homeLabelColor,
                border = homeLabelColor.copy(alpha = 0.30f),
                corner = corner,
                onWallpaper = true,
            )
            !opaque && container.alpha < 0.45f && wallpaperForeground == WallpaperForeground.DARK -> {
                // Translucent Glass dark pill sits over the wallpaper: switch its tint and border dark on light wallpapers.
                SurfaceToken(
                    container = darkText.copy(alpha = 0.12f),
                    content = homeLabelColor,
                    border = darkText.copy(alpha = 0.28f),
                    corner = corner,
                    onWallpaper = true,
                )
            }
            else -> SurfaceToken(
                container = container,
                content = onContainer,
                border = containerBorder,
                corner = corner,
                onWallpaper = false,
            )
        }
        SurfaceStyle.SOLID -> SurfaceToken(
            container = colorScheme.surfaceContainerHigh,
            content = colorScheme.onSurface,
            border = solidHomeBorder(),
            corner = corner,
            onWallpaper = false,
        )
        SurfaceStyle.TRANSPARENT -> SurfaceToken(
            container = Color.Transparent,
            content = homeLabelColor,
            border = homeLabelColor.copy(alpha = if (opaque) 0.55f else 0.34f),
            corner = corner,
            onWallpaper = true,
        )
    }
}

/**
 * Applies WCAG AAA Contrast boost (>= 7:1 text contrast, opaque surfaces, stronger borders, and a
 * subtle backing pill for raw wallpaper labels) across Minimal, Android, Glass, and Vivid.
 */
private fun StyleTokens.withContrastBoost(appearance: AppearanceSettings): StyleTokens {
    val s = colorScheme
    val solidSheet = s.surface.copy(alpha = 1f)
    val solidContainer = container.copy(alpha = 1f)
    val solidMenu = menuContainer.copy(alpha = 1f)
    val solidSettingsCard = settingsCardContainer.copy(alpha = 1f)
    val solidHighlight = highlightCardContainer.copy(alpha = 1f)
    val solidIconBadge = iconBadgeContainer.copy(alpha = 1f)
    val solidMonoBg = monochromeIconBackground.copy(alpha = 1f)
    val solidDotBg = notificationDotContainer.copy(alpha = 1f)

    val neutralSurfaces = listOf(
        s.background,
        s.surface,
        s.surfaceContainerLowest,
        s.surfaceContainerLow,
        s.surfaceContainer,
        s.surfaceContainerHigh,
        s.surfaceContainerHighest,
        solidContainer,
        solidMenu,
        solidSettingsCard,
    ).map { it.copy(alpha = 1f) }.distinct()

    val onBg = boostContrast(s.onBackground, s.background)
    val onSurf = boostContrastAgainstAll(s.onSurface, neutralSurfaces)
    val onSurfVar = boostContrastAgainstAll(s.onSurfaceVariant, neutralSurfaces + s.surfaceVariant.copy(alpha = 1f))

    val rawPrimary = boostContrastAgainstAll(s.primary, neutralSurfaces)
    val (onPrimary, primary) = boostSurfacePair(s.onPrimary, rawPrimary, preferDarkBackground = !dark)
    val rawSecondary = boostContrastAgainstAll(s.secondary, neutralSurfaces)
    val (onSecondary, secondary) = boostSurfacePair(s.onSecondary, rawSecondary, preferDarkBackground = !dark)
    val rawTertiary = boostContrastAgainstAll(s.tertiary, neutralSurfaces)
    val (onTertiary, tertiary) = boostSurfacePair(s.onTertiary, rawTertiary, preferDarkBackground = !dark)
    val rawError = boostContrastAgainstAll(s.error, neutralSurfaces)
    val (onError, error) = boostSurfacePair(s.onError, rawError, preferDarkBackground = !dark)

    val (onPrimaryContainer, primaryContainer) = boostSurfacePair(
        s.onPrimaryContainer,
        s.primaryContainer,
        preferDarkBackground = dark,
    )
    val (onSecondaryContainer, secondaryContainer) = boostSurfacePair(
        s.onSecondaryContainer,
        s.secondaryContainer,
        preferDarkBackground = dark,
    )

    val strongOutline = boostContrastAgainstAll(s.outline, neutralSurfaces, minRatio = WCAG_AA_CONTRAST)
    val strongOutlineVariant = boostContrastAgainstAll(s.outlineVariant, neutralSurfaces, minRatio = WCAG_UI_CONTRAST)

    val boostedScheme = s.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        onBackground = onBg,
        onSurface = onSurf,
        onSurfaceVariant = onSurfVar,
        outline = strongOutline,
        outlineVariant = strongOutlineVariant,
        error = error,
        onError = onError,
    )

    val boostedOnContainer = boostContrastAgainstAll(onContainer, listOf(solidContainer, solidMenu, solidSettingsCard))
    val (boostedOnHighlight, boostedHighlightBg) = boostSurfacePair(
        onHighlightCard,
        solidHighlight,
        preferDarkBackground = dark,
    )
    val (boostedBadgeFg, boostedBadgeBg) = boostSurfacePair(
        iconBadgeContent,
        solidIconBadge,
        preferDarkBackground = dark,
    )
    val (boostedDotFg, boostedDotBg) = boostSurfacePair(
        notificationDotContent,
        if (solidDotBg == s.primary) primary else solidDotBg,
        preferDarkBackground = !dark,
    )
    val (boostedMonoFg, boostedMonoBg) = boostSurfacePair(
        monochromeIconForeground,
        solidMonoBg,
        preferDarkBackground = dark,
    )

    val styleBorder = if (style == LauncherStyle.VIVID) primary else strongOutline
    val boostedHighlightBorder = boostContrast(primary, boostedHighlightBg, minRatio = WCAG_AA_CONTRAST)

    // Subtle opaque backing pill for home wallpaper labels; follows explicit White/Black label choices
    // or the wallpaper foreground polarity so the pill blends gently with the backdrop while hitting 7:1.
    val pillDark = when (appearance.labelColor) {
        LabelColor.WHITE -> true
        LabelColor.BLACK -> false
        LabelColor.AUTO, LabelColor.ACCENT -> wallpaperForeground == WallpaperForeground.LIGHT
    }
    val backing = when (style) {
        LauncherStyle.MINIMAL -> if (pillDark) Color(0xFF141416) else Color(0xFFF5F5F3)
        LauncherStyle.ANDROID -> when {
            pillDark == dark -> boostedScheme.surfaceContainerHigh
            pillDark -> Color(0xFF1D1B20)
            else -> Color(0xFFF7F2FA)
        }
        LauncherStyle.GLASS -> if (pillDark) Color(0xFF111A2D) else Color(0xFFEDF3FF)
        LauncherStyle.VIVID -> if (pillDark) Color(0xFF1C0F3D) else Color(0xFFFFEEF8)
    }
    val backingBorder = boostContrast(strongOutline, backing, minRatio = WCAG_UI_CONTRAST)
    val boostedOnWallpaper = boostContrast(onWallpaper, backing)
    val rawLabel = if (appearance.labelColor == LabelColor.ACCENT) primary else homeLabelColor
    val boostedHomeLabel = boostContrast(rawLabel, backing)

    val searchContainer = if (homeSearchSurface.onWallpaper || homeSearchSurface.container.alpha < 1f) {
        solidContainer
    } else {
        homeSearchSurface.container.copy(alpha = 1f)
    }
    val boostedSearchSurface = homeSearchSurface.copy(
        container = searchContainer,
        content = boostContrast(boostedOnContainer, searchContainer),
        border = styleBorder,
        onWallpaper = false,
    )
    val boostedDockSurface = if (homeDockSurface.hasBackground) {
        val dockContainer = if (homeDockSurface.container.alpha > 0f) {
            homeDockSurface.container.copy(alpha = 1f)
        } else {
            solidContainer
        }
        homeDockSurface.copy(
            container = dockContainer,
            content = boostContrast(boostedOnContainer, dockContainer),
            border = styleBorder,
            onWallpaper = false,
        )
    } else {
        homeDockSurface.copy(
            content = boostedHomeLabel,
            onWallpaper = true,
        )
    }

    val solidDrawerBrush = Brush.linearGradient(listOf(solidSheet, solidSheet))
    return copy(
        colorScheme = boostedScheme,
        onWallpaper = boostedOnWallpaper,
        homeLabelColor = boostedHomeLabel,
        container = solidContainer,
        onContainer = boostedOnContainer,
        containerBorder = styleBorder,
        sheet = solidDrawerBrush,
        sheetColorFallback = solidSheet,
        drawerSheet = solidDrawerBrush,
        defaultDrawerAlpha = 1f,
        drawerContentColor = onSurf,
        drawerOnWallpaper = false,
        opaque = true,
        contrastBoost = true,
        borderWidth = 1.5.dp,
        labelBacking = backing,
        labelBackingBorder = backingBorder,
        menuContainer = solidMenu,
        menuBorder = styleBorder,
        settingsCardContainer = solidSettingsCard,
        settingsCardBorder = styleBorder,
        highlightCardContainer = boostedHighlightBg,
        onHighlightCard = boostedOnHighlight,
        highlightCardBorder = boostedHighlightBorder,
        dividerColor = strongOutlineVariant,
        iconBadgeContainer = boostedBadgeBg,
        iconBadgeContent = boostedBadgeFg,
        notificationDotContainer = boostedDotBg,
        notificationDotContent = boostedDotFg,
        notificationDotBorder = solidSheet,
        monochromeIconBackground = boostedMonoBg,
        monochromeIconForeground = boostedMonoFg,
        homeDockSurface = boostedDockSurface,
        homeSearchSurface = boostedSearchSurface,
    )
}

private val darkText = Color(0xFF111114)

private fun minimal(dark: Boolean, opaque: Boolean, wallpaperForeground: WallpaperForeground): StyleTokens {
    val lightWallpaper = wallpaperForeground == WallpaperForeground.DARK
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFFECECEC), onPrimary = Color(0xFF0A0A0B),
            primaryContainer = Color(0xFF28282B), onPrimaryContainer = Color(0xFFECECEC),
            secondary = Color(0xFFB8B8BD), onSecondary = Color(0xFF0A0A0B),
            secondaryContainer = Color(0xFF28282B), onSecondaryContainer = Color(0xFFECECEC),
            background = Color(0xFF0A0A0B), onBackground = Color(0xFFECECEC),
            surface = Color(0xFF0A0A0B), onSurface = Color(0xFFECECEC),
            surfaceVariant = Color(0xFF1B1B1E), onSurfaceVariant = Color(0xFFA2A2A8),
            outline = Color(0xFF5A5A60), outlineVariant = Color(0xFF2A2A2E),
            surfaceContainerLowest = Color(0xFF060607), surfaceContainerLow = Color(0xFF0F0F11),
            surfaceContainer = Color(0xFF141416), surfaceContainerHigh = Color(0xFF1B1B1E),
            surfaceContainerHighest = Color(0xFF232326),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF111114), onPrimary = Color(0xFFF7F7F5),
            primaryContainer = Color(0xFFE6E6E2), onPrimaryContainer = Color(0xFF111114),
            secondary = Color(0xFF4A4A50), onSecondary = Color(0xFFF7F7F5),
            secondaryContainer = Color(0xFFE6E6E2), onSecondaryContainer = Color(0xFF111114),
            background = Color(0xFFF7F7F5), onBackground = Color(0xFF111114),
            surface = Color(0xFFF7F7F5), onSurface = Color(0xFF111114),
            surfaceVariant = Color(0xFFECECE8), onSurfaceVariant = Color(0xFF5E5E64),
            outline = Color(0xFF8E8E94), outlineVariant = Color(0xFFD8D8D4),
            surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF2F2EF),
            surfaceContainer = Color(0xFFEDEDEA), surfaceContainerHigh = Color(0xFFE8E8E4),
            surfaceContainerHighest = Color(0xFFE2E2DE),
        )
    }
    return StyleTokens(
        style = LauncherStyle.MINIMAL,
        dark = dark,
        colorScheme = scheme,
        iconCornerFraction = 0.18f,
        iconTile = IconTile.NONE,
        onWallpaper = if (lightWallpaper) darkText else Color.White,
        container = scheme.surfaceContainer.copy(alpha = if (opaque) 1f else if (dark) 0.78f else 0.86f),
        onContainer = scheme.onSurface,
        containerBorder = scheme.outlineVariant,
        containerCorner = 6.dp,
        sheet = Brush.linearGradient(listOf(scheme.surface, scheme.surface)),
        sheetColorFallback = scheme.surface,
        scrimTop = if (lightWallpaper) Color(0x66F7F7F5) else Color(0x66000000),
        scrimBottom = if (lightWallpaper) Color(0xB3F7F7F5) else Color(0x99000000),
        ringBrush = Brush.linearGradient(listOf(scheme.outline, scheme.outline)),
        labelWeight = FontWeight.Normal,
        clockWeight = FontWeight.Thin,
        opaque = opaque,
        wallpaperForeground = wallpaperForeground,
        menuContainer = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest,
        menuBorder = if (dark) scheme.outline.copy(alpha = if (opaque) 0.85f else 0.6f) else scheme.outlineVariant,
        menuCorner = 10.dp,
        menuShadowElevation = 3.dp,
        settingsCardContainer = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest,
        settingsCardBorder = scheme.outlineVariant,
        settingsCardCorner = 10.dp,
        highlightCardContainer = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainer,
        onHighlightCard = scheme.onSurface,
        highlightCardBorder = scheme.outline.copy(alpha = 0.7f),
        dividerColor = scheme.outlineVariant,
        iconBadgeContainer = scheme.surfaceVariant,
        iconBadgeContent = scheme.onSurface,
        monochromeIconBackground = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerHighest,
        monochromeIconForeground = scheme.onSurface,
    )
}

private fun androidStatic(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B), onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCCC2DC), onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458), onSecondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFFEFB8C8), onTertiary = Color(0xFF492532),
        background = Color(0xFF141218), onBackground = Color(0xFFE6E0E9),
        surface = Color(0xFF141218), onSurface = Color(0xFFE6E0E9),
        surfaceVariant = Color(0xFF49454F), onSurfaceVariant = Color(0xFFCAC4D0),
        outline = Color(0xFF938F99), outlineVariant = Color(0xFF49454F),
        surfaceContainerLowest = Color(0xFF0F0D13), surfaceContainerLow = Color(0xFF1D1B20),
        surfaceContainer = Color(0xFF211F26), surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B),
    )
} else {
    lightColorScheme(
        primary = Color(0xFF7C3AED), onPrimary = Color.White,
        primaryContainer = Color(0xFFEADDFF), onPrimaryContainer = Color(0xFF2A0A6B),
        secondary = Color(0xFF625B71), onSecondary = Color.White,
        secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF1D192B),
        tertiary = Color(0xFF7D5260), onTertiary = Color.White,
        background = Color(0xFFFEF7FF), onBackground = Color(0xFF1D1B20),
        surface = Color(0xFFFEF7FF), onSurface = Color(0xFF1D1B20),
        surfaceVariant = Color(0xFFE7E0EC), onSurfaceVariant = Color(0xFF49454F),
        outline = Color(0xFF79747E), outlineVariant = Color(0xFFCAC4D0),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF7F2FA),
        surfaceContainer = Color(0xFFF3EDF7), surfaceContainerHigh = Color(0xFFECE6F0),
        surfaceContainerHighest = Color(0xFFE6E0E9),
    )
}

private fun android(dark: Boolean, dynamic: ColorScheme?, opaque: Boolean, wallpaperForeground: WallpaperForeground): StyleTokens {
    val lightWallpaper = wallpaperForeground == WallpaperForeground.DARK
    val scheme = dynamic ?: androidStatic(dark)
    val sheetBg = if (dark) scheme.surface else scheme.surfaceContainerLow
    return StyleTokens(
        style = LauncherStyle.ANDROID,
        dark = dark,
        colorScheme = scheme,
        iconCornerFraction = 0.5f,
        iconTile = IconTile.NONE,
        onWallpaper = if (lightWallpaper) darkText else Color.White,
        container = scheme.surfaceContainerHigh,
        onContainer = scheme.onSurface,
        containerBorder = null,
        containerCorner = 28.dp,
        sheet = Brush.linearGradient(listOf(sheetBg, sheetBg)),
        sheetColorFallback = sheetBg,
        scrimTop = if (lightWallpaper) Color(0x40FFFFFF) else Color(0x40000000),
        scrimBottom = if (lightWallpaper) Color(0x8CFFFFFF) else Color(0x80000000),
        ringBrush = Brush.linearGradient(listOf(scheme.primary, scheme.tertiary)),
        labelWeight = FontWeight.Normal,
        clockWeight = FontWeight.Normal,
        opaque = opaque,
        wallpaperForeground = wallpaperForeground,
        menuContainer = scheme.surfaceContainerHigh,
        menuBorder = scheme.outlineVariant.copy(alpha = if (opaque) 0.9f else 0.55f),
        menuCorner = 16.dp,
        menuShadowElevation = 6.dp,
        settingsCardContainer = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest,
        settingsCardBorder = if (opaque) scheme.outlineVariant else scheme.outlineVariant.copy(alpha = if (dark) 0.28f else 0.4f),
        settingsCardCorner = 24.dp,
        highlightCardContainer = scheme.primaryContainer.copy(alpha = if (opaque) 1f else if (dark) 0.42f else 0.65f),
        onHighlightCard = scheme.onPrimaryContainer,
        highlightCardBorder = scheme.primary.copy(alpha = if (opaque) 0.6f else 0.3f),
        dividerColor = scheme.outlineVariant.copy(alpha = 0.55f),
        iconBadgeContainer = scheme.secondaryContainer,
        iconBadgeContent = scheme.onSecondaryContainer,
    )
}

private fun glass(dark: Boolean, opaque: Boolean, wallpaperForeground: WallpaperForeground): StyleTokens {
    val lightWallpaper = wallpaperForeground == WallpaperForeground.DARK
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF9CC8FF), onPrimary = Color(0xFF00315D),
            primaryContainer = Color(0xFF1F4A7A), onPrimaryContainer = Color(0xFFD6E8FF),
            secondary = Color(0xFFB4C8E6), onSecondary = Color(0xFF1B3149),
            secondaryContainer = Color(0xFF2C4260), onSecondaryContainer = Color(0xFFD6E8FF),
            tertiary = Color(0xFFA6E3E9), onTertiary = Color(0xFF00363B),
            background = Color(0xFF0B1220), onBackground = Color(0xFFE8EEF8),
            surface = Color(0xFF0F1626), onSurface = Color(0xFFE8EEF8),
            surfaceVariant = Color(0xFF263148), onSurfaceVariant = Color(0xFFB2BED2),
            outline = Color(0xFF6A7C99), outlineVariant = Color(0xFF34435E),
            surfaceContainerLowest = Color(0xFF080D18), surfaceContainerLow = Color(0xFF111A2D),
            surfaceContainer = Color(0xFF16213A), surfaceContainerHigh = Color(0xFF1E2B47),
            surfaceContainerHighest = Color(0xFF283756),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0B5CC4), onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E4FF), onPrimaryContainer = Color(0xFF001C3A),
            secondary = Color(0xFF4A607F), onSecondary = Color.White,
            secondaryContainer = Color(0xFFD9E3F8), onSecondaryContainer = Color(0xFF0E1D32),
            tertiary = Color(0xFF00696F), onTertiary = Color.White,
            background = Color(0xFFF1F6FF), onBackground = Color(0xFF10182A),
            surface = Color(0xFFF5F8FF), onSurface = Color(0xFF10182A),
            surfaceVariant = Color(0xFFDDE5F4), onSurfaceVariant = Color(0xFF3F4C63),
            outline = Color(0xFF6B7A94), outlineVariant = Color(0xFFC3CEE2),
            surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFEDF3FF),
            surfaceContainer = Color(0xFFE6EEFC), surfaceContainerHigh = Color(0xFFDFE8F8),
            surfaceContainerHighest = Color(0xFFD7E2F4),
        )
    }
    val sheetTopAlpha = if (opaque) 1f else if (dark) 0.84f else 0.86f
    val sheetBottomAlpha = if (opaque) 1f else if (dark) 0.88f else 0.90f
    val top = if (dark) Color(0xFF111B31) else Color(0xFFF6F9FF)
    val bottom = if (dark) Color(0xFF0A101D) else Color(0xFFE9F0FD)
    return StyleTokens(
        style = LauncherStyle.GLASS,
        dark = dark,
        colorScheme = scheme,
        iconCornerFraction = 0.3f,
        iconTile = IconTile.GLASS,
        onWallpaper = if (lightWallpaper) darkText else Color.White,
        container = when {
            opaque -> scheme.surfaceContainerHigh
            dark -> Color.White.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.66f)
        },
        onContainer = scheme.onSurface,
        containerBorder = when {
            opaque -> scheme.outline
            dark -> Color.White.copy(alpha = 0.3f)
            else -> Color.White.copy(alpha = 0.9f)
        },
        containerCorner = 24.dp,
        sheet = vertical(top.copy(alpha = sheetTopAlpha), bottom.copy(alpha = sheetBottomAlpha)),
        sheetColorFallback = bottom,
        defaultDrawerAlpha = (sheetTopAlpha + sheetBottomAlpha) / 2f,
        scrimTop = if (lightWallpaper) Color(0x4DF5F9FF) else Color(0x4D050A18),
        scrimBottom = if (lightWallpaper) Color(0x8CF5F9FF) else Color(0x8C050A18),
        ringBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.15f))),
        labelWeight = FontWeight.Medium,
        clockWeight = FontWeight.Light,
        opaque = opaque,
        wallpaperForeground = wallpaperForeground,
        menuContainer = when {
            opaque -> scheme.surfaceContainerHigh
            dark -> Color(0xDC141F35)
            else -> Color(0xE6F4F8FF)
        },
        menuBorder = when {
            opaque -> scheme.outline
            dark -> Color.White.copy(alpha = 0.28f)
            else -> Color(0xFF8EA4C6).copy(alpha = 0.48f)
        },
        menuCorner = 20.dp,
        menuShadowElevation = if (opaque) 6.dp else 0.dp,
        settingsCardContainer = when {
            opaque -> scheme.surfaceContainerHigh
            dark -> Color.White.copy(alpha = 0.11f)
            else -> Color.White.copy(alpha = 0.72f)
        },
        settingsCardBorder = when {
            opaque -> scheme.outline
            dark -> Color.White.copy(alpha = 0.22f)
            else -> Color(0xFF9CB0CF).copy(alpha = 0.44f)
        },
        settingsCardCorner = 22.dp,
        highlightCardContainer = when {
            opaque -> scheme.primaryContainer
            dark -> scheme.primaryContainer.copy(alpha = 0.45f)
            else -> scheme.primaryContainer.copy(alpha = 0.68f)
        },
        onHighlightCard = scheme.onPrimaryContainer,
        highlightCardBorder = when {
            opaque -> scheme.primary.copy(alpha = 0.7f)
            dark -> scheme.primary.copy(alpha = 0.42f)
            else -> scheme.primary.copy(alpha = 0.35f)
        },
        dividerColor = when {
            dark -> Color.White.copy(alpha = if (opaque) 0.18f else 0.12f)
            else -> scheme.outlineVariant.copy(alpha = if (opaque) 0.85f else 0.55f)
        },
        iconBadgeContainer = when {
            opaque -> scheme.secondaryContainer
            dark -> Color.White.copy(alpha = 0.11f)
            else -> scheme.primaryContainer.copy(alpha = 0.72f)
        },
        iconBadgeContent = if (dark && !opaque) scheme.primary else scheme.onPrimaryContainer,
    )
}

private fun vivid(dark: Boolean, opaque: Boolean, wallpaperForeground: WallpaperForeground): StyleTokens {
    val lightWallpaper = wallpaperForeground == WallpaperForeground.DARK
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFFFF6FCF), onPrimary = Color(0xFF2B0022),
            primaryContainer = Color(0xFF7A1F5E), onPrimaryContainer = Color(0xFFFFD8F1),
            secondary = Color(0xFF9D8CFF), onSecondary = Color(0xFF1B0F66),
            secondaryContainer = Color(0xFF3A2D93), onSecondaryContainer = Color(0xFFE3DCFF),
            tertiary = Color(0xFFFFC857), onTertiary = Color(0xFF3A2600),
            background = Color(0xFF150A2E), onBackground = Color(0xFFF4EEFF),
            surface = Color(0xFF1C0F3D), onSurface = Color(0xFFF4EEFF),
            surfaceVariant = Color(0xFF2F1E5C), onSurfaceVariant = Color(0xFFCFC4EE),
            outline = Color(0xFF9A88D6), outlineVariant = Color(0xFF45337E),
            surfaceContainerLowest = Color(0xFF10062A), surfaceContainerLow = Color(0xFF211246),
            surfaceContainer = Color(0xFF28175A), surfaceContainerHigh = Color(0xFF331E6C),
            surfaceContainerHighest = Color(0xFF3F2680),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFC2188A), onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD6EE), onPrimaryContainer = Color(0xFF5C0042),
            secondary = Color(0xFF5B3FE0), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE3DCFF), onSecondaryContainer = Color(0xFF1B0F66),
            tertiary = Color(0xFF9A5B00), onTertiary = Color.White,
            background = Color(0xFFFFF4FB), onBackground = Color(0xFF2A0A33),
            surface = Color(0xFFFFF8FC), onSurface = Color(0xFF2A0A33),
            surfaceVariant = Color(0xFFF4DDF2), onSurfaceVariant = Color(0xFF63406F),
            outline = Color(0xFF946AAB), outlineVariant = Color(0xFFE2C2E0),
            surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFEEF8),
            surfaceContainer = Color(0xFFFFE6F5), surfaceContainerHigh = Color(0xFFFFDCF0),
            surfaceContainerHighest = Color(0xFFF8D2EA),
        )
    }
    return StyleTokens(
        style = LauncherStyle.VIVID,
        dark = dark,
        colorScheme = scheme,
        iconCornerFraction = 0.5f,
        iconTile = IconTile.RING,
        onWallpaper = if (lightWallpaper) Color(0xFF2A0A33) else Color.White,
        container = scheme.surfaceContainerHigh,
        onContainer = scheme.onSurface,
        containerBorder = scheme.primary.copy(alpha = 0.55f),
        containerCorner = 20.dp,
        sheet = if (dark) gradient(0xFF2B1066, 0xFF4A0F5E, 0xFF0F1F5C) else gradient(0xFFFFE3F4, 0xFFE6E0FF, 0xFFD9ECFF),
        sheetColorFallback = scheme.surface,
        scrimTop = if (lightWallpaper) Color(0x66FFE3F4) else Color(0x591C0A40),
        scrimBottom = if (lightWallpaper) Color(0x99FFE3F4) else Color(0x9910052A),
        ringBrush = Brush.linearGradient(listOf(scheme.primary, scheme.secondary, scheme.tertiary)),
        labelWeight = FontWeight.SemiBold,
        clockWeight = FontWeight.Bold,
        opaque = opaque,
        wallpaperForeground = wallpaperForeground,
        menuContainer = scheme.surfaceContainerHigh,
        menuBorder = scheme.primary.copy(alpha = if (opaque) 0.7f else 0.5f),
        menuCorner = 18.dp,
        menuShadowElevation = 6.dp,
        settingsCardContainer = scheme.surfaceContainer.copy(alpha = if (opaque) 1f else if (dark) 0.88f else 0.92f),
        settingsCardBorder = scheme.primary.copy(alpha = if (opaque) 0.65f else 0.38f),
        settingsCardCorner = 20.dp,
        highlightCardContainer = scheme.primaryContainer.copy(alpha = if (opaque) 1f else 0.68f),
        onHighlightCard = scheme.onPrimaryContainer,
        highlightCardBorder = scheme.primary.copy(alpha = 0.65f),
        dividerColor = scheme.outlineVariant.copy(alpha = 0.6f),
        iconBadgeContainer = scheme.primaryContainer,
        iconBadgeContent = scheme.onPrimaryContainer,
    )
}
