package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.DebugLocationData

/**
 * Contract the ViewModel uses to drive simulated location input. Only the contract lives
 * here; the simulating implementation exists in the debug source set and release builds
 * bind a no-op.
 */
interface DebugLocationController {
    fun enableDebugMode(enabled: Boolean)

    fun setDebugLocationData(speed: Float, distance: Double)

    fun getCurrentLocationData(): DebugLocationData

    fun isInDebugMode(): Boolean
}
