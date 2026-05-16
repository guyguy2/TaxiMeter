package com.happypuppy.taximeter.domain.models

import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import com.happypuppy.taximeter.utils.FareBreakdown

data class TaxiMeterUiState(
    val selectedCity: CityPricing? = null,
    val activePricing: CityPricing? = null,
    val surcharges: List<Surcharge> = emptyList(),
    val isRunning: Boolean = false,
    val tripStatus: TripStatus = TripStatus.IDLE,
    val currentFare: Double = 0.0,
    val fareBreakdown: FareBreakdown? = null,
    val distance: Double = 0.0,
    val duration: Long = 0L,
    val currentSpeed: Float = 0f,
    val currency: String = "$",
    val currentRateType: RateType = RateType.BASE,
    val debugConfig: DebugConfig = DebugConfig(),
    val availableCities: List<CityPricing> = emptyList(), // For debug city selection
    // Digital meter display fields
    val displayFare: Double = 0.0,      // Base fare + distance/time fare (before extras)
    val displayExtras: Double = 0.0,    // Surcharges/extras amount
    val displayTotal: Double = 0.0,     // Total fare
    val isHired: Boolean = false,       // Whether meter is in HIRED mode
    val currentRateNumber: Int = 1      // Rate tier (1, 2, etc.) for display
)

enum class TripStatus {
    IDLE, IN_PROGRESS, COMPLETED, PAUSED
}

enum class RateType {
    BASE, DISTANCE, WAITING
}