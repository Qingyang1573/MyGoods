@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mygoods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import java.time.LocalDate

@Composable
fun DetailScreen(
    data: Inventory,
    product: Product,
    model: GoodsViewModel,
    navigate: (String) -> Unit,
    acquire: () -> Unit,
) {
    val today = rememberToday()
    var expandedBatches by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val batches =
        remember(data.batches, product.id) {
            data.batches.filter { it.productId == product.id }.sortedByDescending { it.acquired }
        }
    val pieces = remember(data, batches) { batches.flatMap { data.units(it.id) } }
    val targets = remember(data, batches) { data.noteTargets(batches) }
    // "pick:<id>" lets the user choose the piece; "fixed:<id>" edits that piece only.
    var noteDialog by rememberSaveable { mutableStateOf<String?>(null) }
    val hasNotes =
        targets.any { it.piece.note.isNotBlank() } || batches.any { it.note.isNotBlank() }
    val writeNote = { targets.preferred()?.let { noteDialog = "pick:${it.piece.id}" } ?: Unit }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "product") {
            Row(
                Modifier.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductIcon(
                    product,
                    model.repository.photoDirectory,
                    64,
                    data.categories.find { it.name == product.category }?.let { Color(it.color) }
                        ?: Color.Unspecified,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(product.name, style = MaterialTheme.typography.headlineSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOfNotNull(
                                product.measurement?.display,
                                product.brand,
                                product.category,
                                product.kind.label,
                            )
                            .filter(String::isNotBlank)
                            .forEach { MetaTag(it) }
                        // Without notes, the entry point stays in the header and adds no height.
                        if (!hasNotes) WriteNoteChip(write = writeNote)
                    }
                }
            }
        }
        item(key = "overview") { HoldingsOverview(data, pieces, product.unit, today) }
        if (hasNotes)
            item(key = "notes") {
                NotesSection(
                    targets,
                    batches,
                    write = writeNote,
                    edit = { noteDialog = "fixed:$it" },
                    editBatch = { navigate("editBatch:$it") },
                )
            }
        item(key = "batches") {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("入库批次", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Hint("${batches.size} 批")
                Spacer(Modifier.weight(1f))
                FilledTonalButton(
                    onClick = acquire,
                    shape = CircleShape,
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("再入库")
                }
            }
        }
        batches.forEach { batch ->
            val units = data.units(batch.id)
            val expanded = batch.id in expandedBatches
            item(key = "batch-${batch.id}") {
                BatchCard(batch, product, units, expanded, navigate) {
                    expandedBatches =
                        if (expanded) expandedBatches - batch.id else expandedBatches + batch.id
                }
            }
            if (expanded)
                itemsIndexed(units, key = { _, piece -> "piece-${piece.id}" }) { index, piece ->
                    PieceDetails(
                        index + 1,
                        piece,
                        today,
                        note = { noteDialog = "fixed:${piece.id}" },
                    ) {
                        navigate("editPiece:${piece.id}")
                    }
                }
        }
    }
    noteDialog?.let { request ->
        val busy by model.busy.collectAsState()
        key(request) {
            NoteDialog(
                request.substringAfter(":"),
                targets,
                pickable = request.startsWith("pick:"),
                busy = busy,
                onDismiss = { noteDialog = null },
            ) { id, text ->
                model.saveNote(id, text) { noteDialog = null }
            }
        }
    }
}

