package com.happypuppy.taximeter.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// Taxi meter uses a custom dark color scheme for authentic LED display aesthetic
private val TaxiMeterColorScheme = darkColorScheme(
    primary = MeterButtonTeal,
    secondary = MeterDigitAmber,
    tertiary = MeterDigitRed,
    background = MeterBackground,
    surface = MeterPanelBackground,
    onPrimary = MeterBackground,
    onSecondary = MeterBackground,
    onTertiary = MeterBackground,
    onBackground = MeterLabelWhite,
    onSurface = MeterLabelWhite
)

@Composable
fun TaxiMeterTheme(
    content: @Composable () -> Unit
) {
    // Always use dark theme for taxi meter aesthetic
    MaterialTheme(
        colorScheme = TaxiMeterColorScheme,
        typography = Typography,
        content = content
    )
}