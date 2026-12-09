package com.happypuppy.taximeter.data.rates

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.fakes.FakeAppPreferences
import com.happypuppy.taximeter.fakes.FakeBundledRatesSource
import com.happypuppy.taximeter.fakes.FakeCityRepository
import com.happypuppy.taximeter.fakes.FakeSurchargeRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class RatesDatasetSynchronizerTest {

    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC)

    private fun nycBundled(baseFare: Double = 3.00, surchargeValue: Double = 1.00) = BundledCityRate(
        cityName = "New York City",
        countryCode = "US",
        latitude = 40.7128,
        longitude = -74.0060,
        currency = "$",
        baseFare = baseFare,
        perMileRate = 3.50,
        perKmRate = 2.17,
        perMinuteWait = 0.70,
        minimumFare = baseFare,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        includedInitialDistanceMeters = 0.0,
        sourceUrl = "https://www.nyc.gov/site/tlc/passengers/taxi-fare.page",
        verifiedOn = "2026-12-08",
        surcharges = listOf(
            BundledSurcharge("TLC Improvement Surcharge", SurchargeType.FIXED, surchargeValue)
        )
    )

    private fun tokyoBundled(baseFare: Double = 500.0) = BundledCityRate(
        cityName = "Tokyo",
        countryCode = "JP",
        latitude = 35.6762,
        longitude = 139.6503,
        currency = "¥",
        baseFare = baseFare,
        perMileRate = 694.0,
        perKmRate = 431.0,
        perMinuteWait = 70.59,
        minimumFare = baseFare,
        distanceUnit = DistanceUnit.KM,
        speedThreshold = 10.0,
        includedInitialDistanceMeters = 1000.0,
        sourceUrl = "https://www.taxi-tokyo.or.jp/",
        verifiedOn = "2026-12-08",
        surcharges = listOf(
            BundledSurcharge("Late-Night Surcharge", SurchargeType.PERCENTAGE, 20.0, "22:00", "05:00", "1,2,3,4,5,6,7")
        )
    )

    @Test
    fun `first run seeds all bundled cities and surcharges and marks NYC active`() = runTest {
        val cityRepo = FakeCityRepository()
        val surchargeRepo = FakeSurchargeRepository()
        val prefs = FakeAppPreferences(appliedRatesDataVersion = 0)
        val source = FakeBundledRatesSource(
            BundledRatesDataset(1, "2026-12-08", listOf(tokyoBundled(), nycBundled()))
        )
        val sync = RatesDatasetSynchronizer(cityRepo, surchargeRepo, source, prefs, fixedClock)

        val summary = sync.syncIfNeeded().getOrThrow()

        assertEquals(2, summary.insertedCount)
        assertEquals(0, summary.updatedCount)
        assertEquals(1, prefs.appliedRatesDataVersion)
        assertEquals("New York City", cityRepo.activeCity.value?.cityName)

        val nyc = cityRepo.cities.value.single { it.cityName == "New York City" }
        assertEquals(1, surchargeRepo.getAllSurchargesForCity(nyc.id).first().size)
        assertEquals("https://www.nyc.gov/site/tlc/passengers/taxi-fare.page", nyc.sourceUrl)
    }

    @Test
    fun `dataset update refreshes unedited cities adds new cities and preserves user-edited rows`() = runTest {
        val cityRepo = FakeCityRepository()
        val surchargeRepo = FakeSurchargeRepository()
        val prefs = FakeAppPreferences(appliedRatesDataVersion = 0)
        val source = FakeBundledRatesSource(
            BundledRatesDataset(1, "2026-12-08", listOf(nycBundled(), tokyoBundled()))
        )
        val sync = RatesDatasetSynchronizer(cityRepo, surchargeRepo, source, prefs, fixedClock)
        sync.syncIfNeeded().getOrThrow()

        // User edits NYC base fare and replaces its surcharges.
        val nyc = cityRepo.cities.value.single { it.cityName == "New York City" }
        cityRepo.updateCity(nyc.copy(baseFare = 9.99, isUserEdited = true)).getOrThrow()
        surchargeRepo.replaceSurchargesForCity(
            nyc.id,
            listOf(SurchargeRule(cityId = nyc.id, name = "Custom Toll", type = SurchargeType.FIXED, value = 4.50))
        ).getOrThrow()

        // App update ships dataVersion 2: NYC & Tokyo base fares changed, London added.
        val london = BundledCityRate(
            cityName = "London", countryCode = "UK", latitude = 51.5074, longitude = -0.1278,
            currency = "£", baseFare = 4.40, perMileRate = 4.13, perKmRate = 2.57,
            perMinuteWait = 0.71, minimumFare = 4.40, distanceUnit = DistanceUnit.KM,
            speedThreshold = 16.7, includedInitialDistanceMeters = 155.8,
            sourceUrl = "https://tfl.gov.uk/modes/taxis-and-minicabs/taxi-fares",
            verifiedOn = "2027-01-01", surcharges = emptyList()
        )
        source.dataset = BundledRatesDataset(
            dataVersion = 2,
            verifiedOn = "2027-01-01",
            cities = listOf(nycBundled(baseFare = 4.00, surchargeValue = 2.00), tokyoBundled(baseFare = 600.0), london)
        )

        val summary = sync.syncIfNeeded().getOrThrow()

        assertEquals(1, summary.insertedCount)
        assertEquals(1, summary.updatedCount)
        assertEquals(1, summary.preservedEditedCount)
        assertEquals(2, prefs.appliedRatesDataVersion)

        // Edited NYC row and its custom surcharge survived the update untouched.
        val nycAfter = cityRepo.cities.value.single { it.cityName == "New York City" }
        assertTrue(nycAfter.isUserEdited)
        assertEquals(9.99, nycAfter.baseFare, 0.001)
        assertEquals(listOf("Custom Toll"), surchargeRepo.getAllSurchargesForCity(nycAfter.id).first().map { it.name })

        // Unedited Tokyo row got the updated v2 fare.
        val tokyoAfter = cityRepo.cities.value.single { it.cityName == "Tokyo" }
        assertFalse(tokyoAfter.isUserEdited)
        assertEquals(600.0, tokyoAfter.baseFare, 0.001)

        // New London city was inserted.
        assertEquals(3, cityRepo.cities.value.size)
        assertTrue(cityRepo.cities.value.any { it.cityName == "London" })
    }

    @Test
    fun `resetCityToDefault restores bundled rates and surcharges and clears edited flag`() = runTest {
        val cityRepo = FakeCityRepository()
        val surchargeRepo = FakeSurchargeRepository()
        val prefs = FakeAppPreferences()
        val source = FakeBundledRatesSource(BundledRatesDataset(1, "2026-12-08", listOf(nycBundled())))
        val sync = RatesDatasetSynchronizer(cityRepo, surchargeRepo, source, prefs, fixedClock)
        sync.syncIfNeeded().getOrThrow()

        val nyc = cityRepo.cities.value.single()
        cityRepo.updateCity(nyc.copy(baseFare = 12.00, isUserEdited = true)).getOrThrow()
        surchargeRepo.replaceSurchargesForCity(nyc.id, emptyList()).getOrThrow()

        val restored = sync.resetCityToDefault(nyc.id).getOrThrow()

        assertFalse(restored.isUserEdited)
        assertEquals(3.00, restored.baseFare, 0.001)
        assertEquals(listOf("TLC Improvement Surcharge"), surchargeRepo.getAllSurchargesForCity(nyc.id).first().map { it.name })
    }
}
