package org.openminimal.launcher.data

/**
 * How app icons are rendered.
 * [STYLE] follows the active base [LauncherStyle]; explicit choices persist across style switches.
 */
enum class IconTreatment {
    /**
     * Follow the active base style:
     * Android uses native original icons, Minimal uses monochrome icons,
     * Glass uses frosted icon tiles, and Vivid uses gradient rings.
     */
    STYLE,

    /** Actual original Android icons (including native adaptive icons) with no artificial framing or legacy backdrop. */
    NATIVE,

    /** Themed monochrome icons using API 33+ adaptive monochrome layers when available, with grayscale fallback. */
    MONOCHROME,
}

/**
 * Shape mask applied to app icons.
 * [STYLE] follows the active base [LauncherStyle]; explicit choices persist across style switches.
 */
enum class IconShape {
    /**
     * Follow the active base style:
     * Android uses the device's native adaptive icon mask, Minimal uses rounded squares,
     * Glass uses squircles, and Vivid uses circles. Explicit native icons use the system mask.
     */
    STYLE,

    /** Native device adaptive icon mask; original non-adaptive icons are drawn uncropped. */
    SYSTEM,

    /** Full circle. */
    CIRCLE,

    /** Continuous-curvature superellipse. */
    SQUIRCLE,

    /** Three rounded corners and a pointed bottom-right corner. */
    TEARDROP,

    /** Moderately rounded square. */
    ROUNDED_SQUARE,

    /** Square with crisp subtle corner rounding. */
    SQUARE,
}

/**
 * Surface treatment for home-screen bars (dock and home search pill).
 * Intentionally scoped to home bars; dialogs, menus, sheets, and settings keep readable style chrome.
 */
enum class SurfaceStyle {
    /**
     * Follow the active base style:
     * Android keeps the dock background transparent and renders the search bar as a tonal Material pill;
     * other styles use their own container chrome.
     */
    STYLE,

    /** Opaque solid tonal container. */
    SOLID,

    /** Transparent / no background panel; content sits directly over the wallpaper. */
    TRANSPARENT,
}

/** Color used for app labels drawn directly over the wallpaper. */
enum class LabelColor {
    /** Automatically follow the active theme's wallpaper-facing foreground color. */
    AUTO,

    /** Crisp white labels regardless of theme mode. */
    WHITE,

    /** Crisp dark labels regardless of theme mode. */
    BLACK,

    /** Match the active accent color. */
    ACCENT,
}

/**
 * Font family used across launcher labels and chrome.
 * Uses only fonts available on the device (Compose built-ins and Android system font families).
 */
enum class LauncherFont {
    SYSTEM,
    SANS,
    SERIF,
    MONOSPACE,
    ROUNDED,
    CONDENSED,
}

/**
 * Accent color source layered on top of the active base style.
 * [STYLE] keeps each base style's default palette; [WALLPAPER] uses Material You dynamic color on Android 12+.
 */
enum class AccentColor {
    STYLE,
    WALLPAPER,
    VIOLET,
    BLUE,
    TEAL,
    GREEN,
    AMBER,
    CORAL,
    ROSE,
    SLATE;

    companion object {
        val SWATCHES: List<AccentColor> = listOf(VIOLET, BLUE, TEAL, GREEN, AMBER, CORAL, ROSE, SLATE)
    }
}

/** Where the home search bar appears on the home screen. */
enum class SearchBarPosition {
    BOTTOM,
    TOP,
    HIDDEN,
}

/** Where the Classic Grid dock appears on the home screen. */
enum class DockPosition {
    BOTTOM,
    TOP,
}

/** Relative vertical order of the dock and search bar when both occupy the same edge. */
enum class BottomBarOrder {
    DOCK_ABOVE_SEARCH,
    SEARCH_ABOVE_DOCK,
}

/** Identifies a configurable home bar rendered above or below the home pages. */
enum class HomeBar {
    DOCK,
    SEARCH,
}

/** Corner shape of the search bar. [STYLE] follows the active base style's container corner. */
enum class SearchBarCorner {
    STYLE,
    PILL,
    ROUNDED,
    SQUARE,
}

