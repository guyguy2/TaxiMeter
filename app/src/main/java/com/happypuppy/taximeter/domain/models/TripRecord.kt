package com.happypuppy.taximeter.domain.models

/** Domain model for a completed taxi trip saved to history. */
data class TripRecord(
    val id: Int = 0,
    val cityId: Int,
    val startTime: Long,
    val endTime: Long?,
    val totalDistance: Double,
    val totalDuration: Long,
    val totalFare: Double,
    val startLatitude: Double,
    val startLongitude: Double,
    val endLatitude: Double?,
    val endLongitude: Double?,
    val baseFare: Double = 0.0,
    val distanceFare: Double = 0.0,
    val waitingFare: Double = 0.0,
    val surchargesFare: Double = 0.0,
    val surchargesDetail: String = "",
    val actualPaidAmount: Double? = null
)
