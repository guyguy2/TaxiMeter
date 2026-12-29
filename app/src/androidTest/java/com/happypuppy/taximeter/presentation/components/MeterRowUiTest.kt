package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happypuppy.taximeter.ui.theme.MeterDigitRed
import com.happypuppy.taximeter.ui.theme.MeterDigitDimRed
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for [MeterRow] - the building block used by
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

    @Test
    fun labelsNeverTruncate_at360dpPortraitWithStandardAndMultiCharCurrencies() {
        val labels = listOf(
            "FARE $",
            "EXTRAS $",
            "TOTAL $",
            "FARE CA$",
            "EXTRAS CA$",
            "TOTAL CA$",
            "TOTAL HK$"
        )

        composeTestRule.setContent {
            TaxiMeterTheme {
                // Simulate TaxiMeterScreen root (12dp) + chassis (10dp) horizontal padding inside 360dp.
                Box(modifier = Modifier.width(360.dp).padding(horizontal = 22.dp)) {
                    Column {
                        MeterRow(
                            label = "FARE $",
                            value = 18.40,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium
                        )
                        MeterRow(
                            label = "EXTRAS $",
                            value = 6.35,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium
                        )
                        MeterRow(
                            label = "TOTAL $",
                            value = 24.75,
                            digitFontSize = 46.sp,
                            labelStyle = MaterialTheme.typography.titleLarge,
                            digitColor = MeterDigitRed,
                            dimColor = MeterDigitDimRed
                        )
                        MeterRow(
                            label = "FARE CA$",
                            value = 18.40,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium
                        )
                        MeterRow(
                            label = "EXTRAS CA$",
                            value = 6.35,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium
                        )
                        MeterRow(
                            label = "TOTAL CA$",
                            value = 24.75,
                            digitFontSize = 46.sp,
                            labelStyle = MaterialTheme.typography.titleLarge,
                            digitColor = MeterDigitRed,
                            dimColor = MeterDigitDimRed
                        )
                        MeterRow(
                            label = "TOTAL HK$",
                            value = 180.50,
                            digitFontSize = 46.sp,
                            labelStyle = MaterialTheme.typography.titleLarge,
                            digitColor = MeterDigitRed,
                            dimColor = MeterDigitDimRed
                        )
                    }
                }
            }
        }

        labels.forEach { label ->
            val node = composeTestRule.onNodeWithText(label, useUnmergedTree = true)
            node.assertIsDisplayed()
            val results = mutableListOf<TextLayoutResult>()
            node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertTrue("Expected text layout result for '$label'", results.isNotEmpty())
            val layout = results.first()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertFalse(
                "Label '$label' must not overflow or ellipsize at 360dp width (lines=${layout.lineCount}, didOverflowWidth=${layout.didOverflowWidth}, isEllipsized=${layout.isLineEllipsized(0)}, lineRight=${layout.getLineRight(0)}, multiW=${layout.multiParagraph.width}, layoutW=${layout.size.width}, bounds=$bounds)",
                layout.isLineEllipsized(0) || layout.lineCount > 1 || layout.getLineRight(0) > layout.size.width + 1f
            )
        }
    }
}