/** Action triggered by double-tapping empty space on the home screen. */
enum class DoubleTapAction {
    NONE,
    OPEN_DRAWER,
    OPEN_SETTINGS,
    OPEN_NOTIFICATIONS,
    /** Needs the opt-in accessibility service ([org.openminimal.launcher.system.LauncherAccessibilityService]). */
    LOCK_SCREEN,
}

/** Action triggered by swiping down on empty space on the home screen. */
enum class SwipeDownAction {
    NONE,
    OPEN_NOTIFICATIONS,
    OPEN_SEARCH,
}

/** Action triggered by swiping up on the home screen. */
enum class SwipeUpAction {
    OPEN_DRAWER,
    OPEN_SEARCH,
}

/** Action triggered by swiping left or right on the Vertical List home screen. */
enum class HorizontalSwipeAction {
    NONE,
    OPEN_DRAWER,
    OPEN_SEARCH,
    OPEN_NOTIFICATIONS,
    OPEN_SETTINGS,
}

/** Home screen gesture configuration. Long-press on empty space always opens the Home menu. */
data class GestureSettings(
    val doubleTap: DoubleTapAction = DoubleTapAction.NONE,
    val swipeDown: SwipeDownAction = SwipeDownAction.NONE,
    val swipeUp: SwipeUpAction = SwipeUpAction.OPEN_DRAWER,
    val verticalSwipeLeft: HorizontalSwipeAction = HorizontalSwipeAction.NONE,
    val verticalSwipeRight: HorizontalSwipeAction = HorizontalSwipeAction.NONE,
) {
    val isCustomized: Boolean
        get() = this != GestureSettings()
}

/** Resolved icon rendering path after combining [LauncherStyle] and [AppearanceSettings]. */
enum class ResolvedIconTreatment {
    /** Render the app's original icon (native adaptive mask when shape is [ResolvedIconShape.SYSTEM], no forced legacy backdrop). */
    NATIVE,

    /** Render icon clipped to [ResolvedIconShape] with neutral legacy backdrop (plus optional style tile). */
    STYLED,

    /** Render themed monochrome icon (API 33+ adaptive monochrome layer tinted with theme colors, grayscale fallback). */
    MONOCHROME,
}

/** Resolved icon mask shape after combining [LauncherStyle] and [AppearanceSettings]. */
enum class ResolvedIconShape(val cornerFraction: Float) {
    /** Device's native adaptive icon mask; [cornerFraction] is only used as a Compose placeholder fallback. */
    SYSTEM(0.32f),
    CIRCLE(0.50f),
    SQUIRCLE(0.30f),
    TEARDROP(0.50f),
    ROUNDED_SQUARE(0.18f),
    SQUARE(0.06f),
}

/** Radius in dp; bounded so window and sampled blur stay inexpensive. */
enum class BlurStrength(val radiusDp: Int) { LIGHT(12), MEDIUM(18), STRONG(24) }

/**
 * Fine-grained appearance overrides layered on top of [LauncherSettings.style].
 * Stored independently so customizations persist when switching base styles.
 *
 * Defaults match a stock Android feel when paired with [LauncherStyle.ANDROID]:
 * native adaptive icons without artificial framing, transparent dock without solid/frosted chrome,
 * no dock labels, bottom search bar, auto wallpaper labels with soft shadow, and system font.
 */
