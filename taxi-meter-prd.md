# Product Requirements Document

## Android Taxi Meter Application - Jetpack Compose

### Document Information

- **Version**: 1.0
- **Date**: August 9, 2025
- **Target Platform**: Android (Jetpack Compose)
- **Target Consumer**: Claude Code (LLM Agentic Coding Tool)

---

## 1. Executive Summary

### Project Overview

Develop a fully functional Android taxi meter application using Jetpack Compose that accurately calculates and displays taxi fares based on real-time distance tracking and elapsed time. The application will utilize Google Maps API for location services and maintain a local SQLite database (via Room) for storing city-specific pricing structures.

### Key Objectives

- Create a professional taxi meter interface with real-time fare calculation
- Implement accurate distance and time tracking using Google Maps API
- Support multiple city pricing structures stored in a local database
- Provide a user-friendly experience matching commercial taxi meter standards

---

## 2. Technical Architecture

### Technology Stack

- **UI Framework**: Jetpack Compose
- **Architecture Pattern**: MVVM (Model-View-ViewModel)
- **Database**: Room (SQLite abstraction)
- **Location Services**: Google Maps API, Google Play Services Location API
- **Dependency Injection**: Hilt
- **Async Operations**: Kotlin Coroutines and Flow
- **Build System**: Gradle with Kotlin DSL

### Minimum Requirements

- **Min SDK**: 24 (Android 7.0)
- **Target SDK**: 35 (Latest stable)
- **Compile SDK**: 35

---

## 3. Core Features

### 3.1 Fare Display Screen

**Primary UI Component** - The main meter display showing:

- Current fare amount (large, prominent display)
- Distance traveled
- Trip duration
- Current rate being applied (base, distance, or waiting)
- Selected city/region
- Trip status indicator

### 3.2 Location and Distance Tracking

**Google Maps Integration**:

- Real-time GPS location tracking
- Distance calculation between points
- Speed detection for rate switching
- Route visualization on map (optional enhancement)

### 3.3 Fare Calculation Engine

**Core Business Logic**:

- Base fare (flag drop) application
- Distance-based fare increments
- Time-based fare (waiting/slow traffic)
- Hybrid calculation (whichever triggers first - time or distance)
- Surge pricing support
- Additional charges (tolls, extras, surcharges)

### 3.4 Database Management

**Room Database Structure**:

- City/region pricing profiles
- Fare components storage
- Trip history (optional)
- Settings persistence

---

## 4. Database Schema

### 4.1 Tables

#### CityPricing Table

```kotlin
@Entity(tableName = "city_pricing")
data class CityPricing(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityName: String,
    val countryCode: String,
    val isActive: Boolean = false,
    val currency: String,
    val baseFare: Double,              // Initial flag drop charge
    val perMileRate: Double,           // Cost per mile
    val perKmRate: Double,             // Cost per kilometer
    val perMinuteWait: Double,         // Waiting time rate
    val minimumFare: Double,           // Minimum fare amount
    val distanceUnit: String,          // "MILE" or "KM"
    val speedThreshold: Double,        // Speed below which waiting rate applies (mph/kph)
    val createdAt: Long,
    val updatedAt: Long
)
```

#### Surcharges Table

```kotlin
@Entity(
    tableName = "surcharges",
    foreignKeys = [ForeignKey(
        entity = CityPricing::class,
        parentColumns = ["id"],
        childColumns = ["cityId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class Surcharge(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityId: Int,
    val name: String,                  // e.g., "Night Surcharge", "Airport Fee"
    val type: String,                  // "FIXED" or "PERCENTAGE"
    val value: Double,
    val startTime: String?,            // For time-based surcharges (HH:mm format)
    val endTime: String?,
    val daysOfWeek: String?,           // Comma-separated days (1-7)
    val isActive: Boolean = true
)
```

#### TripHistory Table (Optional)

