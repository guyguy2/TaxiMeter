package com.happypuppy.taximeter.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitConversionsTest {

    @Test
    fun `constants keep the values the app has always used`() {
        assertEquals(1609.34, UnitConversions.METERS_PER_MILE, 0.0)
        assertEquals(3.6, UnitConversions.KMH_PER_MS, 0.0)
        assertEquals(0.44704, UnitConversions.MS_PER_MPH, 0.0)
    }

    @Test
    fun `one mile in meters converts to one mile`() {
        assertEquals(1.0, UnitConversions.metersToMiles(1609.34), 1e-9)
    }

    @Test
    fun `zero meters is zero miles`() {
        assertEquals(0.0, UnitConversions.metersToMiles(0.0), 0.0)
    }

    @Test
    fun `36 kmh is 10 meters per second`() {
        assertEquals(10.0, UnitConversions.kmhToMs(36.0), 1e-9)
    }

    @Test
    fun `60 mph is 26_8224 meters per second`() {
        assertEquals(26.8224, UnitConversions.mphToMs(60.0), 1e-9)
    }

    @Test
    fun `mph and kmh conversions agree on the same speed`() {
        // 1 mph = 1.609344 km/h; allow for the rounded mile constant.
        val viaMph = UnitConversions.mphToMs(10.0)
        val viaKmh = UnitConversions.kmhToMs(10.0 * 1.609344)
        assertEquals(viaMph, viaKmh, 1e-3)
    }
}
