package com.happypuppy.taximeter.services

import android.util.Log
import androidx.annotation.StringRes
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.data.rates.RatesDatasetSynchronizer
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.data.repository.TripRepository
import com.happypuppy.taximeter.di.ApplicationScope
import com.happypuppy.taximeter.domain.models.ActiveTripState
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.LocationPermissionLevel
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripRecord
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.utils.FareCalculator
import com.happypuppy.taximeter.utils.FareState
import com.happypuppy.taximeter.utils.LocationFilter
import com.happypuppy.taximeter.utils.NearestCitySelector
import com.happypuppy.taximeter.utils.TripSummaryFormatter
import com.happypuppy.taximeter.utils.UnitConversions
import com.happypuppy.taximeter.utils.hasAcceptableAccuracy
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.round

/** With no usable fix for this long (a tunnel), the last speed is dropped and treated as zero. */
const val STALE_SPEED_TIMEOUT_MS = 5_000L

/** Persist an in-progress trip snapshot every N once-per-second ticks. */
const val SNAPSHOT_INTERVAL_TICKS = 5

/** Minimum interval between subtle fare-increment tick sounds so rapid updates never spam. */
const val FARE_TICK_COOLDOWN_MS = 2_000L

/**
 * Process-scoped holder of the active taxi trip session. Shared by the UI ViewModel and the
 * foreground tracking service so trips survive configuration changes (rotation), backgrounding,
 * and ViewModel destruction, and persist snapshots to survive process death.
 *
 * Process-death recovery policy (W3.4): on relaunch with a saved [ActiveTripState], the session
 * restores into [TripStatus.RECOVERED] with the saved fare, distance, duration, and latched
 * surcharges intact so the rider can explicitly choose to resume measuring (from a foreground tap,
 * respecting Android 14+ foreground-service rules and avoiding overnight waiting charges) or finish
 * and save the trip as recorded.
 */
