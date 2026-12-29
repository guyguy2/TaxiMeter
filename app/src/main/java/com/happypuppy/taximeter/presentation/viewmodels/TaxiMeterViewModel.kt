package com.happypuppy.taximeter.presentation.viewmodels

import androidx.lifecycle.ViewModel
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.LocationPermissionLevel
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.services.STALE_SPEED_TIMEOUT_MS
import com.happypuppy.taximeter.services.TripSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Presentation adapter over the process-scoped [TripSessionManager]. Holds no mutable trip state
 * of its own so configuration changes (rotation) and ViewModel destruction never interrupt a live
 * trip.
 */
@HiltViewModel
class TaxiMeterViewModel @Inject constructor(
    private val sessionManager: TripSessionManager
) : ViewModel() {

    val uiState: StateFlow<TaxiMeterUiState> = sessionManager.uiState

    fun startTrip() = sessionManager.startTrip()

    fun stopTrip() = sessionManager.stopTrip()

    fun resetTrip() = sessionManager.resetTrip()

    fun resumeRecoveredTrip() = sessionManager.resumeRecoveredTrip()

    fun finishRecoveredTrip() = sessionManager.finishRecoveredTrip()

    fun onLocationPermissionResult(
        level: LocationPermissionLevel,
        action: LocationPermissionAction = LocationPermissionAction.REQUEST_PERMISSION
    ) = sessionManager.onLocationPermissionResult(level, action)

    fun onLocationPermissionResult(granted: Boolean) =
        sessionManager.onLocationPermissionResult(granted)

    fun selectCity(cityId: Int) = sessionManager.selectCity(cityId)

    fun dismissInitialCityPicker() = sessionManager.dismissInitialCityPicker()

    fun acknowledgeDisclaimer() = sessionManager.acknowledgeDisclaimer()

    fun setKeepScreenOn(enabled: Boolean) = sessionManager.setKeepScreenOn(enabled)

    fun setSoundEffectsEnabled(enabled: Boolean) = sessionManager.setSoundEffectsEnabled(enabled)

    fun clearError() = sessionManager.clearError()

    fun toggleDebugOverride(enabled: Boolean) {
        if (BuildConfig.DEBUG) sessionManager.toggleDebugOverride(enabled)
    }

    fun setDebugCity(cityId: Int) {
        if (BuildConfig.DEBUG) sessionManager.setDebugCity(cityId)
    }

    fun setDebugTripState(debugState: DebugTripState) {
        if (BuildConfig.DEBUG) sessionManager.setDebugTripState(debugState)
    }

    fun setDebugSpeed(speed: Float) {
        if (BuildConfig.DEBUG) sessionManager.setDebugSpeed(speed)
    }

    fun addDebugDistance(distance: Double) {
        if (BuildConfig.DEBUG) sessionManager.addDebugDistance(distance)
    }

    companion object {
        const val STALE_SPEED_TIMEOUT = STALE_SPEED_TIMEOUT_MS
    }
}
