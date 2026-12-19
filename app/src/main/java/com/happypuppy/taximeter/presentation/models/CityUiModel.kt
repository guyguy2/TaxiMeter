package com.happypuppy.taximeter.presentation.models

import androidx.compose.runtime.Immutable
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit

/**
 * Immutable UI representation of a city rate for Compose screens and sheets.
 */
@Immutable
data class CityUiModel(
    val id: Int,
    val cityName: String,
    val countryCode: String,
    val currency: String,
    val distanceUnit: DistanceUnit,
    val isUserEdited: Boolean
)

fun CityRate.toUiModel(): CityUiModel = CityUiModel(
    id = id,
    cityName = cityName,
    countryCode = countryCode,
    currency = currency,
    distanceUnit = distanceUnit,
    isUserEdited = isUserEdited
)
