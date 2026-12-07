package com.mygoods.core

import java.time.LocalDate
import java.time.YearMonth

/** Every command constructs a new value and validates it before persistence. No partial edits. */
object Rules {
    const val MAX_QUANTITY = 10000

    fun splitCost(total: Long?, count: Int): List<Long?> {
        require(count in 1..MAX_QUANTITY) { "数量须为 1–10000 的整数" }
        require(total == null || total in 0..1_000_000_000_000L) { "总价超出范围" }
        return List(count) { index -> total?.let { it / count + if (index < it % count) 1 else 0 } }
    }

    fun dates(batch: Batch, piece: Piece, today: LocalDate = LocalDate.now()) {
        val acquired = batch.acquired?.let(::parseDate)
        val active = piece.activated?.let(::parseDate)
        val exit = piece.exited?.let(::parseDate)
        listOfNotNull(acquired, active, exit).forEach {
            require(!it.isAfter(today)) { "只能记录已发生的日期" }
        }
        if (acquired != null && active != null) require(!active.isBefore(acquired)) { "启用日不能早于持有日" }
        if (acquired != null && exit != null) require(!exit.isBefore(acquired)) { "退出日不能早于持有日" }
        if (active != null && exit != null) require(!exit.isBefore(active)) { "退出日不能早于启用日" }
        batch.produced?.let {
            val month = parseProduction(it)
            require(month <= YearMonth.from(today)) { "生产日期不能在未来" }
            if (it.length == 10) require(parseDate(it) <= today) { "生产日期不能在未来" }
            if (acquired != null) {
                require(month <= YearMonth.from(acquired)) { "生产日期晚于持有日期，请核对" }
                if (it.length == 10) require(parseDate(it) <= acquired) { "生产日期晚于持有日期，请核对" }
            }
        }
    }

    fun validate(data: Inventory, today: LocalDate = LocalDate.now()) {
        require(data.version == 1) { "不支持此备份版本" }
        require(data.products.map { it.id }.distinct().size == data.products.size) { "商品编号重复" }
        require(data.batches.map { it.id }.distinct().size == data.batches.size) { "批次编号重复" }
        require(data.pieces.map { it.id }.distinct().size == data.pieces.size) { "物品编号重复" }
        require(data.categories.map { it.name }.distinct().size == data.categories.size) { "类别重复" }
        require(data.categories.any { it.name == "未分类" }) { "缺少默认类别" }
        val productIds = data.products.map { it.id }.toSet()
        val batchIds = data.batches.map { it.id }.toSet()
        val categories = data.categories.map { it.name }.toSet()
        require(
            (productIds + batchIds + data.pieces.map { it.id }).all {
                it.matches(Regex("[a-zA-Z0-9-]+"))
            }
        ) {
            "记录编号无效"
        }
        require(
            (categories + data.brands + data.sources + data.tags).all {
                it.isNotBlank() && it == it.trim()
            }
        ) {
            "常用资料名称无效"
        }
        data.products.forEach { p ->
            require(p.name.isNotBlank() && p.unit.isNotBlank()) { "名称和单位不能为空" }
            require(p.measurement == null || p.measurement.hasPositiveAmount) { "重量或体积须大于 0" }
            require(p.category in categories) { "类别不存在" }
            require(p.brand.isEmpty() || p.brand in data.brands) { "品牌不存在" }
            require(p.photo == null || p.photo.matches(Regex("[a-zA-Z0-9-]+\\.jpg"))) { "照片路径无效" }
        }
        data.batches.forEach { b ->
            require(b.productId in productIds) { "批次关联商品不存在" }
            val units = data.units(b.id)
            require(b.quantity in 1..MAX_QUANTITY && units.size == b.quantity) { "批次数量与单件不一致" }
            splitCost(b.totalCents, b.quantity)
            require(b.source.isEmpty() || b.source in data.sources) { "来源不存在" }
            require(
                if (b.totalCents == null) units.all { it.costCents == null }
                else
                    units.all { it.costCents != null && it.costCents in 0..b.totalCents } &&
                        units.sumOf { it.costCents!! } == b.totalCents
            ) {
                "批次成本不一致"
            }
        }
        data.pieces.forEach { u ->
            u.history.forEach { event ->
                require(runCatching { java.time.Instant.parse(event.at) }.isSuccess) { "历史记录时间无效" }
            }
            require(u.batchId in batchIds) { "物品关联批次不存在" }
            require(u.tags.all { it in data.tags && it.isNotBlank() }) { "标签不存在" }
            require(
                u.status != Status.STOCK ||
                    (u.activated == null && u.exited == null && u.reason == null)
            ) {
                "库存记录不能有启用或退出事件"
            }
            require(u.status != Status.ACTIVE || (u.exited == null && u.reason == null)) {
                "在用记录不能有退出事件"
            }
            require(u.status != Status.OUT || u.reason != null) { "请选择退出原因" }
            require(u.reason == null || u.reason in ExitReason.forKind(data.productOf(u).kind)) {
                "退出原因与物品性质不符，请先纠正历史"
            }
            dates(data.batch(u.batchId), u, today)
        }
        data.preferences.recordingSince?.let { require(parseDate(it) <= today) { "完整记录起点不能在未来" } }
    }

    private fun catalogs(
        data: Inventory,
        product: Product,
        batch: Batch? = null,
        tags: Set<String> = emptySet(),
    ): Inventory =
        data.copy(
            categories =
                if (data.categories.any { it.name == product.category }) data.categories
                else
                    data.categories + Category(product.category, product.icon, kind = product.kind),
            brands = data.brands + listOf(product.brand).filter(String::isNotBlank),
            sources = data.sources + listOfNotNull(batch?.source).filter(String::isNotBlank),
            tags = data.tags + tags,
        )

