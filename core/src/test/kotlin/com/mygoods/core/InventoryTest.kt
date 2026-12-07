package com.mygoods.core

import java.time.LocalDate
import kotlin.test.*
import org.junit.Test

class InventoryTest {
    private val today = LocalDate.of(2026, 11, 30)
    private val soap =
        Product(name = "燕麦羊奶皂", category = "手工皂", brand = "山间作", unit = "块", icon = "soap")

    private fun acquire(
        data: Inventory = Inventory(),
        product: Product = soap,
        count: Int = 6,
        price: Long? = 12000,
        date: String? = "2026-08-10",
        produced: String? = "2026-08",
        tags: Set<String> = setOf("燕麦", "适合干皮", "质地坚硬"),
    ): Inventory {
        val batch =
            Batch(
                productId = product.id,
                quantity = count,
                totalCents = price,
                acquired = date,
                produced = produced,
            )
        return Rules.acquire(
            data,
            product,
            batch,
            Piece(batchId = batch.id, costCents = null, tags = tags),
        )
    }

    @Test
    fun `optional single item size survives restock backup and clearing`() {
        val legacy = InventoryFormat.decode("""{"products":[{"id":"old","name":"旧物"}]}""")
        assertNull(legacy.product("old").measurement)
        val unit = MeasurementUnit.LITER
        assertNull(Measurement(" ", unit).normalized())
        val size = assertNotNull(Measurement(" .7500 ", unit).normalized())
        assertEquals("0.75 L", size.display)
        val product = soap.copy(measurement = size)
        val twice = acquire(data = acquire(product = product), product = product)
        val restored = InventoryFormat.decode(InventoryFormat.encode(twice))
        assertTrue(restored.pieces.all { restored.productOf(it).measurement == size })
        val cleared = Rules.editProduct(restored, product.copy(measurement = null))
        assertNull(cleared.product(product.id).measurement)
        assertEquals(restored.pieces, cleared.pieces)
        for (raw in listOf("0", "-2", ".", "1,5", "1e3", "250 mL")) {
            val invalid = Measurement(raw, unit)
            assertFailsWith<IllegalArgumentException> { invalid.normalized() }
            assertFailsWith<IllegalArgumentException> {
                Rules.editProduct(restored, product.copy(measurement = invalid))
            }
        }
    }

    @Test
    fun `legacy photos remain visible and switching to an icon keeps the photo`() {
        val legacy =
            InventoryFormat.json.decodeFromString<Product>(
                """{"id":"legacy","name":"旧物","icon":"soap","photo":"sample.jpg"}"""
            )
        assertEquals("sample.jpg", legacy.displayedPhoto)
        val updated = legacy.withIcon("soap_round")
        val saved = InventoryFormat.decode(InventoryFormat.encode(acquire(product = updated)))
        assertEquals(updated, saved.products.single())
        assertNull(updated.displayedPhoto)
        assertEquals("sample.jpg", updated.copy(preferIcon = false).displayedPhoto)
    }

    @Test
    fun `acceptance lifecycle including partial use gift and repurchase`() {
        var data = acquire()
        val batch = data.batches.single()
        val ids = data.pieces.map { it.id }
        assertEquals(6, data.holdings(Filter()).stock.count)
        assertEquals(12000L, data.holdings(Filter()).total.cents)
        data = Rules.transition(data, batch.id, ids.take(2).toSet(), Status.ACTIVE, "2026-09-01")
        assertEquals(4, data.holdings(Filter()).stock.count)
        assertEquals(2, data.holdings(Filter()).active.count)
        data =
            Rules.transition(
                data,
                batch.id,
                setOf(ids[0]),
                Status.OUT,
                "2026-10-01",
                ExitReason.USED,
            )
        assertEquals(
            1,
            data.flow(Filter(), Period.month(LocalDate.of(2026, 10, 31))).consumed.count,
        )
        assertEquals(
            2000L,
            data.flow(Filter(), Period.month(LocalDate.of(2026, 10, 31))).consumed.cents,
        )
        data =
            Rules.transition(
                data,
                batch.id,
                setOf(ids[2]),
                Status.OUT,
                "2026-10-02",
                ExitReason.GIFTED,
            )
        assertEquals(1, data.flow(Filter(), Period.year(today)).consumed.count)
        data = acquire(data, count = 3, price = 7500, date = "2026-11-01", produced = null)
        assertEquals(6, data.holdings(Filter()).stock.count)
        assertEquals(7, data.holdings(Filter()).total.count)
        assertNull(data.batches.last().produced)
        assertEquals(15500L, data.holdings(Filter()).total.cents)
    }

