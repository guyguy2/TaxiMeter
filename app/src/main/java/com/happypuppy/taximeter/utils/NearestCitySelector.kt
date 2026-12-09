package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.CityRate

/** Maximum distance from a city centroid for automatic nearest-city selection on first launch. */
const val MAX_NEAREST_CITY_RADIUS_METERS = 100_000.0

data class CityDistance(
    val city: CityRate,
    val distanceMeters: Double
)

/**
 * Pure geographic matcher for selecting and sorting supported cities relative to a device fix.
 */
object NearestCitySelector {

    /**
     * Returns the closest city with valid non-zero coordinates within [maxRadiusMeters], or null
     * if no supported city is within range.
     */
    fun findNearestCity(
        latitude: Double,
        longitude: Double,
        cities: List<CityRate>,
        maxRadiusMeters: Double = MAX_NEAREST_CITY_RADIUS_METERS
    ): CityDistance? {
        if (!isValidCoordinate(latitude, longitude) || maxRadiusMeters < 0.0) return null
        return cities
            .asSequence()
            .filter { hasCentroid(it) }
            .map { city ->
                CityDistance(
                    city = city,
                    distanceMeters = haversineMeters(latitude, longitude, city.latitude, city.longitude)
                )
            }
            .filter { it.distanceMeters <= maxRadiusMeters }
            .minByOrNull { it.distanceMeters }
    }

    /**
     * Computes great-circle distances in meters for every city with valid centroid coordinates.
     */
    fun distancesByCityId(
        latitude: Double,
        longitude: Double,
        cities: List<CityRate>
    ): Map<Int, Double> {
        if (!isValidCoordinate(latitude, longitude)) return emptyMap()
        return cities
            .asSequence()
            .filter { hasCentroid(it) }
            .associate { city ->
                city.id to haversineMeters(latitude, longitude, city.latitude, city.longitude)
            }
    }

    /**
     * Orders cities for the searchable picker: when [nearestCityId] is known it is pinned first,
     * followed by the remaining cities sorted by distance if available, otherwise alphabetically.
     */
    fun orderCitiesForPicker(
        cities: List<CityRate>,
        nearestCityId: Int?,
        distancesMeters: Map<Int, Double>
    ): List<CityRate> {
        return cities.sortedWith(
            compareBy<CityRate>(
                { it.id != nearestCityId },
                { distancesMeters[it.id] ?: Double.POSITIVE_INFINITY },
                { it.cityName.lowercase() }
            )
        )
    }

    private fun hasCentroid(city: CityRate): Boolean =
        isValidCoordinate(city.latitude, city.longitude) &&
            !(city.latitude == 0.0 && city.longitude == 0.0)

    private fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
}
