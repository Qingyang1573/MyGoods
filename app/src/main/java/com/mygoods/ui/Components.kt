@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.mygoods.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mygoods.core.*
import java.io.File
import java.util.Locale

// Brand teal and mint come from the launcher icon; paper and graphite keep the original tone.
private val LightColors =
    lightColorScheme(
        primary = Color(0xFF1D5F58),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD5ECE5),
        onPrimaryContainer = Color(0xFF0A2F2B),
        secondary = Color(0xFF4C6360),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE1EBE8),
        onSecondaryContainer = Color(0xFF16302C),
        tertiary = Color(0xFF8F5419),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFBE5CF),
        onTertiaryContainer = Color(0xFF3A1F00),
        background = Color(0xFFF7F6F2),
        onBackground = Color(0xFF1B1F1E),
        surface = Color(0xFFF7F6F2),
        onSurface = Color(0xFF1B1F1E),
        surfaceVariant = Color(0xFFE6E8E4),
        onSurfaceVariant = Color(0xFF596160),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF2F1ED),
        surfaceContainer = Color(0xFFECEBE6),
        surfaceContainerHigh = Color(0xFFE6E5E0),
        surfaceContainerHighest = Color(0xFFE0DFDA),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFF2C3130),
        inverseOnSurface = Color(0xFFEFF1EF),
        inversePrimary = Color(0xFF84D2C3),
        outline = Color(0xFF7C8482),
        outlineVariant = Color(0xFFDFDED8),
        error = Color(0xFFB3261E),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
    )
private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF84D2C3),
        onPrimary = Color(0xFF00372F),
        primaryContainer = Color(0xFF1C4943),
        onPrimaryContainer = Color(0xFFCBEEE5),
        secondary = Color(0xFFB2CCC7),
        onSecondary = Color(0xFF1D3532),
        secondaryContainer = Color(0xFF2A3735),
        onSecondaryContainer = Color(0xFFDCE8E5),
        tertiary = Color(0xFFF0BA85),
        onTertiary = Color(0xFF4B2800),
        tertiaryContainer = Color(0xFF5B3A17),
        onTertiaryContainer = Color(0xFFFFDCBE),
        background = Color(0xFF121514),
        onBackground = Color(0xFFE3E7E5),
        surface = Color(0xFF121514),
        onSurface = Color(0xFFE3E7E5),
        surfaceVariant = Color(0xFF2B302F),
        onSurfaceVariant = Color(0xFFA8B0AD),
        surfaceContainerLowest = Color(0xFF0D100F),
        surfaceContainerLow = Color(0xFF1A1D1C),
        surfaceContainer = Color(0xFF1F2322),
        surfaceContainerHigh = Color(0xFF282C2B),
        surfaceContainerHighest = Color(0xFF323736),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFE3E7E5),
        inverseOnSurface = Color(0xFF2C3130),
        inversePrimary = Color(0xFF1D5F58),
        outline = Color(0xFF7E8784),
        outlineVariant = Color(0xFF303533),
    )

private fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

private val GoodsTypography =
    Typography().run {
        copy(
            displaySmall = displaySmall.tabular(),
            headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold).tabular(),
            headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
            headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
            titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold).tabular(),
            titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
            titleSmall = titleSmall.copy(fontWeight = FontWeight.Medium).tabular(),
            bodyLarge = bodyLarge.tabular(),
            bodyMedium = bodyMedium.tabular(),
            bodySmall = bodySmall.tabular(),
            labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium).tabular(),
            labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium).tabular(),
            labelSmall = labelSmall.tabular(),
        )
    }

@Composable
fun GoodsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = GoodsTypography,
        shapes =
            Shapes(
                extraSmall = RoundedCornerShape(6.dp),
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(14.dp),
                large = RoundedCornerShape(20.dp),
                extraLarge = RoundedCornerShape(28.dp),
            ),
        content = content,
    )
}

/** Hint text adapts to tinted summary cards. */
private val LocalHintColor = compositionLocalOf<Color?> { null }

/** White cards on paper in light mode; a lifted tone without borders in dark mode. */
@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    spacing: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = isSystemInDarkTheme()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color =
            if (dark) MaterialTheme.colorScheme.surfaceContainerLow
            else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (dark) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** Brand-tinted card for headline figures: holdings, costs and period totals. */