@Composable
private fun HoldingsOverview(data: Inventory, pieces: List<Piece>, unit: String, today: LocalDate) {
    val held = remember(pieces) { pieces.filter { it.status != Status.OUT } }
    val totals = remember(data, held) { data.totals(held) }
    val activeCount = remember(held) { held.count { it.status == Status.ACTIVE } }
    val currentCost = remember(held, today) { dailyHoldingCost(held, today) }
    var showCost by rememberSaveable { mutableStateOf(false) }
    SummaryCard(padding = PaddingValues(0.dp)) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                        "库存" to held.size - activeCount,
                        "在用" to activeCount,
                        "已退出" to pieces.size - held.size,
                    )
                    .forEach { (label, count) ->
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Hint(label)
                            Figure("$count $unit")
                        }
                    }
            }
            StatusBar(
                held.size - activeCount,
                activeCount,
                pieces.size - held.size,
                Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            )
            SummaryDivider()
            Row(
                Modifier.fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (showCost) "收起成本说明" else "查看成本说明",
                    ) {
                        showCost = !showCost
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Hint(if (totals.unknownCount > 0 && totals.knownCount > 0) "已记持有成本" else "持有成本")
                    Text(
                        money(
                            if (held.isNotEmpty() && totals.knownCount == 0) null else totals.cents
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Hint("日均持有成本")
                    Text(
                        dailyCostText(currentCost.centsPerDay),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                ExpandIcon(showCost)
            }
            if (showCost) {
                Column(
                    Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Hint("持有成本按库存和在用单件的原始购入成本合计，${totals.unknownCount} 件未记价。")
                    DailyCostNotes(currentCost, "当前在用物品 · 从启用日算到今天")
                    if (held.size < pieces.size) {
                        val exited =
                            remember(pieces, today) {
                                dailyHoldingCost(pieces.filter { it.status == Status.OUT }, today)
                            }
                        Text(
                            "已退出：${dailyCostText(exited.centsPerDay)}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Hint(
                            "按各件退出日计算 · ${exited.sampleCount} 件可计算 · ${exited.excludedCount} 件资料不全"
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProductDetailMenu(
    product: Product,
    inventory: Inventory,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirm by rememberSaveable(product.id) { mutableStateOf(false) }
    DetailMenu("商品操作") { close ->
        DropdownMenuItem(
            text = { Text("编辑商品资料") },
            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
            onClick = {
                close()
                onEdit()
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DropdownMenuItem(
            text = { Text("删除误录的商品", color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
            },
            onClick = {
                close()
                confirm = true
            },
        )
    }
    if (confirm) {
        val batches = inventory.batches.filter { it.productId == product.id }
        val count = batches.sumOf { inventory.units(it.id).size }
        Confirm(
            "删除误录商品",
            "将删除 ${product.name} 的 ${batches.size} 个批次、${count} 件物品和历史，删除后无法直接恢复。",
            { confirm = false },
            destructive = true,
        ) {
            confirm = false
            onDelete()
        }
    }
}

@Composable
internal fun DetailMenu(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = modifier) {
            Icon(Icons.Outlined.MoreHoriz, label)
        }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
            content { open = false }
        }
    }
}

@Composable
internal fun DetailDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun ExpandIcon(expanded: Boolean) {
    Icon(
        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
        null,
        Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun DetailField(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            Modifier.width(76.dp).alignByBaseline(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1f).alignByBaseline(),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun MetaTag(text: String) {
    Text(
        text,
        Modifier.background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PieceDetails(
    number: Int,
    piece: Piece,
    today: LocalDate,
    note: () -> Unit,
    edit: () -> Unit,
) {
    var history by rememberSaveable(piece.id) { mutableStateOf(false) }
    val daily = piece.dailyHoldingCost(today)
    Column(
        Modifier.fillMaxWidth()
            .padding(start = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("第 $number 件", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            StatusLegend(
                piece.status,
                listOfNotNull(piece.status.label, piece.reason?.label).joinToString(" · "),
            )
        }
        DetailField("购入成本", money(piece.costCents))
        if (piece.status != Status.STOCK) {
            DetailField("启用日", displayDate(piece.activated))
            if (piece.status == Status.OUT) DetailField("退出日", displayDate(piece.exited))
            DetailField("日均持有成本", daily.unavailable?.label ?: dailyCostText(daily.centsPerDay))
            daily.days?.let { days ->
                DetailField(
                    "使用天数",
                    "$days 天 · ${if (piece.status == Status.OUT) "截至退出日" else "截至今天"}",
                )
            }
        }
        if (piece.tags.isNotEmpty()) DetailField("标签", piece.tags.joinToString(" · "))
        PieceNote(piece.note, note)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = edit,
                modifier = Modifier.weight(1f).testTag("edit-piece-${piece.id}"),
                contentPadding = PaddingValues(4.dp),
            ) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("编辑这件物品")
            }
            TextButton(
                onClick = { history = !history },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp),
            ) {
                Icon(Icons.Outlined.History, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (history) "收起历史" else "历史 · ${piece.history.size}")
            }
        }
        if (history) {
            if (piece.history.isEmpty()) Hint("暂无历史记录")
            piece.history.asReversed().forEach { event ->
                val day =
                    java.time.Instant.parse(event.at)
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate()
                DetailField(day.toString(), event.description)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