```kotlin
@Entity(tableName = "trip_history")
data class TripHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val cityId: Int,
    val startTime: Long,
    val endTime: Long?,
    val totalDistance: Double,
    val totalDuration: Long,           // in seconds
    val totalFare: Double,
    val startLatitude: Double,
    val startLongitude: Double,
    val endLatitude: Double?,
    val endLongitude: Double?,
    val routePolyline: String?         // Encoded polyline of route
)
```

### 4.2 DAO Interfaces

```kotlin
@Dao
interface CityPricingDao {
    @Query("SELECT * FROM city_pricing")
    fun getAllCities(): Flow<List<CityPricing>>

    @Query("SELECT * FROM city_pricing WHERE isActive = 1 LIMIT 1")
    fun getActiveCity(): Flow<CityPricing?>

    @Query("SELECT * FROM city_pricing WHERE id = :cityId")
    suspend fun getCityById(cityId: Int): CityPricing?

    @Insert
    suspend fun insertCity(city: CityPricing)

    @Update
    suspend fun updateCity(city: CityPricing)

    @Query("UPDATE city_pricing SET isActive = 0")
    suspend fun deactivateAllCities()

    @Transaction
    suspend fun setActiveCity(cityId: Int) {
        deactivateAllCities()
        val city = getCityById(cityId)
        city?.let {
            updateCity(it.copy(isActive = true))
        }
    }
}

@Dao
interface SurchargeDao {
    @Query("SELECT * FROM surcharges WHERE cityId = :cityId AND isActive = 1")
    fun getSurchargesForCity(cityId: Int): Flow<List<Surcharge>>

    @Insert
    suspend fun insertSurcharge(surcharge: Surcharge)

    @Update
    suspend fun updateSurcharge(surcharge: Surcharge)

    @Delete
    suspend fun deleteSurcharge(surcharge: Surcharge)
}
```

---

## 5. Google Maps API Integration

### 5.1 Required APIs

- **Maps SDK for Android**: For map display (optional)
- **Location API**: For GPS tracking
- **Distance Matrix API**: For accurate distance calculations (optional)

### 5.2 Permissions

```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

### 5.3 Location Service Implementation

```kotlin
class LocationService @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) {
    private val _locationUpdates = MutableStateFlow<Location?>(null)
    val locationUpdates: StateFlow<Location?> = _locationUpdates

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let {
                _locationUpdates.value = it
            }
        }
    }

    fun startLocationUpdates() {
        val locationRequest = LocationRequest.create().apply {
            interval = 1000 // 1 second
            fastestInterval = 500 // 0.5 seconds
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
        }

        fusedLocationClient.requestLocationUpdates(
            locationRequest,
            locationCallback,
            Looper.getMainLooper()
        )
    }

    fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] // Distance in meters
    }
}
```

---

## 6. Fare Calculation Logic

### 6.1 Core Algorithm

```kotlin
class FareCalculator @Inject constructor() {

    fun calculateFare(
        pricing: CityPricing,
        distanceInMeters: Double,
        durationInSeconds: Long,
        currentSpeed: Float,
        surcharges: List<Surcharge>
    ): FareBreakdown {

        // Convert distance based on unit preference
        val distance = when (pricing.distanceUnit) {
            "MILE" -> distanceInMeters / 1609.34
            else -> distanceInMeters / 1000.0 // KM
        }

        // Base fare (flag drop)
        var totalFare = pricing.baseFare

        // Distance-based fare calculation
        val distanceRate = when (pricing.distanceUnit) {
            "MILE" -> pricing.perMileRate
            else -> pricing.perKmRate
        }

        // Calculate based on speed threshold
        val speedThresholdMs = pricing.speedThreshold / 3.6 // Convert km/h to m/s

        if (currentSpeed < speedThresholdMs) {
            // Waiting/slow traffic rate
            val waitingMinutes = durationInSeconds / 60.0
            totalFare += waitingMinutes * pricing.perMinuteWait
        } else {
            // Distance rate
            totalFare += distance * distanceRate
        }

        // Apply surcharges
        val applicableSurcharges = getApplicableSurcharges(surcharges)
        var surchargeTotal = 0.0

        applicableSurcharges.forEach { surcharge ->
            when (surcharge.type) {
                "FIXED" -> surchargeTotal += surcharge.value
                "PERCENTAGE" -> surchargeTotal += totalFare * (surcharge.value / 100)
            }
        }

        totalFare += surchargeTotal

        // Ensure minimum fare
        totalFare = maxOf(totalFare, pricing.minimumFare)

        return FareBreakdown(
            baseFare = pricing.baseFare,
            distanceFare = distance * distanceRate,
            timeFare = (durationInSeconds / 60.0) * pricing.perMinuteWait,
            surcharges = surchargeTotal,
            totalFare = totalFare
        )
    }

