package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.utils.UnitConversions
import java.util.Locale
import kotlin.math.max

/**
 * Pure formatting helpers for the ongoing foreground-service notification so formatting is
 * deterministic and unit-tested on the JVM.
 */
object TripNotificationFormatter {

    fun formatAmount(amount: Double): String =
        String.format(Locale.US, "%.2f", max(0.0, amount))

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = max(0L, durationMs) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDistance(distanceMeters: Double, distanceUnit: DistanceUnit): String {
        val safeMeters = max(0.0, distanceMeters)
        return when (distanceUnit) {
            DistanceUnit.MILE -> String.format(Locale.US, "%.2f mi", UnitConversions.metersToMiles(safeMeters))
            DistanceUnit.KM -> String.format(Locale.US, "%.2f km", safeMeters / 1000.0)
        }
    }
}
