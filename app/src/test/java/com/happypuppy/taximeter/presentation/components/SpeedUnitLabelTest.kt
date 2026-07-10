package com.happypuppy.taximeter.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedUnitLabelTest {

    @Test
    fun mile_returnsMph() {
        assertEquals("mph", speedUnitLabel("MILE"))
    }

    @Test
    fun mileLowercase_returnsMph() {
        assertEquals("mph", speedUnitLabel("mile"))
    }

    @Test
    fun km_returnsKmh() {
        assertEquals("km/h", speedUnitLabel("KM"))
    }

    @Test
    fun unknownOrBlank_defaultsToKmh() {
        assertEquals("km/h", speedUnitLabel(""))
        assertEquals("km/h", speedUnitLabel("KILOMETER"))
    }
}
