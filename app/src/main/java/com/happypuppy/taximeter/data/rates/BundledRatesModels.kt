package com.happypuppy.taximeter.data.rates

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType

data class BundledRatesDataset(
    val dataVersion: Int,
    val verifiedOn: String,
    val cities: List<BundledCityRate>
)

data class BundledCityRate(
    val cityName: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val currency: String,
    val baseFare: Double,
    val perMileRate: Double,
    val perKmRate: Double,
    val perMinuteWait: Double,
    val minimumFare: Double,
    val distanceUnit: DistanceUnit,
    val speedThreshold: Double,
    val includedInitialDistanceMeters: Double,
    val sourceUrl: String,
    val verifiedOn: String,
    val surcharges: List<BundledSurcharge>
)

data class BundledSurcharge(
    val name: String,
    val type: SurchargeType,
    val value: Double,
    val startTime: String? = null,
    val endTime: String? = null,
    val daysOfWeek: String? = null,
    val isActive: Boolean = true
)
