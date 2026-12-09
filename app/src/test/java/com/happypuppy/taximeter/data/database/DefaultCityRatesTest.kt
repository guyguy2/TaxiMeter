package com.happypuppy.taximeter.data.database

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCityRatesTest {

    @Test
    fun `default cities have unique names, valid units, positive rates, and one active city`() {
        val cities = DefaultCityRates.cities(nowMillis = 1_000L)

        assertEquals(13, cities.size)
        assertEquals(cities.size, cities.map { it.cityName }.distinct().size)
        assertEquals(1, cities.count { it.isActive })
        assertEquals("New York City", cities.single { it.isActive }.cityName)

        cities.forEach { city ->
            assertTrue("${city.cityName} unit must be MILE or KM", city.distanceUnit in setOf(DistanceUnit.MILE, DistanceUnit.KM))
            assertTrue("${city.cityName} baseFare must be > 0", city.baseFare > 0.0)
            assertTrue("${city.cityName} minimumFare >= baseFare", city.minimumFare >= city.baseFare)
            assertTrue("${city.cityName} perMinuteWait > 0", city.perMinuteWait > 0.0)
            assertTrue("${city.cityName} speedThreshold > 0", city.speedThreshold > 0.0)
            if (city.distanceUnit == DistanceUnit.MILE) {
                assertTrue("${city.cityName} perMileRate > 0", city.perMileRate > 0.0)
            } else {
                assertTrue("${city.cityName} perKmRate > 0", city.perKmRate > 0.0)
            }
        }
    }

    @Test
    fun `every default surcharge references a known city and valid type`() {
        val cityNames = DefaultCityRates.cities(0L).map { it.cityName }.toSet()
        val surcharges = DefaultCityRates.surcharges()

        assertTrue(surcharges.isNotEmpty())
        surcharges.forEach { surcharge ->
            assertTrue("Unknown city ${surcharge.cityName}", surcharge.cityName in cityNames)
            assertTrue("Invalid type ${surcharge.type}", surcharge.type in setOf(SurchargeType.FIXED, SurchargeType.PERCENTAGE))
            assertTrue("Non-positive value for ${surcharge.name}", surcharge.value > 0.0)
        }
    }
}
