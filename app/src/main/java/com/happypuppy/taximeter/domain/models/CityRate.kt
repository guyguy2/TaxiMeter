package com.happypuppy.taximeter.domain.models

/** Domain model for a city's taxi fare tariff. Keeps Room entities out of domain and UI layers. */
data class CityRate(
    val id: Int = 0,
    val cityName: String,
    val countryCode: String,
    val isActive: Boolean = false,
    val currency: String,
    val baseFare: Double,
    val perMileRate: Double,
    val perKmRate: Double,
    val perMinuteWait: Double,
    val minimumFare: Double,
    val distanceUnit: DistanceUnit,
    val speedThreshold: Double,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val includedInitialDistanceMeters: Double = 0.0,
    val isUserEdited: Boolean = false,
    val sourceUrl: String = "",
    val verifiedOn: String = ""
)
