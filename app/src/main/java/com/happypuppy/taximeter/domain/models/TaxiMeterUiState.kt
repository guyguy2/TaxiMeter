package com.happypuppy.taximeter.domain.models

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.happypuppy.taximeter.BuildConfig

@Immutable
data class TaxiMeterUiState(
    val activePricing: CityRate? = null,
    val surcharges: List<SurchargeRule> = emptyList(),
    val isRunning: Boolean = false,
    val tripStatus: TripStatus = TripStatus.IDLE,
    val currentFare: Double = 0.0,
    val fareBreakdown: FareBreakdown? = null,
    val distance: Double = 0.0,
    val duration: Long = 0L,
    val currentSpeed: Float = 0f,
    val currency: String = "$",
    val debugConfig: DebugConfig = DebugConfig(),
    val availableCities: List<CityRate> = emptyList(),
    // Digital meter display fields
    val displayFare: Double = 0.0,      // Base fare + distance/time fare (before extras)
    val displayExtras: Double = 0.0,    // Surcharges/extras amount
    val displayTotal: Double = 0.0,     // Total fare
    val isHired: Boolean = false,       // Whether meter is in HIRED mode
    val currentRateNumber: Int = 1,     // Rate tier (1, 2, etc.) for display
    val locationUnavailable: Boolean = false, // Location permission denied or services off
    val locationPermissionLevel: LocationPermissionLevel? = null, // Reported by host Activity
    val locationPermissionAction: LocationPermissionAction = LocationPermissionAction.REQUEST_PERMISSION,
    val keepScreenOn: Boolean = false,  // Optional screen-awake toggle while viewing the meter
    val soundEffectsEnabled: Boolean = false, // Optional off-by-default sound cues for meter events
    @get:StringRes val errorMessageRes: Int? = null, // Non-fatal repository or persistence error message
    // Wave 5: rates discovery & estimator disclaimer
    val nearestCityId: Int? = null,
    val cityDistancesMeters: Map<Int, Double> = emptyMap(),
    val showInitialCityPicker: Boolean = false,
    val showDisclaimerDialog: Boolean = false,
    val ratesDataVersion: Int? = null,
    val ratesVerifiedOn: String? = null
) {
    val isApproximateLocationOnly: Boolean
        get() = locationPermissionLevel == LocationPermissionLevel.COARSE_ONLY

    override fun toString(): String = if (BuildConfig.DEBUG) {
        "TaxiMeterUiState(tripStatus=$tripStatus, isRunning=$isRunning, activePricing=$activePricing, " +
            "displayTotal=$displayTotal, distance=$distance, duration=$duration, debugConfig=$debugConfig)"
    } else {
        "TaxiMeterUiState(tripStatus=$tripStatus, isRunning=$isRunning, displayTotal=$displayTotal, " +
            "distance=$distance, duration=$duration)"
    }
}

enum class TripStatus {
    IDLE, IN_PROGRESS, COMPLETED, RECOVERED
}
