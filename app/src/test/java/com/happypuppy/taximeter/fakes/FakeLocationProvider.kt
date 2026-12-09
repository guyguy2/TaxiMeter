package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.domain.models.DebugLocationData
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.LocationProvider
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * In-memory [LocationProvider]. Tests push fixes with [emit]; [startCalls] and [stopCalls]
 * record the lifecycle calls. [permissionGranted] = false mimics a missing runtime permission; tests may flip it to mimic a grant.
 */
class FakeLocationProvider(var permissionGranted: Boolean = true) : LocationProvider {

    private val updates = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationUpdates: Flow<GpsFix> = updates

    private val availability = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationAvailability: Flow<Boolean> = availability

    var startCalls = 0
        private set
    var stopCalls = 0
        private set
    var lastKnownFix: GpsFix? = null

    fun emit(fix: GpsFix) {
        updates.tryEmit(fix)
    }

    fun emitAvailability(available: Boolean) {
        availability.tryEmit(available)
    }

    override fun startLocationUpdates(): Boolean {
        startCalls++
        return permissionGranted
    }

    override fun stopLocationUpdates() {
        stopCalls++
    }

    override suspend fun getLastKnownLocation(): GpsFix? =
        if (permissionGranted) lastKnownFix else null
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
