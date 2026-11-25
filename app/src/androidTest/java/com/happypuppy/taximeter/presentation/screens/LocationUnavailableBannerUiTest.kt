package com.happypuppy.taximeter.presentation.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for the location-unavailable banner shown by the stateless
 * [TaxiMeterContent] when [TaxiMeterUiState.locationUnavailable] is set.
 */
class LocationUnavailableBannerUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val message = targetContext.getString(R.string.location_unavailable_message)
    private val grantAction = targetContext.getString(R.string.location_unavailable_grant_action)

    @Test
    fun bannerIsShown_whenLocationIsUnavailable() {
        composeTestRule.setContent {
            TaxiMeterContent(
                state = TaxiMeterUiState(locationUnavailable = true),
                actions = TaxiMeterActions()
            )
        }

        composeTestRule.onNodeWithText(message).assertIsDisplayed()
        composeTestRule.onNodeWithText(grantAction).assertIsDisplayed()
    }

    @Test
    fun bannerIsHidden_whenLocationIsAvailable() {
        composeTestRule.setContent {
            TaxiMeterContent(
                state = TaxiMeterUiState(locationUnavailable = false),
                actions = TaxiMeterActions()
            )
        }

        composeTestRule.onNodeWithText(message).assertDoesNotExist()
        composeTestRule.onNodeWithText(grantAction).assertDoesNotExist()
    }

    @Test
    fun grantPermissionButton_invokesTheCallback() {
        var grantCount = 0
        composeTestRule.setContent {
            TaxiMeterContent(
                state = TaxiMeterUiState(locationUnavailable = true),
                actions = TaxiMeterActions(onGrantLocationPermission = { grantCount++ })
            )
        }

        composeTestRule.onNodeWithText(grantAction).performClick()

        assertEquals(1, grantCount)
    }
}
