package com.happypuppy.taximeter.domain.models

/**
 * A GPS fix as plain data, independent of android.location.Location (which is stubbed in JVM
 * unit tests). [speedMps] is null when the provider does not report a speed; [accuracyMeters]
 * is 0 when the accuracy is unknown.
 */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMs: Long,
    val speedMps: Float? = null
)
