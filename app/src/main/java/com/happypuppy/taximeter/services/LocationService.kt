package com.happypuppy.taximeter.services

import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.*
import com.happypuppy.taximeter.domain.models.GpsFix
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationService @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) : LocationProvider {
    // A shared flow, not a state flow: GpsFix is a data class, so a state flow would drop
    // two equal fixes in a row, and would replay a stale fix to a late collector.
    private val _locationUpdates = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationUpdates: Flow<GpsFix> = _locationUpdates
    
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let {
                _locationUpdates.tryEmit(it.toGpsFix())
            }
        }
    }
    
    /**
     * Requests GPS updates. Returns false (instead of crashing the app with a
     * SecurityException) when the runtime location permission has not been granted.
     */
    override fun startLocationUpdates(): Boolean {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setWaitForAccurateLocation(false)
            .setMinUpdateIntervalMillis(500)
            .setMaxUpdateDelayMillis(2000)
            .build()

        return try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
            true
        } catch (e: SecurityException) {
            Log.w("LocationService", "Location permission not granted; GPS updates unavailable", e)
            false
        }
    }
    
    override fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }
    
    override fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] // Distance in meters
    }
}

private fun Location.toGpsFix(): GpsFix = gpsFixOf(
    latitude = latitude,
    longitude = longitude,
    hasAccuracy = hasAccuracy(),
    accuracy = accuracy,
    timeMs = time,
    hasSpeed = hasSpeed(),
    speed = speed
)

/**
 * Builds a [GpsFix] from platform values. Kept free of `Location` so the mapping is testable on
 * the JVM: a missing accuracy becomes 0 (unknown) and a missing speed becomes null.
 */
internal fun gpsFixOf(
    latitude: Double,
    longitude: Double,
    hasAccuracy: Boolean,
    accuracy: Float,
    timeMs: Long,
    hasSpeed: Boolean,
    speed: Float
): GpsFix = GpsFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy) accuracy else 0f,
    timestampMs = timeMs,
    speedMps = if (hasSpeed) speed else null
)
