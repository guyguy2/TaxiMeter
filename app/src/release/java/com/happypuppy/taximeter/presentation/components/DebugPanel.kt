package com.happypuppy.taximeter.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugConfig
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit

@Suppress("UNUSED_PARAMETER")
@Composable
fun DebugPanel(
    debugConfig: DebugConfig,
    availableCities: List<CityRate>,
    distanceUnit: DistanceUnit,
    onToggleDebugMode: (Boolean) -> Unit,
    onCitySelected: (Int) -> Unit,
    onStateChanged: (DebugTripState) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onAddDistance: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    // No-op in release builds; debug controls are compiled only in the debug source set.
}
