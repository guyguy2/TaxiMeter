package com.happypuppy.taximeter.data.repository

import com.happypuppy.taximeter.data.database.dao.ActiveTripSnapshotDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import com.happypuppy.taximeter.domain.models.ActiveTripState
import com.happypuppy.taximeter.domain.models.TripRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface TripRepository {
    fun getAllTrips(): Flow<List<TripRecord>>
    fun getTripsByCity(cityId: Int): Flow<List<TripRecord>>
    suspend fun getTripCountForCity(cityId: Int): Result<Int>
    suspend fun getTripById(tripId: Int): Result<TripRecord?>
    suspend fun saveTrip(trip: TripRecord): Result<Long>
    suspend fun updateTrip(trip: TripRecord): Result<Unit>
    suspend fun deleteTrip(trip: TripRecord): Result<Unit>
    suspend fun deleteTripById(tripId: Int): Result<Unit>
    suspend fun deleteAllTrips(): Result<Unit>
    suspend fun getActiveTripSnapshot(): Result<ActiveTripState?>
    suspend fun saveActiveTripSnapshot(snapshot: ActiveTripState): Result<Unit>
    suspend fun clearActiveTripSnapshot(): Result<Unit>
}

@Singleton
class RoomTripRepository @Inject constructor(
    private val tripHistoryDao: TripHistoryDao,
    private val activeTripSnapshotDao: ActiveTripSnapshotDao
) : TripRepository {

    override fun getAllTrips(): Flow<List<TripRecord>> =
        tripHistoryDao.getAllTrips().map { entities -> entities.map { it.toDomain() } }

    override fun getTripsByCity(cityId: Int): Flow<List<TripRecord>> =
        tripHistoryDao.getTripsByCity(cityId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getTripCountForCity(cityId: Int): Result<Int> = safeRepoCall {
        tripHistoryDao.getTripCountForCity(cityId)
    }

    override suspend fun getTripById(tripId: Int): Result<TripRecord?> = safeRepoCall {
        tripHistoryDao.getTripById(tripId)?.toDomain()
    }

    override suspend fun saveTrip(trip: TripRecord): Result<Long> = safeRepoCall {
        tripHistoryDao.insertTrip(trip.toEntity())
    }

    override suspend fun updateTrip(trip: TripRecord): Result<Unit> = safeRepoCall {
        tripHistoryDao.updateTrip(trip.toEntity())
    }

    override suspend fun deleteTrip(trip: TripRecord): Result<Unit> = safeRepoCall {
        tripHistoryDao.deleteTrip(trip.toEntity())
    }

    override suspend fun deleteTripById(tripId: Int): Result<Unit> = safeRepoCall {
        tripHistoryDao.deleteTripById(tripId)
    }

    override suspend fun deleteAllTrips(): Result<Unit> = safeRepoCall {
        tripHistoryDao.deleteAllTrips()
    }

    override suspend fun getActiveTripSnapshot(): Result<ActiveTripState?> = safeRepoCall {
        activeTripSnapshotDao.getSnapshot()?.toDomain()
    }

    override suspend fun saveActiveTripSnapshot(snapshot: ActiveTripState): Result<Unit> = safeRepoCall {
        activeTripSnapshotDao.upsertSnapshot(snapshot.toEntity())
    }

    override suspend fun clearActiveTripSnapshot(): Result<Unit> = safeRepoCall {
        activeTripSnapshotDao.clearSnapshot()
    }
}
