package com.mygoods.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.mygoods.core.*
import java.time.LocalDate
import java.util.Locale

/**
 * Usage plans live in their own preferences file, one per category scope, so the inventory file and
 * backup format stay exactly as before.
 */
private class UsagePlanStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(scope: String) = UsagePlan.decode(prefs.getString(scope, null))

    fun save(scope: String, plan: UsagePlan) =
        prefs.edit { putString(scope, UsagePlan.encode(plan)) }

    companion object {
        const val FILE = "usage_forecast"
    }
}

internal fun forecastDate(date: LocalDate) =
    "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日"

private fun spanText(today: LocalDate, date: LocalDate): String {
    val span = java.time.Period.between(today, date)
    return listOfNotNull(
            span.years.takeIf { it > 0 }?.let { "$it 年" },
            span.months.takeIf { it > 0 }?.let { "$it 个月" },
            span.days.takeIf { it > 0 }?.let { "$it 天" },
        )
        .joinToString(" ")
        .ifEmpty { "今天" }
}

/** Grams or millilitres: whole numbers from 100 up, otherwise up to two trimmed decimals. */
private fun amountText(value: Double, symbol: String): String {
    val text =
        if (value >= 100) String.format(Locale.CHINA, "%,.0f", value)
        else
            java.math
                .BigDecimal(value)
                .setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
    return "$text $symbol"
}

private fun UsageItem.frequency() = if (everyDays == 1) "每天 $times 次" else "每 $everyDays 天 $times 次"

@Composable
internal fun UsageForecastPanel(data: Inventory, today: LocalDate) {
    val context = LocalContext.current
    val store = remember(context) { UsagePlanStore(context.applicationContext) }
    val filter = data.preferences.filter
    val scope = filter.category
    var plan by remember(scope) { mutableStateOf(store.load(scope)) }
    fun update(next: UsagePlan) {
        plan = next
        store.save(scope, next)
    }
    val forecast = remember(data, filter, plan, today) { data.usageForecast(filter, plan, today) }
    val symbol = forecast.dimension.symbol
    // Index of the entry being edited; the list size means a new entry.
    var editing by rememberSaveable(scope) { mutableStateOf<Int?>(null) }
    StatsPanel("用完预测") {
        Hint("按当前持有与日常用量估算全部用完的日期，与下方统计期间无关。")
        ForecastResult(forecast, today)
        if (forecast.counted > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ForecastFact("现有", amountText(forecast.remaining, symbol), Modifier.weight(1f))
                ForecastFact(
                    "每天约用",
                    if (forecast.daily > 0) amountText(forecast.daily, symbol) else "—",
                    Modifier.weight(1f),
                )
                ForecastFact(
                    "每件约用",
                    forecast.averagePiece
                        ?.takeIf { forecast.daily > 0 }
                        ?.let { "${decimal(it / forecast.daily, 0)} 天" } ?: "—",
                    Modifier.weight(1f),
                )
            }
            Hint(
                listOfNotNull(
                        "计入库存 ${forecast.stockCount} 件 · 在用 ${forecast.activeCount} 件",
                        forecast.missingSize.takeIf { it > 0 }?.let { "$it 件未填写重量或体积" },
                        forecast.otherDimension
                            .takeIf { it > 0 }
                            ?.let {
                                "$it 件按${if (forecast.dimension == Dimension.WEIGHT) "体积" else "重量"}计量"
                            },
                        forecast.unknownActivation.takeIf { it > 0 }?.let { "$it 件在用但启用日未知，按整件计入" },
                    )
                    .joinToString("；")
            )
        }
        if (forecast.otherDimension > 0 || plan.dimension != null) {
            val options = Dimension.entries.map { "按${it.label} ${it.symbol}" }
            SegmentedTabs(
                options,
                options[forecast.dimension.ordinal],
                { picked ->
                    update(plan.copy(dimension = Dimension.entries[options.indexOf(picked)]))
                },
            )
        }
        if (forecast.activeCount > 0) {
            Text("在用物品", style = MaterialTheme.typography.labelLarge)
            SegmentedTabs(
                ActiveEstimate.entries.map { it.label },
                plan.active.label,
                { label ->
                    update(plan.copy(active = ActiveEstimate.entries.first { it.label == label }))
                },
            )
            Hint(
                if (plan.active == ActiveEstimate.DEDUCT) "从启用日起按日均用量扣除已用部分；多件同时在用时平均分摊。"
                else "在用物品按整件计入，适合刚开始使用的情况。"
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SectionTitle("日常用量") {
            TextButton(onClick = { editing = plan.items.size }) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("添加用途")
            }
        }
        if (plan.items.isEmpty()) Hint("例如洗澡、洗脸、洗手，分别填写每次用量和频次。")
        plan.items.forEachIndexed { index, item -> UsageRow(item, symbol) { editing = index } }
    }
    editing?.let { index ->
        key(index) {
            UsageItemDialog(
                plan.items.getOrNull(index),
                symbol,
                onDismiss = { editing = null },
                onDelete =
                    if (index < plan.items.size) {
                        {
                            update(
                                plan.copy(items = plan.items.filterIndexed { i, _ -> i != index })
                            )
                            editing = null
                        }
                    } else null,
            ) { item ->
                update(
                    plan.copy(
                        items =
                            if (index < plan.items.size)
                                plan.items.mapIndexed { i, old -> if (i == index) item else old }
                            else plan.items + item
                    )
                )
                editing = null
            }
        }
    }
}

