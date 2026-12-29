package com.happypuppy.taximeter.presentation.viewmodels

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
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
import com.happypuppy.taximeter.fakes.SchedulerClock
import com.happypuppy.taximeter.fakes.GpsFixes.fix
import com.happypuppy.taximeter.fakes.preSyncedRatesSynchronizer
import com.happypuppy.taximeter.services.STALE_SPEED_TIMEOUT_MS
import com.happypuppy.taximeter.services.TripSessionManager
import com.happypuppy.taximeter.utils.FareCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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

/**
 * Unit tests for [TaxiMeterViewModel] using in-memory DAO fakes and a no-op
 * location client. [UnconfinedTestDispatcher] as Main makes every
 * `viewModelScope.launch` and StateFlow emission run eagerly, so state can be
 * asserted synchronously after each fake DB change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaxiMeterViewModelTest {

    private val cityDao = FakeCityRepository()
    private val surchargeDao = FakeSurchargeRepository()
    private val tripDao = FakeTripRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionScope = CoroutineScope(SupervisorJob() + dispatcher)

    /** Friday 2026-07-10 14:30 UTC, matching FareCalculatorTest. */
    private val fixedClock: Clock =
        Clock.fixed(Instant.parse("2026-07-10T14:30:00Z"), ZoneOffset.UTC)

    private val newYork = city(id = 1, name = "New York City", isActive = true)
    private val london = city(id = 2, name = "London", currency = "£", distanceUnit = DistanceUnit.KM, isActive = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        cityDao.cities.value = listOf(newYork, london)
        cityDao.activeCity.value = newYork
        surchargeDao.flowFor(newYork.id).value = listOf(surcharge(id = 10, cityId = newYork.id, name = "NYC Fee"))
        surchargeDao.flowFor(london.id).value = listOf(surcharge(id = 20, cityId = london.id, name = "London Fee"))
    }

    @After
    fun tearDown() {
        sessionScope.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        locationProvider: FakeLocationProvider = FakeLocationProvider(),
        soundPlayer: FakeMeterSoundPlayer = FakeMeterSoundPlayer(),
        appPreferences: FakeAppPreferences = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true
        )
    ): TaxiMeterViewModel = TaxiMeterViewModel(
        TripSessionManager(
            cityRepository = cityDao,
            surchargeRepository = surchargeDao,
            tripRepository = tripDao,
            ratesSynchronizer = preSyncedRatesSynchronizer(cityDao, surchargeDao, appPreferences),
            appPreferences = appPreferences,
            locationProvider = locationProvider,
            debugLocation = FakeDebugLocationController(locationProvider),
            tripServiceController = FakeTripServiceController(),
            soundPlayer = soundPlayer,
            fareCalculator = FareCalculator(fixedClock),
            clock = SchedulerClock(dispatcher.scheduler),
            scope = sessionScope
        )
    )

    /** Runs one trip tick (the ViewModel's once-per-second loop) in virtual time. */
    private fun tick() {
        dispatcher.scheduler.advanceTimeBy(1000)
        dispatcher.scheduler.runCurrent()
    }

    @Test
    fun `initial state mirrors active city and its surcharges`() {
        val viewModel = createViewModel()
        val state = viewModel.uiState.value

        assertEquals(newYork, state.activePricing)
        assertEquals("$", state.currency)
        assertEquals(listOf("NYC Fee"), state.surcharges.map { it.name })
        assertEquals(2, state.availableCities.size)
    }

    @Test
    fun `switching active city replaces surcharges with the new city's`() {
        val viewModel = createViewModel()

        cityDao.activeCity.value = london

        val state = viewModel.uiState.value
        assertEquals(london, state.activePricing)
        assertEquals("£", state.currency)
        assertEquals(listOf("London Fee"), state.surcharges.map { it.name })
    }

    @Test
    fun `surcharge updates from a previously active city are ignored after switching`() {
        // Regression for P1-3: each city change used to launch a new collector without
        // cancelling the old one, so a late emission from the old city's query would
        // overwrite the surcharges shown for the current city.
        val viewModel = createViewModel()
        cityDao.activeCity.value = london

        surchargeDao.flowFor(newYork.id).value =
            listOf(surcharge(id = 11, cityId = newYork.id, name = "Stale NYC Fee"))

        assertEquals(listOf("London Fee"), viewModel.uiState.value.surcharges.map { it.name })
    }

    @Test
    fun `surcharge changes for the current city are reflected live`() {
        val viewModel = createViewModel()

        surchargeDao.flowFor(newYork.id).value = listOf(
            surcharge(id = 10, cityId = newYork.id, name = "NYC Fee"),
            surcharge(id = 12, cityId = newYork.id, name = "Night", value = 1.0)
        )

        assertEquals(listOf("NYC Fee", "Night"), viewModel.uiState.value.surcharges.map { it.name })
    }

    @Test
    fun `debug city override switches the surcharge source without touching the DB`() {
        val viewModel = createViewModel()

        viewModel.setDebugCity(london.id)

        assertEquals(london, viewModel.uiState.value.activePricing)
        assertEquals(listOf("London Fee"), viewModel.uiState.value.surcharges.map { it.name })
        // Debug override is presentation-only; the persisted active city is unchanged.
        assertEquals(newYork, cityDao.activeCity.value)
    }

    @Test
    fun `startTrip without location permission still runs the meter and stopTrip saves the trip`() {
        // Regression for P0-2: SecurityException from the location client must not
        // propagate out of startTrip.
        val viewModel = createViewModel(
            locationProvider = FakeLocationProvider(permissionGranted = false)
        )

        viewModel.startTrip()

        val running = viewModel.uiState.value
        assertTrue(running.isRunning)
        assertTrue(running.isHired)
        assertEquals(TripStatus.IN_PROGRESS, running.tripStatus)
        assertEquals(newYork.baseFare, running.displayTotal, 0.001)

        viewModel.stopTrip()

        val stopped = viewModel.uiState.value
        assertEquals(TripStatus.COMPLETED, stopped.tripStatus)
        assertEquals(1, tripDao.trips.value.size)
        assertEquals(newYork.id, tripDao.trips.value.single().cityId)
    }

    @Test
    fun `location is not flagged unavailable before any permission result or trip`() {
        val viewModel = createViewModel(FakeLocationProvider(permissionGranted = false))

        assertFalse(viewModel.uiState.value.locationUnavailable)
    }

    @Test
    fun `a denied permission result flags location unavailable and a grant clears it`() {
        val viewModel = createViewModel()

        viewModel.onLocationPermissionResult(granted = false)
        assertTrue(viewModel.uiState.value.locationUnavailable)

        viewModel.onLocationPermissionResult(granted = true)
        assertFalse(viewModel.uiState.value.locationUnavailable)
    }

    @Test
    fun `startTrip flags location unavailable when the provider cannot start`() {
        val viewModel = createViewModel(FakeLocationProvider(permissionGranted = false))

        viewModel.startTrip()

        assertTrue(viewModel.uiState.value.locationUnavailable)
    }

    @Test
    fun `startTrip clears a stale location unavailable flag when updates start`() {
        val viewModel = createViewModel(FakeLocationProvider(permissionGranted = true))
        viewModel.onLocationPermissionResult(granted = false)

        viewModel.startTrip()

        assertFalse(viewModel.uiState.value.locationUnavailable)
    }

    @Test
    fun `granting permission during a trip restarts location updates and clears the flag`() {
        val provider = FakeLocationProvider(permissionGranted = false)
        val viewModel = createViewModel(provider)
        viewModel.startTrip()
        assertTrue(viewModel.uiState.value.locationUnavailable)

        provider.permissionGranted = true
        viewModel.onLocationPermissionResult(granted = true)

        assertFalse(viewModel.uiState.value.locationUnavailable)
        assertEquals(2, provider.startCalls)
    }

    @Test
    fun `granting permission while idle does not start location updates`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)

        viewModel.onLocationPermissionResult(granted = true)

        assertEquals(0, provider.startCalls)
    }

    @Test
    fun `resetTrip clears fare and status back to idle`() {
        val viewModel = createViewModel()
        viewModel.startTrip()
        viewModel.stopTrip()

        viewModel.resetTrip()

        val state = viewModel.uiState.value
        assertEquals(TripStatus.IDLE, state.tripStatus)
        assertEquals(0.0, state.displayTotal, 0.001)
        assertEquals(0L, state.duration)
        assertEquals(1, state.currentRateNumber)
    }

    @Test
    fun `location updates move distance and speed but only the tick recalculates the fare`() {
        // Regression for W1.3: the location callback used to recalculate the fare as well as the
        // once-per-second tick, so the fare was advanced twice per second.
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()
        val beforeLocation = viewModel.uiState.value

        viewModel.addDebugDistance(METERS_PER_MILE)

        val afterLocation = viewModel.uiState.value
        assertEquals(METERS_PER_MILE, afterLocation.distance, 0.001)
        assertTrue(afterLocation.currentSpeed > 0f)
        assertNull(afterLocation.fareBreakdown)
        assertEquals(beforeLocation.displayTotal, afterLocation.displayTotal, 0.0)
        assertEquals(beforeLocation.currentFare, afterLocation.currentFare, 0.0)

        tick()

        val afterTick = viewModel.uiState.value
        assertNotNull(afterTick.fareBreakdown)
        assertTrue(afterTick.displayTotal > beforeLocation.displayTotal)
    }

    @Test
    fun `real gps fixes along a straight drive add the driven distance`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        // 15 m/s due north for 20 s, one fix per second.
        for (i in 0..20) {
            provider.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
        }

        val state = viewModel.uiState.value
        assertEquals(300.0, state.distance, 1.0)
        assertEquals(15f, state.currentSpeed, 0.001f)
    }

    @Test
    fun `stationary gps noise adds no distance`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        // Wobble of up to 3 m around one spot, well inside the 10 m accuracy radius.
        val wobble = doubleArrayOf(2.1, -1.4, 3.0, -2.7, 0.6, -3.0, 1.8, 2.9, -0.5, -2.2)
        for (i in 0..60) {
            provider.emit(
                fix(
                    northMeters = wobble[i % wobble.size],
                    eastMeters = wobble[(i * 7) % wobble.size],
                    secondsAfterStart = i,
                    accuracy = 10f,
                    speed = 0.1f
                )
            )
        }

        assertEquals(0.0, viewModel.uiState.value.distance, 0.0)
    }

    @Test
    fun `a low accuracy fix mid drive is dropped and the full drive is still billed`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        for (i in 0..20) {
            val bad = i == 10
            provider.emit(
                fix(
                    northMeters = if (bad) 15.0 * i + 400.0 else 15.0 * i,
                    secondsAfterStart = i,
                    accuracy = if (bad) 150f else 5f,
                    speed = 15f
                )
            )
        }

        assertEquals(300.0, viewModel.uiState.value.distance, 1.0)
    }

    @Test
    fun `an isolated glitch fix far from the route adds no distance`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        for (i in 0..20) {
            val glitch = i == 10
            provider.emit(
                fix(
                    northMeters = if (glitch) 50_000.0 else 15.0 * i,
                    secondsAfterStart = i,
                    speed = 15f
                )
            )
        }

        assertEquals(300.0, viewModel.uiState.value.distance, 1.0)
    }

    @Test
    fun `reported doppler speed is preferred over the speed implied by the fixes`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        // The fixes are 20 m apart one second apart, but the receiver reports 12 m/s.
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 12f))
        provider.emit(fix(northMeters = 20.0, secondsAfterStart = 1, speed = 12f))

        assertEquals(12f, viewModel.uiState.value.currentSpeed, 0.001f)
    }

    @Test
    fun `speed falls back to distance over time when the fix reports none`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        for (i in 0..5) {
            provider.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = null))
        }

        assertEquals(15f, viewModel.uiState.value.currentSpeed, 0.1f)
    }

    @Test
    fun `speed of a low accuracy fix is ignored`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f))
        provider.emit(fix(northMeters = 15.0, secondsAfterStart = 1, speed = 15f))

        provider.emit(fix(northMeters = 30.0, secondsAfterStart = 2, accuracy = 150f, speed = 40f))

        assertEquals(15f, viewModel.uiState.value.currentSpeed, 0.001f)
    }

    @Test
    fun `speed counts as unknown after a few seconds without a fix so waiting is billed`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f))
        provider.emit(fix(northMeters = 15.0, secondsAfterStart = 1, speed = 15f))

        // Just inside the timeout the last speed still holds.
        repeat((STALE_SPEED_TIMEOUT_MS / 1000).toInt() - 1) { tick() }
        assertEquals(15f, viewModel.uiState.value.currentSpeed, 0.001f)
        assertEquals(1, viewModel.uiState.value.currentRateNumber)

        // A tunnel: no fix for the whole timeout.
        tick()
        assertEquals(0f, viewModel.uiState.value.currentSpeed, 0.0f)
        assertEquals(2, viewModel.uiState.value.currentRateNumber)

        // Fixes resume and the speed comes back.
        provider.emit(fix(northMeters = 100.0, secondsAfterStart = 8, speed = 15f))
        assertEquals(15f, viewModel.uiState.value.currentSpeed, 0.001f)
    }

    @Test
    fun `a steady stream of fixes never goes stale`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        for (i in 0..20) {
            provider.emit(fix(northMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
            tick()
        }

        assertEquals(15f, viewModel.uiState.value.currentSpeed, 0.001f)
        assertEquals(1, viewModel.uiState.value.currentRateNumber)
    }

    @Test
    fun `saved trip records the first accepted fix as start and the last as end`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()

        // A poor first fix is skipped; the start is the first one the filter accepts.
        provider.emit(fix(northMeters = 900.0, secondsAfterStart = 0, accuracy = 150f))
        val first = fix(northMeters = 0.0, secondsAfterStart = 1)
        val last = fix(northMeters = 300.0, secondsAfterStart = 21)
        provider.emit(first)
        for (i in 2..20) provider.emit(fix(northMeters = 15.0 * (i - 1), secondsAfterStart = i))
        provider.emit(last)
        viewModel.stopTrip()

        val trip = tripDao.trips.value.single()
        assertEquals(first.latitude, trip.startLatitude, 1e-9)
        assertEquals(first.longitude, trip.startLongitude, 1e-9)
        assertEquals(last.latitude, trip.endLatitude!!, 1e-9)
        assertEquals(last.longitude, trip.endLongitude!!, 1e-9)
    }

    @Test
    fun `a second trip records its own start coordinates`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0))
        viewModel.stopTrip()
        viewModel.resetTrip()

        viewModel.startTrip()
        val secondStart = fix(northMeters = 1_000.0, secondsAfterStart = 600)
        provider.emit(secondStart)
        viewModel.stopTrip()

        val trip = tripDao.trips.value.last()
        assertEquals(secondStart.latitude, trip.startLatitude, 1e-9)
    }

    @Test
    fun `a trip without any fix saves zero start coordinates and no end coordinates`() {
        val viewModel = createViewModel(FakeLocationProvider())
        viewModel.startTrip()
        viewModel.stopTrip()

        val trip = tripDao.trips.value.single()
        assertEquals(0.0, trip.startLatitude, 0.0)
        assertEquals(0.0, trip.startLongitude, 0.0)
        assertNull(trip.endLatitude)
        assertNull(trip.endLongitude)
    }

    @Test
    fun `switching the debug override off mid trip does not turn the first real fix into a jump`() {
        val provider = FakeLocationProvider()
        val viewModel = createViewModel(provider)
        viewModel.startTrip()
        provider.emit(fix(northMeters = 0.0, secondsAfterStart = 0, speed = 15f))
        provider.emit(fix(northMeters = 15.0, secondsAfterStart = 1, speed = 15f))
        assertEquals(15.0, viewModel.uiState.value.distance, 0.5)

        viewModel.toggleDebugOverride(true)
        viewModel.toggleDebugOverride(false)

        // 2 km on after 100 s is a plausible 20 m/s, so only a stale anchor would bill it.
        provider.emit(fix(northMeters = 2_000.0, secondsAfterStart = 100, speed = 20f))
        assertEquals(15.0, viewModel.uiState.value.distance, 0.5)

        // The jump fix is the new anchor, so driving on is billed normally.
        provider.emit(fix(northMeters = 2_020.0, secondsAfterStart = 101, speed = 20f))
        assertEquals(35.0, viewModel.uiState.value.distance, 0.5)
    }

    @Test
    fun `rate indicator reads the mile city threshold as mph`() {
        // New York's threshold of 12 is 12 mph: 11 mph waits (rate 2), 12 mph bills distance (rate 1).
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(11f)
        viewModel.startTrip()
        viewModel.addDebugDistance(10.0)
        tick()
        assertEquals(2, viewModel.uiState.value.currentRateNumber)

        viewModel.setDebugSpeed(12f)
        viewModel.addDebugDistance(10.0)
        tick()
        assertEquals(1, viewModel.uiState.value.currentRateNumber)
    }

    @Test
    fun `rate indicator reads the km city threshold as km per hour`() {
        val viewModel = createViewModel()
        viewModel.setDebugCity(london.id)
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(11f)
        viewModel.startTrip()
        viewModel.addDebugDistance(10.0)
        tick()
        assertEquals(2, viewModel.uiState.value.currentRateNumber)

        viewModel.setDebugSpeed(12f)
        viewModel.addDebugDistance(10.0)
        tick()
        assertEquals(1, viewModel.uiState.value.currentRateNumber)
    }

    @Test
    fun `debug override bills the displayed debug distance`() {
        // Regression for W1.4: debug fares were computed from the real-GPS distance (always zero
        // in debug), while the screen showed the debug distance.
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()

        viewModel.addDebugDistance(METERS_PER_MILE)
        tick()

        val state = viewModel.uiState.value
        assertEquals(METERS_PER_MILE, state.distance, 0.001)
        assertEquals(newYork.perMileRate, state.fareBreakdown!!.distanceFare, 0.001)
        assertEquals(newYork.baseFare + newYork.perMileRate + 2.0, state.displayTotal, 0.001)
    }

    @Test
    fun `debug distance reset mid-trip never lowers the fare and later distance is still billed`() {
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()
        viewModel.addDebugDistance(METERS_PER_MILE)
        tick()
        val beforeReset = viewModel.uiState.value

        // IDLE zeroes the debug counter (it goes backwards); then 500 m more are driven.
        viewModel.setDebugTripState(DebugTripState.IDLE)
        tick()
        assertTrue(viewModel.uiState.value.displayTotal >= beforeReset.displayTotal)
        assertEquals(METERS_PER_MILE, viewModel.uiState.value.distance, 0.001)
        viewModel.addDebugDistance(500.0)
        tick()

        val afterReset = viewModel.uiState.value
        assertTrue(afterReset.displayTotal >= beforeReset.displayTotal)
        assertEquals(METERS_PER_MILE + 500.0, afterReset.distance, 0.001)
        assertEquals(
            (METERS_PER_MILE + 500.0) / METERS_PER_MILE * newYork.perMileRate,
            afterReset.fareBreakdown!!.distanceFare,
            0.001
        )
    }

    @Test
    fun `debug distance from before the trip is not billed to the next trip`() {
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()
        viewModel.addDebugDistance(METERS_PER_MILE)
        tick()
        viewModel.stopTrip()
        viewModel.resetTrip()

        viewModel.startTrip()
        viewModel.addDebugDistance(100.0)
        tick()

        val state = viewModel.uiState.value
        assertEquals(100.0, state.distance, 0.001)
        assertEquals(100.0 / METERS_PER_MILE * newYork.perMileRate, state.fareBreakdown!!.distanceFare, 0.001)
    }

    @Test
    fun `re-enabling debug override mid-trip bills only distance driven after the switch`() {
        val viewModel = createViewModel()
        viewModel.toggleDebugOverride(true)
        viewModel.setDebugSpeed(60f)
        viewModel.startTrip()
        viewModel.addDebugDistance(METERS_PER_MILE)
        tick()
        val beforeSwitch = viewModel.uiState.value

        // Switching the source off and on again restarts the debug counter from zero.
        viewModel.toggleDebugOverride(false)
        viewModel.toggleDebugOverride(true)
        viewModel.addDebugDistance(200.0)
        tick()

        val afterSwitch = viewModel.uiState.value
        assertTrue(afterSwitch.displayTotal >= beforeSwitch.displayTotal)
        assertEquals(METERS_PER_MILE + 200.0, afterSwitch.distance, 0.001)
        assertEquals(
            (METERS_PER_MILE + 200.0) / METERS_PER_MILE * newYork.perMileRate,
            afterSwitch.fareBreakdown!!.distanceFare,
            0.001
        )
    }

    @Test
    fun `city selection is ignored while a trip is running`() {
        val viewModel = createViewModel()
        viewModel.startTrip()

        viewModel.selectCity(london.id)
        viewModel.setDebugCity(london.id)

        assertEquals(newYork, cityDao.activeCity.value)
        assertEquals(newYork, viewModel.uiState.value.activePricing)

        viewModel.stopTrip()
        viewModel.selectCity(london.id)

        assertEquals(london.id, viewModel.uiState.value.activePricing?.id)
    }

    @Test
    fun `stopTrip saves a fare that already includes the minimum fare`() {
        val pricey = newYork.copy(minimumFare = 8.00)
        cityDao.cities.value = listOf(pricey, london)
        cityDao.activeCity.value = pricey
        val viewModel = createViewModel()

        viewModel.startTrip()
        viewModel.stopTrip()

        assertEquals(8.00, tripDao.trips.value.single().totalFare, 0.001)
    }

    @Test
    fun `calling startTrip twice does not start a second tick loop`() {
        val viewModel = createViewModel()
        viewModel.startTrip()
        viewModel.startTrip()
        viewModel.stopTrip()

        // After stop, no tick loop may still be alive: advancing time must not change state.
        val before = viewModel.uiState.value
        tick()
        tick()
        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun `sound effects default to off and toggle persists across relaunch`() {
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true
        )
        val firstSoundPlayer = FakeMeterSoundPlayer()
        val firstViewModel = createViewModel(
            soundPlayer = firstSoundPlayer,
            appPreferences = prefs
        )

        assertFalse(firstViewModel.uiState.value.soundEffectsEnabled)
        assertFalse(prefs.soundEffectsEnabled)
        assertFalse(firstSoundPlayer.isEnabled)

        firstViewModel.setSoundEffectsEnabled(true)

        assertTrue(firstViewModel.uiState.value.soundEffectsEnabled)
        assertTrue(prefs.soundEffectsEnabled)
        assertTrue(firstSoundPlayer.isEnabled)

        // Simulate app relaunch with a new session reading the persisted preference.
        val relaunchedSoundPlayer = FakeMeterSoundPlayer()
        val relaunchedViewModel = createViewModel(
            soundPlayer = relaunchedSoundPlayer,
            appPreferences = prefs
        )

        assertTrue(relaunchedViewModel.uiState.value.soundEffectsEnabled)
        assertTrue(relaunchedSoundPlayer.isEnabled)
        assertTrue(relaunchedSoundPlayer.playedEvents.isEmpty())

        relaunchedViewModel.setSoundEffectsEnabled(false)
        assertFalse(relaunchedViewModel.uiState.value.soundEffectsEnabled)
        assertFalse(prefs.soundEffectsEnabled)
        assertFalse(relaunchedSoundPlayer.isEnabled)
    }

    private fun city(
        id: Int,
        name: String,
        currency: String = "$",
        distanceUnit: DistanceUnit = DistanceUnit.MILE,
        isActive: Boolean
    ): CityRate = CityRate(
        id = id,
        cityName = name,
        countryCode = "US",
        isActive = isActive,
        currency = currency,
        baseFare = 3.30,
        perMileRate = 2.50,
        perKmRate = 1.55,
        perMinuteWait = 0.70,
        minimumFare = 3.30,
        distanceUnit = distanceUnit,
        speedThreshold = 12.0,
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun surcharge(
        id: Int,
        cityId: Int,
        name: String,
        value: Double = 2.0
    ): SurchargeRule = SurchargeRule(
        id = id,
        cityId = cityId,
        name = name,
        type = SurchargeType.FIXED,
        value = value,
        startTime = null,
        endTime = null,
        daysOfWeek = null,
        isActive = true
    )

    private companion object {
        const val METERS_PER_MILE = 1609.344
    }
}
