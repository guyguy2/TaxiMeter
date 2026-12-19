package com.happypuppy.taximeter.data.repository

import com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import com.happypuppy.taximeter.data.database.entities.TripHistory
import com.happypuppy.taximeter.domain.models.ActiveTripState
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.TripRecord

internal fun CityPricing.toDomain(): CityRate = CityRate(
    id = id,
    cityName = cityName,
    countryCode = countryCode,
    isActive = isActive,
    currency = currency,
    baseFare = baseFare,
    perMileRate = perMileRate,
    perKmRate = perKmRate,
    perMinuteWait = perMinuteWait,
    minimumFare = minimumFare,
    distanceUnit = distanceUnit,
    speedThreshold = speedThreshold,
    createdAt = createdAt,
    updatedAt = updatedAt,
    latitude = latitude,
    longitude = longitude,
    includedInitialDistanceMeters = includedInitialDistanceMeters,
    isUserEdited = isUserEdited,
    sourceUrl = sourceUrl,
    verifiedOn = verifiedOn
)

internal fun CityRate.toEntity(): CityPricing = CityPricing(
    id = id,
    cityName = cityName,
    countryCode = countryCode,
    isActive = isActive,
    currency = currency,
    baseFare = baseFare,
    perMileRate = perMileRate,
    perKmRate = perKmRate,
    perMinuteWait = perMinuteWait,
    minimumFare = minimumFare,
    distanceUnit = distanceUnit,
    speedThreshold = speedThreshold,
    createdAt = createdAt,
    updatedAt = updatedAt,
    latitude = latitude,
    longitude = longitude,
    includedInitialDistanceMeters = includedInitialDistanceMeters,
    isUserEdited = isUserEdited,
    sourceUrl = sourceUrl,
    verifiedOn = verifiedOn
)

internal fun Surcharge.toDomain(): SurchargeRule = SurchargeRule(
    id = id,
    cityId = cityId,
    name = name,
    type = type,
    value = value,
    startTime = startTime,
    endTime = endTime,
    daysOfWeek = daysOfWeek,
    isActive = isActive
)

internal fun SurchargeRule.toEntity(): Surcharge = Surcharge(
    id = id,
    cityId = cityId,
    name = name,
    type = type,
    value = value,
    startTime = startTime,
    endTime = endTime,
    daysOfWeek = daysOfWeek,
    isActive = isActive
)

internal fun TripHistory.toDomain(): TripRecord = TripRecord(
    id = id,
    cityId = cityId,
    startTime = startTime,
    endTime = endTime,
    totalDistance = totalDistance,
    totalDuration = totalDuration,
    totalFare = totalFare,
    startLatitude = startLatitude,
    startLongitude = startLongitude,
    endLatitude = endLatitude,
    endLongitude = endLongitude,
    baseFare = baseFare,
    distanceFare = distanceFare,
    waitingFare = waitingFare,
    surchargesFare = surchargesFare,
    surchargesDetail = surchargesDetail,
    actualPaidAmount = actualPaidAmount
)

internal fun TripRecord.toEntity(): TripHistory = TripHistory(
    id = id,
    cityId = cityId,
    startTime = startTime,
    endTime = endTime,
    totalDistance = totalDistance,
    totalDuration = totalDuration,
    totalFare = totalFare,
    startLatitude = startLatitude,
    startLongitude = startLongitude,
    endLatitude = endLatitude,
    endLongitude = endLongitude,
    baseFare = baseFare,
    distanceFare = distanceFare,
    waitingFare = waitingFare,
    surchargesFare = surchargesFare,
    surchargesDetail = surchargesDetail,
    actualPaidAmount = actualPaidAmount
)

internal fun ActiveTripSnapshot.toDomain(): ActiveTripState = ActiveTripState(
    cityId = cityId,
    startTimeMs = startTimeMs,
    lastUpdatedMs = lastUpdatedMs,
    elapsedMillis = elapsedMillis,
    totalDistanceMeters = totalDistanceMeters,
    distanceFare = distanceFare,
    waitingFare = waitingFare,
    lastDistanceMeters = lastDistanceMeters,
    lastElapsedMillis = lastElapsedMillis,
    latchedSurchargeIds = parsedLatchedSurchargeIds(),
    startLatitude = startLatitude,
    startLongitude = startLongitude,
    lastLatitude = lastLatitude,
    lastLongitude = lastLongitude
)

internal fun ActiveTripState.toEntity(): ActiveTripSnapshot = ActiveTripSnapshot(
    id = ActiveTripSnapshot.SINGLETON_ID,
    cityId = cityId,
    startTimeMs = startTimeMs,
    lastUpdatedMs = lastUpdatedMs,
    elapsedMillis = elapsedMillis,
    totalDistanceMeters = totalDistanceMeters,
    distanceFare = distanceFare,
    waitingFare = waitingFare,
    lastDistanceMeters = lastDistanceMeters,
    lastElapsedMillis = lastElapsedMillis,
    latchedSurchargeIds = ActiveTripSnapshot.encodeSurchargeIds(latchedSurchargeIds),
    startLatitude = startLatitude,
    startLongitude = startLongitude,
    lastLatitude = lastLatitude,
    lastLongitude = lastLongitude
)
