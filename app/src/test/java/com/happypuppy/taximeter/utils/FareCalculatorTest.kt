package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.FareBreakdown
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Unit tests for [FareCalculator].
 *
 * The taxi meter UI splits the fare breakdown into three displayed values:
 *   FARE   = baseFare + distanceFare + timeFare
 *   EXTRAS = surcharges
 *   TOTAL  = totalFare
 *
 * These tests pin the breakdown shape so the digital display rows stay in sync
 * with [FareCalculator] output. Time-sensitive surcharge rules use a fixed [Clock].
 */
class FareCalculatorTest {

    private lateinit var calculator: FareCalculator

    /** Fixed clock: Friday 2026-07-10 14:30 UTC (ISO day 5). */
    private val defaultClock: Clock = fixedClock(LocalDateTime.of(2026, 7, 10, 14, 30))

    @Before
    fun setUp() {
        calculator = FareCalculator(defaultClock)
    }

    private fun fixedClock(dateTime: LocalDateTime): Clock {
        val zone = ZoneOffset.UTC
        return Clock.fixed(dateTime.toInstant(zone), zone)
    }

    private fun calculatorAt(dateTime: LocalDateTime): FareCalculator =
        FareCalculator(fixedClock(dateTime))

    private fun pricing(
        distanceUnit: DistanceUnit = DistanceUnit.MILE,
        baseFare: Double = 3.30,
        perMileRate: Double = 2.50,
        perKmRate: Double = 1.55,
        perMinuteWait: Double = 0.70,
        minimumFare: Double = 3.30,
        speedThreshold: Double = 12.0,
        includedInitialDistanceMeters: Double = 0.0
    ): CityRate = CityRate(
        id = 1,
        cityName = "Test City",
        countryCode = "US",
        isActive = true,
        currency = "$",
        baseFare = baseFare,
        perMileRate = perMileRate,
        perKmRate = perKmRate,
        perMinuteWait = perMinuteWait,
        minimumFare = minimumFare,
        distanceUnit = distanceUnit,
        speedThreshold = speedThreshold,
        includedInitialDistanceMeters = includedInitialDistanceMeters,
        createdAt = 0L,
        updatedAt = 0L
    )

    /**
     * One [FareCalculator.advance] from the start of a trip to the given cumulative readings,
     * followed by [FareCalculator.breakdown]. Lets the single-interval tests keep their
     * original inputs and expected values.
     */
    private fun FareCalculator.fareAfterOneTick(
        pricing: CityRate,
        distanceInMeters: Double,
        durationInSeconds: Long,
        currentSpeed: Float,
        surcharges: List<SurchargeRule>
    ): FareBreakdown {
        val state = advance(
            state = FareState(),
            pricing = pricing,
            totalDistanceMeters = distanceInMeters,
            elapsedMillis = durationInSeconds * 1000L,
            speedMetersPerSecond = currentSpeed,
            surcharges = surcharges
        )
        return breakdown(state, pricing)
    }

    private fun surcharge(
        id: Int = 1,
        name: String = "Fee",
        type: SurchargeType = SurchargeType.FIXED,
        value: Double = 2.00,
        startTime: String? = null,
        endTime: String? = null,
        daysOfWeek: String? = null,
        isActive: Boolean = true
    ): SurchargeRule = SurchargeRule(
        id = id,
        cityId = 1,
        name = name,
        type = type,
        value = value,
        startTime = startTime,
        endTime = endTime,
        daysOfWeek = daysOfWeek,
        isActive = isActive
    )

    @Test
    fun `at start of trip returns base fare with zero distance and time fare`() {
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f, // above threshold
            surcharges = emptyList()
        )

