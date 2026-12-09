package com.happypuppy.taximeter.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops the foreground [TripTrackingService]. Abstracted so [TripSessionManager] can be
 * tested on the JVM without Android Service APIs.
 *
 * Android 14+ restricts starting a `location` foreground service from the background, so
 * [startTracking] must only be called from an explicit foreground user action.
 */
interface TripServiceController {
    fun startTracking()
    fun stopTracking()
}

@Singleton
class AndroidTripServiceController @Inject constructor(
    @param:ApplicationContext private val context: Context
) : TripServiceController {

    override fun startTracking() {
        if (!hasLocationPermission()) {
            // Android 14+ throws SecurityException if a location FGS starts without permission.
            Log.w(TAG, "Skipping TripTrackingService start: location permission not granted")
            return
        }
        try {
            ContextCompat.startForegroundService(context, TripTrackingService.startIntent(context))
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not start TripTrackingService due to missing permission", e)
        } catch (e: IllegalStateException) {
            // Covers ForegroundServiceStartNotAllowedException on Android 12+.
            Log.w(TAG, "Could not start TripTrackingService from current app state", e)
        }
    }

    override fun stopTracking() {
        context.stopService(TripTrackingService.baseIntent(context))
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "TripServiceController"
    }
}
