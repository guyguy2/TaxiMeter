package com.happypuppy.taximeter.presentation.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.happypuppy.taximeter.MainActivity
import com.happypuppy.taximeter.data.database.TaxiMeterDatabase
import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.di.InstrumentedFakeLocationProvider
import com.happypuppy.taximeter.di.InstrumentedFakeTripServiceController
import com.happypuppy.taximeter.di.MutableTestClock
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.services.MeterSoundEvent
import com.happypuppy.taximeter.services.SoundPoolMeterSoundPlayer
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * Hilt-wired end-to-end instrumented UI tests exercising [MainActivity], [TaxiMeterScreen],
 * [TaxiMeterViewModel], [TripSessionManager], [RatesDatasetSynchronizer], Room persistence, and
 * [TaxiMeterNavHost] through the real DI graph with deterministic fake location, clock, and
 * foreground-service bindings.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class TaxiMeterHiltEndToEndUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createEmptyComposeRule()

    @Inject
    lateinit var locationProvider: InstrumentedFakeLocationProvider

    @Inject
    lateinit var tripServiceController: InstrumentedFakeTripServiceController

    @Inject
    lateinit var testClock: MutableTestClock

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var database: TaxiMeterDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_FINE_LOCATION)
        automation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            automation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        // Clear persisted preferences before Hilt constructs singletons so each test starts clean.
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        hiltRule.inject()

        // Skip one-time dialogs while still exercising nearest-city auto-selection from bundled rates.
        appPreferences.hasRequestedLocationPermission = true
        appPreferences.hasAcknowledgedDisclaimer = true
        appPreferences.hasSelectedInitialCity = false

        locationProvider.permissionGranted = true
        locationProvider.lastKnownFix = GpsFix(
            latitude = NYC_LAT,
            longitude = NYC_LON,
            accuracyMeters = 5f,
            timestampMs = testClock.millis()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun initialLaunch_syncsBundledRatesSelectsNearestCityAndRendersIdleMeter() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("New York City")

            composeTestRule.onNodeWithText("FOR HIRE").assertIsDisplayed()
            composeTestRule.onNodeWithText("FARE $").assertIsDisplayed()
            composeTestRule.onNodeWithText("EXTRAS $").assertIsDisplayed()
            composeTestRule.onNodeWithText("TOTAL $").assertIsDisplayed()
            composeTestRule.onNodeWithText("PRESS TO START").assertIsDisplayed()
            composeTestRule.onAllNodesWithText("Grant permission").fetchSemanticsNodes().let { nodes ->
                assertTrue("Permission banner should be hidden when fine location is granted", nodes.isEmpty())
            }
        }
    }

    @Test
    fun fullTripLifecycle_accumulatesGpsFareSavesToHistoryAndResets() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("New York City")

            composeTestRule.onNodeWithText("PRESS TO START").performClick()

            waitForText("HIRED")
            composeTestRule.onNodeWithText("PRESS TO STOP").assertIsDisplayed()
            assertEquals(1, tripServiceController.startCalls)
            assertEquals(1, locationProvider.startCalls)

            // Emit two GPS fixes roughly 1.00 mile apart at 15 m/s (~33.5 mph, above 12 mph threshold).
            val startTime = testClock.millis()
            locationProvider.emit(
                GpsFix(
                    latitude = NYC_LAT,
                    longitude = NYC_LON,
                    accuracyMeters = 5f,
                    timestampMs = startTime,
                    speedMps = 15f
                )
            )
            testClock.advanceByMillis(110_000L)
            locationProvider.emit(
                GpsFix(
                    latitude = NYC_ONE_MILE_NORTH_LAT,
                    longitude = NYC_LON,
                    accuracyMeters = 5f,
                    timestampMs = testClock.millis(),
                    speedMps = 15f
                )
            )

            // Wait until the emitted GPS distance reaches the meter telemetry row (~1.00 mi).
            composeTestRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
                composeTestRule.onAllNodes(hasText("1.00", substring = true), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            composeTestRule.onNodeWithText("PRESS TO STOP").performClick()

            waitForText("PRESS TO RESET")
            composeTestRule.onNodeWithText("FOR HIRE").assertIsDisplayed()
            assertEquals(1, tripServiceController.stopCalls)
            assertEquals(1, locationProvider.stopCalls)

            // Navigate to Trip History through the real NavHost and verify the saved trip appears.
            composeTestRule.onNodeWithContentDescription("Trip history").performClick()
            waitForText("Trip History")
            waitForText("1 trip")
            composeTestRule.onNodeWithText("New York City", substring = true).assertIsDisplayed()

            // Return to meter screen and reset the completed trip.
            composeTestRule.onNodeWithContentDescription("Back").performClick()
            waitForText("PRESS TO RESET")
            composeTestRule.onNodeWithText("PRESS TO RESET").performClick()
            waitForText("PRESS TO START")
        }
    }

    @Test
    fun navigationToAboutAndRatesEditor_usesRealNavHostAndHiltViewModels() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("New York City")

            composeTestRule.onNodeWithContentDescription("About Taxi Meter").performClick()
            waitForText("About Taxi Meter")
            composeTestRule.onNodeWithText("Offline \u00B7 Ad-free \u00B7 No data collected")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("Bundled rates v1", substring = true)
                .assertIsDisplayed()

            composeTestRule.onNodeWithContentDescription("Back").performClick()
            waitForText("PRESS TO START")

            composeTestRule.onNodeWithContentDescription("Edit city rates").performClick()
            waitForText("FARE TARIFF")
            composeTestRule.onNodeWithText("New York City", substring = true).assertIsDisplayed()

            composeTestRule.onNodeWithContentDescription("Back").performClick()
            waitForText("PRESS TO START")
        }
    }

    @Test
    fun soundEffectsToggle_defaultsOffAndPersistsAcrossActivityRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForText("New York City")
            assertFalse(appPreferences.soundEffectsEnabled)

            composeTestRule.onNodeWithContentDescription("Enable sound effects")
                .assertIsDisplayed()
                .performClick()

            composeTestRule.onNodeWithContentDescription("Disable sound effects")
                .assertIsDisplayed()
            assertTrue(appPreferences.soundEffectsEnabled)

            scenario.recreate()
            waitForText("New York City")

            composeTestRule.onNodeWithContentDescription("Disable sound effects")
                .assertIsDisplayed()
            assertTrue(appPreferences.soundEffectsEnabled)
        }
    }

    @Test
    fun soundPoolMeterSoundPlayer_loadsAndPlaysAllGeneratedAssetsWithoutError() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = SoundPoolMeterSoundPlayer(context)
        try {
            // Disabled play must be a safe no-op.
            player.play(MeterSoundEvent.TRIP_START)

            // Enabling lazily loads all 9 OGG Opus resources via Android SoundPool.
            player.setEnabled(true)
            val deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MS
            while (player.loadedSampleCount() < MeterSoundEvent.entries.size &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(25)
            }
            assertEquals(
                "All 9 OGG Opus sound resources must decode cleanly in Android SoundPool",
                MeterSoundEvent.entries.size,
                player.loadedSampleCount()
            )
            MeterSoundEvent.entries.forEach { event ->
                player.play(event)
            }
        } finally {
            player.release()
            // Post-release calls must remain safe no-ops.
            player.setEnabled(true)
            player.play(MeterSoundEvent.TRIP_STOP)
        }
    }

    private fun waitForText(text: String) {
        composeTestRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeTestRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithText(text, substring = true).assertIsDisplayed()
    }

    private companion object {
        const val PREFS_NAME = "taximeter_prefs"
        const val WAIT_TIMEOUT_MS = 10_000L
        const val NYC_LAT = 40.7128
        const val NYC_LON = -74.0060
        const val NYC_ONE_MILE_NORTH_LAT = 40.7273
    }
}
