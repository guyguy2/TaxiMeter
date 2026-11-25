package com.happypuppy.taximeter.presentation.viewmodels

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.fakes.FakeCityPricingDao
import com.happypuppy.taximeter.fakes.FakeLocationProvider
import com.happypuppy.taximeter.fakes.FakeSurchargeDao
import com.happypuppy.taximeter.fakes.FakeTripHistoryDao
import com.happypuppy.taximeter.fakes.SchedulerClock
import com.happypuppy.taximeter.services.DebugLocationProvider
import com.happypuppy.taximeter.utils.FareCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Debug-source-set only: drives the ViewModel's debug override through the real
 * [DebugLocationProvider] (the ViewModel tests in src/test use a fake controller).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DebugOverrideWithDecoratorTest {

    private val cityDao = FakeCityPricingDao()
    private val real = FakeLocationProvider()
    private val decorator = DebugLocationProvider(real)

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val city = CityPricing(
            id = 1, cityName = "New York City", countryCode = "US", isActive = true, currency = "$",
            baseFare = 3.30, perMileRate = 2.50, perKmRate = 1.55, perMinuteWait = 0.70,
            minimumFare = 3.30, distanceUnit = "MILE", speedThreshold = 12.0, createdAt = 0L, updatedAt = 0L
        )
        cityDao.cities.value = listOf(city)
        cityDao.activeCity.value = city
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = TaxiMeterViewModel(
        cityPricingDao = cityDao,
        surchargeDao = FakeSurchargeDao(),
        tripHistoryDao = FakeTripHistoryDao(),
        locationProvider = decorator,
        debugLocation = decorator,
        fareCalculator = FareCalculator(Clock.fixed(Instant.parse("2026-07-10T14:30:00Z"), ZoneOffset.UTC)),
        clock = SchedulerClock(dispatcher.scheduler)
    )

    @Test
    fun `debug distance reaches the trip through the real decorator`() {
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()

        viewModel.addDebugDistance(1609.344)

        assertEquals(1609.344, viewModel.uiState.value.distance, 0.001)
    }
}
