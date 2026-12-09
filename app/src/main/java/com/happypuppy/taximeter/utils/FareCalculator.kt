package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.FareBreakdown
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Immutable running fare of one trip, advanced by [FareCalculator.advance].
 * Start a trip with `FareState()`; every field only ever grows.
 *
 * @property distanceFare money accrued for distance travelled at or above the speed threshold
 * @property waitingFare money accrued for seconds spent below the speed threshold
 * @property lastDistanceMeters highest cumulative distance reading seen so far
 * @property lastElapsedMillis highest cumulative elapsed-time reading seen so far
 * @property surcharges surcharges that have applied at any point during the trip, latched by id
 */
data class FareState(
    val distanceFare: Double = 0.0,
    val waitingFare: Double = 0.0,
    val lastDistanceMeters: Double = 0.0,
    val lastElapsedMillis: Long = 0L,
    val surcharges: List<SurchargeRule> = emptyList()
)

/**
 * Cumulative fare model. A trip is a [FareState] advanced once per tick with the
 * cumulative distance and elapsed-time readings; the calculator works out the delta since the
 * previous tick, so a repeated or extra tick in the same instant charges nothing.
 *
 * Semantics:
 * - The flag drop (`baseFare`) is always charged and covers any `includedInitialDistanceMeters`
 *   (distance from `0` up to `includedInitialDistanceMeters` is not billed a second time).
 * - Each tick is classified by its speed sample against `speedThreshold`, which is read as
 *   mph for MILE cities and km/h for KM cities (see [speedThresholdMetersPerSecond]). At or above the threshold, the distance travelled since the
 *   last tick beyond `includedInitialDistanceMeters` is charged at the distance rate and elapsed time is free. Below it, the elapsed
 *   seconds are charged at `perMinuteWait` and the distance covered is not charged. Distance is
 *   never charged later for slow intervals, so [FareState.distanceFare] and
 *   [FareState.waitingFare] only grow and speed changes cannot make the total fall.
 * - Percentage surcharges apply to the running subtotal (flag drop + distance fare + waiting fare)
 *   at the time of the read, not to fixed surcharges and not to each other. The subtotal only grows,
 *   so they do too.
 * - A surcharge is latched for the rest of the trip the first time [advance] sees it applicable
 *   (matched by id). Without this, a time window closing mid-trip would remove the surcharge and
 *   lower the fare. A surcharge whose window opens mid-trip applies from that tick onward at its
 *   full value (fixed) or at its percentage of the whole running subtotal.
 * - The minimum fare is applied last, to the total including surcharges (`max(total, minimum)`).
 *   It is applied on every read, which keeps the total monotonic.
 * - Readings that go backwards are ignored: deltas are clamped to zero and the high-water mark is
 *   kept. The pricing is expected to stay fixed for the length of a trip.
 */
@Singleton
class FareCalculator @Inject constructor(
    private val clock: Clock
) {

    companion object {
        /**
         * The city's `speedThreshold` in m/s, read as mph for MILE cities and km/h otherwise.
         * Returned as a Float, rounded the same way as the Float speed samples it is compared
         * with, so a sample built from the threshold itself is not classified as below it.
         */
        fun speedThresholdMetersPerSecond(pricing: CityRate): Float = when (pricing.distanceUnit) {
            DistanceUnit.MILE -> UnitConversions.mphToMs(pricing.speedThreshold)
            DistanceUnit.KM -> UnitConversions.kmhToMs(pricing.speedThreshold)
        }.toFloat()
    }

    /**
     * Charges the interval since the previous tick.
     *
     * @param totalDistanceMeters cumulative distance since the trip started
     * @param elapsedMillis cumulative elapsed time since the trip started
     * @param speedMetersPerSecond current speed sample, used to classify this interval
     * @param surcharges all surcharges configured for the city; those applicable now are latched
     */
    fun advance(
        state: FareState,
        pricing: CityRate,
        totalDistanceMeters: Double,
        elapsedMillis: Long,
        speedMetersPerSecond: Float,
        surcharges: List<SurchargeRule>
    ): FareState {
        val nextDistanceMeters = max(state.lastDistanceMeters, totalDistanceMeters)
        val includedInitialMeters = max(0.0, pricing.includedInitialDistanceMeters)
        val billableStartMeters = max(state.lastDistanceMeters, includedInitialMeters)
        val distanceDelta = max(0.0, nextDistanceMeters - billableStartMeters)
        val secondsDelta = max(0L, elapsedMillis - state.lastElapsedMillis) / 1000.0

        var distanceFare = state.distanceFare
        var waitingFare = state.waitingFare
        if (speedMetersPerSecond >= speedThresholdMetersPerSecond(pricing)) {
            val distanceInUnit = when (pricing.distanceUnit) {
                DistanceUnit.MILE -> UnitConversions.metersToMiles(distanceDelta)
                DistanceUnit.KM -> distanceDelta / 1000.0
            }
            val distanceRate = when (pricing.distanceUnit) {
                DistanceUnit.MILE -> pricing.perMileRate
                DistanceUnit.KM -> pricing.perKmRate
            }
            distanceFare += distanceInUnit * distanceRate
        } else {
            waitingFare += secondsDelta / 60.0 * pricing.perMinuteWait
        }

        val newlyApplicable = getApplicableSurcharges(surcharges)
            .filter { candidate -> state.surcharges.none { it.id == candidate.id } }

        return FareState(
            distanceFare = distanceFare,
            waitingFare = waitingFare,
            lastDistanceMeters = nextDistanceMeters,
            lastElapsedMillis = max(state.lastElapsedMillis, elapsedMillis),
            surcharges = state.surcharges + newlyApplicable
        )
    }

    /** Prices the running [state]: flag drop, accrued fares, latched surcharges, minimum fare. */
    fun breakdown(state: FareState, pricing: CityRate): FareBreakdown {
        val subtotal = pricing.baseFare + state.distanceFare + state.waitingFare

        var surchargeTotal = 0.0
        state.surcharges.forEach { surcharge ->
            when (surcharge.type) {
                SurchargeType.FIXED -> surchargeTotal += surcharge.value
                SurchargeType.PERCENTAGE -> surchargeTotal += subtotal * (surcharge.value / 100)
            }
        }

        return FareBreakdown(
            baseFare = pricing.baseFare,
            distanceFare = state.distanceFare,
            timeFare = state.waitingFare,
            surcharges = surchargeTotal,
            totalFare = max(subtotal + surchargeTotal, pricing.minimumFare)
        )
    }

    /**
     * Filters surcharges by active flag, optional time window, and optional days of week.
     * Time windows use exclusive bounds ([start], [end]) matching [LocalTime.isAfter]/[isBefore].
     * Windows whose start is not before their end (e.g. 22:00-05:00) cross midnight.
     * Day numbers follow ISO-8601 (Monday = 1 ... Sunday = 7).
     */
    internal fun getApplicableSurcharges(surcharges: List<SurchargeRule>): List<SurchargeRule> {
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
