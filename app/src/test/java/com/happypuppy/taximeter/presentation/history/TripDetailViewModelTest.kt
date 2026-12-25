package com.happypuppy.taximeter.presentation.history

import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.data.repository.TripRepository
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.fakes.FakeCityRepository
import com.happypuppy.taximeter.fakes.FakeTripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TripDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var tripRepo: FakeTripRepository
    private lateinit var cityRepo: FakeCityRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        tripRepo = FakeTripRepository()
        cityRepo = FakeCityRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadTrip_populatesBreakdownAndShareText() = runTest {
        cityRepo.cities.value = listOf(sampleCity())
        tripRepo.trips.value = listOf(sampleTrip(actualPaid = null))

        val vm = TripDetailViewModel(tripRepo, cityRepo)
        vm.loadTrip(10)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.notFound)
        assertEquals("New York City", state.cityName)
        assertTrue(state.baseFareText.contains("3.00"))
        assertTrue(state.distanceFareText.contains("7.00"))
        assertTrue(state.waitingFareText.contains("2.00"))
        assertTrue(state.surchargesFareText.contains("2.50"))
        assertEquals(listOf("Congestion: +$2.50"), state.surchargesDetailLines)
        assertTrue(state.shareText.contains("New York City"))
    }

    @Test
    fun actualPaid_validatesComputesDifferenceAndSaves() = runTest {
        cityRepo.cities.value = listOf(sampleCity())
        tripRepo.trips.value = listOf(sampleTrip(actualPaid = null))

        val vm = TripDetailViewModel(tripRepo, cityRepo)
        vm.loadTrip(10)
        advanceUntilIdle()

        vm.onActualPaidInputChange("-5")
        assertEquals(R.string.trip_detail_error_invalid_amount, vm.uiState.value.actualPaidErrorRes)

        vm.onActualPaidInputChange("2000000")
        assertEquals(R.string.trip_detail_error_amount_too_large, vm.uiState.value.actualPaidErrorRes)

        vm.onActualPaidInputChange("17.00")
        assertNull(vm.uiState.value.actualPaidErrorRes)
        assertEquals(DifferenceStatus.ABOVE, vm.uiState.value.differenceStatus)
        assertTrue(vm.uiState.value.differenceText!!.contains("2.50"))

        vm.saveActualPaid()
        advanceUntilIdle()
        assertEquals(17.0, tripRepo.trips.value.first().actualPaidAmount!!, 0.001)
        assertTrue(vm.uiState.value.savedBannerVisible)

        vm.clearActualPaid()
        advanceUntilIdle()
        assertNull(tripRepo.trips.value.first().actualPaidAmount)
        assertEquals(DifferenceStatus.NONE, vm.uiState.value.differenceStatus)
    }

    @Test
    fun deleteTrip_marksDeletedAndRemovesRecord() = runTest {
        cityRepo.cities.value = listOf(sampleCity())
        tripRepo.trips.value = listOf(sampleTrip(actualPaid = null))

        val vm = TripDetailViewModel(tripRepo, cityRepo)
        vm.loadTrip(10)
        advanceUntilIdle()

        vm.deleteTrip()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.deleted)
        assertTrue(tripRepo.trips.value.isEmpty())
    }

    @Test
    fun loadMissingTrip_setsNotFound() = runTest {
        val vm = TripDetailViewModel(tripRepo, cityRepo)
        vm.loadTrip(999)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.notFound)
    }

    @Test
    fun loadTripFailure_setsSafeLocalizedErrorRes() = runTest {
        val failingTripRepo = object : TripRepository by tripRepo {
            override suspend fun getTripById(tripId: Int): Result<TripRecord?> =
                Result.failure(RuntimeException("SQLITE_CORRUPT: internal detail"))
        }

        val vm = TripDetailViewModel(failingTripRepo, cityRepo)
        vm.loadTrip(10)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(R.string.trip_detail_error_load_failed, state.errorMessageRes)
    }

    @Test
    fun loadTripWithMissingCity_leavesCityNameBlankForLocalizedUiFallback() = runTest {
        tripRepo.trips.value = listOf(sampleTrip(actualPaid = null))

        val vm = TripDetailViewModel(tripRepo, cityRepo)
        vm.loadTrip(10)
        advanceUntilIdle()

        assertEquals("", vm.uiState.value.cityName)
    }

    private fun sampleCity() = CityRate(
        id = 1,
        cityName = "New York City",
        countryCode = "US",
        isActive = true,
        currency = "$",
        baseFare = 3.0,
        perMileRate = 3.5,
        perKmRate = 2.17,
        perMinuteWait = 0.7,
        minimumFare = 3.0,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        createdAt = 100L,
        updatedAt = 100L
    )

    private fun sampleTrip(actualPaid: Double?) = TripRecord(
        id = 10,
        cityId = 1,
        startTime = 1_700_000_000_000L,
        endTime = 1_700_000_720_000L,
        totalDistance = 3218.688,
        totalDuration = 720L,
        totalFare = 14.50,
        startLatitude = 40.7,
        startLongitude = -74.0,
        endLatitude = 40.72,
        endLongitude = -73.99,
        baseFare = 3.00,
        distanceFare = 7.00,
        waitingFare = 2.00,
        surchargesFare = 2.50,
        surchargesDetail = "Congestion: +$2.50",
        actualPaidAmount = actualPaid
    )
}
