package com.happypuppy.taximeter.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.components.CityPickerSheet
import com.happypuppy.taximeter.presentation.components.CityStatusChip
import com.happypuppy.taximeter.presentation.components.DebugPanel
import com.happypuppy.taximeter.presentation.components.DigitalDisplay
import com.happypuppy.taximeter.presentation.components.DigitalSegmentText
import com.happypuppy.taximeter.presentation.components.MeterRow
import com.happypuppy.taximeter.presentation.models.CityUiModel
import com.happypuppy.taximeter.presentation.models.toUiModel
import com.happypuppy.taximeter.presentation.navigation.TaxiMeterRoutes
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.ui.theme.*
import com.happypuppy.taximeter.utils.TripSummaryFormatter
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
    val onOpenHistory: () -> Unit = {},
    val onOpenAbout: () -> Unit = {},
    val onStartTrip: () -> Unit = {},
    val onStopTrip: () -> Unit = {},
    val onResetTrip: () -> Unit = {},
    val onResumeRecoveredTrip: () -> Unit = {},
    val onFinishRecoveredTrip: () -> Unit = {},
    val onToggleKeepScreenOn: (Boolean) -> Unit = {},
    val onToggleSoundEffects: (Boolean) -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onToggleDebugMode: (Boolean) -> Unit = {},
    val onDebugCitySelected: (Int) -> Unit = {},
    val onDebugStateChanged: (DebugTripState) -> Unit = {},
    val onDebugSpeedChanged: (Float) -> Unit = {},
    val onDebugAddDistance: (Double) -> Unit = {},
    val onGrantLocationPermission: () -> Unit = {}
) {
    override fun toString(): String = "TaxiMeterActions"
}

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
    onOpenHistory: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    viewModel: TaxiMeterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isTripLocked = uiState.tripStatus == TripStatus.IN_PROGRESS ||
        uiState.tripStatus == TripStatus.RECOVERED

    val baseActions = TaxiMeterActions(
        onCitySelected = viewModel::selectCity,
        onDismissInitialCityPicker = viewModel::dismissInitialCityPicker,
        onAcknowledgeDisclaimer = viewModel::acknowledgeDisclaimer,
        onOpenRatesEditor = { cityId -> onOpenRatesEditor(cityId, isTripLocked) },
        onOpenHistory = onOpenHistory,
        onOpenAbout = onOpenAbout,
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
        onToggleSoundEffects = viewModel::setSoundEffectsEnabled,
        onDismissError = viewModel::clearError,
        onGrantLocationPermission = onRequestLocationPermission
    )
    val actions = if (BuildConfig.DEBUG) {
        baseActions.copy(
            onToggleDebugMode = viewModel::toggleDebugOverride,
            onDebugCitySelected = viewModel::setDebugCity,
            onDebugStateChanged = viewModel::setDebugTripState,
            onDebugSpeedChanged = viewModel::setDebugSpeed,
            onDebugAddDistance = viewModel::addDebugDistance
        )
    } else {
        baseActions
    }

    TaxiMeterContent(
        state = uiState,
        actions = actions,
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
    var showCityPicker by rememberSaveable { mutableStateOf(false) }
    val activeCityUi = remember(state.activePricing) { state.activePricing?.toUiModel() }
    val isTripLocked = state.tripStatus == TripStatus.IN_PROGRESS ||
        state.tripStatus == TripStatus.RECOVERED
    val view = LocalView.current

    DisposableEffect(view, state.keepScreenOn) {
        view.keepScreenOn = state.keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    val isLargeFont = isLargeFontScale()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MeterBackground)
    ) {
        val hasTopBanner = state.errorMessageRes != null ||
            state.tripStatus == TripStatus.RECOVERED ||
            state.locationUnavailable ||
            state.isApproximateLocationOnly
        val useScrollableLayout = isLargeFont ||
            maxHeight < 640.dp ||
            (hasTopBanner && maxHeight < 780.dp) ||
            (BuildConfig.DEBUG && state.debugConfig.isDebugOverrideEnabled)

        val rootColumnModifier = if (useScrollableLayout) {
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        } else {
            Modifier
                .fillMaxSize()
                .padding(12.dp)
        }

        Column(
            modifier = rootColumnModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.errorMessageRes?.let { messageRes ->
                ErrorBanner(message = stringResource(messageRes), onDismiss = actions.onDismissError)
            }

            if (state.tripStatus == TripStatus.RECOVERED) {
                RecoveredTripBanner(
                    onResume = actions.onResumeRecoveredTrip,
                    onFinish = actions.onFinishRecoveredTrip
                )
            }

            if (state.locationUnavailable) {
                LocationUnavailableBanner(
                    permissionAction = state.locationPermissionAction,
                    isApproximateOnly = false,
                    onGrantPermission = actions.onGrantLocationPermission
                )
            } else if (state.isApproximateLocationOnly) {
                LocationUnavailableBanner(
                    permissionAction = state.locationPermissionAction,
                    isApproximateOnly = true,
                    onGrantPermission = actions.onGrantLocationPermission
                )
            }

            MeterTopHeader(
                activeCity = activeCityUi,
                soundEffectsEnabled = state.soundEffectsEnabled,
                keepScreenOn = state.keepScreenOn,
                onOpenCityPicker = { showCityPicker = true },
                onOpenRatesEditor = { activeCityUi?.id?.let(actions.onOpenRatesEditor) },
                onOpenHistory = actions.onOpenHistory,
                onToggleSoundEffects = actions.onToggleSoundEffects,
                onToggleKeepScreenOn = actions.onToggleKeepScreenOn,
                onOpenAbout = actions.onOpenAbout
            )

            // Main Hardware Digital Meter Chassis
            val chassisBaseModifier = if (useScrollableLayout) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            }

            Box(
                modifier = chassisBaseModifier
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
                val chassisContentModifier = if (useScrollableLayout) {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp)
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                }

                Column(
                    modifier = chassisContentModifier,
                    verticalArrangement = if (useScrollableLayout) {
                        Arrangement.spacedBy(12.dp)
                    } else {
                        Arrangement.SpaceBetween
                    }
                ) {
                    // Engraved faceplate legend + pilot-lamp status indicators
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.meter_faceplate_legend),
                            color = MeterPlaqueText,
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
                        modifier = if (useScrollableLayout) Modifier.fillMaxWidth() else Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        // FARE row (amber LED)
                        MeterRow(
                            label = stringResource(R.string.meter_fare_label_format, state.currency),
                            value = state.displayFare,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium,
                            digitColor = MeterDigitAmber,
                            dimColor = MeterDigitDim
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // EXTRAS row (amber LED)
                        MeterRow(
                            label = stringResource(R.string.meter_extras_label_format, state.currency),
                            value = state.displayExtras,
                            digitFontSize = 36.sp,
                            labelStyle = MaterialTheme.typography.titleMedium,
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
                            label = stringResource(R.string.meter_total_label_format, state.currency),
                            value = state.displayTotal,
                            digitFontSize = 46.sp,
                            labelStyle = MaterialTheme.typography.titleLarge,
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

            // Debug Panel (compiled and rendered in debug builds only)
            if (BuildConfig.DEBUG) {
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
        }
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
            onAddCustomCity = {
                showCityPicker = false
                if (state.showInitialCityPicker) {
                    actions.onDismissInitialCityPicker()
                }
                actions.onOpenRatesEditor(TaxiMeterRoutes.NEW_CITY_ID)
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
}

@Composable
private fun MeterTopHeader(
    activeCity: CityUiModel?,
    soundEffectsEnabled: Boolean,
    keepScreenOn: Boolean,
    onOpenCityPicker: () -> Unit,
    onOpenRatesEditor: () -> Unit,
    onOpenHistory: () -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onOpenAbout: () -> Unit
) {
    val isLargeFont = isLargeFontScale()

    @Composable
    fun HeaderActionIcons() {
        IconButton(
            onClick = onOpenRatesEditor,
            enabled = activeCity != null,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tune),
                contentDescription = stringResource(R.string.edit_rates_content_description),
                tint = if (activeCity != null) MeterLabelWhite else MeterLabelGray
            )
        }
        IconButton(
            onClick = onOpenHistory,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_history),
                contentDescription = stringResource(R.string.history_content_description),
                tint = MeterLabelWhite
            )
        }
        IconToggleButton(
            checked = soundEffectsEnabled,
            onCheckedChange = onToggleSoundEffects,
            modifier = Modifier
                .size(48.dp)
                .background(
                    color = if (soundEffectsEnabled) MeterButtonTeal.copy(alpha = 0.2f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
                .border(
                    width = if (soundEffectsEnabled) 1.dp else 0.dp,
                    color = if (soundEffectsEnabled) MeterButtonTeal else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            Icon(
                painter = painterResource(
                    if (soundEffectsEnabled) R.drawable.ic_volume_up else R.drawable.ic_volume_off
                ),
                contentDescription = stringResource(
                    if (soundEffectsEnabled) R.string.sound_effects_disable
                    else R.string.sound_effects_enable
                ),
                tint = if (soundEffectsEnabled) MeterButtonTeal else MeterLabelGray
            )
        }
        IconToggleButton(
            checked = keepScreenOn,
            onCheckedChange = onToggleKeepScreenOn,
            modifier = Modifier
                .size(48.dp)
                .background(
                    color = if (keepScreenOn) MeterButtonTeal.copy(alpha = 0.2f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
                .border(
                    width = if (keepScreenOn) 1.dp else 0.dp,
                    color = if (keepScreenOn) MeterButtonTeal else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_screen_on),
                contentDescription = stringResource(
                    if (keepScreenOn) R.string.keep_screen_on_disable
                    else R.string.keep_screen_on_enable
                ),
                tint = if (keepScreenOn) MeterButtonTeal else MeterLabelGray
            )
        }
        IconButton(
            onClick = onOpenAbout,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info_outline),
                contentDescription = stringResource(R.string.about_content_description),
                tint = MeterLabelWhite
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 5 x 48.dp action icons require 240.dp; stack below the city selector on narrow portrait
        // screens and at 2.0x font scale so the city name and EDITED chip never crowd or clip.
        val stackHeader = isLargeFont || maxWidth < 420.dp
        if (stackHeader) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CitySelectorButton(
                    activeCity = activeCity,
                    onClick = onOpenCityPicker,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderActionIcons()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CitySelectorButton(
                    activeCity = activeCity,
                    onClick = onOpenCityPicker,
                    modifier = Modifier.weight(1f)
                )
                HeaderActionIcons()
            }
        }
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
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.disclaimer_body),
                    color = MeterLabelWhite,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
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
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLargeFont = isLargeFontScale()
    val bannerModifier = modifier
        .fillMaxWidth()
        .semantics { liveRegion = LiveRegionMode.Polite }
        .background(MeterForHireRed.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
        .border(1.dp, MeterForHireRed, RoundedCornerShape(8.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp)

    if (isLargeFont) {
        Column(
            modifier = bannerModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                color = MeterLabelWhite,
                style = MaterialTheme.typography.bodyMedium
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.End)
                    .size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.error_dismiss_action),
                    tint = MeterLabelWhite
                )
            }
        }
    } else {
        Row(
            modifier = bannerModifier,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                color = MeterLabelWhite,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.error_dismiss_action),
                    tint = MeterLabelWhite
                )
            }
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
    val isLargeFont = isLargeFontScale()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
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
        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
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
                        .fillMaxWidth()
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
        } else {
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
}

