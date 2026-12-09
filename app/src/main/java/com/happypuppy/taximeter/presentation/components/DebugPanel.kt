package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import android.util.Log
import androidx.compose.material3.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugConfig
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit

@OptIn(ExperimentalMaterial3Api::class)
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
    // Don't show debug panel if not in debug build
    if (!debugConfig.isDebugMode) return

    var speedText by remember(debugConfig.manualSpeed) { 
        mutableStateOf(if (debugConfig.manualSpeed > 0) debugConfig.manualSpeed.toString() else "") 
    }
    var distanceText by remember { mutableStateOf("100") }
    var expandedCityDropdown by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Debug Mode Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Debug Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                
                Switch(
                    checked = debugConfig.isDebugOverrideEnabled,
                    onCheckedChange = onToggleDebugMode
                )
            }

            if (debugConfig.isDebugOverrideEnabled) {
                HorizontalDivider(
                    Modifier,
                    DividerDefaults.Thickness,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )

                // City Selection
                Text(
                    text = "City Selection",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                
                ExposedDropdownMenuBox(
                    expanded = expandedCityDropdown,
                    onExpandedChange = {
                        if (BuildConfig.DEBUG) {
                            Log.d("DebugPanel", "Dropdown expanded changed: $it, Available cities: ${availableCities.size}")
                        }
                        expandedCityDropdown = !expandedCityDropdown
                    }
                ) {
                    OutlinedTextField(
                        value = availableCities.find { it.id == debugConfig.manualCityId }?.cityName 
                            ?: "Select City",
                        onValueChange = { },
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCityDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable) // enabled parameter removed, defaults to true
                    )
                    
                    ExposedDropdownMenu(
                        expanded = expandedCityDropdown,
                        onDismissRequest = { expandedCityDropdown = false }
                    ) {
                        availableCities.forEach { city ->
                            DropdownMenuItem(
                                text = { Text("${city.cityName} (${city.currency})") },
                                onClick = {
                                    onCitySelected(city.id)
                                    expandedCityDropdown = false
                                }
                            )
                        }
                    }
                }

                // Trip State Selection
                Text(
                    text = "Trip State",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DebugTripState.entries.forEach { state ->
                        FilterChip(
                            selected = debugConfig.manualState == state,
                            onClick = { onStateChanged(state) },
                            label = { Text(state.name) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Speed Control (only when GOING)
                if (debugConfig.manualState == DebugTripState.GOING) {
                    Text(
                        text = "Speed (${speedUnitLabel(distanceUnit)})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = speedText,
                            onValueChange = { newValue ->
                                speedText = newValue
                                newValue.toFloatOrNull()?.let { speed ->
                                    if (speed >= 0) onSpeedChanged(speed)
                                }
                            },
                            label = { Text("Speed") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        
                        // Quick speed buttons
                        arrayOf(10f, 25f, 50f).forEach { speed ->
                            OutlinedButton(
                                onClick = {
                                    speedText = speed.toString()
                                    onSpeedChanged(speed)
                                },
                                modifier = Modifier.width(60.dp)
                            ) {
                                Text("$speed")
                            }
                        }
                    }
                }

                // Distance Controls
                Text(
                    text = "Distance Controls",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = distanceText,
                        onValueChange = { distanceText = it },
                        label = { Text("Distance (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    
                    Button(
                        onClick = {
                            distanceText.toDoubleOrNull()?.let { distance ->
                                if (distance > 0) onAddDistance(distance)
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }
                
                // Quick distance buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    arrayOf(100.0, 500.0, 1000.0).forEach { distance ->
                        OutlinedButton(
                            onClick = { onAddDistance(distance) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("${distance.toInt()}m")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Maps city [distanceUnit] to the speed label shown in the debug panel.
 * Visibility is internal for unit tests.
 */
internal fun speedUnitLabel(distanceUnit: DistanceUnit): String = when (distanceUnit) {
    DistanceUnit.MILE -> "mph"
    DistanceUnit.KM -> "km/h"
}

