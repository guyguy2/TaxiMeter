package com.happypuppy.taximeter.domain.models

data class FareBreakdown(
    val baseFare: Double,
    val distanceFare: Double,
    val timeFare: Double,
    val surcharges: Double,
    val totalFare: Double
)
