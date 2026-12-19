package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.domain.models.TripRecord
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Pure formatting and summary helpers for trip history, trip detail, and sharing.
 */
object TripSummaryFormatter {

    private val zeroDecimalCurrencies = setOf("¥", "JPY", "₩", "KRW")

    fun decimalPlacesForCurrency(currencySymbol: String): Int {
        val trimmed = currencySymbol.trim().uppercase(Locale.US)
        return if (trimmed in zeroDecimalCurrencies) 0 else 2
    }

    fun formatCurrencyAmount(
        amount: Double,
        currencySymbol: String,
        locale: Locale = Locale.getDefault()
    ): String {
        val decimals = decimalPlacesForCurrency(currencySymbol)
        val numberFormat = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        val formattedNumber = numberFormat.format(abs(amount))
        val sign = if (amount < -0.0001) "-" else ""
        return "$sign$currencySymbol$formattedNumber"
    }

    fun formatDifference(
        actualPaid: Double,
        estimated: Double,
        currencySymbol: String,
        locale: Locale = Locale.getDefault()
    ): String {
        val diff = actualPaid - estimated
        val absFormatted = formatCurrencyAmount(abs(diff), currencySymbol, locale)
        return when {
            diff > 0.004 -> "+$absFormatted"
            diff < -0.004 -> "-$absFormatted"
            else -> absFormatted
        }
    }

    fun formatDistance(
        meters: Double,
        unit: DistanceUnit,
        locale: Locale = Locale.getDefault()
    ): String {
        val (value, suffix) = when (unit) {
            DistanceUnit.MILE -> UnitConversions.metersToMiles(meters) to "mi"
            DistanceUnit.KM -> (meters / 1000.0) to "km"
        }
        val numberFormat = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "${numberFormat.format(value)} $suffix"
    }

    fun formatDurationSeconds(totalSeconds: Long): String {
        val safeSeconds = totalSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / 3600
        val minutes = (safeSeconds % 3600) / 60
        val seconds = safeSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatTripDateTime(
        timestampMs: Long,
        locale: Locale = Locale.getDefault()
    ): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        .format(Date(timestampMs))

    /**
     * Snapshots applied surcharges into a compact display string so history stays accurate even
     * if city rates are later edited.
     */
    fun buildSurchargesDetail(
        surcharges: List<SurchargeRule>,
        subtotal: Double,
        currencySymbol: String,
        locale: Locale = Locale.getDefault()
    ): String {
        if (surcharges.isEmpty()) return ""
        return surcharges.joinToString(separator = "\n") { rule ->
            val amount = when (rule.type) {
                SurchargeType.FIXED -> rule.value
                SurchargeType.PERCENTAGE -> subtotal * (rule.value / 100.0)
            }
            val label = if (rule.type == SurchargeType.PERCENTAGE) {
                "${rule.name} (${trimTrailingZero(rule.value)}%)"
            } else {
                rule.name
            }
            "$label: +${formatCurrencyAmount(amount, currencySymbol, locale)}"
        }
    }

    fun buildShareSummary(
        trip: TripRecord,
        cityName: String,
        currencySymbol: String,
        distanceUnit: DistanceUnit,
        locale: Locale = Locale.getDefault()
    ): String = buildString {
        appendLine("Taxi Meter - Fare Estimate Summary")
        appendLine("City: $cityName")
        appendLine("Date: ${formatTripDateTime(trip.startTime, locale)}")
        appendLine("Distance: ${formatDistance(trip.totalDistance, distanceUnit, locale)}")
        appendLine("Duration: ${formatDurationSeconds(trip.totalDuration)}")
        appendLine()
        appendLine("Breakdown:")
        appendLine("  Base fare: ${formatCurrencyAmount(trip.baseFare, currencySymbol, locale)}")
        appendLine("  Distance fare: ${formatCurrencyAmount(trip.distanceFare, currencySymbol, locale)}")
        appendLine("  Waiting fare: ${formatCurrencyAmount(trip.waitingFare, currencySymbol, locale)}")
        appendLine("  Surcharges: ${formatCurrencyAmount(trip.surchargesFare, currencySymbol, locale)}")
        if (trip.surchargesDetail.isNotBlank()) {
            trip.surchargesDetail.lines().forEach { line ->
                appendLine("    - $line")
            }
        }
        appendLine("Estimated total: ${formatCurrencyAmount(trip.totalFare, currencySymbol, locale)}")
        trip.actualPaidAmount?.let { paid ->
            appendLine("Actually paid: ${formatCurrencyAmount(paid, currencySymbol, locale)}")
            appendLine("Difference: ${formatDifference(paid, trip.totalFare, currencySymbol, locale)}")
        }
        appendLine()
        append("Estimate only. Not a certified taxi meter.")
    }

    private fun trimTrailingZero(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", value)
        }
    }
}
