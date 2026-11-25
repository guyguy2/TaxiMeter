package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.utils.EARTH_RADIUS_METERS
import kotlin.math.PI
import kotlin.math.cos

/** Builders for synthetic [GpsFix] sequences, positioned by metres offset from a fixed origin. */
object GpsFixes {
    const val BASE_LAT = 51.5
    const val BASE_LON = -0.12
    const val BASE_TIME_MS = 1_700_000_000_000L

    private const val METERS_PER_DEGREE_LAT = EARTH_RADIUS_METERS * PI / 180.0

    fun fix(
        northMeters: Double = 0.0,
        eastMeters: Double = 0.0,
        secondsAfterStart: Int = 0,
        accuracy: Float = 5f,
        speed: Float? = null
    ) = GpsFix(
        latitude = BASE_LAT + northMeters / METERS_PER_DEGREE_LAT,
        longitude = BASE_LON + eastMeters / (METERS_PER_DEGREE_LAT * cos(Math.toRadians(BASE_LAT))),
        accuracyMeters = accuracy,
        timestampMs = BASE_TIME_MS + secondsAfterStart * 1000L,
        speedMps = speed
    )
}
