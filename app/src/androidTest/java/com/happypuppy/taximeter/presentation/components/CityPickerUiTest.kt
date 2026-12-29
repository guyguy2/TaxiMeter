package com.happypuppy.taximeter.presentation.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.presentation.screens.TaxiMeterActions
import com.happypuppy.taximeter.presentation.screens.TaxiMeterContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CityPickerUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val nyc = CityRate(
        id = 1, cityName = "New York City", countryCode = "US", isActive = true, currency = "$",
        baseFare = 3.00, perMileRate = 3.50, perKmRate = 2.17, perMinuteWait = 0.70,
        minimumFare = 3.00, distanceUnit = DistanceUnit.MILE, speedThreshold = 12.0,
        isUserEdited = true
    )

    private val tokyo = CityRate(
        id = 2, cityName = "Tokyo", countryCode = "JP", isActive = false, currency = "¥",
        baseFare = 500.0, perMileRate = 694.0, perKmRate = 431.0, perMinuteWait = 70.59,
        minimumFare = 500.0, distanceUnit = DistanceUnit.KM, speedThreshold = 10.0
    )

    @Test
    fun cityPicker_displaysNearestAndEditedBadges_filtersBySearch_andSelectsCity() {
        var selectedId: Int? = null
        var editedId: Int? = null
        var addCustomClicks = 0

        composeTestRule.setContent {
            CityPickerContent(
                availableCities = listOf(nyc, tokyo),
                activeCityId = nyc.id,
                nearestCityId = tokyo.id,
                cityDistancesMeters = mapOf(tokyo.id to 2_500.0, nyc.id to 10_800_000.0),
                isTripLocked = false,
                onCitySelected = { selectedId = it },
                onEditCityRates = { editedId = it },
                onAddCustomCity = { addCustomClicks++ }
            )
        }

        composeTestRule.onNodeWithText("Choose City Rates")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeTestRule.onNodeWithText("NEAREST").assertIsDisplayed()
        composeTestRule.onNodeWithText("EDITED").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tokyo (JP)").assertIsDisplayed()

        // Search filters down to Tokyo and clicking selects it.
        composeTestRule.onNodeWithText("Search city or country").performTextInput("tok")
        composeTestRule.onNodeWithText("Tokyo (JP)").assertIsDisplayed().performClick()
        assertEquals(tokyo.id, selectedId)

        // Edit action forwards the matching city id.
        composeTestRule.onNodeWithContentDescription("Edit rates for Tokyo").performClick()
        assertEquals(tokyo.id, editedId)

        // Add custom city action stays reachable and triggers callback.
        composeTestRule.onNodeWithText("Add Custom City").assertIsDisplayed().performClick()
        assertEquals(1, addCustomClicks)
    }

    @Test
    fun disclaimerDialog_displaysOnFirstRunAndInvokesAcknowledge() {
        var accepted = 0
        val state = TaxiMeterUiState(
            activePricing = nyc,
            showDisclaimerDialog = true
        )

        composeTestRule.setContent {
            TaxiMeterContent(
                state = state,
                actions = TaxiMeterActions(onAcknowledgeDisclaimer = { accepted++ })
            )
        }

        composeTestRule.onNodeWithText("Fare Estimator Notice").assertIsDisplayed()
        composeTestRule.onNodeWithText("I Understand").assertIsDisplayed().performClick()
        assertEquals(1, accepted)
    }
}
