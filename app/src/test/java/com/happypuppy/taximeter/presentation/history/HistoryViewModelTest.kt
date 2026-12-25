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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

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
    fun loadsTripsAndAggregatesTotals() = runTest {
        cityRepo.cities.value = listOf(sampleCity(id = 1, name = "New York City", currency = "$"))
        tripRepo.trips.value = listOf(
            sampleTrip(id = 1, cityId = 1, fare = 12.50, duration = 600),
            sampleTrip(id = 2, cityId = 1, fare = 17.50, duration = 900)
        )

        val vm = HistoryViewModel(tripRepo, cityRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.trips.size)
        assertEquals(2, state.totals.tripCount)
        assertTrue(state.totals.totalFareSummary.contains("30"))
        assertEquals("25:00", state.totals.totalDurationText)
        assertEquals("New York City", state.trips.first().cityName)
    }

    @Test
    fun deleteAndUndo_restoresTrip() = runTest {
        val trip = sampleTrip(id = 7, cityId = 1, fare = 20.0, duration = 300)
        cityRepo.cities.value = listOf(sampleCity(id = 1, name = "Chicago", currency = "$"))
        tripRepo.trips.value = listOf(trip)

        val vm = HistoryViewModel(tripRepo, cityRepo)
        advanceUntilIdle()

        vm.deleteTrip(trip)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.trips.size)
        assertNotNull(vm.uiState.value.lastDeletedTrip)
        assertEquals(1, vm.uiState.value.undoEventId)

        vm.undoLastDelete()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.trips.size)
        assertEquals(7, vm.uiState.value.trips.first().id)
        assertNull(vm.uiState.value.lastDeletedTrip)
    }

    @Test
    fun deleteAllTrips_clearsHistory() = runTest {
        cityRepo.cities.value = listOf(sampleCity(id = 1, name = "Chicago", currency = "$"))
        tripRepo.trips.value = listOf(
            sampleTrip(id = 1, cityId = 1, fare = 10.0, duration = 120),
            sampleTrip(id = 2, cityId = 1, fare = 15.0, duration = 180)
        )

        val vm = HistoryViewModel(tripRepo, cityRepo)
        advanceUntilIdle()

        vm.deleteAllTrips()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.trips.isEmpty())
        assertEquals(0, vm.uiState.value.totals.tripCount)
    }

    @Test
    fun loadTripsFailure_setsSafeLocalizedErrorRes() = runTest {
        val failingTripRepo = object : TripRepository by tripRepo {
            override fun getAllTrips(): Flow<List<TripRecord>> = flow {
                throw RuntimeException("SQLITE_CORRUPT: internal detail")
            }
        }

        val vm = HistoryViewModel(failingTripRepo, cityRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(R.string.history_error_load_failed, state.errorMessageRes)
    }

    @Test
    fun missingCity_leavesCityNameBlankForLocalizedUiFallback() = runTest {
        tripRepo.trips.value = listOf(sampleTrip(id = 3, cityId = 999, fare = 11.0, duration = 200))

        val vm = HistoryViewModel(tripRepo, cityRepo)
        advanceUntilIdle()

        assertEquals("", vm.uiState.value.trips.single().cityName)
    }

    private fun sampleCity(id: Int, name: String, currency: String) = CityRate(
        id = id,
        cityName = name,
        countryCode = "US",
        isActive = true,
        currency = currency,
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

    private fun sampleTrip(id: Int, cityId: Int, fare: Double, duration: Long) = TripRecord(
        id = id,
        cityId = cityId,
        startTime = 1_700_000_000_000L + id * 1000L,
        endTime = 1_700_000_000_000L + id * 1000L + duration * 1000L,
        totalDistance = 1609.344,
        totalDuration = duration,
        totalFare = fare,
        startLatitude = 40.7,
        startLongitude = -74.0,
        endLatitude = 40.72,
        endLongitude = -74.0,
        baseFare = 3.0,
        distanceFare = fare - 3.0
    )
}
