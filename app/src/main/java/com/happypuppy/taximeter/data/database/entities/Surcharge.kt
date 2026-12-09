package com.happypuppy.taximeter.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.happypuppy.taximeter.domain.models.SurchargeType

@Entity(
    tableName = "surcharges",
    foreignKeys = [ForeignKey(
        entity = CityPricing::class,
        parentColumns = ["id"],
        childColumns = ["cityId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["cityId"])]
)
data class Surcharge(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityId: Int,
    val name: String,                  // e.g., "Night Surcharge", "Airport Fee"
    val type: SurchargeType,           // FIXED or PERCENTAGE
    val value: Double,
    val startTime: String?,            // For time-based surcharges (HH:mm format)
    val endTime: String?,
    val daysOfWeek: String?,           // Comma-separated days (1-7)
    val isActive: Boolean = true
)