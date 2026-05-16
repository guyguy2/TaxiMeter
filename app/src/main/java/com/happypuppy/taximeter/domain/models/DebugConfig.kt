package com.happypuppy.taximeter.domain.models

data class DebugConfig(
    val isDebugMode: Boolean = false, // Will be set based on BuildConfig.DEBUG
    val isDebugOverrideEnabled: Boolean = false, // User can toggle debug controls
    val manualCityId: Int? = null, // Override selected city
    val manualState: DebugTripState = DebugTripState.IDLE,
    val manualSpeed: Float = 0f, // Speed in km/h or mph based on city config
    val manualDistance: Double = 0.0, // Additional distance to add (meters)
    val incrementDistance: Double = 100.0, // Distance increment per update (meters)
    val autoIncrementEnabled: Boolean = true // Auto-increment distance when GOING
)

enum class DebugTripState {
    IDLE,       // Not running, no fare calculation
    WAITING,    // Stationary, use waiting rate
    GOING       // Moving at specified speed, use distance rate
}

data class DebugLocationData(
    val speed: Float = 0f, // Speed in m/s (converted from manual input)
    val distance: Double = 0.0, // Cumulative distance in meters
    val isManual: Boolean = true
)