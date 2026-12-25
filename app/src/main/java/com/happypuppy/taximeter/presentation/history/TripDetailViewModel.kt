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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class TripDetailUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val deleted: Boolean = false,
    val trip: TripRecord? = null,
    val cityName: String = "",
    val currency: String = "$",
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val dateTimeText: String = "",
    val distanceText: String = "",
    val durationText: String = "",
    val baseFareText: String = "",
    val distanceFareText: String = "",
    val waitingFareText: String = "",
    val surchargesFareText: String = "",
    val surchargesDetailLines: List<String> = emptyList(),
    val estimatedTotalText: String = "",
    val actualPaidInput: String = "",
    @get:StringRes val actualPaidErrorRes: Int? = null,
    val differenceText: String? = null,
    val differenceStatus: DifferenceStatus = DifferenceStatus.NONE,
    val savedBannerVisible: Boolean = false,
    val shareText: String = "",
    @get:StringRes val errorMessageRes: Int? = null
)

enum class DifferenceStatus {
    NONE,
    ABOVE,
    BELOW,
    EQUAL
}

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val cityRepository: CityRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripDetailUiState())
    val uiState: StateFlow<TripDetailUiState> = _uiState.asStateFlow()

    private var loadedTripId: Int? = null

    fun loadTrip(tripId: Int) {
        if (loadedTripId == tripId && _uiState.value.trip != null) return
        loadedTripId = tripId
        _uiState.update { it.copy(isLoading = true, notFound = false, errorMessageRes = null) }
        viewModelScope.launch {
            val trip = tripRepository.getTripById(tripId)
                .onFailure { error ->
                    loadedTripId = null
                    Log.w(TAG, "Failed to load trip id=$tripId", error)
                    _uiState.update {
                        it.copy(isLoading = false, errorMessageRes = R.string.trip_detail_error_load_failed)
                    }
                }
                .getOrNull()

            if (trip == null) {
                loadedTripId = null
                if (_uiState.value.errorMessageRes == null) {
                    _uiState.update { it.copy(isLoading = false, notFound = true) }
                }
                return@launch
            }

            val city = cityRepository.getCityById(trip.cityId).getOrNull()
            val cityName = city?.cityName.orEmpty()
            val currency = city?.currency ?: "$"
            val unit = city?.distanceUnit ?: DistanceUnit.KM

            applyTripToState(trip, cityName, currency, unit)
        }
    }

    private fun applyTripToState(
        trip: TripRecord,
        cityName: String,
        currency: String,
        unit: DistanceUnit
    ) {
        val diffPair = computeDifference(trip.actualPaidAmount, trip.totalFare, currency)
        val inputText = trip.actualPaidAmount?.let { amount ->
            val decimals = TripSummaryFormatter.decimalPlacesForCurrency(currency)
            String.format(java.util.Locale.US, "%.${decimals}f", amount)
        } ?: ""

        _uiState.update {
            it.copy(
                isLoading = false,
                notFound = false,
                trip = trip,
                cityName = cityName,
                currency = currency,
                distanceUnit = unit,
                dateTimeText = TripSummaryFormatter.formatTripDateTime(trip.startTime),
                distanceText = TripSummaryFormatter.formatDistance(trip.totalDistance, unit),
                durationText = TripSummaryFormatter.formatDurationSeconds(trip.totalDuration),
                baseFareText = TripSummaryFormatter.formatCurrencyAmount(trip.baseFare, currency),
                distanceFareText = TripSummaryFormatter.formatCurrencyAmount(trip.distanceFare, currency),
                waitingFareText = TripSummaryFormatter.formatCurrencyAmount(trip.waitingFare, currency),
                surchargesFareText = TripSummaryFormatter.formatCurrencyAmount(trip.surchargesFare, currency),
                surchargesDetailLines = trip.surchargesDetail
                    .lines()
                    .map(String::trim)
                    .filter(String::isNotEmpty),
                estimatedTotalText = TripSummaryFormatter.formatCurrencyAmount(trip.totalFare, currency),
                actualPaidInput = inputText,
                actualPaidErrorRes = null,
                differenceText = diffPair.first,
                differenceStatus = diffPair.second,
                shareText = TripSummaryFormatter.buildShareSummary(trip, cityName, currency, unit)
            )
        }
    }

    fun onActualPaidInputChange(value: String) {
        val current = _uiState.value
        val trip = current.trip ?: return
        val parsed = if (value.isBlank()) null else value.toDoubleOrNull()
        val errorRes = when {
            value.isBlank() -> null
            parsed == null || parsed.isNaN() || parsed < 0.0 -> R.string.trip_detail_error_invalid_amount
            parsed > MAX_ACTUAL_PAID -> R.string.trip_detail_error_amount_too_large
            else -> null
        }
        val diffPair = if (errorRes == null) {
            computeDifference(parsed, trip.totalFare, current.currency)
        } else {
            null to DifferenceStatus.NONE
        }
        _uiState.update {
            it.copy(
                actualPaidInput = value,
                actualPaidErrorRes = errorRes,
                differenceText = diffPair.first,
                differenceStatus = diffPair.second,
                savedBannerVisible = false
            )
        }
    }

    fun saveActualPaid() {
        val current = _uiState.value
        val trip = current.trip ?: return
        val raw = current.actualPaidInput.trim()
        val parsed = if (raw.isEmpty()) null else raw.toDoubleOrNull()
        if (raw.isNotEmpty()) {
            val errorRes = when {
                parsed == null || parsed.isNaN() || parsed < 0.0 -> R.string.trip_detail_error_invalid_amount
                parsed > MAX_ACTUAL_PAID -> R.string.trip_detail_error_amount_too_large
                else -> null
            }
            if (errorRes != null) {
                _uiState.update { it.copy(actualPaidErrorRes = errorRes) }
                return
            }
        }

        val updated = trip.copy(actualPaidAmount = parsed)
        viewModelScope.launch {
            tripRepository.updateTrip(updated)
                .onSuccess {
                    applyTripToState(updated, current.cityName, current.currency, current.distanceUnit)
                    _uiState.update { it.copy(savedBannerVisible = true) }
                }
                .onFailure { error ->
                    Log.w(TAG, "Failed to save actual paid for trip id=${trip.id}", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.trip_detail_error_save_paid_failed) }
                }
        }
    }

    fun clearActualPaid() {
        val current = _uiState.value
        val trip = current.trip ?: return
        val updated = trip.copy(actualPaidAmount = null)
        viewModelScope.launch {
            tripRepository.updateTrip(updated)
                .onSuccess {
                    applyTripToState(updated, current.cityName, current.currency, current.distanceUnit)
                }
                .onFailure { error ->
                    Log.w(TAG, "Failed to clear actual paid for trip id=${trip.id}", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.trip_detail_error_clear_paid_failed) }
                }
        }
    }

    fun deleteTrip() {
        val trip = _uiState.value.trip ?: return
        viewModelScope.launch {
            tripRepository.deleteTrip(trip)
                .onSuccess { _uiState.update { it.copy(deleted = true) } }
                .onFailure { error ->
                    Log.w(TAG, "Failed to delete trip id=${trip.id}", error)
                    _uiState.update { it.copy(errorMessageRes = R.string.trip_detail_error_delete_failed) }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessageRes = null) }
    }

    private fun computeDifference(
        actualPaid: Double?,
        estimated: Double,
        currency: String
    ): Pair<String?, DifferenceStatus> {
        if (actualPaid == null) return null to DifferenceStatus.NONE
        val diff = actualPaid - estimated
        val formatted = TripSummaryFormatter.formatDifference(actualPaid, estimated, currency)
        val status = when {
            diff > 0.004 -> DifferenceStatus.ABOVE
            diff < -0.004 -> DifferenceStatus.BELOW
            else -> DifferenceStatus.EQUAL
        }
        return formatted to status
    }

    private companion object {
        const val TAG = "TripDetailViewModel"
        const val MAX_ACTUAL_PAID = 1_000_000.0
    }
}
