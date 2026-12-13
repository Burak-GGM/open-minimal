package org.openminimal.launcher.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppEntry
import org.openminimal.launcher.data.RestoredWidgetPlaceholder
import org.openminimal.launcher.data.RestoredWidgetPlaceholders
import org.openminimal.launcher.ui.components.AppIcon
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.frostedPanel
import org.openminimal.launcher.widget.WidgetRuntime

/** Live device-side state for one restored widget provider, resolved off the main thread. */
@Immutable
internal data class ResolvedRestoredProvider(
    val installed: Boolean,
    val liveLabel: String?,
    val fallbackIcon: ImageBitmap?,
)

/**
 * Resolves installed status, live label, and fallback provider icon for [placeholders] on
 * [Dispatchers.Default]. Re-runs whenever [allApps] or [refreshKey] changes so installing a
 * missing app flips its placeholder into the ready-to-set-up state automatically.
 */
@Composable
internal fun rememberRestoredProviders(
    placeholders: List<RestoredWidgetPlaceholder>,
    allApps: List<AppEntry>,
    refreshKey: Any,
): Map<String, ResolvedRestoredProvider> {
    val providers = remember(placeholders) { placeholders.map { it.provider }.distinct() }
    return rememberResolvedProviders(providers, allApps, refreshKey)
}

/**
 * The resolver behind [rememberRestoredProviders], keyed by provider strings so Settings → Back up & restore
 * cards share the exact installed/label/icon logic of the home placeholders.
 */
@Composable
internal fun rememberResolvedProviders(
    providers: List<String>,
    allApps: List<AppEntry>,
    refreshKey: Any,
): Map<String, ResolvedRestoredProvider> {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val dpi = resources.displayMetrics.densityDpi
    val iconPx = with(density) { 48.dp.roundToPx().coerceAtLeast(1) }
    val appKeys = remember(allApps) {
        allApps.filterNot { it.isShortcut }.associateBy { it.packageName to it.profileSerial }
    }
    val resolved by produceState<Map<String, ResolvedRestoredProvider>>(
        initialValue = emptyMap(),
        key1 = providers,
        key2 = appKeys,
        key3 = Triple(refreshKey, dpi, iconPx),
    ) {
        if (providers.isEmpty()) {
            value = emptyMap()
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            val runtime = WidgetRuntime.get(context)
            val installedMap = runtime.platform.installedWithKeys().toMap()
            val pm = context.packageManager
            providers.associateWith { provider ->
                val info = installedMap[provider]
                if (info == null) {
                    ResolvedRestoredProvider(installed = false, liveLabel = null, fallbackIcon = null)
                } else {
                    val liveLabel = runCatching { info.loadLabel(pm).takeIf { it.isNotBlank() } }.getOrNull()
                    val pkgSerial = RestoredWidgetPlaceholders.providerPackageAndSerial(provider)
                    val hasAppEntry = pkgSerial != null && pkgSerial in appKeys
                    val fallbackIcon = if (hasAppEntry) {
                        null
                    } else {
                        val drawable = runCatching { info.loadIcon(context, dpi) }.getOrNull()
                            ?: runCatching { pm.getApplicationIcon(info.provider.packageName) }.getOrNull()
                        runCatching { drawable?.toBitmap(iconPx, iconPx)?.asImageBitmap() }.getOrNull()
                    }
                    ResolvedRestoredProvider(installed = true, liveLabel = liveLabel, fallbackIcon = fallbackIcon)
                }
            }
        }
    }
    return resolved
}

/** Looks up the matching launchable [AppEntry] for a widget provider key so icons follow icon packs and shapes. */
internal fun matchProviderApp(provider: String, appsByPackageProfile: Map<Pair<String, Long?>, AppEntry>): AppEntry? =
    RestoredWidgetPlaceholders.providerPackageAndSerial(provider)?.let { appsByPackageProfile[it] }

/** Display name for a restored widget placeholder: live provider label when installed, else saved backup metadata. */
internal fun restoredPlaceholderLabel(
    placeholder: RestoredWidgetPlaceholder,
    resolved: ResolvedRestoredProvider?,
): String = resolved?.liveLabel?.takeIf { it.isNotBlank() } ?: RestoredWidgetPlaceholders.fallbackLabel(placeholder.widget)

