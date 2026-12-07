@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mygoods.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mygoods.core.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

@Composable
private fun rememberProduct(initial: Product) =
    rememberSaveable(
        stateSaver =
            Saver<Product, String>(
                save = { InventoryFormat.json.encodeToString(it) },
                restore = { InventoryFormat.json.decodeFromString(it) },
            )
    ) {
        mutableStateOf(initial)
    }

@Composable
private fun rememberPiece(initial: Piece) =
    rememberSaveable(
        stateSaver =
            Saver<Piece, String>(
                save = { InventoryFormat.json.encodeToString(it) },
                restore = { InventoryFormat.json.decodeFromString(it) },
            )
    ) {
        mutableStateOf(initial)
    }

@Stable
private class BatchInput(initial: Batch) {
    var quantity by mutableStateOf(initial.quantity.toString())
    var price by
        mutableStateOf(
            initial.totalCents
                ?.let { java.math.BigDecimal.valueOf(it, 2).toPlainString() }
                .orEmpty()
        )
    var acquired by mutableStateOf(initial.acquired.orEmpty())
    var produced by mutableStateOf(initial.produced.orEmpty())
    var method by mutableStateOf(initial.method)
    var source by mutableStateOf(initial.source)
    var note by mutableStateOf(initial.note)

    fun batch(id: String, productId: String) =
        Batch(
            id,
            productId,
            quantity.toIntOrNull() ?: error("数量请输入整数"),
            parseMoney(price),
            acquired.blankToNull(),
            produced.blankToNull(),
            method,
            source.trim(),
            note.trim(),
        )

    companion object {
        val saver =
            listSaver<BatchInput, String>(
                save = {
                    listOf(
                        it.quantity,
                        it.price,
                        it.acquired,
                        it.produced,
                        it.method,
                        it.source,
                        it.note,
                    )
                },
                restore = { values ->
                    BatchInput(Batch(productId = "", quantity = 1)).apply {
                        quantity = values[0]
                        price = values[1]
                        acquired = values[2]
                        produced = values[3]
                        method = values[4]
                        source = values[5]
                        note = values[6]
                    }
                },
            )
    }
}

