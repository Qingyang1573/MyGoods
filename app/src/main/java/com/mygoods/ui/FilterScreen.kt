@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.mygoods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mygoods.core.*

internal val Filter.hasConditions: Boolean
    get() = category != "全部类别" || brand.isNotBlank() || tags.isNotEmpty() || query.isNotBlank()

@Composable
fun ScopeFilters(data: Inventory, model: GoodsViewModel, open: () -> Unit) {
    val filter = data.preferences.filter
    // Brand and tags live on the filter page; the badge shows how many are hidden there.
    val detailed = (if (filter.brand.isNotBlank()) 1 else 0) + filter.tags.size
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PillDropdown(
            filter.category,
            listOf("全部类别") + data.categories.map { it.name },
            { model.filter(data.chooseCategory(filter, it)) },
            Modifier.weight(1f).testTag("scope-category"),
            leading = Icons.Outlined.Category,
            highlighted = filter.category != "全部类别",
        )
        PillButton(
            onClick = open,
            modifier = Modifier.testTag("scope-filter"),
            highlighted = detailed > 0,
        ) {
            Icon(Icons.Outlined.FilterList, null, Modifier.size(18.dp))
            Text("筛选", style = MaterialTheme.typography.labelLarge)
            if (detailed > 0)
                Box(
                    Modifier.sizeIn(minWidth = 18.dp, minHeight = 18.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$detailed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
        }
    }
}

@Composable
fun AppliedFilters(
    filter: Filter,
    apply: (Filter) -> Unit,
    includeQuery: Boolean = true,
    onClear: () -> Unit = { apply(Filter()) },
) {
    val chips =
        filter.brand.isNotEmpty() ||
            filter.tags.isNotEmpty() ||
            (includeQuery && filter.query.isNotEmpty())
    if (!chips && !filter.hasConditions) return
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun Applied(text: String, remove: () -> Unit) =
            InputChip(
                selected = true,
                onClick = remove,
                label = { Text(text) },
                shape = CircleShape,
                colors =
                    InputChipDefaults.inputChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                border = null,
            )
        if (filter.brand.isNotEmpty())
            Applied("${filter.brand} ×") { apply(filter.copy(brand = "")) }
        if (includeQuery && filter.query.isNotEmpty())
            Applied("搜索：${filter.query} ×") { apply(filter.copy(query = "")) }
        filter.tags.forEach { tag ->
            Applied("$tag ×") { apply(filter.copy(tags = filter.tags - tag)) }
        }
        if (filter.tags.size > 1) Hint(if (filter.matchAll) "同时包含" else "包含任一")
        if (filter.hasConditions) TextButton(onClick = onClear) { Text("清除全部") }
    }
}

@Composable
fun FilterScreen(data: Inventory, initial: Filter, apply: (Filter) -> Unit) {
    var category by rememberSaveable { mutableStateOf(initial.category) }
    var brand by rememberSaveable { mutableStateOf(initial.brand) }
    var query by rememberSaveable { mutableStateOf(initial.query) }
    var all by rememberSaveable { mutableStateOf(initial.matchAll) }
    var tags by rememberSaveable { mutableStateOf(initial.tags.toList()) }
    val draft = Filter(category, brand, tags.toSet(), all, query)
    val matchCount = remember(data, draft) { data.matching(draft).size }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("范围") {
                Choice(
                    "类别",
                    category,
                    listOf("全部类别") + data.categories.map { it.name },
                    {
                        val next = data.chooseCategory(Filter(category, brand), it)
                        category = next.category
                        brand = next.brand
                    },
                )
                Choice(
                    "品牌",
                    brand.ifBlank { "全部品牌" },
                    listOf("全部品牌") + data.brandsIn(category),
                    { brand = if (it == "全部品牌") "" else it },
                )
                Field("关键词", query, { query = it }, hint = "匹配名称、品牌、类别和标签")
            }
            Section("标签") {
                if (tags.size > 1)
                    SegmentedTabs(
                        listOf("同时包含", "包含任一"),
                        if (all) "同时包含" else "包含任一",
                        { all = it == "同时包含" },
                    )
                TagsEditor(tags.toSet(), data.recentTags(), allowCreate = false) {
                    tags = it.toList()
                }
            }
        }
        BottomActionBar {
            SecondaryAction(
                "重置",
                {
                    category = "全部类别"
                    brand = ""
                    tags = emptyList()
                    query = ""
                    all = true
                },
            )
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryAction("应用筛选", { apply(draft) }, Modifier.fillMaxWidth())
                Hint("所有状态共匹配 ${matchCount} 件", Modifier.padding(top = 4.dp))
            }
        }
    }
}
