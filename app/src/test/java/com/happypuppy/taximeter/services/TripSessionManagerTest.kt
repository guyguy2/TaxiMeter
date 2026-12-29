package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.LocationPermissionLevel
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.fakes.FakeAppPreferences
import com.happypuppy.taximeter.fakes.FakeCityRepository
import com.happypuppy.taximeter.fakes.FakeDebugLocationController
import com.happypuppy.taximeter.fakes.FakeLocationProvider
import com.happypuppy.taximeter.fakes.FakeMeterSoundPlayer
import com.happypuppy.taximeter.fakes.FakeSurchargeRepository
import com.happypuppy.taximeter.fakes.FakeTripRepository
import com.happypuppy.taximeter.fakes.FakeTripServiceController
import com.happypuppy.taximeter.fakes.GpsFixes.fix
import com.happypuppy.taximeter.fakes.SchedulerClock
import com.happypuppy.taximeter.fakes.preSyncedRatesSynchronizer
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.utils.FareCalculator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
class TripSessionManagerTest {

    private val cityRepo = FakeCityRepository()
    private val surchargeRepo = FakeSurchargeRepository()
    private val tripRepo = FakeTripRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val scopes = mutableListOf<CoroutineScope>()

    private val fixedClock: Clock =
        Clock.fixed(Instant.parse("2026-07-10T14:30:00Z"), ZoneOffset.UTC)

    private val newYork = CityRate(
        id = 1,
        cityName = "New York City",
        countryCode = "US",
        isActive = true,
        currency = "$",
        baseFare = 3.30,
        perMileRate = 2.50,
        perKmRate = 1.55,
        perMinuteWait = 0.70,
        minimumFare = 3.30,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        createdAt = 0L,
        updatedAt = 0L
    )

    private val nycFee = SurchargeRule(
        id = 10,
        cityId = 1,
        name = "NYC Fee",
        type = SurchargeType.FIXED,
        value = 2.0,
        startTime = null,
        endTime = null,
        daysOfWeek = null,
        isActive = true
    )

    @Before
    fun setUp() {
        cityRepo.cities.value = listOf(newYork)
        cityRepo.activeCity.value = newYork
        surchargeRepo.flowFor(newYork.id).value = listOf(nycFee)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher).also { scopes.add(it) }

