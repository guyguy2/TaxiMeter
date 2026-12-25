package com.happypuppy.taximeter.services

import android.os.Looper
import com.happypuppy.taximeter.fakes.FakeFusedLocationProviderClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs on the JVM with `unitTests.isReturnDefaultValues = true`, so
 * `HandlerThread` / `Looper` and `Log.w` are no-ops.
 */
class LocationServiceTest {

    private class FakeLooperHandle : CallbackLooperHandle {
        override val looper: Looper? = null
        var quitCalls = 0
            private set

        override fun quit() {
            quitCalls++
        }
    }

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
    fun `startLocationUpdates creates a background looper handle and stopLocationUpdates quits it`() {
        val handles = mutableListOf<FakeLooperHandle>()
        val capturing = FakeFusedLocationProviderClient.CapturingClient()
        val service = LocationService(
            fusedLocationClient = capturing.client,
            startCallbackLooper = { FakeLooperHandle().also { handles.add(it) } }
        )

        assertTrue(service.startLocationUpdates())
        assertEquals(1, handles.size)
        assertNotNull(capturing.lastCallback)
        assertEquals(0, handles.single().quitCalls)

        // Calling start again while active reuses the running background looper.
        assertTrue(service.startLocationUpdates())
        assertEquals(1, handles.size)

        service.stopLocationUpdates()
        assertEquals(1, handles.single().quitCalls)
    }

    @Test
    fun `security exception releases the newly created looper handle immediately`() {
        val handles = mutableListOf<FakeLooperHandle>()
        val service = LocationService(
            fusedLocationClient = FakeFusedLocationProviderClient.withoutPermission(),
            startCallbackLooper = { FakeLooperHandle().also { handles.add(it) } }
        )

        assertFalse(service.startLocationUpdates())
        assertEquals(1, handles.size)
        assertEquals(1, handles.single().quitCalls)
    }

    @Test
    fun `startLocationUpdates returns false without creating looper handle when permission check fails`() = runTest {
        val handles = mutableListOf<FakeLooperHandle>()
        val service = LocationService(
            fusedLocationClient = FakeFusedLocationProviderClient.noOp(),
            startCallbackLooper = { FakeLooperHandle().also { handles.add(it) } },
            hasLocationPermission = { false }
        )

        assertFalse(service.startLocationUpdates())
        assertEquals(0, handles.size)
        assertNull(service.getLastKnownLocation())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `async registration failure releases looper handle and emits locationAvailability false`() = runTest {
        val handles = mutableListOf<FakeLooperHandle>()
        val service = LocationService(
            fusedLocationClient = FakeFusedLocationProviderClient.failingAsync(),
            startCallbackLooper = { FakeLooperHandle().also { handles.add(it) } }
        )
        val availabilityEvents = mutableListOf<Boolean>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            service.locationAvailability.collect { availabilityEvents.add(it) }
        }

        assertTrue(service.startLocationUpdates())
        assertEquals(1, handles.size)
        assertEquals(1, handles.single().quitCalls)
        assertEquals(listOf(false), availabilityEvents)
        collector.cancel()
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
