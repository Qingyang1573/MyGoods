package com.mygoods.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

fun Inventory.matching(filter: Filter): List<Piece> {
    val batchesById = batches.associateBy { it.id }
    val productsById = products.associateBy { it.id }
    return pieces.filter { u ->
        val b = batchesById.getValue(u.batchId)
        val p = productsById.getValue(b.productId)
        (filter.category == "全部类别" || p.category == filter.category) &&
            (filter.brand.isBlank() || p.brand == filter.brand) &&
            (filter.tags.isEmpty() ||
                if (filter.matchAll) u.tags.containsAll(filter.tags)
                else u.tags.any { it in filter.tags }) &&
            (filter.query.isBlank() ||
                listOf(p.name, p.brand, p.category, b.source, b.note, u.note, u.tags.joinToString())
                    .any { it.contains(filter.query.trim(), ignoreCase = true) })
    }
}

fun Inventory.chooseCategory(filter: Filter, category: String): Filter =
    filter.copy(
        category = category,
        brand =
            filter.brand
                .takeIf { brand ->
                    category == "全部类别" ||
                        products.any { it.category == category && it.brand == brand }
                }
                .orEmpty(),
    )

fun Inventory.brandsIn(category: String): List<String> =
    if (category == "全部类别") brands.sorted()
    else
        products
            .filter { it.category == category }
            .map { it.brand }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()

data class Totals(
    val count: Int,
    val knownCount: Int,
    val cents: Long,
    val units: Map<String, Int>,
) {
    val unknownCount
        get() = count - knownCount

    val average: Double?
        get() = if (knownCount == 0) null else cents.toDouble() / knownCount
}

fun Inventory.totals(units: List<Piece>): Totals =
    Totals(
        units.size,
        units.count { it.costCents != null },
        units.sumOf { it.costCents ?: 0 },
        units.groupingBy { productOf(it).unit }.eachCount(),
    )

data class HoldingGroup(val name: String, val totals: Totals, val productCount: Int)

data class Holdings(
    val total: Totals,
    val stock: Totals,
    val active: Totals,
    val groups: List<HoldingGroup>,
)

fun Inventory.holdings(filter: Filter): Holdings {
    val held = matching(filter).filter { it.status != Status.OUT }
    val groups =
        held
            .groupBy {
                val p = productOf(it)
                if (filter.category == "全部类别") p.category else p.brand.ifBlank { "无品牌" }
            }
            .map { (name, units) ->
                HoldingGroup(name, totals(units), units.map { productOf(it).id }.distinct().size)
            }
            .sortedByDescending { it.totals.cents }
    return Holdings(
        totals(held),
        totals(held.filter { it.status == Status.STOCK }),
        totals(held.filter { it.status == Status.ACTIVE }),
        groups,
    )
}

data class Period(val start: LocalDate, val end: LocalDate) {
    init {
        require(start <= end) { "结束日期不能早于开始日期" }
    }

    fun contains(value: String?) = value != null && parseDate(value) in start..end

    companion object {
        fun month(today: LocalDate) = Period(today.withDayOfMonth(1), today)

        fun quarter(today: LocalDate) =
            Period(today.withMonth((today.monthValue - 1) / 3 * 3 + 1).withDayOfMonth(1), today)

        fun year(today: LocalDate) = Period(today.withDayOfYear(1), today)
    }
}

data class Flow(
    val incoming: Totals,
    val consumed: Totals,
    val incomingProducts: Int,
    val otherExits: Map<ExitReason, Totals>,
    val unknownAcquired: Int,
    val unknownConsumed: Int,
    val averageDays: Double?,
    val durationSamples: Int,
    val incomingCategories: Map<String, Totals>,
    val consumedCategories: Map<String, Totals>,
    val priceBands: Map<String, Int>,
)

