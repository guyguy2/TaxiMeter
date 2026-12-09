package com.happypuppy.taximeter.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "trip_history",
    indices = [Index(value = ["cityId"])]
)
data class TripHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityId: Int,
    val startTime: Long,
    val endTime: Long?,
    val totalDistance: Double,
    val totalDuration: Long,           // in seconds
    val totalFare: Double,
    val startLatitude: Double,
    val startLongitude: Double,
    val endLatitude: Double?,
    val endLongitude: Double?,
    val routePolyline: String?         // Encoded polyline of route
)