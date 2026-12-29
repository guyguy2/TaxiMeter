package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.data.rates.BundledCityRate
import com.happypuppy.taximeter.data.rates.BundledRatesDataset
import com.happypuppy.taximeter.data.rates.BundledRatesSource
import com.happypuppy.taximeter.data.rates.RatesDatasetSynchronizer
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.domain.models.DistanceUnit
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class FakeAppPreferences(
    override var appliedRatesDataVersion: Int = 0,
    override var hasSelectedInitialCity: Boolean = false,
    override var hasAcknowledgedDisclaimer: Boolean = true,
    override var hasRequestedLocationPermission: Boolean = false,
    override var keepScreenOn: Boolean = false,
    override var soundEffectsEnabled: Boolean = false
) : AppPreferences

class FakeBundledRatesSource(
    var dataset: BundledRatesDataset
) : BundledRatesSource {
    override fun loadDataset(): BundledRatesDataset = dataset
}

fun defaultTestBundledDataset(): BundledRatesDataset = BundledRatesDataset(
    dataVersion = 1,
    verifiedOn = "2026-12-08",
    cities = listOf(
        BundledCityRate(
            cityName = "New York City",
            countryCode = "US",
            latitude = 40.7128,
            longitude = -74.0060,
            currency = "$",
            baseFare = 3.00,
            perMileRate = 3.50,
            perKmRate = 2.17,
            perMinuteWait = 0.70,
            minimumFare = 3.00,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 12.0,
            includedInitialDistanceMeters = 0.0,
            sourceUrl = "https://www.nyc.gov/site/tlc/passengers/taxi-fare.page",
            verifiedOn = "2026-12-08",
            surcharges = emptyList()
        )
    )
)

fun preSyncedRatesSynchronizer(
    cityRepository: CityRepository,
    surchargeRepository: SurchargeRepository,
    appPreferences: AppPreferences = FakeAppPreferences(
        appliedRatesDataVersion = 1,
        hasSelectedInitialCity = true,
        hasAcknowledgedDisclaimer = true
    ),
    source: BundledRatesSource = FakeBundledRatesSource(defaultTestBundledDataset()),
    clock: Clock = Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC)
): RatesDatasetSynchronizer = RatesDatasetSynchronizer(
    cityRepository = cityRepository,
    surchargeRepository = surchargeRepository,
    bundledRatesSource = source,
    appPreferences = appPreferences,
    clock = clock
)
