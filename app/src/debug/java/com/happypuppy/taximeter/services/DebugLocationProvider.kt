package com.happypuppy.taximeter.services

import android.location.Location
import com.happypuppy.taximeter.domain.models.DebugLocationData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.merge

/**
 * Debug-build decorator over the real [LocationProvider]. While debug mode is on it stops
 * real GPS updates, drops any that still arrive, and delivers simulated fixes instead.
 * Lives only in the debug source set; release builds bind the real provider directly.
 */
class DebugLocationProvider(
    private val real: LocationProvider
) : LocationProvider, DebugLocationController {

    private val simulated = MutableStateFlow<Location?>(null)
    private var debugData = DebugLocationData()
    private var isDebugModeEnabled = false

    override val locationUpdates: Flow<Location> = merge(
        real.locationUpdates.filter { !isDebugModeEnabled },
        simulated.filterNotNull()
    )

    override fun startLocationUpdates(): Boolean = real.startLocationUpdates()

    override fun stopLocationUpdates() = real.stopLocationUpdates()

    override fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float =
        real.calculateDistance(lat1, lon1, lat2, lon2)

    override fun enableDebugMode(enabled: Boolean) {
        isDebugModeEnabled = enabled
        if (enabled) {
            // Stop real GPS updates when debug mode is enabled
            real.stopLocationUpdates()
        }
    }

    override fun setDebugLocationData(speed: Float, distance: Double) {
        if (isDebugModeEnabled) {
            debugData = DebugLocationData(
                speed = speed,
                distance = distance,
                isManual = true
            )

            // Create a simulated location with the debug speed
            simulated.value = Location("debug").apply {
                this.speed = speed
                latitude = 0.0 // Can be set to a default or last known location
                longitude = 0.0
                time = System.currentTimeMillis()
            }
        }
    }

    override fun getCurrentLocationData(): DebugLocationData = debugData

    override fun isInDebugMode(): Boolean = isDebugModeEnabled
}
