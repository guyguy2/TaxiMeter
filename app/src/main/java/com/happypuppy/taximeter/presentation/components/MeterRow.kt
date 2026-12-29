package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.ui.theme.Dseg7FontFamily
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterDigitDim
import com.happypuppy.taximeter.ui.theme.MeterDigitDimRed
import com.happypuppy.taximeter.ui.theme.MeterDigitRed
import com.happypuppy.taximeter.ui.theme.MeterPlaqueText
import com.happypuppy.taximeter.ui.theme.isLargeFontScale

/**
 * A composable that displays a hardware meter row with a silkscreened faceplate label on the left
 * and a recessed seven-segment LED window on the right. Used for FARE, EXTRAS, and TOTAL displays.
 * Stacks label above the LED window at large font scales or whenever the label and LED cavity
 * would not fit side by side without truncation (for example on 360dp portrait widths or with
 * multi-character currency symbols like CA$ or HK$).
 */
@Composable
fun MeterRow(
    label: String,
    value: Double,
    modifier: Modifier = Modifier,
    labelColor: Color = MeterPlaqueText,
    digitColor: Color = MeterDigitAmber,
    dimColor: Color = MeterDigitDim,
    labelStyle: TextStyle = MaterialTheme.typography.titleMedium,
    digitFontSize: TextUnit = 42.sp,
    digitCount: Int = 4,
    decimalPlaces: Int = 2
) {
    val locale = LocalLocale.current.platformLocale
    val spokenValue = if (decimalPlaces > 0) {
        String.format(locale, "%.${decimalPlaces}f", value)
    } else {
        String.format(locale, "%.0f", value)
    }
    val rowContentDescription = stringResource(R.string.meter_row_cd, label, spokenValue)
    val isLargeFont = isLargeFontScale()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val baseTextStyle = LocalTextStyle.current

    val resolvedLabelStyle = remember(baseTextStyle, labelStyle) {
        baseTextStyle.merge(labelStyle).copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
    }
    val effectiveDigitFontSize = remember(digitFontSize, density.fontScale) {
        effectiveDigitalFontSize(digitFontSize, density.fontScale)
    }
    val backgroundPattern = remember(digitCount, decimalPlaces) {
        buildBackgroundPattern(digitCount, decimalPlaces)
    }
    val digitStyle = remember(baseTextStyle, effectiveDigitFontSize) {
        baseTextStyle.merge(
            TextStyle(
                fontFamily = Dseg7FontFamily,
                fontSize = effectiveDigitFontSize
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = rowContentDescription }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val requiredInlineWidthPx = if (isLargeFont) {
            Int.MAX_VALUE
        } else {
            val labelWidthPx = textMeasurer.measure(
                text = label,
                style = resolvedLabelStyle,
                maxLines = 1,
                softWrap = false
            ).size.width
            val digitWidthPx = textMeasurer.measure(
                text = backgroundPattern,
                style = digitStyle,
                maxLines = 1,
                softWrap = false
            ).size.width
            // 20dp DigitalDisplay horizontal padding + 8dp Row spacing + 12dp breathing room.
            val chromeWidthPx = with(density) { (20.dp + 8.dp + 12.dp).roundToPx() }
            labelWidthPx + digitWidthPx + chromeWidthPx
        }
        val stackVertically = isLargeFont || requiredInlineWidthPx > constraints.maxWidth

        if (stackVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    color = labelColor,
                    style = resolvedLabelStyle
                )

                DigitalDisplay(
                    value = value,
                    digitCount = digitCount,
                    decimalPlaces = decimalPlaces,
                    fontSize = digitFontSize,
                    digitColor = digitColor,
                    dimColor = dimColor,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = labelColor,
                    style = resolvedLabelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                DigitalDisplay(
                    value = value,
                    digitCount = digitCount,
                    decimalPlaces = decimalPlaces,
                    fontSize = digitFontSize,
                    digitColor = digitColor,
                    dimColor = dimColor
                )
            }
        }
    }
}

@Preview(
    name = "MeterRow - FARE / EXTRAS / TOTAL",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 360
)
@Composable
private fun MeterRowFullStackPreview() {
    Column(
        modifier = Modifier
            .background(MeterBackground)
            .padding(vertical = 8.dp)
    ) {
        MeterRow(label = "FARE $", value = 18.40, digitFontSize = 36.sp)
        MeterRow(label = "EXTRAS $", value = 6.35, digitFontSize = 36.sp)
        MeterRow(
            label = "TOTAL $",
            value = 24.75,
            digitFontSize = 48.sp,
            digitColor = MeterDigitRed,
            dimColor = MeterDigitDimRed
        )
    }
}

@Preview(
    name = "MeterRow - zero state",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 360
)
@Composable
private fun MeterRowZeroPreview() {
    Column(
        modifier = Modifier
            .background(MeterBackground)
            .padding(vertical = 8.dp)
    ) {
        MeterRow(label = "FARE $", value = 0.0, digitFontSize = 36.sp)
        MeterRow(label = "EXTRAS $", value = 0.0, digitFontSize = 36.sp)
        MeterRow(
            label = "TOTAL $",
            value = 0.0,
            digitFontSize = 48.sp,
            digitColor = MeterDigitRed,
            dimColor = MeterDigitDimRed
        )
    }
}