    private fun getApplicableSurcharges(surcharges: List<Surcharge>): List<Surcharge> {
        val currentTime = LocalTime.now()
        val currentDay = LocalDate.now().dayOfWeek.value

        return surcharges.filter { surcharge ->
            var applicable = surcharge.isActive

            // Check time-based surcharges
            if (surcharge.startTime != null && surcharge.endTime != null) {
                val start = LocalTime.parse(surcharge.startTime)
                val end = LocalTime.parse(surcharge.endTime)
                applicable = applicable && currentTime.isAfter(start) && currentTime.isBefore(end)
            }

            // Check day-based surcharges
            if (surcharge.daysOfWeek != null) {
                val days = surcharge.daysOfWeek.split(",").map { it.toInt() }
                applicable = applicable && days.contains(currentDay)
            }

            applicable
        }
    }
}

data class FareBreakdown(
    val baseFare: Double,
    val distanceFare: Double,
    val timeFare: Double,
    val surcharges: Double,
    val totalFare: Double
)
```

---

## 7. UI Components

### 7.1 Main Meter Screen

```kotlin
@Composable
fun TaxiMeterScreen(
    viewModel: TaxiMeterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // City Selection
        CitySelector(
            selectedCity = uiState.selectedCity,
            onCitySelected = viewModel::selectCity
        )

        // Main Fare Display
        FareDisplay(
            fare = uiState.currentFare,
            currency = uiState.currency
        )

        // Trip Information
        TripInfoCard(
            distance = uiState.distance,
            duration = uiState.duration,
            status = uiState.tripStatus
        )

        // Control Buttons
        ControlButtons(
            isRunning = uiState.isRunning,
            onStart = viewModel::startTrip,
            onStop = viewModel::stopTrip,
            onReset = viewModel::resetTrip
        )

        // Rate Information
        RateInfoDisplay(
            currentRate = uiState.currentRateType,
            pricing = uiState.activePricing
        )
    }
}

