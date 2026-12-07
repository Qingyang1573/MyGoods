package com.mygoods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import java.time.LocalDate

@Composable
fun ActionScreen(
    data: Inventory,
    batch: Batch,
    action: String,
    model: GoodsViewModel,
    done: () -> Unit,
) {
    val product = data.product(batch.productId)
    val units = data.units(batch.id)
    val activating = action == "activate"
    val eligible =
        remember(units, action) {
            units
                .withIndex()
                .filter {
                    if (activating) it.value.status == Status.STOCK
                    else it.value.status != Status.OUT
                }
                .sortedBy { if (action == "finish" && it.value.status == Status.ACTIVE) 0 else 1 }
        }
    var count by rememberSaveable { mutableStateOf("1") }
    // Batch positions give the same piece numbers as detail and fit in saved state for large
    // batches.
    var manualPositions by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selected =
        remember(count, manualPositions, eligible) {
            val manual = manualPositions?.toSet()
            if (manual != null) eligible.filter { it.index in manual }
            else
                count
                    .toIntOrNull()
                    ?.takeIf { it in 1..eligible.size }
                    ?.let(eligible::take)
                    .orEmpty()
        }
    val positions = remember(selected) { selected.map { it.index }.toSet() }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var activated by rememberSaveable { mutableStateOf("") }
    val reasons = ExitReason.forKind(product.kind)
    var reason by rememberSaveable {
        mutableStateOf(if (action == "finish") reasons.first().name else ExitReason.GIFTED.name)
    }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val label = if (activating) "启用" else ExitReason.valueOf(reason).label
    val busy by model.busy.collectAsState()

    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ContentCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProductIcon(product, model.repository.photoDirectory, 44)
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(product.name, style = MaterialTheme.typography.titleMedium)
                            Hint(
                                "持有日 ${displayDate(batch.acquired)} · 本批可操作 ${eligible.size} ${product.unit}"
                            )
                        }
                    }
                }
            }
            item {
                ContentCard {
                    Field(
                        "数量",
                        count,
                        {
                            count = it
                            manualPositions = null
                        },
                        keyboardType = KeyboardType.Number,
                        hint =
                            if (action == "finish") "优先选取在用物品，可在下方逐件调整。" else "按单件编号选取，可在下方逐件调整。",
                        error = if (selected.isEmpty()) "数量须为 1–${eligible.size} 的整数" else null,
                    )
                    if (!activating)
                        Choice(
                            "退出原因",
                            ExitReason.valueOf(reason).label,
                            reasons.map { it.label },
                            { name -> reason = reasons.first { it.label == name }.name },
                        )
                    DateField("${label}日期", date, { date = it }, hint = "未知日期可留空")
                    if (!activating && selected.any { it.value.activated == null })
                        DateField("补充启用日", activated, { activated = it }, hint = "未启用直接退出时可补充；未知留空")
                }
            }
            item {
                ContentCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    ExpanderRow(
                        if (expanded) "收起单件选择" else "逐件选择",
                        expanded,
                        { expanded = !expanded },
                        trailingText = "已选 ${selected.size} / ${eligible.size}",
                    )
                }
            }
            if (expanded)
                items(eligible, key = { it.value.id }) { (index, piece) ->
                    PieceSelectionRow(index + 1, piece, index in positions) { checked ->
                        val next = if (checked) positions + index else positions - index
                        manualPositions = next.toIntArray()
                        count = next.size.toString()
                    }
                }
        }
        BottomActionBar {
            PrimaryAction(
                "$label ${selected.size} ${product.unit}",
                { confirm = true },
                Modifier.weight(1f),
                enabled = selected.isNotEmpty() && !busy,
            )
        }
    }
    if (confirm)
        Confirm(
            "确认$label",
            "将「${product.name}」本批所选 ${selected.size} ${product.unit}标记为$label。\n${label}日期：${displayDate(date.blankToNull())}",
            { confirm = false },
        ) {
            confirm = false
            val ids = selected.map { it.value.id }.toSet()
            model.change("已$label ${ids.size} ${product.unit}", done) {
                Rules.transition(
                    it,
                    batch.id,
                    ids,
                    if (activating) Status.ACTIVE else Status.OUT,
                    date.blankToNull(),
                    if (activating) null else ExitReason.valueOf(reason),
                    activated.blankToNull(),
                )
            }
        }
}

@Composable
private fun PieceSelectionRow(
    number: Int,
    piece: Piece,
    selected: Boolean,
    toggle: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "选择第 $number 件" }
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = toggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(selected, onCheckedChange = null, Modifier.padding(horizontal = 4.dp))
        Column(Modifier.weight(1f)) {
            Text("第 $number 件", style = MaterialTheme.typography.titleSmall)
            if (piece.tags.isNotEmpty()) Hint(piece.tags.joinToString(" · "))
        }
        Column(horizontalAlignment = Alignment.End) {
            StatusLegend(piece.status, piece.status.label)
            Text(money(piece.costCents), style = MaterialTheme.typography.labelMedium)
        }
    }
}
