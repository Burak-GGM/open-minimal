package org.openminimal.launcher.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openminimal.launcher.R
import org.openminimal.launcher.data.AccentColor
import org.openminimal.launcher.data.LauncherDeviceProfile
import org.openminimal.launcher.ui.components.LauncherHaptic
import org.openminimal.launcher.ui.components.LocalLauncherHaptics
import org.openminimal.launcher.ui.theme.LocalStyleTokens
import org.openminimal.launcher.ui.theme.accentSwatchColor

@Composable
fun SettingsPageScaffold(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    val tokens = LocalStyleTokens.current
    val listState = rememberLazyListState()
    val showTopDivider by remember { derivedStateOf { listState.canScrollBackward } }
    Column(
        Modifier
            .fillMaxSize()
            .background(tokens.sheet)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val maxContentWidth = Modifier.widthIn(max = LauncherDeviceProfile.SETTINGS_MAX_WIDTH_DP.dp).fillMaxWidth()
        Row(
            maxContentWidth
                .heightIn(min = 60.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = if (showTopDivider) tokens.dividerColor else Color.Transparent,
        )
        LazyColumn(
            state = listState,
            modifier = maxContentWidth.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.25.sp,
        ),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 12.dp, top = 8.dp, bottom = 0.dp)
            .semantics { heading() },
    )
}

@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.settingsCardCorner)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.settingsCardContainer, shape)
            .let { m -> tokens.settingsCardBorder?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
            .padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
fun SettingsHighlightCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.settingsCardCorner)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.highlightCardContainer, shape)
            .let { m -> tokens.highlightCardBorder?.let { m.border(tokens.borderWidth, it, shape) } ?: m }
            .padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
fun SettingsDivider(modifier: Modifier = Modifier, insetStart: Dp = 16.dp) {
    val tokens = LocalStyleTokens.current
    HorizontalDivider(
        modifier = modifier.padding(start = insetStart, end = 16.dp),
        thickness = 1.dp,
        color = tokens.dividerColor,
    )
}

/**
 * Progressive-disclosure card for power-user options: casual users see a clean single-row summary,
 * while power users tap once to reveal fine-grained controls without losing any setting.
 */
@Composable
fun AdvancedSection(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = org.openminimal.launcher.ui.components.LocalReduceMotion.current
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val expandedState = stringResource(if (expanded) R.string.vertical_group_expanded else R.string.vertical_group_collapsed)
    SettingsCard(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics(mergeDescendants = true) { stateDescription = expandedState }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(if (expanded) 180f else 0f),
            )
        }
        if (reduceMotion) {
            if (expanded) {
                SettingsDivider()
                content()
            }
        } else {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    SettingsDivider()
                    content()
                }
            }
        }
    }
}

@Composable
fun SettingsIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp))
    Box(
        modifier
            .size(40.dp)
            .clip(shape)
            .background(containerColor ?: tokens.iconBadgeContainer, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor ?: tokens.iconBadgeContent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 2.dp),
    )
}

@Composable
fun NavRow(title: String, summary: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) {
            SettingsIconBadge(icon)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun SwitchRow(
    title: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    hapticFeedback: Boolean = true,
) {
    val haptics = LocalLauncherHaptics.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    if (hapticFeedback) haptics.performToggle(next)
                    onCheckedChange(next)
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
            } else null,
        )
    }
}

/** Slider that shows changes live in [onChange] and persists once the drag ends via [onCommit]. */
@Composable
fun SliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
) {
    val tokens = LocalStyleTokens.current
    val sliderState = remember(range, steps) { SliderState(value.coerceIn(range.start, range.endInclusive), steps, range) }
    LaunchedEffect(value) {
        val clamped = value.coerceIn(range.start, range.endInclusive)
        if (sliderState.value != clamped) sliderState.value = clamped
    }
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.iconBadgeContainer)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.iconBadgeContent,
                )
            }
        }
        Slider(
            state = sliderState,
            enabled = enabled,
            onValueChange = onChange,
            onValueChangeFinished = { onCommit(sliderState.value) },
            modifier = Modifier.padding(top = 4.dp).semantics {
                contentDescription = title
                stateDescription = valueLabel
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
    chipFontFamily: ((T) -> FontFamily)? = null,
) {
    val tokens = LocalStyleTokens.current
    val haptics = LocalLauncherHaptics.current
    val chipShape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 12.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (summary != null) {
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        FlowRow(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) haptics.perform(LauncherHaptic.TOGGLE_ON)
                        onSelect(value)
                    },
                    enabled = enabled,
                    shape = chipShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.iconBadgeContainer,
                        selectedLabelColor = tokens.iconBadgeContent,
                        selectedLeadingIconColor = tokens.iconBadgeContent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = enabled,
                        selected = isSelected,
                        borderColor = tokens.settingsCardBorder ?: tokens.dividerColor,
                        selectedBorderColor = Color.Transparent,
                    ),
                    label = {
                        val family = chipFontFamily?.invoke(value)
                        if (family != null) Text(label, fontFamily = family) else Text(label)
                    },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentSwatchRow(
    title: String,
    swatches: List<Pair<AccentColor, String>>,
    selected: AccentColor,
    dark: Boolean,
    onSelect: (AccentColor) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalLauncherHaptics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = scheme.onSurface,
        )
        FlowRow(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            swatches.forEach { (accent, label) ->
                val swatchColor = accentSwatchColor(accent, dark)
                val isSelected = accent == selected
                val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF111114) else Color.White
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = {
                                if (!isSelected) haptics.perform(LauncherHaptic.TOGGLE_ON)
                                onSelect(accent)
                            },
                        )
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(swatchColor, CircleShape)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) scheme.onSurface else scheme.outlineVariant,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = checkTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResetSectionButton(
    onClick: () -> Unit,
    label: String = stringResource(R.string.action_reset_section),
    enabled: Boolean = true,
) {
    val tokens = LocalStyleTokens.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(minOf(tokens.settingsCardCorner, 16.dp)),
        border = BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: MaterialTheme.colorScheme.outline),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(label)
    }
}

/** A selectable preview card: [preview] on top, [title] and [description] below. */
@Composable
fun PreviewChoiceCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val tokens = LocalStyleTokens.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(tokens.settingsCardCorner)
    val borderStroke = if (selected) {
        BorderStroke(2.dp, scheme.primary)
    } else {
        BorderStroke(tokens.borderWidth, tokens.settingsCardBorder ?: scheme.outlineVariant.copy(alpha = 0.6f))
    }
    Box(
        modifier
            .clip(shape)
            .background(if (selected) tokens.highlightCardContainer else tokens.settingsCardContainer, shape)
            .border(borderStroke, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { preview() }
            val titleColor = if (selected) tokens.onHighlightCard else scheme.onSurface
            val descColor = if (selected) tokens.onHighlightCard.copy(alpha = 0.82f) else scheme.onSurfaceVariant
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = descColor,
                    fontSize = 12.sp,
                )
            }
        }
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
