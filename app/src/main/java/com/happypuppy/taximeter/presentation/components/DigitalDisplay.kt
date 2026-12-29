package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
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
import com.happypuppy.taximeter.ui.theme.MeterDigitDimGreen
import com.happypuppy.taximeter.ui.theme.MeterDigitDimRed
import com.happypuppy.taximeter.ui.theme.MeterDigitGreen
import com.happypuppy.taximeter.ui.theme.MeterDigitRed
import com.happypuppy.taximeter.ui.theme.MeterGlassBackground
import com.happypuppy.taximeter.ui.theme.MeterGlassBorderLight

/**
 * An old-school seven-segment hardware LED display composable set inside a recessed smoked-glass
 * cavity. Shows dimmed unlit "8.88" ghost segments behind glowing lit LED digits.
 *
 * @param value The numeric value to display
 * @param modifier Modifier for the composable
 * @param digitCount Number of digits before decimal point (default 4 for values up to 9999)
 * @param decimalPlaces Number of decimal places to show (default 2)
 * @param fontSize Size of the digits
 * @param digitColor Color for lit LED segments
 * @param dimColor Color for unlit ghost segments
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
    val formattedValue = remember(value, digitCount, decimalPlaces) {
        formatDigitalValue(value, digitCount, decimalPlaces)
    }
    val backgroundPattern = remember(digitCount, decimalPlaces) {
        buildBackgroundPattern(digitCount, decimalPlaces)
    }

    DigitalSegmentWindow(
        formattedValue = formattedValue,
        backgroundPattern = backgroundPattern,
        fontSize = fontSize,
        digitColor = digitColor,
        dimColor = dimColor,
        modifier = modifier
    )
}

/**
 * Seven-segment hardware LED window for pre-formatted strings (such as MM:SS duration readouts).
 */
@Composable
fun DigitalSegmentText(
    text: String,
    backgroundPattern: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp,
    digitColor: Color = MeterDigitGreen,
    dimColor: Color = MeterDigitDimGreen
) {
    DigitalSegmentWindow(
        formattedValue = text,
        backgroundPattern = backgroundPattern,
        fontSize = fontSize,
        digitColor = digitColor,
        dimColor = dimColor,
        modifier = modifier
    )
}

@Composable
private fun DigitalSegmentWindow(
    formattedValue: String,
    backgroundPattern: String,
    fontSize: TextUnit,
    digitColor: Color,
    dimColor: Color,
    modifier: Modifier = Modifier
) {
    val windowShape = RoundedCornerShape(6.dp)
    val glowShadow = remember(digitColor) {
        Shadow(
            color = digitColor.copy(alpha = 0.72f),
            offset = Offset.Zero,
            blurRadius = 20f
        )
    }
    // Cap font scaling inside the fixed-width seven-segment LED cavity so 2.0x system font scale
    // remains legible without clipping digits off the bezel.
    val fontScale = LocalDensity.current.fontScale
    val effectiveFontSize = remember(fontSize, fontScale) {
        effectiveDigitalFontSize(fontSize, fontScale)
    }

    Box(
        modifier = modifier
            .clip(windowShape)
            .background(MeterGlassBackground, windowShape)
            .drawBehind {
                val radiusPx = 6.dp.toPx()
                val strokePx = 1.5.dp.toPx()

                // Ambient phosphor reflection inside the LED cavity.
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            digitColor.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.65f, size.height * 0.5f),
                        radius = size.width.coerceAtLeast(size.height) * 0.85f
                    )
                )

                // Subtle smoked-glass top reflection sheen.
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.42f
                    )
                )

                // Recessed bezel border: deep dark inset shadow + faint lower-right metallic rim.
                drawRoundRect(
                    color = Color.Black,
                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
                drawLine(
                    color = MeterGlassBorderLight.copy(alpha = 0.6f),
                    start = Offset(radiusPx, size.height - strokePx / 2f),
                    end = Offset(size.width - radiusPx, size.height - strokePx / 2f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        // Background unlit ghost segments (all 8s).
        Text(
            text = backgroundPattern,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = Dseg7FontFamily,
                fontSize = effectiveFontSize,
                color = dimColor,
                textAlign = TextAlign.End
            ),
            modifier = Modifier
                .alpha(0.42f)
                .clearAndSetSemantics { testTag = "digital_display_ghost" }
        )

        // Foreground lit LED segments with phosphor bloom.
        Text(
            text = formattedValue,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = Dseg7FontFamily,
                fontSize = effectiveFontSize,
                color = digitColor,
                textAlign = TextAlign.End,
                shadow = glowShadow
            )
        )
    }
}

/**
 * Caps font scaling inside the fixed-width seven-segment LED cavity so 2.0x system font scale
 * remains legible without clipping digits off the bezel.
 */
internal fun effectiveDigitalFontSize(fontSize: TextUnit, fontScale: Float): TextUnit =
    if (fontScale > 1.25f) fontSize * (1.25f / fontScale) else fontSize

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

@Preview(name = "DigitalDisplay - zero", showBackground = true, backgroundColor = 0xFF000000)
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

@Preview(name = "DigitalDisplay - typical fare", showBackground = true, backgroundColor = 0xFF000000)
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

@Preview(name = "DigitalDisplay - red total", showBackground = true, backgroundColor = 0xFF000000)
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
            dimColor = MeterDigitDimRed,
            fontSize = 56.sp
        )
    }
}

@Preview(name = "DigitalDisplay - no decimals (Yen)", showBackground = true, backgroundColor = 0xFF000000)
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

@Preview(name = "DigitalDisplay - stacked variants", showBackground = true, backgroundColor = 0xFF000000)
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
        DigitalSegmentText(text = "04:32", backgroundPattern = "88:88")
    }
}
