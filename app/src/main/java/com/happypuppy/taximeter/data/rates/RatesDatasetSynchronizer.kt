package com.happypuppy.taximeter.data.rates

import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.data.repository.safeRepoCall
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.SurchargeRule
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

data class RatesSyncSummary(
    val insertedCount: Int,
    val updatedCount: Int,
    val preservedEditedCount: Int,
    val dataVersion: Int
)

/**
 * Single seed and update path for bundled city rates (`assets/rates/cities.json`).
 *
 * On first run it seeds all bundled cities and surcharges. On app updates with a higher
 * [BundledRatesDataset.dataVersion] (or after upgrading from a pre-v5 schema missing metadata),
 * it adds new cities and refreshes unedited ones while preserving any row marked
 * `isUserEdited = true`.
 */
@Singleton
class RatesDatasetSynchronizer @Inject constructor(
    private val cityRepository: CityRepository,
    private val surchargeRepository: SurchargeRepository,
    private val bundledRatesSource: BundledRatesSource,
    private val appPreferences: AppPreferences,
    private val clock: Clock
) {

    suspend fun syncIfNeeded(): Result<RatesSyncSummary> = safeRepoCall {
        val dataset = bundledRatesSource.loadDataset()
        val existingCities = cityRepository.getAllCitiesOnce().getOrThrow()
        val needsSync = existingCities.isEmpty() ||
            appPreferences.appliedRatesDataVersion < dataset.dataVersion

        if (!needsSync) {
            return@safeRepoCall RatesSyncSummary(
                insertedCount = 0,
                updatedCount = 0,
                preservedEditedCount = existingCities.count { it.isUserEdited },
                dataVersion = dataset.dataVersion
            )
        }

        val now = clock.millis()
        val existingByKey = existingCities.associateBy { cityKey(it.cityName, it.countryCode) }
        var hasActiveCity = existingCities.any { it.isActive }
        var insertedCount = 0
        var updatedCount = 0
        var preservedEditedCount = 0
        var firstInsertedId: Int? = null
        var defaultNycId: Int? = existingCities.find {
            cityKey(it.cityName, it.countryCode) == cityKey("New York City", "US")
        }?.id

        dataset.cities.forEach { bundled ->
            val key = cityKey(bundled.cityName, bundled.countryCode)
            val existing = existingByKey[key]

            if (existing == null) {
                val cityId = cityRepository.insertCity(
                    bundled.toCityRate(
                        id = 0,
                        isActive = false,
                        createdAt = now,
                        updatedAt = now
                    )
                ).getOrThrow()
                if (firstInsertedId == null) firstInsertedId = cityId
                if (key == cityKey("New York City", "US")) defaultNycId = cityId

                surchargeRepository.replaceSurchargesForCity(
                    cityId = cityId,
                    surcharges = bundled.surcharges.map { it.toDomain(cityId) }
                ).getOrThrow()
                insertedCount++
            } else if (existing.isUserEdited) {
                preservedEditedCount++
                // Backfill missing coordinates or attribution without touching edited fare values.
                val needsBackfill = (existing.latitude == 0.0 && existing.longitude == 0.0) ||
                    existing.sourceUrl.isBlank() ||
                    existing.verifiedOn.isBlank()
                if (needsBackfill) {
                    cityRepository.updateCity(
                        existing.copy(
                            latitude = if (existing.latitude == 0.0 && existing.longitude == 0.0) {
                                bundled.latitude
                            } else {
                                existing.latitude
                            },
                            longitude = if (existing.latitude == 0.0 && existing.longitude == 0.0) {
                                bundled.longitude
                            } else {
                                existing.longitude
                            },
                            sourceUrl = existing.sourceUrl.ifBlank { bundled.sourceUrl },
                            verifiedOn = existing.verifiedOn.ifBlank { bundled.verifiedOn }
                        )
                    ).getOrThrow()
                }
            } else {
                cityRepository.updateCity(
                    bundled.toCityRate(
                        id = existing.id,
                        isActive = existing.isActive,
                        createdAt = existing.createdAt,
                        updatedAt = now
                    )
                ).getOrThrow()
                surchargeRepository.replaceSurchargesForCity(
                    cityId = existing.id,
                    surcharges = bundled.surcharges.map { it.toDomain(existing.id) }
                ).getOrThrow()
                updatedCount++
            }
        }

        if (!hasActiveCity) {
            val fallbackCityId = defaultNycId ?: firstInsertedId ?: existingCities.firstOrNull()?.id
            if (fallbackCityId != null) {
                cityRepository.setActiveCity(fallbackCityId).getOrThrow()
                hasActiveCity = true
            }
        }

        appPreferences.appliedRatesDataVersion = dataset.dataVersion

        RatesSyncSummary(
            insertedCount = insertedCount,
            updatedCount = updatedCount,
            preservedEditedCount = preservedEditedCount,
            dataVersion = dataset.dataVersion
        )
    }

    /** Restores a city and its surcharges from the bundled default dataset and clears `isUserEdited`. */
    suspend fun resetCityToDefault(cityId: Int): Result<CityRate> = safeRepoCall {
        val existing = cityRepository.getCityById(cityId).getOrThrow()
            ?: throw IllegalArgumentException("City $cityId not found")
        val dataset = bundledRatesSource.loadDataset()
        val key = cityKey(existing.cityName, existing.countryCode)
        val bundled = dataset.cities.find { cityKey(it.cityName, it.countryCode) == key }
            ?: throw IllegalArgumentException("No bundled default found for ${existing.cityName}")

        val restored = bundled.toCityRate(
            id = existing.id,
            isActive = existing.isActive,
            createdAt = existing.createdAt,
            updatedAt = clock.millis()
        )
        cityRepository.updateCity(restored).getOrThrow()
        surchargeRepository.replaceSurchargesForCity(
            cityId = existing.id,
            surcharges = bundled.surcharges.map { it.toDomain(existing.id) }
        ).getOrThrow()
        restored
    }

    fun hasBundledDefault(city: CityRate): Boolean {
        val key = cityKey(city.cityName, city.countryCode)
        return runCatching {
            bundledRatesSource.loadDataset().cities.any { cityKey(it.cityName, it.countryCode) == key }
        }.getOrDefault(false)
    }

    fun datasetMetadata(): Pair<Int, String>? = runCatching {
        val dataset = bundledRatesSource.loadDataset()
        dataset.dataVersion to dataset.verifiedOn
    }.getOrNull()

    private fun BundledCityRate.toCityRate(
        id: Int,
        isActive: Boolean,
        createdAt: Long,
        updatedAt: Long
    ): CityRate = CityRate(
        id = id,
        cityName = cityName,
        countryCode = countryCode,
        isActive = isActive,
        currency = currency,
        baseFare = baseFare,
        perMileRate = perMileRate,
        perKmRate = perKmRate,
        perMinuteWait = perMinuteWait,
        minimumFare = minimumFare,
        distanceUnit = distanceUnit,
        speedThreshold = speedThreshold,
        createdAt = createdAt,
        updatedAt = updatedAt,
        latitude = latitude,
        longitude = longitude,
        includedInitialDistanceMeters = includedInitialDistanceMeters,
        isUserEdited = false,
        sourceUrl = sourceUrl,
        verifiedOn = verifiedOn
    )

    private fun BundledSurcharge.toDomain(cityId: Int): SurchargeRule = SurchargeRule(
        id = 0,
        cityId = cityId,
        name = name,
        type = type,
        value = value,
        startTime = startTime,
        endTime = endTime,
        daysOfWeek = daysOfWeek,
        isActive = isActive
    )

    companion object {
        internal fun cityKey(cityName: String, countryCode: String): String =
            "${cityName.trim().lowercase()}|${countryCode.trim().uppercase()}"
    }
}
