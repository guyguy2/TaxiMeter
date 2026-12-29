package com.happypuppy.taximeter.presentation

import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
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
import com.happypuppy.taximeter.presentation.screens.TaxiMeterActions
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Guards ensuring debug mode stays disabled and stripped from release builds:
 * - Source-level invariants across `src/release/`, `src/main/res/values/strings.xml`, and `TaxiMeterScreen.kt`.
 * - Runtime invariants verifying that when `isDebugBuild = false` (mirroring `BuildConfig.DEBUG = false`),
 *   `isDebugMode` remains `false` and all debug override/simulation calls are complete no-ops.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DebugModeGuardTest {

    private val appDir: File by lazy {
        val direct = File("src/main")
        if (direct.exists()) File(".") else File("app")
    }

    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        sessionScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun releaseDebugPanelStub_isNonComposableNoOpWithNoUiOrDebugStrings() {
        val stub = File(
            appDir,
            "src/release/java/com/happypuppy/taximeter/presentation/components/DebugPanel.kt"
        )
        assertTrue("Missing release DebugPanel stub at ${stub.path}", stub.isFile)
        val content = stub.readText()

        assertFalse(
            "Release DebugPanel must not be @Composable (prevents ComposeStackTrace mapping leaks)",
            Regex("""^\s*@Composable\b""", RegexOption.MULTILINE).containsMatchIn(content)
        )
        assertFalse(
            "Release DebugPanel must not reference debug UI copy",
            content.contains("Debug Mode") || content.contains("Distance Controls")
        )
        assertTrue(
            "Release DebugPanel must declare fun DebugPanel",
            content.contains("fun DebugPanel(")
        )
    }

    @Test
    fun releaseLocationBindings_bindRealLocationServiceAndNoOpDebugController() {
        val module = File(
            appDir,
            "src/release/java/com/happypuppy/taximeter/di/LocationBindingsModule.kt"
        )
        assertTrue("Missing release LocationBindingsModule at ${module.path}", module.isFile)
        val content = module.readText()

        assertTrue(
            "Release LocationBindingsModule must bind LocationService",
            content.contains("LocationService")
        )
        assertTrue(
            "Release LocationBindingsModule must bind NoOpDebugLocationController",
            content.contains("NoOpDebugLocationController")
        )
        assertFalse(
            "Release LocationBindingsModule must never reference DebugLocationProvider",
            content.contains("DebugLocationProvider")
        )
    }

    @Test
    fun mainStringsXml_containsNoDebugModeControlsCopy() {
        val stringsXml = File(appDir, "src/main/res/values/strings.xml")
        assertTrue("Missing strings.xml at ${stringsXml.path}", stringsXml.isFile)
        val content = stringsXml.readText()

        val disallowed = listOf("Debug Mode", "Distance Controls", "Trip State", "debug_mode")
        disallowed.forEach { token ->
            assertFalse(
                "Production strings.xml must not contain debug string '$token'",
                content.contains(token, ignoreCase = true)
            )
        }
    }

    @Test
    fun taxiMeterScreen_gatesDebugPanelAndOverrideLayoutOnBuildConfigDebug() {
        val screen = File(
            appDir,
            "src/main/java/com/happypuppy/taximeter/presentation/screens/TaxiMeterScreen.kt"
        )
        assertTrue("Missing TaxiMeterScreen.kt at ${screen.path}", screen.isFile)
        val content = screen.readText()

        assertTrue(
            "TaxiMeterScreen must gate DebugPanel invocation on BuildConfig.DEBUG",
            Regex("""if\s*\(\s*BuildConfig\.DEBUG\s*\)\s*\{\s*DebugPanel\(""").containsMatchIn(content)
        )
        assertTrue(
            "TaxiMeterScreen must gate isDebugOverrideEnabled layout check on BuildConfig.DEBUG",
            content.contains("BuildConfig.DEBUG && state.debugConfig.isDebugOverrideEnabled")
        )
    }

    @Test
    fun taxiMeterActions_toStringDoesNotLeakDebugCallbackNames() {
        val text = TaxiMeterActions().toString()
        assertFalse("TaxiMeterActions.toString() must not expose debug callback names", text.contains("Debug", ignoreCase = true))
    }

    @Test
    fun whenDebugBuildIsFalse_debugModeStaysDisabledAndAllDebugActionsAreNoOps() {
        val newYork = CityRate(
            id = 1, cityName = "New York City", countryCode = "US", isActive = true, currency = "$",
            baseFare = 3.30, perMileRate = 2.50, perKmRate = 1.55, perMinuteWait = 0.70,
            minimumFare = 3.30, distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0
        )
        val london = CityRate(
            id = 2, cityName = "London", countryCode = "GB", isActive = false, currency = "£",
            baseFare = 3.80, perMileRate = 3.00, perKmRate = 1.86, perMinuteWait = 0.60,
            minimumFare = 3.80, distanceUnit = DistanceUnit.KM, speedThreshold = 12.0
        )
        val cityRepo = FakeCityRepository().apply {
            cities.value = listOf(newYork, london)
            activeCity.value = newYork
        }
        val surchargeRepo = FakeSurchargeRepository()
        val tripRepo = FakeTripRepository()
        val locationProvider = FakeLocationProvider()
        val debugController = FakeDebugLocationController(locationProvider)
        val prefs = FakeAppPreferences(
            appliedRatesDataVersion = 1,
            hasSelectedInitialCity = true,
            hasAcknowledgedDisclaimer = true
        )

        val session = TripSessionManager(
            cityRepository = cityRepo,
            surchargeRepository = surchargeRepo,
            tripRepository = tripRepo,
            ratesSynchronizer = preSyncedRatesSynchronizer(cityRepo, surchargeRepo, prefs),
            appPreferences = prefs,
            locationProvider = locationProvider,
            debugLocation = debugController,
            tripServiceController = FakeTripServiceController(),
            soundPlayer = FakeMeterSoundPlayer(),
            fareCalculator = FareCalculator(Clock.fixed(Instant.parse("2026-07-10T14:30:00Z"), ZoneOffset.UTC)),
            clock = SchedulerClock(dispatcher.scheduler),
            scope = sessionScope,
            isDebugBuild = false
        )
        val viewModel = TaxiMeterViewModel(session)

        assertFalse("isDebugMode must stay false when isDebugBuild is false", viewModel.uiState.value.debugConfig.isDebugMode)
        assertFalse(viewModel.uiState.value.debugConfig.isDebugOverrideEnabled)

        viewModel.toggleDebugOverride(true)
        viewModel.setDebugCity(london.id)
        viewModel.setDebugTripState(DebugTripState.GOING)
        viewModel.setDebugSpeed(50f)
        viewModel.startTrip()
        viewModel.addDebugDistance(1_000.0)
        dispatcher.scheduler.advanceTimeBy(3_000L)
        dispatcher.scheduler.runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.debugConfig.isDebugMode)
        assertFalse(state.debugConfig.isDebugOverrideEnabled)
        assertFalse(debugController.isInDebugMode())
        assertEquals(newYork.id, state.activePricing?.id)
        assertEquals(0.0, state.distance, 0.0)
        assertEquals(0f, state.currentSpeed, 0.0f)

        // Even if location availability drops, debug mode cannot suppress the unavailable banner.
        locationProvider.emitAvailability(false)
        assertTrue(viewModel.uiState.value.locationUnavailable)
    }
}
