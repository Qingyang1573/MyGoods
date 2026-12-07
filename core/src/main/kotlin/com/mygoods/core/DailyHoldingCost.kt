package com.mygoods.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DailyCostUnavailable(val label: String) {
    NOT_STARTED("尚未启用"),
    UNKNOWN_PRICE("价格未知"),
    UNKNOWN_START("启用日未知"),
    UNKNOWN_EXIT("退出日未知"),
    INVALID_DATES("日期需核对"),
}

data class PieceDailyCost(
    val centsPerDay: Double? = null,
    val days: Long? = null,
    val unavailable: DailyCostUnavailable? = null,
)

/** Inclusive calendar days: same-day use is one day. Retired items freeze at their exit date. */
fun Piece.dailyHoldingCost(today: LocalDate): PieceDailyCost {
    fun unavailable(reason: DailyCostUnavailable) = PieceDailyCost(unavailable = reason)
    if (status == Status.STOCK) return unavailable(DailyCostUnavailable.NOT_STARTED)
    val cost = costCents ?: return unavailable(DailyCostUnavailable.UNKNOWN_PRICE)
    val start = activated ?: return unavailable(DailyCostUnavailable.UNKNOWN_START)
    val end =
        if (status == Status.OUT) exited ?: return unavailable(DailyCostUnavailable.UNKNOWN_EXIT)
        else today.toString()
    val dates =
        runCatching { parseDate(start) to parseDate(end) }.getOrNull()
            ?: return unavailable(DailyCostUnavailable.INVALID_DATES)
    if (dates.first > dates.second || dates.second > today)
        return unavailable(DailyCostUnavailable.INVALID_DATES)
    val days = ChronoUnit.DAYS.between(dates.first, dates.second) + 1
    return PieceDailyCost(centsPerDay = cost.toDouble() / days, days = days)
}

data class DailyHoldingCost(
    val centsPerDay: Double?,
    val sampleCount: Int,
    val notStartedCount: Int,
    val exclusions: Map<DailyCostUnavailable, Int>,
) {
    val excludedCount
        get() = exclusions.values.sum()
}

/** Sum per-piece amortized rates, never divide total cost by mismatched lifetimes. */
fun dailyHoldingCost(pieces: List<Piece>, today: LocalDate): DailyHoldingCost {
    val results = pieces.distinctBy { it.id }.map { it.dailyHoldingCost(today) }
    val known = results.mapNotNull { it.centsPerDay }
    return DailyHoldingCost(
        centsPerDay = known.takeIf { it.isNotEmpty() }?.sum(),
        sampleCount = known.size,
        notStartedCount = results.count { it.unavailable == DailyCostUnavailable.NOT_STARTED },
        exclusions =
            results
                .mapNotNull { it.unavailable }
                .filter { it != DailyCostUnavailable.NOT_STARTED }
                .groupingBy { it }
                .eachCount(),
    )
}
