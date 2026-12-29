package com.happypuppy.taximeter.presentation.history

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.presentation.about.ABOUT_STUDIO_LOGO_TAG
import com.happypuppy.taximeter.presentation.about.AboutScreen
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        var rateClicks = 0
        var privacyUrlLaunched: String? = null
        composeRule.setContent {
            TaxiMeterTheme {
                AboutScreen(
                    ratesDataVersion = 1,
                    ratesVerifiedOn = "2026-12-08",
                    onBack = {},
                    onRateApp = { rateClicks++ },
                    onPrivacyPolicyLaunch = { url, onUnavailable ->
                        privacyUrlLaunched = url
                        onUnavailable()
                    }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Offline \u00B7 Ad-free \u00B7 No data collected").assertIsDisplayed()
        composeRule.onNodeWithText("Bundled rates v1 (verified 2026-12-08)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Privacy Policy").performScrollTo().performClick()
        assertEquals(
            "https://guyguy2.github.io/TaxiMeter/privacy.html",
            privacyUrlLaunched
        )
        composeRule.onNodeWithText("Offline & Privacy").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithText("Rate on Google Play")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, rateClicks)

        composeRule.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        composeRule.onNodeWithText("Close").assertIsDisplayed().performClick()

        val logoNode = composeRule.onNodeWithTag(ABOUT_STUDIO_LOGO_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertFalse(
            "Decorative Happy Puppy Apps logo must not set ContentDescription when paired with text",
            SemanticsProperties.ContentDescription in logoNode.config
        )
        composeRule.onNodeWithText("Happy Puppy Apps").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("\u00A9 2026 Happy Puppy Apps").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun historyCard_mergesVisibleTextsWithoutContentDescriptionShadowing() {
        val paidItem = TripHistoryItemUiModel(
            id = 1,
            cityName = "New York City",
            dateTimeText = "Dec 19, 2026, 4:00 PM",
            distanceText = "2.00 mi",
            durationText = "12:00",
            estimatedFareText = "$14.50",
            actualPaidText = "$17.00",
            currency = "$",
            record = sampleRecord(id = 1)
        )
        val estimateOnlyItem = TripHistoryItemUiModel(
            id = 2,
            cityName = "Chicago",
            dateTimeText = "Dec 18, 2026, 9:15 AM",
            distanceText = "3.10 mi",
            durationText = "15:00",
            estimatedFareText = "$18.75",
            actualPaidText = null,
            currency = "$",
            record = sampleRecord(id = 2).copy(actualPaidAmount = null)
        )

        composeRule.setContent {
            TaxiMeterTheme {
                HistoryContent(
                    state = HistoryUiState(
                        isLoading = false,
                        trips = listOf(paidItem, estimateOnlyItem),
                        totals = HistoryTotalsUiModel(
                            tripCount = 2,
                            totalFareSummary = "$33.25",
                            totalDurationText = "27:00"
                        )
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = {},
                    onDeleteTrip = {},
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        val paidNode = composeRule.onNodeWithText("New York City").fetchSemanticsNode()
        assertFalse(
            "TripHistoryCard must not set ContentDescription that shadows visible text",
            SemanticsProperties.ContentDescription in paidNode.config
        )
        val paidTexts = paidNode.config[SemanticsProperties.Text].map { it.text }
        assertEquals("Merged card texts must not contain duplicates: $paidTexts", paidTexts.size, paidTexts.distinct().size)
        assertTrue(paidTexts.contains("New York City"))
        assertTrue(paidTexts.contains("Dec 19, 2026, 4:00 PM"))
        assertTrue(paidTexts.any { it.contains("2.00 mi") && it.contains("12:00") })
        assertTrue(paidTexts.contains("$14.50"))
        assertTrue(paidTexts.contains("Paid $17.00"))

        val estimateNode = composeRule.onNodeWithText("Chicago").fetchSemanticsNode()
        assertFalse(
            "Estimate-only TripHistoryCard must not set ContentDescription",
            SemanticsProperties.ContentDescription in estimateNode.config
        )
        val estimateTexts = estimateNode.config[SemanticsProperties.Text].map { it.text }
        assertEquals("Merged estimate card texts must not contain duplicates: $estimateTexts", estimateTexts.size, estimateTexts.distinct().size)
        assertTrue(estimateTexts.contains("Chicago"))
        assertTrue(estimateTexts.contains("Dec 18, 2026, 9:15 AM"))
        assertTrue(estimateTexts.any { it.contains("3.10 mi") && it.contains("15:00") })
        assertTrue(estimateTexts.contains("$18.75"))
        assertTrue(estimateTexts.contains("ESTIMATE"))
    }

    @Test
    fun historyEmptyStateWithError_displaysPoliteLiveRegionBanner() {
        composeRule.setContent {
            TaxiMeterTheme {
                HistoryContent(
                    state = HistoryUiState(
                        isLoading = false,
                        trips = emptyList(),
                        errorMessageRes = R.string.history_error_load_failed
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = {},
                    onDeleteTrip = {},
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasAnyDescendant(hasText("Unable to load trip history."))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("No trips yet").assertIsDisplayed()
    }

    @Test
    fun historyErrorBannerAndTotalsHeader_exposeLiveRegionAndHeadingSemantics() {
        val item = TripHistoryItemUiModel(
            id = 1,
            cityName = "New York City",
            dateTimeText = "Dec 19, 2026, 4:00 PM",
            distanceText = "2.00 mi",
            durationText = "12:00",
            estimatedFareText = "$14.50",
            actualPaidText = null,
            currency = "$",
            record = sampleRecord(id = 1)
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
                        ),
                        errorMessageRes = R.string.history_error_delete_failed
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = {},
                    onDeleteTrip = {},
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasAnyDescendant(hasText("Unable to delete trip."))
        ).assertIsDisplayed()
        composeRule.onNode(
            hasText("ESTIMATED TOTALS") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        ).assertIsDisplayed()
    }

    @Test
    fun tripDetail_exposesPoliteLiveRegionsAndSectionHeadings() {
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
                        differenceStatus = DifferenceStatus.ABOVE,
                        savedBannerVisible = true,
                        errorMessageRes = R.string.trip_detail_error_save_paid_failed
                    ),
                    onBack = {},
                    onShare = {},
                    onActualPaidChange = {},
                    onSaveActualPaid = {},
                    onClearActualPaid = {},
                    onDeleteTrip = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasAnyDescendant(hasText("Unable to save actual amount paid."))
        ).assertIsDisplayed()

        composeRule.onNode(
            hasText("Fare Breakdown") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        ).performScrollTo().assertIsDisplayed()

        composeRule.onNode(
            hasText("What I Actually Paid") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        ).performScrollTo().assertIsDisplayed()

        composeRule.onNode(
            hasText("Saved actual amount paid.") and
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        ).performScrollTo().assertIsDisplayed()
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
