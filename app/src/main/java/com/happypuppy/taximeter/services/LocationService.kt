package com.happypuppy.taximeter.services

import android.location.Location
import android.os.Looper
import com.google.android.gms.location.*
import com.happypuppy.taximeter.domain.models.DebugLocationData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationService @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) {
    private val _locationUpdates = MutableStateFlow<Location?>(null)
    val locationUpdates: StateFlow<Location?> = _locationUpdates
    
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
    
    @Suppress("MissingPermission")
    fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setWaitForAccurateLocation(false)
            .setMinUpdateIntervalMillis(500)
            .setMaxUpdateDelayMillis(2000)
            .build()
        
        fusedLocationClient.requestLocationUpdates(
            locationRequest,
            locationCallback,
            Looper.getMainLooper()
        )
    }
    
    fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }
    
    fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] // Distance in meters
    }
    
    // Debug mode methods
    fun enableDebugMode(enabled: Boolean) {
        isDebugModeEnabled = enabled
        if (enabled) {
            // Stop real GPS updates when debug mode is enabled
            stopLocationUpdates()
        }
    }
    
    fun setDebugLocationData(speed: Float, distance: Double) {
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
    
    fun updateDebugDistance(additionalDistance: Double) {
        if (isDebugModeEnabled) {
            val currentData = _debugLocationData.value
            _debugLocationData.value = currentData.copy(
                distance = currentData.distance + additionalDistance
            )
        }
    }
    
    fun getCurrentLocationData(): DebugLocationData {
        return _debugLocationData.value
    }
    
    fun isInDebugMode(): Boolean = isDebugModeEnabled
}