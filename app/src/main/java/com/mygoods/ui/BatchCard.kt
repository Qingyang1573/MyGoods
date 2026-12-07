@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mygoods.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mygoods.core.*

@Composable
internal fun BatchCard(
    batch: Batch,
    product: Product,
    units: List<Piece>,
    expanded: Boolean,
    navigate: (String) -> Unit,
    toggle: () -> Unit,
) {
    val stock = remember(units) { units.count { it.status == Status.STOCK } }
    val active = remember(units) { units.count { it.status == Status.ACTIVE } }
    val tags = remember(units) { units.flatMap { it.tags }.distinct().joinToString(" · ") }
    val held = stock + active
    ContentCard(padding = PaddingValues(0.dp), spacing = 0.dp) {
        Column {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            batch.acquired ?: "持有日未知",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Hint("入库 ${batch.quantity} ${product.unit} · 总价 ${money(batch.totalCents)}")
                    }
                    DetailMenu(
                        "批次操作，持有日${displayDate(batch.acquired)}，入库${batch.quantity}${product.unit}",
                        Modifier.testTag("batch-menu-${batch.id}"),
                    ) { close ->
                        DropdownMenuItem(
                            text = { Text("编辑批次") },
                            leadingIcon = { Icon(Icons.Outlined.EditNote, null) },
                            onClick = {
                                close()
                                navigate("editBatch:${batch.id}")
                            },
                        )
                        if (held > 0)
                            DropdownMenuItem(
                                text = { Text("其他退出") },
                                leadingIcon = { Icon(Icons.Outlined.Output, null) },
                                onClick = {
                                    close()
                                    navigate("action:${batch.id}:other")
                                },
                            )
                    }
                }
                Column(
                    Modifier.padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DetailField("生产日期", displayDate(batch.produced))
                    DetailField(
                        "获得方式",
                        listOf(batch.method, batch.source)
                            .filter(String::isNotBlank)
                            .joinToString(" · "),
                    )
                    if (tags.isNotEmpty()) DetailField("标签", tags)
                    if (batch.note.isNotBlank()) DetailField("批次备注", batch.note)
                    StatusBar(stock, active, units.size - held, Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        StatusLegend(Status.STOCK, "库存 $stock")
                        StatusLegend(Status.ACTIVE, "在用 $active")
                        StatusLegend(Status.OUT, "已退出 ${units.size - held}")
                    }
                }
                if (held > 0) {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(top = 4.dp, end = 10.dp)
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (stock > 0)
                            BatchAction(
                                "启用",
                                Icons.Outlined.PlayArrow,
                                Modifier.weight(1f).fillMaxHeight(),
                                primary = true,
                            ) {
                                navigate("action:${batch.id}:activate")
                            }
                        BatchAction(
                            if (product.kind == Kind.CONSUMABLE) "用完" else "退役",
                            Icons.Outlined.CheckCircle,
                            Modifier.weight(1f).fillMaxHeight(),
                            primary = stock == 0,
                        ) {
                            navigate("action:${batch.id}:finish")
                        }
                    }
                }
            }
            DetailDivider()
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClick = toggle)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("单件记录", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text(
                    if (expanded) "收起单件" else "展开 ${units.size} 件",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    Icons.Outlined.ExpandMore,
                    null,
                    Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun BatchAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    val content: @Composable RowScope.() -> Unit = {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
    if (primary)
        Button(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium,
            contentPadding = padding,
            content = content,
        )
    else
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
            contentPadding = padding,
            content = content,
        )
}
