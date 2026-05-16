package com.happypuppy.taximeter.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for the digital display formatting helpers used by [DigitalDisplay].
 *
 * The DSEG7 font treats '!' as a blank segment, so leading spaces in the
 * formatted number must be replaced with '!'. These tests lock that behavior
 * down so the LED-style alignment cannot regress silently.
 */
class DigitalDisplayFormatTest {

    @Test
    fun `formatDigitalValue pads small value with blank segments`() {
        // 1.50 in a 4-digit + 2-decimal field is "   1.50" (3 leading spaces).
        // Leading spaces must become '!' so DSEG renders blank segments.
        val result = formatDigitalValue(value = 1.5, digitCount = 4, decimalPlaces = 2)
        assertEquals("!!!1.50", result)
    }

    @Test
    fun `formatDigitalValue renders zero with blank leading digits`() {
        val result = formatDigitalValue(value = 0.0, digitCount = 4, decimalPlaces = 2)
        assertEquals("!!!0.00", result)
    }

    @Test
    fun `formatDigitalValue renders full width without blanks when value fills field`() {
        val result = formatDigitalValue(value = 1234.56, digitCount = 4, decimalPlaces = 2)
        assertEquals("1234.56", result)
    }

    @Test
    fun `formatDigitalValue rounds to requested decimal places`() {
        // String.format with %.2f rounds half-up away from zero on the JVM.
        val result = formatDigitalValue(value = 12.345, digitCount = 4, decimalPlaces = 2)
        assertEquals("!!12.35", result)
    }

    @Test
    fun `formatDigitalValue with zero decimals omits decimal separator`() {
        val result = formatDigitalValue(value = 42.0, digitCount = 4, decimalPlaces = 0)
        assertEquals("!!42", result)
    }

    @Test
    fun `formatDigitalValue allows overflow beyond digitCount without truncation`() {
        // Display should not silently truncate; verify behavior so callers know to
        // size digitCount appropriately for expected max values.
        val result = formatDigitalValue(value = 99999.99, digitCount = 4, decimalPlaces = 2)
        assertEquals("99999.99", result)
    }

    @Test
    fun `buildBackgroundPattern produces all eights with decimal separator`() {
        val result = buildBackgroundPattern(digitCount = 4, decimalPlaces = 2)
        assertEquals("8888.88", result)
    }

    @Test
    fun `buildBackgroundPattern omits decimal separator for integer displays`() {
        val result = buildBackgroundPattern(digitCount = 3, decimalPlaces = 0)
        assertEquals("888", result)
    }

    @Test
    fun `formatDigitalValue and buildBackgroundPattern have matching widths`() {
        // The background pattern must be the same width as the formatted value so
        // the dim "8.88" layer aligns perfectly behind the lit digits.
        val digitCount = 4
        val decimalPlaces = 2
        val formatted = formatDigitalValue(0.0, digitCount, decimalPlaces)
        val background = buildBackgroundPattern(digitCount, decimalPlaces)
        assertEquals(background.length, formatted.length)
    }
}
