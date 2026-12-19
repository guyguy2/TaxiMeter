package com.happypuppy.taximeter.data.database.entities

import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "0.0")
    val baseFare: Double = 0.0,
    @ColumnInfo(defaultValue = "0.0")
    val distanceFare: Double = 0.0,
    @ColumnInfo(defaultValue = "0.0")
    val waitingFare: Double = 0.0,
    @ColumnInfo(defaultValue = "0.0")
    val surchargesFare: Double = 0.0,
    @ColumnInfo(defaultValue = "''")
    val surchargesDetail: String = "",
    val actualPaidAmount: Double? = null
)