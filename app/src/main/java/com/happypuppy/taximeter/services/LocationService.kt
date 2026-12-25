package com.happypuppy.taximeter.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import com.happypuppy.taximeter.domain.models.GpsFix
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationService internal constructor(
    private val fusedLocationClient: FusedLocationProviderClient,
    private val startCallbackLooper: () -> CallbackLooperHandle = { HandlerThreadLooperHandle() },
    private val hasLocationPermission: () -> Boolean = { true }
) : LocationProvider {

    @Inject
    constructor(
        fusedLocationClient: FusedLocationProviderClient,
        @ApplicationContext context: Context
    ) : this(
        fusedLocationClient = fusedLocationClient,
        startCallbackLooper = { HandlerThreadLooperHandle() },
        hasLocationPermission = {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }
    )

    // A shared flow, not a state flow: GpsFix is a data class, so a state flow would drop
    // two equal fixes in a row, and would replay a stale fix to a late collector.
    private val _locationUpdates = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationUpdates: Flow<GpsFix> = _locationUpdates

    private val _locationAvailability = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationAvailability: Flow<Boolean> = _locationAvailability

    private val looperLock = Any()
    private var activeLooperHandle: CallbackLooperHandle? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let {
                _locationUpdates.tryEmit(it.toGpsFix())
            }
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            _locationAvailability.tryEmit(availability.isLocationAvailable)
        }
    }

    /**
     * Requests GPS updates on a dedicated background looper (off the main thread). Returns false
     * (instead of crashing the app with a SecurityException) when the runtime location permission
     * has not been granted.
     */
    override fun startLocationUpdates(): Boolean {
        if (!hasLocationPermission()) {
            Log.w("LocationService", "Location permission not granted; GPS updates unavailable")
            return false
        }

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setWaitForAccurateLocation(false)
            .setMinUpdateIntervalMillis(500)
            .setMaxUpdateDelayMillis(2000)
            .build()

        val looperHandle = synchronized(looperLock) {
            activeLooperHandle ?: startCallbackLooper().also { activeLooperHandle = it }
        }

        return try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                looperHandle.looper
            )?.addOnFailureListener { error ->
                releaseLooperHandle(expected = looperHandle)
                _locationAvailability.tryEmit(false)
                Log.w("LocationService", "Async GPS registration failed", error)
            }
            true
        } catch (e: SecurityException) {
            releaseLooperHandle(expected = looperHandle)
            Log.w("LocationService", "Location permission not granted; GPS updates unavailable", e)
            false
        }
    }

    override fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        releaseLooperHandle()
    }

    override suspend fun getLastKnownLocation(): GpsFix? {
        if (!hasLocationPermission()) {
            return null
        }
        return try {
            fusedLocationClient.lastLocation.await()?.toGpsFix()
        } catch (e: SecurityException) {
            Log.w("LocationService", "Location permission not granted; last known location unavailable", e)
            null
        } catch (e: Exception) {
            Log.w("LocationService", "Unable to read last known location", e)
            null
        }
    }

    private fun releaseLooperHandle(expected: CallbackLooperHandle? = null) {
        val handle = synchronized(looperLock) {
            val existing = activeLooperHandle
            if (expected != null && existing !== expected) {
                return
            }
            activeLooperHandle = null
            existing
        }
        handle?.quit()
    }
}

/** Owns the background thread/looper that delivers [LocationCallback] events off the main thread. */
internal interface CallbackLooperHandle {
    val looper: Looper?
    fun quit()
}

private class HandlerThreadLooperHandle : CallbackLooperHandle {
    private val thread = HandlerThread("TaxiMeterLocation").apply { start() }
    override val looper: Looper?
        get() = thread.looper

    override fun quit() {
        thread.quitSafely()
    }
}

private fun Location.toGpsFix(): GpsFix = gpsFixOf(
    latitude = latitude,
    longitude = longitude,
    hasAccuracy = hasAccuracy(),
    accuracy = accuracy,
    timeMs = time,
    hasSpeed = hasSpeed(),
    speed = speed
)

/**
 * Builds a [GpsFix] from platform values. Kept free of `Location` so the mapping is testable on
 * the JVM: a missing accuracy becomes 0 (unknown) and a missing speed becomes null.
 */
internal fun gpsFixOf(
    latitude: Double,
    longitude: Double,
    hasAccuracy: Boolean,
    accuracy: Float,
    timeMs: Long,
    hasSpeed: Boolean,
    speed: Float
): GpsFix = GpsFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy) accuracy else 0f,
    timestampMs = timeMs,
    speedMps = if (hasSpeed) speed else null
)
