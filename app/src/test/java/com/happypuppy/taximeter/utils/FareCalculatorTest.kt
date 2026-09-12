package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.LocalDateTime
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
        distanceUnit: String = "MILE",
        baseFare: Double = 3.30,
        perMileRate: Double = 2.50,
        perKmRate: Double = 1.55,
        perMinuteWait: Double = 0.70,
        minimumFare: Double = 3.30,
        speedThreshold: Double = 12.0
    ): CityPricing = CityPricing(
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
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun surcharge(
        name: String = "Fee",
        type: String = "FIXED",
        value: Double = 2.00,
        startTime: String? = null,
        endTime: String? = null,
        daysOfWeek: String? = null,
        isActive: Boolean = true
    ): Surcharge = Surcharge(
        id = 1,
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
        val breakdown = calculator.calculateFare(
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
        val breakdown = calculator.calculateFare(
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
        // currentSpeed in m/s; threshold 12 km/h -> ~3.33 m/s. 1.0 m/s is below.
        val breakdown = calculator.calculateFare(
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
        val breakdown = calculator.calculateFare(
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
        val breakdown = calculator.calculateFare(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge(name = "Night", type = "PERCENTAGE", value = 10.0))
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
        val breakdown = calculator.calculateFare(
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
        val breakdown = calculator.calculateFare(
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
        val breakdown = calculator.calculateFare(
            pricing = pricing(distanceUnit = "KM", perKmRate = 2.00, speedThreshold = 10.0),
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

        val breakdown = calculator.calculateFare(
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

        val breakdown = calculator.calculateFare(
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

        val breakdown = calculator.calculateFare(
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

        val breakdown = calculator.calculateFare(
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

        val breakdown = calc.calculateFare(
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

        val breakdown = calculator.calculateFare(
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
        val breakdown = live.calculateFare(
            pricing = pricing(),
            distanceInMeters = 0.0,
            durationInSeconds = 0L,
            currentSpeed = 20f,
            surcharges = emptyList()
        )
        assertEquals(3.30, breakdown.totalFare, 0.001)
    }
}
