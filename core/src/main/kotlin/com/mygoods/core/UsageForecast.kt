package com.mygoods.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Usage forecast settings are kept outside [Inventory]; existing inventory files and backups are
 * unaffected. Amounts stay as typed text so a half-edited value survives recreation.
 */
@Serializable
data class UsageItem(
    val name: String,
    val amount: String,
    val everyDays: Int = 1,
    val times: Int = 1,
) {
    /** Average base units per day, or null when the entry is incomplete. */
    val daily: Double?
        get() =
            amount
                .trim()
                .toDoubleOrNull()
                ?.takeIf { it > 0 && it.isFinite() && everyDays >= 1 && times >= 1 }
                ?.let { it * times / everyDays }
}

@Serializable
enum class Dimension(val symbol: String, val label: String) {
    WEIGHT("g", "重量"),
    VOLUME("mL", "体积"),
}

/** How to count pieces that are already in use and partly consumed. */
@Serializable
enum class ActiveEstimate(val label: String) {
    DEDUCT("扣除已用"),
    FULL("按整件"),
}

@Serializable
data class UsagePlan(
    val items: List<UsageItem> = listOf(UsageItem("洗澡", "2"), UsageItem("洗脸", "0.5", times = 2)),
    val active: ActiveEstimate = ActiveEstimate.DEDUCT,
    val dimension: Dimension? = null,
) {
    val daily: Double
        get() = items.sumOf { it.daily ?: 0.0 }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String?): UsagePlan =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
                ?: UsagePlan()

        fun encode(plan: UsagePlan): String = json.encodeToString(serializer(), plan)
    }
}

val MeasurementUnit.dimension: Dimension
    get() =
        when (this) {
            MeasurementUnit.MILLIGRAM,
            MeasurementUnit.GRAM,
            MeasurementUnit.KILOGRAM -> Dimension.WEIGHT
            MeasurementUnit.MILLILITER,
            MeasurementUnit.LITER -> Dimension.VOLUME
        }

/** Amount in grams or millilitres, or null when the size is missing or not positive. */
val Measurement.baseAmount: Double?
    get() {
        if (!hasPositiveAmount) return null
        val value = amount.trim().toDoubleOrNull() ?: return null
        return value *
            when (unit) {
                MeasurementUnit.MILLIGRAM -> 0.001
                MeasurementUnit.GRAM,
                MeasurementUnit.MILLILITER -> 1.0
                MeasurementUnit.KILOGRAM,
                MeasurementUnit.LITER -> 1000.0
            }
    }

data class UsageForecast(
    val dimension: Dimension,
    val stockCount: Int,
    val activeCount: Int,
    /** Base units still available after the in-use estimate. */
    val remaining: Double,
    val daily: Double,
    /**
     * Days with usage left, counting today; null when no usage is set or the horizon is too far.
     */
    val days: Long?,
    /** Last day with enough left for the average daily usage. */
    val date: LocalDate?,
    val averagePiece: Double?,
    val missingSize: Int,
    val otherDimension: Int,
    val unknownActivation: Int,
) {
    val counted
        get() = stockCount + activeCount

    val tooFar
        get() = daily > 0 && remaining > 0 && days == null
}

/** Beyond this the date is no longer a useful answer and could overflow [LocalDate]. */
const val MaxForecastDays = 365L * 1000

/**
 * Forecast when the held pieces in [filter] run out at the plan's average daily usage. In-use
 * pieces either count fully or deduct usage since their start date; parallel in-use pieces share
 * the daily usage evenly. Pieces without a size, or in the other dimension, are reported, not
 * guessed.
 */
fun Inventory.usageForecast(filter: Filter, plan: UsagePlan, today: LocalDate): UsageForecast {
    val held = matching(filter).filter { it.status != Status.OUT }
    val sized =
        held.mapNotNull { piece ->
            productOf(piece).measurement?.let { m -> m.baseAmount?.let { Triple(piece, m, it) } }
        }
    val dimension =
        plan.dimension
            ?: sized
                .groupingBy { it.second.unit.dimension }
                .eachCount()
                .maxWithOrNull(
                    compareBy<Map.Entry<Dimension, Int>> { it.value }.thenBy { -it.key.ordinal }
                )
                ?.key
            ?: Dimension.WEIGHT
    val counted = sized.filter { it.second.unit.dimension == dimension }
    val active = counted.filter { it.first.status == Status.ACTIVE }
    val daily = plan.daily
    val share = if (active.isEmpty()) 0.0 else daily / active.size
    var unknownActivation = 0
    val remaining =
        counted.sumOf { (piece, _, amount) ->
            if (piece.status != Status.ACTIVE || plan.active == ActiveEstimate.FULL) amount
            else {
                val start = piece.activated?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (start == null) {
                    unknownActivation++
                    amount
                } else {
                    val elapsed = ChronoUnit.DAYS.between(start, today).coerceAtLeast(0)
                    (amount - share * elapsed).coerceAtLeast(0.0)
                }
            }
        }
    val days =
        when {
            daily <= 0 -> null
            remaining <= 0 -> 0L
            else -> ceil(remaining / daily - 1e-9).takeIf { it <= MaxForecastDays }?.toLong()
        }
    return UsageForecast(
        dimension,
        counted.count { it.first.status == Status.STOCK },
        active.size,
        remaining,
        daily,
        days,
        days?.let { today.plusDays((it - 1).coerceAtLeast(0)) },
        counted.map { it.third }.takeIf { it.isNotEmpty() }?.average(),
        held.size - sized.size,
        sized.size - counted.size,
        unknownActivation,
    )
}
