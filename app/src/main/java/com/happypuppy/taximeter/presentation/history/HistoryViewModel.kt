package com.happypuppy.taximeter.presentation.history

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.TripRepository
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.utils.TripSummaryFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class TripHistoryItemUiModel(
    val id: Int,
    val cityName: String,
    val dateTimeText: String,
    val distanceText: String,
    val durationText: String,
    val estimatedFareText: String,
    val actualPaidText: String?,
    val currency: String,
    val record: TripRecord
)

@Immutable
data class HistoryTotalsUiModel(
    val tripCount: Int = 0,
    val totalFareSummary: String = "",
    val totalDurationText: String = "00:00"
)

@Immutable
data class HistoryUiState(
    val isLoading: Boolean = true,
    val trips: List<TripHistoryItemUiModel> = emptyList(),
    val totals: HistoryTotalsUiModel = HistoryTotalsUiModel(),
    val lastDeletedTrip: TripRecord? = null,
    val undoEventId: Int = 0,
    @get:StringRes val errorMessageRes: Int? = null
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val cityRepository: CityRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private var undoSequence = 0

    init {
        observeHistory()
    }

    private fun observeHistory() {
        viewModelScope.launch {
            combine(
                tripRepository.getAllTrips(),
                cityRepository.getAllCities()
            ) { trips, cities ->
                val cityById = cities.associateBy { it.id }
                val items = trips.map { trip ->
                    val city = cityById[trip.cityId]
                    val cityName = city?.cityName.orEmpty()
                    val currency = city?.currency ?: "$"
                    val unit = city?.distanceUnit ?: DistanceUnit.KM
                    TripHistoryItemUiModel(
                        id = trip.id,
                        cityName = cityName,
                        dateTimeText = TripSummaryFormatter.formatTripDateTime(trip.startTime),
                        distanceText = TripSummaryFormatter.formatDistance(trip.totalDistance, unit),
                        durationText = TripSummaryFormatter.formatDurationSeconds(trip.totalDuration),
                        estimatedFareText = TripSummaryFormatter.formatCurrencyAmount(trip.totalFare, currency),
                        actualPaidText = trip.actualPaidAmount?.let {
                            TripSummaryFormatter.formatCurrencyAmount(it, currency)
                        },
                        currency = currency,
                        record = trip
                    )
                }

                val fareByCurrency = items.groupBy { it.currency }
                    .entries
                    .sortedByDescending { it.value.size }
                    .joinToString(separator = "  |  ") { (currency, list) ->
                        val sum = list.sumOf { it.record.totalFare }
                        TripSummaryFormatter.formatCurrencyAmount(sum, currency)
                    }
                val totalDurationSeconds = trips.sumOf { it.totalDuration }

                items to HistoryTotalsUiModel(
                    tripCount = items.size,
                    totalFareSummary = fareByCurrency,
                    totalDurationText = TripSummaryFormatter.formatDurationSeconds(totalDurationSeconds)
                )
            }
                .catch { e ->
                    Log.w(TAG, "Failed to load trip history", e)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessageRes = R.string.history_error_load_failed
                        )
                    }
                }
                .collect { (items, totals) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            trips = items,
                            totals = totals
                        )
                    }
                }
        }
    }

    fun deleteTrip(trip: TripRecord) {
        viewModelScope.launch {
            tripRepository.deleteTrip(trip)
                .onSuccess {
                    undoSequence += 1
                    _uiState.update {
                        it.copy(
                            lastDeletedTrip = trip,
                            undoEventId = undoSequence
                        )
                    }
                }
                .onFailure { error ->
                    Log.w(TAG, "Failed to delete trip id=${trip.id}", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.history_error_delete_failed) }
                }
        }
    }

    fun undoLastDelete() {
        val deleted = _uiState.value.lastDeletedTrip ?: return
        _uiState.update { it.copy(lastDeletedTrip = null) }
        viewModelScope.launch {
            tripRepository.saveTrip(deleted)
                .onFailure { error ->
                    Log.w(TAG, "Failed to restore trip id=${deleted.id}", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.history_error_restore_failed) }
                }
        }
    }

    fun clearUndoCandidate() {
        _uiState.update { it.copy(lastDeletedTrip = null) }
    }

    fun deleteAllTrips() {
        viewModelScope.launch {
            tripRepository.deleteAllTrips()
                .onSuccess { _uiState.update { it.copy(lastDeletedTrip = null) } }
                .onFailure { error ->
                    Log.w(TAG, "Failed to clear trip history", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.history_error_clear_all_failed) }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessageRes = null) }
    }

    private companion object {
        const val TAG = "HistoryViewModel"
    }
}
