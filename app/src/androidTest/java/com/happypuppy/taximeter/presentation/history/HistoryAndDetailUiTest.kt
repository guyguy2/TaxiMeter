package com.happypuppy.taximeter.presentation.history

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.presentation.about.AboutScreen
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HistoryAndDetailUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun historyEmptyState_displaysPrompt() {
        composeRule.setContent {
            TaxiMeterTheme {
                HistoryContent(
                    state = HistoryUiState(isLoading = false, trips = emptyList()),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = {},
                    onDeleteTrip = {},
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithText("No trips yet").assertIsDisplayed()
    }

    @Test
    fun historyList_clicksTripAndDelete() {
        var clickedTripId: Int? = null
        var deletedTripId: Int? = null
        val record = sampleRecord(id = 42)
        val item = TripHistoryItemUiModel(
            id = 42,
            cityName = "New York City",
            dateTimeText = "Dec 19, 2026, 4:00 PM",
            distanceText = "2.00 mi",
            durationText = "12:00",
            estimatedFareText = "$14.50",
            actualPaidText = "$17.00",
            currency = "$",
            record = record
        )

        composeRule.setContent {
            TaxiMeterTheme {
                HistoryContent(
                    state = HistoryUiState(
                        isLoading = false,
                        trips = listOf(item),
                        totals = HistoryTotalsUiModel(
                            tripCount = 1,
                            totalFareSummary = "$14.50",
                            totalDurationText = "12:00"
                        )
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = { clickedTripId = it },
                    onDeleteTrip = { deletedTripId = it.id },
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithText("New York City").performClick()
        assertEquals(42, clickedTripId)

        composeRule.onNodeWithContentDescription("Delete trip").performClick()
        assertEquals(42, deletedTripId)
    }

    @Test
    fun tripDetail_showsBreakdownAndTriggersShare() {
        var shared = false

        composeRule.setContent {
            TaxiMeterTheme {
                TripDetailContent(
                    state = TripDetailUiState(
                        isLoading = false,
                        trip = sampleRecord(id = 1),
                        cityName = "New York City",
                        currency = "$",
                        distanceUnit = DistanceUnit.MILE,
                        dateTimeText = "Dec 19, 2026, 4:00 PM",
                        distanceText = "2.00 mi",
                        durationText = "12:00",
                        baseFareText = "$3.00",
                        distanceFareText = "$7.00",
                        waitingFareText = "$2.00",
                        surchargesFareText = "$2.50",
                        surchargesDetailLines = listOf("Congestion: +$2.50"),
                        estimatedTotalText = "$14.50",
                        actualPaidInput = "17.00",
                        differenceText = "+$2.50",
                        differenceStatus = DifferenceStatus.ABOVE
                    ),
                    onBack = {},
                    onShare = { shared = true },
                    onActualPaidChange = {},
                    onSaveActualPaid = {},
                    onClearActualPaid = {},
                    onDeleteTrip = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithText("Fare Breakdown").assertIsDisplayed()
        composeRule.onNodeWithText("Congestion: +$2.50").assertIsDisplayed()
        composeRule.onNodeWithText("+$2.50 above estimate").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share trip summary").performClick()
        assertTrue(shared)
    }

    @Test
    fun aboutScreen_displaysOfflinePrivacyAndDisclaimer() {
        composeRule.setContent {
            TaxiMeterTheme {
                AboutScreen(
                    ratesDataVersion = 1,
                    ratesVerifiedOn = "2026-12-08",
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Offline \u00B7 Ad-free \u00B7 No data collected").assertIsDisplayed()
        composeRule.onNodeWithText("Bundled rates v1 (verified 2026-12-08)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Privacy Policy").performScrollTo().performClick()
        composeRule.onNodeWithText("Offline & Privacy").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        composeRule.onNodeWithText("Close").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Happy Puppy Apps").performScrollTo().assertIsDisplayed()
    }

    private fun sampleRecord(id: Int) = TripRecord(
        id = id,
        cityId = 1,
        startTime = 1_700_000_000_000L,
        endTime = 1_700_000_720_000L,
        totalDistance = 3218.0,
        totalDuration = 720L,
        totalFare = 14.50,
        startLatitude = 40.7,
        startLongitude = -74.0,
        endLatitude = null,
        endLongitude = null,
        baseFare = 3.00,
        distanceFare = 7.00,
        waitingFare = 2.00,
        surchargesFare = 2.50,
        surchargesDetail = "Congestion: +$2.50",
        actualPaidAmount = 17.00
    )
}
