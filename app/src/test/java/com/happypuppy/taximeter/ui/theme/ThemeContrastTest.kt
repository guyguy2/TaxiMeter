package com.happypuppy.taximeter.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.1 contrast pinning guard for TaxiMeter's dark hardware palette (Audit F3).
 * Ensures normal text pairs meet WCAG AA (>= 4.5:1) and interactive control borders meet
 * WCAG 1.4.11 non-text contrast (>= 3.0:1).
 */
class ThemeContrastTest {

    private fun linearize(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun assertContrastAtLeast(
        name: String,
        foreground: Color,
        background: Color,
        minimum: Double
    ) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            "$name contrast ratio %.2f:1 is below required %.1f:1".format(ratio, minimum),
            ratio >= minimum
        )
    }

    @Test
    fun faceplateLegendAndPrimaryText_meetWcagAa() {
        assertContrastAtLeast("Faceplate legend on MeterBezelOuter", MeterPlaqueText, MeterBezelOuter, 4.5)
        assertContrastAtLeast("Faceplate legend on MeterPanelBackground", MeterPlaqueText, MeterPanelBackground, 4.5)
        assertContrastAtLeast("MeterLabelWhite on MeterBackground", MeterLabelWhite, MeterBackground, 4.5)
        assertContrastAtLeast("MeterLabelWhite on MeterPanelBackground", MeterLabelWhite, MeterPanelBackground, 4.5)
        assertContrastAtLeast("MeterLabelGray on MeterBackground", MeterLabelGray, MeterBackground, 4.5)
        assertContrastAtLeast("MeterLabelGray on MeterPanelBackground", MeterLabelGray, MeterPanelBackground, 4.5)
        assertContrastAtLeast("MeterButtonTeal on MeterPanelBackground", MeterButtonTeal, MeterPanelBackground, 4.5)
        assertContrastAtLeast("MeterDigitAmber on MeterPanelBackground", MeterDigitAmber, MeterPanelBackground, 4.5)
        assertContrastAtLeast("MeterHiredGreen on MeterPanelBackground", MeterHiredGreen, MeterPanelBackground, 4.5)
        assertContrastAtLeast("Black label on MeterButtonTeal CTA", Color.Black, MeterButtonTeal, 4.5)
        assertContrastAtLeast("Black label on MeterDigitAmber CTA", Color.Black, MeterDigitAmber, 4.5)
    }

    @Test
    fun interactiveControlBorders_meetWcagNonTextContrast() {
        assertContrastAtLeast("MeterControlBorder on MeterGlassBackground", MeterControlBorder, MeterGlassBackground, 3.0)
        assertContrastAtLeast("MeterControlBorder on MeterPanelBackground", MeterControlBorder, MeterPanelBackground, 3.0)
        assertContrastAtLeast("MeterControlBorder on MeterBezelOuter", MeterControlBorder, MeterBezelOuter, 3.0)
        assertContrastAtLeast("MeterButtonTeal border on MeterPanelBackground", MeterButtonTeal, MeterPanelBackground, 3.0)
        assertContrastAtLeast("MeterDigitAmber border on MeterPanelBackground", MeterDigitAmber, MeterPanelBackground, 3.0)
    }
}
