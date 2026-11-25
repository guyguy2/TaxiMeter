package com.happypuppy.taximeter.services

import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationService @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) : LocationProvider {
    private val _locationUpdates = MutableStateFlow<Location?>(null)
    override val locationUpdates: Flow<Location> = _locationUpdates.filterNotNull()
    
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let {
                _locationUpdates.value = it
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