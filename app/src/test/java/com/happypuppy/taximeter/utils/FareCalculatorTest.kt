package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [FareCalculator].
 *
 * The taxi meter UI splits the fare breakdown into three displayed values:
 *   FARE   = baseFare + distanceFare + timeFare
 *   EXTRAS = surcharges
 *   TOTAL  = totalFare
 *
 * These tests pin the breakdown shape so the digital display rows stay in sync
 * with [FareCalculator] output.
 */
class FareCalculatorTest {

    private lateinit var calculator: FareCalculator

    @Before
    fun setUp() {
        calculator = FareCalculator()
    }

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
        val surcharge = Surcharge(
            id = 1, cityId = 1, name = "Airport Fee", type = "FIXED", value = 2.00,
            startTime = null, endTime = null, daysOfWeek = null, isActive = true
        )

        val breakdown = calculator.calculateFare(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge)
        )

        assertEquals(2.00, breakdown.surcharges, 0.001)
        // base 3.30 + distance 2.50 + surcharge 2.00 = 7.80
        assertEquals(7.80, breakdown.totalFare, 0.01)
    }

    @Test
    fun `percentage surcharge applies to running total before surcharge`() {
        val surcharge = Surcharge(
            id = 1, cityId = 1, name = "Night", type = "PERCENTAGE", value = 10.0,
            startTime = null, endTime = null, daysOfWeek = null, isActive = true
        )

        val breakdown = calculator.calculateFare(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge)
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
        val surcharge = Surcharge(
            id = 1, cityId = 1, name = "Tip", type = "FIXED", value = 1.50,
            startTime = null, endTime = null, daysOfWeek = null, isActive = true
        )

        val breakdown = calculator.calculateFare(
            pricing = pricing(),
            distanceInMeters = 1609.34,
            durationInSeconds = 60L,
            currentSpeed = 20f,
            surcharges = listOf(surcharge)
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
}
