@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.mygoods.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun StatsScreen(data: Inventory, model: GoodsViewModel, filters: () -> Unit) {
    val today = rememberToday()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var period by rememberSaveable { mutableStateOf("本月") }
    var start by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var end by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val filter = data.preferences.filter
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MainTitle("持有与消耗", "MYGOODS · 统计")
        val tabs = listOf("当前持有", "流入与消耗")
        SegmentedTabs(tabs, tabs[tab], { tab = tabs.indexOf(it) })
        Column {
            ScopeFilters(data, model, filters)
            AppliedFilters(filter, model::filter)
        }
        if (tab == 0)
            HoldingsSection(
                remember(data, filter) { data.holdings(filter) },
                filter.category == "全部类别",
                remember(data, filter, today) {
                    dailyHoldingCost(
                        data.matching(filter).filter { it.status != Status.OUT },
                        today,
                    )
                },
            )
        else {
            UsageForecastPanel(data, today)
            SectionTitle("统计期间", Modifier.padding(top = 8.dp, start = 4.dp))
            SegmentedTabs(listOf("本月", "本季度", "本年", "自定义"), period, { period = it })
            if (period == "自定义") {
                DateField("开始日期", start, { start = it }, optional = false, allowFuture = true)
                DateField("结束日期", end, { end = it }, optional = false, allowFuture = true)
            }
            val range = runCatching {
                when (period) {
                    "本月" -> Period.month(today)
                    "本季度" -> Period.quarter(today)
                    "本年" -> Period.year(today)
                    else ->
                        Period(parseDate(start), parseDate(end)).also {
                            require(
                                java.time.temporal.ChronoUnit.MONTHS.between(
                                    YearMonth.from(it.start),
                                    YearMonth.from(it.end),
                                ) < 1200
                            ) {
                                "区间不能超过 100 年"
                            }
                        }
                }
            }
            range.fold(
                onSuccess = { FlowSection(data, it, today) },
                onFailure = { Text(it.message ?: "日期无效", color = MaterialTheme.colorScheme.error) },
            )
        }
    }
}

@Composable
internal fun StatsMetric(label: String, value: String, modifier: Modifier, note: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Hint(label)
        Figure(value)
        if (note != null) Hint(note)
    }
}

@Composable
private fun HoldingsSection(holdings: Holdings, categories: Boolean, daily: DailyHoldingCost) {
    var metric by rememberSaveable { mutableStateOf("成本占比") }
    val total = holdings.total
    val groupLabel = if (categories) "类别" else "品牌"
    StatsOverview {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatsMetric(
                "持有件数",
                "${total.count} 件",
                Modifier.weight(1f),
                "库存 ${holdings.stock.count} · 在用 ${holdings.active.count}",
            )
            StatsMetric(
                "已记持有成本",
                total.recordedCost(),
                Modifier.weight(1.15f),
                "均价 ${total.averagePrice()}",
            )
        }
        if (total.unknownCount > 0) Hint("${total.unknownCount} 件未记价")
        if (total.count > 0) {
            SummaryDivider()
            DailyCostSummary(daily, "当前在用物品 · 从启用日算到今天，未启用库存不计入")
        }
    }
    if (total.count == 0) {
        EmptyState("当前筛选下没有持有物品", description = "调整类别或筛选条件后再查看。", icon = Icons.Outlined.BarChart)
        return
    }
    val palette = statsChartPalette()
    StatsPanel("${groupLabel}构成") {
        ChartMetricPicker(metric) { metric = it }
        val groups = holdings.groups
        if (metric == "平均单价") {
            val maximum = groups.maxOf { it.totals.average ?: 0.0 }
            groups.forEachIndexed { index, group ->
                ComparisonBar(
                    group.name,
                    group.totals.average ?: 0.0,
                    maximum,
                    group.totals.averagePrice(),
                    palette.group(index),
                )
            }
            Hint("均价按已记价件数计算，包含免费物品。不同规格仅作购入结构参考。")
        } else {
            val values =
                groups.map {
                    if (metric == "成本占比") it.totals.cents.toDouble() else it.totals.count.toDouble()
                }
            if (metric == "成本占比" && total.knownCount == 0) Hint("当前物品均未记价，可切换件数查看构成。")
            else if (values.sum() == 0.0) Hint("当前已记成本为 0，暂无金额构成。可切换件数查看。")
            else CompositionChart(groups.map { it.name }, values, groupLabel, palette)
        }
    }
    StatsPanel("构成明细") {
        holdings.groups.forEachIndexed { index, group ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChartDot(palette.group(index))
                    Text(
                        group.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${group.totals.count} 件 · ${group.productCount} 款",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "成本 ${group.totals.recordedCost()}　均价 ${group.totals.averagePrice()}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val costShare =
                    if (total.cents == 0L) "—"
                    else "${decimal(group.totals.cents * 100.0 / total.cents)}%"
                Hint(
                    "成本占比 ${costShare} · 件数占比 ${decimal(group.totals.count * 100.0 / total.count)}%"
                )
                Hint("${group.totals.unitText()} · ${group.totals.unknownCount} 件未记价")
            }
        }
    }
    Hint(
        "持有量合计 ${total.unitText()}。件数按完整物品统计，跨类别不换算容量或重量。成本按原始购入价合计。",
        Modifier.padding(horizontal = 4.dp),
    )
}

private fun Totals.averagePrice(): String = average?.let { "¥${decimal(it / 100, 2)}" } ?: "未知"

@Composable
internal fun StatsOverview(content: @Composable ColumnScope.() -> Unit) {
    SummaryCard(content = content)
}

@Composable
internal fun StatsPanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    ContentCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}
