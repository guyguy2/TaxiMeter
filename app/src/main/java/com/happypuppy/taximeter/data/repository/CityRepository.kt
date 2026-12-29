package com.happypuppy.taximeter.data.repository

import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.domain.models.CityRate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface CityRepository {
    fun getAllCities(): Flow<List<CityRate>>
    fun getActiveCity(): Flow<CityRate?>
    suspend fun getAllCitiesOnce(): Result<List<CityRate>>
    suspend fun getCityById(cityId: Int): Result<CityRate?>
    suspend fun setActiveCity(cityId: Int): Result<Unit>
    suspend fun insertCity(city: CityRate): Result<Int>
    suspend fun updateCity(city: CityRate): Result<Unit>
    suspend fun deleteCityById(cityId: Int): Result<Unit>
}

@Singleton
class RoomCityRepository @Inject constructor(
    private val cityPricingDao: CityPricingDao
) : CityRepository {

    override fun getAllCities(): Flow<List<CityRate>> =
        cityPricingDao.getAllCities().map { entities -> entities.map { it.toDomain() } }

    override fun getActiveCity(): Flow<CityRate?> =
        cityPricingDao.getActiveCity().map { it?.toDomain() }

    override suspend fun getAllCitiesOnce(): Result<List<CityRate>> = safeRepoCall {
        cityPricingDao.getAllCitiesOnce().map { it.toDomain() }
    }

    override suspend fun getCityById(cityId: Int): Result<CityRate?> = safeRepoCall {
        cityPricingDao.getCityById(cityId)?.toDomain()
    }

    override suspend fun setActiveCity(cityId: Int): Result<Unit> = safeRepoCall {
        cityPricingDao.setActiveCity(cityId)
    }

    override suspend fun insertCity(city: CityRate): Result<Int> = safeRepoCall {
        cityPricingDao.insertCity(city.toEntity()).toInt()
    }

    override suspend fun updateCity(city: CityRate): Result<Unit> = safeRepoCall {
        cityPricingDao.updateCity(city.toEntity())
    }

    override suspend fun deleteCityById(cityId: Int): Result<Unit> = safeRepoCall {
        cityPricingDao.deleteCityById(cityId)
    }
}
