package com.happypuppy.taximeter.services

import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.*
import com.happypuppy.taximeter.domain.models.DebugLocationData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationService @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) : LocationProvider {
    private val _locationUpdates = MutableStateFlow<Location?>(null)
    override val locationUpdates: StateFlow<Location?> = _locationUpdates
    
    private val _debugLocationData = MutableStateFlow(DebugLocationData())
    val debugLocationData: StateFlow<DebugLocationData> = _debugLocationData
    
    private var isDebugModeEnabled = false
    private var simulatedLocation: Location? = null
    
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            if (!isDebugModeEnabled) {
                result.lastLocation?.let {
                    _locationUpdates.value = it
                }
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
    
    // Debug mode methods
    override fun enableDebugMode(enabled: Boolean) {
        isDebugModeEnabled = enabled
        if (enabled) {
            // Stop real GPS updates when debug mode is enabled
            stopLocationUpdates()
        }
    }
    
    override fun setDebugLocationData(speed: Float, distance: Double) {
        if (isDebugModeEnabled) {
            val debugData = DebugLocationData(
                speed = speed,
                distance = distance,
                isManual = true
            )
            _debugLocationData.value = debugData
            
            // Create a simulated location with the debug speed
            simulatedLocation = Location("debug").apply {
                this.speed = speed
                latitude = 0.0 // Can be set to a default or last known location
                longitude = 0.0
                time = System.currentTimeMillis()
            }
            
            // Emit the simulated location
            _locationUpdates.value = simulatedLocation
        }
    }
    
    override fun getCurrentLocationData(): DebugLocationData {
        return _debugLocationData.value
    }
    
    override fun isInDebugMode(): Boolean = isDebugModeEnabled
}