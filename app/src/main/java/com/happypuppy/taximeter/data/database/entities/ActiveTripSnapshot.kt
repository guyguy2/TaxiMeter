package com.happypuppy.taximeter.data.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Single-row persisted snapshot of an in-progress trip so a process kill or force-stop can
 * restore the accumulated fare and distance on the next launch.
 */
@Entity(tableName = "active_trip_snapshot")
data class ActiveTripSnapshot(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val cityId: Int,
    val startTimeMs: Long,
    val lastUpdatedMs: Long,
    val elapsedMillis: Long,
    val totalDistanceMeters: Double,
    val distanceFare: Double,
    val waitingFare: Double,
    val lastDistanceMeters: Double,
    val lastElapsedMillis: Long,
    /** Comma-separated [Surcharge.id] values latched during the trip. */
    val latchedSurchargeIds: String = "",
    val startLatitude: Double? = null,
    val startLongitude: Double? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null
) {
    fun parsedLatchedSurchargeIds(): Set<Int> =
        latchedSurchargeIds
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()

    companion object {
        const val SINGLETON_ID = 1

        fun encodeSurchargeIds(ids: Iterable<Int>): String =
            ids.distinct().sorted().joinToString(",")
    }
}