    fun acquire(data: Inventory, product: Product, batch: Batch, template: Piece): Inventory {
        require(batch.productId == product.id) { "批次商品不匹配" }
        require(data.batches.none { it.id == batch.id }) { "批次已存在" }
        val existing = data.products.find { it.id == product.id }
        require(existing == null || existing == product) { "复用商品请先保存商品资料修改" }
        val tags = normalizeTags(template.tags)
        val pieces =
            splitCost(batch.totalCents, batch.quantity).map { cost ->
                template.copy(
                    id = newId(),
                    batchId = batch.id,
                    costCents = cost,
                    tags = tags,
                    history = listOf(history("入库 · ${template.status.label}")),
                )
            }
        return catalogs(data, product, batch, tags)
            .copy(
                products = if (existing == null) data.products + product else data.products,
                batches = data.batches + batch,
                pieces = data.pieces + pieces,
            )
            .also(::validate)
    }

    fun editProduct(data: Inventory, product: Product): Inventory {
        require(data.products.any { it.id == product.id }) { "商品不存在" }
        return catalogs(data, product)
            .copy(products = data.products.map { if (it.id == product.id) product else it })
            .also(::validate)
    }

    fun editBatch(data: Inventory, batch: Batch): Inventory {
        val old = data.batch(batch.id)
        require(old.productId == batch.productId) { "不能更换批次所属商品" }
        val units = data.units(batch.id).toMutableList()
        val change = batch.quantity - old.quantity
        if (change < 0) {
            val removable =
                units.filter { it.status == Status.STOCK }.takeLast(-change).map { it.id }.toSet()
            require(removable.size == -change) { "不能减少已启用或退出的记录" }
            units.removeAll { it.id in removable }
        } else if (change > 0) {
            require(batch.quantity <= MAX_QUANTITY) { "数量过大" }
            repeat(change) {
                units +=
                    Piece(
                        batchId = batch.id,
                        costCents = null,
                        tags = units.firstOrNull()?.tags.orEmpty(),
                        history = listOf(history("数量纠错新增")),
                    )
            }
        }
        val recalculate = old.quantity != batch.quantity || old.totalCents != batch.totalCents
        val costs = splitCost(batch.totalCents, batch.quantity)
        val revised =
            units.mapIndexed { i, u ->
                u.copy(
                    costCents = if (recalculate) costs[i] else u.costCents,
                    history = u.history + history("编辑批次"),
                )
            }
        return catalogs(data, data.product(batch.productId), batch)
            .copy(
                batches = data.batches.map { if (it.id == batch.id) batch else it },
                pieces = data.pieces.filterNot { it.batchId == batch.id } + revised,
            )
            .also(::validate)
    }

    fun editPieces(data: Inventory, changes: List<Piece>, description: String): Inventory {
        require(changes.isNotEmpty()) { "请选择物品" }
        require(changes.map { it.id }.distinct().size == changes.size) { "重复选择" }
        val indexed = data.pieces.associateBy { it.id }
        changes.forEach { u ->
            val old = indexed[u.id] ?: error("物品不存在")
            require(old.batchId == u.batchId && old.costCents == u.costCents) { "请在批次中修改成本" }
        }
        val updated =
            changes.associate { u ->
                u.id to
                    u.copy(
                        tags = normalizeTags(u.tags),
                        history =
                            indexed.getValue(u.id).history +
                                history(
                                    "$description · ${indexed.getValue(u.id).lifecycleText()} → ${u.lifecycleText()}"
                                ),
                    )
            }
        return data
            .copy(
                pieces = data.pieces.map { updated[it.id] ?: it },
                tags = data.tags + updated.values.flatMap { it.tags },
            )
            .also(::validate)
    }

    fun transition(
        data: Inventory,
        batchId: String,
        ids: Set<String>,
        status: Status,
        date: String?,
        reason: ExitReason? = null,
        activated: String? = null,
    ): Inventory {
        val chosen = data.units(batchId).filter { it.id in ids }
        require(chosen.size == ids.size && chosen.isNotEmpty()) { "请选择同一批次中的有效物品" }
        require(status != Status.STOCK) { "恢复库存请使用编辑记录" }
        chosen.forEach {
            require(
                it.status != Status.OUT && (status != Status.ACTIVE || it.status == Status.STOCK)
            ) {
                "物品状态已变化，请重新选择"
            }
        }
        return editPieces(
            data,
            chosen.map { u ->
                when (status) {
                    Status.ACTIVE -> u.copy(status = status, activated = date)
                    Status.OUT ->
                        u.copy(
                            status = status,
                            activated = u.activated ?: activated,
                            exited = date,
                            reason = reason,
                        )
                    else -> u
                }
            },
            if (status == Status.ACTIVE) "启用" else reason?.label ?: "退出",
        )
    }

    fun deleteProduct(data: Inventory, id: String): Inventory {
        val batches = data.batches.filter { it.productId == id }.map { it.id }.toSet()
        return data
            .copy(
                products = data.products.filterNot { it.id == id },
                batches = data.batches.filterNot { it.id in batches },
                pieces = data.pieces.filterNot { it.batchId in batches },
            )
            .also(::validate)
    }

    private fun Piece.lifecycleText() =
        "${status.label}${reason?.let { "/${it.label}" }.orEmpty()}（启用 ${displayDate(activated)}，退出 ${displayDate(exited)}）"

    fun history(description: String) = History(java.time.Instant.now().toString(), description)
}
