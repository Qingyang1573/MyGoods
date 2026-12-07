package com.mygoods.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import java.time.LocalDate

@Composable
internal fun FlowSection(data: Inventory, period: Period, today: LocalDate) {
    val filter = data.preferences.filter
    val flow = remember(data, filter, period) { data.flow(filter, period) }
    val trend = remember(data, filter, period) { data.trend(filter, period) }
    val palette = statsChartPalette()
    StatsOverview {
        Hint("${period.start} — ${period.end}")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatsMetric(
                "期间入库",
                "${flow.incoming.count} 件",
                Modifier.weight(1f),
                "${flow.incomingProducts} 款 · ${flow.incoming.recordedCost()}",
            )
            StatsMetric(
                "实际用完",
                "${flow.consumed.count} 件",
                Modifier.weight(1f),
                flow.consumed.recordedCost(),
            )
        }
        if (flow.incoming.unknownCount + flow.consumed.unknownCount > 0)
            Hint("未记价：入库 ${flow.incoming.unknownCount} 件 · 用完 ${flow.consumed.unknownCount} 件")
        if (flow.unknownAcquired + flow.unknownConsumed > 0)
            Hint("未计入本期：持有日未知 ${flow.unknownAcquired} 件 · 用完日未知 ${flow.unknownConsumed} 件")
        SummaryDivider()
        val exited =
            remember(data, filter, period, today) {
                dailyHoldingCost(
                    data.matching(filter).filter {
                        it.status == Status.OUT && period.contains(it.exited)
                    },
                    today,
                )
            }
        DailyCostSummary(exited, "本期退出物品 · 按各件退出日结算，与本期每日支出分开", "退出时日均持有成本")
    }
    TrendPanel(trend, period, palette)
    StatsPanel("类别分布") {
        val names = (flow.incomingCategories.keys + flow.consumedCategories.keys).distinct()
        if (names.isEmpty()) Hint("暂无期间记录")
        names.forEachIndexed { i, name ->
            if (i > 0) HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                val incoming = flow.incomingCategories[name]
                val consumed = flow.consumedCategories[name]
                Hint(
                    "入库　${incoming?.unitText() ?: "0 件"} · ${incoming?.recordedCost() ?: money(0)}"
                )
                Hint(
                    "用完　${consumed?.unitText() ?: "0 件"} · ${consumed?.recordedCost() ?: money(0)}"
                )
            }
        }
        if (names.isNotEmpty()) {
            HorizontalDivider()
            Hint("合计入库 ${flow.incoming.unitText()} · 用完 ${flow.consumed.unitText()}。金额按物品原始购入成本统计。")
        }
    }
    StatsPanel("入库单价分布") {
        val maximum = flow.priceBands.values.maxOrNull()?.toDouble() ?: 0.0
        if (maximum == 0.0) Hint("期间没有入库记录")
        else
            flow.priceBands.forEach { (name, count) ->
                ComparisonBar(name, count.toDouble(), maximum, "$count 件", palette.incoming)
            }
        Hint("按分摊到单件的成本统计。免费单列，20、50、100 元分别计入以该金额起始的区间。")
    }
    StatsPanel("使用周期与其他退出") {
        Text(
            "平均使用 ${decimal(flow.averageDays)} 天 · ${flow.durationSamples} 个完整样本",
            style = MaterialTheme.typography.bodyMedium,
        )
        Hint("仅统计期间用完且启用日已知的物品，当天用完记 0 天。")
        HorizontalDivider()
        if (flow.otherExits.isEmpty()) Hint("期间没有其他退出")
        flow.otherExits.forEach { (reason, total) ->
            Text(
                "${reason.label} · ${total.unitText()} · ${total.recordedCost()}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    val categories =
        if (filter.category != "全部类别") listOf(filter.category)
        else data.products.filter { it.kind == Kind.CONSUMABLE }.map { it.category }.distinct()
    categories.forEach { category ->
        val restock =
            remember(data, filter, category, today) { data.restock(category, filter, today) }
        StatsPanel("补货参考 / $category") {
            Hint("${restock.period.start} — ${restock.period.end} · 3 个完整自然月")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatsMetric("库存", restock.stock.unitText(), Modifier.weight(1f))
                StatsMetric("在用", restock.active.unitText(), Modifier.weight(1f))
            }
            HorizontalDivider()
            Text(
                "入库 ${restock.incoming.unitText()} · 用完 ${restock.consumed.unitText()}",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (restock.unavailable != null) Hint(restock.unavailable.orEmpty())
            else {
                Text(
                    "月均用完 ${decimal(restock.monthly)} ${restock.consumed.units.keys.firstOrNull().orEmpty()}，库存约 ${decimal(restock.months)} 个月",
                    style = MaterialTheme.typography.titleSmall,
                )
                Hint("月均按 3 个完整月计算，包含零消耗月。库存月数按未启用数量估算，不同规格会影响结果。")
            }
        }
    }
    Hint("标签按当前标签筛选，历史标签修改可能改变筛选结果；一件物品命中多个标签仍只计算一次。", Modifier.padding(horizontal = 4.dp))
}

private const val MonthsPerPage = 3

@Composable
private fun TrendPanel(trend: List<Trend>, period: Period, palette: StatsChartPalette) {
    val units = remember(trend) { trend.flatMap { it.incoming.keys + it.consumed.keys }.distinct() }
    StatsPanel("入库与用完趋势") {
        if (units.isEmpty()) {
            Hint("期间没有已知日期的入库或用完记录")
            return@StatsPanel
        }
        var selectedUnit by rememberSaveable { mutableStateOf(units.first()) }
        val unit = selectedUnit.takeIf { it in units } ?: units.first()
        if (units.size > 1) Choice("计量单位", unit, units, { selectedUnit = it })
        else Hint("计量单位 · $unit")
        val lastPage = trend.lastIndex / MonthsPerPage
        var page by
            rememberSaveable(period.start.toString(), period.end.toString()) {
                mutableIntStateOf(lastPage)
            }
        val maximum =
            remember(trend, unit) {
                trend.maxOf { maxOf(it.incoming[unit] ?: 0, it.consumed[unit] ?: 0) }.toDouble()
            }
        val end = trend.size - (lastPage - page.coerceIn(0, lastPage)) * MonthsPerPage
        val months = trend.subList((end - MonthsPerPage).coerceAtLeast(0), end)
        months.forEachIndexed { index, month ->
            if (index > 0) HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${month.month.year} 年 ${month.month.monthValue} 月",
                    style = MaterialTheme.typography.titleSmall,
                )
                TrendRow("入库", month.incoming[unit] ?: 0, maximum, palette.incoming)
                TrendRow("用完", month.consumed[unit] ?: 0, maximum, palette.consumed)
            }
        }
        if (lastPage > 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "第 ${page + 1} / ${lastPage + 1} 页",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                IconButton(onClick = { page-- }, enabled = page > 0) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "上一组月份")
                }
                IconButton(onClick = { page++ }, enabled = page < lastPage) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "下一组月份")
                }
            }
        }
    }
}

@Composable
private fun TrendRow(label: String, count: Int, maximum: Double, color: Color) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        ChartTrack(count.toDouble(), maximum, color, Modifier.weight(1f))
        Box(Modifier.widthIn(min = 28.dp), contentAlignment = Alignment.CenterEnd) {
            Text("$count", style = MaterialTheme.typography.labelLarge)
        }
    }
}
