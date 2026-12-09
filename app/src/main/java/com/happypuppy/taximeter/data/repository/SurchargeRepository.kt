package com.happypuppy.taximeter.data.repository

import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.domain.models.SurchargeRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface SurchargeRepository {
    fun getSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>>
    fun getAllSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>>
    suspend fun insertSurcharge(surcharge: SurchargeRule): Result<Unit>
    suspend fun updateSurcharge(surcharge: SurchargeRule): Result<Unit>
    suspend fun deleteSurcharge(surcharge: SurchargeRule): Result<Unit>
    suspend fun replaceSurchargesForCity(cityId: Int, surcharges: List<SurchargeRule>): Result<Unit>
}

@Singleton
class RoomSurchargeRepository @Inject constructor(
    private val surchargeDao: SurchargeDao
) : SurchargeRepository {

    override fun getSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>> =
        surchargeDao.getSurchargesForCity(cityId).map { entities -> entities.map { it.toDomain() } }

    override fun getAllSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>> =
        surchargeDao.getAllSurchargesForCity(cityId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun insertSurcharge(surcharge: SurchargeRule): Result<Unit> = safeRepoCall {
        surchargeDao.insertSurcharge(surcharge.toEntity())
    }

    override suspend fun updateSurcharge(surcharge: SurchargeRule): Result<Unit> = safeRepoCall {
        surchargeDao.updateSurcharge(surcharge.toEntity())
    }

    override suspend fun deleteSurcharge(surcharge: SurchargeRule): Result<Unit> = safeRepoCall {
        surchargeDao.deleteSurcharge(surcharge.toEntity())
    }

    override suspend fun replaceSurchargesForCity(
        cityId: Int,
        surcharges: List<SurchargeRule>
    ): Result<Unit> = safeRepoCall {
        surchargeDao.replaceSurchargesForCity(cityId, surcharges.map { it.toEntity() })
    }
}
