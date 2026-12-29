package com.happypuppy.taximeter.presentation.rates

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.data.rates.RatesDatasetSynchronizer
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.data.repository.TripRepository
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.presentation.navigation.TaxiMeterRoutes
import com.happypuppy.taximeter.utils.RateDraft
import com.happypuppy.taximeter.utils.RateValidationResult
import com.happypuppy.taximeter.utils.RateValidator
import com.happypuppy.taximeter.utils.SurchargeDraft
import com.happypuppy.taximeter.utils.UnitConversions
import com.happypuppy.taximeter.utils.formatRateNumber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject
import kotlin.math.round

data class RatesEditorUiState(
    val city: CityRate? = null,
    val isNewCity: Boolean = false,
    val draft: RateDraft = RateDraft(),
    val surcharges: List<SurchargeDraft> = emptyList(),
    val validation: RateValidationResult = RateValidationResult(),
    val hasBundledDefault: Boolean = false,
    val isSaving: Boolean = false,
    @get:StringRes val errorMessageRes: Int? = null,
    val savedSuccessfully: Boolean = false,
    val resetSuccessfully: Boolean = false,
    val deletedSuccessfully: Boolean = false
)

@HiltViewModel
class RatesEditorViewModel @Inject constructor(
    private val cityRepository: CityRepository,
    private val surchargeRepository: SurchargeRepository,
    private val tripRepository: TripRepository,
    private val ratesSynchronizer: RatesDatasetSynchronizer,
    private val clock: Clock
) : ViewModel() {

    private val _uiState = MutableStateFlow(RatesEditorUiState())
    val uiState: StateFlow<RatesEditorUiState> = _uiState.asStateFlow()

    private var nextLocalSurchargeId = 1
    private var loadedCityId: Int? = null

    fun loadCity(cityId: Int) {
        if (loadedCityId == cityId && (_uiState.value.city != null || _uiState.value.isNewCity)) {
            return
        }
        loadedCityId = cityId
        if (cityId == TaxiMeterRoutes.NEW_CITY_ID) {
            nextLocalSurchargeId = 1
            val draft = RateDraft(
                cityName = "",
                countryCode = "",
                currency = "$",
                baseFare = "",
                distanceUnit = DistanceUnit.KM,
                perDistanceRate = "",
                perMinuteWait = "",
                speedThreshold = DEFAULT_SPEED_THRESHOLD_KMH,
                minimumFare = "",
                includedInitialDistanceMeters = "0"
            )
            _uiState.value = RatesEditorUiState(
                city = null,
                isNewCity = true,
                draft = draft,
                surcharges = emptyList(),
                validation = RateValidator.validate(draft, emptyList(), requireCityIdentity = true),
                hasBundledDefault = false,
                isSaving = false,
                errorMessageRes = null,
                savedSuccessfully = false,
                resetSuccessfully = false,
                deletedSuccessfully = false
            )
            return
        }
        viewModelScope.launch {
            val cityResult = cityRepository.getCityById(cityId)
            val city = cityResult.getOrElse { error ->
                loadedCityId = null
                Log.w(TAG, "Failed to load city rates for cityId=$cityId", error)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_load_failed
                    )
                }
                return@launch
            }
            if (city == null) {
                loadedCityId = null
                _uiState.update {
                    it.copy(
                        city = null,
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_city_not_found
                    )
                }
                return@launch
            }

            val allSurcharges = surchargeRepository.getAllSurchargesForCity(cityId).first()
            nextLocalSurchargeId = 1
            val surchargeDrafts = allSurcharges.map { rule ->
                SurchargeDraft.fromRule(nextLocalSurchargeId++, rule)
            }
            val hasBundledDefault = ratesSynchronizer.hasBundledDefault(city)
            val draft = RateDraft.fromCity(city)
            val validation = RateValidator.validate(
                draft = draft,
                surcharges = surchargeDrafts,
                requireCityIdentity = !hasBundledDefault
            )

            _uiState.value = RatesEditorUiState(
                city = city,
                isNewCity = false,
                draft = draft,
                surcharges = surchargeDrafts,
                validation = validation,
                hasBundledDefault = hasBundledDefault,
                isSaving = false,
                errorMessageRes = null,
                savedSuccessfully = false,
                resetSuccessfully = false,
                deletedSuccessfully = false
            )
        }
    }

    fun onCityNameChange(value: String) {
        updateDraft { it.copy(cityName = value) }
    }

    fun onCountryCodeChange(value: String) {
        val cleaned = value.uppercase().filter { it.isLetter() }.take(MAX_COUNTRY_CODE_LENGTH)
        updateDraft { it.copy(countryCode = cleaned) }
    }

    fun onCurrencyChange(value: String) {
        updateDraft { it.copy(currency = value) }
    }

    fun onBaseFareChange(value: String) {
        updateDraft { it.copy(baseFare = value) }
    }

    fun onDistanceUnitChange(unit: DistanceUnit) {
        _uiState.update { state ->
            if (state.draft.distanceUnit == unit) return@update state
            val kmPerMile = UnitConversions.METERS_PER_MILE / 1000.0
            val city = state.city
            val currentParsed = state.draft.perDistanceRate
                .trim()
                .toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }
            val previousCityRate = city?.let {
                when (state.draft.distanceUnit) {
                    DistanceUnit.MILE -> it.perMileRate
                    DistanceUnit.KM -> it.perKmRate
                }
            }
            val targetCityRate = city?.let {
                when (unit) {
                    DistanceUnit.MILE -> it.perMileRate
                    DistanceUnit.KM -> it.perKmRate
                }
            }
            val updatedRateText = when {
                currentParsed != null && previousCityRate != null && targetCityRate != null &&
                    currentParsed == previousCityRate -> formatRateNumber(targetCityRate)
                currentParsed != null -> {
                    val converted = when (unit) {
                        DistanceUnit.MILE -> currentParsed * kmPerMile
                        DistanceUnit.KM -> currentParsed / kmPerMile
                    }
                    formatRateNumber(roundToTwoDecimals(converted))
                }
                targetCityRate != null -> formatRateNumber(targetCityRate)
                else -> state.draft.perDistanceRate
            }
            val nextDraft = state.draft.copy(
                distanceUnit = unit,
                perDistanceRate = updatedRateText
            )
            state.copy(
                draft = nextDraft,
                validation = RateValidator.validate(
                    draft = nextDraft,
                    surcharges = state.surcharges,
                    requireCityIdentity = requiresCityIdentity(state)
                ),
                errorMessageRes = null
            )
        }
    }

    fun onPerDistanceRateChange(value: String) {
        updateDraft { it.copy(perDistanceRate = value) }
    }

    fun onPerMinuteWaitChange(value: String) {
        updateDraft { it.copy(perMinuteWait = value) }
    }

    fun onSpeedThresholdChange(value: String) {
        updateDraft { it.copy(speedThreshold = value) }
    }

    fun onMinimumFareChange(value: String) {
        updateDraft { it.copy(minimumFare = value) }
    }

    fun onIncludedInitialDistanceChange(value: String) {
        updateDraft { it.copy(includedInitialDistanceMeters = value) }
    }

    fun onToggleSurchargeActive(localId: Int, active: Boolean) {
        updateSurcharges { list ->
            list.map { if (it.localId == localId) it.copy(isActive = active) else it }
        }
    }

    fun onAddSurcharge(
        name: String,
        type: SurchargeType,
        value: String,
        startTime: String = "",
        endTime: String = "",
        daysOfWeek: String = ""
    ) {
        val draft = SurchargeDraft(
            localId = nextLocalSurchargeId++,
            name = name.trim(),
            type = type,
            value = value.trim(),
            startTime = startTime.trim(),
            endTime = endTime.trim(),
            daysOfWeek = daysOfWeek.trim(),
            isActive = true
        )
        updateSurcharges { it + draft }
    }

    fun onUpdateSurcharge(updated: SurchargeDraft) {
        updateSurcharges { list ->
            list.map { if (it.localId == updated.localId) updated else it }
        }
    }

    fun onDeleteSurcharge(localId: Int) {
        updateSurcharges { list -> list.filterNot { it.localId == localId } }
    }

    fun saveChanges() {
        val current = _uiState.value
        val existingCity = current.city
        if (!current.isNewCity && existingCity == null) return
        if (current.isSaving) return

        val requireIdentity = requiresCityIdentity(current)
        val validation = RateValidator.validate(
            draft = current.draft,
            surcharges = current.surcharges,
            requireCityIdentity = requireIdentity
        )
        if (!validation.isValid) {
            _uiState.update { it.copy(validation = validation) }
            return
        }

        val baseFare = current.draft.baseFare.trim().toDouble()
        val perDistanceRate = current.draft.perDistanceRate.trim().toDouble()
        val perMinuteWait = current.draft.perMinuteWait.trim().toDouble()
        val speedThreshold = current.draft.speedThreshold.trim().toDouble()
        val minimumFare = current.draft.minimumFare.trim().toDouble()
        val includedDistance = current.draft.includedInitialDistanceMeters.trim().toDouble()

        val kmPerMile = UnitConversions.METERS_PER_MILE / 1000.0
        val (perMileRate, perKmRate) = when (current.draft.distanceUnit) {
            DistanceUnit.MILE -> perDistanceRate to roundToTwoDecimals(perDistanceRate / kmPerMile)
            DistanceUnit.KM -> roundToTwoDecimals(perDistanceRate * kmPerMile) to perDistanceRate
        }

        val now = clock.millis()
        val trimmedName = current.draft.cityName.trim()
        val normalizedCountry = current.draft.countryCode.trim().uppercase()
        val trimmedCurrency = current.draft.currency.trim()

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessageRes = null, savedSuccessfully = false) }

            if (requireIdentity) {
                val allCities = cityRepository.getAllCitiesOnce().getOrElse { error ->
                    Log.w(TAG, "Failed to verify city uniqueness", error)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessageRes = R.string.rates_error_save_failed
                        )
                    }
                    return@launch
                }
                val targetKey = RatesDatasetSynchronizer.cityKey(trimmedName, normalizedCountry)
                val hasDuplicate = allCities.any { other ->
                    other.id != existingCity?.id &&
                        RatesDatasetSynchronizer.cityKey(other.cityName, other.countryCode) == targetKey
                }
                if (hasDuplicate) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessageRes = R.string.rates_error_city_exists
                        )
                    }
                    return@launch
                }
            }

            if (current.isNewCity) {
                val newCity = CityRate(
                    id = 0,
                    cityName = trimmedName,
                    countryCode = normalizedCountry,
                    isActive = false,
                    currency = trimmedCurrency,
                    baseFare = baseFare,
                    perMileRate = perMileRate,
                    perKmRate = perKmRate,
                    perMinuteWait = perMinuteWait,
                    minimumFare = minimumFare,
                    distanceUnit = current.draft.distanceUnit,
                    speedThreshold = speedThreshold,
                    createdAt = now,
                    updatedAt = now,
                    latitude = 0.0,
                    longitude = 0.0,
                    includedInitialDistanceMeters = includedDistance,
                    isUserEdited = true,
                    sourceUrl = "",
                    verifiedOn = ""
                )
                val insertedId = cityRepository.insertCity(newCity).getOrElse { error ->
                    Log.w(TAG, "Failed to insert custom city", error)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessageRes = R.string.rates_error_save_failed
                        )
                    }
                    return@launch
                }

                val newSurcharges = buildSurchargeRules(insertedId, current.surcharges)
                val surchargesResult = surchargeRepository.replaceSurchargesForCity(
                    cityId = insertedId,
                    surcharges = newSurcharges
                )
                if (surchargesResult.isFailure) {
                    Log.w(TAG, "Failed to save surcharges for cityId=$insertedId", surchargesResult.exceptionOrNull())
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessageRes = R.string.rates_error_save_surcharges_failed
                        )
                    }
                    return@launch
                }

                cityRepository.setActiveCity(insertedId)
                val savedCity = newCity.copy(id = insertedId, isActive = true)
                _uiState.update {
                    it.copy(
                        city = savedCity,
                        isNewCity = false,
                        validation = validation,
                        isSaving = false,
                        errorMessageRes = null,
                        savedSuccessfully = true
                    )
                }
                return@launch
            }

            val city = existingCity ?: return@launch
            val updatedCity = city.copy(
                cityName = if (requireIdentity) trimmedName else city.cityName,
                countryCode = if (requireIdentity) normalizedCountry else city.countryCode,
                currency = if (requireIdentity) trimmedCurrency else city.currency,
                baseFare = baseFare,
                perMileRate = perMileRate,
                perKmRate = perKmRate,
                perMinuteWait = perMinuteWait,
                minimumFare = minimumFare,
                distanceUnit = current.draft.distanceUnit,
                speedThreshold = speedThreshold,
                includedInitialDistanceMeters = includedDistance,
                isUserEdited = true,
                updatedAt = now
            )

            val updatedSurcharges = buildSurchargeRules(city.id, current.surcharges)

            val cityUpdateResult = cityRepository.updateCity(updatedCity)
            if (cityUpdateResult.isFailure) {
                Log.w(TAG, "Failed to save city rates for cityId=${city.id}", cityUpdateResult.exceptionOrNull())
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_save_failed
                    )
                }
                return@launch
            }

            val surchargesResult = surchargeRepository.replaceSurchargesForCity(
                cityId = city.id,
                surcharges = updatedSurcharges
            )
            if (surchargesResult.isFailure) {
                Log.w(TAG, "Failed to save surcharges for cityId=${city.id}", surchargesResult.exceptionOrNull())
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_save_surcharges_failed
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    city = updatedCity,
                    validation = validation,
                    isSaving = false,
                    errorMessageRes = null,
                    savedSuccessfully = true
                )
            }
        }
    }

    fun deleteCustomCity() {
        val current = _uiState.value
        val city = current.city ?: return
        if (current.isNewCity || current.hasBundledDefault || current.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessageRes = null, deletedSuccessfully = false) }

            val tripCount = tripRepository.getTripCountForCity(city.id).getOrElse { error ->
                Log.w(TAG, "Failed to check trip count for cityId=${city.id}", error)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_delete_failed
                    )
                }
                return@launch
            }
            if (tripCount > 0) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_delete_has_trips
                    )
                }
                return@launch
            }

            if (city.isActive) {
                val fallbackCity = cityRepository.getAllCitiesOnce()
                    .getOrNull()
                    ?.firstOrNull { it.id != city.id }
                if (fallbackCity != null) {
                    cityRepository.setActiveCity(fallbackCity.id)
                }
            }

            val clearSurchargesResult = surchargeRepository.replaceSurchargesForCity(city.id, emptyList())
            if (clearSurchargesResult.isFailure) {
                Log.w(TAG, "Failed to delete surcharges for cityId=${city.id}", clearSurchargesResult.exceptionOrNull())
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_delete_failed
                    )
                }
                return@launch
            }

            val deleteResult = cityRepository.deleteCityById(city.id)
            if (deleteResult.isFailure) {
                Log.w(TAG, "Failed to delete custom cityId=${city.id}", deleteResult.exceptionOrNull())
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_delete_failed
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isSaving = false,
                    errorMessageRes = null,
                    deletedSuccessfully = true
                )
            }
        }
    }

    fun resetToDefault() {
        val current = _uiState.value
        val city = current.city ?: return
        if (current.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessageRes = null, resetSuccessfully = false) }

            val resetResult = ratesSynchronizer.resetCityToDefault(city.id)
            val restoredCity = resetResult.getOrElse { error ->
                Log.w(TAG, "Failed to reset city rates for cityId=${city.id}", error)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessageRes = R.string.rates_error_reset_failed
                    )
                }
                return@launch
            }

            val reloadedRules = surchargeRepository.getAllSurchargesForCity(restoredCity.id).first()
            nextLocalSurchargeId = 1
            val reloadedDrafts = reloadedRules.map { rule ->
                SurchargeDraft.fromRule(nextLocalSurchargeId++, rule)
            }
            val restoredDraft = RateDraft.fromCity(restoredCity)
            val validation = RateValidator.validate(restoredDraft, reloadedDrafts)

            _uiState.value = RatesEditorUiState(
                city = restoredCity,
                draft = restoredDraft,
                surcharges = reloadedDrafts,
                validation = validation,
                hasBundledDefault = ratesSynchronizer.hasBundledDefault(restoredCity),
                isSaving = false,
                errorMessageRes = null,
                savedSuccessfully = false,
                resetSuccessfully = true
            )
        }
    }

    fun clearTransientFlags() {
        _uiState.update {
            it.copy(
                savedSuccessfully = false,
                resetSuccessfully = false,
                deletedSuccessfully = false,
                errorMessageRes = null
            )
        }
    }

    private fun requiresCityIdentity(state: RatesEditorUiState): Boolean =
        state.isNewCity || (state.city != null && !state.hasBundledDefault)

    private fun buildSurchargeRules(cityId: Int, items: List<SurchargeDraft>): List<SurchargeRule> =
        items.map { item ->
            SurchargeRule(
                id = 0,
                cityId = cityId,
                name = item.name.trim(),
                type = item.type,
                value = item.value.trim().toDouble(),
                startTime = item.startTime.trim().ifEmpty { null },
                endTime = item.endTime.trim().ifEmpty { null },
                daysOfWeek = normalizeDaysOfWeek(item.daysOfWeek),
                isActive = item.isActive
            )
        }

    private fun updateDraft(transform: (RateDraft) -> RateDraft) {
        _uiState.update { state ->
            val nextDraft = transform(state.draft)
            state.copy(
                draft = nextDraft,
                validation = RateValidator.validate(
                    draft = nextDraft,
                    surcharges = state.surcharges,
                    requireCityIdentity = requiresCityIdentity(state)
                ),
                errorMessageRes = null
            )
        }
    }

    private fun updateSurcharges(transform: (List<SurchargeDraft>) -> List<SurchargeDraft>) {
        _uiState.update { state ->
            val nextSurcharges = transform(state.surcharges)
            state.copy(
                surcharges = nextSurcharges,
                validation = RateValidator.validate(
                    draft = state.draft,
                    surcharges = nextSurcharges,
                    requireCityIdentity = requiresCityIdentity(state)
                ),
                errorMessageRes = null
            )
        }
    }

    private fun normalizeDaysOfWeek(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(",")
    }

    private fun roundToTwoDecimals(value: Double): Double = round(value * 100.0) / 100.0

    private companion object {
        const val TAG = "RatesEditorViewModel"
        const val MAX_COUNTRY_CODE_LENGTH = 3
        const val DEFAULT_SPEED_THRESHOLD_KMH = "20"
    }
}