@Composable
fun SummaryCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        CompositionLocalProvider(
            LocalHintColor provides colors.onPrimaryContainer.copy(alpha = .72f)
        ) {
            Column(
                Modifier.padding(padding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SummaryDivider() {
    HorizontalDivider(color = LocalContentColor.current.copy(alpha = .12f))
}

/** Large figure that steps down instead of wrapping or ellipsizing an amount. */
@Composable
fun Figure(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    color: Color = Color.Unspecified,
) {
    val resolved = if (color == Color.Unspecified) LocalContentColor.current else color
    BasicText(
        text,
        modifier,
        style = style.copy(color = resolved),
        maxLines = 1,
        autoSize =
            TextAutoSize.StepBased(
                minFontSize = 13.sp,
                maxFontSize = style.fontSize,
                stepSize = 1.sp,
            ),
    )
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        trailing?.invoke(this)
    }
}

/** Evenly divided pill selector used for status views, statistic tabs, periods and metrics. */
@Composable
fun SegmentedTabs(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    counts: List<Int>? = null,
) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Counts are supplementary; drop them before labels would be clipped.
        val counts = counts.takeIf { maxWidth / options.size >= 70.dp * fontScale }
        Row(
            Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(colors.surfaceContainer)
                .selectableGroup()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { index, label ->
                val active = selected == label
                val container by
                    animateColorAsState(
                        if (!active) Color.Transparent
                        else if (dark) colors.surfaceContainerHighest
                        else colors.surfaceContainerLowest,
                        label = "segment",
                    )
                Row(
                    Modifier.weight(1f)
                        .heightIn(min = 44.dp)
                        .shadow(if (active && !dark) 1.dp else 0.dp, MaterialTheme.shapes.small)
                        .clip(MaterialTheme.shapes.small)
                        .background(container)
                        .selectable(active, role = Role.Tab, onClick = { onSelect(label) })
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                    counts?.getOrNull(index)?.let { count ->
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "$count",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) colors.primary else colors.outline,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Compact dropdown trigger for scope controls; the same height as [PillButton]. */
@Composable
fun PillDropdown(
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    highlighted: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        PillButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            highlighted = highlighted,
        ) {
            if (leading != null) Icon(leading, null, Modifier.size(18.dp))
            Text(
                value,
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Icon(
                Icons.Outlined.ExpandMore,
                null,
                Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
            )
        }
        DropdownMenu(
            expanded,
            { expanded = false },
            Modifier.heightIn(max = 360.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            option,
                            fontWeight =
                                if (option == value) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    trailingIcon =
                        if (option == value) {
                            {
                                Icon(
                                    Icons.Outlined.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = CircleShape,
        color = if (highlighted) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            content = content,
        )
    }
}

/** Disclosure row for optional form groups and secondary lists. */
@Composable
fun ExpanderRow(
    text: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (trailingText != null)
            Text(
                trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        Icon(
            Icons.Outlined.ExpandMore,
            null,
            Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Rounded square with a tinted background for list and settings icons. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary, size: Int = 36) {
    Box(
        Modifier.size(size.dp).clip(MaterialTheme.shapes.small).background(tint.copy(alpha = .12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size((size * .56f).dp), tint = tint)
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    supporting: String? = null,
    trailing: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) Hint(supporting)
        }
        if (trailing != null)
            Text(
                trailing,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            null,
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

/** Graphic-only status colors: teal for active, warm amber for stock waiting to be used. */
@Composable
fun statusColor(status: Status): Color =
    when (status) {
        Status.ACTIVE -> MaterialTheme.colorScheme.primary
        Status.STOCK -> if (isSystemInDarkTheme()) Color(0xFFE2B36E) else Color(0xFFD9963A)
        Status.OUT -> MaterialTheme.colorScheme.outline
    }

/** Proportional stock, active and exited bar shared by detail summaries and batch cards. */
@Composable
fun StatusBar(stock: Int, active: Int, out: Int, modifier: Modifier = Modifier) {
    val total = stock + active + out
    if (total == 0) return
    val parts =
        listOf(Status.ACTIVE to active, Status.STOCK to stock, Status.OUT to out).filter {
            it.second > 0
        }
    Row(
        modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.forEach { (status, count) ->
            Box(
                Modifier.weight(count.toFloat())
                    .fillMaxHeight()
                    .background(
                        statusColor(status).copy(alpha = if (status == Status.OUT) .35f else 1f)
                    )
            )
        }
    }
}

@Composable
fun StatusLegend(status: Status, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(8.dp)
                .background(
                    statusColor(status).copy(alpha = if (status == Status.OUT) .5f else 1f),
                    CircleShape,
                )
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Bottom action area that stays above the keyboard on long forms. */
@Composable
fun BottomActionBar(content: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun ProductIcon(
    product: Product,
    photoDirectory: File,
    size: Int = 36,
    categoryColor: Color = Color.Unspecified,
) {
    val photo =
        product.displayedPhoto?.let { filename ->
            key(photoDirectory, filename) {
                produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
                        value =
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                BitmapFactory.decodeFile(File(photoDirectory, filename).path)
                                    ?.asImageBitmap()
                            }
                    }
                    .value
            }
        }
    Box(
        Modifier.size(size.dp)
            .clip(RoundedCornerShape((size * .28f).dp))
            .background(
                if (categoryColor == Color.Unspecified) MaterialTheme.colorScheme.surfaceContainer
                else
                    androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.surfaceContainer,
                        categoryColor,
                        0.16f,
                    )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null)
            Image(photo, product.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else ItemArtwork(product.icon, modifier = Modifier.size((size * .87f).dp))
    }
}

@Composable
fun PageTitle(title: String, subtitle: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    if (subtitle != null)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
}

/** Titled card group. Optional description sits under the title, outside the card. */
@Composable
fun Section(
    title: String,
    description: String? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (description != null) Hint(description)
        }
        ContentCard(padding = padding, content = content)
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = LocalHintColor.current ?: MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun EmptyState(
    text: String,
    action: String? = null,
    description: String? = null,
    icon: ImageVector = Icons.Outlined.Inventory2,
    prominent: Boolean = false,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(64.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (description != null)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            if (prominent)
                Button(
                    onClick = onAction,
                    Modifier.heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 28.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(action, style = MaterialTheme.typography.titleSmall)
                }
            else
                FilledTonalButton(onClick = onAction, shape = MaterialTheme.shapes.medium) {
                    Text(action)
                }
        }
    }
}

@Composable
internal fun fieldColors() =
    OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        unfocusedContainerColor =
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = .6f),
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = .6f),
    )

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    lines: Int = 1,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    OutlinedTextField(
        value,
        onChange,
        modifier.fillMaxWidth(),
        label = { Text(label) },
        trailingIcon = trailingIcon,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        isError = error != null,
        singleLine = lines == 1,
        minLines = lines,
        shape = MaterialTheme.shapes.small,
        colors = fieldColors(),
        keyboardOptions =
            androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
    )
}

@Composable
fun Suggestions(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(false) }
    val choices = options.filter { !typed || value.isBlank() || it.contains(value, true) }
    ExposedDropdownMenuBox(
        expanded,
        {
            expanded = it
            typed = false
        },
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onChange(it)
                typed = true
                expanded = true
            },
            modifier =
                Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            singleLine = true,
            label = { Text(label) },
            shape = MaterialTheme.shapes.small,
            colors = fieldColors(),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
        )
        if (choices.isNotEmpty())
            ExposedDropdownMenu(
                expanded,
                { expanded = false },
                Modifier.heightIn(max = 260.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                choices.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onChange(option)
                            expanded = false
                            typed = false
                        },
                    )
                }
            }
    }
}

@Composable
fun Choice(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = it }, modifier) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label =
                if (label.isBlank()) null
                else {
                    { Text(label) }
                },
            modifier =
                Modifier.fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = MaterialTheme.shapes.small,
            colors = fieldColors(),
        )
        ExposedDropdownMenu(
            expanded,
            { expanded = false },
            Modifier.heightIn(max = 350.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            option,
                            fontWeight =
                                if (option == selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    trailingIcon =
                        if (option == selected) {
                            {
                                Icon(
                                    Icons.Outlined.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                    onClick = {
                        onSelect(option)
                        expanded = false
                        focus.clearFocus()
                    },
                )
            }
        }
    }
}

@Composable
fun TagsEditor(
    selected: Set<String>,
    pool: Set<String>,
    allowCreate: Boolean = true,
    onChange: (Set<String>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown =
        (selected.toList() + pool.filter { it !in selected && it.contains(query, true) }.take(12))
            .distinct()
    val creatable =
        allowCreate &&
            query.trim().isNotEmpty() &&
            query.trim() !in pool &&
            query.trim() !in selected
    Field(
        if (allowCreate) "搜索或新增标签" else "搜索标签",
        query,
        { query = it },
        trailingIcon = {
            if (query.isNotEmpty())
                IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "清除标签搜索") }
        },
    )
    if (shown.isEmpty() && !creatable) Hint(if (pool.isEmpty()) "还没有标签。输入名称即可新增。" else "没有匹配的标签")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { tag ->
            val active = tag in selected
            FilterChip(
                selected = active,
                onClick = { onChange(if (active) selected - tag else selected + tag) },
                label = { Text(tag) },
                leadingIcon =
                    if (active) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(16.dp)) }
                    } else null,
                shape = CircleShape,
            )
        }
        if (creatable)
            AssistChip(
                onClick = {
                    onChange(selected + query.trim())
                    query = ""
                },
                label = { Text("新增“${query.trim()}”") },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)) },
                shape = CircleShape,
            )
    }
}