        assertEquals(3.30, breakdown.baseFare, 0.001)
        assertEquals(0.0, breakdown.distanceFare, 0.001)
        assertEquals(0.0, breakdown.timeFare, 0.001)
        assertEquals(0.0, breakdown.surcharges, 0.001)
        // Minimum fare floor kicks in here, matching baseFare.
        assertEquals(3.30, breakdown.totalFare, 0.001)
    }

    @Test
    fun `above speed threshold charges distance fare and no time fare`() {
        // 1 mile in meters, speed clearly above threshold.
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = emptyList()
        )

        assertEquals(2.50, breakdown.distanceFare, 0.01)
        assertEquals(0.0, breakdown.timeFare, 0.001)
        // base 3.30 + distance 2.50 = 5.80
        assertEquals(5.80, breakdown.totalFare, 0.01)
    }

    @Test
    fun `below speed threshold charges waiting time fare instead of distance`() {
        // currentSpeed in m/s; threshold 12 mph -> ~5.36 m/s. 1.0 m/s is below.
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 500.0,
            durationInSeconds = 120L, // 2 minutes
            currentSpeed = 1.0f,
            surcharges = emptyList()
        )

        assertEquals(0.0, breakdown.distanceFare, 0.001)
        // 2 minutes * 0.70 = 1.40
        assertEquals(1.40, breakdown.timeFare, 0.01)
        // base 3.30 + time 1.40 = 4.70
        assertEquals(4.70, breakdown.totalFare, 0.01)
    }

    @Test
    fun `fixed surcharge is added on top of base and distance fare`() {
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge(name = "Airport Fee", value = 2.00))
        )

        assertEquals(2.00, breakdown.surcharges, 0.001)
        // base 3.30 + distance 2.50 + surcharge 2.00 = 7.80
        assertEquals(7.80, breakdown.totalFare, 0.01)
    }

    @Test
    fun `percentage surcharge applies to running total before surcharge`() {
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge(name = "Night", type = SurchargeType.PERCENTAGE, value = 10.0))
        )

        // base 3.30 + distance 2.50 = 5.80; 10% of 5.80 = 0.58
        assertEquals(0.58, breakdown.surcharges, 0.01)
        assertEquals(6.38, breakdown.totalFare, 0.01)
    }

    @Test
    fun `display split matches sum used by the digital meter rows`() {
        // Mirror the calculation the ViewModel performs to populate displayFare /
        // displayExtras / displayTotal. If FareBreakdown changes shape this test
        // will catch the divergence.
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge(name = "Tip", value = 1.50))
        )

        val displayFare = breakdown.baseFare + breakdown.distanceFare + breakdown.timeFare
        val displayExtras = breakdown.surcharges
        val displayTotal = breakdown.totalFare

        assertEquals(breakdown.totalFare, displayFare + displayExtras, 0.01)
        assertTrue(displayTotal >= displayFare)
        assertEquals(1.50, displayExtras, 0.001)
    }

    @Test
    fun `minimum fare is enforced when computed fare is below it`() {
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(minimumFare = 10.0),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = emptyList()
        )

        assertEquals(10.0, breakdown.totalFare, 0.001)
    }

    @Test
    fun `km pricing path uses perKmRate when distance unit is KM`() {
        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(distanceUnit = DistanceUnit.KM, perKmRate = 2.00, speedThreshold = 10.0),
            distanceInMeters = 1000.0, // 1 km
            durationInSeconds = 60L,
            currentSpeed = 10f, // ~10 m/s, above 10/3.6 m/s threshold
            surcharges = emptyList()
        )

        assertEquals(2.00, breakdown.distanceFare, 0.01)
        // base 3.30 + distance 2.00 = 5.30
        assertEquals(5.30, breakdown.totalFare, 0.01)
    }

    @Test
    fun `time window surcharge applies when current time is strictly inside window`() {
        // defaultClock is 14:30; window 14:00-22:00
        val night = surcharge(
            name = "Afternoon",
            value = 1.25,
            startTime = "14:00",
            endTime = "22:00"
        )

        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(night)
        )

        assertEquals(1.25, breakdown.surcharges, 0.001)
    }

    @Test
    fun `time window surcharge is skipped when current time is outside window`() {
        // 14:30 is outside 22:00-05:00 (exclusive isAfter/isBefore; also not overnight-aware)
        val night = surcharge(
            name = "Night",
            value = 3.00,
            startTime = "22:00",
            endTime = "05:00"
        )

        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(night)
        )

        assertEquals(0.0, breakdown.surcharges, 0.001)
    }

    @Test
    fun `time window surcharge is skipped at exact start boundary exclusive`() {
        // isAfter(start) is false when equal to start
        val calc = calculatorAt(LocalDateTime.of(2026, 7, 10, 22, 0))
        val night = surcharge(
            name = "Night",
            value = 3.00,
            startTime = "22:00",
            endTime = "23:59"
        )

        val applicable = calc.getApplicableSurcharges(listOf(night))
        assertTrue(applicable.isEmpty())
    }

    @Test
    fun `day of week surcharge applies on listed ISO day`() {
        // 2026-07-10 is Friday = ISO day 5
        val weekend = surcharge(
            name = "Fri-Sun",
            value = 1.00,
            daysOfWeek = "5,6,7"
        )

        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(weekend)
        )

        assertEquals(1.00, breakdown.surcharges, 0.001)
    }

    @Test
    fun `day of week surcharge is skipped when day not listed`() {
        // Friday (5) not in Mon-Thu
        val weekday = surcharge(
            name = "Mon-Thu",
            value = 1.00,
            daysOfWeek = "1,2,3,4"
        )

        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(weekday)
        )

        assertEquals(0.0, breakdown.surcharges, 0.001)
    }

    @Test
    fun `inactive surcharge is never applied even with open window`() {
        val inactive = surcharge(
            name = "Disabled",
            value = 5.00,
            startTime = "00:00",
            endTime = "23:59",
            daysOfWeek = "1,2,3,4,5,6,7",
            isActive = false
        )

        val applicable = calculator.getApplicableSurcharges(listOf(inactive))
        assertTrue(applicable.isEmpty())
    }

    @Test
    fun `combined time and day filters require both to match`() {
        // Friday 14:30: day matches, time does not
        val rush = surcharge(
            name = "Rush",
            value = 2.00,
            startTime = "07:00",
            endTime = "09:00",
            daysOfWeek = "5"
        )

        assertTrue(calculator.getApplicableSurcharges(listOf(rush)).isEmpty())

        // Same day, inside window
        val morning = calculatorAt(LocalDateTime.of(2026, 7, 10, 8, 0))
        assertEquals(1, morning.getApplicableSurcharges(listOf(rush)).size)
    }

    @Test
    fun `overnight window surcharge applies before midnight after start`() {
        // 23:00 is inside 22:00-05:00 (window crosses midnight)
        val calc = calculatorAt(LocalDateTime.of(2026, 7, 10, 23, 0))
        val night = surcharge(name = "Night", value = 1.00, startTime = "22:00", endTime = "05:00")

        assertEquals(1, calc.getApplicableSurcharges(listOf(night)).size)
    }

    @Test
    fun `overnight window surcharge applies after midnight before end`() {
        // 02:00 is inside 22:00-05:00 (window crosses midnight)
        val calc = calculatorAt(LocalDateTime.of(2026, 7, 11, 2, 0))
        val night = surcharge(name = "Night", value = 1.00, startTime = "22:00", endTime = "05:00")

        assertEquals(1, calc.getApplicableSurcharges(listOf(night)).size)
    }

    @Test
    fun `overnight window surcharge is skipped at exact end boundary exclusive`() {
        // isBefore(end) is false when equal to end
        val calc = calculatorAt(LocalDateTime.of(2026, 7, 11, 5, 0))
        val night = surcharge(name = "Night", value = 1.00, startTime = "22:00", endTime = "05:00")

        assertTrue(calc.getApplicableSurcharges(listOf(night)).isEmpty())
    }

    @Test
    fun `seeded NYC night surcharge applies in the evening`() {
        // Mirrors TaxiMeterDatabase seed: 20:00-06:00 every day. Regression for P0-1.
        val calc = calculatorAt(LocalDateTime.of(2026, 7, 10, 21, 30))
        val night = surcharge(
            name = "Night Surcharge",
            value = 1.00,
            startTime = "20:00",
            endTime = "06:00",
            daysOfWeek = "1,2,3,4,5,6,7"
        )

        val breakdown = calc.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(night)
        )

        assertEquals(1.00, breakdown.surcharges, 0.001)
    }

    @Test
    fun `surcharge with malformed time window is skipped instead of throwing`() {
        val broken = surcharge(name = "Broken", value = 9.99, startTime = "25:99", endTime = "06:00")
        val valid = surcharge(name = "Flat", value = 1.00)

        val breakdown = calculator.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = listOf(broken, valid)
        )

        // Only the well-formed surcharge is applied; the malformed one is dropped.
        assertEquals(1.00, breakdown.surcharges, 0.001)
    }

    @Test
    fun `systemDefaultZone clock is constructible for production path smoke`() {
        // Ensures the production default clock wiring remains a valid constructor arg.
        val live = FareCalculator(Clock.systemDefaultZone())
        val breakdown = live.fareAfterOneTick(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = emptyList()
        )
        assertEquals(3.30, breakdown.totalFare, 0.001)
    }

    // ---- Cumulative accumulator behavior -------------------------------------------------

    /** A leg of a trip: distance covered, seconds elapsed, and the speed sample (m/s) at its end. */
    private data class Leg(val meters: Double, val seconds: Int, val speed: Float)

    /** Drives [FareCalculator.advance] with cumulative readings, the way the ViewModel does. */
    private inner class Trip(
        private val calc: FareCalculator = calculator,
        private val rates: CityRate = pricing(),
        private val surcharges: List<SurchargeRule> = emptyList()
    ) {
        var state = FareState()
            private set
        private var meters = 0.0
        private var millis = 0L

        fun drive(leg: Leg): FareBreakdown {
            meters += leg.meters
            millis += leg.seconds * 1000L
            return reading(meters, millis, leg.speed)
        }

        /** Feeds raw cumulative readings, which may repeat or go backwards. */
        fun reading(totalMeters: Double, elapsedMillis: Long, speed: Float): FareBreakdown {
            state = calc.advance(state, rates, totalMeters, elapsedMillis, speed, surcharges)
            return calc.breakdown(state, rates)
        }
    }

    private val mile = 1609.34

    @Test
    fun `total and components never decrease across a speed sequence crossing the threshold both ways`() {
        // Threshold 12 km/h is about 3.33 m/s. Sequence crosses it upward and downward repeatedly,
        // including samples just below and just above. The old calculator dropped TOTAL on every
        // downward crossing because it switched from distance fare to waiting fare.
        val speeds = listOf(15f, 15f, 1f, 1f, 0f, 15f, 2f, 15f, 3.3f, 3.4f, 0f, 20f, 0.5f, 12f)
        val trip = Trip(surcharges = listOf(
            surcharge(id = 1, value = 1.00),
            surcharge(id = 2, type = SurchargeType.PERCENTAGE, value = 10.0)
        ))

        var previous = trip.drive(Leg(0.0, 0, 15f))
        speeds.forEach { speed ->
            // Distance is always travelled, even when the sample is slow.
            val current = trip.drive(Leg(meters = speed * 10.0, seconds = 10, speed = speed))
            assertTrue("total fell: ${previous.totalFare} -> ${current.totalFare}", current.totalFare >= previous.totalFare)
            assertTrue("distance fare fell", current.distanceFare >= previous.distanceFare)
            assertTrue("time fare fell", current.timeFare >= previous.timeFare)
            assertTrue("surcharges fell", current.surcharges >= previous.surcharges)
            previous = current
        }
        assertTrue(previous.distanceFare > 0.0)
        assertTrue(previous.timeFare > 0.0)
    }

    @Test
    fun `every charged tick strictly increases the total`() {
        val trip = Trip()
        var previous = trip.drive(Leg(0.0, 0, 0f)).totalFare
        listOf(Leg(150.0, 10, 15f), Leg(5.0, 10, 0.5f), Leg(0.0, 10, 0f), Leg(150.0, 10, 15f)).forEach { leg ->
            val total = trip.drive(leg).totalFare
            assertTrue("expected $total > $previous", total > previous)
            previous = total
        }
    }

    @Test
    fun `stop and go trip equals the sum of its legs`() {
        val moving1 = Leg(meters = mile, seconds = 120, speed = 13.4f) // 1 mi at the distance rate
        val stopped = Leg(meters = 0.0, seconds = 120, speed = 0f)     // 2 min waiting
        val moving2 = Leg(meters = mile / 2, seconds = 60, speed = 13.4f) // 0.5 mi
        val creeping = Leg(meters = 60.0, seconds = 60, speed = 1f)    // 1 min below threshold, 60 m not billed

        val trip = Trip()
        listOf(moving1, stopped, moving2).forEach { trip.drive(it) }
        val whole = trip.drive(creeping)

        // 3.30 flag + 2.50 + 1.40 + 1.25 + 0.70
        assertEquals(9.15, whole.totalFare, 0.01)

        // Each leg priced on its own from a fresh trip, minus the flag drop, sums to the same total.
        val legsOnly = listOf(moving1, stopped, moving2, creeping).sumOf { leg ->
            val single = calculator.fareAfterOneTick(pricing(), leg.meters, leg.seconds.toLong(), leg.speed, emptyList())
            single.totalFare - single.baseFare
        }
        assertEquals(3.30 + legsOnly, whole.totalFare, 0.01)
        assertEquals(3.75, whole.distanceFare, 0.01)
        assertEquals(2.10, whole.timeFare, 0.01)
    }

    @Test
    fun `distance covered below the threshold is not billed when speed rises again`() {
        val trip = Trip()
        trip.drive(Leg(meters = 500.0, seconds = 500, speed = 1f)) // creeping: billed by time only
        val after = trip.drive(Leg(meters = 100.0, seconds = 10, speed = 10f))

        // Only the 100 m travelled at speed is billed, not the 600 m cumulative odometer.
        assertEquals(100.0 / mile * 2.50, after.distanceFare, 0.001)
        assertEquals(500 / 60.0 * 0.70, after.timeFare, 0.001)
    }

    @Test
    fun `repeating the same cumulative reading does not charge twice`() {
        val trip = Trip()
        val first = trip.reading(mile, 60_000L, 20f)
        val again = trip.reading(mile, 60_000L, 20f)
        val stoppedAgain = trip.reading(mile, 60_000L, 0f)

        assertEquals(first.totalFare, again.totalFare, 1e-9)
        assertEquals(first.totalFare, stoppedAgain.totalFare, 1e-9)
    }

    @Test
    fun `readings that go backwards never reduce the fare or bill the same distance twice`() {
        val trip = Trip()
        val ahead = trip.reading(mile, 60_000L, 20f)
        val back = trip.reading(mile / 2, 30_000L, 20f)
        assertEquals(ahead.totalFare, back.totalFare, 1e-9)

        // Returning to the old odometer position is not new distance.
        val recovered = trip.reading(mile, 60_000L, 20f)
        assertEquals(ahead.totalFare, recovered.totalFare, 1e-9)

        val onward = trip.reading(mile * 2, 120_000L, 20f)
        assertEquals(ahead.totalFare + 2.50, onward.totalFare, 0.01)
    }

    @Test
    fun `one second ticks accumulate waiting time without truncation`() {
        val trip = Trip()
        var last = trip.drive(Leg(0.0, 0, 0f))
        repeat(90) { last = trip.drive(Leg(0.0, 1, 0f)) }

        // 90 s = 1.5 min * 0.70 = 1.05
        assertEquals(1.05, last.timeFare, 1e-9)
        assertEquals(3.30 + 1.05, last.totalFare, 1e-9)
    }

    @Test
    fun `speed exactly at the threshold is charged as distance`() {
        // KM city: 36 km/h is exactly 10 m/s.
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.KM, perKmRate = 2.00, speedThreshold = 36.0))
        val breakdown = trip.drive(Leg(meters = 100.0, seconds = 10, speed = 10f))

        assertEquals(0.1 * 2.00, breakdown.distanceFare, 0.001)
        assertEquals(0.0, breakdown.timeFare, 1e-9)
    }

    @Test
    fun `float speed rounded from the km threshold is charged as distance`() {
        // The debug panel builds speeds as kmhToMs(x).toFloat(); for 12 km/h that Float is
        // below the exact Double threshold, which used to bill the interval as waiting.
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.KM, perKmRate = 2.00, speedThreshold = 12.0))
        val speedAtThreshold = UnitConversions.kmhToMs(12.0).toFloat()
        val breakdown = trip.drive(Leg(meters = 100.0, seconds = 10, speed = speedAtThreshold))

        assertEquals(0.1 * 2.00, breakdown.distanceFare, 0.001)
        assertEquals(0.0, breakdown.timeFare, 1e-9)
    }

    @Test
    fun `float speed rounded from the mph threshold is charged as distance`() {
        // Same rounding case for a MILE city, where the threshold is read as mph.
        val trip = Trip(rates = pricing(speedThreshold = 12.0))
        val speedAtThreshold = UnitConversions.mphToMs(12.0).toFloat()
        val breakdown = trip.drive(Leg(meters = 100.0, seconds = 10, speed = speedAtThreshold))

        assertEquals(100.0 / mile * 2.50, breakdown.distanceFare, 0.001)
        assertEquals(0.0, breakdown.timeFare, 1e-9)
    }

    @Test
    fun `mile city reads the threshold as mph so 12 mph is the boundary`() {
        // 12 mph is about 5.36 m/s; 12 km/h (3.33 m/s) used to be the boundary for every city.
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0))
        val below = trip.drive(Leg(meters = 100.0, seconds = 60, speed = 5.3f))

        assertEquals(0.0, below.distanceFare, 1e-9)
        assertEquals(0.70, below.timeFare, 1e-9)

        val above = trip.drive(Leg(meters = 100.0, seconds = 10, speed = 5.4f))

        assertEquals(100.0 / mile * 2.50, above.distanceFare, 0.001)
        assertEquals(0.70, above.timeFare, 1e-9)
    }

    @Test
    fun `mile city speed between the km and mph readings of the threshold is waiting`() {
        // 4 m/s is about 8.9 mph: above 12 km/h but below 12 mph.
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0))
        val breakdown = trip.drive(Leg(meters = 240.0, seconds = 60, speed = 4f))

        assertEquals(0.0, breakdown.distanceFare, 1e-9)
        assertEquals(0.70, breakdown.timeFare, 1e-9)
    }

    @Test
    fun `km city keeps reading the threshold as km per hour`() {
        // 12 km/h is about 3.33 m/s: 3.3 m/s waits, 3.4 m/s bills distance.
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.KM, perKmRate = 2.00, speedThreshold = 12.0))
        val below = trip.drive(Leg(meters = 100.0, seconds = 60, speed = 3.3f))

        assertEquals(0.0, below.distanceFare, 1e-9)
        assertEquals(0.70, below.timeFare, 1e-9)

        val above = trip.drive(Leg(meters = 100.0, seconds = 10, speed = 3.4f))

        assertEquals(0.1 * 2.00, above.distanceFare, 0.001)
        assertEquals(0.70, above.timeFare, 1e-9)
    }

    @Test
    fun `km pricing accumulates distance and waiting together`() {
        val trip = Trip(rates = pricing(distanceUnit = DistanceUnit.KM, perKmRate = 2.00, speedThreshold = 10.0))
        trip.drive(Leg(meters = 1000.0, seconds = 100, speed = 10f))
        val breakdown = trip.drive(Leg(meters = 0.0, seconds = 60, speed = 0f))

        assertEquals(2.00, breakdown.distanceFare, 0.001)
        assertEquals(0.70, breakdown.timeFare, 0.001)
        assertEquals(3.30 + 2.00 + 0.70, breakdown.totalFare, 0.001)
    }

    @Test
    fun `flag drop is charged from the first reading with nothing else`() {
        val trip = Trip(rates = pricing(baseFare = 5.00, minimumFare = 0.0))
        val breakdown = trip.drive(Leg(0.0, 0, 20f))

        assertEquals(5.00, breakdown.baseFare, 0.001)
        assertEquals(0.0, breakdown.distanceFare, 0.001)
        assertEquals(0.0, breakdown.timeFare, 0.001)
        assertEquals(5.00, breakdown.totalFare, 0.001)
    }

    @Test
    fun `minimum fare holds the total until the metered fare passes it and stays monotonic`() {
        val trip = Trip(rates = pricing(minimumFare = 10.0))
        val totals = mutableListOf(trip.drive(Leg(0.0, 0, 20f)).totalFare)
        repeat(6) { totals += trip.drive(Leg(meters = mile / 2, seconds = 60, speed = 13.4f)).totalFare }

        // base 3.30 + 1.25 per half mile: 4.55, 5.80, 7.05, 8.30, 9.55, then 10.80 beyond the minimum.
        assertEquals(10.0, totals[0], 0.001)
        assertEquals(10.0, totals[5], 0.001)
        assertEquals(10.80, totals[6], 0.01)
        totals.zipWithNext().forEach { (a, b) -> assertTrue(b >= a) }
    }

    @Test
    fun `minimum fare applies after surcharges`() {
        val trip = Trip(
            rates = pricing(minimumFare = 10.0),
            surcharges = listOf(surcharge(value = 2.00))
        )
        val breakdown = trip.drive(Leg(0.0, 0, 20f))

        // 3.30 + 2.00 = 5.30 is below the minimum.
        assertEquals(2.00, breakdown.surcharges, 0.001)
        assertEquals(10.0, breakdown.totalFare, 0.001)
    }

    @Test
    fun `percentage surcharge tracks the running subtotal as it grows`() {
        val trip = Trip(surcharges = listOf(surcharge(type = SurchargeType.PERCENTAGE, value = 10.0)))

        val first = trip.drive(Leg(meters = mile, seconds = 60, speed = 20f))
        // subtotal 3.30 + 2.50 = 5.80
        assertEquals(0.58, first.surcharges, 0.001)
        assertEquals(6.38, first.totalFare, 0.001)

        val second = trip.drive(Leg(meters = 0.0, seconds = 120, speed = 0f))
        // subtotal 5.80 + 1.40 waiting = 7.20
        assertEquals(0.72, second.surcharges, 0.001)
        assertEquals(7.92, second.totalFare, 0.001)
    }

    @Test
    fun `percentage surcharge is not applied to fixed surcharges`() {
        val trip = Trip(surcharges = listOf(
            surcharge(id = 1, value = 2.00),
            surcharge(id = 2, type = SurchargeType.PERCENTAGE, value = 10.0)
        ))
        val breakdown = trip.drive(Leg(meters = mile, seconds = 60, speed = 20f))

        // 10% of 5.80 only, plus the 2.00 flat fee.
        assertEquals(2.58, breakdown.surcharges, 0.001)
        assertEquals(8.38, breakdown.totalFare, 0.001)
    }

    @Test
    fun `a surcharge keeps applying after its time window closes mid trip`() {
        val clock = MutableClock(Instant.parse("2026-07-10T14:30:00Z"))
        val afternoon = surcharge(id = 7, value = 2.00, startTime = "14:00", endTime = "15:00")
        val trip = Trip(calc = FareCalculator(clock), surcharges = listOf(afternoon))

        val inside = trip.drive(Leg(meters = 200.0, seconds = 30, speed = 10f))
        assertEquals(2.00, inside.surcharges, 0.001)

        clock.now = Instant.parse("2026-07-10T15:30:00Z")
        val after = trip.drive(Leg(meters = 200.0, seconds = 30, speed = 10f))

        // Dropping the surcharge here would make TOTAL fall.
        assertEquals(2.00, after.surcharges, 0.001)
        assertTrue(after.totalFare >= inside.totalFare)
    }

    @Test
    fun `a percentage surcharge latched mid trip keeps growing with the subtotal after its window closes`() {
        val clock = MutableClock(Instant.parse("2026-07-10T14:30:00Z"))
        val afternoon = surcharge(id = 7, type = SurchargeType.PERCENTAGE, value = 10.0, startTime = "14:00", endTime = "15:00")
        val trip = Trip(calc = FareCalculator(clock), surcharges = listOf(afternoon))

        trip.drive(Leg(meters = mile, seconds = 60, speed = 20f))
        clock.now = Instant.parse("2026-07-10T16:00:00Z")
        val after = trip.drive(Leg(meters = mile, seconds = 60, speed = 20f))

        // subtotal 3.30 + 2 * 2.50 = 8.30; 10% = 0.83
        assertEquals(0.83, after.surcharges, 0.001)
    }

    @Test
    fun `a surcharge whose window opens mid trip applies once and only once`() {
        val clock = MutableClock(Instant.parse("2026-07-10T14:30:00Z"))
        val evening = surcharge(id = 8, value = 3.00, startTime = "15:00", endTime = "16:00")
        val trip = Trip(calc = FareCalculator(clock), surcharges = listOf(evening))

        val before = trip.drive(Leg(meters = 200.0, seconds = 30, speed = 10f))
        assertEquals(0.0, before.surcharges, 0.001)

        clock.now = Instant.parse("2026-07-10T15:30:00Z")
        trip.drive(Leg(meters = 200.0, seconds = 30, speed = 10f))
        val later = trip.drive(Leg(meters = 200.0, seconds = 30, speed = 10f))

        assertEquals(3.00, later.surcharges, 0.001)
    }

    @Test
    fun `included initial distance is covered by flag drop and not billed as distance`() {
        // Tokyo: ¥500 flag drop includes first 1.0 km; ¥431/km after that.
        val tokyo = pricing(
            distanceUnit = DistanceUnit.KM,
            baseFare = 500.0,
            perKmRate = 431.0,
            perMinuteWait = 70.59,
            minimumFare = 500.0,
            speedThreshold = 10.0,
            includedInitialDistanceMeters = 1000.0
        )
        val trip = Trip(rates = tokyo)

        val withinIncluded = trip.drive(Leg(meters = 600.0, seconds = 60, speed = 10f))
        assertEquals(0.0, withinIncluded.distanceFare, 0.001)
        assertEquals(500.0, withinIncluded.totalFare, 0.001)

        // Crossing 1000 m to 1232 m bills only the 232 m beyond the included 1000 m.
        val pastIncluded = trip.drive(Leg(meters = 632.0, seconds = 63, speed = 10f))
        assertEquals(0.232 * 431.0, pastIncluded.distanceFare, 0.01)
        assertEquals(500.0 + 0.232 * 431.0, pastIncluded.totalFare, 0.01)

        // Subsequent distance is billed in full.
        val further = trip.drive(Leg(meters = 1000.0, seconds = 100, speed = 10f))
        assertEquals(1.232 * 431.0, further.distanceFare, 0.01)
    }

    @Test
    fun `included initial distance split across many ticks matches single tick and stays monotonic`() {
        val sf = pricing(
            distanceUnit = DistanceUnit.MILE,
            baseFare = 4.15,
            perMileRate = 3.25,
            perMinuteWait = 0.65,
            minimumFare = 4.15,
            speedThreshold = 12.0,
            includedInitialDistanceMeters = 321.87 // 1/5 mile
        )
        val multiTick = Trip(rates = sf)
        var previous = multiTick.drive(Leg(0.0, 0, 10f))
        // 16 ticks of 100 m = 1600 m total, crossing 321.87 m during tick 4.
        repeat(16) {
            val current = multiTick.drive(Leg(meters = 100.0, seconds = 10, speed = 10f))
            assertTrue("fare fell across included-distance boundary", current.totalFare >= previous.totalFare)
            previous = current
        }

        val singleTick = calculator.fareAfterOneTick(
            pricing = sf,
            distanceInMeters = 1600.0,
            durationInSeconds = 160L,
            currentSpeed = 10f,
            surcharges = emptyList()
        )
        assertEquals(singleTick.distanceFare, previous.distanceFare, 0.001)
        assertEquals(singleTick.totalFare, previous.totalFare, 0.001)
    }

    @Test
    fun `slow waiting inside included initial distance still bills waiting time and does not bill included distance`() {
        val tokyo = pricing(
            distanceUnit = DistanceUnit.KM,
            baseFare = 500.0,
            perKmRate = 431.0,
            perMinuteWait = 60.0,
            minimumFare = 500.0,
            speedThreshold = 10.0,
            includedInitialDistanceMeters = 1000.0
        )
        val trip = Trip(rates = tokyo)
        val waiting = trip.drive(Leg(meters = 200.0, seconds = 60, speed = 1f))
        assertEquals(0.0, waiting.distanceFare, 0.001)
        assertEquals(60.0, waiting.timeFare, 0.001)

        // Speeding up from 200 m to 1500 m bills only 500 m (beyond 1000 m).
        val moving = trip.drive(Leg(meters = 1300.0, seconds = 130, speed = 10f))
        assertEquals(0.5 * 431.0, moving.distanceFare, 0.01)
        assertEquals(60.0, moving.timeFare, 0.001)
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }
}
