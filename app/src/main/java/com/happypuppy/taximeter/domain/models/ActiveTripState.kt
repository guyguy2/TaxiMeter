package com.happypuppy.taximeter.domain.models

/** Domain model for a persisted in-progress trip snapshot restored after process death. */
data class ActiveTripState(
    val cityId: Int,
    val startTimeMs: Long,
    val lastUpdatedMs: Long,
    val elapsedMillis: Long,
    val totalDistanceMeters: Double,
    val distanceFare: Double,
    val waitingFare: Double,
    val lastDistanceMeters: Double,
    val lastElapsedMillis: Long,
    val latchedSurchargeIds: Set<Int> = emptySet(),
    val startLatitude: Double? = null,
    val startLongitude: Double? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null
)
