package com.mygoods.core

import java.time.LocalDate
import kotlin.test.*
import org.junit.Test

class DailyHoldingCostTest {
    private val today = LocalDate.of(2026, 11, 30)

    private fun piece(
        cost: Long? = 1000L,
        start: String? = "2026-11-21",
        status: Status = Status.ACTIVE,
        exit: String? = null,
    ) =
        Piece(
            batchId = "batch",
            costCents = cost,
            activated = start,
            status = status,
            exited = exit,
        )

    @Test
    fun `inclusive days and retired rate frozen at exit regardless of reason`() {
        val active = piece()
        assertEquals(10L, active.dailyHoldingCost(today).days)
        assertEquals(100.0, active.dailyHoldingCost(today).centsPerDay)
        assertEquals(1000.0, piece(start = today.toString()).dailyHoldingCost(today).centsPerDay)
        for (reason in ExitReason.entries) {
            val retired = piece(status = Status.OUT, exit = "2026-11-25").copy(reason = reason)
            assertEquals(5L, retired.dailyHoldingCost(today).days)
            assertEquals(200.0, retired.dailyHoldingCost(today).centsPerDay)
            assertEquals(
                retired.dailyHoldingCost(today),
                retired.dailyHoldingCost(today.plusYears(1)),
            )
        }
        assertEquals(1000.0 / 11, active.dailyHoldingCost(today.plusDays(1)).centsPerDay)
        assertEquals(
            3L,
            piece(start = "2024-02-28", status = Status.OUT, exit = "2024-03-01")
                .dailyHoldingCost(today)
                .days,
        )
    }

    @Test
    fun `unknown and invalid data excluded but free price retained`() {
        assertEquals(
            DailyCostUnavailable.NOT_STARTED,
            piece(status = Status.STOCK).dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.UNKNOWN_PRICE,
            piece(cost = null).dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.UNKNOWN_START,
            piece(start = null).dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.UNKNOWN_EXIT,
            piece(status = Status.OUT).dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.INVALID_DATES,
            piece(start = "2026-12-01").dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.INVALID_DATES,
            piece(start = "2026-11").dailyHoldingCost(today).unavailable,
        )
        assertEquals(
            DailyCostUnavailable.INVALID_DATES,
            piece(status = Status.OUT, exit = "2026-11-01").dailyHoldingCost(today).unavailable,
        )
        assertEquals(0.0, piece(cost = 0).dailyHoldingCost(today).centsPerDay)
        assertNull(dailyHoldingCost(emptyList(), today).centsPerDay)
    }

    @Test
    fun `aggregate sums unrounded rates once per piece with explicit exclusions`() {
        val first = piece(cost = 100, start = "2026-11-28")
        val summary =
            dailyHoldingCost(
                listOf(
                    first,
                    first,
                    piece(),
                    piece(cost = 0),
                    piece(cost = null),
                    piece(start = null),
                    piece(status = Status.STOCK),
                ),
                today,
            )
        assertEquals(100.0 / 3 + 100.0, summary.centsPerDay)
        assertEquals(3, summary.sampleCount)
        assertEquals(2, summary.excludedCount)
        assertEquals(1, summary.notStartedCount)
    }

    @Test
    fun `filtered daily rates recalculate after batch cost and lifecycle correction`() {
        val product = Product(name = "测试皂", category = "手工皂")
        val batch =
            Batch(productId = product.id, quantity = 2, totalCents = 2000, acquired = "2026-11-01")
        var data =
            Rules.acquire(Inventory(), product, batch, Piece(batchId = batch.id, costCents = null))
        data =
            Rules.transition(
                data,
                batch.id,
                data.pieces.map { it.id }.toSet(),
                Status.ACTIVE,
                "2026-11-21",
            )
        val first = data.pieces.first()
        data = Rules.editPieces(data, listOf(first.copy(tags = setOf("干皮"))), "补充标签")
        val filter = Filter(tags = setOf("干皮"))
        assertEquals(100.0, dailyHoldingCost(data.matching(filter), today).centsPerDay)
        data = Rules.editBatch(data, data.batches.single().copy(totalCents = 4000))
        assertEquals(200.0, dailyHoldingCost(data.matching(filter), today).centsPerDay)
        data =
            Rules.editPieces(
                data,
                listOf(data.pieces.first().copy(activated = "2026-11-26")),
                "纠正日期",
            )
        assertEquals(400.0, dailyHoldingCost(data.matching(filter), today).centsPerDay)
    }
}