@Composable
fun FareDisplay(fare: Double, currency: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.DarkGray)
    ) {
        Row(
            modifier = Modifier.padding(24.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = currency,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.Green
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = String.format("%.2f", fare),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.Green
            )
        }
    }
}
```

### 7.2 Settings Screen

```kotlin
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val cities by viewModel.cities.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text(
                "City Pricing Settings",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        items(cities) { city ->
            CityPricingCard(
                city = city,
                onEdit = { viewModel.editCity(it) },
                onSetActive = { viewModel.setActiveCity(it) }
            )
        }

        item {
            Button(
                onClick = { viewModel.addNewCity() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add New City")
            }
        }
    }
}
```

---

## 8. ViewModel Implementation

### 8.1 Main Taxi Meter ViewModel

```kotlin
@HiltViewModel
class TaxiMeterViewModel @Inject constructor(
    private val cityPricingDao: CityPricingDao,
    private val surchargeDao: SurchargeDao,
    private val locationService: LocationService,
    private val fareCalculator: FareCalculator,
    private val tripRepository: TripRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaxiMeterUiState())
    val uiState: StateFlow<TaxiMeterUiState> = _uiState.asStateFlow()

    private var tripStartTime: Long = 0
    private var lastLocation: Location? = null
    private var totalDistance: Double = 0.0
    private var tripJob: Job? = null

    init {
        observeActiveCity()
        observeLocationUpdates()
    }

    private fun observeActiveCity() {
        viewModelScope.launch {
            cityPricingDao.getActiveCity().collect { city ->
                _uiState.update { it.copy(
                    selectedCity = city,
                    activePricing = city,
                    currency = city?.currency ?: "$"
                )}

                city?.let { loadSurcharges(it.id) }
            }
        }
    }

    private fun observeLocationUpdates() {
        viewModelScope.launch {
            locationService.locationUpdates.collect { location ->
                location?.let { updateTripMetrics(it) }
            }
        }
    }

    private fun updateTripMetrics(newLocation: Location) {
        if (!_uiState.value.isRunning) return

        lastLocation?.let { last ->
            val distance = locationService.calculateDistance(
                last.latitude, last.longitude,
                newLocation.latitude, newLocation.longitude
            )
            totalDistance += distance

            _uiState.update { state ->
                state.copy(
                    distance = totalDistance,
                    duration = System.currentTimeMillis() - tripStartTime,
                    currentSpeed = newLocation.speed
                )
            }

            calculateCurrentFare()
        }

        lastLocation = newLocation
    }

    private fun calculateCurrentFare() {
        val pricing = _uiState.value.activePricing ?: return
        val surcharges = _uiState.value.surcharges

        val fareBreakdown = fareCalculator.calculateFare(
            pricing = pricing,
            distanceInMeters = totalDistance,
            durationInSeconds = (_uiState.value.duration / 1000),
            currentSpeed = _uiState.value.currentSpeed,
            surcharges = surcharges
        )

        _uiState.update { it.copy(
            currentFare = fareBreakdown.totalFare,
            fareBreakdown = fareBreakdown
        )}
    }

    fun startTrip() {
        tripStartTime = System.currentTimeMillis()
        totalDistance = 0.0
        lastLocation = null

        _uiState.update { it.copy(
            isRunning = true,
            tripStatus = TripStatus.IN_PROGRESS,
            currentFare = _uiState.value.activePricing?.baseFare ?: 0.0
        )}

        locationService.startLocationUpdates()

        // Start periodic UI updates
        tripJob = viewModelScope.launch {
            while (isActive) {
                delay(1000) // Update every second
                _uiState.update { it.copy(
                    duration = System.currentTimeMillis() - tripStartTime
                )}
            }
        }
    }

    fun stopTrip() {
        tripJob?.cancel()
        locationService.stopLocationUpdates()

        _uiState.update { it.copy(
            isRunning = false,
            tripStatus = TripStatus.COMPLETED
        )}

        saveTrip()
    }

    fun resetTrip() {
        tripJob?.cancel()
        locationService.stopLocationUpdates()

        totalDistance = 0.0
        lastLocation = null
        tripStartTime = 0

        _uiState.update { it.copy(
            isRunning = false,
            tripStatus = TripStatus.IDLE,
            currentFare = 0.0,
            distance = 0.0,
            duration = 0L,
            currentSpeed = 0f,
            fareBreakdown = null
        )}
    }

    private fun saveTrip() {
        viewModelScope.launch {
            val state = _uiState.value
            state.activePricing?.let { pricing ->
                tripRepository.saveTrip(
                    TripHistory(
                        cityId = pricing.id,
                        startTime = tripStartTime,
                        endTime = System.currentTimeMillis(),
                        totalDistance = totalDistance,
                        totalDuration = state.duration / 1000,
                        totalFare = state.currentFare,
                        startLatitude = 0.0, // Store actual values
                        startLongitude = 0.0,
                        endLatitude = lastLocation?.latitude,
                        endLongitude = lastLocation?.longitude
                    )
                )
            }
        }
    }

    private fun loadSurcharges(cityId: Int) {
        viewModelScope.launch {
            surchargeDao.getSurchargesForCity(cityId).collect { surcharges ->
                _uiState.update { it.copy(surcharges = surcharges) }
            }
        }
    }
}

