package com.happypuppy.taximeter.presentation.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterButtonTeal
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterDigitGreen
import com.happypuppy.taximeter.ui.theme.MeterForHireRed
import com.happypuppy.taximeter.ui.theme.MeterGlassBorderLight
import com.happypuppy.taximeter.ui.theme.MeterLabelGray
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite
import com.happypuppy.taximeter.ui.theme.MeterPanelBackground
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import com.happypuppy.taximeter.ui.theme.isLargeFontScale
import com.happypuppy.taximeter.ui.theme.tabular

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onTripClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val tripDeletedMessage = stringResource(R.string.history_trip_deleted)
    val undoLabel = stringResource(R.string.history_undo_action)

    LaunchedEffect(uiState.undoEventId) {
        if (uiState.undoEventId > 0 && uiState.lastDeletedTrip != null) {
            val result = snackbarHostState.showSnackbar(
                message = tripDeletedMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastDelete()
            } else {
                viewModel.clearUndoCandidate()
            }
        }
    }

    HistoryContent(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onTripClick = onTripClick,
        onDeleteTrip = viewModel::deleteTrip,
        onDeleteAllTrips = viewModel::deleteAllTrips,
        onDismissError = viewModel::clearError,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryContent(
    state: HistoryUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onTripClick: (Int) -> Unit,
    onDeleteTrip: (TripRecord) -> Unit,
    onDeleteAllTrips: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MeterBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.history_title),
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
                    if (state.trips.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClearAll = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.history_clear_all_content_description),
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

            state.trips.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    state.errorMessageRes?.let { errorRes ->
                        HistoryErrorBanner(
                            message = stringResource(errorRes),
                            onDismiss = onDismissError,
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = null,
                            tint = MeterLabelGray,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MeterLabelWhite,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        Text(
                            text = stringResource(R.string.history_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeterLabelGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    state.errorMessageRes?.let { errorRes ->
                        item(key = "error") {
                            HistoryErrorBanner(
                                message = stringResource(errorRes),
                                onDismiss = onDismissError
                            )
                        }
                    }

                    item(key = "summary") {
                        HistoryTotalsCard(totals = state.totals)
                    }

                    items(items = state.trips, key = { it.id }) { item ->
                        TripHistoryCard(
                            item = item,
                            onClick = { onTripClick(item.id) },
                            onDelete = { onDeleteTrip(item.record) }
                        )
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = MeterPanelBackground,
            titleContentColor = MeterLabelWhite,
            textContentColor = MeterLabelWhite,
            title = { Text(stringResource(R.string.history_clear_all_title)) },
            text = { Text(stringResource(R.string.history_clear_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onDeleteAllTrips()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.history_delete_confirm), color = MeterForHireRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmClearAll = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.history_cancel), color = MeterLabelWhite)
                }
            }
        )
    }
}

@Composable
private fun HistoryErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MeterForHireRed.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .border(1.dp, MeterForHireRed, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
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

@Composable
private fun HistoryTotalsCard(totals: HistoryTotalsUiModel) {
    val isLargeFont = isLargeFontScale()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MeterPanelBackground, RoundedCornerShape(10.dp))
            .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.history_totals_header),
            style = MaterialTheme.typography.labelSmall,
            color = MeterLabelGray,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        if (isLargeFont) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = pluralStringResource(R.plurals.history_total_trips, totals.tripCount, totals.tripCount),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MeterLabelWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.history_total_time_format, totals.totalDurationText),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MeterDigitGreen
                )
                Text(
                    text = totals.totalFareSummary,
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MeterDigitAmber,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = pluralStringResource(R.plurals.history_total_trips, totals.tripCount, totals.tripCount),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MeterLabelWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.history_total_time_format, totals.totalDurationText),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MeterDigitGreen
                    )
                }
                Text(
                    text = totals.totalFareSummary,
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MeterDigitAmber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun TripHistoryCard(
    item: TripHistoryItemUiModel,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val displayCityName = item.cityName.ifBlank { stringResource(R.string.unknown_city) }
    val distanceDurationText = stringResource(
        R.string.history_distance_duration_format,
        item.distanceText,
        item.durationText
    )
    val isLargeFont = isLargeFontScale()
    val cardBaseModifier = Modifier
        .fillMaxWidth()
        .background(MeterPanelBackground, RoundedCornerShape(10.dp))
        .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(10.dp))
        .clickable(role = Role.Button, onClick = onClick)

    if (isLargeFont) {
        Column(
            modifier = cardBaseModifier.padding(start = 14.dp, top = 10.dp, bottom = 12.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = displayCityName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MeterLabelWhite,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp)
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.history_delete_trip_content_description),
                        tint = MeterLabelGray
                    )
                }
            }
            Text(
                text = item.dateTimeText,
                style = MaterialTheme.typography.bodySmall,
                color = MeterLabelGray,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = distanceDurationText,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MeterDigitGreen,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.estimatedFareText,
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MeterDigitAmber,
                    fontWeight = FontWeight.Bold
                )
                if (item.actualPaidText != null) {
                    Text(
                        text = stringResource(R.string.history_paid_badge_format, item.actualPaidText),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MeterButtonTeal
                    )
                } else {
                    Text(
                        text = stringResource(R.string.history_estimate_tag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeterLabelGray
                    )
                }
            }
        }
    } else {
        Row(
            modifier = cardBaseModifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = displayCityName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MeterLabelWhite,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.dateTimeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MeterLabelGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = distanceDurationText,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MeterDigitGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.estimatedFareText,
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MeterDigitAmber,
                    fontWeight = FontWeight.Bold
                )
                if (item.actualPaidText != null) {
                    Text(
                        text = stringResource(R.string.history_paid_badge_format, item.actualPaidText),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MeterButtonTeal
                    )
                } else {
                    Text(
                        text = stringResource(R.string.history_estimate_tag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeterLabelGray
                    )
                }
            }

            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.history_delete_trip_content_description),
                    tint = MeterLabelGray
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun HistoryContentPreview() {
    TaxiMeterTheme {
        HistoryContent(
            state = HistoryUiState(
                isLoading = false,
                totals = HistoryTotalsUiModel(
                    tripCount = 2,
                    totalFareSummary = "$33.25",
                    totalDurationText = "24:10"
                ),
                trips = listOf(
                    TripHistoryItemUiModel(
                        id = 1,
                        cityName = "New York City",
                        dateTimeText = "Dec 19, 2026, 4:00 PM",
                        distanceText = "2.40 mi",
                        durationText = "12:05",
                        estimatedFareText = "$14.50",
                        actualPaidText = "$17.00",
                        currency = "$",
                        record = TripRecord(
                            id = 1,
                            cityId = 1,
                            startTime = 1000L,
                            endTime = 2000L,
                            totalDistance = 3862.0,
                            totalDuration = 725L,
                            totalFare = 14.50,
                            startLatitude = 0.0,
                            startLongitude = 0.0,
                            endLatitude = null,
                            endLongitude = null
                        )
                    ),
                    TripHistoryItemUiModel(
                        id = 2,
                        cityName = "Chicago",
                        dateTimeText = "Dec 18, 2026, 9:15 AM",
                        distanceText = "3.10 mi",
                        durationText = "12:05",
                        estimatedFareText = "$18.75",
                        actualPaidText = null,
                        currency = "$",
                        record = TripRecord(
                            id = 2,
                            cityId = 2,
                            startTime = 1000L,
                            endTime = 2000L,
                            totalDistance = 4988.0,
                            totalDuration = 725L,
                            totalFare = 18.75,
                            startLatitude = 0.0,
                            startLongitude = 0.0,
                            endLatitude = null,
                            endLongitude = null
                        )
                    )
                )
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onTripClick = {},
            onDeleteTrip = {},
            onDeleteAllTrips = {},
            onDismissError = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun HistoryEmptyPreview() {
    TaxiMeterTheme {
        HistoryContent(
            state = HistoryUiState(isLoading = false, trips = emptyList()),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onTripClick = {},
            onDeleteTrip = {},
            onDeleteAllTrips = {},
            onDismissError = {}
        )
    }
}
