package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class FareCalculator @Inject constructor(
    private val clock: Clock
) {

    fun calculateFare(
        pricing: CityPricing,
        distanceInMeters: Double,
        durationInSeconds: Long,
        currentSpeed: Float,
        surcharges: List<Surcharge>
    ): FareBreakdown {

        // Convert distance based on unit preference
        val distance = when (pricing.distanceUnit) {
            "MILE" -> distanceInMeters / 1609.34
            else -> distanceInMeters / 1000.0 // KM
        }

        // Base fare (flag drop)
        var totalFare = pricing.baseFare

        // Distance-based fare calculation
        val distanceRate = when (pricing.distanceUnit) {
            "MILE" -> pricing.perMileRate
            else -> pricing.perKmRate
        }

        // Calculate based on speed threshold
        val speedThresholdMs = pricing.speedThreshold / 3.6 // Convert km/h to m/s

        val distanceFare: Double
        val timeFare: Double

        if (currentSpeed < speedThresholdMs) {
            // Waiting/slow traffic rate
            val waitingMinutes = durationInSeconds / 60.0
            timeFare = waitingMinutes * pricing.perMinuteWait
            distanceFare = 0.0
            totalFare += timeFare
        } else {
            // Distance rate
            distanceFare = distance * distanceRate
            timeFare = 0.0
            totalFare += distanceFare
        }

        // Apply surcharges
        val applicableSurcharges = getApplicableSurcharges(surcharges)
        var surchargeTotal = 0.0

        applicableSurcharges.forEach { surcharge ->
            when (surcharge.type) {
                "FIXED" -> surchargeTotal += surcharge.value
                "PERCENTAGE" -> surchargeTotal += totalFare * (surcharge.value / 100)
            }
        }

        totalFare += surchargeTotal

        // Ensure minimum fare
        totalFare = max(totalFare, pricing.minimumFare)

        return FareBreakdown(
            baseFare = pricing.baseFare,
            distanceFare = distanceFare,
            timeFare = timeFare,
            surcharges = surchargeTotal,
            totalFare = totalFare
        )
    }

    /**
     * Filters surcharges by active flag, optional time window, and optional days of week.
     * Time windows use exclusive bounds ([start], [end]) matching [LocalTime.isAfter]/[isBefore].
     * Windows whose start is not before their end (e.g. 22:00-05:00) cross midnight.
     * Day numbers follow ISO-8601 (Monday = 1 ... Sunday = 7).
     */
    internal fun getApplicableSurcharges(surcharges: List<Surcharge>): List<Surcharge> {
        val currentTime = LocalTime.now(clock)
        val currentDay = LocalDate.now(clock).dayOfWeek.value

        return surcharges.filter { surcharge ->
            var applicable = surcharge.isActive

            // Check time-based surcharges
            if (surcharge.startTime != null && surcharge.endTime != null) {
                applicable = applicable && isWithinWindow(currentTime, surcharge.startTime, surcharge.endTime)
            }

            // Check day-based surcharges
            if (surcharge.daysOfWeek != null) {
                val days = surcharge.daysOfWeek.split(",").map { it.toInt() }
                applicable = applicable && days.contains(currentDay)
            }

            applicable
        }
    }

    /**
     * Returns false for unparseable HH:mm strings so one bad row cannot abort
     * fare calculation for the whole trip.
     */
    private fun isWithinWindow(now: LocalTime, startText: String, endText: String): Boolean {
        val start: LocalTime
        val end: LocalTime
        try {
            start = LocalTime.parse(startText)
            end = LocalTime.parse(endText)
        } catch (e: DateTimeParseException) {
            return false
        }
        return if (start.isBefore(end)) {
            now.isAfter(start) && now.isBefore(end)
        } else {
            // Overnight window: after start (before midnight) or before end (after midnight)
            now.isAfter(start) || now.isBefore(end)
        }
    }
}

data class FareBreakdown(
    val baseFare: Double,
    val distanceFare: Double,
    val timeFare: Double,
    val surcharges: Double,
    val totalFare: Double
)