    @Test
    fun `cost splits conserve cents and distinguish missing from zero`() {
        for (count in 1..100) for (total in listOf(0L, 1, 2, 100, 10001)) {
            val split = Rules.splitCost(total, count).map { it!! }
            assertEquals(total, split.sum())
            assertTrue(split.max() - split.min() <= 1)
        }
        assertTrue(Rules.splitCost(null, 3).all { it == null })
        assertEquals(1234L, parseMoney("12.34"))
        assertNull(parseMoney(""))
        assertEquals(0L, parseMoney("0"))
        assertFailsWith<IllegalArgumentException> { parseMoney("1.001") }
        assertFailsWith<IllegalArgumentException> { parseMoney("-1") }
    }

    @Test
    fun `tag filters deduplicate and modify selected scope only`() {
        var data = acquire()
        val first = data.pieces.first()
        data = Rules.editPieces(data, listOf(first.copy(tags = first.tags + "容易出胶")), "补充标签")
        assertEquals(1, data.matching(Filter(tags = setOf("适合干皮", "容易出胶"))).size)
        assertEquals(6, data.matching(Filter(tags = setOf("适合干皮", "容易出胶"), matchAll = false)).size)
        data = data.saveCatalog(Catalog.TAG, "容易出胶", "适合干皮")
        assertFalse("容易出胶" in data.tags)
        assertEquals(6, data.matching(Filter(tags = setOf("适合干皮"))).size)
        data = data.removeCatalog(Catalog.TAG, "适合干皮")
        assertEquals(6, data.pieces.size)
        assertTrue(data.pieces.none { "适合干皮" in it.tags })
    }

    @Test
    fun `batch editing protects active records and other batches`() {
        var data = acquire()
        val firstBatch = data.batches.first()
        data =
            Rules.transition(
                data,
                firstBatch.id,
                data.pieces.take(2).map { it.id }.toSet(),
                Status.ACTIVE,
                "2026-09-01",
            )
        data = acquire(data, count = 3, price = 7500)
        val secondBatch = data.batches.last()
        val untouched = data.units(secondBatch.id)
        assertFailsWith<IllegalArgumentException> {
            Rules.editBatch(data, firstBatch.copy(quantity = 1))
        }
        data = Rules.editBatch(data, firstBatch.copy(quantity = 2, totalCents = 10001))
        assertEquals(2, data.units(firstBatch.id).size)
        assertEquals(10001L, data.units(firstBatch.id).sumOf { it.costCents!! })
        assertEquals(untouched, data.units(secondBatch.id))
        data = Rules.editBatch(data, data.batch(firstBatch.id).copy(quantity = 4))
        assertEquals(2, data.units(firstBatch.id).count { it.status == Status.STOCK })
    }

