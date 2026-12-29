package com.happypuppy.taximeter.presentation.viewmodels

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.fakes.FakeAppPreferences
import com.happypuppy.taximeter.fakes.FakeCityRepository
import com.happypuppy.taximeter.fakes.FakeLocationProvider
import com.happypuppy.taximeter.fakes.FakeMeterSoundPlayer
import com.happypuppy.taximeter.fakes.FakeSurchargeRepository
import com.happypuppy.taximeter.fakes.FakeTripRepository
import com.happypuppy.taximeter.fakes.FakeTripServiceController
import com.happypuppy.taximeter.fakes.SchedulerClock
import com.happypuppy.taximeter.fakes.preSyncedRatesSynchronizer
import com.happypuppy.taximeter.services.DebugLocationProvider
import com.happypuppy.taximeter.services.TripSessionManager
import com.happypuppy.taximeter.utils.FareCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

    private val cityRepo = FakeCityRepository()
    private val real = FakeLocationProvider()
    private val decorator = DebugLocationProvider(real)

    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val city = CityRate(
            id = 1, cityName = "New York City", countryCode = "US", isActive = true, currency = "$",
            baseFare = 3.30, perMileRate = 2.50, perKmRate = 1.55, perMinuteWait = 0.70,
            minimumFare = 3.30, distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0, createdAt = 0L, updatedAt = 0L
        )
        cityRepo.cities.value = listOf(city)
        cityRepo.activeCity.value = city
    }

    @After
    fun tearDown() {
        sessionScope.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): TaxiMeterViewModel {
        val surchargeRepo = FakeSurchargeRepository()
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true
        )
        return TaxiMeterViewModel(
            TripSessionManager(
                cityRepository = cityRepo,
                surchargeRepository = surchargeRepo,
                tripRepository = FakeTripRepository(),
                ratesSynchronizer = preSyncedRatesSynchronizer(cityRepo, surchargeRepo, prefs),
                appPreferences = prefs,
                locationProvider = decorator,
                debugLocation = decorator,
                tripServiceController = FakeTripServiceController(),
                soundPlayer = FakeMeterSoundPlayer(),
                fareCalculator = FareCalculator(Clock.fixed(Instant.parse("2026-07-10T14:30:00Z"), ZoneOffset.UTC)),
                clock = SchedulerClock(dispatcher.scheduler),
                scope = sessionScope
            )
        )
    }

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
