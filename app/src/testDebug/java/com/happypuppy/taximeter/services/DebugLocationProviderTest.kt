package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.fakes.FakeLocationProvider
import com.happypuppy.taximeter.fakes.GpsFixes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Debug-source-set only: [DebugLocationProvider] does not exist in release builds. */
@OptIn(ExperimentalCoroutinesApi::class)
class DebugLocationProviderTest {

    private val real = FakeLocationProvider()
    private val provider = DebugLocationProvider(real)

    private fun TestScope.collect(flow: Flow<GpsFix>): List<GpsFix> {
        val received = mutableListOf<GpsFix>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.toList(received) }
        return received
    }

    @Test
    fun `real fixes pass through while debug mode is off`() = runTest {
        val received = collect(provider.locationUpdates)
        val fix = GpsFixes.fix()

        real.emit(fix)

        assertEquals(1, received.size)
        assertSame(fix, received.single())
    }

    @Test
    fun `real fixes are dropped while debug mode is on`() = runTest {
        val received = collect(provider.locationUpdates)
        provider.enableDebugMode(true)

        real.emit(GpsFixes.fix())

        assertTrue(received.isEmpty())
    }

    @Test
    fun `enabling debug mode stops real updates`() {
        provider.enableDebugMode(true)

        assertTrue(provider.isInDebugMode())
        assertEquals(1, real.stopCalls)
    }

    @Test
    fun `disabling debug mode does not stop real updates`() {
        provider.enableDebugMode(false)

        assertFalse(provider.isInDebugMode())
        assertEquals(0, real.stopCalls)
    }

    @Test
    fun `setDebugLocationData emits a simulated fix and records the reading`() = runTest {
        val received = collect(provider.locationUpdates)
        provider.enableDebugMode(true)

        provider.setDebugLocationData(speed = 12.5f, distance = 300.0)

        assertEquals(1, received.size)
        val data = provider.getCurrentLocationData()
        assertEquals(12.5f, data.speed, 0.0f)
        assertEquals(300.0, data.distance, 0.0)
    }

    @Test
    fun `setDebugLocationData is ignored while debug mode is off`() = runTest {
        val received = collect(provider.locationUpdates)

        provider.setDebugLocationData(speed = 12.5f, distance = 300.0)

        assertTrue(received.isEmpty())
        assertEquals(0.0, provider.getCurrentLocationData().distance, 0.0)
    }

    @Test
    fun `lifecycle calls are delegated to the real provider`() {
        assertTrue(provider.startLocationUpdates())
        provider.stopLocationUpdates()

        assertEquals(1, real.startCalls)
        assertEquals(1, real.stopCalls)
    }

    @Test
    fun `location availability passes through when debug mode is off and is filtered when on`() = runTest {
        val received = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            provider.locationAvailability.toList(received)
        }

        real.emitAvailability(false)
        provider.enableDebugMode(true)
        real.emitAvailability(true)
        provider.enableDebugMode(false)
        real.emitAvailability(true)

        assertEquals(listOf(false, true), received)
    }
}
