package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class TripNotificationFormatterTest {

    @Test
    fun `formatAmount formats two decimals and clamps negative values`() {
        assertEquals("0.00", TripNotificationFormatter.formatAmount(0.0))
        assertEquals("0.00", TripNotificationFormatter.formatAmount(-5.25))
        assertEquals("14.50", TripNotificationFormatter.formatAmount(14.5))
    }

    @Test
    fun `formatDuration formats mm ss under one hour and h mm ss at or over one hour`() {
        assertEquals("00:00", TripNotificationFormatter.formatDuration(0L))
        assertEquals("00:00", TripNotificationFormatter.formatDuration(-2_000L))
        assertEquals("04:09", TripNotificationFormatter.formatDuration(249_000L))
        assertEquals("1:02:05", TripNotificationFormatter.formatDuration(3_725_000L))
    }

    @Test
    fun `formatDistance respects MILE and KM units`() {
        assertEquals("1.00 mi", TripNotificationFormatter.formatDistance(1609.344, DistanceUnit.MILE))
        assertEquals("2.50 km", TripNotificationFormatter.formatDistance(2500.0, DistanceUnit.KM))
        assertEquals("0.00 km", TripNotificationFormatter.formatDistance(-10.0, DistanceUnit.KM))
    }
}