@Composable
private fun ForecastResult(forecast: UsageForecast, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val date = forecast.date
        @Composable
        fun Note(text: String) =
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimaryContainer,
            )
        when {
            forecast.counted == 0 ->
                Note(
                    if (forecast.missingSize > 0)
                        "当前范围有 ${forecast.missingSize} 件未填写重量或体积。在商品资料中填写单件规格后即可预测。"
                    else "当前范围内没有持有物品。"
                )
            forecast.daily <= 0 -> Note("添加用途并填写每次用量后即可预测。")
            forecast.tooFar -> Note("按当前用量，需要 1000 年以上才能用完。")
            date != null -> {
                Text(
                    "预计用完日期",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onPrimaryContainer.copy(alpha = .72f),
                )
                Figure(forecastDate(date), color = colors.onPrimaryContainer)
                Text(
                    if (forecast.remaining <= 0) "在用物品按估算已接近用完，可切换为「按整件」"
                    else "约 ${spanText(today, date)} · 还可用 ${forecast.days} 天",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onPrimaryContainer.copy(alpha = .72f),
                )
            }
        }
    }
}

@Composable
private fun ForecastFact(label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Hint(label)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UsageRow(item: UsageItem, symbol: String, edit: () -> Unit) {
    val daily = item.daily
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "编辑用途", onClick = edit)
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Hint("每次 ${item.amount.ifBlank { "?" }} $symbol · ${item.frequency()}")
        }
        Text(
            daily?.let { "≈ ${amountText(it, symbol)}/天" } ?: "未填写用量",
            style = MaterialTheme.typography.labelLarge,
            color =
                if (daily == null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            Icons.Outlined.Edit,
            null,
            Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun UsageItemDialog(
    initial: UsageItem?,
    symbol: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (UsageItem) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(initial?.amount.orEmpty()) }
    var every by rememberSaveable { mutableStateOf((initial?.everyDays ?: 1).toString()) }
    var times by rememberSaveable { mutableStateOf((initial?.times ?: 1).toString()) }
    val everyValue = every.toIntOrNull()?.takeIf { it in 1..365 }
    val timesValue = times.toIntOrNull()?.takeIf { it in 1..50 }
    val draft = UsageItem(name.trim(), amount.trim(), everyValue ?: 0, timesValue ?: 0)
    val valid = name.isNotBlank() && draft.daily != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加用途" else "编辑用途") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Field("用途", name, { name = it }, hint = "如洗澡、洗脸、洗手")
                Field(
                    "每次用量",
                    amount,
                    { amount = it },
                    keyboardType = KeyboardType.Decimal,
                    error =
                        if (amount.isNotBlank() && UsageItem("", amount).daily == null)
                            "请输入大于 0 的数值"
                        else null,
                    trailingIcon = { Text(symbol, Modifier.padding(end = 12.dp)) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(
                        "间隔天数",
                        every,
                        { every = it },
                        Modifier.weight(1f),
                        keyboardType = KeyboardType.Number,
                        error = if (everyValue == null) "1–365" else null,
                    )
                    Field(
                        "次数",
                        times,
                        { times = it },
                        Modifier.weight(1f),
                        keyboardType = KeyboardType.Number,
                        error = if (timesValue == null) "1–50" else null,
                    )
                }
                Hint("每天洗脸 2 次：间隔 1 天、次数 2；两天洗一次澡：间隔 2 天、次数 1。")
                draft.daily?.let {
                    Text(
                        "${draft.frequency()}，平均每天 ${amountText(it, symbol)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }, enabled = valid) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null)
                    TextButton(
                        onClick = onDelete,
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                    ) {
                        Text("删除")
                    }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
    )
}
