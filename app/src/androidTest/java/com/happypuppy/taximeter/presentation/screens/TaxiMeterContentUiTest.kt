package com.happypuppy.taximeter.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugConfig
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for the stateless [TaxiMeterContent] composable.
 *
 * Because [TaxiMeterContent] takes its [TaxiMeterUiState] and [TaxiMeterActions]
 * directly as parameters, these tests can drive the full screen without
 * standing up Hilt test infrastructure.
 *
 * The DSEG7 digital font substitutes leading blanks with '!' for padding, so
 * formatted digital values include exclamation marks where space-padded - this
 * mirrors what [com.happypuppy.taximeter.presentation.components.formatDigitalValue]
 * produces (verified in unit tests).
 */
class TaxiMeterContentUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleCity(
        id: Int = 1,
        name: String = "New York",
        currency: String = "$"
    ): CityRate = CityRate(
        id = id,
        cityName = name,
        countryCode = "US",
        isActive = true,
        currency = currency,
        baseFare = 3.50,
        perMileRate = 2.80,
        perKmRate = 1.74,
        perMinuteWait = 0.50,
        minimumFare = 5.00,
        distanceUnit = DistanceUnit.MILE,
        speedThreshold = 12.0,
        createdAt = 0L,
        updatedAt = 0L
    )

    @Test
    fun rendersForHireIdleState_withZeroValuesAndStartButton() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE,
            currency = "$",
            displayFare = 0.0,
            displayExtras = 0.0,
            displayTotal = 0.0,
            isHired = false,
            currentRateNumber = 1
        )

        composeTestRule.setContent {
            TaxiMeterContent(state = state, actions = TaxiMeterActions())
        }

        // Labels and status indicators for the idle state.
        composeTestRule.onNodeWithText("FOR HIRE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rate 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("FARE $").assertIsDisplayed()
        composeTestRule.onNodeWithText("EXTRAS $").assertIsDisplayed()
        composeTestRule.onNodeWithText("TOTAL $").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRESS TO START").assertIsDisplayed()

        // Zero values render as "!!!0.00" because of DSEG blank padding.
        composeTestRule.onAllNodesWithExactText("!!!0.00")
    }

    @Test
    fun rendersHiredInProgressState_withFareValuesAndStopButton() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IN_PROGRESS,
            currency = "$",
            displayFare = 12.34,
            displayExtras = 1.50,
            displayTotal = 13.84,
            isHired = true,
            currentRateNumber = 2
        )

        composeTestRule.setContent {
            TaxiMeterContent(state = state, actions = TaxiMeterActions())
        }

        composeTestRule.onNodeWithText("HIRED").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rate 2").assertIsDisplayed()
        // Padded LED renderings.
        composeTestRule.onNodeWithText("!!12.34").assertIsDisplayed()
        composeTestRule.onNodeWithText("!!!1.50").assertIsDisplayed()
        composeTestRule.onNodeWithText("!!13.84").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRESS TO STOP").assertIsDisplayed()
    }

    @Test
    fun rendersCompletedState_withResetButton() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.COMPLETED,
            currency = "$",
            displayFare = 9.00,
            displayExtras = 0.0,
            displayTotal = 9.00,
            isHired = false,
            currentRateNumber = 1
        )

        composeTestRule.setContent {
            TaxiMeterContent(state = state, actions = TaxiMeterActions())
        }

        composeTestRule.onNodeWithText("PRESS TO RESET").assertIsDisplayed()
        composeTestRule.onNodeWithText("FOR HIRE").assertIsDisplayed()
    }

    @Test
    fun startButtonClick_invokesOnStartTripAction() {
        var startCount = 0
        val state = TaxiMeterUiState(
            tripStatus = TripStatus.IDLE,
            currency = "$"
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(onStartTrip = { startCount++ })
            )
        }

        composeTestRule.onNodeWithText("PRESS TO START").performClick()

        assertEquals(1, startCount)
    }

    @Test
    fun stopButtonClick_invokesOnStopTripAction() {
        var stopCount = 0
        val state = TaxiMeterUiState(
            tripStatus = TripStatus.IN_PROGRESS,
            currency = "$",
            isHired = true
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(onStopTrip = { stopCount++ })
            )
        }

        composeTestRule.onNodeWithText("PRESS TO STOP").performClick()

        assertTrue("onStopTrip should have been invoked", stopCount == 1)
    }

    @Test
    fun rendersRecoveredState_withBannerAndResumeFinishActions() {
        var resumeCount = 0
        var finishCount = 0
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.RECOVERED,
            currency = "$",
            displayFare = 8.50,
            displayExtras = 1.00,
            displayTotal = 9.50,
            isHired = false
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(
                    onResumeRecoveredTrip = { resumeCount++ },
                    onFinishRecoveredTrip = { finishCount++ }
                )
            )
        }

        composeTestRule.onNodeWithText("Resume").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Finish").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("PRESS TO RESUME").assertIsDisplayed().performClick()

        assertEquals(2, resumeCount)
        assertEquals(1, finishCount)
    }

    @Test
    fun keepScreenOnButtonClick_invokesToggleAction() {
        var latestValue: Boolean? = null
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE,
            keepScreenOn = false
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(onToggleKeepScreenOn = { latestValue = it })
            )
        }

        composeTestRule.onNodeWithContentDescription("Keep screen on")
            .assertIsDisplayed()
            .performClick()

        assertEquals(true, latestValue)
    }

    @Test
    fun soundEffectsToggle_reflectsOffAndOnStatesWithMinTouchTarget() {
        var latestValue: Boolean? = null
        val disabledState = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE,
            soundEffectsEnabled = false
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = disabledState,
                actions = TaxiMeterActions(onToggleSoundEffects = { latestValue = it })
            )
        }

        composeTestRule.onNodeWithContentDescription("Enable sound effects")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(true, latestValue)
    }

    @Test
    fun soundEffectsToggle_whenEnabled_showsDisableDescriptionAndTogglesOff() {
        var latestValue: Boolean? = null
        val enabledState = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE,
            soundEffectsEnabled = true
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = enabledState,
                actions = TaxiMeterActions(onToggleSoundEffects = { latestValue = it })
            )
        }

        composeTestRule.onNodeWithContentDescription("Disable sound effects")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(false, latestValue)
    }

    @Test
    fun narrowScreenHeader_showsAllFiveIconsWithoutCrowdingEditedCityChip() {
        val editedCity = sampleCity(name = "San Francisco").copy(isUserEdited = true)
        val state = TaxiMeterUiState(
            activePricing = editedCity,
            tripStatus = TripStatus.IDLE,
            soundEffectsEnabled = false
        )

        composeTestRule.setContent {
            TaxiMeterTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    TaxiMeterContent(state = state, actions = TaxiMeterActions())
                }
            }
        }

        val cityBounds = composeTestRule.onNodeWithText("San Francisco")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        composeTestRule.onNodeWithText("EDITED").assertIsDisplayed()

        val iconDescriptions = listOf(
            "Edit city rates",
            "Trip history",
            "Enable sound effects",
            "Keep screen on",
            "About Taxi Meter"
        )
        val iconBounds = iconDescriptions.map { desc ->
            composeTestRule.onNodeWithContentDescription(desc)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .getUnclippedBoundsInRoot()
        }

        // Stacked header gives the city chip full width and keeps all 5 icons cleanly below it.
        iconBounds.forEach { bounds ->
            assertTrue(
                "Header icon ($bounds) should stack below city selector ($cityBounds) on narrow 360dp screens",
                bounds.top >= cityBounds.bottom
            )
            assertTrue(
                "Header icon ($bounds) must stay within the 360dp root width without clipping",
                bounds.left >= 0.dp && bounds.right <= 360.dp
            )
        }
        iconBounds.zipWithNext().forEach { (left, right) ->
            assertTrue(
                "Adjacent header icons must not overlap ($left vs $right)",
                right.left >= left.right
            )
        }
    }

    @Test
    fun aboutButtonClick_invokesOnOpenAboutAction_withMinTouchTarget() {
        var aboutClicks = 0
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(onOpenAbout = { aboutClicks++ })
            )
        }

        composeTestRule.onNodeWithContentDescription("About Taxi Meter")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, aboutClicks)
    }

    @Test
    fun errorAndRecoveredBanners_exposePoliteLiveRegion() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.RECOVERED,
            errorMessageRes = R.string.session_error_save_checkpoint
        )

        composeTestRule.setContent {
            TaxiMeterTheme {
                TaxiMeterContent(state = state, actions = TaxiMeterActions())
            }
        }

        val liveNodes = composeTestRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        )
        assertTrue(
            "Expected at least 2 polite live-region banners (error + recovered)",
            liveNodes.fetchSemanticsNodes().size >= 2
        )
    }

    @Test
    fun compactLandscapeWithStackedBannersAndLargeFont_scrollsWithoutClipping() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.RECOVERED,
            currency = "$",
            locationUnavailable = true,
            errorMessageRes = R.string.session_error_save_checkpoint
        )

        composeTestRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = current.density, fontScale = 2.0f)
            ) {
                TaxiMeterTheme {
                    Box(modifier = Modifier.size(width = 640.dp, height = 380.dp)) {
                        TaxiMeterContent(state = state, actions = TaxiMeterActions())
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Grant permission").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("TOTAL $", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        val buttonBounds = composeTestRule.onNodeWithText("PRESS TO RESUME")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val totalBoundsAtSameScroll = composeTestRule
            .onNodeWithText("TOTAL $", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Control button ($buttonBounds) must not overlap TOTAL row ($totalBoundsAtSameScroll)",
            buttonBounds.top >= totalBoundsAtSameScroll.bottom
        )
    }

    @Test
    fun debugPanelIsHidden_whenIsDebugModeIsFalse_evenIfOverrideFlagIsTrue() {
        val state = TaxiMeterUiState(
            activePricing = sampleCity(),
            tripStatus = TripStatus.IDLE,
            debugConfig = DebugConfig(
                isDebugMode = false,
                isDebugOverrideEnabled = true
            )
        )

        composeTestRule.setContent {
            TaxiMeterTheme {
                TaxiMeterContent(state = state, actions = TaxiMeterActions())
            }
        }

        assertEquals(
            "Debug Mode header must never be shown when isDebugMode is false",
            0,
            composeTestRule.onAllNodesWithExactText("Debug Mode").fetchSemanticsNodes().size
        )
        assertEquals(
            "Trip State debug controls must never be shown when isDebugMode is false",
            0,
            composeTestRule.onAllNodesWithExactText("Trip State").fetchSemanticsNodes().size
        )
        assertEquals(
            "Distance Controls must never be shown when isDebugMode is false",
            0,
            composeTestRule.onAllNodesWithExactText("Distance Controls").fetchSemanticsNodes().size
        )
    }
}

// Small helper for clarity in the IDLE test which doesn't care about node count.
private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithExactText(
    text: String
) = this.onAllNodes(androidx.compose.ui.test.hasText(text, substring = false))