@Composable
fun IconPicker(
    selected: String?,
    trigger: @Composable (open: () -> Unit) -> Unit = { open ->
        OutlinedButton(
            onClick = open,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            ItemArtwork(selected ?: "inventory", Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text("选择图标")
        }
    },
    onSelect: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    trigger { open = true }
    if (open)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("日常物品图标") },
            text = {
                var query by rememberSaveable { mutableStateOf("") }
                var group by rememberSaveable { mutableStateOf("全部") }
                val matches =
                    goodsIcons.filter {
                        (group == "全部" || it.group == group) && it.label.contains(query, true)
                    }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(
                        "搜索图标",
                        query,
                        { query = it },
                        trailingIcon = {
                            if (query.isNotEmpty())
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Outlined.Close, "清除图标搜索")
                                }
                        },
                    )
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (listOf("全部") + goodsIcons.map { it.group }.distinct()).forEach { name ->
                            FilterChip(
                                group == name,
                                { group = name },
                                label = { Text(name) },
                                shape = CircleShape,
                            )
                        }
                    }
                    if (matches.isEmpty()) Hint("没有匹配的图标，换个关键词试试。")
                    FlowRow(
                        Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        maxItemsInEachRow = 4,
                    ) {
                        matches.forEach { icon ->
                            val active = icon.key == selected
                            Column(
                                Modifier.width(64.dp)
                                    .padding(2.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .border(
                                        if (active) 1.5.dp else 0.dp,
                                        if (active) MaterialTheme.colorScheme.primary
                                        else Color.Transparent,
                                        MaterialTheme.shapes.small,
                                    )
                                    .selectable(selected = active, role = Role.RadioButton) {
                                        onSelect(icon.key)
                                        open = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ItemArtwork(icon.key, Modifier.size(32.dp), icon.label)
                                Text(
                                    icon.label.substringBefore(' '),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("完成") } },
        )
}

@Composable
fun Confirm(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon =
            if (destructive) {
                { Icon(Icons.Outlined.WarningAmber, null) }
            } else null,
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors =
                    if (destructive)
                        ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    else ButtonDefaults.textButtonColors(),
            ) {
                Text("确认", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        shape = MaterialTheme.shapes.extraLarge,
    )
}

fun decimal(value: Double?, digits: Int = 1): String =
    value?.let { String.format(Locale.CHINA, "% .${digits}f", it).trim() } ?: "—"

internal fun Totals.recordedCost(): String =
    money(if (count > 0 && knownCount == 0) null else cents)

fun Totals.unitText(): String =
    units.entries.joinToString(" · ") { "${it.value} ${it.key}" }.ifEmpty { "0 件" }

@Composable
fun MainTitle(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(title, style = MaterialTheme.typography.headlineMedium)
        }
        action?.invoke()
    }
}
