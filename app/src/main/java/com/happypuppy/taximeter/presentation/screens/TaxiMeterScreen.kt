package com.happypuppy.taximeter.presentation.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.presentation.components.CityPickerSheet
import com.happypuppy.taximeter.presentation.components.CityStatusChip
import com.happypuppy.taximeter.presentation.components.DebugPanel
import com.happypuppy.taximeter.presentation.components.DigitalDisplay
import com.happypuppy.taximeter.presentation.components.DigitalSegmentText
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
    val onDismissInitialCityPicker: () -> Unit = {},
    val onAcknowledgeDisclaimer: () -> Unit = {},
    val onOpenRatesEditor: (Int) -> Unit = {},
    val onStartTrip: () -> Unit = {},
    val onStopTrip: () -> Unit = {},
    val onResetTrip: () -> Unit = {},
    val onResumeRecoveredTrip: () -> Unit = {},
    val onFinishRecoveredTrip: () -> Unit = {},
    val onToggleKeepScreenOn: (Boolean) -> Unit = {},
    val onDismissError: () -> Unit = {},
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
    onOpenRatesEditor: (cityId: Int, isTripActive: Boolean) -> Unit = { _, _ -> },
    viewModel: TaxiMeterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isTripLocked = uiState.tripStatus == TripStatus.IN_PROGRESS ||
        uiState.tripStatus == TripStatus.RECOVERED

    TaxiMeterContent(
        state = uiState,
        actions = TaxiMeterActions(
            onCitySelected = viewModel::selectCity,
            onDismissInitialCityPicker = viewModel::dismissInitialCityPicker,
            onAcknowledgeDisclaimer = viewModel::acknowledgeDisclaimer,
            onOpenRatesEditor = { cityId -> onOpenRatesEditor(cityId, isTripLocked) },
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
            onDismissError = viewModel::clearError,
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
    var showCityPicker by rememberSaveable { mutableStateOf(false) }
    val isTripLocked = state.tripStatus == TripStatus.IN_PROGRESS ||
        state.tripStatus == TripStatus.RECOVERED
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
        state.errorMessage?.let { message ->
            ErrorBanner(message = message, onDismiss = actions.onDismissError)
        }

        if (state.tripStatus == TripStatus.RECOVERED) {
            RecoveredTripBanner(
                onResume = actions.onResumeRecoveredTrip,
                onFinish = actions.onFinishRecoveredTrip
            )
        }

        if (state.locationUnavailable) {
            LocationUnavailableBanner(onGrantPermission = actions.onGrantLocationPermission)
        }

        // City Selector + Edit Rates + Keep-screen-on toggle + About button header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CitySelectorButton(
                activeCity = state.activePricing,
                onClick = { showCityPicker = true },
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { state.activePricing?.id?.let(actions.onOpenRatesEditor) },
                enabled = state.activePricing != null,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tune),
                    contentDescription = stringResource(R.string.edit_rates_content_description),
                    tint = if (state.activePricing != null) MeterLabelWhite else MeterLabelGray
                )
            }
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

        // Main Hardware Digital Meter Chassis
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .shadow(10.dp, RoundedCornerShape(10.dp))
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(MeterBezelOuter, MeterPanelBackground, MeterBezelInner)
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
                .border(
                    width = 2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(MeterGlassBorderLight, Color(0xFF222222))
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
                .drawBehind {
                    // Four recessed Phillips-head hardware screws in the faceplate corners.
                    val inset = 12.dp.toPx()
                    val screwRadius = 4.dp.toPx()
                    val slotHalf = 2.5.dp.toPx()
                    val corners = listOf(
                        Offset(inset, inset),
                        Offset(size.width - inset, inset),
                        Offset(inset, size.height - inset),
                        Offset(size.width - inset, size.height - inset)
                    )
                    corners.forEach { center ->
                        drawCircle(color = Color.Black, radius = screwRadius + 1.dp.toPx(), center = center)
                        drawCircle(color = MeterScrewMetal, radius = screwRadius, center = center)
                        drawCircle(
                            color = MeterGlassBorderLight,
                            radius = screwRadius,
                            center = center,
                            style = Stroke(width = 0.75.dp.toPx())
                        )
                        drawLine(
                            color = MeterScrewSlot,
                            start = Offset(center.x - slotHalf, center.y - slotHalf * 0.5f),
                            end = Offset(center.x + slotHalf, center.y + slotHalf * 0.5f),
                            strokeWidth = 1.25.dp.toPx()
                        )
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Engraved faceplate legend + pilot-lamp status indicators
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.meter_faceplate_legend),
                        color = MeterLabelGray,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.6.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusIndicatorRow(
                        isHired = state.isHired,
                        rateNumber = state.currentRateNumber
                    )
                }

                // Recessed seven-segment LED display rows
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    // FARE row (amber LED)
                    MeterRow(
                        label = "FARE ${state.currency}",
                        value = state.displayFare,
                        digitFontSize = 36.sp,
                        labelFontSize = 16.sp,
                        digitColor = MeterDigitAmber,
                        dimColor = MeterDigitDim
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // EXTRAS row (amber LED)
                    MeterRow(
                        label = "EXTRAS ${state.currency}",
                        value = state.displayExtras,
                        digitFontSize = 36.sp,
                        labelFontSize = 16.sp,
                        digitColor = MeterDigitAmber,
                        dimColor = MeterDigitDim
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Engraved metallic rail divider
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        thickness = 1.5.dp,
                        color = MeterGlassBorderLight.copy(alpha = 0.65f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // TOTAL row (larger red LED)
                    MeterRow(
                        label = "TOTAL ${state.currency}",
                        value = state.displayTotal,
                        digitFontSize = 46.sp,
                        labelFontSize = 19.sp,
                        labelColor = MeterLabelWhite,
                        digitColor = MeterDigitRed,
                        dimColor = MeterDigitDimRed
                    )
                }

                // Secondary green seven-segment telemetry strip (distance / duration)
                TripInfoRow(
                    distance = state.distance,
                    duration = state.duration,
                    distanceUnit = state.activePricing?.distanceUnit ?: DistanceUnit.KM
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
            distanceUnit = state.activePricing?.distanceUnit ?: DistanceUnit.KM,
            onToggleDebugMode = actions.onToggleDebugMode,
            onCitySelected = actions.onDebugCitySelected,
            onStateChanged = actions.onDebugStateChanged,
            onSpeedChanged = actions.onDebugSpeedChanged,
            onAddDistance = actions.onDebugAddDistance
        )
    }

    if (showCityPicker || state.showInitialCityPicker) {
        CityPickerSheet(
            availableCities = state.availableCities,
            activeCityId = state.activePricing?.id,
            nearestCityId = state.nearestCityId,
            cityDistancesMeters = state.cityDistancesMeters,
            isTripLocked = isTripLocked,
            onCitySelected = { cityId ->
                actions.onCitySelected(cityId)
                showCityPicker = false
            },
            onEditCityRates = { cityId ->
                showCityPicker = false
                if (state.showInitialCityPicker) {
                    actions.onDismissInitialCityPicker()
                }
                actions.onOpenRatesEditor(cityId)
            },
            onDismiss = {
                showCityPicker = false
                if (state.showInitialCityPicker) {
                    actions.onDismissInitialCityPicker()
                }
            }
        )
    }

    if (state.showDisclaimerDialog) {
        EstimatorDisclaimerDialog(onAccept = actions.onAcknowledgeDisclaimer)
    }

    if (showAboutDialog) {
        TaxiMeterAboutDialog(
            ratesDataVersion = state.ratesDataVersion,
            ratesVerifiedOn = state.ratesVerifiedOn,
            onDismiss = { showAboutDialog = false }
        )
    }
}

@Composable
fun EstimatorDisclaimerDialog(
    onAccept: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = MeterPanelBackground,
        titleContentColor = MeterLabelWhite,
        textContentColor = MeterLabelWhite,
        title = {
            Text(
                text = stringResource(R.string.disclaimer_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.disclaimer_body),
                color = MeterLabelWhite,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MeterButtonTeal)
            ) {
                Text(
                    text = stringResource(R.string.disclaimer_accept),
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun TaxiMeterAboutDialog(
    ratesDataVersion: Int?,
    ratesVerifiedOn: String?,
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
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.about_disclaimer),
                    color = MeterLabelGray,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                if (ratesDataVersion != null && !ratesVerifiedOn.isNullOrBlank()) {
                    Text(
                        text = stringResource(
                            R.string.about_rates_dataset_format,
                            ratesDataVersion,
                            ratesVerifiedOn
                        ),
                        color = MeterDigitAmber,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center
                    )
                }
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

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MeterForHireRed.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .border(1.dp, MeterForHireRed, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            color = MeterLabelWhite,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(
                text = stringResource(R.string.error_dismiss_action),
                color = MeterLabelWhite,
                fontWeight = FontWeight.Bold
            )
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

@Composable
private fun CitySelectorButton(
    activeCity: CityRate?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(MeterPanelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, MeterLabelGray, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = activeCity?.cityName ?: stringResource(R.string.city_select_placeholder),
            color = MeterLabelWhite,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (activeCity?.isUserEdited == true) {
            CityStatusChip(
                label = stringResource(R.string.city_picker_edited_badge),
                color = MeterDigitAmber
            )
        }
    }
}

@Composable
private fun StatusIndicatorRow(
    isHired: Boolean,
    rateNumber: Int
) {
    val lampColor = if (isHired) MeterHiredGreen else MeterForHireRed

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Recessed HIRED / FOR HIRE hardware pilot lamp
        Row(
            modifier = Modifier
                .background(MeterGlassBackground, RoundedCornerShape(6.dp))
                .border(1.dp, lampColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(lampColor, lampColor.copy(alpha = 0.15f), Color.Transparent),
                                radius = size.minDimension * 1.1f
                            )
                        )
                        drawCircle(color = lampColor, radius = size.minDimension * 0.42f)
                    }
            )
            Text(
                text = if (isHired) "HIRED" else "FOR HIRE",
                color = lampColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
        }

        // Recessed Rate indicator badge with amber LED lamp
        Row(
            modifier = Modifier
                .background(MeterGlassBackground, RoundedCornerShape(6.dp))
                .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(MeterDigitAmber, MeterDigitAmber.copy(alpha = 0.15f), Color.Transparent),
                                radius = size.minDimension * 1.1f
                            )
                        )
                        drawCircle(color = MeterDigitAmber, radius = size.minDimension * 0.42f)
                    }
            )
            Text(
                text = "Rate $rateNumber",
                color = MeterDigitAmber,
                style = MaterialTheme.typography.labelLarge.tabular(),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
private fun TripInfoRow(
    distance: Double,
    duration: Long,
    distanceUnit: DistanceUnit
) {
    val distanceValue = when (distanceUnit) {
        DistanceUnit.MILE -> UnitConversions.metersToMiles(distance)
        DistanceUnit.KM -> distance / 1000.0
    }
    val unitSuffix = when (distanceUnit) {
        DistanceUnit.MILE -> "MI"
        DistanceUnit.KM -> "KM"
    }
    val formattedDuration = formatDuration(duration)
    val durationBackground = if (formattedDuration.length > 5) "8:88:88" else "88:88"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Distance in green seven-segment LED window
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "DISTANCE ($unitSuffix)",
                color = MeterPlaqueText,
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            )
            DigitalDisplay(
                value = distanceValue,
                digitCount = 3,
                decimalPlaces = 2,
                fontSize = 22.sp,
                digitColor = MeterDigitGreen,
                dimColor = MeterDigitDimGreen
            )
        }

        // Duration in green seven-segment LED window
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "DURATION",
                color = MeterPlaqueText,
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            )
            DigitalSegmentText(
                text = formattedDuration,
                backgroundPattern = durationBackground,
                fontSize = 22.sp,
                digitColor = MeterDigitGreen,
                dimColor = MeterDigitDimGreen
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
        TripStatus.IN_PROGRESS -> Triple("PRESS TO STOP", Color(0xFFFF5233), onStop)
        TripStatus.COMPLETED -> Triple("PRESS TO RESET", MeterButtonTeal, onReset)
        TripStatus.RECOVERED -> Triple("PRESS TO RESUME", MeterButtonTeal, onResume)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MeterGlassBackground, RoundedCornerShape(10.dp))
            .border(1.5.dp, MeterGlassBorderLight, RoundedCornerShape(10.dp))
            .padding(4.dp)
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor
            ),
            shape = RoundedCornerShape(7.dp)
        ) {
            Text(
                text = buttonText,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val remainingSeconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, remainingSeconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, remainingSeconds)
    }
}
