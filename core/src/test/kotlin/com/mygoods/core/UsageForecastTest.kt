package com.mygoods.core

import java.time.LocalDate
import kotlin.test.*
import org.junit.Test

class UsageForecastTest {
    // Rules reject future dates, so tests follow the real calendar.
    private val today = LocalDate.now()
    private val soapFilter = Filter(category = "手工皂")

    private fun inventory(
        quantity: Int = 3,
        size: Measurement? = Measurement("100", MeasurementUnit.GRAM),
        category: String = "手工皂",
        start: Inventory = Inventory(),
    ): Inventory {
        val product = Product(name = "皂${newId().take(6)}", category = category, measurement = size)
        val batch =
            Batch(
                productId = product.id,
                quantity = quantity,
                acquired = today.minusYears(10).toString(),
            )
        return Rules.acquire(start, product, batch, Piece(batchId = batch.id, costCents = null))
    }

    private val plan = UsagePlan(listOf(UsageItem("洗澡", "2"), UsageItem("洗脸", "0.5", times = 2)))

    @Test
    fun `daily usage combines amount times and interval`() {
        assertEquals(3.0, plan.daily)
        assertEquals(1.0, UsageItem("洗澡", "2", everyDays = 2).daily)
        assertNull(UsageItem("洗澡", "", everyDays = 2).daily)
        assertNull(UsageItem("洗澡", "0").daily)
        assertNull(UsageItem("洗澡", "1", everyDays = 0).daily)
        assertNull(UsageItem("洗澡", "abc").daily)
        assertEquals(0.0, UsagePlan(listOf(UsageItem("洗澡", ""))).daily)
    }

    @Test
    fun `stock runs out on the last day the average usage still fits`() {
        val forecast = inventory().usageForecast(soapFilter, plan, today)
        assertEquals(300.0, forecast.remaining)
        assertEquals(100L, forecast.days)
        assertEquals(today.plusDays(99), forecast.date)
        assertEquals(3, forecast.stockCount)
        assertEquals(100.0, forecast.averagePiece)
        // 3 × 100.5 g at 3 g a day leaves 1.5 g on day 101, so the date covers that last partial
        // day.
        val partial =
            inventory(size = Measurement("100.5", MeasurementUnit.GRAM))
                .usageForecast(soapFilter, plan, today)
        assertEquals(101L, partial.days)
        assertEquals(today.plusDays(100), partial.date)
    }

    @Test
    fun `in use pieces deduct usage since activation shared across parallel pieces`() {
        var data = inventory()
        val ids = data.pieces.map { it.id }
        data =
            Rules.transition(
                data,
                data.batches.single().id,
                ids.take(2).toSet(),
                Status.ACTIVE,
                today.minusDays(10).toString(),
            )
        val deduct = data.usageForecast(soapFilter, plan, today)
        // Two pieces share 3 g a day for 10 days: 15 g each.
        assertEquals(300.0 - 30.0, deduct.remaining)
        assertEquals(2, deduct.activeCount)
        assertEquals(90L, deduct.days)
        val full = data.usageForecast(soapFilter, plan.copy(active = ActiveEstimate.FULL), today)
        assertEquals(300.0, full.remaining)
        data =
            Rules.editPieces(
                data,
                listOf(data.pieces.first().copy(activated = today.minusYears(5).toString())),
                "旧皂",
            )
        val clamped = data.usageForecast(soapFilter, plan, today)
        assertEquals(200.0 - 15.0, clamped.remaining)
        data = Rules.editPieces(data, listOf(data.pieces.first().copy(activated = null)), "未知")
        val unknown = data.usageForecast(soapFilter, plan, today)
        assertEquals(1, unknown.unknownActivation)
        assertEquals(300.0 - 15.0, unknown.remaining)
    }

    @Test
    fun `units convert and other dimensions or missing sizes are reported`() {
        var data = inventory(quantity = 2, size = Measurement("0.25", MeasurementUnit.KILOGRAM))
        data =
            inventory(
                quantity = 1,
                size = Measurement("500", MeasurementUnit.MILLIGRAM),
                start = data,
            )
        data = inventory(quantity = 1, size = Measurement("1", MeasurementUnit.LITER), start = data)
        data = inventory(quantity = 4, size = null, start = data)
        data = inventory(quantity = 5, category = "洗护", start = data)
        val weight = data.usageForecast(soapFilter, plan, today)
        assertEquals(Dimension.WEIGHT, weight.dimension)
        assertEquals(500.5, weight.remaining, 1e-9)
        assertEquals(3, weight.counted)
        assertEquals(1, weight.otherDimension)
        assertEquals(4, weight.missingSize)
        val volume = data.usageForecast(soapFilter, plan.copy(dimension = Dimension.VOLUME), today)
        assertEquals(1000.0, volume.remaining)
        assertEquals(3, volume.otherDimension)
    }

    @Test
    fun `empty usage stock or far horizon have no date`() {
        val data = inventory()
        assertNull(data.usageForecast(soapFilter, UsagePlan(emptyList()), today).date)
        val none = data.usageForecast(Filter(category = "文具"), plan, today)
        assertEquals(0L, none.days)
        assertEquals(today, none.date)
        assertEquals(0, none.counted)
        val far =
            data.usageForecast(soapFilter, UsagePlan(listOf(UsageItem("偶尔", "0.0001", 30))), today)
        assertTrue(far.tooFar)
        assertNull(far.date)
    }

    @Test
    fun `plan round trips and corrupt text falls back to defaults`() {
        val custom = plan.copy(active = ActiveEstimate.FULL, dimension = Dimension.VOLUME)
        assertEquals(custom, UsagePlan.decode(UsagePlan.encode(custom)))
        assertEquals(UsagePlan(), UsagePlan.decode("not json"))
        assertEquals(UsagePlan(), UsagePlan.decode(null))
    }
}
