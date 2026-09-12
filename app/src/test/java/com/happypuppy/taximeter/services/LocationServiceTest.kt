package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.fakes.FakeFusedLocationProviderClient
import org.junit.Assert.assertFalse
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
}
