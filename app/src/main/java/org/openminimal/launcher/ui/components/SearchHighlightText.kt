package org.openminimal.launcher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import org.openminimal.launcher.data.SearchHighlight
import org.openminimal.launcher.ui.theme.LocalStyleTokens

/**
 * [label] with the part [query] matched in bold, like Lawnchair's search results. Weight only, no color:
 * the drawer can sit on a wallpaper, and a bolder weight keeps the style's own contrast (and Contrast Boost)
 * intact. Returns the plain label while there is nothing to highlight, so the idle drawer allocates nothing.
 */
@Composable
internal fun rememberHighlightedLabel(label: String, query: String): AnnotatedString {
    val base = LocalStyleTokens.current.labelWeight
    return remember(label, query, base) {
        val ranges = if (query.isBlank()) emptyList() else SearchHighlight.ranges(label, query)
        if (ranges.isEmpty()) {
            AnnotatedString(label)
        } else {
            // A style whose labels are already bold needs a step more to stand out.
            val weight = if (base.weight >= FontWeight.Bold.weight) FontWeight.Black else FontWeight.Bold
            buildAnnotatedString {
                append(label)
                for (r in ranges) addStyle(SpanStyle(fontWeight = weight), r.first, r.last + 1)
            }
        }
    }
}