data class TaxiMeterUiState(
    val selectedCity: CityPricing? = null,
    val activePricing: CityPricing? = null,
    val surcharges: List<Surcharge> = emptyList(),
    val isRunning: Boolean = false,
    val tripStatus: TripStatus = TripStatus.IDLE,
    val currentFare: Double = 0.0,
    val fareBreakdown: FareBreakdown? = null,
    val distance: Double = 0.0,
    val duration: Long = 0L,
    val currentSpeed: Float = 0f,
    val currency: String = "$",
    val currentRateType: RateType = RateType.BASE
)

enum class TripStatus {
    IDLE, IN_PROGRESS, COMPLETED, PAUSED
}

enum class RateType {
    BASE, DISTANCE, WAITING
}
```

---

## 9. Dependency Configuration

### 9.1 build.gradle.kts (App Module)

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-kapt")
    id("dagger.hilt.android.plugin")
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
}

android {
    namespace = "com.example.taximeterapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.taximeterapp"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }
}

dependencies {
    // Core Android
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.02.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.runtime:runtime-livedata")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Room Database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // Hilt
    implementation("com.google.dagger:hilt-android:2.48")
    kapt("com.google.dagger:hilt-compiler:2.48")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")

    // Google Maps
    implementation("com.google.android.gms:play-services-maps:18.2.0")
    implementation("com.google.android.gms:play-services-location:21.0.1")
    implementation("com.google.maps.android:maps-compose:4.3.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
```

### 9.2 AndroidManifest.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />

    <application
        android:name=".TaxiMeterApplication"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/Theme.TaxiMeterApp">

        <meta-data
            android:name="com.google.android.geo.API_KEY"
            android:value="${MAPS_API_KEY}" />

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:theme="@style/Theme.TaxiMeterApp">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".services.TripTrackingService"
            android:foregroundServiceType="location"
            android:exported="false" />
    </application>

</manifest>
```

---

## 10. Initial Data Seeding

### 10.1 Database Prepopulation

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideTaxiMeterDatabase(@ApplicationContext context: Context): TaxiMeterDatabase {
        return Room.databaseBuilder(
            context,
            TaxiMeterDatabase::class.java,
            "taxi_meter_database"
        )
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                // Prepopulate with sample city data
                prepopulateDatabase(db)
            }
        })
        .build()
    }

    private fun prepopulateDatabase(db: SupportSQLiteDatabase) {
        val cities = listOf(
            // New York City
            """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare,
               perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
               createdAt, updatedAt)
               VALUES ('New York City', 'US', 1, '$', 3.30, 2.50, 1.55, 0.70, 3.30, 'MILE',
               12.0, ${System.currentTimeMillis()}, ${System.currentTimeMillis()})""",

            // San Francisco
            """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare,
               perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
               createdAt, updatedAt)
               VALUES ('San Francisco', 'US', 0, '$', 3.50, 2.75, 1.71, 0.65, 3.50, 'MILE',
               12.0, ${System.currentTimeMillis()}, ${System.currentTimeMillis()})""",

            // London
            """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare,
               perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
               createdAt, updatedAt)
               VALUES ('London', 'UK', 0, '£', 3.80, 0, 2.40, 0.40, 3.80, 'KM',
               10.0, ${System.currentTimeMillis()}, ${System.currentTimeMillis()})""",

            // Tokyo
            """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare,
               perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
               createdAt, updatedAt)
               VALUES ('Tokyo', 'JP', 0, '¥', 500, 0, 420, 50, 500, 'KM',
               10.0, ${System.currentTimeMillis()}, ${System.currentTimeMillis()})"""
        )

        cities.forEach { db.execSQL(it) }

        // Add sample surcharges
        val surcharges = listOf(
            // NYC Night surcharge
            """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime,
               daysOfWeek, isActive)
               VALUES (1, 'Night Surcharge', 'FIXED', 1.00, '20:00', '06:00',
               '1,2,3,4,5,6,7', 1)""",

            // NYC Rush hour surcharge
            """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime,
               daysOfWeek, isActive)
               VALUES (1, 'Rush Hour', 'FIXED', 2.50, '16:00', '20:00',
               '2,3,4,5,6', 1)""",

            // SF Airport fee
            """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime,
               daysOfWeek, isActive)
               VALUES (2, 'Airport Fee', 'FIXED', 5.00, NULL, NULL,
               NULL, 1)"""
        )

        surcharges.forEach { db.execSQL(it) }
    }
}
```

