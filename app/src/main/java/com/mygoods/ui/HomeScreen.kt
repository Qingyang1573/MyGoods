@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.mygoods.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import java.io.File

@Composable
fun HomeScreen(
    data: Inventory,
    photos: File,
    detail: (String) -> Unit,
    filters: () -> Unit,
    model: GoodsViewModel,
    add: () -> Unit,
) {
    val filter = data.preferences.filter
    val view = data.preferences.view
    var reason by rememberSaveable { mutableStateOf("全部原因") }
    val focus = LocalFocusManager.current
    fun clearFilters() {
        reason = "全部原因"
        model.filter(Filter())
        focus.clearFocus()
    }
    val matching = remember(data, filter) { data.matching(filter) }
    val selected =
        matching.filter {
            when (view) {
                "库存" -> it.status == Status.STOCK
                "在用" -> it.status == Status.ACTIVE
                "已退出" -> it.status == Status.OUT && (reason == "全部原因" || it.reason?.label == reason)
                else -> it.status != Status.OUT
            }
        }
    val groups =
        selected
            .groupBy { data.productOf(it).id }
            .entries
            .sortedWith(
                if (data.preferences.sortProduction)
                    compareBy { entry ->
                        entry.value.minOfOrNull { productionKey(data.batch(it.batchId).produced) }
                    }
                else compareBy { data.product(it.key).name }
            )
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
    ) {
        item {
            MainTitle("我的物品", "MYGOODS · 好好拥有") {
                if (data.pieces.isNotEmpty())
                    Button(
                        onClick = add,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
                    ) {
                        Icon(Icons.Outlined.Add, "添加物品", Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("入库", style = MaterialTheme.typography.titleSmall)
                    }
            }
        }
        if (data.pieces.isEmpty()) {
            item {
                EmptyState(
                    "从第一件物品开始记录",
                    "添加第一件物品",
                    "记下名称和数量，以后就能查看库存、启用时间和使用记录。",
                    prominent = true,
                    onAction = add,
                )
                ContentCard(Modifier.padding(top = 8.dp), spacing = 14.dp) {
                    listOf(
                            Triple(Icons.Outlined.Inventory2, "按批次入库", "同款再次购买时复用资料，成本按件分摊"),
                            Triple(Icons.Outlined.PlayCircleOutline, "跟踪每一件", "启用、用完或送出，状态和日期逐件保留"),
                            Triple(Icons.Outlined.Insights, "看清消耗", "统计持有成本、日均花费和补货参考"),
                            Triple(Icons.Outlined.Lock, "只存在本机", "无需账号，不联网，可随时导出完整备份"),
                        )
                        .forEach { (icon, title, text) ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconBadge(icon)
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleSmall)
                                    Hint(text)
                                }
                            }
                        }
                }
            }
            return@LazyColumn
        }
        item {
            val held = remember(data, matching) { matching.filter { it.status != Status.OUT } }
            HoldingsStrip(
                remember(data, held) { data.totals(held) },
                held.count { it.status == Status.STOCK },
                held.count { it.status == Status.ACTIVE },
            )
            Spacer(Modifier.height(12.dp))
        }
        item {
            TextField(
                filter.query,
                { model.search(filter, it) },
                Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                singleLine = true,
                shape = CircleShape,
                colors =
                    TextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                    ),
                placeholder = {
                    Text("搜索名称、品牌、标签…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(22.dp)) },
                trailingIcon = {
                    if (filter.query.isNotEmpty())
                        IconButton(onClick = { model.search(filter, "") }) {
                            Icon(Icons.Outlined.Close, "清除搜索")
                        }
                },
            )
            Spacer(Modifier.height(12.dp))
        }
        item {
            val views = listOf("持有", "库存", "在用", "已退出")
            val counts =
                remember(matching) {
                    listOf(
                        matching.count { it.status != Status.OUT },
                        matching.count { it.status == Status.STOCK },
                        matching.count { it.status == Status.ACTIVE },
                        matching.count { it.status == Status.OUT },
                    )
                }
            SegmentedTabs(
                views,
                view,
                { name -> model.preferences { it.copy(view = name) } },
                counts = counts,
            )
            Spacer(Modifier.height(12.dp))
        }

        item {
            ScopeFilters(data, model, filters)
            AppliedFilters(filter, model::filter, includeQuery = false, onClear = ::clearFilters)
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${groups.size} 款 · ${selected.size} 件",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (view == "已退出")
                    PillDropdown(
                        reason,
                        listOf("全部原因") + ExitReason.entries.map { it.label },
                        { reason = it },
                        Modifier.widthIn(max = 140.dp),
                        highlighted = reason != "全部原因",
                    )
                TextButton(
                    onClick = { model.preferences { it.copy(sortProduction = !it.sortProduction) } }
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (data.preferences.sortProduction) "生产日期 ↑" else "名称排序")
                }
            }
        }
        if (groups.isEmpty())
            item {
                val reasonFiltered = view == "已退出" && reason != "全部原因"
                when {
                    filter.hasConditions || reasonFiltered ->
                        EmptyState(
                            "没有符合条件的物品",
                            "清除筛选",
                            "可以放宽条件，查看「${view}」中的其他物品。",
                            Icons.Outlined.SearchOff,
                        ) {
                            clearFilters()
                        }
                    view == "在用" && data.pieces.any { it.status == Status.STOCK } ->
                        EmptyState("还没有在用物品", "查看库存", "打开库存中的物品，即可选择要启用的单件。") {
                            model.preferences { it.copy(view = "库存") }
                        }
                    view == "已退出" ->
                        EmptyState(
                            "还没有退出记录",
                            "查看持有物品",
                            "物品用完、赠出或退役后，会显示在这里。",
                            Icons.Outlined.History,
                        ) {
                            model.preferences { it.copy(view = "持有") }
                        }
                    else -> EmptyState("当前没有${view}物品", "添加物品", "入库后可以跟踪每件物品的状态。", onAction = add)
                }
            }
        itemsIndexed(groups, key = { _, group -> group.key }) { index, group ->
            val p = data.product(group.key)
            val units = group.value
            val production =
                if (data.preferences.sortProduction)
                    units
                        .mapNotNull { data.batch(it.batchId).produced }
                        .minByOrNull(::productionKey) ?: "未知"
                else null
            InventoryProductRow(
                p,
                units,
                photos,
                Color(data.categories.first { it.name == p.category }.color),
                production,
            ) {
                detail(p.id)
            }
            if (index < groups.lastIndex)
                HorizontalDivider(
                    Modifier.padding(start = 52.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
        }
    }
}

