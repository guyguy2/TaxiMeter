package com.happypuppy.taximeter.presentation.components

import com.happypuppy.taximeter.domain.models.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedUnitLabelTest {

    @Test
    fun mile_returnsMph() {
        assertEquals("mph", speedUnitLabel(DistanceUnit.MILE))
    }

    @Test
    fun km_returnsKmh() {
        assertEquals("km/h", speedUnitLabel(DistanceUnit.KM))
    }
}
