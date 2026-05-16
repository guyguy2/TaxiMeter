package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happypuppy.taximeter.ui.theme.Dseg7FontFamily
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterDigitDim
import com.happypuppy.taximeter.ui.theme.MeterDigitRed

/**
 * A seven-segment digital display composable that renders numbers in LED-style.
 * Shows dimmed "8.88" segments in the background for authentic LED effect.
 *
 * @param value The numeric value to display
 * @param modifier Modifier for the composable
 * @param digitCount Number of digits before decimal point (default 4 for values up to 9999)
 * @param decimalPlaces Number of decimal places to show (default 2)
 * @param fontSize Size of the digits
 * @param digitColor Color for lit segments
 * @param dimColor Color for unlit/background segments
 */
@Composable
fun DigitalDisplay(
    value: Double,
    modifier: Modifier = Modifier,
    digitCount: Int = 4,
    decimalPlaces: Int = 2,
    fontSize: TextUnit = 48.sp,
    digitColor: Color = MeterDigitAmber,
    dimColor: Color = MeterDigitDim
) {
    // Format the value with proper digit count and decimal places
    val formattedValue = formatDigitalValue(value, digitCount, decimalPlaces)

    // Create the background "all segments on" string (8s)
    val backgroundPattern = buildBackgroundPattern(digitCount, decimalPlaces)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd
    ) {
        // Background dimmed segments (shows all 8s)
        Text(
            text = backgroundPattern,
            style = TextStyle(
                fontFamily = Dseg7FontFamily,
                fontSize = fontSize,
                color = dimColor,
                textAlign = TextAlign.End
            ),
            modifier = Modifier.alpha(0.3f)
        )

        // Foreground lit segments (actual value)
        Text(
            text = formattedValue,
            style = TextStyle(
                fontFamily = Dseg7FontFamily,
                fontSize = fontSize,
                color = digitColor,
                textAlign = TextAlign.End
            )
        )
    }
}

/**
 * Formats a numeric value for digital display with leading spaces preserved.
 * Visibility is internal so unit tests can verify formatting independent of Compose.
 */
internal fun formatDigitalValue(value: Double, digitCount: Int, decimalPlaces: Int): String {
    val totalWidth = digitCount + (if (decimalPlaces > 0) 1 + decimalPlaces else 0)
    val formatString = "%${totalWidth}.${decimalPlaces}f"
    val formatted = String.format(java.util.Locale.US, formatString, value)

    // Replace leading spaces with a special character that displays as blank in DSEG
    // DSEG font uses '!' for blank segments
    return formatted.replace(" ", "!")
}

/**
 * Creates the background pattern of all "8"s for the dimmed LED effect.
 * Visibility is internal so unit tests can verify the pattern shape.
 */
internal fun buildBackgroundPattern(digitCount: Int, decimalPlaces: Int): String {
    val integerPart = "8".repeat(digitCount)
    return if (decimalPlaces > 0) {
        "$integerPart.${"8".repeat(decimalPlaces)}"
    } else {
        integerPart
    }
}

@Preview(name = "DigitalDisplay – zero", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun DigitalDisplayZeroPreview() {
    Box(
        modifier = Modifier
            .background(MeterBackground)
            .padding(16.dp)
    ) {
        DigitalDisplay(value = 0.0)
    }
}

@Preview(name = "DigitalDisplay – typical fare", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun DigitalDisplayTypicalPreview() {
    Box(
        modifier = Modifier
            .background(MeterBackground)
            .padding(16.dp)
    ) {
        DigitalDisplay(value = 24.75)
    }
}

@Preview(name = "DigitalDisplay – red total", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun DigitalDisplayRedTotalPreview() {
    Box(
        modifier = Modifier
            .background(MeterBackground)
            .padding(16.dp)
    ) {
        DigitalDisplay(
            value = 1234.56,
            digitColor = MeterDigitRed,
            fontSize = 56.sp
        )
    }
}

@Preview(name = "DigitalDisplay – no decimals (Yen)", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun DigitalDisplayNoDecimalsPreview() {
    Box(
        modifier = Modifier
            .background(MeterBackground)
            .padding(16.dp)
    ) {
        DigitalDisplay(
            value = 980.0,
            decimalPlaces = 0
        )
    }
}

@Preview(name = "DigitalDisplay – stacked variants", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun DigitalDisplayStackedPreview() {
    Column(
        modifier = Modifier
            .background(MeterBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DigitalDisplay(value = 0.0)
        DigitalDisplay(value = 8.40)
        DigitalDisplay(value = 24.75)
        DigitalDisplay(value = 9999.99)
    }
}