@Composable
private fun InventoryProductRow(
    product: Product,
    pieces: List<Piece>,
    photos: File,
    categoryColor: Color,
    production: String?,
    open: () -> Unit,
) {
    val stock = pieces.count { it.status == Status.STOCK }
    val active = pieces.count { it.status == Status.ACTIVE }
    val (status, statusTone) =
        when {
            stock > 0 && active > 0 -> "库存 $stock · 在用 $active" to Status.ACTIVE
            stock > 0 -> "库存中" to Status.STOCK
            active > 0 -> "在用" to Status.ACTIVE
            else -> "已退出" to Status.OUT
        }
    val tags = pieces.flatMap { it.tags }.distinct()
    val metadata = buildAnnotatedString {
        product.measurement?.let {
            withStyle(
                SpanStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
            ) {
                append(it.display)
            }
            append("  ·  ")
        }
        append(
            listOf(product.brand, product.category).filter(String::isNotBlank).joinToString(" / ")
        )
        if (tags.isNotEmpty()) {
            if (length > 0) append("  ·  ")
            append(tags.take(2).joinToString(" ") { "#$it" })
            if (tags.size > 2) append(" +${tags.size - 2}")
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "查看物品详情", onClick = open)
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProductIcon(product, photos, size = 40, categoryColor = categoryColor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    product.name,
                    Modifier.weight(1f).alignByBaseline(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${pieces.size} ${product.unit}",
                    Modifier.widthIn(max = 104.dp).alignByBaseline(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    metadata,
                    Modifier.weight(1f).alignByBaseline(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    status,
                    Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color =
                        if (statusTone == Status.STOCK) MaterialTheme.colorScheme.onSurfaceVariant
                        else statusColor(statusTone),
                )
            }
            if (production != null) Hint("生产 $production")
        }
    }
}

@Composable
private fun HoldingsStrip(held: Totals, stock: Int, active: Int) {
    SummaryCard(padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(0.9f)) {
                Hint("当前持有")
                Figure("${held.count} 件", style = MaterialTheme.typography.titleLarge)
                Hint("库存 $stock · 在用 $active")
            }
            Column(Modifier.weight(1.1f)) {
                Hint("已记成本")
                Figure(held.recordedCost(), style = MaterialTheme.typography.titleLarge)
                Hint(if (held.unknownCount > 0) "${held.unknownCount} 件未记价" else "均已记价")
            }
        }
    }
}