fun Inventory.flow(filter: Filter, period: Period): Flow {
    val all = matching(filter)
    val incoming = all.filter { period.contains(batch(it.batchId).acquired) }
    val used = all.filter { it.reason == ExitReason.USED && period.contains(it.exited) }
    val duration =
        used.mapNotNull { u ->
            u.activated?.let { ChronoUnit.DAYS.between(parseDate(it), parseDate(u.exited!!)) }
        }
    fun categoryTotals(units: List<Piece>) =
        units.groupBy { productOf(it).category }.mapValues { totals(it.value) }
    val bands =
        linkedMapOf(
            "免费" to 0,
            "0–20 元" to 0,
            "20–50 元" to 0,
            "50–100 元" to 0,
            "100 元以上" to 0,
            "未记价" to 0,
        )
    incoming.forEach { u ->
        val key =
            when (u.costCents) {
                null -> "未记价"
                0L -> "免费"
                in 1..1999 -> "0–20 元"
                in 2000..4999 -> "20–50 元"
                in 5000..9999 -> "50–100 元"
                else -> "100 元以上"
            }
        bands[key] = bands.getValue(key) + 1
    }
    return Flow(
        totals(incoming),
        totals(used),
        incoming.map { productOf(it).id }.distinct().size,
        all.filter {
                it.status == Status.OUT &&
                    it.reason != ExitReason.USED &&
                    period.contains(it.exited)
            }
            .groupBy { it.reason!! }
            .mapValues { totals(it.value) },
        all.count { batch(it.batchId).acquired == null },
        all.count { it.reason == ExitReason.USED && it.exited == null },
        duration.takeIf { it.isNotEmpty() }?.average(),
        duration.size,
        categoryTotals(incoming),
        categoryTotals(used),
        bands,
    )
}

data class Trend(
    val month: YearMonth,
    val incoming: Map<String, Int>,
    val consumed: Map<String, Int>,
)

fun Inventory.trend(filter: Filter, period: Period): List<Trend> {
    val months =
        ChronoUnit.MONTHS.between(YearMonth.from(period.start), YearMonth.from(period.end)) + 1
    require(months <= 1200) { "趋势区间不能超过 100 年" }
    val all = matching(filter)
    return (0 until months).map { offset ->
        val month = YearMonth.from(period.start).plusMonths(offset)
        fun counts(units: List<Piece>) = units.groupingBy { productOf(it).unit }.eachCount()
        Trend(
            month,
            counts(
                all.filter {
                    val date = batch(it.batchId).acquired
                    period.contains(date) && date!!.startsWith(month.toString())
                }
            ),
            counts(
                all.filter {
                    it.reason == ExitReason.USED &&
                        period.contains(it.exited) &&
                        it.exited!!.startsWith(month.toString())
                }
            ),
        )
    }
}

data class Restock(
    val category: String,
    val period: Period,
    val stock: Totals,
    val active: Totals,
    val incoming: Totals,
    val consumed: Totals,
    val monthly: Double?,
    val months: Double?,
    val unavailable: String?,
)

fun Inventory.restock(category: String, filter: Filter, today: LocalDate): Restock {
    val start = today.withDayOfMonth(1).minusMonths(3)
    val end = today.withDayOfMonth(1).minusDays(1)
    val period = Period(start, end)
    val all =
        matching(filter.copy(category = category)).filter { productOf(it).kind == Kind.CONSUMABLE }
    val stock = totals(all.filter { it.status == Status.STOCK })
    val active = totals(all.filter { it.status == Status.ACTIVE })
    val used = totals(all.filter { it.reason == ExitReason.USED && period.contains(it.exited) })
    val incoming = totals(all.filter { period.contains(batch(it.batchId).acquired) })
    val reason =
        when {
            preferences.recordingSince == null || parseDate(preferences.recordingSince) > start ->
                "需完整记录最近 3 个自然月"
            all.filter { it.status != Status.OUT || period.contains(it.exited) }
                .map { productOf(it).unit }
                .distinct()
                .size != 1 -> "单位不一致，无法合并估算"
            used.count == 0 -> "最近 3 个完整月尚无用完记录"
            else -> null
        }
    val monthly = if (reason == null) used.count / 3.0 else null
    return Restock(
        category,
        period,
        stock,
        active,
        incoming,
        used,
        monthly,
        monthly?.let { stock.count / it },
        reason,
    )
}
