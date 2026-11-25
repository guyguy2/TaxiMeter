package com.happypuppy.taximeter.services

import com.happypuppy.taximeter.domain.models.DebugLocationData
import javax.inject.Inject

/** Release builds have no simulated location input; every call does nothing. */
class NoOpDebugLocationController @Inject constructor() : DebugLocationController {

    override fun enableDebugMode(enabled: Boolean) = Unit

    override fun setDebugLocationData(speed: Float, distance: Double) = Unit

    override fun getCurrentLocationData(): DebugLocationData = DebugLocationData()

    override fun isInDebugMode(): Boolean = false
}
