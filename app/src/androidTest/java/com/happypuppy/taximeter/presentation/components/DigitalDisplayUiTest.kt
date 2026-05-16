package com.happypuppy.taximeter.presentation.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for [DigitalDisplay].
 *
 * These verify that the formatted value and the dimmed "all segments on"
 * background pattern are both rendered. The DSEG7 font replaces leading
 * blanks with '!' so the formatted text contains exclamation marks for
 * padding, matching what [formatDigitalValue] produces.
 */
class DigitalDisplayUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rendersFormattedValue_withBlankSegmentPadding() {
        composeTestRule.setContent {
            DigitalDisplay(value = 24.75)
        }

        // "%7.2f" applied to 24.75 -> "  24.75" -> "!!24.75" after blank substitution
        composeTestRule
            .onNodeWithText("!!24.75")
            .assertIsDisplayed()
    }

    @Test
    fun rendersBackgroundPattern_for4digits_2decimals() {
        composeTestRule.setContent {
            DigitalDisplay(value = 0.0)
        }

        // Background pattern of "all 8s" should be present.
        composeTestRule
            .onNodeWithText("8888.88")
            .assertIsDisplayed()
    }

    @Test
    fun rendersValueWithoutDecimals_whenDecimalPlacesIsZero() {
        composeTestRule.setContent {
            DigitalDisplay(
                value = 980.0,
                digitCount = 4,
                decimalPlaces = 0
            )
        }

        // "%4.0f" applied to 980 -> " 980" -> "!980"
        composeTestRule
            .onNodeWithText("!980")
            .assertIsDisplayed()

        // Background pattern with no decimals
        composeTestRule
            .onNodeWithText("8888")
            .assertIsDisplayed()
    }

    @Test
    fun rendersFullWidthValue_withoutPadding() {
        composeTestRule.setContent {
            DigitalDisplay(value = 1234.56)
        }

        composeTestRule
            .onNodeWithText("1234.56")
            .assertIsDisplayed()
    }
}
