package com.happypuppy.taximeter.data.database.dao

import androidx.room.*
import com.happypuppy.taximeter.data.database.entities.Surcharge
import kotlinx.coroutines.flow.Flow

@Dao
interface SurchargeDao {
    @Query("SELECT * FROM surcharges WHERE cityId = :cityId AND isActive = 1")
    fun getSurchargesForCity(cityId: Int): Flow<List<Surcharge>>

    @Query("SELECT * FROM surcharges WHERE cityId = :cityId")
    fun getAllSurchargesForCity(cityId: Int): Flow<List<Surcharge>>
    
    @Insert
    suspend fun insertSurcharge(surcharge: Surcharge)
    
    @Update
    suspend fun updateSurcharge(surcharge: Surcharge)
    
    @Delete
    suspend fun deleteSurcharge(surcharge: Surcharge)

    @Query("DELETE FROM surcharges WHERE cityId = :cityId")
    suspend fun deleteSurchargesForCity(cityId: Int)

    @Transaction
    suspend fun replaceSurchargesForCity(cityId: Int, surcharges: List<Surcharge>) {
        deleteSurchargesForCity(cityId)
        surcharges.forEach { insertSurcharge(it.copy(id = 0, cityId = cityId)) }
    }
}