@Singleton
class TripSessionManager internal constructor(
    private val cityRepository: CityRepository,
    private val surchargeRepository: SurchargeRepository,
    private val tripRepository: TripRepository,
    private val ratesSynchronizer: RatesDatasetSynchronizer,
    private val appPreferences: AppPreferences,
    private val locationProvider: LocationProvider,
    private val debugLocation: DebugLocationController,
    private val tripServiceController: TripServiceController,
    private val soundPlayer: MeterSoundPlayer,
    private val fareCalculator: FareCalculator,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val isDebugBuild: Boolean
) {
    @Inject
    constructor(
        cityRepository: CityRepository,
        surchargeRepository: SurchargeRepository,
        tripRepository: TripRepository,
        ratesSynchronizer: RatesDatasetSynchronizer,
        appPreferences: AppPreferences,
        locationProvider: LocationProvider,
        debugLocation: DebugLocationController,
        tripServiceController: TripServiceController,
        soundPlayer: MeterSoundPlayer,
        fareCalculator: FareCalculator,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope
    ) : this(
        cityRepository = cityRepository,
        surchargeRepository = surchargeRepository,
        tripRepository = tripRepository,
        ratesSynchronizer = ratesSynchronizer,
        appPreferences = appPreferences,
        locationProvider = locationProvider,
        debugLocation = debugLocation,
        tripServiceController = tripServiceController,
        soundPlayer = soundPlayer,
        fareCalculator = fareCalculator,
        clock = clock,
        scope = scope,
        isDebugBuild = BuildConfig.DEBUG
    )
    private val _uiState = MutableStateFlow(TaxiMeterUiState())
    val uiState: StateFlow<TaxiMeterUiState> = _uiState.asStateFlow()

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        recordError(R.string.session_error_unexpected, "Unexpected session error", throwable)
    }

    /** Wall-clock start of the trip, stored in [TripRecord.startTime]. */
    private var originalTripStartTimeMs: Long = 0L
    /** Wall-clock start of the currently running segment (rebased on resume after process death). */
    private var segmentStartTimeMs: Long = 0L
    /** Elapsed duration carried forward from a persisted snapshot before resuming. */
    private var elapsedBaselineMs: Long = 0L

    /** Every real fix passes through this before it may add distance. */
    private val locationFilter = LocationFilter()
    /** First fix the filter accepted during the current trip; null until one arrives. */
    private var tripStartFix: GpsFix? = null
    /** Last known coordinates from a recovered snapshot if the trip finishes before a new fix. */
    private var recoveredEndCoords: Pair<Double, Double>? = null
    /** Persisted snapshot awaiting user Resume or Finish choice in [TripStatus.RECOVERED]. */
    private var recoveredSnapshot: ActiveTripState? = null

    /** Clock time of the last fix that gave a speed; drives the stale-speed timeout. */
    private var lastSpeedUpdateMs: Long = 0L
    private var totalDistance: Double = 0.0
    private var fareState = FareState()
    private var tripJob: Job? = null
    private var ticksSinceSnapshot = 0
    private val persistenceMutex = Mutex()
    private var sessionGeneration = 0L
    /** Clock timestamp of the most recent fare-tick sound cue, for rate limiting. */
    private var lastFareTickSoundMs: Long = Long.MIN_VALUE

    /** City whose surcharges are currently collected; switching it cancels the previous collector. */
    private val surchargeCityId = MutableStateFlow<Int?>(null)
    /** Latest persisted active city from Room, restored after resetting a recovered trip. */
    private var latestDbActiveCity: CityRate? = null
    /** Most recent location permission outcome reported by the UI, if any. */
    private var lastReportedLocationPermission: Boolean? = null

    // Debug-related variables
    private var debugAutoIncrementJob: Job? = null
    private var debugTotalDistance: Double = 0.0
    /** Debug counter reading already folded into [totalDistance]; rebased whenever the debug source (re)starts. */
    private var lastDebugDistance: Double = 0.0

    init {
        initializeDebugMode()
        initializeKeepScreenOn()
        initializeSoundEffects()
        initializeRatesAndDisclaimerState()
        syncBundledRates()
        observeActiveCity()
        observeSurcharges()
        observeLocationUpdates()
        observeLocationAvailability()
        loadAllCities()
        restorePersistedTripIfPresent()
    }

    private fun initializeKeepScreenOn() {
        val enabled = appPreferences.keepScreenOn
        _uiState.update { it.copy(keepScreenOn = enabled) }
    }

    private fun initializeSoundEffects() {
        val enabled = appPreferences.soundEffectsEnabled
        soundPlayer.setEnabled(enabled)
        _uiState.update { it.copy(soundEffectsEnabled = enabled) }
    }

    private fun emitSound(event: MeterSoundEvent) {
        if (_uiState.value.soundEffectsEnabled) {
            soundPlayer.play(event)
        }
    }

    private fun toDisplayCents(amount: Double): Long = round(amount * 100.0).toLong()

    private fun updateLocationUnavailable(
        unavailable: Boolean,
        emitRestoredSound: Boolean = true
    ) {
        val previous = _uiState.value.locationUnavailable
        if (previous == unavailable) return
        _uiState.update { it.copy(locationUnavailable = unavailable) }
        if (_uiState.value.isRunning) {
            if (unavailable) {
                emitSound(MeterSoundEvent.GPS_LOST)
            } else if (emitRestoredSound) {
                emitSound(MeterSoundEvent.GPS_RESTORED)
            }
        }
    }

    private fun initializeRatesAndDisclaimerState() {
        val metadata = ratesSynchronizer.datasetMetadata()
        _uiState.update {
            it.copy(
                showDisclaimerDialog = !appPreferences.hasAcknowledgedDisclaimer,
                ratesDataVersion = metadata?.first,
                ratesVerifiedOn = metadata?.second
            )
        }
    }

    private fun syncBundledRates() {
        scope.launch(exceptionHandler) {
            ratesSynchronizer.syncIfNeeded()
                .onFailure { e ->
                    recordError(
                        R.string.session_error_load_bundled_rates,
                        "Unable to load bundled city rates.",
                        e
                    )
                }
            val metadata = ratesSynchronizer.datasetMetadata()
            if (metadata != null) {
                _uiState.update {
                    it.copy(
                        ratesDataVersion = metadata.first,
                        ratesVerifiedOn = metadata.second
                    )
                }
            }
        }
    }

    fun acknowledgeDisclaimer() {
        appPreferences.hasAcknowledgedDisclaimer = true
        _uiState.update { it.copy(showDisclaimerDialog = false) }
    }

    fun dismissInitialCityPicker() {
        appPreferences.hasSelectedInitialCity = true
        _uiState.update { it.copy(showInitialCityPicker = false) }
    }

    private fun recordError(
        @StringRes userMessageRes: Int,
        logMessage: String,
        throwable: Throwable
    ) {
        Log.w(TAG, logMessage, throwable)
        _uiState.update { it.copy(errorMessageRes = userMessageRes) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessageRes = null) }
    }

    private fun observeActiveCity() {
        scope.launch(exceptionHandler) {
            cityRepository.getActiveCity()
                .catch { e ->
                    recordError(
                        R.string.session_error_load_active_city,
                        "Unable to load active city rates.",
                        e
                    )
                }
                .collect { city ->
                    latestDbActiveCity = city
                    val status = _uiState.value.tripStatus
                    // Keep pricing locked while a trip is running or awaiting recovery choice.
                    if (status == TripStatus.IN_PROGRESS || status == TripStatus.RECOVERED) {
                        return@collect
                    }
                    _uiState.update {
                        it.copy(
                            activePricing = city,
                            currency = city?.currency ?: "$"
                        )
                    }
                    city?.let { surchargeCityId.value = it.id }
                }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSurcharges() {
        scope.launch(exceptionHandler) {
            surchargeCityId
                .flatMapLatest { cityId ->
                    cityId?.let { surchargeRepository.getSurchargesForCity(it) } ?: flowOf(emptyList())
                }
                .catch { e ->
                    recordError(
                        R.string.session_error_load_surcharges,
                        "Unable to load city surcharges.",
                        e
                    )
                }
                .collect { surcharges ->
                    _uiState.update { it.copy(surcharges = surcharges) }
                }
        }
    }

    private fun observeLocationUpdates() {
        scope.launch(exceptionHandler) {
            locationProvider.locationUpdates.collect { location ->
                updateTripMetrics(location)
            }
        }
    }

    private fun observeLocationAvailability() {
        scope.launch(exceptionHandler) {
            locationProvider.locationAvailability.collect { available ->
                val state = _uiState.value
                if (!state.isRunning) return@collect
                if (BuildConfig.DEBUG && isDebugBuild && state.debugConfig.isDebugOverrideEnabled && debugLocation.isInDebugMode()) {
                    return@collect
                }
                updateLocationUnavailable(!available)
            }
        }
    }

    private fun restorePersistedTripIfPresent() {
        scope.launch(exceptionHandler) {
            val snapshot = tripRepository.getActiveTripSnapshot()
                .onFailure { e ->
                    recordError(
                        R.string.session_error_restore_trip,
                        "Unable to restore previous trip.",
                        e
                    )
                }
                .getOrNull() ?: return@launch
            if (_uiState.value.tripStatus != TripStatus.IDLE) return@launch

            val city = cityRepository.getCityById(snapshot.cityId).getOrNull()
                ?: cityRepository.getActiveCity().catch { }.firstOrNull()
            if (city == null) {
                tripRepository.clearActiveTripSnapshot()
                return@launch
            }

            val citySurcharges = surchargeRepository.getSurchargesForCity(city.id)
                .catch { emit(emptyList()) }
                .first()
            val latchedSurcharges = citySurcharges.filter { it.id in snapshot.latchedSurchargeIds }

            fareState = FareState(
                distanceFare = snapshot.distanceFare,
                waitingFare = snapshot.waitingFare,
                lastDistanceMeters = snapshot.lastDistanceMeters,
                lastElapsedMillis = snapshot.lastElapsedMillis,
                surcharges = latchedSurcharges
            )
            originalTripStartTimeMs = snapshot.startTimeMs
            segmentStartTimeMs = snapshot.lastUpdatedMs
            elapsedBaselineMs = snapshot.elapsedMillis
            totalDistance = snapshot.totalDistanceMeters
            locationFilter.reset()
            tripStartFix = if (snapshot.startLatitude != null && snapshot.startLongitude != null) {
                GpsFix(
                    latitude = snapshot.startLatitude,
                    longitude = snapshot.startLongitude,
                    accuracyMeters = 1f,
                    timestampMs = snapshot.startTimeMs
                )
            } else {
                null
            }
            recoveredEndCoords = if (snapshot.lastLatitude != null && snapshot.lastLongitude != null) {
                snapshot.lastLatitude to snapshot.lastLongitude
            } else {
                null
            }
            recoveredSnapshot = snapshot
            surchargeCityId.value = city.id

            val breakdown = fareCalculator.breakdown(fareState, city)
            val displayFare = breakdown.baseFare + breakdown.distanceFare + breakdown.timeFare
            _uiState.update {
                it.copy(
                    activePricing = city,
                    currency = city.currency,
                    surcharges = citySurcharges,
                    isRunning = false,
                    tripStatus = TripStatus.RECOVERED,
                    currentFare = breakdown.totalFare,
                    fareBreakdown = breakdown,
                    distance = snapshot.totalDistanceMeters,
                    duration = snapshot.elapsedMillis,
                    currentSpeed = 0f,
                    displayFare = displayFare,
                    displayExtras = breakdown.surcharges,
                    displayTotal = breakdown.totalFare,
                    isHired = false,
                    currentRateNumber = 1
                )
            }
        }
    }

    private fun currentElapsedMillis(): Long =
        elapsedBaselineMs + max(0L, clock.millis() - segmentStartTimeMs)

    /** Stores position, distance and speed only; the once-per-second trip tick owns fare recalculation. */
    private fun updateTripMetrics(newLocation: GpsFix) {
        if (!_uiState.value.isRunning) return

        if (BuildConfig.DEBUG && isDebugBuild && _uiState.value.debugConfig.isDebugOverrideEnabled && debugLocation.isInDebugMode()) {
            val debugData = debugLocation.getCurrentLocationData()

            // The debug counter is absolute and can be reset, so fold only its forward movement
            // into the trip distance. The fare, the display and the saved trip then share one value.
            totalDistance += max(0.0, debugData.distance - lastDebugDistance)
            lastDebugDistance = debugData.distance

            _uiState.update { state ->
                state.copy(
                    distance = totalDistance,
                    duration = currentElapsedMillis(),
                    currentSpeed = debugData.speed
                )
            }
        } else {
            // Real GPS: the filter drops bad, jittery and implausible fixes before they add distance.
            // FusedLocationProviderClient can emit stale locationAvailability=false even while valid
            // fixes arrive (e.g. offline devices or emulators), so clear the banner on acceptable fixes.
            if (newLocation.hasAcceptableAccuracy() &&
                _uiState.value.locationUnavailable &&
                lastReportedLocationPermission != false
            ) {
                updateLocationUnavailable(false)
            }
            val previousAnchor = locationFilter.anchorFix
            val added = locationFilter.accept(newLocation)
            totalDistance += added
            if (tripStartFix == null) tripStartFix = locationFilter.anchorFix

            // Doppler speed when the fix has it, else distance over time between accepted fixes.
            // A fix with unusable accuracy says nothing about speed either.
            val speed = if (!newLocation.hasAcceptableAccuracy()) {
                null
            } else {
                newLocation.speedMps?.takeUnless { it.isNaN() || it < 0f }
                    ?: previousAnchor?.takeIf { added > 0.0 }?.let {
                        (added / ((newLocation.timestampMs - it.timestampMs) / 1000.0)).toFloat()
                    }
            }
            if (speed != null) lastSpeedUpdateMs = clock.millis()

            if (locationFilter.hasAnchor) {
                _uiState.update { state ->
                    state.copy(
                        distance = totalDistance,
                        duration = currentElapsedMillis(),
                        currentSpeed = speed ?: state.currentSpeed
                    )
                }
            }
        }
    }

    /** Treats the speed as zero once real GPS has gone quiet, so waiting time is billed. */
    private fun expireStaleSpeed() {
        if (BuildConfig.DEBUG && isDebugBuild && _uiState.value.debugConfig.isDebugOverrideEnabled && debugLocation.isInDebugMode()) return
        if (clock.millis() - lastSpeedUpdateMs >= STALE_SPEED_TIMEOUT_MS) {
            _uiState.update { it.copy(currentSpeed = 0f) }
        }
    }

    private fun calculateCurrentFare(emitSounds: Boolean = true) {
        val stateBefore = _uiState.value
        val pricing = stateBefore.activePricing ?: return
        val surcharges = stateBefore.surcharges
        val previousLatchedCount = fareState.surcharges.size
        val previousFareCents = toDisplayCents(stateBefore.displayFare)
        val previousExtrasCents = toDisplayCents(stateBefore.displayExtras)
        val previousTotalCents = toDisplayCents(stateBefore.displayTotal)

        fareState = fareCalculator.advance(
            state = fareState,
            pricing = pricing,
            totalDistanceMeters = totalDistance,
            elapsedMillis = stateBefore.duration,
            speedMetersPerSecond = stateBefore.currentSpeed,
            surcharges = surcharges
        )
        val fareBreakdown = fareCalculator.breakdown(fareState, pricing)

        val displayFare = fareBreakdown.baseFare + fareBreakdown.distanceFare + fareBreakdown.timeFare
        val displayExtras = fareBreakdown.surcharges
        val displayTotal = fareBreakdown.totalFare

        val speedThresholdMs = FareCalculator.speedThresholdMetersPerSecond(pricing)
        val currentRateNumber = if (stateBefore.currentSpeed < speedThresholdMs) 2 else 1

        _uiState.update {
            it.copy(
                currentFare = fareBreakdown.totalFare,
                fareBreakdown = fareBreakdown,
                displayFare = displayFare,
                displayExtras = displayExtras,
                displayTotal = displayTotal,
                currentRateNumber = currentRateNumber
            )
        }

        if (emitSounds && stateBefore.tripStatus == TripStatus.IN_PROGRESS) {
            val newLatchedCount = fareState.surcharges.size
            val newFareCents = toDisplayCents(displayFare)
            val newExtrasCents = toDisplayCents(displayExtras)
            val newTotalCents = toDisplayCents(displayTotal)

            val surchargeAdded =
                newLatchedCount > previousLatchedCount && newExtrasCents > previousExtrasCents
            if (surchargeAdded) {
                emitSound(MeterSoundEvent.SURCHARGE_ADDED)
            } else if (newFareCents > previousFareCents || newTotalCents > previousTotalCents) {
                val now = clock.millis()
                if (lastFareTickSoundMs == Long.MIN_VALUE || now - lastFareTickSoundMs >= FARE_TICK_COOLDOWN_MS) {
                    lastFareTickSoundMs = now
                    emitSound(MeterSoundEvent.FARE_TICK)
                }
            }
        }
    }

    private fun enqueuePersistence(
        expectedGeneration: Long? = null,
        block: suspend () -> Unit
    ) {
        scope.launch(exceptionHandler) {
            persistenceMutex.withLock {
                if (expectedGeneration != null && expectedGeneration != sessionGeneration) {
                    return@withLock
                }
                block()
            }
        }
    }

    fun startTrip() {
        val wasInProgress = _uiState.value.tripStatus == TripStatus.IN_PROGRESS
        sessionGeneration++
        tripJob?.cancel()
        recoveredSnapshot = null
        if (BuildConfig.DEBUG && isDebugBuild && !_uiState.value.debugConfig.isDebugOverrideEnabled) {
            debugAutoIncrementJob?.cancel()
        }

        val now = clock.millis()
        originalTripStartTimeMs = now
        segmentStartTimeMs = now
        elapsedBaselineMs = 0L
        lastSpeedUpdateMs = now
        lastFareTickSoundMs = Long.MIN_VALUE
        totalDistance = 0.0
        if (BuildConfig.DEBUG && isDebugBuild) {
            lastDebugDistance = debugTotalDistance
        }
        fareState = FareState()
        locationFilter.reset()
        tripStartFix = null
        recoveredEndCoords = null
        ticksSinceSnapshot = 0

        val baseFare = _uiState.value.activePricing?.baseFare ?: 0.0
        _uiState.update {
            it.copy(
                isRunning = true,
                tripStatus = TripStatus.IN_PROGRESS,
                currentFare = baseFare,
                fareBreakdown = null,
                distance = 0.0,
                duration = 0L,
                currentSpeed = 0f,
                isHired = true,
                displayFare = baseFare,
                displayExtras = 0.0,
                displayTotal = baseFare,
                currentRateNumber = 1
            )
        }
        if (!wasInProgress) {
            emitSound(MeterSoundEvent.TRIP_START)
        }

        startLocationUpdates(emitRestoredSound = false)
        tripServiceController.startTracking()
        persistCurrentSnapshot()
        launchTripTickLoop()
    }

    /**
     * Resumes a trip restored into [TripStatus.RECOVERED] after process death. Preserves the
     * original start time, accumulated fare, distance, and latched surcharges while rebasing the
     * running timer so the unmeasured dead gap is not billed as waiting time.
     */
    fun resumeRecoveredTrip() {
        if (_uiState.value.tripStatus != TripStatus.RECOVERED) return
        val snapshot = recoveredSnapshot ?: return
        sessionGeneration++
        recoveredSnapshot = null
        tripJob?.cancel()
        if (BuildConfig.DEBUG && isDebugBuild && !_uiState.value.debugConfig.isDebugOverrideEnabled) {
            debugAutoIncrementJob?.cancel()
        }

        val now = clock.millis()
        originalTripStartTimeMs = snapshot.startTimeMs
        elapsedBaselineMs = snapshot.elapsedMillis
        segmentStartTimeMs = now
        lastSpeedUpdateMs = now
        lastFareTickSoundMs = Long.MIN_VALUE
        if (BuildConfig.DEBUG && isDebugBuild) {
            lastDebugDistance = debugTotalDistance
        }
        // Reset filter so the first fix after relaunch re-anchors cleanly without a jump.
        locationFilter.reset()
        ticksSinceSnapshot = 0

        _uiState.update {
            it.copy(
                isRunning = true,
                tripStatus = TripStatus.IN_PROGRESS,
                isHired = true
            )
        }
        emitSound(MeterSoundEvent.TRIP_RESUME)

        startLocationUpdates(emitRestoredSound = false)
        tripServiceController.startTracking()
        persistCurrentSnapshot()
        launchTripTickLoop()
    }

    /**
     * Finishes a recovered trip without restarting tracking: saves the persisted snapshot totals
     * to trip history, clears the active snapshot, and transitions to [TripStatus.COMPLETED].
     */
    fun finishRecoveredTrip() {
        if (_uiState.value.tripStatus != TripStatus.RECOVERED) return
        val snapshot = recoveredSnapshot ?: return
        sessionGeneration++
        val gen = sessionGeneration
        recoveredSnapshot = null

        val state = _uiState.value
        val savedFareState = fareState
        _uiState.update {
            it.copy(
                isRunning = false,
                tripStatus = TripStatus.COMPLETED,
                isHired = false
            )
        }
        emitSound(MeterSoundEvent.TRIP_STOP)

        enqueuePersistence {
            state.activePricing?.let { pricing ->
                val breakdown = state.fareBreakdown ?: fareCalculator.breakdown(savedFareState, pricing)
                val subtotal = breakdown.baseFare + breakdown.distanceFare + breakdown.timeFare
                tripRepository.saveTrip(
                    TripRecord(
                        cityId = pricing.id,
                        startTime = snapshot.startTimeMs,
                        endTime = snapshot.lastUpdatedMs,
                        totalDistance = snapshot.totalDistanceMeters,
                        totalDuration = snapshot.elapsedMillis / 1000,
                        totalFare = state.currentFare,
                        startLatitude = snapshot.startLatitude ?: 0.0,
                        startLongitude = snapshot.startLongitude ?: 0.0,
                        endLatitude = snapshot.lastLatitude,
                        endLongitude = snapshot.lastLongitude,
                        baseFare = breakdown.baseFare,
                        distanceFare = breakdown.distanceFare,
                        waitingFare = breakdown.timeFare,
                        surchargesFare = breakdown.surcharges,
                        surchargesDetail = TripSummaryFormatter.buildSurchargesDetail(
                            surcharges = savedFareState.surcharges,
                            subtotal = subtotal,
                            currencySymbol = pricing.currency
                        )
                    )
                ).onFailure { e ->
                    recordError(
                        R.string.session_error_save_recovered_trip,
                        "Unable to save recovered trip.",
                        e
                    )
                }
            }
            if (sessionGeneration == gen) {
                tripRepository.clearActiveTripSnapshot()
                    .onFailure { e ->
                        recordError(
                            R.string.session_error_clear_snapshot,
                            "Unable to clear active trip snapshot.",
                            e
                        )
                    }
            }
        }
    }

    private fun launchTripTickLoop() {
        tripJob = scope.launch(exceptionHandler) {
            while (isActive) {
                delay(1000)
                _uiState.update { it.copy(duration = currentElapsedMillis()) }
                expireStaleSpeed()
                calculateCurrentFare()
                ticksSinceSnapshot++
                if (ticksSinceSnapshot >= SNAPSHOT_INTERVAL_TICKS) {
                    ticksSinceSnapshot = 0
                    persistCurrentSnapshot()
                }
            }
        }
    }

    private fun persistCurrentSnapshot() {
        val state = _uiState.value
        val pricing = state.activePricing ?: return
        val anchor = locationFilter.anchorFix
        val gen = sessionGeneration
        val snapshot = ActiveTripState(
            cityId = pricing.id,
            startTimeMs = originalTripStartTimeMs,
            lastUpdatedMs = clock.millis(),
            elapsedMillis = state.duration,
            totalDistanceMeters = totalDistance,
            distanceFare = fareState.distanceFare,
            waitingFare = fareState.waitingFare,
            lastDistanceMeters = fareState.lastDistanceMeters,
            lastElapsedMillis = fareState.lastElapsedMillis,
            latchedSurchargeIds = fareState.surcharges.map { it.id }.toSet(),
            startLatitude = tripStartFix?.latitude,
            startLongitude = tripStartFix?.longitude,
            lastLatitude = anchor?.latitude ?: recoveredEndCoords?.first,
            lastLongitude = anchor?.longitude ?: recoveredEndCoords?.second
        )
        enqueuePersistence(expectedGeneration = gen) {
            tripRepository.saveActiveTripSnapshot(snapshot)
                .onFailure { e ->
                    recordError(
                        R.string.session_error_save_checkpoint,
                        "Unable to save trip checkpoint.",
                        e
                    )
                }
        }
    }

    /** Starts GPS updates and records whether they could start; the banner follows this flag. */
    private fun startLocationUpdates(emitRestoredSound: Boolean = true) {
        val started = locationProvider.startLocationUpdates()
        if (!started) {
            Log.w(TAG, "Location permission missing; trip runs on elapsed time only")
        }
        updateLocationUnavailable(
            unavailable = !started,
            emitRestoredSound = emitRestoredSound
        )
    }

    /**
     * Called with the granular runtime permission level reported by the host Activity.
     * Both [LocationPermissionLevel.FINE] and [LocationPermissionLevel.COARSE_ONLY] allow location
     * updates and nearest-city resolution; [LocationPermissionLevel.COARSE_ONLY] surfaces the
     * approximate-location banner via [TaxiMeterUiState.isApproximateLocationOnly].
     */
    fun onLocationPermissionResult(
        level: LocationPermissionLevel,
        action: LocationPermissionAction = LocationPermissionAction.REQUEST_PERMISSION
    ) {
        val hasAnyLocation = level != LocationPermissionLevel.NONE
        val effectiveAction = if (level == LocationPermissionLevel.FINE) {
            LocationPermissionAction.REQUEST_PERMISSION
        } else {
            action
        }
        lastReportedLocationPermission = hasAnyLocation
        _uiState.update {
            it.copy(
                locationPermissionLevel = level,
                locationPermissionAction = effectiveAction
            )
        }
        if (hasAnyLocation && _uiState.value.isRunning && _uiState.value.locationUnavailable) {
            startLocationUpdates()
            tripServiceController.startTracking()
        } else {
            updateLocationUnavailable(!hasAnyLocation)
        }
        val status = _uiState.value.tripStatus
        if (status == TripStatus.IDLE) {
            scope.launch(exceptionHandler) {
                resolveNearestCityIfIdle(permissionOutcome = hasAnyLocation)
            }
        }
    }

    /**
     * Convenience overload kept for callers and tests reporting a binary location grant.
     */
    fun onLocationPermissionResult(granted: Boolean) {
        onLocationPermissionResult(
            level = if (granted) LocationPermissionLevel.FINE else LocationPermissionLevel.NONE
        )
    }

    fun stopTrip() {
        if (_uiState.value.tripStatus != TripStatus.IN_PROGRESS) return
        sessionGeneration++
        tripJob?.cancel()
        locationProvider.stopLocationUpdates()
        tripServiceController.stopTracking()

        // Final tick so the saved fare and duration are not up to a second stale.
        _uiState.update { it.copy(duration = currentElapsedMillis()) }
        expireStaleSpeed()
        calculateCurrentFare(emitSounds = false)

        _uiState.update {
            it.copy(
                isRunning = false,
                tripStatus = TripStatus.COMPLETED,
                isHired = false
            )
        }
        emitSound(MeterSoundEvent.TRIP_STOP)

        saveTripAndClearSnapshot()
    }

    fun resetTrip() {
        val wasNotIdle = _uiState.value.tripStatus != TripStatus.IDLE
        sessionGeneration++
        val gen = sessionGeneration
        tripJob?.cancel()
        locationProvider.stopLocationUpdates()
        tripServiceController.stopTracking()

        recoveredSnapshot = null
        totalDistance = 0.0
        fareState = FareState()
        locationFilter.reset()
        tripStartFix = null
        recoveredEndCoords = null
        originalTripStartTimeMs = 0L
        segmentStartTimeMs = 0L
        elapsedBaselineMs = 0L
        lastFareTickSoundMs = Long.MIN_VALUE
        ticksSinceSnapshot = 0

        val restoredCity = latestDbActiveCity
        _uiState.update {
            it.copy(
                activePricing = restoredCity ?: it.activePricing,
                currency = restoredCity?.currency ?: it.currency,
                isRunning = false,
                tripStatus = TripStatus.IDLE,
                currentFare = 0.0,
                distance = 0.0,
                duration = 0L,
                currentSpeed = 0f,
                fareBreakdown = null,
                isHired = false,
                displayFare = 0.0,
                displayExtras = 0.0,
                displayTotal = 0.0,
                currentRateNumber = 1
            )
        }
        restoredCity?.let { surchargeCityId.value = it.id }
        if (wasNotIdle) {
            emitSound(MeterSoundEvent.TRIP_RESET)
        }

        enqueuePersistence(expectedGeneration = gen) {
            tripRepository.clearActiveTripSnapshot()
                .onFailure { e ->
                    recordError(
                        R.string.session_error_clear_snapshot,
                        "Unable to clear active trip snapshot.",
                        e
                    )
                }
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        appPreferences.keepScreenOn = enabled
        _uiState.update { it.copy(keepScreenOn = enabled) }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        appPreferences.soundEffectsEnabled = enabled
        soundPlayer.setEnabled(enabled)
        _uiState.update { it.copy(soundEffectsEnabled = enabled) }
    }

    private fun saveTripAndClearSnapshot() {
        val state = _uiState.value
        val endLat = locationFilter.anchorFix?.latitude ?: recoveredEndCoords?.first
        val endLon = locationFilter.anchorFix?.longitude ?: recoveredEndCoords?.second
        val startTime = originalTripStartTimeMs
        val endTime = clock.millis()
        val distanceMeters = totalDistance
        val startLat = tripStartFix?.latitude ?: 0.0
        val startLon = tripStartFix?.longitude ?: 0.0
        val savedFareState = fareState
        val gen = sessionGeneration

        enqueuePersistence {
            state.activePricing?.let { pricing ->
                val breakdown = state.fareBreakdown ?: fareCalculator.breakdown(savedFareState, pricing)
                val subtotal = breakdown.baseFare + breakdown.distanceFare + breakdown.timeFare
                tripRepository.saveTrip(
                    TripRecord(
                        cityId = pricing.id,
                        startTime = startTime,
                        endTime = endTime,
                        totalDistance = distanceMeters,
                        totalDuration = state.duration / 1000,
                        totalFare = state.currentFare,
                        // The column is non-null, so a trip with no fix at all is stored as 0.0.
                        startLatitude = startLat,
                        startLongitude = startLon,
                        endLatitude = endLat,
                        endLongitude = endLon,
                        baseFare = breakdown.baseFare,
                        distanceFare = breakdown.distanceFare,
                        waitingFare = breakdown.timeFare,
                        surchargesFare = breakdown.surcharges,
                        surchargesDetail = TripSummaryFormatter.buildSurchargesDetail(
                            surcharges = savedFareState.surcharges,
                            subtotal = subtotal,
                            currencySymbol = pricing.currency
                        )
                    )
                ).onFailure { e ->
                    recordError(
                        R.string.session_error_save_trip,
                        "Unable to save trip history.",
                        e
                    )
                }
            }
            if (sessionGeneration == gen) {
                tripRepository.clearActiveTripSnapshot()
                    .onFailure { e ->
                        recordError(
                            R.string.session_error_clear_snapshot,
                            "Unable to clear active trip snapshot.",
                            e
                        )
                    }
            }
        }
    }

    fun selectCity(cityId: Int) {
        // Pricing must stay fixed while a trip is running or awaiting recovery choice.
        val status = _uiState.value.tripStatus
        if (status == TripStatus.IN_PROGRESS || status == TripStatus.RECOVERED) return
        val previousCityId = _uiState.value.activePricing?.id
        val shouldPlaySwitchSound = status == TripStatus.IDLE &&
            previousCityId != null &&
            previousCityId != cityId
        appPreferences.hasSelectedInitialCity = true
        _uiState.update { it.copy(showInitialCityPicker = false) }
        scope.launch(exceptionHandler) {
            cityRepository.setActiveCity(cityId)
                .onSuccess {
                    if (shouldPlaySwitchSound) {
                        emitSound(MeterSoundEvent.CITY_SWITCH)
                    }
                }
                .onFailure { e ->
                    recordError(
                        R.string.session_error_switch_city,
                        "Unable to switch active city.",
                        e
                    )
                }
        }
    }

    private fun loadAllCities() {
        scope.launch(exceptionHandler) {
            cityRepository.getAllCities()
                .catch { e ->
                    recordError(
                        R.string.session_error_load_cities,
                        "Unable to load city list.",
                        e
                    )
                }
                .collect { cities ->
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Loaded ${cities.size} cities")
                    }
                    _uiState.update { it.copy(availableCities = cities) }
                    if (cities.isNotEmpty() && _uiState.value.tripStatus == TripStatus.IDLE) {
                        resolveNearestCityIfIdle(permissionOutcome = lastReportedLocationPermission)
                    }
                }
        }
    }

    /**
     * Updates city proximity metadata for the picker and, on first launch only, auto-selects
     * the nearest covered city (or opens the city picker if outside coverage / location denied).
     * Never changes the active city while a trip is running or awaiting recovery.
     */
    private suspend fun resolveNearestCityIfIdle(permissionOutcome: Boolean?) {
        val status = _uiState.value.tripStatus
        if (status == TripStatus.IN_PROGRESS || status == TripStatus.RECOVERED) return
        val cities = _uiState.value.availableCities
        if (cities.isEmpty()) return

        val fix = if (permissionOutcome == false) null else locationProvider.getLastKnownLocation()
        val distances = fix?.let {
            NearestCitySelector.distancesByCityId(it.latitude, it.longitude, cities)
        } ?: emptyMap()
        val nearest = fix?.let {
            NearestCitySelector.findNearestCity(it.latitude, it.longitude, cities)
        }

        _uiState.update {
            it.copy(
                nearestCityId = nearest?.city?.id,
                cityDistancesMeters = distances
            )
        }

        if (appPreferences.hasSelectedInitialCity) return

        // Re-check trip status after the suspending location read so a trip started mid-read wins.
        val statusAfterRead = _uiState.value.tripStatus
        if (statusAfterRead == TripStatus.IN_PROGRESS || statusAfterRead == TripStatus.RECOVERED) return

        if (nearest != null) {
            cityRepository.setActiveCity(nearest.city.id)
                .onSuccess {
                    appPreferences.hasSelectedInitialCity = true
                    _uiState.update { it.copy(showInitialCityPicker = false) }
                }
                .onFailure { e ->
                    recordError(
                        R.string.session_error_select_nearest_city,
                        "Unable to select nearest city.",
                        e
                    )
                }
        } else if (permissionOutcome != null) {
            _uiState.update { it.copy(showInitialCityPicker = true) }
        }
    }

    private fun initializeDebugMode() {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(isDebugMode = true)
            )
        }
    }

    // Debug mode methods
    fun toggleDebugOverride(enabled: Boolean) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(isDebugOverrideEnabled = enabled)
            )
        }
        debugLocation.enableDebugMode(enabled)

        if (enabled) {
            lastDebugDistance = debugTotalDistance
        } else {
            // The real-GPS anchor predates the simulated stretch; the first real fix must not be
            // measured from it.
            locationFilter.reset()
            debugAutoIncrementJob?.cancel()
            debugTotalDistance = 0.0
            if (_uiState.value.isRunning) {
                // Enabling debug stopped real GPS updates; restart them so a live trip continues.
                startLocationUpdates()
            }
        }
    }

    fun setDebugCity(cityId: Int) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        val status = _uiState.value.tripStatus
        if (status == TripStatus.IN_PROGRESS || status == TripStatus.RECOVERED) return
        val city = _uiState.value.availableCities.find { it.id == cityId }
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(manualCityId = cityId),
                activePricing = city,
                currency = city?.currency ?: "$"
            )
        }
        city?.let { surchargeCityId.value = it.id }
    }

    fun setDebugTripState(debugState: DebugTripState) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(manualState = debugState)
            )
        }

        if (!_uiState.value.debugConfig.isDebugOverrideEnabled) {
            debugAutoIncrementJob?.cancel()
            return
        }

        when (debugState) {
            DebugTripState.IDLE -> {
                debugAutoIncrementJob?.cancel()
                setDebugLocationData(0f, 0.0)
            }
            DebugTripState.WAITING -> {
                debugAutoIncrementJob?.cancel()
                setDebugLocationData(0f, debugTotalDistance)
            }
            DebugTripState.GOING -> {
                val speed = _uiState.value.debugConfig.manualSpeed
                setDebugLocationData(speed, debugTotalDistance)
                startDebugAutoIncrement()
            }
        }
    }

    fun setDebugSpeed(speed: Float) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(manualSpeed = speed)
            )
        }

        if (_uiState.value.debugConfig.isDebugOverrideEnabled &&
            _uiState.value.debugConfig.manualState == DebugTripState.GOING
        ) {
            setDebugLocationData(speed, debugTotalDistance)
        }
    }

    private fun setDebugLocationData(speed: Float, distance: Double) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        val config = _uiState.value.debugConfig
        if (config.isDebugOverrideEnabled) {
            val speedInMs = when (_uiState.value.activePricing?.distanceUnit ?: DistanceUnit.KM) {
                DistanceUnit.MILE -> UnitConversions.mphToMs(speed.toDouble()).toFloat()
                DistanceUnit.KM -> UnitConversions.kmhToMs(speed.toDouble()).toFloat()
            }

            debugLocation.setDebugLocationData(speedInMs, distance)
            debugTotalDistance = distance
        }
    }

    private fun startDebugAutoIncrement() {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        debugAutoIncrementJob?.cancel()
        if (!_uiState.value.debugConfig.isDebugOverrideEnabled) return
        debugAutoIncrementJob = scope.launch(exceptionHandler) {
            while (_uiState.value.debugConfig.isDebugOverrideEnabled &&
                _uiState.value.debugConfig.manualState == DebugTripState.GOING &&
                _uiState.value.debugConfig.autoIncrementEnabled
            ) {
                delay(1000)

                val config = _uiState.value.debugConfig
                if (!config.isDebugOverrideEnabled) break
                debugTotalDistance += config.incrementDistance
                setDebugLocationData(config.manualSpeed, debugTotalDistance)
            }
        }
    }

    fun addDebugDistance(distance: Double) {
        if (!BuildConfig.DEBUG || !isDebugBuild) return
        if (!_uiState.value.debugConfig.isDebugOverrideEnabled) return
        debugTotalDistance += distance
        setDebugLocationData(_uiState.value.debugConfig.manualSpeed, debugTotalDistance)
    }

    private companion object {
        const val TAG = "TripSessionManager"
    }
}