@Composable
private fun MediaAction(
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
    ) {
        preview()
        Spacer(Modifier.width(8.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProductMediaActions(
    product: Product,
    model: GoodsViewModel,
    chooseIcon: (String) -> Unit,
    choosePhoto: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val cell = Modifier.weight(1f).fillMaxHeight()
        IconPicker(
            selected = product.icon.takeIf { product.displayedPhoto == null },
            trigger = { open ->
                MediaAction("更换图标", cell, open) { ItemArtwork(product.icon, Modifier.size(26.dp)) }
            },
            onSelect = chooseIcon,
        )
        MediaAction(if (product.photo == null) "添加照片" else "更换照片", cell, choosePhoto) {
            if (product.photo == null)
                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(22.dp))
            else ProductIcon(product.copy(preferIcon = false), model.repository.photoDirectory, 26)
        }
    }
}

@Composable
private fun ProductEditHeader(
    product: Product,
    model: GoodsViewModel,
    title: String,
    subtitle: String,
    chooseIcon: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconPicker(
            selected = product.icon.takeIf { product.displayedPhoto == null },
            trigger = { open ->
                Column(
                    Modifier.clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = open)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    ProductIcon(product, model.repository.photoDirectory, 38)
                    Text(
                        "更换图标",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            onSelect = chooseIcon,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(subtitle)
        }
    }
}

private fun Inventory.withPickedIcon(productId: String, icon: String?): Inventory =
    if (icon == null) this else Rules.editProduct(this, product(productId).withIcon(icon))

@Composable
private fun MeasurementField(measurement: Measurement?, onChange: (Measurement) -> Unit) {
    val draft = measurement ?: Measurement("", MeasurementUnit.GRAM)
    var expanded by remember { mutableStateOf(false) }
    Field(
        "重量或体积（选填）",
        draft.amount,
        { onChange(draft.copy(amount = it)) },
        keyboardType = KeyboardType.Decimal,
        error = if (draft.amount.isNotBlank() && !draft.hasPositiveAmount) "请输入大于 0 的数值" else null,
        trailingIcon = {
            Box {
                TextButton(
                    onClick = { expanded = true },
                    modifier =
                        Modifier.semantics { contentDescription = "选择规格单位，当前为${draft.unit.label}" },
                ) {
                    Text(draft.unit.symbol)
                    Icon(
                        Icons.Outlined.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    MeasurementUnit.entries.forEach { unit ->
                        DropdownMenuItem(
                            text = { Text("${unit.label}（${unit.symbol}）") },
                            onClick = {
                                onChange(draft.copy(unit = unit))
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ProductFields(
    data: Inventory,
    product: Product,
    update: (Product) -> Unit,
    model: GoodsViewModel,
    expandedByDefault: Boolean = true,
    suggestCategoryIcon: Boolean = false,
) {
    var followCategoryIcon by rememberSaveable(product.id) { mutableStateOf(suggestCategoryIcon) }
    val context = LocalContext.current
    val latestProduct by rememberUpdatedState(product)
    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null)
                model.run {
                    val name =
                        model.repository.importPhoto(
                            context.contentResolver.openInputStream(uri) ?: error("无法读取照片")
                        )
                    update(latestProduct.copy(photo = name, preferIcon = false))
                }
        }
    Field("名称 *", product.name, { update(product.copy(name = it)) })
    Suggestions("类别", product.category, data.categories.map { it.name }) { name ->
        val category = data.categories.find { it.name == name }
        update(
            product.copy(
                category = name,
                kind = category?.kind ?: product.kind,
                icon = if (followCategoryIcon) category?.icon ?: product.icon else product.icon,
            )
        )
    }
    Suggestions("品牌", product.brand, data.brands.sorted()) { update(product.copy(brand = it)) }
    MeasurementField(product.measurement) { update(product.copy(measurement = it)) }
    ProductMediaActions(
        product,
        model,
        chooseIcon = {
            followCategoryIcon = false
            update(product.withIcon(it))
        },
        choosePhoto = { photoPicker.launch("image/*") },
    )
    if (product.photo != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (product.preferIcon)
                TextButton(onClick = { update(product.copy(preferIcon = false)) }) {
                    Text("使用已存照片")
                }
            TextButton(onClick = { update(product.copy(photo = null, preferIcon = false)) }) {
                Text("移除照片")
            }
        }
    }
    var more by rememberSaveable { mutableStateOf(expandedByDefault) }
    ExpanderRow(
        if (more) "收起商品细节" else "商品细节 · 单位和性质",
        more,
        { more = !more },
        trailingText = if (more) null else "${product.kind.label} · ${product.unit}",
    )
    if (more) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(
                "性质",
                product.kind.label,
                Kind.entries.map { it.label },
                { update(product.copy(kind = Kind.entries.first { kind -> kind.label == it })) },
                Modifier.weight(1f),
            )
            Field(
                "单位",
                product.unit,
                { update(product.copy(unit = it)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BatchFields(data: Inventory, input: BatchInput, editing: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(
            if (editing) "原始入库数量 *" else "数量 *",
            input.quantity,
            { input.quantity = it },
            modifier = Modifier.weight(1f),
            keyboardType = KeyboardType.Number,
        )
        Field(
            "本批总价（元）",
            input.price,
            { input.price = it },
            modifier = Modifier.weight(1f),
            keyboardType = KeyboardType.Decimal,
        )
    }
    Hint(if (editing) "增加数量补入库存；减少只移除未启用记录。修改总价会重算此批次单件成本。" else "价格留空为未知，0 为免费；按本批总价分摊成本。")
    DateField("持有日", input.acquired, { input.acquired = it }, hint = "整理旧物可设为未知")
    DateField(
        "生产日期",
        input.produced,
        { input.produced = it },
        hint = "可选具体日期或仅年月",
        allowMonth = true,
    )
    var more by rememberSaveable { mutableStateOf(editing) }
    ExpanderRow(if (more) "收起更多信息" else "更多信息 · 来源、获得方式、备注", more, { more = !more })
    if (more) {
        Choice("获得方式", input.method, listOf("购买", "赠品", "他人赠送", "其他"), { input.method = it })
        Suggestions("来源", input.source, data.sources.sorted()) { input.source = it }
        Field("批次备注", input.note, { input.note = it }, lines = 2)
    }
}

@Composable
private fun LifecycleFields(piece: Piece, kind: Kind, update: (Piece) -> Unit) {
    Choice(
        "状态",
        piece.status.label,
        Status.entries.map { it.label },
        { label ->
            val state = Status.entries.first { it.label == label }
            update(
                piece.copy(
                    status = state,
                    activated = if (state == Status.STOCK) null else piece.activated,
                    exited = if (state == Status.OUT) piece.exited else null,
                    reason =
                        if (state == Status.OUT)
                            piece.reason?.takeIf { it in ExitReason.forKind(kind) }
                                ?: ExitReason.forKind(kind).first()
                        else null,
                )
            )
        },
    )
    if (piece.status != Status.STOCK)
        DateField(
            "启用日",
            piece.activated.orEmpty(),
            { update(piece.copy(activated = it.blankToNull())) },
            hint = "未知日期可留空",
        )
    if (piece.status == Status.OUT) {
        Choice(
            "退出原因",
            piece.reason?.label ?: ExitReason.forKind(kind).first().label,
            ExitReason.forKind(kind).map { it.label },
            { label -> update(piece.copy(reason = ExitReason.entries.first { it.label == label })) },
        )
        DateField(
            "退出日",
            piece.exited.orEmpty(),
            { update(piece.copy(exited = it.blankToNull())) },
            hint = "未知日期可留空",
        )
    }
}

private fun Product.cleaned() =
    copy(
        name = name.trim(),
        category = category.trim().ifEmpty { "未分类" },
        brand = brand.trim(),
        unit = unit.trim(),
        measurement = measurement?.normalized(),
    )

@Composable
fun AcquisitionScreen(
    data: Inventory,
    existing: Product?,
    model: GoodsViewModel,
    done: () -> Unit,
) {
    var reuseId by rememberSaveable { mutableStateOf(existing?.id.orEmpty()) }
    var pickedIcon by rememberSaveable(reuseId) { mutableStateOf<String?>(null) }
    var suggestCategoryIcon by rememberSaveable { mutableStateOf(true) }
    val categoryName = data.preferences.filter.category.takeUnless { it == "全部类别" } ?: "未分类"
    var draft by
        rememberProduct(
            existing
                ?: Product(
                    name = "",
                    category = categoryName,
                    icon = data.categories.find { it.name == categoryName }?.icon ?: "inventory",
                )
        )
    val reused = data.products.find { it.id == reuseId }
    val batchId = rememberSaveable { newId() }
    val input =
        rememberSaveable(saver = BatchInput.saver) {
            BatchInput(Batch(id = batchId, productId = draft.id, quantity = 1))
        }
    var piece by
        rememberPiece(
            Piece(
                batchId = batchId,
                costCents = null,
                tags =
                    existing
                        ?.let { p ->
                            data.pieces.lastOrNull { data.productOf(it).id == p.id }?.tags
                        }
                        .orEmpty(),
            )
        )
    val product = reused ?: draft
    LaunchedEffect(product.kind) {
        if (piece.reason != null && piece.reason !in ExitReason.forKind(product.kind))
            piece = piece.copy(reason = ExitReason.forKind(product.kind).first())
    }
    val busy by model.busy.collectAsState()
    FormScaffold(
        actions = {
            PrimaryAction(
                "保存入库",
                {
                    val icon = pickedIcon
                    model.change("已入库", done) { current ->
                        val updated = current.withPickedIcon(product.id, icon)
                        Rules.acquire(
                            updated,
                            if (reused == null) product.cleaned() else updated.product(reused.id),
                            input.batch(batchId, product.id),
                            piece,
                        )
                    }
                },
                Modifier.weight(1f),
                enabled = !busy,
            )
        }
    ) {
        Hint("同款再次入库可复用资料；每次入库独立记录成本与生产日期。", Modifier.padding(horizontal = 4.dp))
        if (reused == null) {
            Section("商品资料") {
                ProductFields(
                    data,
                    draft,
                    { draft = it },
                    model,
                    expandedByDefault = false,
                    suggestCategoryIcon = suggestCategoryIcon,
                )
            }
            val matches =
                if (draft.name.isBlank()) emptyList()
                else data.products.filter { it.name.contains(draft.name, true) }.take(5)
            if (matches.isNotEmpty())
                Section("已有同款？", "复用后沿用商品资料，只新增一个入库批次。", PaddingValues(vertical = 4.dp)) {
                    matches.forEachIndexed { index, p ->
                        if (index > 0)
                            HorizontalDivider(
                                Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    reuseId = p.id
                                    piece =
                                        piece.copy(
                                            tags =
                                                data.pieces
                                                    .lastOrNull { data.productOf(it).id == p.id }
                                                    ?.tags
                                                    .orEmpty()
                                        )
                                }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ProductIcon(p, model.repository.photoDirectory, 36)
                            Text(
                                listOfNotNull(
                                        "复用 ${p.name}",
                                        p.brand.ifBlank { "无品牌" },
                                        p.measurement?.display,
                                        p.unit,
                                    )
                                    .joinToString(" · "),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Icon(
                                Icons.Outlined.AddCircleOutline,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
        } else {
            val preview = pickedIcon?.let(reused::withIcon) ?: reused
            ContentCard {
                ProductEditHeader(
                    preview,
                    model,
                    "${reused.name} · ${reused.brand.ifBlank { "无品牌" }}",
                    listOfNotNull(
                            "${reused.category} / ${reused.unit}",
                            reused.measurement?.display,
                            "同款共用图标",
                        )
                        .joinToString(" · "),
                ) {
                    pickedIcon = it
                }
                OutlinedButton(
                    onClick = {
                        draft = preview.copy(id = newId())
                        suggestCategoryIcon = false
                        reuseId = ""
                    },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text("改为新商品")
                }
            }
        }
        Section("本次入库") { BatchFields(data, input) }
        Section("标签") {
            TagsEditor(piece.tags, data.recentTags()) { piece = piece.copy(tags = it) }
        }
        var old by rememberSaveable { mutableStateOf(false) }
        ContentCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), spacing = 12.dp) {
            ExpanderRow(
                "${if (old) "收起" else "展开"}旧物状态",
                old,
                { old = !old },
                trailingText = if (old) null else "已在用或已退出的旧物",
            )
            if (old) {
                LifecycleFields(piece, product.kind) { piece = it }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun ProductEditScreen(data: Inventory, initial: Product, model: GoodsViewModel, done: () -> Unit) {
    var product by rememberProduct(initial)
    FormScaffold(
        actions = {
            SecondaryAction("取消", done)
            PrimaryAction(
                "保存商品资料",
                { model.change("商品资料已保存", done) { Rules.editProduct(it, product.cleaned()) } },
                Modifier.weight(1f),
            )
        }
    ) {
        Hint("修改应用于此商品的所有批次。已有用完记录时，须先纠正退出原因才能改为耐用品。", Modifier.padding(horizontal = 4.dp))
        Section("商品资料") { ProductFields(data, product, { product = it }, model) }
    }
}

@Composable
fun BatchEditScreen(data: Inventory, batch: Batch, model: GoodsViewModel, done: () -> Unit) {
    val input = rememberSaveable(saver = BatchInput.saver) { BatchInput(batch) }
    FormScaffold(
        actions = {
            SecondaryAction("取消", done)
            PrimaryAction(
                "保存批次",
                {
                    model.change("批次已保存", done) {
                        Rules.editBatch(it, input.batch(batch.id, batch.productId))
                    }
                },
                Modifier.weight(1f),
            )
        }
    ) {
        Hint("只修改当前批次，其他批次保留原值。", Modifier.padding(horizontal = 4.dp))
        Section("批次信息") { BatchFields(data, input, true) }
    }
}

@Composable
fun PieceEditScreen(data: Inventory, initial: Piece, model: GoodsViewModel, done: () -> Unit) {
    val product = data.productOf(initial)
    var pickedIcon by rememberSaveable(product.id) { mutableStateOf<String?>(null) }
    var piece by rememberPiece(initial)
    var applyBatchTags by rememberSaveable { mutableStateOf(false) }
    FormScaffold(
        actions = {
            SecondaryAction("取消", done)
            PrimaryAction(
                "保存记录",
                {
                    val icon = pickedIcon
                    model.change("记录已保存", done) { current ->
                        val updated = current.withPickedIcon(product.id, icon)
                        val changes =
                            current.units(piece.batchId).mapNotNull { stored ->
                                val edited =
                                    when {
                                        stored.id == piece.id && piece != initial -> piece
                                        applyBatchTags -> stored.copy(tags = piece.tags)
                                        else -> stored
                                    }
                                edited.takeIf { it != stored }
                            }
                        if (changes.isEmpty()) updated
                        else Rules.editPieces(updated, changes, "编辑记录")
                    }
                },
                Modifier.weight(1f),
            )
        }
    ) {
        val number = data.units(initial.batchId).indexOfFirst { it.id == initial.id } + 1
        ContentCard {
            ProductEditHeader(
                pickedIcon?.let(product::withIcon) ?: product,
                model,
                "第 $number 件 · ${product.name}",
                "同款共用图标，状态、日期和备注只修改这一件。",
            ) {
                pickedIcon = it
            }
        }
        Section("状态与日期") { LifecycleFields(piece, product.kind) { piece = it } }
        Section("标签与备注") {
            TagsEditor(piece.tags, data.recentTags()) { piece = piece.copy(tags = it) }
            Row(
                Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .toggleable(applyBatchTags, role = Role.Checkbox) { applyBatchTags = it }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(applyBatchTags, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    "标签应用到本批全部 ${data.units(initial.batchId).size} 件",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Field("单件备注", piece.note, { piece = piece.copy(note = it) }, lines = 2)
        }
    }
}

/** Scrollable grouped form with actions pinned above the keyboard. */
@Composable
private fun FormScaffold(
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        BottomActionBar(actions)
    }
}
