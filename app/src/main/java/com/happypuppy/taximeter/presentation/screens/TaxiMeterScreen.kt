package com.happypuppy.taximeter.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.presentation.components.DebugPanel
import com.happypuppy.taximeter.presentation.components.MeterRow
import com.happypuppy.taximeter.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxiMeterScreen(
    modifier: Modifier = Modifier,
    viewModel: TaxiMeterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MeterBackground)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // City Selector - Compact header
        CitySelector(
            selectedCity = uiState.selectedCity?.cityName,
            currency = uiState.currency,
            availableCities = uiState.availableCities,
            onCitySelected = { cityId -> viewModel.selectCity(cityId) }
        )

        // Main Digital Meter Display Panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .shadow(8.dp, RoundedCornerShape(8.dp))
                .background(MeterPanelBackground, RoundedCornerShape(8.dp))
                .border(2.dp, Color(0xFF333333), RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Status indicators row (HIRED + Rate)
                StatusIndicatorRow(
                    isHired = uiState.isHired,
                    rateNumber = uiState.currentRateNumber
                )

                // Meter display rows
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    // FARE row
                    MeterRow(
                        label = "FARE ${uiState.currency}",
                        value = uiState.displayFare,
                        digitFontSize = 42.sp,
                        labelFontSize = 18.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // EXTRAS row
                    MeterRow(
                        label = "EXTRAS ${uiState.currency}",
                        value = uiState.displayExtras,
                        digitFontSize = 42.sp,
                        labelFontSize = 18.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Divider
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.dp,
                        color = MeterLabelGray
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // TOTAL row (larger)
                    MeterRow(
                        label = "TOTAL ${uiState.currency}",
                        value = uiState.displayTotal,
                        digitFontSize = 56.sp,
                        labelFontSize = 22.sp,
                        digitColor = MeterDigitRed
                    )
                }

                // Trip info row (distance/duration)
                TripInfoRow(
                    distance = uiState.distance,
                    duration = uiState.duration,
                    distanceUnit = uiState.activePricing?.distanceUnit ?: "KM"
                )
            }
        }

        // Control Button
        MeterControlButton(
            tripStatus = uiState.tripStatus,
            onStart = { viewModel.startTrip() },
            onStop = { viewModel.stopTrip() },
            onReset = { viewModel.resetTrip() }
        )

        // Debug Panel (only visible in debug builds)
        DebugPanel(
            debugConfig = uiState.debugConfig,
            availableCities = uiState.availableCities,
            currentCurrency = uiState.currency,
            onToggleDebugMode = { enabled -> viewModel.toggleDebugOverride(enabled) },
            onCitySelected = { cityId -> viewModel.setDebugCity(cityId) },
            onStateChanged = { state -> viewModel.setDebugTripState(state) },
            onSpeedChanged = { speed -> viewModel.setDebugSpeed(speed) },
            onAddDistance = { distance -> viewModel.addDebugDistance(distance) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitySelector(
    selectedCity: String?,
    currency: String,
    availableCities: List<com.happypuppy.taximeter.data.database.entities.CityPricing>,
    onCitySelected: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedCity ?: "Select City",
            onValueChange = { },
            readOnly = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MeterLabelWhite,
                unfocusedTextColor = MeterLabelWhite,
                focusedBorderColor = MeterButtonTeal,
                unfocusedBorderColor = MeterLabelGray,
                focusedContainerColor = MeterPanelBackground,
                unfocusedContainerColor = MeterPanelBackground
            ),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MeterPanelBackground)
        ) {
            availableCities.forEach { city ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${city.cityName} (${city.currency})",
                            color = MeterLabelWhite
                        )
                    },
                    onClick = {
                        onCitySelected(city.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusIndicatorRow(
    isHired: Boolean,
    rateNumber: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // HIRED / FOR HIRE indicator
        Box(
            modifier = Modifier
                .background(
                    if (isHired) MeterHiredGreen.copy(alpha = 0.2f)
                    else MeterForHireRed.copy(alpha = 0.2f),
                    RoundedCornerShape(4.dp)
                )
                .border(
                    1.dp,
                    if (isHired) MeterHiredGreen else MeterForHireRed,
                    RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (isHired) "HIRED" else "FOR HIRE",
                color = if (isHired) MeterHiredGreen else MeterForHireRed,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Rate indicator
        Box(
            modifier = Modifier
                .background(MeterLabelGray.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                .border(1.dp, MeterLabelGray, RoundedCornerShape(4.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Rate $rateNumber",
                color = MeterLabelWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TripInfoRow(
    distance: Double,
    duration: Long,
    distanceUnit: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Distance
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "DISTANCE",
                color = MeterLabelGray,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = formatDistance(distance, distanceUnit),
                color = MeterLabelWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Duration
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "DURATION",
                color = MeterLabelGray,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = formatDuration(duration),
                color = MeterLabelWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MeterControlButton(
    tripStatus: TripStatus,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit
) {
    val (buttonText, buttonColor, onClick) = when (tripStatus) {
        TripStatus.IDLE -> Triple("PRESS TO START", MeterButtonTeal, onStart)
        TripStatus.IN_PROGRESS -> Triple("PRESS TO STOP", Color(0xFFFF6347), onStop)
        TripStatus.COMPLETED -> Triple("PRESS TO RESET", MeterButtonTeal, onReset)
        TripStatus.PAUSED -> Triple("PRESS TO RESET", MeterLabelGray, onReset)
    }

    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = buttonColor
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = buttonText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatDistance(meters: Double, unit: String): String {
    return when (unit) {
        "MILE" -> String.format(java.util.Locale.US, "%.2f mi", meters / 1609.34)
        else -> String.format(java.util.Locale.US, "%.2f km", meters / 1000)
    }
}

private fun formatDuration(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, remainingSeconds)
}
