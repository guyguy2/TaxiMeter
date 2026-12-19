package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.domain.models.TripRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TripSummaryFormatterTest {

    @Test
    fun formatCurrencyAmount_usesZeroDecimalsForYenAndTwoForUsd() {
        assertEquals("¥1,250", TripSummaryFormatter.formatCurrencyAmount(1250.4, "¥", Locale.US))
        assertEquals("$18.50", TripSummaryFormatter.formatCurrencyAmount(18.5, "$", Locale.US))
        assertEquals("-$2.25", TripSummaryFormatter.formatCurrencyAmount(-2.25, "$", Locale.US))
    }

    @Test
    fun formatDifference_formatsPositiveNegativeAndZero() {
        assertEquals("+$2.50", TripSummaryFormatter.formatDifference(22.50, 20.00, "$", Locale.US))
        assertEquals("-$1.25", TripSummaryFormatter.formatDifference(18.75, 20.00, "$", Locale.US))
        assertEquals("$0.00", TripSummaryFormatter.formatDifference(20.00, 20.00, "$", Locale.US))
    }

    @Test
    fun formatDistance_respectsUnit() {
        assertEquals("1.00 mi", TripSummaryFormatter.formatDistance(1609.344, DistanceUnit.MILE, Locale.US))
        assertEquals("2.50 km", TripSummaryFormatter.formatDistance(2500.0, DistanceUnit.KM, Locale.US))
    }

    @Test
    fun formatDurationSeconds_handlesMinutesAndHours() {
        assertEquals("04:05", TripSummaryFormatter.formatDurationSeconds(245))
        assertEquals("1:02:03", TripSummaryFormatter.formatDurationSeconds(3723))
        assertEquals("00:00", TripSummaryFormatter.formatDurationSeconds(-10))
    }

    @Test
    fun buildSurchargesDetail_includesFixedAndPercentageAmounts() {
        val rules = listOf(
            SurchargeRule(
                id = 1,
                cityId = 1,
                name = "Night",
                type = SurchargeType.FIXED,
                value = 1.0,
                startTime = null,
                endTime = null,
                daysOfWeek = null
            ),
            SurchargeRule(
                id = 2,
                cityId = 1,
                name = "Peak",
                type = SurchargeType.PERCENTAGE,
                value = 10.0,
                startTime = null,
                endTime = null,
                daysOfWeek = null
            )
        )
        val detail = TripSummaryFormatter.buildSurchargesDetail(rules, subtotal = 20.0, currencySymbol = "$", locale = Locale.US)
        assertTrue(detail.contains("Night: +$1.00"))
        assertTrue(detail.contains("Peak (10%): +$2.00"))
    }

    @Test
    fun buildShareSummary_containsBreakdownAndOptionalActualPaid() {
        val trip = TripRecord(
            id = 5,
            cityId = 1,
            startTime = 1_700_000_000_000L,
            endTime = 1_700_000_600_000L,
            totalDistance = 3218.688,
            totalDuration = 600,
            totalFare = 14.50,
            startLatitude = 40.7,
            startLongitude = -74.0,
            endLatitude = 40.75,
            endLongitude = -73.98,
            baseFare = 3.00,
            distanceFare = 7.00,
            waitingFare = 2.00,
            surchargesFare = 2.50,
            surchargesDetail = "Congestion: +$2.50",
            actualPaidAmount = 17.00
        )

        val text = TripSummaryFormatter.buildShareSummary(trip, "New York City", "$", DistanceUnit.MILE, Locale.US)
        assertTrue(text.contains("New York City"))
        assertTrue(text.contains("2.00 mi"))
        assertTrue(text.contains("10:00"))
        assertTrue(text.contains("Base fare: $3.00"))
        assertTrue(text.contains("Congestion: +$2.50"))
        assertTrue(text.contains("Estimated total: $14.50"))
        assertTrue(text.contains("Actually paid: $17.00"))
        assertTrue(text.contains("Difference: +$2.50"))
        assertTrue(text.contains("Estimate only"))

        val withoutPaid = TripSummaryFormatter.buildShareSummary(trip.copy(actualPaidAmount = null), "New York City", "$", DistanceUnit.MILE, Locale.US)
        assertFalse(withoutPaid.contains("Actually paid:"))
    }
}
