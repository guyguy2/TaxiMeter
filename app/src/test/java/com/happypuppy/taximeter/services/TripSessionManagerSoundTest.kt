package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.GpsFix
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
import com.happypuppy.taximeter.fakes.preSyncedRatesSynchronizer
import com.happypuppy.taximeter.utils.FareCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TripSessionManagerSoundTest {

    private val cityRepo = FakeCityRepository()
    private val surchargeRepo = FakeSurchargeRepository()
    private val tripRepo = FakeTripRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val scopes = mutableListOf<CoroutineScope>()

    private var fareClockInstant: Instant = Instant.parse("2026-07-10T14:30:00Z")
    private val mutableFareClock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = fareClockInstant
    }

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
        latitude = 40.7128,
        longitude = -74.0060
    )

    private val london = CityRate(
        id = 2,
        cityName = "London",
        countryCode = "GB",
        isActive = false,
        currency = "£",
        baseFare = 3.80,
        perMileRate = 3.00,
        perKmRate = 1.86,
        perMinuteWait = 0.60,
        minimumFare = 3.80,
        distanceUnit = DistanceUnit.KM,
        speedThreshold = 12.0,
        latitude = 51.5074,
        longitude = -0.1278
    )

    private val nycFixedFee = SurchargeRule(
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
        fareClockInstant = Instant.parse("2026-07-10T14:30:00Z")
        cityRepo.cities.value = listOf(newYork, london)
        cityRepo.activeCity.value = newYork
        surchargeRepo.flowFor(newYork.id).value = emptyList()
        surchargeRepo.flowFor(london.id).value = emptyList()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher).also { scopes.add(it) }

    private fun createSession(
        soundPlayer: FakeMeterSoundPlayer = FakeMeterSoundPlayer(),
        locationProvider: FakeLocationProvider = FakeLocationProvider(),
        soundEnabled: Boolean = true,
        hasSelectedInitialCity: Boolean = true,
        scope: CoroutineScope = newScope()
    ): TripSessionManager {
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = hasSelectedInitialCity,
            hasAcknowledgedDisclaimer = true,
            soundEffectsEnabled = soundEnabled
        )
        return TripSessionManager(
            cityRepository = cityRepo,
            surchargeRepository = surchargeRepo,
            tripRepository = tripRepo,
            ratesSynchronizer = preSyncedRatesSynchronizer(cityRepo, surchargeRepo, prefs),
            appPreferences = prefs,
            locationProvider = locationProvider,
            debugLocation = FakeDebugLocationController(locationProvider),
            tripServiceController = FakeTripServiceController(),
            soundPlayer = soundPlayer,
            fareCalculator = FareCalculator(mutableFareClock),
            clock = SchedulerClock(dispatcher.scheduler),
            scope = scope
        )
    }

    private fun tick(seconds: Int = 1) {
        repeat(seconds) {
            dispatcher.scheduler.advanceTimeBy(1000)
            dispatcher.scheduler.runCurrent()
        }
    }

    @Test
    fun `when sound effects are disabled no events are emitted across entire trip lifecycle`() {
        surchargeRepo.flowFor(newYork.id).value = listOf(nycFixedFee)
        val soundPlayer = FakeMeterSoundPlayer()
        val provider = FakeLocationProvider()
        val session = createSession(
            soundPlayer = soundPlayer,
            locationProvider = provider,
            soundEnabled = false
        )

        assertFalse(session.uiState.value.soundEffectsEnabled)
        assertFalse(soundPlayer.isEnabled)

        session.selectCity(london.id)
        session.selectCity(newYork.id)
        session.startTrip()
        provider.emitAvailability(false)
        provider.emitAvailability(true)
        tick(5)
        session.stopTrip()
        session.resetTrip()

        assertTrue(
            "Expected zero emitted events when sound effects are disabled, got ${soundPlayer.playedEvents}",
            soundPlayer.playedEvents.isEmpty()
        )
    }

    @Test
    fun `start stop and reset emit expected cues and guard duplicate or no-op calls`() {
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer)

        // Init must not emit any sound.
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Reset while already IDLE is a no-op with no sound.
        session.resetTrip()
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Start emits TRIP_START once; duplicate startTrip while IN_PROGRESS does not duplicate.
        session.startTrip()
        session.startTrip()
        assertEquals(listOf(MeterSoundEvent.TRIP_START), soundPlayer.playedEvents)

        // Stop emits TRIP_STOP (suppressing final-tick fare sound); duplicate stop emits nothing.
        session.stopTrip()
        session.stopTrip()
        assertEquals(
            listOf(MeterSoundEvent.TRIP_START, MeterSoundEvent.TRIP_STOP),
            soundPlayer.playedEvents
        )

        // Reset from COMPLETED emits TRIP_RESET; second reset while IDLE emits nothing.
        session.resetTrip()
        session.resetTrip()
        assertEquals(
            listOf(
                MeterSoundEvent.TRIP_START,
                MeterSoundEvent.TRIP_STOP,
                MeterSoundEvent.TRIP_RESET
            ),
            soundPlayer.playedEvents
        )
    }

    @Test
    fun `process death restore emits nothing while resume and finish emit distinct cues`() {
        surchargeRepo.flowFor(newYork.id).value = listOf(nycFixedFee)
        val scope1 = newScope()
        val sound1 = FakeMeterSoundPlayer()
        val session1 = createSession(soundPlayer = sound1, scope = scope1)

        session1.startTrip()
        tick(SNAPSHOT_INTERVAL_TICKS)
        scope1.cancel()

        // Relaunch with sound enabled: restoring into RECOVERED must be completely silent.
        val sound2 = FakeMeterSoundPlayer()
        val session2 = createSession(soundPlayer = sound2)
        assertEquals(TripStatus.RECOVERED, session2.uiState.value.tripStatus)
        assertTrue(
            "Restoring a persisted snapshot must not play any sound",
            sound2.playedEvents.isEmpty()
        )

        // Resume emits TRIP_RESUME (distinct from TRIP_START) and does NOT re-fire SURCHARGE_ADDED.
        session2.resumeRecoveredTrip()
        assertEquals(listOf(MeterSoundEvent.TRIP_RESUME), sound2.playedEvents)

        // Calling resumeRecoveredTrip again while IN_PROGRESS is a no-op.
        session2.resumeRecoveredTrip()
        assertEquals(listOf(MeterSoundEvent.TRIP_RESUME), sound2.playedEvents)

        // First tick after resume should emit FARE_TICK, NOT SURCHARGE_ADDED for already-latched fee.
        tick(1)
        assertEquals(
            listOf(MeterSoundEvent.TRIP_RESUME, MeterSoundEvent.FARE_TICK),
            sound2.playedEvents
        )

        // Now test finishRecoveredTrip on a second recovery cycle.
        tick(SNAPSHOT_INTERVAL_TICKS)
        val scope3 = newScope()
        val sound3 = FakeMeterSoundPlayer()
        val session3 = createSession(soundPlayer = sound3, scope = scope3)
        assertEquals(TripStatus.RECOVERED, session3.uiState.value.tripStatus)
        assertTrue(sound3.playedEvents.isEmpty())

        session3.finishRecoveredTrip()
        session3.finishRecoveredTrip() // duplicate no-op
        assertEquals(listOf(MeterSoundEvent.TRIP_STOP), sound3.playedEvents)
    }

    @Test
    fun `fare tick emits when displayFare rises and enforces cooldown across consecutive ticks`() {
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer)

        session.startTrip()
        soundPlayer.clearEvents()

        // t=1s: waiting fare rises ($0.70/min ~= $0.0117/s -> +1 cent) -> emits FARE_TICK.
        tick(1)
        assertEquals(listOf(MeterSoundEvent.FARE_TICK), soundPlayer.playedEvents)

        // t=2s: fare rises again, but only 1s elapsed (< FARE_TICK_COOLDOWN_MS = 2s) -> debounced.
        tick(1)
        assertEquals(listOf(MeterSoundEvent.FARE_TICK), soundPlayer.playedEvents)

        // t=3s: 2s elapsed since last tick -> emits second FARE_TICK.
        tick(1)
        assertEquals(
            listOf(MeterSoundEvent.FARE_TICK, MeterSoundEvent.FARE_TICK),
            soundPlayer.playedEvents
        )

        // t=4s: debounced; t=5s: emits third FARE_TICK.
        tick(2)
        assertEquals(
            listOf(
                MeterSoundEvent.FARE_TICK,
                MeterSoundEvent.FARE_TICK,
                MeterSoundEvent.FARE_TICK
            ),
            soundPlayer.playedEvents
        )
    }

    @Test
    fun `fare tick does not fire when fare remains unchanged`() {
        val zeroWaitCity = newYork.copy(perMinuteWait = 0.0)
        cityRepo.cities.value = listOf(zeroWaitCity)
        cityRepo.activeCity.value = zeroWaitCity
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer)

        session.startTrip()
        soundPlayer.clearEvents()

        tick(5)
        assertTrue(
            "Expected no FARE_TICK when neither displayFare nor displayTotal increased",
            soundPlayer.playedEvents.isEmpty()
        )
    }

    @Test
    fun `surcharge added fires once on latch for fixed and percentage surcharges and on mid-trip window`() {
        val percentageTax = SurchargeRule(
            id = 20,
            cityId = 1,
            name = "Excise Tax",
            type = SurchargeType.PERCENTAGE,
            value = 10.0,
            startTime = null,
            endTime = null,
            daysOfWeek = null,
            isActive = true
        )
        val nightFee = SurchargeRule(
            id = 21,
            cityId = 1,
            name = "Overnight",
            type = SurchargeType.FIXED,
            value = 1.50,
            startTime = "20:00",
            endTime = "06:00",
            daysOfWeek = null,
            isActive = true
        )
        surchargeRepo.flowFor(newYork.id).value = listOf(percentageTax, nightFee)
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer)

        session.startTrip()
        soundPlayer.clearEvents()

        // Tick 1: percentage surcharge latches -> SURCHARGE_ADDED once (not colliding with FARE_TICK).
        tick(1)
        assertEquals(listOf(MeterSoundEvent.SURCHARGE_ADDED), soundPlayer.playedEvents)

        // Tick 2..4: subtotal and percentage displayExtras keep growing, but no new surcharge latched.
        // Must emit FARE_TICK (rate-limited), NOT repeated SURCHARGE_ADDED!
        tick(3)
        assertEquals(
            listOf(
                MeterSoundEvent.SURCHARGE_ADDED,
                MeterSoundEvent.FARE_TICK,
                MeterSoundEvent.FARE_TICK
            ),
            soundPlayer.playedEvents
        )

        // Advance time-of-day into the 20:00-06:00 overnight window mid-trip -> latches nightFee.
        soundPlayer.clearEvents()
        fareClockInstant = Instant.parse("2026-07-10T20:05:00Z")
        tick(1)
        assertEquals(listOf(MeterSoundEvent.SURCHARGE_ADDED), soundPlayer.playedEvents)
    }

    @Test
    fun `city switch emits only when changing to a different city while idle`() {
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer)

        // Selecting the already-active city emits nothing.
        session.selectCity(newYork.id)
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Switching to a different city while IDLE emits CITY_SWITCH.
        session.selectCity(london.id)
        assertEquals(listOf(MeterSoundEvent.CITY_SWITCH), soundPlayer.playedEvents)

        // Repository failure emits nothing.
        soundPlayer.clearEvents()
        cityRepo.nextFailure = IllegalStateException("disk full")
        session.selectCity(newYork.id)
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Switching while IN_PROGRESS is ignored and emits nothing.
        session.startTrip()
        soundPlayer.clearEvents()
        session.selectCity(newYork.id)
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Switching while COMPLETED (not IDLE) emits nothing.
        session.stopTrip()
        soundPlayer.clearEvents()
        session.selectCity(newYork.id)
        assertTrue(soundPlayer.playedEvents.isEmpty())
    }

    @Test
    fun `automatic first-launch nearest city selection does not emit city switch sound`() {
        val provider = FakeLocationProvider().apply {
            lastKnownFix = GpsFix(
                latitude = london.latitude,
                longitude = london.longitude,
                accuracyMeters = 10f,
                timestampMs = 1_000L
            )
        }
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(
            soundPlayer = soundPlayer,
            locationProvider = provider,
            hasSelectedInitialCity = false
        )

        assertEquals(london.id, session.uiState.value.activePricing?.id)
        assertTrue(
            "Auto-selecting nearest city on launch must not emit CITY_SWITCH",
            soundPlayer.playedEvents.isEmpty()
        )
    }

    @Test
    fun `gps lost and restored emit on transitions while active or starting and stay silent while idle`() {
        val provider = FakeLocationProvider(permissionGranted = true)
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer, locationProvider = provider)

        // Permission changes while IDLE must NOT emit GPS sounds.
        session.onLocationPermissionResult(granted = false)
        session.onLocationPermissionResult(granted = true)
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Mid-trip availability drop and recovery emit GPS_LOST and GPS_RESTORED once per transition.
        session.startTrip()
        soundPlayer.clearEvents()

        provider.emitAvailability(false)
        provider.emitAvailability(false) // duplicate: no-op
        provider.emitAvailability(true)
        provider.emitAvailability(true) // duplicate: no-op
        assertEquals(
            listOf(MeterSoundEvent.GPS_LOST, MeterSoundEvent.GPS_RESTORED),
            soundPlayer.playedEvents
        )

        // After stopping trip, availability events must not emit sounds.
        session.stopTrip()
        soundPlayer.clearEvents()
        provider.emitAvailability(false)
        provider.emitAvailability(true)
        assertTrue(soundPlayer.playedEvents.isEmpty())
    }

    @Test
    fun `starting trip without location permission emits start then gps lost and mid-trip grant emits gps restored`() {
        val provider = FakeLocationProvider(permissionGranted = false)
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer, locationProvider = provider)

        session.startTrip()
        assertEquals(
            listOf(MeterSoundEvent.TRIP_START, MeterSoundEvent.GPS_LOST),
            soundPlayer.playedEvents
        )

        provider.permissionGranted = true
        session.onLocationPermissionResult(granted = true)
        assertEquals(
            listOf(
                MeterSoundEvent.TRIP_START,
                MeterSoundEvent.GPS_LOST,
                MeterSoundEvent.GPS_RESTORED
            ),
            soundPlayer.playedEvents
        )
    }

    @Test
    fun `starting a new trip after a prior trip ended with gps unavailable does not emit spurious gps restored`() {
        val provider = FakeLocationProvider(permissionGranted = true)
        val soundPlayer = FakeMeterSoundPlayer()
        val session = createSession(soundPlayer = soundPlayer, locationProvider = provider)

        session.startTrip()
        provider.emitAvailability(false)
        assertTrue(session.uiState.value.locationUnavailable)
        session.stopTrip()
        session.resetTrip()

        soundPlayer.clearEvents()
        session.startTrip()

        assertFalse(session.uiState.value.locationUnavailable)
        assertEquals(listOf(MeterSoundEvent.TRIP_START), soundPlayer.playedEvents)
    }

    @Test
    fun `debug distance jump during trip still respects fare tick cooldown`() {
        val soundPlayer = FakeMeterSoundPlayer()
        val provider = FakeLocationProvider()
        val session = createSession(soundPlayer = soundPlayer, locationProvider = provider)

        session.toggleDebugOverride(true)
        session.setDebugSpeed(60f)
        session.startTrip()
        soundPlayer.clearEvents()

        // Multiple debug distance additions before ticks should not emit until tick runs.
        session.addDebugDistance(500.0)
        session.addDebugDistance(500.0)
        session.addDebugDistance(500.0)
        assertTrue(soundPlayer.playedEvents.isEmpty())

        // Tick 1 emits once; tick 2 (1s later) is rate-limited even with another distance jump.
        tick(1)
        session.addDebugDistance(1000.0)
        tick(1)
        assertEquals(listOf(MeterSoundEvent.FARE_TICK), soundPlayer.playedEvents)

        // Tick 3 (2s after tick 1) emits again.
        session.addDebugDistance(1000.0)
        tick(1)
        assertEquals(
            listOf(MeterSoundEvent.FARE_TICK, MeterSoundEvent.FARE_TICK),
            soundPlayer.playedEvents
        )
    }

    @Test
    fun `generated raw sound assets exist for every event, are distinct, and stay compact`() {
        val rawDir = File("src/main/res/raw").let { if (it.exists()) it else File("app/src/main/res/raw") }
        assertTrue("Missing res/raw directory at ${rawDir.path}", rawDir.isDirectory)

        val expectedFiles = listOf(
            "sfx_trip_start.ogg",
            "sfx_trip_resume.ogg",
            "sfx_trip_stop.ogg",
            "sfx_trip_reset.ogg",
            "sfx_fare_tick.ogg",
            "sfx_surcharge.ogg",
            "sfx_city_switch.ogg",
            "sfx_gps_lost.ogg",
            "sfx_gps_restored.ogg"
        )
        assertEquals(MeterSoundEvent.entries.size, expectedFiles.size)

        val hashes = mutableSetOf<String>()
        var totalBytes = 0L
        expectedFiles.forEach { fileName ->
            val file = File(rawDir, fileName)
            assertTrue("Missing generated sound file ${file.path}", file.isFile)
            val bytes = file.readBytes()
            assertTrue("Sound file $fileName must be non-empty", bytes.isNotEmpty())
            // Verify OGG container header ("OggS").
            assertEquals('O'.code.toByte(), bytes[0])
            assertEquals('g'.code.toByte(), bytes[1])
            assertEquals('g'.code.toByte(), bytes[2])
            assertEquals('S'.code.toByte(), bytes[3])
            totalBytes += bytes.size
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            hashes.add(digest)
        }

        assertEquals("Every sound cue should be acoustically distinct", expectedFiles.size, hashes.size)
        assertTrue(
            "Total sound asset size ($totalBytes bytes) should stay well under 150 KB",
            totalBytes < 150 * 1024
        )
    }
}
