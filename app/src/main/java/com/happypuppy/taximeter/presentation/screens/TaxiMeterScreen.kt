package com.happypuppy.taximeter.presentation.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.presentation.components.DebugPanel
import com.happypuppy.taximeter.presentation.components.MeterRow
import com.happypuppy.taximeter.ui.theme.*
import com.happypuppy.taximeter.utils.UnitConversions

/**
 * Action callbacks bundled together so the stateless [TaxiMeterContent]
 * composable can be tested without the Hilt-injected [TaxiMeterViewModel].
 *
 * Defaults are no-ops so previews and tests can opt into only the actions
 * they care about.
 */
data class TaxiMeterActions(
    val onCitySelected: (Int) -> Unit = {},
    val onStartTrip: () -> Unit = {},
    val onStopTrip: () -> Unit = {},
    val onResetTrip: () -> Unit = {},
    val onResumeRecoveredTrip: () -> Unit = {},
    val onFinishRecoveredTrip: () -> Unit = {},
    val onToggleKeepScreenOn: (Boolean) -> Unit = {},
    val onToggleDebugMode: (Boolean) -> Unit = {},
    val onDebugCitySelected: (Int) -> Unit = {},
    val onDebugStateChanged: (DebugTripState) -> Unit = {},
    val onDebugSpeedChanged: (Float) -> Unit = {},
    val onDebugAddDistance: (Double) -> Unit = {},
    val onGrantLocationPermission: () -> Unit = {}
)

/**
 * Stateful entry point wired up through Hilt. Reads state from the
 * [TaxiMeterViewModel] and forwards it to the stateless [TaxiMeterContent]
 * along with action callbacks bound to the ViewModel.
 */
@Composable
fun TaxiMeterScreen(
    modifier: Modifier = Modifier,
    onRequestLocationPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    viewModel: TaxiMeterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    TaxiMeterContent(
        state = uiState,
        actions = TaxiMeterActions(
            onCitySelected = viewModel::selectCity,
            onStartTrip = {
                onRequestNotificationPermission()
                viewModel.startTrip()
            },
            onStopTrip = viewModel::stopTrip,
            onResetTrip = viewModel::resetTrip,
            onResumeRecoveredTrip = {
                onRequestNotificationPermission()
                viewModel.resumeRecoveredTrip()
            },
            onFinishRecoveredTrip = viewModel::finishRecoveredTrip,
            onToggleKeepScreenOn = viewModel::setKeepScreenOn,
            onToggleDebugMode = viewModel::toggleDebugOverride,
            onDebugCitySelected = viewModel::setDebugCity,
            onDebugStateChanged = viewModel::setDebugTripState,
            onDebugSpeedChanged = viewModel::setDebugSpeed,
            onDebugAddDistance = viewModel::addDebugDistance,
            onGrantLocationPermission = onRequestLocationPermission
        ),
        modifier = modifier
    )
}

