package org.openminimal.launcher.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AppSearch
import org.openminimal.launcher.data.LayoutMode
import org.openminimal.launcher.ui.SettingsPage
import org.openminimal.launcher.ui.components.LauncherIcons
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/** Indexable entry for instant bilingual Settings search without reflection or Compose UI coupling. */
internal data class SettingsSearchEntry(
    val page: SettingsPage,
    @param:StringRes val titleRes: Int,
    @param:StringRes val summaryRes: Int? = null,
    val keywords: List<String> = emptyList(),
)

internal val SETTINGS_SEARCH_CATALOG: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        page = SettingsPage.HOME_SCREEN,
        titleRes = R.string.settings_home_screen,
        summaryRes = R.string.settings_advanced_home_summary,
        keywords = listOf(
            "home", "grid", "list", "columns", "wallpaper", "status bar", "rotation", "scrubber", "lock",
            "ana ekran", "düzen", "ızgara", "liste", "sütun", "duvar kağıdı", "durum çubuğu", "döndürme", "harf çubuğu", "kilit",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.ICONS_AND_STYLE,
        titleRes = R.string.settings_icons_and_style,
        summaryRes = R.string.category_style_summary,
        keywords = listOf(
            "appearance", "style", "theme", "icons", "fonts", "colors", "glass", "minimal", "vivid", "android",
            "görünüm", "stil", "tema", "simge", "ikon", "yazı", "renk", "cam",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.WIDGETS,
        titleRes = R.string.settings_widgets,
        summaryRes = R.string.category_widgets_summary,
        keywords = listOf(
            "widget", "widgets", "clock", "at a glance", "calendar", "agenda", "music", "spotify", "media", "ai", "smart stack",
            "widgetlar", "saat", "takvim", "ajanda", "müzik", "oynatıcı", "yapay zeka", "bir bakışta",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.DOCK,
        titleRes = R.string.settings_dock,
        summaryRes = R.string.category_dock_summary,
        keywords = listOf(
            "dock", "bottom bar", "favorite bar", "alt çubuk", "sabitleme", "arka plan",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.DRAWER,
        titleRes = R.string.settings_drawer,
        summaryRes = R.string.category_drawer_summary,
        keywords = listOf(
            "drawer", "all apps", "suggestions", "sort", "columns", "hidden apps", "uygulama çekmecesi", "tüm uygulamalar", "önerilen", "sıralama",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.FOLDERS,
        titleRes = R.string.settings_folders,
        summaryRes = R.string.category_folders_summary,
        keywords = listOf(
            "folder", "folders", "group", "stack", "klasr", "klasör", "klasörler", "grup",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.FOCUS,
        titleRes = R.string.focus_title,
        summaryRes = R.string.focus_apps_summary,
        keywords = listOf(
            "focus", "wellbeing", "screen time", "limit", "pause", "breathe", "mindful", "cooldown", "grayscale", "schedule", "distracting",
            "odak", "odak modu", "dijital denge", "ekran süresi", "sınır", "limit", "mola", "nefes", "soğuma", "gri", "zamanlama", "program",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.SEARCH,
        titleRes = R.string.settings_search,
        summaryRes = R.string.category_search_summary,
        keywords = listOf(
            "search", "search bar", "offline", "web search", "privacy", "keyboard",
            "arama", "arama çubuğu", "çevrimdışı", "web araması", "gizlilik", "klavye",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.GESTURES,
        titleRes = R.string.settings_gestures,
        summaryRes = R.string.category_gestures_summary,
        keywords = listOf(
            "gesture", "gestures", "swipe", "double tap", "lock screen", "haptic",
            "hareket", "hareketler", "jest", "kaydırma", "kaydır", "çift dokun", "ekran kilidi", "titreşim",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.ICONS,
        titleRes = R.string.settings_icons,
        summaryRes = R.string.settings_icons_summary,
        keywords = listOf(
            "icon", "icons", "stock android", "stok android", "monochrome", "tek renk", "icon pack", "shape", "squircle", "circle", "teardrop", "notification dot", "badge", "labels",
            "simge", "simgeler", "ikon", "simge paketi", "şekil", "bildirim noktası", "etiket",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.FONTS_AND_COLORS,
        titleRes = R.string.settings_fonts_and_colors,
        summaryRes = R.string.settings_section_colors,
        keywords = listOf(
            "font", "typography", "color", "accent", "theme", "dark", "light", "wallpaper tint", "dimming", "text size", "density",
            "yazı tipi", "fontlar", "renk", "vurgu", "koyu", "açık", "karartma", "metin boyutu", "yoğunluk",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.PRESET_STORE,
        titleRes = R.string.store_title,
        summaryRes = R.string.store_summary,
        keywords = listOf("store", "preset", "wallpaper", "themes", "store icon", "mağaza", "hazır ayar", "duvar kağıdı", "tema"),
    ),
    SettingsSearchEntry(
        page = SettingsPage.STYLE_PRESETS,
        titleRes = R.string.settings_style_presets,
        summaryRes = R.string.category_style_summary,
        keywords = listOf(
            "preset", "presets", "template", "niagara", "nova", "lawnchair", "minimal", "glass",
            "hazır ayar", "hazır stiller", "şablon",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.ACCESSIBILITY,
        titleRes = R.string.settings_section_accessibility,
        summaryRes = R.string.settings_accessibility_summary,
        keywords = listOf(
            "accessibility", "contrast", "reduce transparency", "reduce motion", "opaque",
            "erişilebilirlik", "kontrast", "saydamlığı azalt", "hareketi azalt",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.HIDDEN_APPS,
        titleRes = R.string.hidden_apps_title,
        summaryRes = R.string.hidden_apps_note,
        keywords = listOf(
            "hidden", "hide", "unhide", "lock", "gizli", "gizle", "uygulama gizle", "kilit",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.CUSTOMIZED_APPS,
        titleRes = R.string.customized_apps_title,
        summaryRes = R.string.customized_apps_note,
        keywords = listOf(
            "customize", "rename", "custom icon", "gallery", "özelleştir", "yeniden adlandır", "özel simge", "galeri",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.BACKUP,
        titleRes = R.string.settings_section_backup_restore,
        summaryRes = R.string.category_backup_summary,
        keywords = listOf(
            "backup", "export", "restore", "import", "json", "file", "yedek", "yedekle", "dışa aktar", "geri yükle", "içe aktar",
        ),
    ),
    SettingsSearchEntry(
        page = SettingsPage.ABOUT,
        titleRes = R.string.settings_section_about,
        summaryRes = R.string.category_about_summary,
        keywords = listOf(
            "about", "privacy policy", "gizlilik politikası", "support", "destek", "version", "language", "license", "default launcher", "onboarding", "setup", "reset",
            "hakkında", "sürüm", "dil", "lisans", "varsayılan başlatıcı", "kurulum", "sıfırla",
        ),
    ),
)

internal fun filterSettingsEntries(
    entries: List<SettingsSearchEntry>,
    query: String,
    layout: LayoutMode,
    resolveTitle: (Int) -> String,
    resolveSummary: (Int) -> String = { "" },
): List<SettingsSearchEntry> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return emptyList()
    val titleHits = mutableListOf<SettingsSearchEntry>()
    val summaryHits = mutableListOf<SettingsSearchEntry>()
    val keywordHits = mutableListOf<SettingsSearchEntry>()
    for (entry in entries) {
        if (entry.page.forLayout(layout) != entry.page) continue
        val title = resolveTitle(entry.titleRes)
        if (AppSearch.matches(title, trimmed)) {
            titleHits += entry
            continue
        }
        val summary = entry.summaryRes?.let(resolveSummary).orEmpty()
        if (summary.isNotEmpty() && AppSearch.matches(summary, trimmed)) {
            summaryHits += entry
            continue
        }
        if (entry.keywords.any { AppSearch.matches(it, trimmed) }) {
            keywordHits += entry
        }
    }
    return titleHits + summaryHits + keywordHits
}

internal fun settingsSearchIcon(page: SettingsPage): ImageVector = when (page) {
    SettingsPage.ROOT, SettingsPage.HOME_SCREEN -> Icons.Outlined.Home
    SettingsPage.DOCK -> SettingsIcons.Dock
    SettingsPage.DRAWER -> LauncherIcons.AppsGrid
    SettingsPage.FOLDERS -> LauncherIcons.Folder
    SettingsPage.ICONS_AND_STYLE, SettingsPage.FONTS_AND_COLORS -> LauncherIcons.StylePalette
    SettingsPage.ICONS -> SettingsIcons.IconsShape
    SettingsPage.PRESET_STORE, SettingsPage.STYLE_PRESETS -> SettingsIcons.Presets
    SettingsPage.ACCESSIBILITY -> LauncherIcons.Accessibility
    SettingsPage.WIDGETS -> SettingsIcons.Widgets
    SettingsPage.SEARCH -> Icons.Filled.Search
    SettingsPage.GESTURES -> SettingsIcons.Gestures
    SettingsPage.FOCUS -> LauncherIcons.Hourglass
    SettingsPage.HIDDEN_APPS -> LauncherIcons.VisibilityOff
    SettingsPage.CUSTOMIZED_APPS -> LauncherIcons.EditPencil
    SettingsPage.BACKUP -> SettingsIcons.Backup
    SettingsPage.ABOUT, SettingsPage.ABOUT_LICENSES -> Icons.Outlined.Info
}

@Composable
internal fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.settingsCardCorner)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(tokens.settingsCardContainer, shape)
            .let { m -> tokens.settingsCardBorder?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
            .padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    stringResource(R.string.settings_search_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_clear_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
