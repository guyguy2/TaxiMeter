package com.happypuppy.taximeter.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot

@Dao
interface ActiveTripSnapshotDao {
    @Query("SELECT * FROM active_trip_snapshot WHERE id = :id LIMIT 1")
    suspend fun getSnapshot(id: Int = ActiveTripSnapshot.SINGLETON_ID): ActiveTripSnapshot?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: ActiveTripSnapshot)

    @Query("DELETE FROM active_trip_snapshot")
    suspend fun clearSnapshot()
}