---

## 11. Testing Requirements

### 11.1 Unit Tests

- Fare calculation accuracy tests
- Distance calculation tests
- Surcharge application tests
- Database CRUD operations tests
- ViewModel state management tests

### 11.2 Integration Tests

- Location tracking accuracy
- Real-time fare updates
- Database migrations
- API integration tests

### 11.3 UI Tests

- Compose UI component tests
- Navigation flow tests
- Button interaction tests
- Display update tests

---

## 12. Performance Considerations

### 12.1 Optimization Strategies

- **Location Updates**: Implement adaptive location update frequency based on speed
- **Database Queries**: Use Flow for reactive updates, minimize queries
- **UI Rendering**: Minimize recompositions using remember and derivedStateOf
- **Battery Usage**: Implement foreground service for background tracking
- **Memory Management**: Proper lifecycle management for location services

### 12.2 Performance Metrics

- Location update frequency: 1-5 seconds (adaptive)
- Fare calculation latency: < 50ms
- UI update rate: 60 FPS
- Database query response: < 100ms
- App startup time: < 2 seconds

---

## 13. Security and Privacy

### 13.1 Data Protection

- Encrypt sensitive pricing data in database
- Secure API key storage using secrets management
- Implement certificate pinning for API calls
- Sanitize all user inputs

### 13.2 Privacy Compliance

- Request location permissions properly
- Provide clear privacy policy
- Allow users to delete trip history
- Implement data retention policies

---

## 14. Future Enhancements

### 14.1 Phase 2 Features

- **Receipt Generation**: PDF/Email receipts
- **Multi-language Support**: Internationalization
- **Driver Profile**: Driver login and management
- **Payment Integration**: Credit card processing
- **Cloud Sync**: Backup and sync across devices
- **Analytics Dashboard**: Trip statistics and earnings

### 14.2 Phase 3 Features

- **Route Optimization**: Suggest best routes
- **Surge Pricing**: Dynamic pricing based on demand
- **Fleet Management**: Multiple vehicle support
- **Customer Rating**: Passenger feedback system
- **Voice Commands**: Hands-free operation
- **Offline Mode**: Work without internet connection

---

## 15. Development Guidelines

### 15.1 Code Organization

```
app/
├── src/
│   ├── main/
│   │   ├── java/com/example/taximeterapp/
│   │   │   ├── data/
│   │   │   │   ├── database/
│   │   │   │   │   ├── TaxiMeterDatabase.kt
│   │   │   │   │   ├── entities/
│   │   │   │   │   ├── dao/
│   │   │   │   │   └── converters/
│   │   │   │   ├── repository/
│   │   │   │   └── models/
│   │   │   ├── domain/
│   │   │   │   ├── usecases/
│   │   │   │   └── models/
│   │   │   ├── presentation/
│   │   │   │   ├── screens/
│   │   │   │   ├── components/
│   │   │   │   ├── viewmodels/
│   │   │   │   └── theme/
│   │   │   ├── services/
│   │   │   │   ├── LocationService.kt
│   │   │   │   └── TripTrackingService.kt
│   │   │   ├── di/
│   │   │   │   ├── DatabaseModule.kt
│   │   │   │   ├── LocationModule.kt
│   │   │   │   └── AppModule.kt
│   │   │   ├── utils/
│   │   │   │   ├── FareCalculator.kt
│   │   │   │   ├── LocationUtils.kt
│   │   │   │   └── Extensions.kt
│   │   │   ├── MainActivity.kt
│   │   │   └── TaxiMeterApplication.kt
│   │   └── res/
│   └── test/
└── build.gradle.kts
```

### 15.2 Coding Standards

