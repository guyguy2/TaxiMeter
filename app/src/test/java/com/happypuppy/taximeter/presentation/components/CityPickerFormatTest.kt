package com.happypuppy.taximeter.presentation.components

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Verifies CityPicker rate and distance formatting respects the active Locale (Audit F7)
 * rather than hardcoding Locale.US.
 */
class CityPickerFormatTest {

    private val berlin = CityRate(
        id = 10,
        cityName = "Berlin",
        countryCode = "DE",
        currency = "€",
        baseFare = 4.30,
        perMileRate = 4.02,
        perKmRate = 2.50,
        perMinuteWait = 0.65,
        minimumFare = 4.30,
        distanceUnit = DistanceUnit.KM,
        speedThreshold = 10.0
    )

    @Test
    fun formatRateSummary_respectsLocaleDefaultAndExplicitLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val germanSummary = formatRateSummary(berlin, distanceMeters = 1_500.0)
            assertTrue("Expected comma decimal for base fare in de_DE: $germanSummary", germanSummary.contains("€4,30"))
            assertTrue("Expected comma decimal for km rate in de_DE: $germanSummary", germanSummary.contains("€2,50"))
            assertTrue("Expected comma decimal for distance in de_DE: $germanSummary", germanSummary.contains("1,5 km away"))

            Locale.setDefault(Locale.US)
            val usSummary = formatRateSummary(berlin, distanceMeters = 1_500.0)
            assertTrue("Expected dot decimal for base fare in en_US: $usSummary", usSummary.contains("€4.30"))
            assertTrue("Expected dot decimal for distance in en_US: $usSummary", usSummary.contains("1.5 km away"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun formatDistanceAwayNumber_formatsMilesAndKmWithLocale() {
        assertTrue(formatDistanceAwayNumber(DistanceUnit.KM, 2_300.0, Locale.FRANCE) == "2,3")
        assertTrue(formatDistanceAwayNumber(DistanceUnit.MILE, 1_609.344, Locale.US) == "1.0")
    }
}
