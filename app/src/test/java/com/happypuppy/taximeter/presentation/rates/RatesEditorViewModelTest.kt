package com.happypuppy.taximeter.presentation.rates

import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.data.rates.BundledCityRate
import com.happypuppy.taximeter.data.rates.BundledRatesDataset
import com.happypuppy.taximeter.data.rates.BundledSurcharge
import com.happypuppy.taximeter.data.rates.RatesDatasetSynchronizer
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.fakes.FakeAppPreferences
import com.happypuppy.taximeter.fakes.FakeBundledRatesSource
import com.happypuppy.taximeter.fakes.FakeCityRepository
import com.happypuppy.taximeter.fakes.FakeSurchargeRepository
import com.happypuppy.taximeter.fakes.FakeTripRepository
import com.happypuppy.taximeter.presentation.navigation.TaxiMeterRoutes
import com.happypuppy.taximeter.utils.RateField
import com.happypuppy.taximeter.utils.RateValidationError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RatesEditorViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val cityRepository = FakeCityRepository()
    private val surchargeRepository = FakeSurchargeRepository()
    private val tripRepository = FakeTripRepository()
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-09T10:15:00Z"), ZoneOffset.UTC)

    private val nycBundled = BundledCityRate(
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
        surcharges = listOf(
            BundledSurcharge("TLC Improvement Surcharge", SurchargeType.FIXED, 1.00),
            BundledSurcharge("Overnight Surcharge", SurchargeType.FIXED, 1.00, "20:00", "06:00", null, true)
        )
    )

    private val nycCity = CityRate(
        id = 1,
        cityName = "New York City",
        countryCode = "US",
        isActive = true,
        currency = "$",
        baseFare = 3.00,
        perMileRate = 3.50,
        perKmRate = 2.17,
        perMinuteWait = 0.70,
        minimumFare = 3.00,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        createdAt = 1000L,
        updatedAt = 1000L,
        latitude = 40.7128,
        longitude = -74.0060,
        includedInitialDistanceMeters = 0.0,
        isUserEdited = false,
        sourceUrl = "https://www.nyc.gov/site/tlc/passengers/taxi-fare.page",
        verifiedOn = "2026-12-08"
    )

    private lateinit var synchronizer: RatesDatasetSynchronizer

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        cityRepository.cities.value = listOf(nycCity)
        cityRepository.activeCity.value = nycCity
        surchargeRepository.flowFor(nycCity.id).value = listOf(
            SurchargeRule(
                id = 10,
                cityId = nycCity.id,
                name = "TLC Improvement Surcharge",
                type = SurchargeType.FIXED,
                value = 1.00,
                isActive = true
            ),
            SurchargeRule(
                id = 11,
                cityId = nycCity.id,
                name = "Inactive Airport Fee",
                type = SurchargeType.FIXED,
                value = 5.00,
                isActive = false
            )
        )
        synchronizer = RatesDatasetSynchronizer(
            cityRepository = cityRepository,
            surchargeRepository = surchargeRepository,
            bundledRatesSource = FakeBundledRatesSource(
                BundledRatesDataset(
                    dataVersion = 1,
                    verifiedOn = "2026-12-08",
                    cities = listOf(nycBundled)
                )
            ),
            appPreferences = FakeAppPreferences(appliedRatesDataVersion = 1),
            clock = fixedClock
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): RatesEditorViewModel = RatesEditorViewModel(
        cityRepository = cityRepository,
        surchargeRepository = surchargeRepository,
        tripRepository = tripRepository,
        ratesSynchronizer = synchronizer,
        clock = fixedClock
    )

    @Test
    fun `loadCity populates draft and includes both active and inactive surcharges`() {
        val viewModel = createViewModel()

        viewModel.loadCity(nycCity.id)
        val state = viewModel.uiState.value

        assertEquals(nycCity, state.city)
        assertEquals("3", state.draft.baseFare)
        assertEquals("3.5", state.draft.perDistanceRate)
        assertEquals(DistanceUnit.MILE, state.draft.distanceUnit)
        assertEquals(2, state.surcharges.size)
        assertTrue(state.surcharges[0].isActive)
        assertFalse(state.surcharges[1].isActive)
        assertTrue(state.hasBundledDefault)
        assertTrue(state.validation.isValid)
    }

    @Test
    fun `editing and saving marks city user-edited persists converted companion distance rate and surcharges`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        viewModel.onBaseFareChange("4.50")
        viewModel.onPerDistanceRateChange("4.00")
        viewModel.onPerMinuteWaitChange("0.85")
        viewModel.onSpeedThresholdChange("15")
        viewModel.onMinimumFareChange("5.00")
        viewModel.onIncludedInitialDistanceChange("500")
        viewModel.onAddSurcharge(
            name = "Rush Hour",
            type = SurchargeType.PERCENTAGE,
            value = "15",
            startTime = "16:00",
            endTime = "20:00",
            daysOfWeek = "1, 2, 3, 4, 5"
        )

        viewModel.saveChanges()

        val state = viewModel.uiState.value
        assertTrue(state.savedSuccessfully)
        assertNull(state.errorMessageRes)

        val savedCity = cityRepository.getCityById(nycCity.id).getOrThrow()
        assertNotNull(savedCity)
        assertEquals(4.50, savedCity!!.baseFare, 0.0001)
        assertEquals(4.00, savedCity.perMileRate, 0.0001)
        assertEquals(2.49, savedCity.perKmRate, 0.0001)
        assertEquals(0.85, savedCity.perMinuteWait, 0.0001)
        assertEquals(15.0, savedCity.speedThreshold, 0.0001)
        assertEquals(5.00, savedCity.minimumFare, 0.0001)
        assertEquals(500.0, savedCity.includedInitialDistanceMeters, 0.0001)
        assertTrue(savedCity.isUserEdited)
        assertEquals(fixedClock.millis(), savedCity.updatedAt)

        val savedSurcharges = surchargeRepository.getAllSurchargesForCity(nycCity.id).first()
        assertEquals(3, savedSurcharges.size)
        val rushHour = savedSurcharges.last()
        assertEquals("Rush Hour", rushHour.name)
        assertEquals(SurchargeType.PERCENTAGE, rushHour.type)
        assertEquals(15.0, rushHour.value, 0.0001)
        assertEquals("16:00", rushHour.startTime)
        assertEquals("20:00", rushHour.endTime)
        assertEquals("1,2,3,4,5", rushHour.daysOfWeek)
    }

    @Test
    fun `switching to KM and saving converts companion perMileRate`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        viewModel.onDistanceUnitChange(DistanceUnit.KM)
        assertEquals(DistanceUnit.KM, viewModel.uiState.value.draft.distanceUnit)
        assertEquals("2.17", viewModel.uiState.value.draft.perDistanceRate)

        viewModel.onPerDistanceRateChange("3.00")
        viewModel.saveChanges()

        val savedCity = cityRepository.getCityById(nycCity.id).getOrThrow()!!
        assertEquals(DistanceUnit.KM, savedCity.distanceUnit)
        assertEquals(3.00, savedCity.perKmRate, 0.0001)
        assertEquals(4.83, savedCity.perMileRate, 0.0001)
    }

    @Test
    fun `invalid draft blocks save and preserves stored city`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        viewModel.onBaseFareChange("-2.00")
        assertFalse(viewModel.uiState.value.validation.isValid)
        assertEquals(
            RateValidationError.NegativeNumber,
            viewModel.uiState.value.validation.fieldErrors[RateField.BASE_FARE]
        )

        viewModel.saveChanges()

        assertFalse(viewModel.uiState.value.savedSuccessfully)
        val storedCity = cityRepository.getCityById(nycCity.id).getOrThrow()!!
        assertEquals(3.00, storedCity.baseFare, 0.0001)
        assertFalse(storedCity.isUserEdited)
    }

    @Test
    fun `toggling updating and deleting surcharges updates draft and persists on save`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        val initialFirst = viewModel.uiState.value.surcharges[0]
        val initialSecond = viewModel.uiState.value.surcharges[1]

        viewModel.onToggleSurchargeActive(initialFirst.localId, false)
        viewModel.onUpdateSurcharge(initialSecond.copy(name = "Updated Airport Fee", value = "7.50", isActive = true))
        viewModel.onAddSurcharge("Temp Fee", SurchargeType.FIXED, "2.00")
        val tempId = viewModel.uiState.value.surcharges.last().localId
        viewModel.onDeleteSurcharge(tempId)

        viewModel.saveChanges()

        val persisted = surchargeRepository.getAllSurchargesForCity(nycCity.id).first()
        assertEquals(2, persisted.size)
        assertFalse(persisted[0].isActive)
        assertEquals("Updated Airport Fee", persisted[1].name)
        assertEquals(7.50, persisted[1].value, 0.0001)
        assertTrue(persisted[1].isActive)
    }

    @Test
    fun `resetToDefault restores bundled rates and surcharges and clears isUserEdited`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        // Apply custom edit first.
        viewModel.onBaseFareChange("9.99")
        viewModel.onDeleteSurcharge(viewModel.uiState.value.surcharges[0].localId)
        viewModel.saveChanges()
        assertTrue(cityRepository.getCityById(nycCity.id).getOrThrow()!!.isUserEdited)

        // Reset back to bundled default.
        viewModel.resetToDefault()

        val state = viewModel.uiState.value
        assertTrue(state.resetSuccessfully)
        assertFalse(state.city!!.isUserEdited)
        assertEquals("3", state.draft.baseFare)
        assertEquals(2, state.surcharges.size)
        assertEquals("Overnight Surcharge", state.surcharges[1].name)

        val persistedCity = cityRepository.getCityById(nycCity.id).getOrThrow()!!
        assertFalse(persistedCity.isUserEdited)
        assertEquals(3.00, persistedCity.baseFare, 0.0001)

        viewModel.clearTransientFlags()
        assertFalse(viewModel.uiState.value.resetSuccessfully)
        assertFalse(viewModel.uiState.value.savedSuccessfully)
        assertNull(viewModel.uiState.value.errorMessageRes)
    }

    @Test
    fun `loadCity called twice for same cityId preserves in-progress edits across rotation`() {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        viewModel.onBaseFareChange("9.99")
        viewModel.onAddSurcharge(
            name = "Bridge Toll",
            type = SurchargeType.FIXED,
            value = "6.50"
        )

        // Simulate activity recreation / LaunchedEffect(cityId) re-running after rotation.
        viewModel.loadCity(nycCity.id)

        val state = viewModel.uiState.value
        assertEquals("9.99", state.draft.baseFare)
        assertTrue(state.surcharges.any { it.name == "Bridge Toll" && it.value == "6.50" })
    }

    @Test
    fun `loadCity failure sets safe localized error resource and allows retry`() {
        val viewModel = createViewModel()
        cityRepository.nextFailure = RuntimeException("SQLITE_CORRUPT: internal detail")

        viewModel.loadCity(nycCity.id)

        assertEquals(R.string.rates_error_load_failed, viewModel.uiState.value.errorMessageRes)
        assertNull(viewModel.uiState.value.city)

        // Retry after failure must not be blocked by loadedCityId.
        viewModel.loadCity(nycCity.id)

        assertNull(viewModel.uiState.value.errorMessageRes)
        assertEquals(nycCity, viewModel.uiState.value.city)
    }

    @Test
    fun `saveChanges failure sets safe localized error resource without leaking exception detail`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)
        viewModel.onBaseFareChange("4.25")
        cityRepository.nextFailure = RuntimeException("SQLITE_CORRUPT: internal detail")

        viewModel.saveChanges()

        val state = viewModel.uiState.value
        assertFalse(state.savedSuccessfully)
        assertFalse(state.isSaving)
        assertEquals(R.string.rates_error_save_failed, state.errorMessageRes)
    }

    @Test
    fun `create custom city inserts city with zero centroid, saves surcharges, and sets active`() = runTest {
        val viewModel = createViewModel()

        viewModel.loadCity(TaxiMeterRoutes.NEW_CITY_ID)
        assertTrue(viewModel.uiState.value.isNewCity)
        assertFalse(viewModel.uiState.value.validation.isValid)

        viewModel.onCityNameChange("Austin")
        viewModel.onCountryCodeChange("us1")
        viewModel.onCurrencyChange("$")
        viewModel.onDistanceUnitChange(DistanceUnit.MILE)
        viewModel.onBaseFareChange("3.50")
        viewModel.onPerDistanceRateChange("2.50")
        viewModel.onPerMinuteWaitChange("0.50")
        viewModel.onSpeedThresholdChange("12")
        viewModel.onMinimumFareChange("3.50")
        viewModel.onAddSurcharge("Airport Fee", SurchargeType.FIXED, "4.00")

        viewModel.saveChanges()

        val state = viewModel.uiState.value
        assertTrue(state.savedSuccessfully)
        assertFalse(state.isNewCity)

        val saved = cityRepository.activeCity.value
        assertNotNull(saved)
        assertEquals("Austin", saved!!.cityName)
        assertEquals("US", saved.countryCode)
        assertEquals("$", saved.currency)
        assertEquals(0.0, saved.latitude, 0.0)
        assertEquals(0.0, saved.longitude, 0.0)
        assertTrue(saved.isUserEdited)
        assertEquals("", saved.sourceUrl)
        assertEquals("", saved.verifiedOn)
        assertEquals(1, surchargeRepository.getAllSurchargesForCity(saved.id).first().size)
    }

    @Test
    fun `create custom city rejects duplicate name and country code`() = runTest {
        val viewModel = createViewModel()

        viewModel.loadCity(TaxiMeterRoutes.NEW_CITY_ID)
        viewModel.onCityNameChange("new york city")
        viewModel.onCountryCodeChange("US")
        viewModel.onCurrencyChange("$")
        viewModel.onBaseFareChange("3")
        viewModel.onPerDistanceRateChange("2")
        viewModel.onPerMinuteWaitChange("0.5")
        viewModel.onSpeedThresholdChange("20")
        viewModel.onMinimumFareChange("3")

        viewModel.saveChanges()

        assertFalse(viewModel.uiState.value.savedSuccessfully)
        assertEquals(R.string.rates_error_city_exists, viewModel.uiState.value.errorMessageRes)
        assertEquals(1, cityRepository.cities.value.size)
    }

    @Test
    fun `deleteCustomCity blocks when trips exist and deletes active custom city when none exist`() = runTest {
        val customCity = CityRate(
            id = 50,
            cityName = "Tel Aviv",
            countryCode = "IL",
            isActive = true,
            currency = "₪",
            baseFare = 12.0,
            perMileRate = 6.5,
            perKmRate = 4.0,
            perMinuteWait = 1.5,
            minimumFare = 12.0,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 15.0,
            isUserEdited = true,
            sourceUrl = "",
            verifiedOn = ""
        )
        cityRepository.cities.value = listOf(nycCity.copy(isActive = false), customCity)
        cityRepository.activeCity.value = customCity
        tripRepository.trips.value = listOf(
            TripRecord(
                id = 1,
                cityId = customCity.id,
                startTime = 1000L,
                endTime = 2000L,
                totalDistance = 1500.0,
                totalDuration = 300L,
                totalFare = 20.0,
                startLatitude = 0.0,
                startLongitude = 0.0,
                endLatitude = null,
                endLongitude = null
            )
        )

        val viewModel = createViewModel()
        viewModel.loadCity(customCity.id)
        viewModel.deleteCustomCity()

        assertFalse(viewModel.uiState.value.deletedSuccessfully)
        assertEquals(R.string.rates_error_delete_has_trips, viewModel.uiState.value.errorMessageRes)
        assertNotNull(cityRepository.getCityById(customCity.id).getOrThrow())

        // Once trips are removed, deleting succeeds and switches active city back to NYC.
        tripRepository.trips.value = emptyList()
        viewModel.deleteCustomCity()

        assertTrue(viewModel.uiState.value.deletedSuccessfully)
        assertNull(cityRepository.getCityById(customCity.id).getOrThrow())
        assertEquals(nycCity.id, cityRepository.activeCity.value?.id)
    }

    @Test
    fun `deleteCustomCity does nothing for bundled cities`() = runTest {
        val viewModel = createViewModel()
        viewModel.loadCity(nycCity.id)

        viewModel.deleteCustomCity()

        assertFalse(viewModel.uiState.value.deletedSuccessfully)
        assertNotNull(cityRepository.getCityById(nycCity.id).getOrThrow())
    }
}
