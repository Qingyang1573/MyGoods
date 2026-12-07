package com.mygoods.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal class StatsChartPalette(private val groups: List<Color>) {
    val incoming
        get() = groups[0]

    val consumed
        get() = groups[1]

    fun group(index: Int): Color = groups[index % groups.size]
}

// Adobe Spectrum 2 s2Categorical12, in the same series order for both themes.
// https://opensource.adobe.com/react-spectrum-charts/s2/docs/docs/guides/color-palettes/
private val lightChart =
    StatsChartPalette(
        listOf(
            Color(0xFF5424DB),
            Color(0xFFD92361),
            Color(0xFFE86A00),
            Color(0xFF5D89FF),
            Color(0xFF9A47E2),
            Color(0xFFF24CB8),
            Color(0xFF0BA286),
            Color(0xFF9C28AF),
            Color(0xFF036E45),
            Color(0xFF52A119),
            Color(0xFFFF513D),
            Color(0xFF046691),
        )
    )
private val darkChart =
    StatsChartPalette(
        listOf(
            Color(0xFF99A1FF),
            Color(0xFFFF3377),
            Color(0xFFB94900),
            Color(0xFF345BF8),
            Color(0xFFAD69E9),
            Color(0xFFC4278A),
            Color(0xFF067A67),
            Color(0xFFE85BFD),
            Color(0xFF0EAF62),
            Color(0xFF3C7A0F),
            Color(0xFFCD2E1D),
            Color(0xFF269FF4),
        )
    )

@Composable internal fun statsChartPalette() = if (isSystemInDarkTheme()) darkChart else lightChart

@Composable
internal fun ChartMetricPicker(selected: String, onSelect: (String) -> Unit) {
    val metrics = listOf("成本占比", "件数占比", "平均单价")
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 218.dp * fontScale) Choice("图表指标", selected, metrics, onSelect)
        else SegmentedTabs(metrics, selected, onSelect)
    }
}

@Composable
internal fun ChartDot(color: Color) {
    Spacer(Modifier.size(9.dp).background(color, CircleShape))
}

@Composable
internal fun CompositionChart(
    labels: List<String>,
    values: List<Double>,
    groupLabel: String,
    palette: StatsChartPalette,
) {
    val sum = values.sum()
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 234.dp * fontScale
        val diameter = if (maxWidth >= 300.dp || stack) 126.dp else 100.dp
        val ring: @Composable () -> Unit = {
            Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = size.minDimension * .13f
                    val inset = Offset(stroke / 2, stroke / 2)
                    val bounds = Size(size.width - stroke, size.height - stroke)
                    var angle = -90f
                    values.forEachIndexed { index, value ->
                        val sweep = (360 * value / sum).toFloat()
                        if (sweep > 0f) {
                            val gap = if (value == sum) 0f else minOf(2f, sweep / 5)
                            drawArc(
                                palette.group(index),
                                angle + gap / 2,
                                sweep - gap,
                                false,
                                inset,
                                bounds,
                                style = Stroke(stroke),
                            )
                        }
                        angle += sweep
                    }
                }
                // The total amount is already in the overview. A count fits even for large costs.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${labels.size}", style = MaterialTheme.typography.headlineSmall)
                    Hint("个$groupLabel")
                }
            }
        }
        val legend: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { i, label ->
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChartDot(palette.group(i))
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${decimal(values[i] / sum * 100)}%",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
        if (stack)
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ring()
                legend()
            }
        else
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ring()
                Column(Modifier.weight(1f)) { legend() }
            }
    }
}

@Composable
internal fun ComparisonBar(
    label: String,
    value: Double,
    maximum: Double,
    amount: String,
    color: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(amount, style = MaterialTheme.typography.labelLarge)
        }
        ChartTrack(value, maximum, color, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun ChartTrack(value: Double, maximum: Double, color: Color, modifier: Modifier) {
    val fraction = if (maximum > 0) (value / maximum).toFloat().coerceIn(0f, 1f) else 0f
    Box(
        modifier
            .height(7.dp)
            .clip(CircleShape)
            .background(lerp(MaterialTheme.colorScheme.surfaceContainer, color, 0.09f))
    ) {
        if (fraction > 0f)
            Spacer(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color, CircleShape))
    }
}
