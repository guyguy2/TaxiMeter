package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import java.math.BigDecimal
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** Editable numeric fields on the city rates form. */
enum class RateField {
    BASE_FARE,
    PER_DISTANCE_RATE,
    PER_MINUTE_WAIT,
    SPEED_THRESHOLD,
    MINIMUM_FARE,
    INCLUDED_INITIAL_DISTANCE
}

/** String-backed form draft for a city's core fare tariff. */
data class RateDraft(
    val baseFare: String = "",
    val distanceUnit: DistanceUnit = DistanceUnit.MILE,
    val perDistanceRate: String = "",
    val perMinuteWait: String = "",
    val speedThreshold: String = "",
    val minimumFare: String = "",
    val includedInitialDistanceMeters: String = "0"
) {
    companion object {
        fun fromCity(city: CityRate): RateDraft {
            val activeDistanceRate = when (city.distanceUnit) {
                DistanceUnit.MILE -> city.perMileRate
                DistanceUnit.KM -> city.perKmRate
            }
            return RateDraft(
                baseFare = formatRateNumber(city.baseFare),
                distanceUnit = city.distanceUnit,
                perDistanceRate = formatRateNumber(activeDistanceRate),
                perMinuteWait = formatRateNumber(city.perMinuteWait),
                speedThreshold = formatRateNumber(city.speedThreshold),
                minimumFare = formatRateNumber(city.minimumFare),
                includedInitialDistanceMeters = formatRateNumber(city.includedInitialDistanceMeters)
            )
        }
    }
}

/** String-backed draft for an editable city surcharge rule. */
data class SurchargeDraft(
    val localId: Int,
    val name: String,
    val type: SurchargeType,
    val value: String,
    val startTime: String = "",
    val endTime: String = "",
    val daysOfWeek: String = "",
    val isActive: Boolean = true
) {
    companion object {
        fun fromRule(localId: Int, rule: SurchargeRule): SurchargeDraft = SurchargeDraft(
            localId = localId,
            name = rule.name,
            type = rule.type,
            value = formatRateNumber(rule.value),
            startTime = rule.startTime.orEmpty(),
            endTime = rule.endTime.orEmpty(),
            daysOfWeek = rule.daysOfWeek.orEmpty(),
            isActive = rule.isActive
        )
    }
}

/** Aggregated validation errors for the rate editor form and its surcharge list. */
data class RateValidationResult(
    val fieldErrors: Map<RateField, String> = emptyMap(),
    val surchargeErrors: Map<Int, String> = emptyMap()
) {
    val isValid: Boolean
        get() = fieldErrors.isEmpty() && surchargeErrors.isEmpty()
}

/** Pure validator for city fare drafts and surcharge drafts. */
object RateValidator {

    const val MAX_CURRENCY_AMOUNT = 100_000.0
    const val MAX_SPEED_THRESHOLD = 200.0
    const val MAX_INCLUDED_DISTANCE_METERS = 50_000.0
    const val MAX_PERCENTAGE_SURCHARGE = 500.0

    private val HH_MM_REGEX = Regex("^\\d{2}:\\d{2}$")

    fun validate(
        draft: RateDraft,
        surcharges: List<SurchargeDraft>
    ): RateValidationResult {
        val fieldErrors = mutableMapOf<RateField, String>()

        validateNumber(draft.baseFare, MAX_CURRENCY_AMOUNT, "Base fare")
            ?.let { fieldErrors[RateField.BASE_FARE] = it }
        validateNumber(draft.perDistanceRate, MAX_CURRENCY_AMOUNT, "Distance rate")
            ?.let { fieldErrors[RateField.PER_DISTANCE_RATE] = it }
        validateNumber(draft.perMinuteWait, MAX_CURRENCY_AMOUNT, "Wait rate")
            ?.let { fieldErrors[RateField.PER_MINUTE_WAIT] = it }
        validateNumber(draft.speedThreshold, MAX_SPEED_THRESHOLD, "Speed threshold")
            ?.let { fieldErrors[RateField.SPEED_THRESHOLD] = it }
        validateNumber(draft.minimumFare, MAX_CURRENCY_AMOUNT, "Minimum fare")
            ?.let { fieldErrors[RateField.MINIMUM_FARE] = it }
        validateNumber(
            draft.includedInitialDistanceMeters,
            MAX_INCLUDED_DISTANCE_METERS,
            "Included distance"
        )?.let { fieldErrors[RateField.INCLUDED_INITIAL_DISTANCE] = it }

        val surchargeErrors = mutableMapOf<Int, String>()
        surcharges.forEach { surcharge ->
            validateSurcharge(surcharge)?.let { error ->
                surchargeErrors[surcharge.localId] = error
            }
        }

        return RateValidationResult(
            fieldErrors = fieldErrors,
            surchargeErrors = surchargeErrors
        )
    }

    fun validateSurcharge(surcharge: SurchargeDraft): String? {
        if (surcharge.name.isBlank()) {
            return "Surcharge name is required"
        }

        val maxAllowed = when (surcharge.type) {
            SurchargeType.FIXED -> MAX_CURRENCY_AMOUNT
            SurchargeType.PERCENTAGE -> MAX_PERCENTAGE_SURCHARGE
        }
        val valueLabel = when (surcharge.type) {
            SurchargeType.FIXED -> "Surcharge amount"
            SurchargeType.PERCENTAGE -> "Surcharge percentage"
        }
        validateNumber(surcharge.value, maxAllowed, valueLabel)?.let { return it }

        val start = surcharge.startTime.trim()
        val end = surcharge.endTime.trim()
        if (start.isNotEmpty() || end.isNotEmpty()) {
            if (start.isEmpty() || end.isEmpty()) {
                return "Both start and end times are required (HH:mm)"
            }
            if (!isValidTime(start) || !isValidTime(end)) {
                return "Time window must use HH:mm format (00:00 to 23:59)"
            }
        }

        val days = surcharge.daysOfWeek.trim()
        if (days.isNotEmpty() && !isValidDaysOfWeek(days)) {
            return "Days of week must be comma-separated numbers 1-7"
        }

        return null
    }

    private fun validateNumber(raw: String, max: Double, label: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return "$label is required"
        }
        val parsed = trimmed.toDoubleOrNull()
        if (parsed == null || !parsed.isFinite()) {
            return "Enter a valid number"
        }
        if (parsed < 0.0) {
            return "Must be 0 or greater"
        }
        if (parsed > max) {
            return "Must be at most ${formatRateNumber(max)}"
        }
        return null
    }

    private fun isValidTime(text: String): Boolean {
        if (!HH_MM_REGEX.matches(text)) return false
        return try {
            LocalTime.parse(text)
            true
        } catch (_: DateTimeParseException) {
            false
        }
    }

    private fun isValidDaysOfWeek(text: String): Boolean {
        val parts = text.split(",")
        return parts.isNotEmpty() && parts.all { part ->
            val day = part.trim().toIntOrNull()
            day != null && day in 1..7
        }
    }
}

/** Formats a finite rate number without trailing decimal zeroes or scientific notation. */
fun formatRateNumber(value: Double): String {
    if (!value.isFinite()) return ""
    if (value == 0.0) return "0"
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