    @Test
    fun `date precision and all chronology validations`() {
        assertEquals(
            "2026-08",
            InventoryFormat.decode(InventoryFormat.encode(acquire())).batches.single().produced,
        )
        val data = acquire()
        val unit = data.pieces.first()
        val batch = data.batches.single()
        assertFailsWith<IllegalArgumentException> {
            Rules.editBatch(data, batch.copy(produced = "2026-08-11"))
        }
        assertFailsWith<IllegalArgumentException> {
            Rules.transition(data, batch.id, setOf(unit.id), Status.ACTIVE, "2026-08-09")
        }
        assertFailsWith<IllegalArgumentException> {
            Rules.transition(
                data,
                batch.id,
                setOf(unit.id),
                Status.OUT,
                "2026-08-10",
                ExitReason.USED,
                "2026-08-11",
            )
        }
        assertEquals(
            listOf("2026-08", "2026-08-02", "2026-09", null),
            listOf(null, "2026-08-02", "2026-09", "2026-08").sortedBy(::productionKey),
        )
        val unknown = acquire(date = null, produced = null)
        assertEquals(6, unknown.flow(Filter(), Period.year(today)).unknownAcquired)
    }

    @Test
    fun `durables retire and cannot silently reclassify consumed history`() {
        val data = acquire()
        val batch = data.batches.single()
        val used =
            Rules.transition(
                data,
                batch.id,
                setOf(data.pieces.first().id),
                Status.OUT,
                "2026-10-01",
                ExitReason.USED,
            )
        assertFailsWith<IllegalArgumentException> {
            Rules.editProduct(used, soap.copy(kind = Kind.DURABLE))
        }
        val durable = Rules.editProduct(data, soap.copy(kind = Kind.DURABLE))
        assertFailsWith<IllegalArgumentException> {
            Rules.transition(
                durable,
                batch.id,
                setOf(data.pieces.first().id),
                Status.OUT,
                "2026-10-01",
                ExitReason.USED,
            )
        }
        val retired =
            Rules.transition(
                durable,
                batch.id,
                setOf(data.pieces.first().id),
                Status.OUT,
                "2026-10-01",
                ExitReason.RETIRED,
            )
        assertEquals(0, retired.flow(Filter(), Period.year(today)).consumed.count)
    }

    @Test
    fun `holdings use weighted known prices and exclude exited units`() {
        var data = acquire(count = 2, price = 10000)
        data = acquire(data, count = 1, price = 0)
        data = acquire(data, count = 2, price = null)
        val totals = data.holdings(Filter()).total
        assertEquals(5, totals.count)
        assertEquals(3, totals.knownCount)
        assertEquals(10000.0 / 3, totals.average)
        assertEquals(1, data.holdings(Filter(category = "手工皂")).groups.size)
        assertEquals("山间作", data.holdings(Filter(category = "手工皂")).groups.single().name)
        assertEquals("手工皂", data.holdings(Filter()).groups.single().name)
        assertNull(Inventory().holdings(Filter()).total.average)
    }

    @Test
    fun `restock counts zero months excludes current month and gifts`() {
        var data = acquire(count = 9).copy(preferences = Preferences(recordingSince = "2026-08-01"))
        val batch = data.batches.single()
        val ids = data.pieces.map { it.id }
        data =
            Rules.transition(
                data,
                batch.id,
                ids.take(3).toSet(),
                Status.OUT,
                "2026-09-15",
                ExitReason.USED,
            )
        data =
            Rules.transition(
                data,
                batch.id,
                setOf(ids[3]),
                Status.OUT,
                "2026-11-15",
                ExitReason.USED,
            )
        data =
            Rules.transition(
                data,
                batch.id,
                setOf(ids[4]),
                Status.OUT,
                "2026-10-15",
                ExitReason.GIFTED,
            )
        val restock = data.restock("手工皂", Filter(), today)
        assertEquals(1.0, restock.monthly)
        assertEquals(4.0, restock.months)
        assertEquals(3, restock.consumed.count)
        assertNotNull(
            data
                .copy(preferences = Preferences(recordingSince = "2026-08-02"))
                .restock("手工皂", Filter(), today)
                .unavailable
        )
        data = acquire(data, product = soap.copy(id = newId(), unit = "瓶"), count = 1)
        assertNull(data.restock("手工皂", Filter(), today).months)
    }

