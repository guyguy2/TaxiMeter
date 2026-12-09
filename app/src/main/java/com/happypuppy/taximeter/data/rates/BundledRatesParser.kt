package com.happypuppy.taximeter.data.rates

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType

/**
 * Parses and validates the versioned bundled city rates JSON (`assets/rates/cities.json`).
 */
object BundledRatesParser {

    fun parse(json: String): BundledRatesDataset {
        val root = asObject(SimpleJsonParser.parse(json), "root")
        val dataVersion = requireInt(root, "dataVersion")
        require(dataVersion > 0) { "dataVersion must be positive, got $dataVersion" }
        val datasetVerifiedOn = requireNonBlankString(root, "verifiedOn")
        val rawCities = requireArray(root, "cities")
        require(rawCities.isNotEmpty()) { "Bundled rates dataset must contain at least one city" }

        val cities = rawCities.mapIndexed { index, element ->
            parseCity(asObject(element, "cities[$index]"), datasetVerifiedOn)
        }
        return BundledRatesDataset(
            dataVersion = dataVersion,
            verifiedOn = datasetVerifiedOn,
            cities = cities
        )
    }

    private fun parseCity(obj: Map<String, Any?>, fallbackVerifiedOn: String): BundledCityRate {
        val cityName = requireNonBlankString(obj, "cityName")
        val countryCode = requireNonBlankString(obj, "countryCode")
        val latitude = requireDouble(obj, "latitude")
        val longitude = requireDouble(obj, "longitude")
        require(latitude in -90.0..90.0) { "$cityName latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "$cityName longitude out of range: $longitude" }

        val currency = requireNonBlankString(obj, "currency")
        val baseFare = requireNonNegativeDouble(obj, "baseFare", cityName)
        val perMileRate = requireNonNegativeDouble(obj, "perMileRate", cityName)
        val perKmRate = requireNonNegativeDouble(obj, "perKmRate", cityName)
        val perMinuteWait = requireNonNegativeDouble(obj, "perMinuteWait", cityName)
        val minimumFare = requireNonNegativeDouble(obj, "minimumFare", cityName)
        val speedThreshold = requireNonNegativeDouble(obj, "speedThreshold", cityName)
        val includedInitialDistanceMeters =
            optionalNonNegativeDouble(obj, "includedInitialDistanceMeters", cityName) ?: 0.0

        val distanceUnit = DistanceUnit.valueOf(requireNonBlankString(obj, "distanceUnit"))
        val sourceUrl = requireNonBlankString(obj, "sourceUrl")
        val verifiedOn = optionalString(obj, "verifiedOn")?.takeIf { it.isNotBlank() } ?: fallbackVerifiedOn

        val rawSurcharges = obj["surcharges"]?.let { asArray(it, "$cityName.surcharges") } ?: emptyList()
        val surcharges = rawSurcharges.mapIndexed { idx, element ->
            parseSurcharge(asObject(element, "$cityName.surcharges[$idx]"), cityName)
        }

        return BundledCityRate(
            cityName = cityName,
            countryCode = countryCode,
            latitude = latitude,
            longitude = longitude,
            currency = currency,
            baseFare = baseFare,
            perMileRate = perMileRate,
            perKmRate = perKmRate,
            perMinuteWait = perMinuteWait,
            minimumFare = minimumFare,
            distanceUnit = distanceUnit,
            speedThreshold = speedThreshold,
            includedInitialDistanceMeters = includedInitialDistanceMeters,
            sourceUrl = sourceUrl,
            verifiedOn = verifiedOn,
            surcharges = surcharges
        )
    }

    private fun parseSurcharge(obj: Map<String, Any?>, cityName: String): BundledSurcharge {
        val name = requireNonBlankString(obj, "name")
        val type = SurchargeType.valueOf(requireNonBlankString(obj, "type"))
        val value = requireNonNegativeDouble(obj, "value", "$cityName/$name")
        val startTime = optionalString(obj, "startTime")
        val endTime = optionalString(obj, "endTime")
        val daysOfWeek = optionalString(obj, "daysOfWeek")
        val isActive = (obj["isActive"] as? Boolean) ?: true
        return BundledSurcharge(
            name = name,
            type = type,
            value = value,
            startTime = startTime,
            endTime = endTime,
            daysOfWeek = daysOfWeek,
            isActive = isActive
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun asObject(value: Any?, label: String): Map<String, Any?> =
        value as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object for $label")

    private fun asArray(value: Any?, label: String): List<Any?> =
        value as? List<*> ?: throw IllegalArgumentException("Expected JSON array for $label")

    private fun requireArray(obj: Map<String, Any?>, key: String): List<Any?> =
        asArray(obj[key], key)

    private fun requireNonBlankString(obj: Map<String, Any?>, key: String): String {
        val value = obj[key] as? String
            ?: throw IllegalArgumentException("Missing string field '$key'")
        require(value.isNotBlank()) { "Field '$key' must not be blank" }
        return value
    }

    private fun optionalString(obj: Map<String, Any?>, key: String): String? =
        obj[key]?.let {
            it as? String ?: throw IllegalArgumentException("Expected string or null for '$key'")
        }

    private fun requireInt(obj: Map<String, Any?>, key: String): Int {
        val number = obj[key] as? Number
            ?: throw IllegalArgumentException("Missing integer field '$key'")
        return number.toInt()
    }

    private fun requireDouble(obj: Map<String, Any?>, key: String): Double {
        val number = obj[key] as? Number
            ?: throw IllegalArgumentException("Missing numeric field '$key'")
        val result = number.toDouble()
        require(result.isFinite()) { "Field '$key' must be finite" }
        return result
    }

    private fun requireNonNegativeDouble(obj: Map<String, Any?>, key: String, owner: String): Double {
        val value = requireDouble(obj, key)
        require(value >= 0.0) { "$owner.$key must be >= 0, got $value" }
        return value
    }

    private fun optionalNonNegativeDouble(obj: Map<String, Any?>, key: String, owner: String): Double? {
        val raw = obj[key] ?: return null
        val number = raw as? Number
            ?: throw IllegalArgumentException("Expected numeric field '$owner.$key'")
        val value = number.toDouble()
        require(value.isFinite() && value >= 0.0) { "$owner.$key must be finite and >= 0, got $value" }
        return value
    }
}