- Follow Kotlin coding conventions
- Use meaningful variable and function names
- Document complex logic with comments
- Implement proper error handling
- Write testable code with dependency injection
- Use sealed classes for state management
- Implement proper separation of concerns

### 15.3 Git Workflow

- Use feature branches for development
- Write descriptive commit messages
- Create pull requests for code review
- Maintain a clean commit history
- Tag releases properly

---

## 16. Deployment Instructions

### 16.1 Build Configuration

1. Set up Google Maps API key in local.properties
2. Configure signing keys for release builds
3. Set up ProGuard rules for code obfuscation
4. Configure build variants (debug, staging, release)

### 16.2 Release Checklist

- [ ] All tests passing
- [ ] Code review completed
- [ ] Performance testing done
- [ ] Security audit completed
- [ ] Privacy policy updated
- [ ] Play Store listing prepared
- [ ] APK/AAB signed and optimized
- [ ] Version numbers updated
- [ ] Release notes prepared

---

## 17. Implementation Priority

### Phase 1 - MVP (Week 1-2)

1. Basic UI with fare display
2. Location tracking setup
3. Distance calculation
4. Simple fare calculation (base + distance)
5. Start/Stop functionality
6. Database setup with one city

### Phase 2 - Core Features (Week 3-4)

1. Multiple city support
2. Time-based fare calculation
3. Surcharge system
4. Settings screen
5. Trip history
6. Improved UI/UX

### Phase 3 - Polish (Week 5)

1. Performance optimization
2. Error handling
3. Testing
4. Documentation
5. Release preparation

---

## 18. Success Metrics

### 18.1 Technical Metrics

- **Accuracy**: Fare calculation within 2% of actual taxi meters
- **Reliability**: 99.9% uptime for core functionality
- **Performance**: All operations under 100ms response time
- **Battery**: Less than 5% battery drain per hour of use

### 18.2 User Experience Metrics

- **Ease of Use**: Users can start a trip within 3 taps
- **Clarity**: Fare display visible from 2 meters away
- **Responsiveness**: Real-time updates without lag
- **Reliability**: No crashes or data loss

---

## 19. Troubleshooting Guide

### Common Issues and Solutions

#### Location Not Updating

- Check location permissions
- Verify GPS is enabled
- Check Google Play Services
- Implement fallback to network location

#### Fare Calculation Incorrect

- Verify pricing data in database
- Check distance calculation accuracy
- Review surcharge logic
- Validate time zone handling

#### Database Issues

- Implement proper migration strategies
- Add database integrity checks
- Implement backup/restore functionality
- Handle corrupt database scenarios

---

## 20. Appendix

### 20.1 Sample API Responses

#### Google Maps Location Update

```json
{
  "latitude": 40.7128,
  "longitude": -74.006,
  "accuracy": 5.0,
  "altitude": 10.0,
  "speed": 15.5,
  "bearing": 180.0,
  "time": 1691597453000
}
```

### 20.2 Fare Calculation Examples

#### Example 1: NYC Trip

- Base Fare: $3.30
- Distance: 5 miles @ $2.50/mile = $12.50
- Wait Time: 5 minutes @ $0.70/min = $3.50
- Night Surcharge: $1.00
- **Total: $20.30**

#### Example 2: Tokyo Trip

- Base Fare: ¥500
- Distance: 3 km @ ¥420/km = ¥1,260
- Wait Time: 2 minutes @ ¥50/min = ¥100
- **Total: ¥1,860**

### 20.3 References

- [Google Maps Platform Documentation](https://developers.google.com/maps/documentation)
- [Android Location Services](https://developer.android.com/training/location)
- [Room Database Guide](https://developer.android.com/training/data-storage/room)
- [Jetpack Compose Documentation](https://developer.android.com/jetpack/compose)
- [Material Design 3](https://m3.material.io/)

---

## Document Control

**Version History:**

- v1.0 - Initial PRD creation (August 9, 2025)

**Review Status:** Ready for Implementation

**Target Audience:** Claude Code and Development Team

**Document Owner:** Product Development Team

---

_End of Product Requirements Document_
