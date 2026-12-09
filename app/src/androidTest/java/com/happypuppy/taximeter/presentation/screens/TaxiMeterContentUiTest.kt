package com.happypuppy.taximeter.presentation.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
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
 * formatted digital values include exclamation marks where space-padded — this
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
    ): CityPricing = CityPricing(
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
}

// Small helper for clarity in the IDLE test which doesn't care about node count.
private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithExactText(
    text: String
) = this.onAllNodes(androidx.compose.ui.test.hasText(text, substring = false))
