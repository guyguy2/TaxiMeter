package com.happypuppy.taximeter.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.LocationPermissionLevel
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    private val openSettingsAction = targetContext.getString(R.string.location_unavailable_open_settings_action)
    private val approximateMessage = targetContext.getString(R.string.location_approximate_message)
    private val enablePreciseAction = targetContext.getString(R.string.location_approximate_upgrade_action)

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

    @Test
    fun bannerHasPoliteLiveRegionSemantics() {
        composeTestRule.setContent {
            TaxiMeterTheme {
                LocationUnavailableBanner(onGrantPermission = {})
            }
        }

        composeTestRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        ).assertIsDisplayed()
    }

    @Test
    fun permanentlyDeniedBanner_displaysOpenSettingsAction() {
        var clicks = 0
        composeTestRule.setContent {
            TaxiMeterTheme {
                TaxiMeterContent(
                    state = TaxiMeterUiState(
                        locationUnavailable = true,
                        locationPermissionLevel = LocationPermissionLevel.NONE,
                        locationPermissionAction = LocationPermissionAction.OPEN_APP_SETTINGS
                    ),
                    actions = TaxiMeterActions(onGrantLocationPermission = { clicks++ })
                )
            }
        }

        composeTestRule.onNodeWithText(message).assertIsDisplayed()
        composeTestRule.onNodeWithText(openSettingsAction).assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun approximateLocationBanner_warnsAndOffersPreciseUpgrade() {
        var clicks = 0
        composeTestRule.setContent {
            TaxiMeterTheme {
                TaxiMeterContent(
                    state = TaxiMeterUiState(
                        locationUnavailable = false,
                        locationPermissionLevel = LocationPermissionLevel.COARSE_ONLY,
                        locationPermissionAction = LocationPermissionAction.REQUEST_PERMISSION
                    ),
                    actions = TaxiMeterActions(onGrantLocationPermission = { clicks++ })
                )
            }
        }

        composeTestRule.onNodeWithText(approximateMessage).assertIsDisplayed()
        composeTestRule.onNodeWithText(enablePreciseAction).assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun bannerStacksVertically_onNarrowWidthAndTwoXFontScale() {
        composeTestRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = current.density, fontScale = 2.0f)
            ) {
                TaxiMeterTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        LocationUnavailableBanner(onGrantPermission = {})
                    }
                }
            }
        }

        val textBounds = composeTestRule.onNodeWithText(message).assertIsDisplayed().getUnclippedBoundsInRoot()
        val buttonBounds = composeTestRule.onNodeWithText(grantAction).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Button ($buttonBounds) should stack below message ($textBounds) at narrow width / 2.0x font scale",
            buttonBounds.top >= textBounds.bottom
        )
    }
}
