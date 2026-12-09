package com.happypuppy.taximeter.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.happypuppy.taximeter.domain.models.DistanceUnit

@Entity(tableName = "city_pricing")
data class CityPricing(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityName: String,
    val countryCode: String,
    val isActive: Boolean = false,
    val currency: String,
    val baseFare: Double,              // Initial flag drop charge
    val perMileRate: Double,           // Cost per mile
    val perKmRate: Double,             // Cost per kilometer
    val perMinuteWait: Double,         // Waiting time rate
    val minimumFare: Double,           // Minimum fare amount
    val distanceUnit: DistanceUnit,    // MILE or KM
    val speedThreshold: Double,        // Speed below which waiting rate applies (mph for MILE cities, km/h for KM cities)
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0.0")
    val latitude: Double = 0.0,                        // City centroid latitude
    @ColumnInfo(defaultValue = "0.0")
    val longitude: Double = 0.0,                       // City centroid longitude
    @ColumnInfo(defaultValue = "0.0")
    val includedInitialDistanceMeters: Double = 0.0,   // Initial distance covered by flag drop
    @ColumnInfo(defaultValue = "0")
    val isUserEdited: Boolean = false,                 // Preserved across bundled dataset updates
    @ColumnInfo(defaultValue = "")
    val sourceUrl: String = "",                        // Official regulator tariff URL
    @ColumnInfo(defaultValue = "")
    val verifiedOn: String = ""                        // ISO-8601 verification date (YYYY-MM-DD)
)