/** The provider's app for TalkBack: the launcher entry's name, else the package when the app is not installed. */
internal fun restoredPlaceholderAppName(
    placeholder: RestoredWidgetPlaceholder,
    appEntry: AppEntry?,
    widgetLabel: String,
): String = appEntry?.label
    ?: RestoredWidgetPlaceholders.providerPackageAndSerial(placeholder.provider)?.first
    ?: widgetLabel

/**
 * Home-screen placeholder card for a restored third-party widget waiting for bind consent / configuration,
 * modelled on Launcher3's `PendingAppWidgetHostView`. Follows [LocalStyleTokens] across Minimal, Android,
 * Glass and Vivid, and adapts its layout from 1×1 cells up to multi-row Classic and Vertical spans.
 */
@Composable
internal fun RestoredWidgetPlaceholderCard(
    label: String,
    installed: Boolean,
    loading: Boolean,
    appEntry: AppEntry?,
    fallbackIcon: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val corner = tokens.containerCorner.coerceAtMost(24.dp)
    val shape = RoundedCornerShape(corner)
    // Keep Glass dark cards legible over any wallpaper by matching the frosted menu tint when container is very sheer.
    val baseFill = if (!tokens.opaque && tokens.container.alpha < 0.45f) {
        tokens.menuContainer.copy(alpha = 0.78f)
    } else {
        tokens.container
    }
    val disabled = !loading && !installed
    val fill = if (disabled && !tokens.opaque) baseFill.copy(alpha = baseFill.alpha * 0.85f) else baseFill
    val contentAlpha = if (disabled) {
        if (tokens.contrastBoost) 0.85f else 0.56f
    } else {
        1f
    }
    val outlineColor = (tokens.containerBorder ?: tokens.colorScheme.outline.copy(alpha = if (tokens.contrastBoost) 1f else 0.6f))
        .let { if (disabled) it.copy(alpha = it.alpha * 0.7f) else it }
    val subtitle = when {
        loading -> null
        installed -> stringResource(R.string.widget_restored_tap_to_set_up)
        else -> stringResource(R.string.widget_restored_app_missing)
    }
    val subtitleColor = if (disabled) {
        tokens.onContainer.copy(alpha = contentAlpha)
    } else {
        tokens.colorScheme.primary
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clip(shape)
            .background(fill, shape)
            .frostedPanel(shape, fill)
            .drawBehind {
                val stroke = (if (tokens.contrastBoost) tokens.borderWidth else 1.5.dp).toPx()
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(corner.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val cardHeight = maxHeight
        val compactSquare = maxWidth < 110.dp && cardHeight < 110.dp
        val shortRow = !compactSquare && cardHeight < 116.dp
        when {
            compactSquare -> Column(
                Modifier.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                PlaceholderIcon(appEntry, fallbackIcon, size = 28.dp, alpha = contentAlpha, tint = tokens.onContainer)
                if (cardHeight >= 72.dp) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = tokens.fontFamily,
                            fontWeight = tokens.labelWeight,
                        ),
                        color = tokens.onContainer.copy(alpha = contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            shortRow -> Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlaceholderIcon(appEntry, fallbackIcon, size = 34.dp, alpha = contentAlpha, tint = tokens.onContainer)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = tokens.fontFamily,
                            fontWeight = tokens.labelWeight,
                        ),
                        color = tokens.onContainer.copy(alpha = contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = tokens.fontFamily),
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            else -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                PlaceholderIcon(appEntry, fallbackIcon, size = 40.dp, alpha = contentAlpha, tint = tokens.onContainer)
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = tokens.fontFamily,
                        fontWeight = tokens.labelWeight,
                    ),
                    color = tokens.onContainer.copy(alpha = contentAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = tokens.fontFamily),
                        color = subtitleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceholderIcon(
    appEntry: AppEntry?,
    fallbackIcon: ImageBitmap?,
    size: Dp,
    alpha: Float,
    tint: Color,
) {
    val tokens = LocalStyleTokens.current
    Box(Modifier.size(size).alpha(alpha), contentAlignment = Alignment.Center) {
        when {
            appEntry != null -> AppIcon(appEntry, size)
            fallbackIcon != null -> Image(
                bitmap = fallbackIcon,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(size * 0.28f))
                    .background(tokens.iconBadgeContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LauncherIcons.LayoutGrid,
                    contentDescription = null,
                    tint = tint.copy(alpha = 0.8f),
                    modifier = Modifier.size(size * 0.56f),
                )
            }
        }
    }
}
