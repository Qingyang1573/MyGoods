package com.mygoods.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mygoods.core.*
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Refresh both at local midnight and when returning to the foreground. */
@Composable
fun rememberToday(): LocalDate {
    val owner = LocalLifecycleOwner.current
    val today by
        produceState(LocalDate.now(), owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val now = ZonedDateTime.now()
                    value = now.toLocalDate()
                    val midnight = value.plusDays(1).atStartOfDay(now.zone)
                    delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1000))
                }
            }
        }
    return today
}

fun dailyCostText(cents: Double?): String =
    when {
        cents == null -> "—"
        cents > 0 && cents < 1 -> "<¥0.01 / 天"
        else -> "¥${decimal(cents / 100, 2)} / 天"
    }

@Composable
fun DailyCostSummary(summary: DailyHoldingCost, scope: String, title: String = "日均持有成本") {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "收起成本说明" else "查看成本说明",
            ) {
                expanded = !expanded
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(dailyCostText(summary.centsPerDay), style = MaterialTheme.typography.titleSmall)
            ExpandIcon(expanded)
        }
        if (expanded) DailyCostNotes(summary, scope)
    }
}

@Composable
internal fun DailyCostNotes(summary: DailyHoldingCost, scope: String) {
    Hint(scope)
    Hint(
        "${summary.sampleCount} 件可计算 · ${summary.notStartedCount} 件未启用 · ${summary.excludedCount} 件资料不全"
    )
    if (summary.exclusions.isNotEmpty())
        Hint(summary.exclusions.entries.joinToString(" · ") { "${it.key.label} ${it.value} 件" })
    Hint("逐件购入成本 ÷ 启用天数后合计；首尾自然日均计入，当天启用算 1 天。")
}
