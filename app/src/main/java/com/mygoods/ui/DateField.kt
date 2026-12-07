package com.mygoods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.YearMonth

/** Shared responsive calendar. Unknown and month precision remain explicit at the data boundary. */
@Composable
fun DateField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String? = null,
    allowMonth: Boolean = false,
    optional: Boolean = true,
    allowFuture: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Box {
            OutlinedTextField(
                value = value.ifBlank { if (optional) "未知 / 未填写" else "请选择" },
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(label) },
                singleLine = true,
                trailingIcon = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(22.dp)) },
                textStyle =
                    LocalTextStyle.current.copy(
                        color =
                            if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                    ),
                shape = MaterialTheme.shapes.small,
                colors = fieldColors(),
            )
            Box(
                Modifier.matchParentSize()
                    .padding(top = 8.dp)
                    .clip(MaterialTheme.shapes.small)
                    .semantics { contentDescription = "选择$label" }
                    .clickable { open = true }
            )
        }
        if (hint != null)
            Text(
                hint,
                Modifier.padding(start = 12.dp, top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
    if (!open) return
    val today = LocalDate.now()
    val initial =
        runCatching {
                if (value.length == 7) YearMonth.parse(value).atDay(1) else LocalDate.parse(value)
            }
            .getOrDefault(today)
    var monthOnly by rememberSaveable { mutableStateOf(allowMonth && value.length == 7) }
    var year by rememberSaveable { mutableIntStateOf(initial.year) }
    var month by rememberSaveable { mutableIntStateOf(initial.monthValue) }
    var day by rememberSaveable { mutableIntStateOf(initial.dayOfMonth) }
    val selectedMonth = YearMonth.of(year, month)
    val chosenDay = selectedMonth.atDay(day.coerceAtMost(selectedMonth.lengthOfMonth()))
    val valid =
        allowFuture || if (monthOnly) selectedMonth <= YearMonth.from(today) else chosenDay <= today
    val windowHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxHeight = (windowHeight - 64.dp).coerceAtLeast(240.dp)
    Dialog(
        onDismissRequest = { open = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier.padding(horizontal = 16.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (allowMonth)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!monthOnly, { monthOnly = false }, label = { Text("具体日期") })
                        FilterChip(monthOnly, { monthOnly = true }, label = { Text("仅年月") })
                    }
                Text(
                    if (monthOnly) "选择生产年月" else "选择$label",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(
                        "年份",
                        year.toString(),
                        (minOf(1900, initial.year)..maxOf(
                                    initial.year,
                                    today.year + if (allowFuture) 20 else 0,
                                ))
                            .reversed()
                            .map(Int::toString),
                        { year = it.toInt() },
                        Modifier.weight(1f),
                    )
                    if (!monthOnly)
                        Choice(
                            "月份",
                            "${month}月",
                            (1..12).map { "${it}月" },
                            { month = it.removeSuffix("月").toInt() },
                            Modifier.weight(1f),
                        )
                }
                if (monthOnly) {
                    for (row in 0..3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (column in 1..3) {
                            val m = row * 3 + column
                            FilterChip(
                                month == m,
                                { month = m },
                                label = { Text("${m}月") },
                                modifier = Modifier.weight(1f),
                                enabled =
                                    allowFuture || YearMonth.of(year, m) <= YearMonth.from(today),
                            )
                        }
                    }
                    Hint("仅保存年月，不补成当月 1 日。")
                } else {
                    fun shift(months: Long) {
                        val next = selectedMonth.plusMonths(months)
                        year = next.year
                        month = next.monthValue
                    }
                    val nextAllowed = allowFuture || selectedMonth < YearMonth.from(today)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { shift(-1) }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "上个月")
                        }
                        Text(
                            "${year} 年 ${month} 月",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { shift(1) }, enabled = nextAllowed) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "下个月")
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                            Box(
                                Modifier.weight(1f).height(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Hint(it)
                            }
                        }
                    }
                    val offset = selectedMonth.atDay(1).dayOfWeek.value - 1
                    val rows = (offset + selectedMonth.lengthOfMonth() + 6) / 7
                    Column {
                        for (row in 0 until rows) Row(Modifier.fillMaxWidth()) {
                            for (column in 0..6) {
                                val number = row * 7 + column - offset + 1
                                if (number !in 1..selectedMonth.lengthOfMonth())
                                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                                else {
                                    val date = selectedMonth.atDay(number)
                                    val enabled = allowFuture || date <= today
                                    val active = number == chosenDay.dayOfMonth
                                    Box(
                                        Modifier.weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .semantics {
                                                contentDescription = date.toString()
                                                selected = active
                                            }
                                            .clip(CircleShape)
                                            .background(
                                                if (active) MaterialTheme.colorScheme.primary
                                                else androidx.compose.ui.graphics.Color.Transparent
                                            )
                                            .border(
                                                1.dp,
                                                if (date == today && !active)
                                                    MaterialTheme.colorScheme.primary
                                                else androidx.compose.ui.graphics.Color.Transparent,
                                                CircleShape,
                                            )
                                            .clickable(enabled = enabled, role = Role.Button) {
                                                day = number
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            number.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color =
                                                when {
                                                    !enabled ->
                                                        MaterialTheme.colorScheme.onSurface.copy(
                                                            alpha = .3f
                                                        )
                                                    active -> MaterialTheme.colorScheme.onPrimary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Hint("已选 ${chosenDay}", Modifier.weight(1f))
                        if (chosenDay != today)
                            TextButton(
                                onClick = {
                                    year = today.year
                                    month = today.monthValue
                                    day = today.dayOfMonth
                                }
                            ) {
                                Text("回到今天")
                            }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (optional)
                        TextButton(
                            onClick = {
                                onChange("")
                                open = false
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("设为未知")
                        }
                    TextButton(
                        onClick = { open = false },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("取消")
                    }
                    TextButton(
                        enabled = valid,
                        onClick = {
                            onChange(
                                if (monthOnly) selectedMonth.toString() else chosenDay.toString()
                            )
                            open = false
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("确定日期", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
