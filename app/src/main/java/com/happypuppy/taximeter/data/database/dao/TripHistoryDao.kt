package com.happypuppy.taximeter.data.database.dao

import androidx.room.*
import com.happypuppy.taximeter.data.database.entities.TripHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface TripHistoryDao {
    @Query("SELECT * FROM trip_history ORDER BY startTime DESC")
    fun getAllTrips(): Flow<List<TripHistory>>
    
    @Query("SELECT * FROM trip_history WHERE cityId = :cityId ORDER BY startTime DESC")
    fun getTripsByCity(cityId: Int): Flow<List<TripHistory>>

    @Query("SELECT COUNT(*) FROM trip_history WHERE cityId = :cityId")
    suspend fun getTripCountForCity(cityId: Int): Int
    
    @Query("SELECT * FROM trip_history WHERE id = :tripId")
    suspend fun getTripById(tripId: Int): TripHistory?
    
    @Insert
    suspend fun insertTrip(trip: TripHistory): Long
    
    @Update
    suspend fun updateTrip(trip: TripHistory)
    
    @Delete
    suspend fun deleteTrip(trip: TripHistory)
    
    @Query("DELETE FROM trip_history WHERE id = :tripId")
    suspend fun deleteTripById(tripId: Int)
    
    @Query("DELETE FROM trip_history")
    suspend fun deleteAllTrips()
}