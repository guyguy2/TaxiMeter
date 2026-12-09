package com.happypuppy.taximeter.data.database

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType

/**
 * Verified 2026 baseline taxi fare rates across 13 major US and international cities.
 * Sources and tariff notes are documented in `docs/major-city-taxi-rates.md`.
 */
object DefaultCityRates {

    data class SurchargeSeed(
        val cityName: String,
        val name: String,
        val type: SurchargeType,
        val value: Double,
        val startTime: String? = null,
        val endTime: String? = null,
        val daysOfWeek: String? = null,
        val isActive: Boolean = true
    )

    fun cities(nowMillis: Long): List<CityPricing> = listOf(
        // New York City (NYC TLC: $3.00 flag drop, $0.70 per 1/5 mi, $0.70/min wait <12 mph)
        CityPricing(
            cityName = "New York City",
            countryCode = "US",
            isActive = true,
            currency = "$",
            baseFare = 3.00,
            perMileRate = 3.50,
            perKmRate = 2.17,
            perMinuteWait = 0.70,
            minimumFare = 3.00,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 12.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // San Francisco (SFMTA: $4.15 drop incl. 1/5 mi, $0.65 per 1/5 mi, $0.65/min wait)
        CityPricing(
            cityName = "San Francisco",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 4.15,
            perMileRate = 3.25,
            perKmRate = 2.02,
            perMinuteWait = 0.65,
            minimumFare = 4.15,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 12.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Chicago (BACP: $3.25 drop incl. 1/9 mi, $0.31 per 1/9 mi = $2.79/mi, $0.31/45s = $0.41/min)
        CityPricing(
            cityName = "Chicago",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 3.25,
            perMileRate = 2.79,
            perKmRate = 1.73,
            perMinuteWait = 0.41,
            minimumFare = 3.25,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 9.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Los Angeles (LADOT: $3.10 drop incl. 1/9 mi, $0.33 per 1/9 mi = $2.97/mi, $32.11/hr)
        CityPricing(
            cityName = "Los Angeles",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 3.10,
            perMileRate = 2.97,
            perKmRate = 1.85,
            perMinuteWait = 0.54,
            minimumFare = 3.10,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 10.8,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Boston (BPD Hackney: $2.60 drop incl. 1/7 mi, $0.40 per 1/7 mi = $2.80/mi, $28.00/hr)
        CityPricing(
            cityName = "Boston",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 2.60,
            perMileRate = 2.80,
            perKmRate = 1.74,
            perMinuteWait = 0.47,
            minimumFare = 2.60,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 10.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Washington, D.C. (DFHV: $4.00 drop incl. 1/8 mi, $2.56/mi, $25.00/hr <10 mph)
        CityPricing(
            cityName = "Washington, D.C.",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 4.00,
            perMileRate = 2.56,
            perKmRate = 1.59,
            perMinuteWait = 0.42,
            minimumFare = 4.00,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 10.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Seattle (Seattle/King County: $2.60 drop incl. 1/9 mi, $2.70/mi, $0.50/min <11 mph)
        CityPricing(
            cityName = "Seattle",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 2.60,
            perMileRate = 2.70,
            perKmRate = 1.68,
            perMinuteWait = 0.50,
            minimumFare = 2.60,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 11.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Las Vegas (NV Taxicab Authority: $5.25 drop, $2.96/mi, $32.40/hr wait)
        CityPricing(
            cityName = "Las Vegas",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 5.25,
            perMileRate = 2.96,
            perKmRate = 1.84,
            perMinuteWait = 0.54,
            minimumFare = 5.25,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 10.9,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Miami (Miami-Dade: $2.95 drop, $3.30/mi standard after mile 1, $24.00/hr <7.3 mph)
        CityPricing(
            cityName = "Miami",
            countryCode = "US",
            isActive = false,
            currency = "$",
            baseFare = 2.95,
            perMileRate = 3.30,
            perKmRate = 2.05,
            perMinuteWait = 0.40,
            minimumFare = 2.95,
            distanceUnit = DistanceUnit.MILE,
            speedThreshold = 7.3,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // London (TfL Tariff 1, eff. Apr 25, 2026: £4.40 min, 20p/77.9m = £2.57/km, 20p/16.8s = £0.71/min)
        CityPricing(
            cityName = "London",
            countryCode = "UK",
            isActive = false,
            currency = "£",
            baseFare = 4.40,
            perMileRate = 4.13,
            perKmRate = 2.57,
            perMinuteWait = 0.71,
            minimumFare = 4.40,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 16.7,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Tokyo (23 Wards, eff. Apr 20, 2026: ¥500 first 1.0 km, ¥100/232m = ¥431/km, ¥100/85s = ¥70.59/min)
        CityPricing(
            cityName = "Tokyo",
            countryCode = "JP",
            isActive = false,
            currency = "¥",
            baseFare = 500.0,
            perMileRate = 694.0,
            perKmRate = 431.0,
            perMinuteWait = 70.59,
            minimumFare = 500.0,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 10.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Paris (Tariff A, 2026: €4.48 drop, €8.00 min, €1.27/km, €41.06/hr wait)
        CityPricing(
            cityName = "Paris",
            countryCode = "FR",
            isActive = false,
            currency = "€",
            baseFare = 4.48,
            perMileRate = 2.04,
            perKmRate = 1.27,
            perMinuteWait = 0.68,
            minimumFare = 8.00,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 32.0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        // Toronto (Municipal Code Ch. 546: $3.25 drop + $1.00 mandatory fuel surcharge, $1.75/km, $0.52/min)
        CityPricing(
            cityName = "Toronto",
            countryCode = "CA",
            isActive = false,
            currency = "CA$",
            baseFare = 3.25,
            perMileRate = 2.82,
            perKmRate = 1.75,
            perMinuteWait = 0.52,
            minimumFare = 4.25,
            distanceUnit = DistanceUnit.KM,
            speedThreshold = 17.7,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
    )

    /** Standard city-wide metered surcharges (airport/optional fees are documented in docs/). */
    fun surcharges(): List<SurchargeSeed> = listOf(
        SurchargeSeed("New York City", "TLC Improvement Surcharge", SurchargeType.FIXED, 1.00),
        SurchargeSeed("New York City", "MTA State Surcharge", SurchargeType.FIXED, 0.50),
        SurchargeSeed("New York City", "Overnight Surcharge", SurchargeType.FIXED, 1.00, "20:00", "06:00", "1,2,3,4,5,6,7"),
        SurchargeSeed("New York City", "Weekday Rush Hour", SurchargeType.FIXED, 2.50, "16:00", "20:00", "1,2,3,4,5"),
        SurchargeSeed("Chicago", "Rush Hour Surcharge", SurchargeType.FIXED, 2.50, "15:30", "19:00", "1,2,3,4,5,6,7"),
        SurchargeSeed("Chicago", "Overnight Surcharge", SurchargeType.FIXED, 1.00, "20:00", "06:00", "1,2,3,4,5,6,7"),
        SurchargeSeed("Washington, D.C.", "Passenger Surcharge", SurchargeType.FIXED, 0.50),
        SurchargeSeed("Las Vegas", "NV State Excise Tax", SurchargeType.PERCENTAGE, 3.0),
        SurchargeSeed("Tokyo", "Late-Night Surcharge", SurchargeType.PERCENTAGE, 20.0, "22:00", "05:00", "1,2,3,4,5,6,7"),
        SurchargeSeed("Toronto", "Fuel Surcharge", SurchargeType.FIXED, 1.00)
    )
}