/**
 * Warns that location is off-limits or approximate-only, so distance is not measured and the
 * estimate is time-only. [onGrantPermission] requests the runtime permission or opens App Settings
 * when permanently denied.
 */
@Composable
fun LocationUnavailableBanner(
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier,
    permissionAction: LocationPermissionAction = LocationPermissionAction.REQUEST_PERMISSION,
    isApproximateOnly: Boolean = false
) {
    val isLargeFont = isLargeFontScale()
    val messageRes = if (isApproximateOnly) {
        R.string.location_approximate_message
    } else {
        R.string.location_unavailable_message
    }
    val actionLabelRes = when {
        permissionAction == LocationPermissionAction.OPEN_APP_SETTINGS ->
            R.string.location_unavailable_open_settings_action
        isApproximateOnly -> R.string.location_approximate_upgrade_action
        else -> R.string.location_unavailable_grant_action
    }
    val bannerModifier = modifier
        .fillMaxWidth()
        .semantics { liveRegion = LiveRegionMode.Polite }
        .background(MeterDigitAmber.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
        .border(1.dp, MeterDigitAmber, RoundedCornerShape(8.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackVertically = isLargeFont || maxWidth < 360.dp
        if (stackVertically) {
            Column(
                modifier = bannerModifier,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(messageRes),
                    color = MeterLabelWhite,
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onGrantPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MeterDigitAmber),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(actionLabelRes),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Row(
                modifier = bannerModifier,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(messageRes),
                    color = MeterLabelWhite,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onGrantPermission,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MeterDigitAmber),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(actionLabelRes),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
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
    activeCity: CityUiModel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLargeFont = isLargeFontScale()
    val buttonModifier = modifier
        .heightIn(min = 48.dp)
        .background(MeterPanelBackground, RoundedCornerShape(8.dp))
        .border(1.dp, MeterLabelGray, RoundedCornerShape(8.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)

    if (isLargeFont) {
        Column(
            modifier = buttonModifier,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = activeCity?.cityName ?: stringResource(R.string.city_select_placeholder),
                color = MeterLabelWhite,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (activeCity?.isUserEdited == true) {
                CityStatusChip(
                    label = stringResource(R.string.city_picker_edited_badge),
                    color = MeterDigitAmber
                )
            }
        }
    } else {
        Row(
            modifier = buttonModifier,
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
}

@Composable
private fun StatusIndicatorRow(
    isHired: Boolean,
    rateNumber: Int
) {
    val lampColor = if (isHired) MeterHiredGreen else MeterForHireRed
    val statusText = stringResource(
        if (isHired) R.string.meter_status_hired else R.string.meter_status_for_hire
    )
    val rateText = stringResource(R.string.meter_rate_format, rateNumber)
    val statusCd = stringResource(R.string.meter_status_cd, statusText, rateNumber)
    val isLargeFont = isLargeFontScale()

    @Composable
    fun PilotLampBadge() {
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
                text = statusText,
                color = lampColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
        }
    }

    @Composable
    fun RateIndicatorBadge() {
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
                text = rateText,
                color = MeterDigitAmber,
                style = MaterialTheme.typography.labelLarge.tabular(),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
    }

    if (isLargeFont) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = statusCd }
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            PilotLampBadge()
            RateIndicatorBadge()
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = statusCd }
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PilotLampBadge()
            RateIndicatorBadge()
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
    val formattedDuration = remember(duration) {
        TripSummaryFormatter.formatDurationSeconds(duration / 1000L)
    }
    val durationBackground = if (formattedDuration.length > 5) "8:88:88" else "88:88"
    val formattedDistanceText = remember(distanceValue) {
        String.format(java.util.Locale.getDefault(), "%.2f", distanceValue)
    }
    val distanceCd = stringResource(R.string.meter_distance_cd, formattedDistanceText, unitSuffix)
    val durationCd = stringResource(R.string.meter_duration_cd, formattedDuration)
    val isLargeFont = isLargeFontScale()

    @Composable
    fun DistanceReadout() {
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = distanceCd },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.meter_distance_label_format, unitSuffix),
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
    }

    @Composable
    fun DurationReadout() {
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = durationCd },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.meter_duration_label),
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

    if (isLargeFont) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DistanceReadout()
            DurationReadout()
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DistanceReadout()
            DurationReadout()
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
    val (buttonTextRes, buttonColor, onClick) = when (tripStatus) {
        TripStatus.IDLE -> Triple(R.string.meter_control_start, MeterButtonTeal, onStart)
        TripStatus.IN_PROGRESS -> Triple(R.string.meter_control_stop, Color(0xFFFF5233), onStop)
        TripStatus.COMPLETED -> Triple(R.string.meter_control_reset, MeterButtonTeal, onReset)
        TripStatus.RECOVERED -> Triple(R.string.meter_control_resume, MeterButtonTeal, onResume)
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
                .heightIn(min = 60.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(7.dp)
        ) {
            Text(
                text = stringResource(buttonTextRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
    }
}