    private fun createSession(
        locationProvider: FakeLocationProvider = FakeLocationProvider(),
        tripServiceController: FakeTripServiceController = FakeTripServiceController(),
        soundPlayer: FakeMeterSoundPlayer = FakeMeterSoundPlayer(),
        appPreferences: FakeAppPreferences = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true
        ),
        scope: CoroutineScope = newScope()
    ): TripSessionManager = TripSessionManager(
        cityRepository = cityRepo,
        surchargeRepository = surchargeRepo,
        tripRepository = tripRepo,
        ratesSynchronizer = preSyncedRatesSynchronizer(cityRepo, surchargeRepo, appPreferences),
        appPreferences = appPreferences,
        locationProvider = locationProvider,
        debugLocation = FakeDebugLocationController(locationProvider),
        tripServiceController = tripServiceController,
        soundPlayer = soundPlayer,
        fareCalculator = FareCalculator(fixedClock),
        clock = SchedulerClock(dispatcher.scheduler),
        scope = scope
    )

    private fun tick(seconds: Int = 1) {
        repeat(seconds) {
            dispatcher.scheduler.advanceTimeBy(1000)
            dispatcher.scheduler.runCurrent()
        }
    }

    @Test
    fun `trip survives ViewModel recreation across rotation`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)
        val firstVm = TaxiMeterViewModel(session)

        firstVm.startTrip()
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f))
        provider.emit(fix(northMeters = 150.0, secondsAfterStart = 10, speed = 15f))
        tick(2)

        // Simulate Activity/ViewModel recreation: a second ViewModel attaches to the same session.
        val secondVm = TaxiMeterViewModel(session)
        assertTrue(secondVm.uiState.value.isRunning)
        assertEquals(TripStatus.IN_PROGRESS, secondVm.uiState.value.tripStatus)
        assertEquals(150.0, secondVm.uiState.value.distance, 1.0)
        assertEquals(0, provider.stopCalls)

        // Further GPS fixes and ticks keep updating the surviving session.
        provider.emit(fix(northMeters = 300.0, secondsAfterStart = 20, speed = 15f))
        tick(1)
        assertEquals(300.0, secondVm.uiState.value.distance, 1.0)
    }

    @Test
    fun `snapshot is persisted on start and every SNAPSHOT_INTERVAL_TICKS and cleared on stop`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        assertEquals(1, tripRepo.upsertSnapshotCalls)
        assertNotNull(tripRepo.activeSnapshot)

        tick(SNAPSHOT_INTERVAL_TICKS - 1)
        assertEquals(1, tripRepo.upsertSnapshotCalls)

        tick(1)
        assertEquals(2, tripRepo.upsertSnapshotCalls)
        assertEquals(SNAPSHOT_INTERVAL_TICKS * 1000L, tripRepo.activeSnapshot!!.elapsedMillis)

        session.stopTrip()
        assertNull(tripRepo.activeSnapshot)
        assertEquals(1, tripRepo.clearSnapshotCalls)
    }

    @Test
    fun `process death restores persisted snapshot into RECOVERED state with latched surcharges`() {
        val provider1 = FakeLocationProvider()
        val scope1 = newScope()
        val session1 = createSession(provider1, scope = scope1)

        session1.startTrip()
        val startFix = fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f)
        provider1.emit(startFix)
        for (i in 1..SNAPSHOT_INTERVAL_TICKS) {
            provider1.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
            tick(1)
        }
        val fareBeforeKill = session1.uiState.value.displayTotal
        val distanceBeforeKill = session1.uiState.value.distance
        val extrasBeforeKill = session1.uiState.value.displayExtras

        // Simulate abrupt process kill: cancel process scope without calling stopTrip().
        scope1.cancel()
        assertNotNull(tripRepo.activeSnapshot)

        // Advance wall clock by 2 hours while process is dead.
        dispatcher.scheduler.advanceTimeBy(2 * 60 * 60 * 1000L)
        dispatcher.scheduler.runCurrent()

        // Relaunch: new TripSessionManager sees the persisted snapshot.
        val session2 = createSession()
        val recovered = session2.uiState.value
        assertEquals(TripStatus.RECOVERED, recovered.tripStatus)
        assertFalse(recovered.isRunning)
        assertFalse(recovered.isHired)
        assertEquals(fareBeforeKill, recovered.displayTotal, 0.001)
        assertEquals(distanceBeforeKill, recovered.distance, 0.001)
        assertEquals(extrasBeforeKill, recovered.displayExtras, 0.001)
        assertEquals(SNAPSHOT_INTERVAL_TICKS * 1000L, recovered.duration)
    }

    @Test
    fun `resumeRecoveredTrip continues monotonically without billing dead gap or jumping GPS`() {
        val provider1 = FakeLocationProvider()
        val scope1 = newScope()
        val session1 = createSession(provider1, scope = scope1)

        session1.startTrip()
        val originalStart = fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f)
        provider1.emit(originalStart)
        for (i in 1..SNAPSHOT_INTERVAL_TICKS) {
            provider1.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
            tick(1)
        }
        val fareBeforeKill = session1.uiState.value.displayTotal
        val distanceBeforeKill = session1.uiState.value.distance
        scope1.cancel()

        // Process is dead for 1 hour.
        dispatcher.scheduler.advanceTimeBy(60 * 60 * 1000L)
        dispatcher.scheduler.runCurrent()

        val provider2 = FakeLocationProvider()
        val session2 = createSession(provider2)
        session2.resumeRecoveredTrip()

        assertEquals(TripStatus.IN_PROGRESS, session2.uiState.value.tripStatus)
        assertTrue(session2.uiState.value.isRunning)
        assertEquals(1, provider2.startCalls)

        // First GPS fix far away after relaunch re-anchors cleanly without adding jump distance.
        provider2.emit(fix(northMeters = 5_000.0, secondsAfterStart = 3605, speed = 15f))
        assertEquals(distanceBeforeKill, session2.uiState.value.distance, 0.5)

        // Subsequent driving adds normally and 1s tick bills only 1s, NOT the 1-hour dead gap.
        val lastFix = fix(northMeters = 5_015.0, secondsAfterStart = 3606, speed = 15f)
        provider2.emit(lastFix)
        tick(1)

        assertEquals(distanceBeforeKill + 15.0, session2.uiState.value.distance, 0.5)
        assertEquals((SNAPSHOT_INTERVAL_TICKS + 1) * 1000L, session2.uiState.value.duration)
        assertTrue(session2.uiState.value.displayTotal >= fareBeforeKill)

        session2.stopTrip()
        val saved = tripRepo.trips.value.single()
        assertEquals(originalStart.latitude, saved.startLatitude, 1e-9)
        assertEquals(lastFix.latitude, saved.endLatitude!!, 1e-9)
        assertNull(tripRepo.activeSnapshot)
    }

    @Test
    fun `finishRecoveredTrip saves persisted trip to history and clears snapshot`() {
        val provider1 = FakeLocationProvider()
        val scope1 = newScope()
        val session1 = createSession(provider1, scope = scope1)

        session1.startTrip()
        val firstFix = fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f)
        val lastFix = fix(northMeters = 75.0, secondsAfterStart = SNAPSHOT_INTERVAL_TICKS, speed = 15f)
        provider1.emit(firstFix)
        for (i in 1 until SNAPSHOT_INTERVAL_TICKS) {
            provider1.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
            tick(1)
        }
        provider1.emit(lastFix)
        tick(1)
        val expectedFare = session1.uiState.value.displayTotal
        scope1.cancel()

        val session2 = createSession()
        assertEquals(TripStatus.RECOVERED, session2.uiState.value.tripStatus)

        session2.finishRecoveredTrip()

        assertEquals(TripStatus.COMPLETED, session2.uiState.value.tripStatus)
        assertNull(tripRepo.activeSnapshot)
        val saved = tripRepo.trips.value.single()
        assertEquals(expectedFare, saved.totalFare, 0.001)
        assertEquals(firstFix.latitude, saved.startLatitude, 1e-9)
        assertEquals(lastFix.latitude, saved.endLatitude!!, 1e-9)
    }

    @Test
    fun `location services turned off mid-trip flags locationUnavailable and clears on return`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        assertFalse(session.uiState.value.locationUnavailable)

        provider.emitAvailability(false)
        assertTrue(session.uiState.value.locationUnavailable)

        provider.emitAvailability(true)
        assertFalse(session.uiState.value.locationUnavailable)
    }

    @Test
    fun `acceptable GPS fix clears stale locationUnavailable when permission is granted`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.onLocationPermissionResult(granted = true)
        session.startTrip()
        provider.emitAvailability(false)
        assertTrue(session.uiState.value.locationUnavailable)

        // Inaccurate fix must not clear the warning.
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 1, accuracy = 120f))
        assertTrue(session.uiState.value.locationUnavailable)

        // Acceptable fix confirms location is actively arriving and clears the warning.
        provider.emit(fix(northMeters = 10.0, secondsAfterStart = 2, accuracy = 5f))
        assertFalse(session.uiState.value.locationUnavailable)
    }

    @Test
    fun `acceptable GPS fix does not clear locationUnavailable when permission is denied`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        session.onLocationPermissionResult(granted = false)
        assertTrue(session.uiState.value.locationUnavailable)

        provider.emit(fix(northMeters = 10.0, secondsAfterStart = 2, accuracy = 5f))
        assertTrue(session.uiState.value.locationUnavailable)
    }

    @Test
    fun `disabling debug override mid-trip restarts real GPS updates`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        assertEquals(1, provider.startCalls)

        session.toggleDebugOverride(true)
        session.toggleDebugOverride(false)

        if (BuildConfig.DEBUG) {
            assertEquals(2, provider.startCalls)
        } else {
            assertFalse(session.uiState.value.debugConfig.isDebugOverrideEnabled)
            assertEquals(1, provider.startCalls)
        }
    }

    @Test
    fun `debug auto-increment cannot affect a real trip when debug override is off`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        // Attempt to start debug GOING while override is off.
        session.setDebugTripState(DebugTripState.GOING)
        session.startTrip()
        tick(5)

        assertEquals(0.0, session.uiState.value.distance, 0.0)
    }

    @Test
    fun `battery saver throttled fixes still accumulate distance and keep fare monotonic`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)
        session.startTrip()

        // Simulate 15s-spaced GPS fixes under battery saver at ~10 m/s.
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 10f))
        var previousTotal = session.uiState.value.displayTotal
        for (step in 1..4) {
            tick(15)
            provider.emit(fix(northMeters = 150.0 * step, secondsAfterStart = 15 * step, speed = 10f))
            tick(1)
            assertTrue(session.uiState.value.displayTotal >= previousTotal)
            previousTotal = session.uiState.value.displayTotal
        }

        assertEquals(600.0, session.uiState.value.distance, 2.0)
    }

    @Test
    fun `setKeepScreenOn updates uiState persists in preferences and restores on relaunch`() {
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true,
            keepScreenOn = false
        )
        val session = createSession(appPreferences = prefs)
        assertFalse(session.uiState.value.keepScreenOn)

        session.setKeepScreenOn(true)
        assertTrue(session.uiState.value.keepScreenOn)
        assertTrue(prefs.keepScreenOn)

        val relaunched = createSession(appPreferences = prefs)
        assertTrue(relaunched.uiState.value.keepScreenOn)

        relaunched.setKeepScreenOn(false)
        assertFalse(relaunched.uiState.value.keepScreenOn)
        assertFalse(prefs.keepScreenOn)
    }

    @Test
    fun `foreground service controller starts on start and resume and stops on stop and reset`() {
        val provider = FakeLocationProvider()
        val serviceController = FakeTripServiceController()
        val session = createSession(provider, tripServiceController = serviceController)

        session.startTrip()
        assertEquals(1, serviceController.startCalls)
        assertEquals(0, serviceController.stopCalls)

        // Repeated permission result while already available must not restart service redundantly.
        session.onLocationPermissionResult(granted = true)
        assertEquals(1, serviceController.startCalls)

        session.stopTrip()
        assertEquals(1, serviceController.stopCalls)

        // Duplicate stop is a no-op.
        session.stopTrip()
        assertEquals(1, serviceController.stopCalls)

        session.resetTrip()
        assertEquals(2, serviceController.stopCalls)
    }

    @Test
    fun `granting location permission mid-trip starts the foreground service`() {
        val provider = FakeLocationProvider(permissionGranted = false)
        val serviceController = FakeTripServiceController()
        val session = createSession(provider, tripServiceController = serviceController)

        session.startTrip()
        assertEquals(1, serviceController.startCalls)
        assertTrue(session.uiState.value.locationUnavailable)

        provider.permissionGranted = true
        session.onLocationPermissionResult(granted = true)

        assertFalse(session.uiState.value.locationUnavailable)
        assertEquals(2, serviceController.startCalls)
    }

    @Test
    fun `repository failures surface in uiState errorMessageRes and clearError dismisses it`() {
        val session = createSession()
        cityRepo.nextFailure = IllegalStateException("storage full")

        session.selectCity(1)
        assertEquals(R.string.session_error_switch_city, session.uiState.value.errorMessageRes)

        session.clearError()
        assertNull(session.uiState.value.errorMessageRes)
    }

    @Test
    fun `first launch inside covered city selects nearest city automatically without opening picker`() {
        val tokyo = CityRate(
            id = 2, cityName = "Tokyo", countryCode = "JP", isActive = false, currency = "¥",
            baseFare = 500.0, perMileRate = 694.0, perKmRate = 431.0, perMinuteWait = 70.59,
            minimumFare = 500.0, distanceUnit = DistanceUnit.KM, speedThreshold = 10.0,
            latitude = 35.6762, longitude = 139.6503
        )
        cityRepo.cities.value = listOf(newYork.copy(latitude = 40.7128, longitude = -74.0060), tokyo)
        cityRepo.activeCity.value = newYork.copy(latitude = 40.7128, longitude = -74.0060)

        val provider = FakeLocationProvider().apply {
            lastKnownFix = GpsFix(latitude = 35.6812, longitude = 139.7671, accuracyMeters = 10f, timestampMs = 1_000L) // Tokyo Station
        }
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = false,
            hasAcknowledgedDisclaimer = true
        )
        val session = createSession(provider, appPreferences = prefs)

        assertEquals(tokyo.id, session.uiState.value.activePricing?.id)
        assertEquals(tokyo.id, session.uiState.value.nearestCityId)
        assertTrue(prefs.hasSelectedInitialCity)
        assertFalse(session.uiState.value.showInitialCityPicker)
    }

    @Test
    fun `first launch outside supported city radius opens city picker`() {
        cityRepo.cities.value = listOf(newYork.copy(latitude = 40.7128, longitude = -74.0060))
        cityRepo.activeCity.value = newYork.copy(latitude = 40.7128, longitude = -74.0060)

        val provider = FakeLocationProvider().apply {
            lastKnownFix = GpsFix(latitude = -33.8688, longitude = 151.2093, accuracyMeters = 10f, timestampMs = 1_000L) // Sydney
        }
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = false,
            hasAcknowledgedDisclaimer = true
        )
        val session = createSession(provider, appPreferences = prefs)
        session.onLocationPermissionResult(granted = true)

        assertTrue(session.uiState.value.showInitialCityPicker)
        assertNull(session.uiState.value.nearestCityId)

        session.dismissInitialCityPicker()
        assertFalse(session.uiState.value.showInitialCityPicker)
        assertTrue(prefs.hasSelectedInitialCity)
    }

    @Test
    fun `first launch with denied location permission opens city picker`() {
        cityRepo.cities.value = listOf(newYork.copy(latitude = 40.7128, longitude = -74.0060))
        val provider = FakeLocationProvider(permissionGranted = false)
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = false,
            hasAcknowledgedDisclaimer = true
        )
        val session = createSession(provider, appPreferences = prefs)
        session.onLocationPermissionResult(granted = false)

        assertTrue(session.uiState.value.showInitialCityPicker)

        session.selectCity(newYork.id)
        assertFalse(session.uiState.value.showInitialCityPicker)
        assertTrue(prefs.hasSelectedInitialCity)
    }

    @Test
    fun `nearest city resolution never switches active city mid-trip`() {
        val tokyo = CityRate(
            id = 2, cityName = "Tokyo", countryCode = "JP", isActive = false, currency = "¥",
            baseFare = 500.0, perMileRate = 694.0, perKmRate = 431.0, perMinuteWait = 70.59,
            minimumFare = 500.0, distanceUnit = DistanceUnit.KM, speedThreshold = 10.0,
            latitude = 35.6762, longitude = 139.6503
        )
        cityRepo.cities.value = listOf(newYork.copy(latitude = 40.7128, longitude = -74.0060), tokyo)
        cityRepo.activeCity.value = newYork.copy(latitude = 40.7128, longitude = -74.0060)

        val provider = FakeLocationProvider(permissionGranted = false)
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = false,
            hasAcknowledgedDisclaimer = true
        )
        val session = createSession(provider, appPreferences = prefs)
        session.startTrip()

        provider.permissionGranted = true
        provider.lastKnownFix = GpsFix(latitude = 35.6812, longitude = 139.7671, accuracyMeters = 10f, timestampMs = 1_000L)
        session.onLocationPermissionResult(granted = true)

        assertEquals(newYork.id, session.uiState.value.activePricing?.id)
        assertFalse(prefs.hasSelectedInitialCity)
    }

    @Test
    fun `first run shows disclaimer dialog until acknowledged`() {
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = false
        )
        val session = createSession(appPreferences = prefs)

        assertTrue(session.uiState.value.showDisclaimerDialog)

        session.acknowledgeDisclaimer()

        assertFalse(session.uiState.value.showDisclaimerDialog)
        assertTrue(prefs.hasAcknowledgedDisclaimer)
    }

    @Test
    fun `stopTrip suspended in saveTrip does not clear new trip snapshot after resetTrip and startTrip`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        tick(2)
        val firstTripStart = tripRepo.activeSnapshot!!.startTimeMs

        val saveGate = CompletableDeferred<Unit>()
        tripRepo.saveTripGate = saveGate
        session.stopTrip()

        // While trip 1 is suspended inside saveTrip(), reset and start trip 2.
        tick(1)
        session.resetTrip()
        session.startTrip()

        // Release trip 1's saveTrip(); trip 1 is saved and trip 2's snapshot remains intact.
        saveGate.complete(Unit)
        dispatcher.scheduler.runCurrent()

        val savedTrips = tripRepo.trips.value
        assertEquals(1, savedTrips.size)
        assertEquals(firstTripStart, savedTrips.single().startTime)
        val currentSnapshot = tripRepo.activeSnapshot
        assertNotNull(currentSnapshot)
        assertTrue(currentSnapshot!!.startTimeMs > firstTripStart)
    }

    @Test
    fun `delayed snapshot suspended in saveActiveTripSnapshot does not resurrect after stopTrip and resetTrip`() {
        val provider = FakeLocationProvider()
        val session = createSession(provider)

        session.startTrip()
        tick(SNAPSHOT_INTERVAL_TICKS - 1)

        val snapshotGate = CompletableDeferred<Unit>()
        tripRepo.saveSnapshotGate = snapshotGate
        // Triggers the periodic 5s persistCurrentSnapshot(), suspended inside saveActiveTripSnapshot().
        tick(1)

        // Stop and reset while the periodic snapshot write is still in flight.
        session.stopTrip()
        session.resetTrip()

        snapshotGate.complete(Unit)
        dispatcher.scheduler.runCurrent()

        assertNull(tripRepo.activeSnapshot)
        assertEquals(1, tripRepo.trips.value.size)
    }

    @Test
    fun `coarse only permission marks approximate location without locationUnavailable and still resolves nearest city`() {
        val tokyo = CityRate(
            id = 2, cityName = "Tokyo", countryCode = "JP", isActive = false, currency = "¥",
            baseFare = 500.0, perMileRate = 694.0, perKmRate = 431.0, perMinuteWait = 70.59,
            minimumFare = 500.0, distanceUnit = DistanceUnit.KM, speedThreshold = 10.0,
            latitude = 35.6762, longitude = 139.6503
        )
        cityRepo.cities.value = listOf(newYork.copy(latitude = 40.7128, longitude = -74.0060), tokyo)
        cityRepo.activeCity.value = newYork.copy(latitude = 40.7128, longitude = -74.0060)

        val provider = FakeLocationProvider()
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = false,
            hasAcknowledgedDisclaimer = true
        )
        val session = createSession(provider, appPreferences = prefs)
        assertEquals(newYork.id, session.uiState.value.activePricing?.id)

        provider.lastKnownFix = GpsFix(latitude = 35.6812, longitude = 139.7671, accuracyMeters = 1000f, timestampMs = 1_000L)
        session.onLocationPermissionResult(
            level = LocationPermissionLevel.COARSE_ONLY,
            action = LocationPermissionAction.REQUEST_PERMISSION
        )

        assertTrue(session.uiState.value.isApproximateLocationOnly)
        assertFalse(session.uiState.value.locationUnavailable)
        assertEquals(LocationPermissionLevel.COARSE_ONLY, session.uiState.value.locationPermissionLevel)
        assertEquals(tokyo.id, session.uiState.value.nearestCityId)
        assertEquals(tokyo.id, session.uiState.value.activePricing?.id)

        session.onLocationPermissionResult(
            level = LocationPermissionLevel.FINE,
            action = LocationPermissionAction.OPEN_APP_SETTINGS
        )

        assertFalse(session.uiState.value.isApproximateLocationOnly)
        assertFalse(session.uiState.value.locationUnavailable)
        assertEquals(LocationPermissionLevel.FINE, session.uiState.value.locationPermissionLevel)
        assertEquals(LocationPermissionAction.REQUEST_PERMISSION, session.uiState.value.locationPermissionAction)
    }

    @Test
    fun `denied permission with OPEN_APP_SETTINGS updates locationPermissionAction`() {
        val session = createSession()

        session.onLocationPermissionResult(
            level = LocationPermissionLevel.NONE,
            action = LocationPermissionAction.OPEN_APP_SETTINGS
        )

        assertTrue(session.uiState.value.locationUnavailable)
        assertFalse(session.uiState.value.isApproximateLocationOnly)
        assertEquals(LocationPermissionLevel.NONE, session.uiState.value.locationPermissionLevel)
        assertEquals(LocationPermissionAction.OPEN_APP_SETTINGS, session.uiState.value.locationPermissionAction)
    }
}
