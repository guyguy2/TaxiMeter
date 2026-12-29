package com.happypuppy.taximeter.data.repository

import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.domain.models.ActiveTripState
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.fakes.FakeActiveTripSnapshotDao
import com.happypuppy.taximeter.fakes.FakeCityPricingDao
import com.happypuppy.taximeter.fakes.FakeSurchargeDao
import com.happypuppy.taximeter.fakes.FakeTripHistoryDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomRepositoriesTest {

    @Test
    fun `RoomCityRepository maps domain models and delegates active city selection`() = runTest {
        val dao = FakeCityPricingDao()
        val repo = RoomCityRepository(dao)
        val nyc = CityRate(
            id = 1, cityName = "New York City", countryCode = "US", isActive = true, currency = "$",
            baseFare = 3.0, perMileRate = 3.5, perKmRate = 2.17, perMinuteWait = 0.7,
            minimumFare = 3.0, distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0
        )
        val london = nyc.copy(
            id = 2, cityName = "London", countryCode = "UK", isActive = false,
            currency = "£", distanceUnit = DistanceUnit.KM
        )

        assertTrue(repo.insertCity(nyc).isSuccess)
        assertTrue(repo.insertCity(london).isSuccess)
        assertTrue(repo.setActiveCity(2).isSuccess)

        assertEquals(2, repo.getAllCities().first().size)
        assertEquals("London", repo.getActiveCity().first()?.cityName)
        assertEquals(DistanceUnit.KM, repo.getCityById(2).getOrThrow()?.distanceUnit)

        assertTrue(repo.deleteCityById(2).isSuccess)
        assertNull(repo.getCityById(2).getOrThrow())
        assertEquals(1, repo.getAllCities().first().size)
    }

    @Test
    fun `RoomCityRepository wraps DAO exceptions as Result failure`() = runTest {
        val failingDao = object : CityPricingDao {
            override fun getAllCities(): Flow<List<CityPricing>> = flowOf(emptyList())
            override suspend fun getAllCitiesOnce(): List<CityPricing> = error("disk error")
            override fun getActiveCity(): Flow<CityPricing?> = flowOf(null)
            override suspend fun getCityById(cityId: Int): CityPricing? = error("disk error")
            override suspend fun insertCity(city: CityPricing): Long = error("disk error")
            override suspend fun updateCity(city: CityPricing) = error("disk error")
            override suspend fun deleteCityById(cityId: Int) = error("disk error")
            override suspend fun deactivateAllCities() = error("disk error")
            override suspend fun setActiveCity(cityId: Int) = error("disk error")
        }
        val repo = RoomCityRepository(failingDao)

        val result = repo.setActiveCity(1)
        assertTrue(result.isFailure)
        assertEquals("disk error", result.exceptionOrNull()?.message)
    }

    @Test
    fun `RoomSurchargeRepository maps active surcharges per city`() = runTest {
        val dao = FakeSurchargeDao()
        val repo = RoomSurchargeRepository(dao)
        val active = SurchargeRule(id = 1, cityId = 1, name = "Night", type = SurchargeType.FIXED, value = 1.0)
        val inactive = SurchargeRule(id = 2, cityId = 1, name = "Old", type = SurchargeType.PERCENTAGE, value = 5.0, isActive = false)

        repo.insertSurcharge(active)
        repo.insertSurcharge(inactive)

        val loaded = repo.getSurchargesForCity(1).first()
        assertEquals(listOf(active), loaded)
    }

    @Test
    fun `RoomTripRepository persists trips and active snapshots`() = runTest {
        val tripDao = FakeTripHistoryDao()
        val snapshotDao = FakeActiveTripSnapshotDao()
        val repo = RoomTripRepository(tripDao, snapshotDao)

        val snapshot = ActiveTripState(
            cityId = 1, startTimeMs = 1_000L, lastUpdatedMs = 6_000L, elapsedMillis = 5_000L,
            totalDistanceMeters = 100.0, distanceFare = 1.0, waitingFare = 0.5,
            lastDistanceMeters = 100.0, lastElapsedMillis = 5_000L,
            latchedSurchargeIds = setOf(10, 20)
        )
        assertTrue(repo.saveActiveTripSnapshot(snapshot).isSuccess)
        assertEquals(snapshot, repo.getActiveTripSnapshot().getOrThrow())

        val trip = TripRecord(
            cityId = 1, startTime = 1_000L, endTime = 11_000L, totalDistance = 500.0,
            totalDuration = 10L, totalFare = 5.50, startLatitude = 40.7, startLongitude = -74.0,
            endLatitude = 40.71, endLongitude = -74.0
        )
        val id = repo.saveTrip(trip).getOrThrow()
        assertTrue(id > 0L)
        assertEquals(1, repo.getAllTrips().first().size)

        assertTrue(repo.clearActiveTripSnapshot().isSuccess)
        assertNull(repo.getActiveTripSnapshot().getOrThrow())
    }
}
