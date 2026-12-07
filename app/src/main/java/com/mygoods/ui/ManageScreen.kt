@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mygoods.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import com.mygoods.data.BackupPreview
import java.time.LocalDate

@Composable
fun ManageScreen(data: Inventory, model: GoodsViewModel, navigate: (String) -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var rollbackDialog by remember { mutableStateOf(false) }
    var recording by
        rememberSaveable(data.preferences.recordingSince) {
            mutableStateOf(data.preferences.recordingSince.orEmpty())
        }
    val rollback by model.repository.canRollback.collectAsState()
    val backup =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null)
                model.run("完整备份已保存") {
                    model.repository.backup(
                        context.contentResolver.openOutputStream(uri) ?: error("无法写入文件")
                    )
                }
        }
    val restore =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null)
                model.run {
                    preview =
                        model.repository.inspectBackup(
                            context.contentResolver.openInputStream(uri) ?: error("无法读取文件")
                        )
                }
        }
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri
            ->
            if (uri != null)
                model.run("表格已导出") {
                    model.repository.exportCsv(
                        context.contentResolver.openOutputStream(uri) ?: error("无法写入文件")
                    )
                }
        }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }
    val saved = data.preferences.recordingSince.orEmpty()
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        MainTitle("管理", "MYGOODS · 设置与数据")
        Section("常用资料", "改名或合并后，相关物品会一并更新。", PaddingValues(vertical = 4.dp)) {
            Catalog.entries.forEachIndexed { index, type ->
                if (index > 0)
                    HorizontalDivider(
                        Modifier.padding(start = 66.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                SettingsRow(
                    when (type) {
                        Catalog.CATEGORY -> Icons.Outlined.Category
                        Catalog.BRAND -> Icons.Outlined.Sell
                        Catalog.SOURCE -> Icons.Outlined.Storefront
                        Catalog.TAG -> Icons.AutoMirrored.Outlined.Label
                    },
                    type.label,
                    { navigate("catalog:${type.name}") },
                    trailing = "${data.catalogValues(type).size} 项",
                )
            }
        }
        Section("完整记录起点", "从这一天起，新增与用完都完整记录。补货参考须覆盖最近 3 个完整自然月。") {
            DateField("开始完整记录日期", recording, { recording = it }, hint = "尚未开始可设为未知")
            FilledTonalButton(
                onClick = {
                    model.change("记录起点已保存") {
                        it.copy(
                                preferences =
                                    it.preferences.copy(recordingSince = recording.blankToNull())
                            )
                            .also(Rules::validate)
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = recording != saved,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(if (recording == saved) "起点已保存" else "保存起点")
            }
        }
        Section("备份与恢复", "完整备份包括物品、照片、标签、批次、历史及设置。请定期保存到自己选择的位置。", PaddingValues(vertical = 4.dp)) {
            SettingsRow(
                Icons.Outlined.CloudUpload,
                "导出完整备份",
                { backup.launch("MyGoods备份-${LocalDate.now()}.zip") },
                supporting = "保存为 ZIP，可用于完整恢复",
            )
            HorizontalDivider(
                Modifier.padding(start = 66.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            SettingsRow(
                Icons.Outlined.SettingsBackupRestore,
                "选择备份并检查",
                { restore.launch(arrayOf("application/zip", "application/octet-stream")) },
                supporting = "先显示备份内容，确认后再替换",
            )
            if (rollback) {
                HorizontalDivider(
                    Modifier.padding(start = 66.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SettingsRow(
                    Icons.Outlined.History,
                    "回退到恢复前副本",
                    { rollbackDialog = true },
                    supporting = "撤回最近一次恢复",
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
        Section(
            "表格导出",
            "CSV 每行一件物品，可用表格软件分析。表格不包含照片及完整历史，不能替代备份。",
            PaddingValues(vertical = 4.dp),
        ) {
            SettingsRow(
                Icons.Outlined.TableChart,
                "导出物品表格",
                { export.launch("MyGoods清单-${LocalDate.now()}.csv") },
                supporting = "UTF-8 CSV",
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Outlined.Lock,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Hint("MyGoods $version")
            Hint("数据只保存在本机 · 无账号 · 无网络权限")
        }
    }
    preview?.let { backupPreview ->
        Confirm(
            "恢复备份",
            "已校验：${backupPreview.inventory.products.size} 款商品、${backupPreview.inventory.batches.size} 个批次、${backupPreview.inventory.pieces.size} 件、${backupPreview.photos.size} 张照片。\n\n将整体替换本机数据；替换前保留可回退副本。",
            { preview = null },
            destructive = true,
        ) {
            model.run("备份已恢复", { preview = null }) { model.repository.restore(backupPreview) }
        }
    }
    if (rollbackDialog)
        Confirm("回退恢复", "将用最近一次恢复前的副本替换当前数据。", { rollbackDialog = false }, destructive = true) {
            model.run("已回退", { rollbackDialog = false }) { model.repository.rollbackRestore() }
        }
}

// Category colors are persisted; keep the original values so existing categories stay matched.
private val categoryPalette =
    listOf(
        0xFF607F86L,
        0xFF87977BL,
        0xFFBD9877L,
        0xFF8C819EL,
        0xFFB4A85DL,
        0xFF7D9B95L,
        0xFFAB7C83L,
        0xFF8E9FAFL,
    )

@Composable
fun CatalogScreen(data: Inventory, type: Catalog, model: GoodsViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var original by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var icon by rememberSaveable { mutableStateOf("inventory") }
    var color by rememberSaveable { mutableLongStateOf(0xFF607D86L) }
    var kind by rememberSaveable { mutableStateOf(Kind.CONSUMABLE.name) }
    var remove by remember { mutableStateOf<String?>(null) }
    var merge by remember { mutableStateOf(false) }
    fun save() {
        model.change(
            "${type.label}已保存",
            {
                editing = false
                merge = false
            },
        ) {
            it.saveCatalog(
                type,
                original,
                name,
                if (type == Catalog.CATEGORY) Category(name.trim(), icon, color, Kind.valueOf(kind))
                else null,
            )
        }
    }
    fun edit(value: String) {
        original = value
        name = value
        data.categories
            .find { it.name == value }
            ?.let {
                icon = it.icon
                color = it.color
                kind = it.kind.name
            }
        editing = true
    }
    val values = data.catalogValues(type)
    val shown = values.filter { it.contains(query, true) }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Hint("改名为已有名称会合并，物品与历史继续保留。", Modifier.padding(horizontal = 4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { Field("搜索${type.label}", query, { query = it }) }
            FilledTonalButton(
                onClick = {
                    original = null
                    name = query
                    icon = "inventory"
                    color = categoryPalette.first()
                    kind = Kind.CONSUMABLE.name
                    editing = true
                },
                modifier = Modifier.padding(top = 8.dp).heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("新增${type.label}")
            }
        }
        if (shown.isEmpty())
            EmptyState(
                if (values.isEmpty()) "还没有${type.label}" else "没有匹配的${type.label}",
                description =
                    if (values.isEmpty()) "入库时填写的${type.label}会自动出现在这里。"
                    else "可以直接新增“${query.trim()}”。",
                icon = Icons.Outlined.Search,
            )
        else
            ContentCard(padding = PaddingValues(vertical = 4.dp), spacing = 0.dp) {
                shown.forEachIndexed { index, value ->
                    if (index > 0)
                        HorizontalDivider(
                            Modifier.padding(start = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    val category = data.categories.find { it.name == value }
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "编辑$value") {
                                edit(value)
                            }
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (type == Catalog.CATEGORY && category != null)
                            Box(
                                Modifier.size(32.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(Color(category.color).copy(alpha = .22f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ItemArtwork(category.icon, Modifier.size(26.dp))
                            }
                        Column(Modifier.weight(1f)) {
                            Text(value, style = MaterialTheme.typography.bodyLarge)
                            if (category != null) Hint("默认${category.kind.label}")
                        }
                        TextButton(onClick = { edit(value) }) { Text("编辑") }
                        if (value != "未分类" || type != Catalog.CATEGORY)
                            TextButton(
                                onClick = { remove = value },
                                colors =
                                    ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                            ) {
                                Text("删除")
                            }
                    }
                }
            }
    }
    if (editing)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(if (original == null) "新增${type.label}" else "编辑${type.label}") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Field("名称", name, { name = it })
                    if (type == Catalog.CATEGORY) {
                        IconPicker(icon) { icon = it }
                        Choice(
                            "默认性质",
                            Kind.valueOf(kind).label,
                            Kind.entries.map { it.label },
                            { label -> kind = Kind.entries.first { it.label == label }.name },
                        )
                        Hint("仅影响以后入库的默认值，已有物品性质不变。")
                        Text("缩略图底色", style = MaterialTheme.typography.labelLarge)
                        // Show an existing custom color first so editing never silently drops it.
                        val stored = data.categories.find { it.name == original }?.color
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            (listOfNotNull(stored) + categoryPalette).distinct().forEach { value ->
                                val active = color == value
                                Box(
                                    Modifier.size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(value))
                                        .border(
                                            if (active) 3.dp else 0.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape,
                                        )
                                        .selectable(active, role = Role.RadioButton) {
                                            color = value
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (active)
                                        Icon(
                                            Icons.Outlined.Check,
                                            "已选颜色",
                                            Modifier.size(20.dp),
                                            tint = Color.White,
                                        )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.trim() != original && name.trim() in data.catalogValues(type))
                            merge = true
                        else save()
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("保存", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } },
            shape = MaterialTheme.shapes.extraLarge,
        )
    if (merge)
        Confirm(
            "合并${type.label}",
            "将“${original ?: name}”合并为“${name.trim()}”，并更新相关物品。",
            { merge = false },
            onConfirm = ::save,
        )
    remove?.let { value ->
        Confirm(
            "删除${type.label}",
            if (type == Catalog.TAG) "删除“$value”并解除关联，物品会保留。" else "删除“$value”。仍被物品使用时需先改名合并。",
            { remove = null },
            destructive = true,
        ) {
            model.change("已删除${type.label}", { remove = null }) { it.removeCatalog(type, value) }
        }
    }
}
