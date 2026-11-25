package com.happypuppy.taximeter.presentation.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.TripHistory
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.domain.models.TaxiMeterUiState
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.domain.models.DebugConfig
import com.happypuppy.taximeter.domain.models.DebugTripState
import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.LocationProvider
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.utils.FareCalculator
import com.happypuppy.taximeter.utils.FareState
import com.happypuppy.taximeter.utils.LocationFilter
import com.happypuppy.taximeter.utils.hasAcceptableAccuracy
import com.happypuppy.taximeter.utils.UnitConversions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject
import kotlin.math.max

/** With no usable fix for this long (a tunnel), the last speed is dropped and treated as zero. */
const val STALE_SPEED_TIMEOUT_MS = 5_000L

@HiltViewModel
class TaxiMeterViewModel @Inject constructor(
    private val cityPricingDao: CityPricingDao,
    private val surchargeDao: SurchargeDao,
    private val tripHistoryDao: TripHistoryDao,
    private val locationProvider: LocationProvider,
    private val debugLocation: DebugLocationController,
    private val fareCalculator: FareCalculator,
    private val clock: Clock
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(TaxiMeterUiState())
    val uiState: StateFlow<TaxiMeterUiState> = _uiState.asStateFlow()
    
    private var tripStartTime: Long = 0
    /** Every real fix passes through this before it may add distance. */
    private val locationFilter = LocationFilter()
    /** First fix the filter accepted during the current trip; null until one arrives. */
    private var tripStartFix: GpsFix? = null
    /** Clock time of the last fix that gave a speed; drives the stale-speed timeout. */
    private var lastSpeedUpdateMs: Long = 0
    private var totalDistance: Double = 0.0
    private var fareState = FareState()
    private var tripJob: Job? = null

    /** City whose surcharges are currently collected; switching it cancels the previous collector. */
    private val surchargeCityId = MutableStateFlow<Int?>(null)

    // Debug-related variables
    private var debugAutoIncrementJob: Job? = null
    private var debugTotalDistance: Double = 0.0
    /** Debug counter reading already folded into [totalDistance]; rebased whenever the debug source (re)starts. */
    private var lastDebugDistance: Double = 0.0

    init {
        observeActiveCity()
        observeSurcharges()
        observeLocationUpdates()
        loadAllCities()
        initializeDebugMode()
    }

    private fun observeActiveCity() {
        viewModelScope.launch {
            cityPricingDao.getActiveCity().collect { city ->
                _uiState.update { it.copy(
                    selectedCity = city,
                    activePricing = city,
                    currency = city?.currency ?: "$"
                )}

                city?.let { surchargeCityId.value = it.id }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSurcharges() {
        viewModelScope.launch {
            surchargeCityId
                .flatMapLatest { cityId ->
                    cityId?.let { surchargeDao.getSurchargesForCity(it) } ?: flowOf(emptyList())
                }
                .collect { surcharges ->
                    _uiState.update { it.copy(surcharges = surcharges) }
                }
        }
    }
    
    private fun observeLocationUpdates() {
        viewModelScope.launch {
            locationProvider.locationUpdates.collect { location ->
                updateTripMetrics(location)
            }
        }
    }
    
    /** Stores position, distance and speed only; the once-per-second trip tick owns fare recalculation. */
    private fun updateTripMetrics(newLocation: GpsFix) {
        if (!_uiState.value.isRunning) return
        
        val debugConfig = _uiState.value.debugConfig
        
        if (debugConfig.isDebugOverrideEnabled && debugLocation.isInDebugMode()) {
            // Use debug mode data
            val debugData = debugLocation.getCurrentLocationData()

            // The debug counter is absolute and can be reset, so fold only its forward movement
            // into the trip distance. The fare, the display and the saved trip then share one value.
            totalDistance += max(0.0, debugData.distance - lastDebugDistance)
            lastDebugDistance = debugData.distance
            
            _uiState.update { state ->
                state.copy(
                    distance = totalDistance,
                    duration = clock.millis() - tripStartTime,
                    currentSpeed = debugData.speed
                )
            }
        } else {
            // Real GPS: the filter drops bad, jittery and implausible fixes before they add distance.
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
                        duration = clock.millis() - tripStartTime,
                        currentSpeed = speed ?: state.currentSpeed
                    )
                }
            }
        }
    }
    
    /** Treats the speed as zero once real GPS has gone quiet, so waiting time is billed. */
    private fun expireStaleSpeed() {
        val debugConfig = _uiState.value.debugConfig
        if (debugConfig.isDebugOverrideEnabled && debugLocation.isInDebugMode()) return
        if (clock.millis() - lastSpeedUpdateMs >= STALE_SPEED_TIMEOUT_MS) {
            _uiState.update { it.copy(currentSpeed = 0f) }
        }
    }

    private fun calculateCurrentFare() {
        val pricing = _uiState.value.activePricing ?: return
        val surcharges = _uiState.value.surcharges

        fareState = fareCalculator.advance(
            state = fareState,
            pricing = pricing,
            totalDistanceMeters = totalDistance,
            elapsedMillis = _uiState.value.duration,
            speedMetersPerSecond = _uiState.value.currentSpeed,
            surcharges = surcharges
        )
        val fareBreakdown = fareCalculator.breakdown(fareState, pricing)

        // Calculate display values for the digital meter
        val displayFare = fareBreakdown.baseFare + fareBreakdown.distanceFare + fareBreakdown.timeFare
        val displayExtras = fareBreakdown.surcharges
        val displayTotal = fareBreakdown.totalFare

        // Determine rate number based on current speed vs threshold
        val speedThresholdMs = FareCalculator.speedThresholdMetersPerSecond(pricing)
        val currentRateNumber = if (_uiState.value.currentSpeed < speedThresholdMs) 2 else 1

        _uiState.update { it.copy(
            currentFare = fareBreakdown.totalFare,
            fareBreakdown = fareBreakdown,
            displayFare = displayFare,
            displayExtras = displayExtras,
            displayTotal = displayTotal,
            currentRateNumber = currentRateNumber
        )}
    }
    
    fun startTrip() {
        tripJob?.cancel()
        tripStartTime = clock.millis()
        lastSpeedUpdateMs = tripStartTime
        totalDistance = 0.0
        lastDebugDistance = debugTotalDistance
        fareState = FareState()
        locationFilter.reset()
        tripStartFix = null

        val baseFare = _uiState.value.activePricing?.baseFare ?: 0.0
        _uiState.update { it.copy(
            isRunning = true,
            tripStatus = TripStatus.IN_PROGRESS,
            currentFare = baseFare,
            isHired = true,
            displayFare = baseFare,
            displayExtras = 0.0,
            displayTotal = baseFare
        )}
        
        startLocationUpdates()

        // Start periodic UI updates
        tripJob = viewModelScope.launch {
            while (isActive) {
                delay(1000) // Update every second
                _uiState.update { it.copy(
                    duration = clock.millis() - tripStartTime
                )}
                expireStaleSpeed()
                calculateCurrentFare()
            }
        }
    }
    
    /** Starts GPS updates and records whether they could start; the banner follows this flag. */
    private fun startLocationUpdates() {
        val started = locationProvider.startLocationUpdates()
        if (!started) {
            Log.w("TaxiMeterViewModel", "Location permission missing; trip runs on elapsed time only")
        }
        _uiState.update { it.copy(locationUnavailable = !started) }
    }

    /**
     * Called with the outcome of the runtime permission request. A grant during a trip starts the
     * updates that [startTrip] could not, so the trip begins measuring distance without a restart.
     */
    fun onLocationPermissionResult(granted: Boolean) {
        if (granted && _uiState.value.isRunning) {
            startLocationUpdates()
        } else {
            _uiState.update { it.copy(locationUnavailable = !granted) }
        }
    }

    fun stopTrip() {
        tripJob?.cancel()
        locationProvider.stopLocationUpdates()

        // Final tick so the saved fare and duration are not up to a second stale.
        _uiState.update { it.copy(duration = clock.millis() - tripStartTime) }
        expireStaleSpeed()
        calculateCurrentFare()

        _uiState.update { it.copy(
            isRunning = false,
            tripStatus = TripStatus.COMPLETED,
            isHired = false
        )}

        saveTrip()
    }
    
    fun resetTrip() {
        tripJob?.cancel()
        locationProvider.stopLocationUpdates()

        totalDistance = 0.0
        fareState = FareState()
        locationFilter.reset()
        tripStartFix = null
        tripStartTime = 0

        _uiState.update { it.copy(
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
        )}
    }
    
    private fun saveTrip() {
        viewModelScope.launch {
            val state = _uiState.value
            state.activePricing?.let { pricing ->
                tripHistoryDao.insertTrip(
                    TripHistory(
                        cityId = pricing.id,
                        startTime = tripStartTime,
                        endTime = clock.millis(),
                        totalDistance = totalDistance,
                        totalDuration = state.duration / 1000,
                        totalFare = state.currentFare,
                        // The column is non-null, so a trip with no fix at all is stored as 0.0.
                        startLatitude = tripStartFix?.latitude ?: 0.0,
                        startLongitude = tripStartFix?.longitude ?: 0.0,
                        endLatitude = locationFilter.anchorFix?.latitude,
                        endLongitude = locationFilter.anchorFix?.longitude,
                        routePolyline = null
                    )
                )
            }
        }
    }
    
    fun selectCity(cityId: Int) {
        // Pricing must stay fixed for the length of a trip, or the fare could drop.
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            cityPricingDao.setActiveCity(cityId)
        }
    }
    
    private fun loadAllCities() {
        viewModelScope.launch {
            Log.d("TaxiMeterViewModel", "Starting to load all cities...")
            cityPricingDao.getAllCities().collect { cities ->
                Log.d("TaxiMeterViewModel", "Loaded ${cities.size} cities: ${cities.map { "${it.cityName} (${it.currency})" }}")
                
                // If no cities exist, populate them manually
                if (cities.isEmpty()) {
                    Log.d("TaxiMeterViewModel", "No cities found, prepopulating database...")
                    prepopulateCities()
                } else {
                    _uiState.update { it.copy(availableCities = cities) }
                }
            }
        }
    }
    
    private suspend fun prepopulateCities() {
        val currentTime = System.currentTimeMillis()
        
        val cities = listOf(
            CityPricing(
                cityName = "New York City",
                countryCode = "US", 
                isActive = true,
                currency = "$",
                baseFare = 3.30,
                perMileRate = 2.50,
                perKmRate = 1.55,
                perMinuteWait = 0.70,
                minimumFare = 3.30,
                distanceUnit = "MILE",
                speedThreshold = 12.0,
                createdAt = currentTime,
                updatedAt = currentTime
            ),
            CityPricing(
                cityName = "San Francisco",
                countryCode = "US",
                isActive = false,
                currency = "$",
                baseFare = 3.50,
                perMileRate = 2.75,
                perKmRate = 1.71,
                perMinuteWait = 0.65,
                minimumFare = 3.50,
                distanceUnit = "MILE", 
                speedThreshold = 12.0,
                createdAt = currentTime,
                updatedAt = currentTime
            ),
            CityPricing(
                cityName = "London",
                countryCode = "UK",
                isActive = false,
                currency = "£",
                baseFare = 3.80,
                perMileRate = 0.0,
                perKmRate = 2.40,
                perMinuteWait = 0.40,
                minimumFare = 3.80,
                distanceUnit = "KM",
                speedThreshold = 10.0,
                createdAt = currentTime,
                updatedAt = currentTime
            ),
            CityPricing(
                cityName = "Tokyo",
                countryCode = "JP",
                isActive = false,
                currency = "¥",
                baseFare = 500.0,
                perMileRate = 0.0,
                perKmRate = 420.0,
                perMinuteWait = 50.0,
                minimumFare = 500.0,
                distanceUnit = "KM",
                speedThreshold = 10.0,
                createdAt = currentTime,
                updatedAt = currentTime
            )
        )
        
        cities.forEach { city ->
            Log.d("TaxiMeterViewModel", "Inserting city: ${city.cityName}")
            cityPricingDao.insertCity(city)
        }
        
        Log.d("TaxiMeterViewModel", "Prepopulation completed")
    }
    
    private fun initializeDebugMode() {
        // Set debug mode based on build configuration
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(isDebugMode = BuildConfig.DEBUG)
            )
        }
    }
    
    // Debug mode methods
    fun toggleDebugOverride(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(isDebugOverrideEnabled = enabled)
            )
        }
        debugLocation.enableDebugMode(enabled)
        
        if (enabled) {
            lastDebugDistance = debugTotalDistance
        } else {
            // Reset debug state when disabling
            // The real-GPS anchor predates the simulated stretch; the first real fix must not be
            // measured from it.
            locationFilter.reset()
            debugAutoIncrementJob?.cancel()
            debugTotalDistance = 0.0
        }
    }
    
    fun setDebugCity(cityId: Int) {
        if (_uiState.value.isRunning) return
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
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(manualState = debugState)
            )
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
        _uiState.update { state ->
            state.copy(
                debugConfig = state.debugConfig.copy(manualSpeed = speed)
            )
        }
        
        if (_uiState.value.debugConfig.manualState == DebugTripState.GOING) {
            setDebugLocationData(speed, debugTotalDistance)
        }
    }
    
    private fun setDebugLocationData(speed: Float, distance: Double) {
        val config = _uiState.value.debugConfig
        if (config.isDebugOverrideEnabled) {
            // Convert speed from config units to m/s for internal use
            val speedInMs = when (_uiState.value.activePricing?.distanceUnit) {
                "MILE" -> UnitConversions.mphToMs(speed.toDouble()).toFloat() // mph to m/s
                else -> UnitConversions.kmhToMs(speed.toDouble()).toFloat() // km/h to m/s
            }
            
            debugLocation.setDebugLocationData(speedInMs, distance)
            debugTotalDistance = distance
        }
    }
    
    private fun startDebugAutoIncrement() {
        debugAutoIncrementJob?.cancel()
        debugAutoIncrementJob = viewModelScope.launch {
            while (_uiState.value.debugConfig.manualState == DebugTripState.GOING && 
                   _uiState.value.debugConfig.autoIncrementEnabled) {
                delay(1000) // Update every second
                
                val config = _uiState.value.debugConfig
                debugTotalDistance += config.incrementDistance
                setDebugLocationData(config.manualSpeed, debugTotalDistance)
            }
        }
    }
    
    fun addDebugDistance(distance: Double) {
        debugTotalDistance += distance
        setDebugLocationData(_uiState.value.debugConfig.manualSpeed, debugTotalDistance)
    }
    
    override fun onCleared() {
        super.onCleared()
        tripJob?.cancel()
        debugAutoIncrementJob?.cancel()
        locationProvider.stopLocationUpdates()
    }
}