data class AppearanceSettings(
    /** Null follows style (Glass on, others off); explicit choices survive style changes. */
    val blurEnabled: Boolean? = null,
    val blurStrength: BlurStrength = BlurStrength.MEDIUM,
    val iconTreatment: IconTreatment = IconTreatment.STYLE,
    /** Applies to Glass tiles only. Icon masks, custom packs and panel materials are independent. */
    val glassIconFrame: Boolean = true,
    val iconShape: IconShape = IconShape.STYLE,
    val dockSurface: SurfaceStyle = SurfaceStyle.STYLE,
    val searchSurface: SurfaceStyle = SurfaceStyle.STYLE,
    val showDock: Boolean = true,
    val showDockLabels: Boolean = false,
    val dockPosition: DockPosition = DockPosition.BOTTOM,
    val bottomBarOrder: BottomBarOrder = BottomBarOrder.DOCK_ABOVE_SEARCH,
    val dockMaxIcons: Int = DEFAULT_DOCK_MAX_ICONS,
    val searchBarPosition: SearchBarPosition = SearchBarPosition.BOTTOM,
    val searchBarCorner: SearchBarCorner = SearchBarCorner.STYLE,
    val drawerIconScale: Float = 1f,
    val showDrawerLabels: Boolean = true,
    /** Null follows the active style sheet; 0f..1f overrides app drawer background opacity (0%–100%). */
    val drawerBackgroundOpacity: Float? = null,
    val labelColor: LabelColor = LabelColor.AUTO,
    val labelShadow: Boolean = true,
    val homeTextOnly: Boolean = false,
    val font: LauncherFont = LauncherFont.SYSTEM,
    val accentColor: AccentColor = AccentColor.STYLE,
    /** Null follows the active style/surface; 0f..1f overrides dock background opacity (0%–100%). */
    val dockBackgroundOpacity: Float? = null,
    /** Null follows the active style; 0..32 dp overrides dock corner radius. */
    val dockCornerRadiusDp: Int? = null,
    /** Multiplier on the workspace icon size. 1f matches the grid. */
    val dockIconScale: Float = 1f,
    /** Selected ADW / Nova / Lawnchair icon pack package name, or null for System default. */
    val iconPackPackage: String? = null,
    /** Whether to style unthemed icons using the active icon pack's iconback/iconmask/iconupon/scale. */
    val iconPackMaskUnsupported: Boolean = true,
    /** Opt-in unread notification dots on app icons (requires system notification access). */
    val showNotificationDots: Boolean = false,
    /** Show unread count inside notification dots when [showNotificationDots] is enabled. */
    val showNotificationCount: Boolean = false,
    /** Folder look used by new folders and by every folder whose own fields are still AUTO (Settings > Folders). */
    val defaultFolderAppearance: FolderAppearance = FolderAppearance(),
    /**
     * Themed icons only: apps without an Android 13 monochrome layer get a monochrome icon synthesized from their
     * artwork. Off keeps them in their original colours, as the Pixel Launcher's themed icons do.
     */
    val synthesizeMonochromeIcons: Boolean = true,
    /**
     * Opt-in notification previews: the newest notification's title and text under a Vertical favorite and a
     * notifications card in the app popup. Kept in memory only, never on disk; off by default so the dots
     * stay count-only unless the user chooses otherwise.
     */
    val showNotificationPreviews: Boolean = false,
    /** Tints each app's notification dot with its icon's dominant colour instead of the style's dot colour. */
    val iconTintedDots: Boolean = false,
) {
    fun blurRequested(style: LauncherStyle): Boolean = blurEnabled ?: (style == LauncherStyle.GLASS)

    /** Compatibility flag: true whenever the home search bar is visible (bottom or top). */
    val showSearchBar: Boolean
        get() = searchBarPosition != SearchBarPosition.HIDDEN

    /** True when any override differs from clean defaults. */
    val isCustomized: Boolean
        get() = this != AppearanceSettings()

    fun normalized(): AppearanceSettings = copy(
        dockMaxIcons = dockMaxIcons.coerceIn(MIN_DOCK_MAX_ICONS, MAX_DOCK_MAX_ICONS),
        drawerIconScale = drawerIconScale.coerceIn(LauncherSettings.MIN_ICON_SCALE, LauncherSettings.MAX_ICON_SCALE),
        drawerBackgroundOpacity = drawerBackgroundOpacity?.coerceIn(0f, 1f),
        dockIconScale = dockIconScale.coerceIn(LauncherSettings.MIN_ICON_SCALE, LauncherSettings.MAX_ICON_SCALE),
        dockBackgroundOpacity = dockBackgroundOpacity?.coerceIn(0f, 1f),
        dockCornerRadiusDp = dockCornerRadiusDp?.coerceIn(MIN_DOCK_CORNER_DP, MAX_DOCK_CORNER_DP),
        iconPackPackage = iconPackPackage?.trim()?.takeIf { it.isNotEmpty() },
    )

    /** True when both the dock and search bar are visible on the same vertical edge of the home screen. */
    val barsShareEdge: Boolean
        get() = showDock && (
            (dockPosition == DockPosition.BOTTOM && searchBarPosition == SearchBarPosition.BOTTOM) ||
                (dockPosition == DockPosition.TOP && searchBarPosition == SearchBarPosition.TOP)
            )

    /** Ordered home bars rendered above the Classic Grid home pages. */
    fun topHomeBars(): List<HomeBar> = orderedBars(
        includeDock = showDock && dockPosition == DockPosition.TOP,
        includeSearch = searchBarPosition == SearchBarPosition.TOP,
    )

    /** Ordered home bars rendered below the Classic Grid home pages (and page indicator). */
    fun bottomHomeBars(): List<HomeBar> = orderedBars(
        includeDock = showDock && dockPosition == DockPosition.BOTTOM,
        includeSearch = searchBarPosition == SearchBarPosition.BOTTOM,
    )

    private fun orderedBars(includeDock: Boolean, includeSearch: Boolean): List<HomeBar> = when {
        includeDock && includeSearch -> when (bottomBarOrder) {
            BottomBarOrder.DOCK_ABOVE_SEARCH -> listOf(HomeBar.DOCK, HomeBar.SEARCH)
            BottomBarOrder.SEARCH_ABOVE_DOCK -> listOf(HomeBar.SEARCH, HomeBar.DOCK)
        }
        includeDock -> listOf(HomeBar.DOCK)
        includeSearch -> listOf(HomeBar.SEARCH)
        else -> emptyList()
    }

    fun resolveIconTreatment(style: LauncherStyle): ResolvedIconTreatment = when (iconTreatment) {
        IconTreatment.STYLE -> when (style) {
            LauncherStyle.ANDROID -> ResolvedIconTreatment.NATIVE
            LauncherStyle.MINIMAL -> ResolvedIconTreatment.MONOCHROME
            LauncherStyle.GLASS, LauncherStyle.VIVID -> ResolvedIconTreatment.STYLED
        }
        IconTreatment.NATIVE -> ResolvedIconTreatment.NATIVE
        IconTreatment.MONOCHROME -> ResolvedIconTreatment.MONOCHROME
    }

    fun resolveIconShape(style: LauncherStyle): ResolvedIconShape = when (iconShape) {
        IconShape.STYLE -> if (iconTreatment == IconTreatment.NATIVE) ResolvedIconShape.SYSTEM else when (style) {
            LauncherStyle.ANDROID -> ResolvedIconShape.SYSTEM
            LauncherStyle.MINIMAL -> ResolvedIconShape.ROUNDED_SQUARE
            LauncherStyle.GLASS -> ResolvedIconShape.SQUIRCLE
            LauncherStyle.VIVID -> ResolvedIconShape.CIRCLE
        }
        IconShape.SYSTEM -> ResolvedIconShape.SYSTEM
        IconShape.CIRCLE -> ResolvedIconShape.CIRCLE
        IconShape.SQUIRCLE -> ResolvedIconShape.SQUIRCLE
        IconShape.TEARDROP -> ResolvedIconShape.TEARDROP
        IconShape.ROUNDED_SQUARE -> ResolvedIconShape.ROUNDED_SQUARE
        IconShape.SQUARE -> ResolvedIconShape.SQUARE
    }

    companion object {
        const val MIN_DOCK_CORNER_DP = 0
        const val MAX_DOCK_CORNER_DP = 32
        const val MIN_DOCK_MAX_ICONS = 3
        const val MAX_DOCK_MAX_ICONS = 7
        const val DEFAULT_DOCK_MAX_ICONS = 5
    }
}

/** Effective maximum icon count allowed in the Classic Grid dock. */
fun LauncherSettings.effectiveDockMaxIcons(): Int = appearance.dockMaxIcons
