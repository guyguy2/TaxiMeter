package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.DebugLocationData
import com.happypuppy.taximeter.domain.models.GpsFix
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge

/**
 * Debug-build decorator over the real [LocationProvider]. While debug mode is on it stops
 * real GPS updates, drops any that still arrive, and delivers simulated fixes instead.
 * Lives only in the debug source set; release builds bind the real provider directly.
 */
class DebugLocationProvider(
    private val real: LocationProvider
) : LocationProvider, DebugLocationController {

    // Shared, not state: every setDebugLocationData call must reach the ViewModel even when the
    // resulting fix equals the previous one.
    private val simulated = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private var debugData = DebugLocationData()
    private var isDebugModeEnabled = false

    override val locationUpdates: Flow<GpsFix> = merge(
        real.locationUpdates.filter { !isDebugModeEnabled },
        simulated
    )

    override val locationAvailability: Flow<Boolean> =
        real.locationAvailability.filter { !isDebugModeEnabled }

    override fun startLocationUpdates(): Boolean = real.startLocationUpdates()

    override fun stopLocationUpdates() = real.stopLocationUpdates()

    override suspend fun getLastKnownLocation(): GpsFix? = real.getLastKnownLocation()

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
            simulated.tryEmit(
                GpsFix(
                    latitude = 0.0, // Can be set to a default or last known location
                    longitude = 0.0,
                    accuracyMeters = 1f,
                    timestampMs = System.currentTimeMillis(),
                    speedMps = speed
                )
            )
        }
    }

    override fun getCurrentLocationData(): DebugLocationData = debugData

    override fun isInDebugMode(): Boolean = isDebugModeEnabled
}
