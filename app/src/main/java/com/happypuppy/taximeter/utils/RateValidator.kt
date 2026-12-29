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

/** String-backed form draft for a city's core fare tariff and optional identity fields. */
data class RateDraft(
    val cityName: String = "",
    val countryCode: String = "",
    val currency: String = "$",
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
                cityName = city.cityName,
                countryCode = city.countryCode,
                currency = city.currency,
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

/** Typed validation errors for city fare and surcharge form fields. */
sealed interface RateValidationError {
    data class FieldRequired(val field: RateField) : RateValidationError
    data object CityNameRequired : RateValidationError
    data object CurrencyRequired : RateValidationError
    data class CurrencyTooLong(val maxLength: Int) : RateValidationError
    data object SurchargeNameRequired : RateValidationError
    data class SurchargeValueRequired(val type: SurchargeType) : RateValidationError
    data object InvalidNumber : RateValidationError
    data object NegativeNumber : RateValidationError
    data class ExceedsMaximum(val maxFormatted: String) : RateValidationError
    data object IncompleteTimeWindow : RateValidationError
    data object InvalidTimeWindowFormat : RateValidationError
    data object InvalidDaysOfWeek : RateValidationError
}

/** Aggregated validation errors for the rate editor form and its surcharge list. */
data class RateValidationResult(
    val fieldErrors: Map<RateField, RateValidationError> = emptyMap(),
    val surchargeErrors: Map<Int, RateValidationError> = emptyMap(),
    val cityNameError: RateValidationError? = null,
    val currencyError: RateValidationError? = null
) {
    val isValid: Boolean
        get() = fieldErrors.isEmpty() &&
            surchargeErrors.isEmpty() &&
            cityNameError == null &&
            currencyError == null
}

/** Pure validator for city fare drafts and surcharge drafts. */
object RateValidator {

    const val MAX_CURRENCY_AMOUNT = 100_000.0
    const val MAX_SPEED_THRESHOLD = 200.0
    const val MAX_INCLUDED_DISTANCE_METERS = 50_000.0
    const val MAX_PERCENTAGE_SURCHARGE = 500.0
    const val MAX_CURRENCY_LENGTH = 6

    private val HH_MM_REGEX = Regex("^\\d{2}:\\d{2}$")

    fun validate(
        draft: RateDraft,
        surcharges: List<SurchargeDraft>,
        requireCityIdentity: Boolean = false
    ): RateValidationResult {
        val cityNameError = if (requireCityIdentity && draft.cityName.isBlank()) {
            RateValidationError.CityNameRequired
        } else {
            null
        }
        val trimmedCurrency = draft.currency.trim()
        val currencyError = if (requireCityIdentity) {
            when {
                trimmedCurrency.isEmpty() -> RateValidationError.CurrencyRequired
                trimmedCurrency.length > MAX_CURRENCY_LENGTH ->
                    RateValidationError.CurrencyTooLong(MAX_CURRENCY_LENGTH)
                else -> null
            }
        } else {
            null
        }

        val fieldErrors = mutableMapOf<RateField, RateValidationError>()

        validateNumber(
            raw = draft.baseFare,
            max = MAX_CURRENCY_AMOUNT,
            requiredError = RateValidationError.FieldRequired(RateField.BASE_FARE)
        )?.let { fieldErrors[RateField.BASE_FARE] = it }
        validateNumber(
            raw = draft.perDistanceRate,
            max = MAX_CURRENCY_AMOUNT,
            requiredError = RateValidationError.FieldRequired(RateField.PER_DISTANCE_RATE)
        )?.let { fieldErrors[RateField.PER_DISTANCE_RATE] = it }
        validateNumber(
            raw = draft.perMinuteWait,
            max = MAX_CURRENCY_AMOUNT,
            requiredError = RateValidationError.FieldRequired(RateField.PER_MINUTE_WAIT)
        )?.let { fieldErrors[RateField.PER_MINUTE_WAIT] = it }
        validateNumber(
            raw = draft.speedThreshold,
            max = MAX_SPEED_THRESHOLD,
            requiredError = RateValidationError.FieldRequired(RateField.SPEED_THRESHOLD)
        )?.let { fieldErrors[RateField.SPEED_THRESHOLD] = it }
        validateNumber(
            raw = draft.minimumFare,
            max = MAX_CURRENCY_AMOUNT,
            requiredError = RateValidationError.FieldRequired(RateField.MINIMUM_FARE)
        )?.let { fieldErrors[RateField.MINIMUM_FARE] = it }
        validateNumber(
            raw = draft.includedInitialDistanceMeters,
            max = MAX_INCLUDED_DISTANCE_METERS,
            requiredError = RateValidationError.FieldRequired(RateField.INCLUDED_INITIAL_DISTANCE)
        )?.let { fieldErrors[RateField.INCLUDED_INITIAL_DISTANCE] = it }

        val surchargeErrors = mutableMapOf<Int, RateValidationError>()
        surcharges.forEach { surcharge ->
            validateSurcharge(surcharge)?.let { error ->
                surchargeErrors[surcharge.localId] = error
            }
        }

        return RateValidationResult(
            fieldErrors = fieldErrors,
            surchargeErrors = surchargeErrors,
            cityNameError = cityNameError,
            currencyError = currencyError
        )
    }

    fun validateSurcharge(surcharge: SurchargeDraft): RateValidationError? {
        if (surcharge.name.isBlank()) {
            return RateValidationError.SurchargeNameRequired
        }

        val maxAllowed = when (surcharge.type) {
            SurchargeType.FIXED -> MAX_CURRENCY_AMOUNT
            SurchargeType.PERCENTAGE -> MAX_PERCENTAGE_SURCHARGE
        }
        validateNumber(
            raw = surcharge.value,
            max = maxAllowed,
            requiredError = RateValidationError.SurchargeValueRequired(surcharge.type)
        )?.let { return it }

        val start = surcharge.startTime.trim()
        val end = surcharge.endTime.trim()
        if (start.isNotEmpty() || end.isNotEmpty()) {
            if (start.isEmpty() || end.isEmpty()) {
                return RateValidationError.IncompleteTimeWindow
            }
            if (!isValidTime(start) || !isValidTime(end)) {
                return RateValidationError.InvalidTimeWindowFormat
            }
        }

        val days = surcharge.daysOfWeek.trim()
        if (days.isNotEmpty() && !isValidDaysOfWeek(days)) {
            return RateValidationError.InvalidDaysOfWeek
        }

        return null
    }

    private fun validateNumber(
        raw: String,
        max: Double,
        requiredError: RateValidationError
    ): RateValidationError? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return requiredError
        }
        val parsed = trimmed.toDoubleOrNull()
        if (parsed == null || !parsed.isFinite()) {
            return RateValidationError.InvalidNumber
        }
        if (parsed < 0.0) {
            return RateValidationError.NegativeNumber
        }
        if (parsed > max) {
            return RateValidationError.ExceedsMaximum(formatRateNumber(max))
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
