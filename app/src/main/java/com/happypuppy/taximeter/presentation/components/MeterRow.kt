package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite

/**
 * A composable that displays a meter row with a label on the left and digital display on the right.
 * Used for FARE, EXTRAS, and TOTAL displays.
 *
 * @param label The label text (e.g., "FARE $", "EXTRAS $", "TOTAL $")
 * @param value The numeric value to display
 * @param modifier Modifier for the row
 * @param labelColor Color for the label text
 * @param digitColor Color for the digital display digits
 * @param labelFontSize Size of the label text
 * @param digitFontSize Size of the digital display digits
 * @param digitCount Number of digits before decimal
 * @param decimalPlaces Number of decimal places
 */
@Composable
fun MeterRow(
    label: String,
    value: Double,
    modifier: Modifier = Modifier,
    labelColor: Color = MeterLabelWhite,
    digitColor: Color = MeterDigitAmber,
    labelFontSize: TextUnit = 20.sp,
    digitFontSize: TextUnit = 48.sp,
    digitCount: Int = 4,
    decimalPlaces: Int = 2
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = labelFontSize,
            fontWeight = FontWeight.Medium
        )

        DigitalDisplay(
            value = value,
            digitCount = digitCount,
            decimalPlaces = decimalPlaces,
            fontSize = digitFontSize,
            digitColor = digitColor
        )
    }
}
