package com.happypuppy.taximeter.data.database.dao

import androidx.room.*
import com.happypuppy.taximeter.data.database.entities.CityPricing
import kotlinx.coroutines.flow.Flow

@Dao
interface CityPricingDao {
    @Query("SELECT * FROM city_pricing")
    fun getAllCities(): Flow<List<CityPricing>>

    @Query("SELECT * FROM city_pricing")
    suspend fun getAllCitiesOnce(): List<CityPricing>
    
    @Query("SELECT * FROM city_pricing WHERE isActive = 1 LIMIT 1")
    fun getActiveCity(): Flow<CityPricing?>
    
    @Query("SELECT * FROM city_pricing WHERE id = :cityId")
    suspend fun getCityById(cityId: Int): CityPricing?
    
    @Insert
    suspend fun insertCity(city: CityPricing): Long
    
    @Update
    suspend fun updateCity(city: CityPricing)

    @Query("DELETE FROM city_pricing WHERE id = :cityId")
    suspend fun deleteCityById(cityId: Int)
    
    @Query("UPDATE city_pricing SET isActive = 0")
    suspend fun deactivateAllCities()
    
    @Transaction
    suspend fun setActiveCity(cityId: Int) {
        deactivateAllCities()
        val city = getCityById(cityId)
        city?.let {
            updateCity(it.copy(isActive = true))
        }
    }
}