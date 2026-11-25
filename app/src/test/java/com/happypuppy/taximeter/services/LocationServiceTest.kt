package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.fakes.FakeFusedLocationProviderClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs on the JVM with `unitTests.isReturnDefaultValues = true`, so
 * `Looper.getMainLooper()` and `Log.w` are no-ops.
 */
class LocationServiceTest {

    @Test
    fun `startLocationUpdates returns true when the client accepts the request`() {
        val service = LocationService(FakeFusedLocationProviderClient.noOp())

        assertTrue(service.startLocationUpdates())
    }

    @Test
    fun `startLocationUpdates returns false instead of throwing when permission is missing`() {
        val service = LocationService(FakeFusedLocationProviderClient.withoutPermission())

        // Regression for P0-2: previously the SecurityException escaped and crashed the app.
        assertFalse(service.startLocationUpdates())
    }

    @Test
    fun `gpsFixOf keeps the reported speed and accuracy`() {
        val fix = gpsFixOf(
            latitude = 51.5, longitude = -0.12, hasAccuracy = true, accuracy = 6.5f,
            timeMs = 1234L, hasSpeed = true, speed = 11.2f
        )

        assertEquals(51.5, fix.latitude, 0.0)
        assertEquals(-0.12, fix.longitude, 0.0)
        assertEquals(6.5f, fix.accuracyMeters, 0.0f)
        assertEquals(1234L, fix.timestampMs)
        assertEquals(11.2f, fix.speedMps!!, 0.0f)
    }

    @Test
    fun `gpsFixOf maps a missing speed to null and a missing accuracy to zero`() {
        val fix = gpsFixOf(
            latitude = 0.0, longitude = 0.0, hasAccuracy = false, accuracy = 25f,
            timeMs = 0L, hasSpeed = false, speed = 0f
        )

        assertNull(fix.speedMps)
        assertEquals(0f, fix.accuracyMeters, 0.0f)
    }
}
