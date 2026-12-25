package com.happypuppy.taximeter.presentation.history

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterButtonTeal
import com.happypuppy.taximeter.ui.theme.MeterControlBorder
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterDigitGreen
import com.happypuppy.taximeter.ui.theme.MeterForHireRed
import com.happypuppy.taximeter.ui.theme.MeterGlassBorderLight
import com.happypuppy.taximeter.ui.theme.MeterHiredGreen
import com.happypuppy.taximeter.ui.theme.MeterLabelGray
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite
import com.happypuppy.taximeter.ui.theme.MeterPanelBackground
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import com.happypuppy.taximeter.ui.theme.isLargeFontScale
import com.happypuppy.taximeter.ui.theme.tabular
import com.happypuppy.taximeter.utils.TripSummaryFormatter

@Composable
fun TripDetailScreen(
    tripId: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TripDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentOnBack by rememberUpdatedState(onBack)
    val unknownCityLabel = stringResource(R.string.unknown_city)

    LaunchedEffect(tripId) {
        viewModel.loadTrip(tripId)
    }

    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) currentOnBack()
    }

    TripDetailContent(
        state = uiState,
        onBack = onBack,
        onShare = {
            val summary = if (uiState.cityName.isBlank() && uiState.trip != null) {
                TripSummaryFormatter.buildShareSummary(
                    trip = uiState.trip!!,
                    cityName = unknownCityLabel,
                    currencySymbol = uiState.currency,
                    distanceUnit = uiState.distanceUnit
                )
            } else {
                uiState.shareText
            }
            shareTripSummary(context, summary)
        },
        onActualPaidChange = viewModel::onActualPaidInputChange,
        onSaveActualPaid = viewModel::saveActualPaid,
        onClearActualPaid = viewModel::clearActualPaid,
        onDeleteTrip = viewModel::deleteTrip,
        onDismissError = viewModel::clearError,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailContent(
    state: TripDetailUiState,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onActualPaidChange: (String) -> Unit,
    onSaveActualPaid: () -> Unit,
    onClearActualPaid: () -> Unit,
    onDeleteTrip: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val isLargeFont = isLargeFontScale()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MeterBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.trip_detail_title),
                        color = MeterLabelWhite
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.nav_back_content_description),
                            tint = MeterLabelWhite
                        )
                    }
                },
                actions = {
                    if (state.trip != null) {
                        IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                contentDescription = stringResource(R.string.trip_detail_share_cd),
                                tint = MeterLabelWhite
                            )
                        }
                        IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.history_delete_trip_content_description),
                                tint = MeterForHireRed
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MeterPanelBackground)
            )
        }
    ) { innerPadding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MeterButtonTeal)
                }
            }

            state.notFound || state.trip == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(state.errorMessageRes ?: R.string.trip_detail_not_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeterLabelGray,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    state.errorMessageRes?.let { errorRes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MeterForHireRed.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .border(1.dp, MeterForHireRed, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(errorRes),
                                color = MeterLabelWhite,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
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

                    // Header Summary Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MeterPanelBackground, RoundedCornerShape(12.dp))
                            .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = state.cityName.ifBlank { stringResource(R.string.unknown_city) },
                            style = MaterialTheme.typography.titleLarge,
                            color = MeterLabelWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.dateTimeText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeterLabelGray
                        )
                        if (isLargeFont) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column {
                                    Text(
                                        text = state.distanceText,
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                        color = MeterDigitGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = state.durationText,
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        color = MeterDigitGreen
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.trip_detail_estimated_total_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeterLabelGray
                                    )
                                    Text(
                                        text = state.estimatedTotalText,
                                        style = MaterialTheme.typography.headlineMedium.tabular(),
                                        color = MeterDigitAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = state.distanceText,
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                        color = MeterDigitGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = state.durationText,
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        color = MeterDigitGreen
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.trip_detail_estimated_total_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeterLabelGray
                                    )
                                    Text(
                                        text = state.estimatedTotalText,
                                        style = MaterialTheme.typography.headlineMedium.tabular(),
                                        color = MeterDigitAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Fare Breakdown Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MeterPanelBackground, RoundedCornerShape(12.dp))
                            .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.trip_detail_breakdown_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MeterButtonTeal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        BreakdownRow(stringResource(R.string.trip_detail_base_fare), state.baseFareText)
                        BreakdownRow(stringResource(R.string.trip_detail_distance_fare), state.distanceFareText)
                        BreakdownRow(stringResource(R.string.trip_detail_waiting_fare), state.waitingFareText)
                        BreakdownRow(stringResource(R.string.trip_detail_surcharges_fare), state.surchargesFareText)
                        if (state.surchargesDetailLines.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                state.surchargesDetailLines.forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MeterLabelGray
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MeterGlassBorderLight)
                        BreakdownRow(
                            label = stringResource(R.string.trip_detail_estimated_total_label),
                            value = state.estimatedTotalText,
                            emphasize = true
                        )
                    }

                    // W6.4 Optional: What I actually paid
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MeterPanelBackground, RoundedCornerShape(12.dp))
                            .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.trip_detail_actual_paid_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MeterButtonTeal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (isLargeFont) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.actualPaidInput,
                                    onValueChange = onActualPaidChange,
                                    label = { Text(stringResource(R.string.trip_detail_actual_paid_label, state.currency)) },
                                    singleLine = true,
                                    isError = state.actualPaidErrorRes != null,
                                    supportingText = state.actualPaidErrorRes?.let { errRes ->
                                        { Text(stringResource(errRes)) }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = MeterLabelWhite,
                                        unfocusedTextColor = MeterLabelWhite,
                                        focusedBorderColor = MeterButtonTeal,
                                        unfocusedBorderColor = MeterControlBorder,
                                        focusedLabelColor = MeterButtonTeal,
                                        unfocusedLabelColor = MeterLabelGray
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = onSaveActualPaid,
                                        enabled = state.actualPaidErrorRes == null,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = stringResource(R.string.trip_detail_save_paid_cd),
                                            tint = if (state.actualPaidErrorRes == null) MeterHiredGreen else MeterLabelGray
                                        )
                                    }
                                    if (state.actualPaidInput.isNotEmpty() || state.trip.actualPaidAmount != null) {
                                        IconButton(
                                            onClick = onClearActualPaid,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_close),
                                                contentDescription = stringResource(R.string.trip_detail_clear_paid_cd),
                                                tint = MeterLabelGray
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = state.actualPaidInput,
                                    onValueChange = onActualPaidChange,
                                    label = { Text(stringResource(R.string.trip_detail_actual_paid_label, state.currency)) },
                                    singleLine = true,
                                    isError = state.actualPaidErrorRes != null,
                                    supportingText = state.actualPaidErrorRes?.let { errRes ->
                                        { Text(stringResource(errRes)) }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = MeterLabelWhite,
                                        unfocusedTextColor = MeterLabelWhite,
                                        focusedBorderColor = MeterButtonTeal,
                                        unfocusedBorderColor = MeterControlBorder,
                                        focusedLabelColor = MeterButtonTeal,
                                        unfocusedLabelColor = MeterLabelGray
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onSaveActualPaid,
                                    enabled = state.actualPaidErrorRes == null,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = stringResource(R.string.trip_detail_save_paid_cd),
                                        tint = if (state.actualPaidErrorRes == null) MeterHiredGreen else MeterLabelGray
                                    )
                                }
                                if (state.actualPaidInput.isNotEmpty() || state.trip.actualPaidAmount != null) {
                                    IconButton(
                                        onClick = onClearActualPaid,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = stringResource(R.string.trip_detail_clear_paid_cd),
                                            tint = MeterLabelGray
                                        )
                                    }
                                }
                            }
                        }

                        if (state.differenceText != null && state.differenceStatus != DifferenceStatus.NONE) {
                            val (statusLabel, statusColor) = when (state.differenceStatus) {
                                DifferenceStatus.ABOVE -> stringResource(
                                    R.string.trip_detail_diff_above,
                                    state.differenceText
                                ) to MeterForHireRed
                                DifferenceStatus.BELOW -> stringResource(
                                    R.string.trip_detail_diff_below,
                                    state.differenceText
                                ) to MeterHiredGreen
                                DifferenceStatus.EQUAL -> stringResource(
                                    R.string.trip_detail_diff_equal,
                                    state.differenceText
                                ) to MeterButtonTeal
                                DifferenceStatus.NONE -> "" to MeterLabelGray
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (state.savedBannerVisible) {
                            Text(
                                text = stringResource(R.string.trip_detail_actual_paid_saved),
                                style = MaterialTheme.typography.labelMedium,
                                color = MeterHiredGreen,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.trip_detail_estimate_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeterLabelGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = MeterPanelBackground,
            titleContentColor = MeterLabelWhite,
            textContentColor = MeterLabelWhite,
            title = { Text(stringResource(R.string.history_delete_trip_title)) },
            text = { Text(stringResource(R.string.history_delete_trip_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteTrip()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.history_delete_confirm), color = MeterForHireRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.history_cancel), color = MeterLabelWhite)
                }
            }
        )
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    val isLargeFont = isLargeFontScale()

    if (isLargeFont) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = if (emphasize) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = if (emphasize) MeterLabelWhite else MeterLabelGray,
                fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal
            )
            Text(
                text = value,
                style = (if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge).tabular(),
                color = if (emphasize) MeterDigitAmber else MeterLabelWhite,
                fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = if (emphasize) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = if (emphasize) MeterLabelWhite else MeterLabelGray,
                fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = (if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge).tabular(),
                color = if (emphasize) MeterDigitAmber else MeterLabelWhite,
                fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

private fun shareTripSummary(context: Context, summaryText: String) {
    if (summaryText.isBlank()) return
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, summaryText)
    }
    try {
        context.startActivity(Intent.createChooser(sendIntent, null))
    } catch (_: ActivityNotFoundException) {
        // No share target available on device; ignore safely.
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun TripDetailContentPreview() {
    TaxiMeterTheme {
        TripDetailContent(
            state = TripDetailUiState(
                isLoading = false,
                trip = TripRecord(
                    id = 1,
                    cityId = 1,
                    startTime = 1_700_000_000_000L,
                    endTime = 1_700_000_720_000L,
                    totalDistance = 3218.0,
                    totalDuration = 720L,
                    totalFare = 14.50,
                    startLatitude = 40.7,
                    startLongitude = -74.0,
                    endLatitude = null,
                    endLongitude = null,
                    baseFare = 3.00,
                    distanceFare = 7.00,
                    waitingFare = 2.00,
                    surchargesFare = 2.50,
                    surchargesDetail = "Congestion: +$2.50",
                    actualPaidAmount = 17.00
                ),
                cityName = "New York City",
                currency = "$",
                distanceUnit = DistanceUnit.MILE,
                dateTimeText = "Dec 19, 2026, 4:00 PM",
                distanceText = "2.00 mi",
                durationText = "12:00",
                baseFareText = "$3.00",
                distanceFareText = "$7.00",
                waitingFareText = "$2.00",
                surchargesFareText = "$2.50",
                surchargesDetailLines = listOf("Congestion: +$2.50"),
                estimatedTotalText = "$14.50",
                actualPaidInput = "17.00",
                differenceText = "+$2.50",
                differenceStatus = DifferenceStatus.ABOVE
            ),
            onBack = {},
            onShare = {},
            onActualPaidChange = {},
            onSaveActualPaid = {},
            onClearActualPaid = {},
            onDeleteTrip = {},
            onDismissError = {}
        )
    }
}
