package com.happypuppy.taximeter.data.database

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType
import org.junit.Assert.assertEquals
import org.junit.Test

class TaxiMeterTypeConvertersTest {

    private val converters = TaxiMeterTypeConverters()

    @Test
    fun `distanceUnit round-trips and falls back safely to KM for unknown values`() {
        assertEquals("MILE", converters.fromDistanceUnit(DistanceUnit.MILE))
        assertEquals("KM", converters.fromDistanceUnit(DistanceUnit.KM))
        assertEquals(DistanceUnit.MILE, converters.toDistanceUnit("MILE"))
        assertEquals(DistanceUnit.MILE, converters.toDistanceUnit("mile"))
        assertEquals(DistanceUnit.KM, converters.toDistanceUnit("KM"))
        assertEquals(DistanceUnit.KM, converters.toDistanceUnit(null))
        assertEquals(DistanceUnit.KM, converters.toDistanceUnit("UNKNOWN"))
    }

    @Test
    fun `surchargeType round-trips and falls back safely to FIXED for unknown values`() {
        assertEquals("FIXED", converters.fromSurchargeType(SurchargeType.FIXED))
        assertEquals("PERCENTAGE", converters.fromSurchargeType(SurchargeType.PERCENTAGE))
        assertEquals(SurchargeType.FIXED, converters.toSurchargeType("FIXED"))
        assertEquals(SurchargeType.PERCENTAGE, converters.toSurchargeType("PERCENTAGE"))
        assertEquals(SurchargeType.PERCENTAGE, converters.toSurchargeType("percentage"))
        assertEquals(SurchargeType.FIXED, converters.toSurchargeType(null))
        assertEquals(SurchargeType.FIXED, converters.toSurchargeType("OTHER"))
    }
}