    @Test
    fun `catalog merges preserve dates costs and compatible brand filters`() {
        val data = acquire()
        val renamed = data.saveCatalog(Catalog.CATEGORY, "手工皂", "洗护")
        assertEquals(data.pieces, renamed.pieces)
        assertEquals(data.batches, renamed.batches)
        assertEquals("洗护", renamed.products.single().category)
        assertEquals("山间作", data.chooseCategory(Filter(brand = "山间作"), "手工皂").brand)
        assertEquals("", data.chooseCategory(Filter(brand = "山间作"), "电子").brand)
        assertFailsWith<IllegalArgumentException> { data.removeCatalog(Catalog.BRAND, "山间作") }
    }

    @Test
    fun `backup format rejects dangling records tampered costs and future schemas`() {
        val data = acquire()
        assertEquals(data, InventoryFormat.decode(InventoryFormat.encode(data)))
        assertFailsWith<IllegalArgumentException> { Rules.validate(data.copy(version = 2)) }
        assertFailsWith<IllegalArgumentException> {
            Rules.validate(data.copy(batches = emptyList()))
        }
        assertFailsWith<IllegalArgumentException> {
            Rules.validate(data.copy(pieces = data.pieces.map { it.copy(costCents = 0) }))
        }
        assertFailsWith<IllegalArgumentException> {
            Rules.validate(data.copy(products = listOf(soap.copy(photo = "../escape.jpg"))))
        }
    }

    @Test
    fun `period statistics price bands and durations are exact`() {
        var data = acquire(count = 3, price = 10000)
        val batch = data.batches.single()
        val id = data.pieces.first().id
        data = Rules.transition(data, batch.id, setOf(id), Status.ACTIVE, "2026-09-01")
        data =
            Rules.transition(data, batch.id, setOf(id), Status.OUT, "2026-09-11", ExitReason.USED)
        val september =
            data.flow(Filter(), Period(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30)))
        assertEquals(0, september.incoming.count)
        assertEquals(3334L, september.consumed.cents)
        assertEquals(10.0, september.averageDays)
        assertEquals(1, september.durationSamples)
        val august =
            data.flow(Filter(), Period(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31)))
        assertEquals(3, august.priceBands["20–50 元"])
        val trend =
            data.trend(Filter(), Period(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 31)))
        assertEquals(3, trend.size)
        assertEquals(3, trend[0].incoming["块"])
        assertEquals(1, trend[1].consumed["块"])
        assertTrue(trend[2].consumed.isEmpty())
    }

    @Test
    fun `unknown active and exit dates remain unknown across round trip`() {
        var data = acquire(date = null, produced = null, price = null)
        val batch = data.batches.single()
        val id = data.pieces.first().id
        data = Rules.transition(data, batch.id, setOf(id), Status.OUT, null, ExitReason.USED)
        val restored = InventoryFormat.decode(InventoryFormat.encode(data))
        val flow = restored.flow(Filter(), Period.year(today))
        assertEquals(1, flow.unknownConsumed)
        assertEquals(0, flow.consumed.count)
        assertEquals(5, restored.holdings(Filter()).total.unknownCount)
    }

    @Test
    fun `source rename and product edits preserve other batch fields`() {
        val initial = acquire()
        val batch = initial.batches.single()
        val data = Rules.editBatch(initial, batch.copy(source = "小店"))
        val renamed = data.saveCatalog(Catalog.SOURCE, "小店", "集市")
        assertEquals("集市", renamed.batches.single().source)
        assertEquals(data.pieces, renamed.pieces)
        assertEquals(batch.produced, renamed.batches.single().produced)
        val edited = Rules.editProduct(renamed, soap.copy(name = "新名称", brand = "新品牌"))
        assertEquals(6, edited.matching(Filter(query = "新名称", brand = "新品牌")).size)
        assertEquals(0, edited.matching(Filter(brand = "山间作")).size)
    }
}
