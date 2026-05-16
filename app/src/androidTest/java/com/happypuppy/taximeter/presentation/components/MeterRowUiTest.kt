package com.happypuppy.taximeter.presentation.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for [MeterRow] – the building block used by
 * [com.happypuppy.taximeter.presentation.screens.TaxiMeterScreen] for the
 * FARE, EXTRAS, and TOTAL rows.
 */
class MeterRowUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rendersLabelAndValue_forFareRow() {
        composeTestRule.setContent {
            MeterRow(label = "FARE $", value = 18.40)
        }

        composeTestRule
            .onNodeWithText("FARE $")
            .assertIsDisplayed()

        // 18.40 -> "  18.40" -> "!!18.40" after DSEG blank substitution
        composeTestRule
            .onNodeWithText("!!18.40")
            .assertIsDisplayed()
    }

    @Test
    fun rendersZeroValue_forExtrasRow() {
        composeTestRule.setContent {
            MeterRow(label = "EXTRAS $", value = 0.0)
        }

        composeTestRule
            .onNodeWithText("EXTRAS $")
            .assertIsDisplayed()

        // 0.0 with 4 digits + 2 decimals -> "   0.00" -> "!!!0.00"
        composeTestRule
            .onNodeWithText("!!!0.00")
            .assertIsDisplayed()
    }

    @Test
    fun rendersTotalRow_withFullWidthValue() {
        composeTestRule.setContent {
            MeterRow(label = "TOTAL $", value = 1234.56)
        }

        composeTestRule
            .onNodeWithText("TOTAL $")
            .assertIsDisplayed()

        composeTestRule
            .onNodeWithText("1234.56")
            .assertIsDisplayed()
    }
}
