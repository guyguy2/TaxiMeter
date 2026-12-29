package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateValidatorTest {

    private fun validUsDraft() = RateDraft(
        baseFare = "3.00",
        distanceUnit = DistanceUnit.MILE,
        perDistanceRate = "3.50",
        perMinuteWait = "0.70",
        speedThreshold = "12",
        minimumFare = "3.00",
        includedInitialDistanceMeters = "0"
    )

    private fun validTokyoDraft() = RateDraft(
        baseFare = "500",
        distanceUnit = DistanceUnit.KM,
        perDistanceRate = "431",
        perMinuteWait = "70.59",
        speedThreshold = "10",
        minimumFare = "500",
        includedInitialDistanceMeters = "1096"
    )

    @Test
    fun `valid US draft with fixed surcharge passes validation`() {
        val surcharges = listOf(
            SurchargeDraft(
                localId = 1,
                name = "TLC Improvement Surcharge",
                type = SurchargeType.FIXED,
                value = "1.00"
            )
        )

        val result = RateValidator.validate(validUsDraft(), surcharges)

        assertTrue(result.isValid)
        assertTrue(result.fieldErrors.isEmpty())
        assertTrue(result.surchargeErrors.isEmpty())
    }

    @Test
    fun `valid Tokyo JPY draft with overnight percentage surcharge passes validation`() {
        val surcharges = listOf(
            SurchargeDraft(
                localId = 1,
                name = "Late-Night Surcharge",
                type = SurchargeType.PERCENTAGE,
                value = "20",
                startTime = "22:00",
                endTime = "05:00",
                daysOfWeek = "1,2,3,4,5,6,7"
            )
        )

        val result = RateValidator.validate(validTokyoDraft(), surcharges)

        assertTrue(result.isValid)
    }

    @Test
    fun `exact boundary values are accepted`() {
        val draft = RateDraft(
            baseFare = "100000",
            distanceUnit = DistanceUnit.KM,
            perDistanceRate = "0",
            perMinuteWait = "100000",
            speedThreshold = "200",
            minimumFare = "0",
            includedInitialDistanceMeters = "50000"
        )
        val surcharges = listOf(
            SurchargeDraft(localId = 1, name = "Max Fixed", type = SurchargeType.FIXED, value = "100000"),
            SurchargeDraft(
                localId = 2,
                name = "Max Percent",
                type = SurchargeType.PERCENTAGE,
                value = "500",
                startTime = "00:00",
                endTime = "23:59",
                daysOfWeek = "1, 7"
            )
        )

        val result = RateValidator.validate(draft, surcharges)

        assertTrue(result.isValid)
    }

    @Test
    fun `negative values fail for every rate field`() {
        val draft = RateDraft(
            baseFare = "-1",
            distanceUnit = DistanceUnit.MILE,
            perDistanceRate = "-0.5",
            perMinuteWait = "-0.1",
            speedThreshold = "-5",
            minimumFare = "-3",
            includedInitialDistanceMeters = "-100"
        )

        val result = RateValidator.validate(draft, emptyList())

        assertFalse(result.isValid)
        assertEquals(RateField.entries.toSet(), result.fieldErrors.keys)
        assertTrue(result.fieldErrors.values.all { it == RateValidationError.NegativeNumber })
    }

    @Test
    fun `non-numeric and blank values fail for every rate field`() {
        val draft = RateDraft(
            baseFare = "",
            distanceUnit = DistanceUnit.MILE,
            perDistanceRate = "abc",
            perMinuteWait = "NaN",
            speedThreshold = "Infinity",
            minimumFare = "  ",
            includedInitialDistanceMeters = "12.3.4"
        )

        val result = RateValidator.validate(draft, emptyList())

        assertFalse(result.isValid)
        assertEquals(
            mapOf(
                RateField.BASE_FARE to RateValidationError.FieldRequired(RateField.BASE_FARE),
                RateField.PER_DISTANCE_RATE to RateValidationError.InvalidNumber,
                RateField.PER_MINUTE_WAIT to RateValidationError.InvalidNumber,
                RateField.SPEED_THRESHOLD to RateValidationError.InvalidNumber,
                RateField.MINIMUM_FARE to RateValidationError.FieldRequired(RateField.MINIMUM_FARE),
                RateField.INCLUDED_INITIAL_DISTANCE to RateValidationError.InvalidNumber
            ),
            result.fieldErrors
        )
    }

    @Test
    fun `out-of-range values above maximum fail for every rate field`() {
        val draft = RateDraft(
            baseFare = "100000.01",
            distanceUnit = DistanceUnit.KM,
            perDistanceRate = "100001",
            perMinuteWait = "150000",
            speedThreshold = "200.1",
            minimumFare = "100000.5",
            includedInitialDistanceMeters = "50001"
        )

        val result = RateValidator.validate(draft, emptyList())

        assertFalse(result.isValid)
        assertEquals(
            mapOf(
                RateField.BASE_FARE to RateValidationError.ExceedsMaximum("100000"),
                RateField.PER_DISTANCE_RATE to RateValidationError.ExceedsMaximum("100000"),
                RateField.PER_MINUTE_WAIT to RateValidationError.ExceedsMaximum("100000"),
                RateField.SPEED_THRESHOLD to RateValidationError.ExceedsMaximum("200"),
                RateField.MINIMUM_FARE to RateValidationError.ExceedsMaximum("100000"),
                RateField.INCLUDED_INITIAL_DISTANCE to RateValidationError.ExceedsMaximum("50000")
            ),
            result.fieldErrors
        )
    }

    @Test
    fun `blank surcharge name is rejected`() {
        val surcharges = listOf(
            SurchargeDraft(localId = 7, name = "   ", type = SurchargeType.FIXED, value = "2.50")
        )

        val result = RateValidator.validate(validUsDraft(), surcharges)

        assertFalse(result.isValid)
        assertEquals(RateValidationError.SurchargeNameRequired, result.surchargeErrors[7])
    }

    @Test
    fun `invalid surcharge values are rejected for fixed and percentage types`() {
        val surcharges = listOf(
            SurchargeDraft(localId = 1, name = "Negative Fixed", type = SurchargeType.FIXED, value = "-1"),
            SurchargeDraft(localId = 2, name = "Too High Fixed", type = SurchargeType.FIXED, value = "100001"),
            SurchargeDraft(localId = 3, name = "Too High Percent", type = SurchargeType.PERCENTAGE, value = "500.1"),
            SurchargeDraft(localId = 4, name = "Text Percent", type = SurchargeType.PERCENTAGE, value = "twenty"),
            SurchargeDraft(localId = 5, name = "Blank Fixed", type = SurchargeType.FIXED, value = " "),
            SurchargeDraft(localId = 6, name = "Blank Percent", type = SurchargeType.PERCENTAGE, value = "")
        )

        val result = RateValidator.validate(validUsDraft(), surcharges)

        assertFalse(result.isValid)
        assertEquals(
            mapOf(
                1 to RateValidationError.NegativeNumber,
                2 to RateValidationError.ExceedsMaximum("100000"),
                3 to RateValidationError.ExceedsMaximum("500"),
                4 to RateValidationError.InvalidNumber,
                5 to RateValidationError.SurchargeValueRequired(SurchargeType.FIXED),
                6 to RateValidationError.SurchargeValueRequired(SurchargeType.PERCENTAGE)
            ),
            result.surchargeErrors
        )
    }

    @Test
    fun `incomplete or malformed surcharge time windows are rejected`() {
        val surcharges = listOf(
            SurchargeDraft(localId = 1, name = "Only Start", type = SurchargeType.FIXED, value = "1", startTime = "20:00"),
            SurchargeDraft(localId = 2, name = "Only End", type = SurchargeType.FIXED, value = "1", endTime = "06:00"),
            SurchargeDraft(localId = 3, name = "Single Digit Hour", type = SurchargeType.FIXED, value = "1", startTime = "9:00", endTime = "17:00"),
            SurchargeDraft(localId = 4, name = "Bad Hour", type = SurchargeType.FIXED, value = "1", startTime = "24:00", endTime = "05:00"),
            SurchargeDraft(localId = 5, name = "Bad Minute", type = SurchargeType.FIXED, value = "1", startTime = "20:60", endTime = "05:00")
        )

        val result = RateValidator.validate(validUsDraft(), surcharges)

        assertFalse(result.isValid)
        assertEquals(
            mapOf(
                1 to RateValidationError.IncompleteTimeWindow,
                2 to RateValidationError.IncompleteTimeWindow,
                3 to RateValidationError.InvalidTimeWindowFormat,
                4 to RateValidationError.InvalidTimeWindowFormat,
                5 to RateValidationError.InvalidTimeWindowFormat
            ),
            result.surchargeErrors
        )
    }

    @Test
    fun `invalid daysOfWeek values are rejected`() {
        val surcharges = listOf(
            SurchargeDraft(localId = 1, name = "Zero Day", type = SurchargeType.FIXED, value = "1", daysOfWeek = "0,1,2"),
            SurchargeDraft(localId = 2, name = "Day Eight", type = SurchargeType.FIXED, value = "1", daysOfWeek = "1,8"),
            SurchargeDraft(localId = 3, name = "Text Days", type = SurchargeType.FIXED, value = "1", daysOfWeek = "Mon,Tue"),
            SurchargeDraft(localId = 4, name = "Trailing Comma", type = SurchargeType.FIXED, value = "1", daysOfWeek = "1,2,")
        )

        val result = RateValidator.validate(validUsDraft(), surcharges)

        assertFalse(result.isValid)
        assertEquals(setOf(1, 2, 3, 4), result.surchargeErrors.keys)
        assertTrue(result.surchargeErrors.values.all { it == RateValidationError.InvalidDaysOfWeek })
    }

    @Test
    fun `fromCity and fromRule populate clean numeric strings`() {
        val city = CityRate(
            id = 2,
            cityName = "Tokyo",
            countryCode = "JP",
            currency = "¥",
            baseFare = 500.0,
            perMileRate = 694.0,
            perKmRate = 431.0,
            perMinuteWait = 70.59,
            minimumFare = 500.0,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 10.0,
            includedInitialDistanceMeters = 1000.0
        )
        val rule = SurchargeRule(
            id = 5,
            cityId = 2,
            name = "Late Night",
            type = SurchargeType.PERCENTAGE,
            value = 20.0,
            startTime = "22:00",
            endTime = "05:00",
            daysOfWeek = "1,2,3,4,5,6,7",
            isActive = false
        )

        val draft = RateDraft.fromCity(city)
        val surchargeDraft = SurchargeDraft.fromRule(1, rule)

        assertEquals("500", draft.baseFare)
        assertEquals("431", draft.perDistanceRate)
        assertEquals("70.59", draft.perMinuteWait)
        assertEquals("10", draft.speedThreshold)
        assertEquals("1000", draft.includedInitialDistanceMeters)
        assertEquals("20", surchargeDraft.value)
        assertFalse(surchargeDraft.isActive)
        assertTrue(RateValidator.validate(draft, listOf(surchargeDraft)).isValid)
    }

    @Test
    fun `requireCityIdentity rejects blank city name, blank currency, and long currency`() {
        val blankIdentity = validUsDraft().copy(cityName = "   ", currency = "")
        val resultBlank = RateValidator.validate(blankIdentity, emptyList(), requireCityIdentity = true)

        assertFalse(resultBlank.isValid)
        assertEquals(RateValidationError.CityNameRequired, resultBlank.cityNameError)
        assertEquals(RateValidationError.CurrencyRequired, resultBlank.currencyError)

        val longCurrency = validUsDraft().copy(cityName = "Austin", currency = "TOOLONG")
        val resultLong = RateValidator.validate(longCurrency, emptyList(), requireCityIdentity = true)

        assertFalse(resultLong.isValid)
        assertEquals(null, resultLong.cityNameError)
        assertEquals(
            RateValidationError.CurrencyTooLong(RateValidator.MAX_CURRENCY_LENGTH),
            resultLong.currencyError
        )

        val validCustom = validUsDraft().copy(cityName = "Tel Aviv", countryCode = "IL", currency = "₪")
        assertTrue(RateValidator.validate(validCustom, emptyList(), requireCityIdentity = true).isValid)
    }
}