/**
 * Stateless taxi meter screen content. Renders entirely from [state] and
 * forwards user interactions through [actions]. Holds no ViewModel reference,
 * which lets it be exercised from Compose UI tests and previews without Hilt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxiMeterContent(
    state: TaxiMeterUiState,
    actions: TaxiMeterActions,
    modifier: Modifier = Modifier
) {
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current

    DisposableEffect(view, state.keepScreenOn) {
        view.keepScreenOn = state.keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MeterBackground)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.tripStatus == TripStatus.RECOVERED) {
            RecoveredTripBanner(
                onResume = actions.onResumeRecoveredTrip,
                onFinish = actions.onFinishRecoveredTrip
            )
        }

        if (state.locationUnavailable) {
            LocationUnavailableBanner(onGrantPermission = actions.onGrantLocationPermission)
        }

        // City Selector + Keep-screen-on toggle + About button header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CitySelector(
                selectedCity = state.activePricing?.cityName,
                currency = state.currency,
                availableCities = state.availableCities,
                onCitySelected = actions.onCitySelected,
                modifier = Modifier.weight(1f)
            )
            IconToggleButton(
                checked = state.keepScreenOn,
                onCheckedChange = actions.onToggleKeepScreenOn,
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (state.keepScreenOn) MeterButtonTeal.copy(alpha = 0.2f) else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .border(
                        width = if (state.keepScreenOn) 1.dp else 0.dp,
                        color = if (state.keepScreenOn) MeterButtonTeal else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_screen_on),
                    contentDescription = stringResource(
                        if (state.keepScreenOn) R.string.keep_screen_on_disable
                        else R.string.keep_screen_on_enable
                    ),
                    tint = if (state.keepScreenOn) MeterButtonTeal else MeterLabelGray
                )
            }
            IconButton(
                onClick = { showAboutDialog = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info_outline),
                    contentDescription = stringResource(R.string.about_content_description),
                    tint = MeterLabelWhite
                )
            }
        }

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
                    isHired = state.isHired,
                    rateNumber = state.currentRateNumber
                )

                // Meter display rows
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    // FARE row
                    MeterRow(
                        label = "FARE ${state.currency}",
                        value = state.displayFare,
                        digitFontSize = 42.sp,
                        labelFontSize = 18.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // EXTRAS row
                    MeterRow(
                        label = "EXTRAS ${state.currency}",
                        value = state.displayExtras,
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
                        label = "TOTAL ${state.currency}",
                        value = state.displayTotal,
                        digitFontSize = 56.sp,
                        labelFontSize = 22.sp,
                        digitColor = MeterDigitRed
                    )
                }

                // Trip info row (distance/duration)
                TripInfoRow(
                    distance = state.distance,
                    duration = state.duration,
                    distanceUnit = state.activePricing?.distanceUnit ?: "KM"
                )
            }
        }

        // Control Button
        MeterControlButton(
            tripStatus = state.tripStatus,
            onStart = actions.onStartTrip,
            onStop = actions.onStopTrip,
            onReset = actions.onResetTrip,
            onResume = actions.onResumeRecoveredTrip
        )

        // Debug Panel (only visible in debug builds)
        DebugPanel(
            debugConfig = state.debugConfig,
            availableCities = state.availableCities,
            distanceUnit = state.activePricing?.distanceUnit ?: "KM",
            onToggleDebugMode = actions.onToggleDebugMode,
            onCitySelected = actions.onDebugCitySelected,
            onStateChanged = actions.onDebugStateChanged,
            onSpeedChanged = actions.onDebugSpeedChanged,
            onAddDistance = actions.onDebugAddDistance
        )
    }

    if (showAboutDialog) {
        TaxiMeterAboutDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun TaxiMeterAboutDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MeterPanelBackground,
        titleContentColor = MeterLabelWhite,
        textContentColor = MeterLabelWhite,
        icon = {
            Image(
                painter = painterResource(R.drawable.happy_puppy_logo_badge),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(72.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.about_title),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.about_version_format,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    color = MeterLabelGray,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.about_tagline),
                    color = MeterLabelWhite,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { openPlayStore(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MeterButtonTeal)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_star),
                        contentDescription = null,
                        tint = Color.Black
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.about_rate_app),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = stringResource(R.string.about_studio_brand),
                    color = MeterLabelGray,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.about_close),
                    color = MeterButtonTeal
                )
            }
        }
    )
}

private fun openPlayStore(context: Context) {
    val marketIntent = Intent(
        Intent.ACTION_VIEW,
        "market://details?id=${context.packageName}".toUri()
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            "https://play.google.com/store/apps/details?id=${context.packageName}".toUri()
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(webIntent)
        } catch (_: ActivityNotFoundException) {
            // No Play Store or browser installed; ignore safely.
        }
    }
}

/**
 * Banner shown when an unfinished trip snapshot is restored after process death, letting the
 * rider either resume measuring from a foreground tap or finish and save the trip as recorded.
 */
@Composable
fun RecoveredTripBanner(
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MeterButtonTeal.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
            .border(1.dp, MeterButtonTeal, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.recovered_trip_message),
            color = MeterLabelWhite,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onResume,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MeterButtonTeal),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.recovered_trip_resume_action),
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = onFinish,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MeterLabelWhite),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.recovered_trip_finish_action),
                    color = MeterLabelWhite,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Warns that location is off-limits to the app, so distance is not measured and the estimate is
 * time-only. [onGrantPermission] re-requests the runtime permission.
 */
@Composable
fun LocationUnavailableBanner(
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MeterDigitAmber.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
            .border(1.dp, MeterDigitAmber, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.location_unavailable_message),
            color = MeterLabelWhite,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = onGrantPermission,
            colors = ButtonDefaults.buttonColors(containerColor = MeterDigitAmber),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = stringResource(R.string.location_unavailable_grant_action),
                color = Color.Black,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Preview(
    name = "LocationUnavailableBanner",
    showBackground = true,
    backgroundColor = 0xFF0A0A0A,
    widthDp = 360
)
@Composable
private fun LocationUnavailableBannerPreview() {
    Box(modifier = Modifier.background(MeterBackground).padding(12.dp)) {
        LocationUnavailableBanner(onGrantPermission = {})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitySelector(
    selectedCity: String?,
    currency: String,
    availableCities: List<com.happypuppy.taximeter.data.database.entities.CityPricing>,
    onCitySelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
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
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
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
                style = MaterialTheme.typography.labelLarge.tabular(),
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
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = formatDistance(distance, distanceUnit),
                color = MeterLabelWhite,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold
            )
        }

        // Duration
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "DURATION",
                color = MeterLabelGray,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = formatDuration(duration),
                color = MeterLabelWhite,
                style = MaterialTheme.typography.titleMedium.tabular(),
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
    onReset: () -> Unit,
    onResume: () -> Unit
) {
    val (buttonText, buttonColor, onClick) = when (tripStatus) {
        TripStatus.IDLE -> Triple("PRESS TO START", MeterButtonTeal, onStart)
        TripStatus.IN_PROGRESS -> Triple("PRESS TO STOP", Color(0xFFFF6347), onStop)
        TripStatus.COMPLETED -> Triple("PRESS TO RESET", MeterButtonTeal, onReset)
        TripStatus.RECOVERED -> Triple("PRESS TO RESUME", MeterButtonTeal, onResume)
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
        "MILE" -> String.format(java.util.Locale.US, "%.2f mi", UnitConversions.metersToMiles(meters))
        else -> String.format(java.util.Locale.US, "%.2f km", meters / 1000)
    }
}

private fun formatDuration(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, remainingSeconds)
}
