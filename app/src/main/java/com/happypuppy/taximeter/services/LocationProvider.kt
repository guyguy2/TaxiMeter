package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.GpsFix
import kotlinx.coroutines.flow.Flow

/**
 * Source of device location updates. The ViewModel depends on this interface so the
 * Fused Location client (and, in debug builds, simulated input) can be swapped without
 * touching trip logic.
 */
interface LocationProvider {
    /** Fixes in arrival order, as plain [GpsFix] data so the ViewModel never sees `Location`. */
    val locationUpdates: Flow<GpsFix>

    /** Emits false when device location becomes unavailable mid-trip and true when it returns. */
    val locationAvailability: Flow<Boolean>

    /** Returns false when the runtime location permission has not been granted. */
    fun startLocationUpdates(): Boolean

    fun stopLocationUpdates()
}
