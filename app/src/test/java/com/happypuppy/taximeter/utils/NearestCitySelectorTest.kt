package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NearestCitySelectorTest {

    private fun city(id: Int, name: String, lat: Double, lon: Double) = CityRate(
        id = id,
        cityName = name,
        countryCode = "US",
        currency = "$",
        baseFare = 3.0,
        perMileRate = 3.0,
        perKmRate = 1.86,
        perMinuteWait = 0.5,
        minimumFare = 3.0,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        latitude = lat,
        longitude = lon
    )

    private val nyc = city(1, "New York City", 40.7128, -74.0060)
    private val sf = city(2, "San Francisco", 37.7749, -122.4194)
    private val tokyo = city(3, "Tokyo", 35.6762, 139.6503)
    private val noCentroid = city(4, "Unknown", 0.0, 0.0)

    @Test
    fun `selects nearest city within radius`() {
        // Times Square, NYC (~4.9 km from NYC centroid)
        val match = NearestCitySelector.findNearestCity(40.7580, -73.9855, listOf(sf, tokyo, nyc, noCentroid))

        assertNotNull(match)
        assertEquals(nyc.id, match!!.city.id)
        assertEquals(true, match.distanceMeters < 10_000.0)
    }

    @Test
    fun `returns null when device is outside maximum radius of all supported cities`() {
        // Sydney, Australia - thousands of km from any supported city
        val match = NearestCitySelector.findNearestCity(-33.8688, 151.2093, listOf(nyc, sf, tokyo))

        assertNull(match)
    }

    @Test
    fun `ignores cities with unset zero centroid`() {
        val match = NearestCitySelector.findNearestCity(0.0, 0.0, listOf(noCentroid, nyc))

        assertNull(match)
    }

    @Test
    fun `orders picker with nearest city first then by distance`() {
        // Near San Francisco
        val cities = listOf(tokyo, nyc, sf)
        val distances = NearestCitySelector.distancesByCityId(37.78, -122.42, cities)
        val ordered = NearestCitySelector.orderCitiesForPicker(cities, nearestCityId = sf.id, distancesMeters = distances)

        assertEquals(listOf("San Francisco", "New York City", "Tokyo"), ordered.map { it.cityName })
    }

    @Test
    fun `orders picker alphabetically when no user distance is available`() {
        val ordered = NearestCitySelector.orderCitiesForPicker(
            cities = listOf(tokyo, nyc, sf),
            nearestCityId = null,
            distancesMeters = emptyMap()
        )

        assertEquals(listOf("New York City", "San Francisco", "Tokyo"), ordered.map { it.cityName })
    }
}
