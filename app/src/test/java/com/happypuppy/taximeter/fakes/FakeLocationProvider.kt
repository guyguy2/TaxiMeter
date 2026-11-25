package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.domain.models.DebugLocationData
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.LocationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * In-memory [LocationProvider]. Tests push fixes with [emit]; [startCalls] and [stopCalls]
 * record the lifecycle calls. [permissionGranted] = false mimics a missing runtime permission.
 */
class FakeLocationProvider(private val permissionGranted: Boolean = true) : LocationProvider {

    private val updates = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationUpdates: Flow<GpsFix> = updates

    var startCalls = 0
        private set
    var stopCalls = 0
        private set

    fun emit(fix: GpsFix) {
        updates.tryEmit(fix)
    }

    override fun startLocationUpdates(): Boolean {
        startCalls++
        return permissionGranted
    }

    override fun stopLocationUpdates() {
        stopCalls++
    }

    /** Haversine; `Location.distanceBetween` is a no-op stub on the JVM. */
    override fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return (2 * EARTH_RADIUS_METERS * asin(sqrt(a))).toFloat()
    }

    private companion object {
        const val EARTH_RADIUS_METERS = 6_371_000.0
    }
}

/**
 * Stand-in for the debug-build simulator: while enabled, [setDebugLocationData] stores the
 * reading and delivers a fix through [provider], as the real debug provider does.
 */
class FakeDebugLocationController(private val provider: FakeLocationProvider) : DebugLocationController {

    private var enabled = false
    private var data = DebugLocationData()

    override fun enableDebugMode(enabled: Boolean) {
        this.enabled = enabled
    }

    override fun setDebugLocationData(speed: Float, distance: Double) {
        if (!enabled) return
        data = DebugLocationData(speed = speed, distance = distance, isManual = true)
        provider.emit(GpsFix(0.0, 0.0, accuracyMeters = 1f, timestampMs = 0L, speedMps = speed))
    }

    override fun getCurrentLocationData(): DebugLocationData = data

    override fun isInDebugMode(): Boolean = enabled
}
