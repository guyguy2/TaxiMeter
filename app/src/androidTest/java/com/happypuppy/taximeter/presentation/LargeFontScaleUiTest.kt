package com.happypuppy.taximeter.presentation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.about.AboutScreen
import com.happypuppy.taximeter.presentation.components.CityPickerContent
import com.happypuppy.taximeter.presentation.history.HistoryContent
import com.happypuppy.taximeter.presentation.history.HistoryTotalsUiModel
import com.happypuppy.taximeter.presentation.history.HistoryUiState
import com.happypuppy.taximeter.presentation.history.TripHistoryItemUiModel
import com.happypuppy.taximeter.presentation.rates.RatesEditorActions
import com.happypuppy.taximeter.presentation.rates.RatesEditorContent
import com.happypuppy.taximeter.presentation.rates.RatesEditorUiState
import com.happypuppy.taximeter.presentation.screens.TaxiMeterActions
import com.happypuppy.taximeter.presentation.screens.TaxiMeterContent
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import com.happypuppy.taximeter.utils.RateDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Verifies 2.0x accessibility font-scale layouts across TaxiMeter screens and dialogs:
 * stacked headers/cards/toggles, scrollable meter & dialogs, and back IconButton in RatesEditor.
 */
class LargeFontScaleUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nyc = CityRate(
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
        isUserEdited = true
    )

    @Composable
    private fun AtTwoXFontScale(content: @Composable () -> Unit) {
        val current = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density = current.density, fontScale = 2.0f)
        ) {
            TaxiMeterTheme(content = content)
        }
    }

    @Test
    fun taxiMeterScreen_at2x_stacksHeaderAndScrollsToControlButton() {
        var started = 0
        val state = TaxiMeterUiState(
            activePricing = nyc,
            tripStatus = TripStatus.IDLE,
            currency = "$",
            locationUnavailable = true
        )

        composeRule.setContent {
            AtTwoXFontScale {
                TaxiMeterContent(
                    state = state,
                    actions = TaxiMeterActions(onStartTrip = { started++ })
                )
            }
        }

        val cityBounds = composeRule.onNodeWithText("New York City").getUnclippedBoundsInRoot()
        val headerIcons = listOf(
            "Edit city rates",
            "Trip history",
            "Enable sound effects",
            "Keep screen on",
            "About Taxi Meter"
        )
        headerIcons.forEach { description ->
            val iconBounds = composeRule
                .onNodeWithContentDescription(description)
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue(
                "Header icon '$description' ($iconBounds) should stack below CitySelectorButton ($cityBounds) at 2.0x font scale",
                iconBounds.top >= cityBounds.bottom
            )
        }

        composeRule.onNodeWithText("PRESS TO START").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, started)
    }

    @Test
    fun disclaimerDialog_at2x_scrollsAndConfirms() {
        var accepted = 0
        val state = TaxiMeterUiState(
            activePricing = nyc,
            showDisclaimerDialog = true
        )

        composeRule.setContent {
            AtTwoXFontScale {
                TaxiMeterContent(
                    state = state,
                    actions = TaxiMeterActions(onAcknowledgeDisclaimer = { accepted++ })
                )
            }
        }

        composeRule.onNodeWithText("Fare Estimator Notice").assertIsDisplayed()
        composeRule.onNodeWithText("I Understand").assertIsDisplayed().performClick()
        assertEquals(1, accepted)
    }

    @Test
    fun cityPicker_at2x_stacksRowAndAllowsEdit() {
        var editedId: Int? = null

        composeRule.setContent {
            AtTwoXFontScale {
                CityPickerContent(
                    availableCities = listOf(nyc),
                    activeCityId = nyc.id,
                    nearestCityId = nyc.id,
                    cityDistancesMeters = mapOf(nyc.id to 1_200.0),
                    isTripLocked = false,
                    onCitySelected = {},
                    onEditCityRates = { editedId = it }
                )
            }
        }

        val cityBounds = composeRule
            .onNodeWithText("New York City (US)", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val editBounds = composeRule
            .onNodeWithContentDescription("Edit rates for New York City")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Edit action ($editBounds) should stack below city name ($cityBounds) at 2.0x font scale",
            editBounds.top >= cityBounds.bottom
        )

        composeRule.onNodeWithText("NEAREST").assertIsDisplayed()
        composeRule.onNodeWithText("EDITED").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Edit rates for New York City").performClick()
        assertEquals(nyc.id, editedId)
    }

    @Test
    fun ratesEditor_at2x_usesBackIconButtonAndStacksUnitToggles() {
        var backClicks = 0
        var selectedUnit: DistanceUnit? = null
        val state = RatesEditorUiState(
            city = nyc,
            draft = RateDraft(
                baseFare = "3.00",
                distanceUnit = DistanceUnit.MILE,
                perDistanceRate = "3.50",
                perMinuteWait = "0.70",
                speedThreshold = "12.0",
                minimumFare = "3.00",
                includedInitialDistanceMeters = "0"
            )
        )

        composeRule.setContent {
            AtTwoXFontScale {
                RatesEditorContent(
                    state = state,
                    isTripActive = false,
                    actions = RatesEditorActions(onDistanceUnitChange = { selectedUnit = it }),
                    onBack = { backClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Back").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
        assertEquals(1, backClicks)

        val mileNode = composeRule.onNodeWithText("MILE (mi / mph)").performScrollTo()
        val kmNode = composeRule.onNodeWithText("KM (km / km/h)").performScrollTo()
        val mileBounds = mileNode.getUnclippedBoundsInRoot()
        val kmBounds = kmNode.getUnclippedBoundsInRoot()
        assertTrue(
            "KM toggle should stack below MILE toggle at 2.0x font scale",
            kmBounds.top >= mileBounds.bottom
        )

        kmNode.performClick()
        assertEquals(DistanceUnit.KM, selectedUnit)
    }

    @Test
    fun historyAndAboutDialogs_at2x_renderCleanlyAndAreInteractive() {
        var deletedId: Int? = null
        val item = TripHistoryItemUiModel(
            id = 7,
            cityName = "New York City",
            dateTimeText = "Dec 19, 2026, 4:00 PM",
            distanceText = "2.40 mi",
            durationText = "12:05",
            estimatedFareText = "$14.50",
            actualPaidText = "$17.00",
            currency = "$",
            record = TripRecord(
                id = 7,
                cityId = 1,
                startTime = 1000L,
                endTime = 2000L,
                totalDistance = 3862.0,
                totalDuration = 725L,
                totalFare = 14.50,
                startLatitude = 0.0,
                startLongitude = 0.0,
                endLatitude = null,
                endLongitude = null
            )
        )

        composeRule.setContent {
            AtTwoXFontScale {
                HistoryContent(
                    state = HistoryUiState(
                        isLoading = false,
                        totals = HistoryTotalsUiModel(
                            tripCount = 2,
                            totalFareSummary = "$33.25",
                            totalDurationText = "24:10"
                        ),
                        trips = listOf(item)
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onTripClick = {},
                    onDeleteTrip = { deletedId = it.id },
                    onDeleteAllTrips = {},
                    onDismissError = {}
                )
            }
        }

        val cityBounds = composeRule
            .onNodeWithText("New York City", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fareBounds = composeRule
            .onNodeWithText("$14.50", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Estimated fare ($fareBounds) should stack below city name ($cityBounds) in TripHistoryCard at 2.0x font scale",
            fareBounds.top >= cityBounds.bottom
        )
        composeRule.onNodeWithContentDescription("Delete trip").performClick()
        assertEquals(7, deletedId)
    }

    @Test
    fun aboutDialogs_at2x_openAndClose() {
        composeRule.setContent {
            AtTwoXFontScale {
                AboutScreen(
                    ratesDataVersion = 1,
                    ratesVerifiedOn = "2026-12-08",
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Privacy Policy").performScrollTo().performClick()
        composeRule.onNodeWithText("Offline & Privacy").assertIsDisplayed()
        composeRule.onNodeWithText("Close").assertIsDisplayed().performClick()

        composeRule.onNodeWithText("Open-source licenses").performScrollTo().performClick()
        composeRule.onNodeWithText("Close").assertIsDisplayed().performClick()
    }
}
