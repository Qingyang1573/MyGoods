package com.mygoods.core

import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class Kind(val label: String) {
    CONSUMABLE("消耗品"),
    DURABLE("耐用品"),
}

@Serializable
enum class Status(val label: String) {
    STOCK("库存中"),
    ACTIVE("在用"),
    OUT("已退出"),
}

@Serializable
enum class ExitReason(val label: String) {
    USED("用完"),
    RETIRED("退役"),
    DISCARDED("丢弃"),
    BROKEN("报废"),
    LOST("遗失"),
    GIFTED("赠送"),
    SOLD("出售");

    companion object {
        fun forKind(kind: Kind) =
            entries.filter { if (kind == Kind.DURABLE) it != USED else it != RETIRED }
    }
}

@Serializable
data class Category(
    val name: String,
    val icon: String = "inventory",
    val color: Long = 0xFF607D86,
    val kind: Kind = Kind.CONSUMABLE,
)

@Serializable
enum class MeasurementUnit(val symbol: String, val label: String) {
    MILLIGRAM("mg", "毫克"),
    GRAM("g", "克"),
    KILOGRAM("kg", "千克"),
    MILLILITER("mL", "毫升"),
    LITER("L", "升"),
}

private val decimalAmount = Regex("""(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)""")

@Serializable
data class Measurement(val amount: String, val unit: MeasurementUnit) {
    val display: String
        get() = "$amount ${unit.symbol}"

    val hasPositiveAmount: Boolean
        get() = amount.trim().matches(decimalAmount) && amount.any { it in '1'..'9' }

    fun normalized(): Measurement? {
        val text = amount.trim()
        if (text.isEmpty()) return null
        require(hasPositiveAmount) { "重量或体积请输入大于 0 的数值" }
        val whole = text.substringBefore('.').trimStart('0').ifEmpty { "0" }
        val fraction = text.substringAfter('.', "").trimEnd('0')
        return copy(amount = if (fraction.isEmpty()) whole else "$whole.$fraction")
    }
}

@Serializable
data class Product(
    val id: String = newId(),
    val name: String,
    val category: String = "未分类",
    val brand: String = "",
    val kind: Kind = Kind.CONSUMABLE,
    val unit: String = "件",
    val icon: String = "inventory",
    val photo: String? = null,
    val preferIcon: Boolean = false,
    val measurement: Measurement? = null,
) {
    val displayedPhoto: String?
        get() = photo?.takeUnless { preferIcon }

    fun withIcon(key: String) = copy(icon = key, preferIcon = photo != null)
}

@Serializable
data class Batch(
    val id: String = newId(),
    val productId: String,
    val quantity: Int,
    val totalCents: Long? = null,
    val acquired: String? = LocalDate.now().toString(),
    val produced: String? = null,
    val method: String = "购买",
    val source: String = "",
    val note: String = "",
)

@Serializable data class History(val at: String, val description: String)

@Serializable
data class Piece(
    val id: String = newId(),
    val batchId: String,
    val costCents: Long?,
    val status: Status = Status.STOCK,
    val activated: String? = null,
    val exited: String? = null,
    val reason: ExitReason? = null,
    val tags: Set<String> = emptySet(),
    val note: String = "",
    val history: List<History> = emptyList(),
)

@Serializable
data class Filter(
    val category: String = "全部类别",
    val brand: String = "",
    val tags: Set<String> = emptySet(),
    val matchAll: Boolean = true,
    val query: String = "",
)

@Serializable
data class Preferences(
    val filter: Filter = Filter(),
    val view: String = "持有",
    val sortProduction: Boolean = false,
    val recordingSince: String? = null,
)

@Serializable
data class Inventory(
    val version: Int = 1,
    val products: List<Product> = emptyList(),
    val batches: List<Batch> = emptyList(),
    val pieces: List<Piece> = emptyList(),
    val categories: List<Category> =
        listOf(
            Category("未分类"),
            Category("手工皂", "soap", 0xFF718574),
            Category("洗护", "shampoo"),
            Category("文具", "pen"),
            Category("衣物", "shirt", kind = Kind.DURABLE),
            Category("电子", "phone", kind = Kind.DURABLE),
        ),
    val brands: Set<String> = emptySet(),
    val sources: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val preferences: Preferences = Preferences(),
) {
    private val productIndex by lazy { products.associateBy { it.id } }
    private val batchIndex by lazy { batches.associateBy { it.id } }
    private val batchUnits by lazy { pieces.groupBy { it.batchId } }

    fun product(id: String) = productIndex.getValue(id)

    fun batch(id: String) = batchIndex.getValue(id)

    fun productOf(piece: Piece) = product(batch(piece.batchId).productId)

    fun units(batchId: String) = batchUnits[batchId].orEmpty()
}

object InventoryFormat {
    val json = Json {
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(data: Inventory) = json.encodeToString(Inventory.serializer(), data)

    fun decode(text: String): Inventory =
        json.decodeFromString(Inventory.serializer(), text).also { Rules.validate(it) }
}

fun String.blankToNull(): String? = trim().ifEmpty { null }

fun normalizeTags(tags: Iterable<String>) =
    tags.map(String::trim).filter(String::isNotEmpty).toSet()

fun money(cents: Long?): String =
    cents?.let { "¥" + java.math.BigDecimal.valueOf(it, 2).toPlainString() } ?: "未记价"

fun parseMoney(value: String): Long? {
    if (value.isBlank()) return null
    val number = value.trim().toBigDecimalOrNull() ?: error("总价请输入数字")
    require(number >= java.math.BigDecimal.ZERO && number.scale() <= 2) { "总价必须非负，最多两位小数" }
    return try {
        number.movePointRight(2).longValueExact().also {
            require(it <= 1_000_000_000_000L) { "总价过大" }
        }
    } catch (_: ArithmeticException) {
        error("总价过大")
    }
}

fun displayDate(value: String?) = value ?: "未知"

fun productionKey(value: String?): String =
    when {
        value == null -> "9999-99-99"
        value.length == 7 -> "$value-00"
        else -> value
    }

fun parseDate(value: String): LocalDate =
    try {
        LocalDate.parse(value)
    } catch (_: Exception) {
        error("日期请填写 YYYY-MM-DD")
    }

fun parseProduction(value: String): YearMonth =
    try {
        if (value.length == 7) YearMonth.parse(value) else YearMonth.from(parseDate(value))
    } catch (_: Exception) {
        error("生产日期请填写 YYYY-MM 或 YYYY-MM-DD")
    }

fun Inventory.recentTags(): Set<String> =
    (pieces.sortedByDescending { it.history.lastOrNull()?.at }.flatMap { it.tags } + tags).toSet()
