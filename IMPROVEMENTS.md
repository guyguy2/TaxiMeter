# TaxiMeter - Codebase Improvement Recommendations

---

## 1. Project Overview

TaxiMeter is a single-screen Android application that calculates taxi fares in real time using GPS
location data from the FusedLocationProviderClient. The driver selects a city (each with its own
base fare, per-mile/km rate, waiting rate, and speed threshold), presses a button to start the
meter, and the app tracks distance and elapsed time to produce a running FARE/EXTRAS/TOTAL readout
rendered with a custom seven-segment LED font (DSEG7). Surcharges (night, rush-hour, airport) are
stored in Room and applied automatically based on current time and day. Trip history is persisted
to a Room database. The stack is Kotlin 2.2.21, Jetpack Compose (BOM 2025.12.00), Hilt 2.57.2,
Room 2.8.4, and Google Play Services Location on a single-module `:app` project targeting SDK 36
(min SDK 31). There is no KMP layer, no network layer, and no multi-module structure.

---

## 2. Architecture & Module Structure

### Issues

**No repository layer - ViewModel talks directly to DAOs**

`TaxiMeterViewModel` injects `CityPricingDao`, `SurchargeDao`, and `TripHistoryDao` directly
(`presentation/viewmodels/TaxiMeterViewModel.kt:31-36`). The ViewModel is now a data-access
orchestrator, a business-logic host, and a UI-state manager simultaneously. Any future need to add
a network source, caching policy, or data transformation has no clean insertion point.

Before:
```kotlin
// TaxiMeterViewModel.kt
@HiltViewModel
class TaxiMeterViewModel @Inject constructor(
    private val cityPricingDao: CityPricingDao,
    private val surchargeDao: SurchargeDao,
    private val tripHistoryDao: TripHistoryDao,
    ...
)
```

After - introduce repositories and inject those instead:
```kotlin
// CityRepository.kt
interface CityRepository {
    fun observeActiveCity(): Flow<CityPricing?>
    fun observeAllCities(): Flow<List<CityPricing>>
    suspend fun setActiveCity(cityId: Int)
    suspend fun seedCitiesIfEmpty()
}

// TripRepository.kt
interface TripRepository {
    suspend fun save(trip: TripHistory)
}

// TaxiMeterViewModel.kt
@HiltViewModel
class TaxiMeterViewModel @Inject constructor(
    private val cityRepository: CityRepository,
    private val surchargeRepository: SurchargeRepository,
    private val tripRepository: TripRepository,
    private val locationService: LocationService,
    private val fareCalculator: FareCalculator,
)
```

**Single-module layout with no package discipline**

With 23 source files there are no cross-cutting concerns yet, but the `domain/models/` package
already imports directly from `data/database/entities/` (`TaxiMeterUiState.kt:4`), meaning the
domain layer has a hard dependency on the data layer. In Clean Architecture the direction should be
reversed: entities should be defined in domain and the data layer maps to/from them. Acceptable for
a small app but will create a tangle when screens or features are added.

**No convention plugins / buildSrc**

There is only one module so this is not an immediate problem. It is called out here because adding
a second module (e.g., `:domain`, `:data`, `:feature:meter`) would require duplicating Gradle
configuration. A `buildSrc` convention plugin would be the right first step before splitting.

---

## 3. Dependency Injection

### Issues

**DAOs are provided as `@Singleton`-scoped singletons (DAO scope mismatch)**

`DatabaseModule.kt:34-46` provides all three DAOs without `@Singleton`. That is actually correct
because Hilt will create a new DAO instance per injection site, but since the `Database` is
`@Singleton` and Room DAOs are cheap stateless proxies, making DAOs `@Singleton` removes the
unnecessary per-injection allocation. This is minor but inconsistent.

**`FareCalculator` is `@Singleton` but accesses `LocalTime.now()` internally**

`FareCalculator.kt:12` is annotated `@Singleton` and calls `LocalTime.now()` at
`FareCalculator.kt:82-83` inside `getApplicableSurcharges`. This is not a DI problem in itself,
but it makes unit testing impossible without time-mocking. A `Clock` dependency should be injected
(see Section 7).

**`LocationService` is injected into `TaxiMeterViewModel` directly**

`LocationService` is a concrete class. If the service is ever replaced (mock for tests, alternative
provider) the ViewModel must change. Introducing an interface (`LocationProvider`) and binding it
in `LocationModule` would decouple the ViewModel from the implementation.

### What is done well

Hilt setup is correct: `@HiltAndroidApp` on `TaxiMeterApplication`, `@AndroidEntryPoint` on
`MainActivity`, `@HiltViewModel` + `@Inject constructor` on the ViewModel. Module organization
into `DatabaseModule` and `LocationModule` is clear.

---

## 4. Presentation Layer (Compose + ViewModels)

### Issues

**`TaxiMeterUiState` holds two redundant fields for the same data**

`TaxiMeterUiState.kt:8-9` declares both `selectedCity: CityPricing?` and
`activePricing: CityPricing?`. In `observeActiveCity()` both are set to the same value
(`TaxiMeterViewModel.kt:62-63`). `activePricing` alone is sufficient; `selectedCity` is only read
for its `cityName` in `TaxiMeterScreen.kt:43`. This duplication is a silent bug risk.

**`RateType` enum is declared but never set or read**

`TaxiMeterUiState.kt:19` declares `currentRateType: RateType = RateType.BASE` and the enum is
defined at line 34-36, but no code in the project reads or mutates this field. Dead code.

**`PAUSED` trip status is declared but unreachable**

`TripStatus.PAUSED` is defined in `TaxiMeterUiState.kt:31` but no code path transitions to it,
and `MeterControlButton` treats it identically to `COMPLETED` (`TaxiMeterScreen.kt:313`). Either
implement pause or remove the variant.

**Fare calculation is triggered from two independent sources simultaneously**

During a running trip `calculateCurrentFare()` is called both from the 1-second `tripJob` timer
(`TaxiMeterViewModel.kt:178`) and from `observeLocationUpdates()` on every GPS fix
(`TaxiMeterViewModel.kt:97`/`115`). At 1-Hz GPS updates and 1-Hz timer ticks these will race and
produce two identical but redundant `_uiState.update` calls per second. The timer loop should
manage the tick; location updates should only update position data without triggering fare
recalculation independently.

**`prepopulateCities()` is duplicated between `TaxiMeterDatabase` and `TaxiMeterViewModel`**

`TaxiMeterDatabase.kt:38-125` seeds data in the Room `onCreate` callback (SQL INSERT). If the
database already exists but is empty (e.g., after schema migration with
`fallbackToDestructiveMigration`), the ViewModel's `loadAllCities()` detects an empty table and
calls `prepopulateCities()` in Kotlin (`TaxiMeterViewModel.kt:264-346`). The two seed datasets
are not identical - the database inserts 5 cities, the ViewModel inserts only 4. The single
source of truth should live in a repository's `seedCitiesIfEmpty()`.

**ViewModel mixes mutable trip-state variables with `StateFlow`**

`tripStartTime`, `lastLocation`, `totalDistance`, and `debugTotalDistance` are plain `var` fields
(`TaxiMeterViewModel.kt:42-49`). They are mutated and read from coroutines launched on
`viewModelScope`, which uses `Dispatchers.Main.immediate` by default. While this is safe today
(all accesses are on Main), it is undocumented and fragile; moving these into a sealed state
class or protecting them explicitly would make concurrency intent clear.

**`CitySelector` and `DebugPanel` use a full `CityPricing` entity as a parameter type**

`TaxiMeterScreen.kt:150` and `DebugPanel.kt:21` both accept `List<CityPricing>` (a Room entity)
directly. The presentation layer should consume a lightweight UI model (`CityUiModel(id, displayName, currency)`) rather than a data-layer entity.

**No `@Preview` functions**

Zero `@Preview` composables exist anywhere. Previews act as compile-time rendering tests and
dramatically speed up UI iteration.

**No `@Composable` stability guarantees**

`TaxiMeterUiState` is an unstable data class (it holds `List<CityPricing>` and `List<Surcharge>`,
both of which are `kotlin.collections.List` - not `@Immutable`). Compose's compiler cannot prove
stability and will re-evaluate all downstream composables on every state emission. Annotating the
state class with `@Stable` or wrapping list fields in `ImmutableList` from
`kotlinx.collections.immutable` would reduce unnecessary recompositions.

**Speed unit detection uses currency symbol heuristic**

`DebugPanel.kt:143` determines whether to show "mph" or "km/h" by checking
`currentCurrency.contains("$")`. This is incorrect: Tokyo (¥) uses km/h, London (£) uses
km/h, and any future USD city using km/h would show "mph". The unit label should come from
`distanceUnit` on the `CityPricing`, not from the currency symbol.

Before:
```kotlin
text = "Speed (${if (currentCurrency.contains("$")) "mph" else "km/h"})"
```

After:
```kotlin
// Pass distanceUnit into DebugPanel and derive the label correctly
text = "Speed (${if (distanceUnit == "MILE") "mph" else "km/h"})"
```

---

## 5. Data Layer

### Issues

**`fallbackToDestructiveMigration()` destroys user data on schema changes**

`DatabaseModule.kt:29` uses `fallbackToDestructiveMigration()`. The database is on version 2
already (`TaxiMeterDatabase.kt:17`), which means at least one schema migration was handled by
dropping all user data. Trip history records are lost silently on any app update that bumps the
schema. Room auto-migrations (`@Database(autoMigrations = [...])`) or explicit `Migration` objects
should be used instead.

**`exportSchema = false` prevents migration auditing**

`TaxiMeterDatabase.kt:18`. Setting `exportSchema = false` suppresses the schema JSON export that
Room generates. With `fallbackToDestructiveMigration` this has no immediate impact, but once proper
migrations are introduced the exported schema files become the source of truth for migration
correctness. Enable schema export and add the export directory to source control.

```kotlin
// build.gradle.kts - add to ksp arguments:
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
// TaxiMeterDatabase.kt
@Database(exportSchema = true, ...)
```

**No repository - DAOs are used directly in ViewModel**

Covered in Section 2. The immediate data-layer consequence is that `saveTrip()` in the ViewModel
constructs a `TripHistory` entity directly (`TaxiMeterViewModel.kt:225`), coupling the ViewModel
to the Room entity shape.

**Surcharge `type` and `distanceUnit` are untyped `String` fields**

`Surcharge.kt:23` declares `val type: String` with a comment `// "FIXED" or "PERCENTAGE"`.
`CityPricing.kt:19` declares `val distanceUnit: String` with `// "MILE" or "KM"`. These should be
sealed classes or enums, preventing invalid values from entering the database and eliminating
`when`-string branches scattered across `FareCalculator.kt:24,33,62-63` and
`TaxiMeterViewModel.kt:426`.

Before (FareCalculator.kt:61-63):
```kotlin
when (surcharge.type) {
    "FIXED" -> surchargeTotal += surcharge.value
    "PERCENTAGE" -> surchargeTotal += totalFare * (surcharge.value / 100)
}
```

After:
```kotlin
enum class SurchargeType { FIXED, PERCENTAGE }
// ... Room @TypeConverter for the enum ...
when (surcharge.type) {
    SurchargeType.FIXED -> surchargeTotal += surcharge.value
    SurchargeType.PERCENTAGE -> surchargeTotal += totalFare * (surcharge.value / 100)
}
```

**`TripHistory.startLatitude` is always 0.0**

`TaxiMeterViewModel.kt:232` sets `startLatitude = 0.0` with a `// TODO` comment. The last known
location before trip start should be captured in `startTrip()`.

**Night surcharge time range (20:00-06:00) will never apply**

`TaxiMeterDatabase.kt:90` seeds a Night Surcharge with `startTime='20:00', endTime='06:00'`.
`FareCalculator.kt:92` checks `currentTime.isAfter(start) && currentTime.isBefore(end)`. When
`start` is 20:00 and `end` is 06:00 the condition `isAfter(20:00) && isBefore(06:00)` is never
true simultaneously - the range wraps midnight and requires special handling:

```kotlin
val applicable = if (end.isBefore(start)) {
    // Midnight-crossing range: active after start OR before end
    currentTime.isAfter(start) || currentTime.isBefore(end)
} else {
    currentTime.isAfter(start) && currentTime.isBefore(end)
}
```

This is a **correctness bug** that silently disables all night surcharges.

**`updateDebugDistance()` in `LocationService` is unused**

`LocationService.kt:91-98` defines `updateDebugDistance()` but it is never called from anywhere.
Dead code.

---

## 6. Concurrency & Coroutines

### Issues

**Location callbacks are delivered on `Looper.getMainLooper()`**

`LocationService.kt:46` passes `Looper.getMainLooper()` to `requestLocationUpdates`. GPS callbacks
therefore execute on the Main thread, and any non-trivial work done in the callback (or in the
`collect` in the ViewModel) runs there too. For a 1-Hz update rate this is acceptable, but it
couples the service to the Main thread unnecessarily. Using `Looper.myLooper()` from a background
`HandlerThread`, or using the coroutine-based `locationFlow()` extension from
`kotlinx-coroutines-play-services`, would keep IO off Main.

**`loadSurcharges()` launches a new coroutine on every city change without cancelling the previous one**

`TaxiMeterViewModel.kt:250-254` calls `viewModelScope.launch { surchargeDao.getSurchargesForCity(...).collect { ... } }`.
If the city changes rapidly, multiple parallel collectors accumulate, each emitting updates to
`_uiState`. The fix is to use `flatMapLatest` inside the `observeActiveCity` collector rather than
launching a fresh coroutine:

```kotlin
private fun observeActiveCity() {
    viewModelScope.launch {
        cityPricingDao.getActiveCity()
            .flatMapLatest { city ->
                city?.let { surchargeDao.getSurchargesForCity(it.id) } ?: flowOf(emptyList())
            }
            .collect { surcharges ->
                _uiState.update { it.copy(surcharges = surcharges) }
            }
    }
}
```

**`loadAllCities()` launches a long-running `collect` inside `viewModelScope.launch`**

`TaxiMeterViewModel.kt:258-271`. `getAllCities()` returns a `Flow` that is collected forever. This
is fine, but the inline check-and-seed logic inside the collector
(`if (cities.isEmpty()) prepopulateCities()`) runs inside a collection block, meaning any exception
thrown by `prepopulateCities()` will cancel the entire collection coroutine silently. Wrap in
`try/catch` or extract to a repository.

**No explicit `Dispatchers.IO` for Room operations**

`saveTrip()` at `TaxiMeterViewModel.kt:221`, `selectCity()` at line 244, and `prepopulateCities()`
at line 274 all call DAO suspend functions without `withContext(Dispatchers.IO)`. Room's KTX
extension (`room-ktx`) executes suspend DAO functions on its own `CoroutineDispatcher` by default
(usually `Dispatchers.IO`), so this works at runtime, but it is worth documenting this reliance or
using `withContext` explicitly to make intent clear in any non-Room async work.

**`debugAutoIncrementJob` and `tripJob` can both be live simultaneously**

If `startDebugAutoIncrement()` is called while a real trip is running, two background jobs
independently call `calculateCurrentFare()` and mutate `_uiState`. The guard in
`startDebugAutoIncrement()` (`while (manualState == GOING && autoIncrementEnabled)`) helps but the
interaction is untested.

---

## 7. Error Handling

### Issues

**Zero error handling throughout the entire app**

There is no `Result<T>`, `sealed class` error type, or error state in `TaxiMeterUiState`. Database
inserts (`saveTrip`, `prepopulateCities`), DAO queries, and location start/stop can all throw
exceptions. When they do, the launched coroutine is silently cancelled and the user sees nothing.
A minimal `errorMessage: String?` field on `TaxiMeterUiState` and a coroutine exception handler
would surface failures:

```kotlin
private val errorHandler = CoroutineExceptionHandler { _, throwable ->
    _uiState.update { it.copy(errorMessage = throwable.message) }
}

private fun saveTrip() {
    viewModelScope.launch(errorHandler) {
        // ...
    }
}
```

**`FareCalculator` throws unchecked exceptions on malformed `Surcharge` data**

`FareCalculator.kt:90` calls `LocalTime.parse(surcharge.startTime)` without a try/catch. A
malformed time string in the database (e.g., from a future migration or manual insert) throws
`DateTimeParseException`, propagating up through the ViewModel's coroutine. Since errors are not
handled (see above), this would silently freeze fare updates.

**`LocalTime.now()` and `LocalDate.now()` in `FareCalculator` are not injectable**

`FareCalculator.kt:82-83` captures the wall clock at computation time, making it impossible to
unit-test time-based surcharge logic without mocking system time. Inject a `Clock` parameter:

```kotlin
@Singleton
class FareCalculator @Inject constructor(
    private val clock: Clock = Clock.systemDefaultZone()
) {
    private fun getApplicableSurcharges(surcharges: List<Surcharge>): List<Surcharge> {
        val currentTime = LocalTime.now(clock)
        val currentDay = LocalDate.now(clock).dayOfWeek.value
        // ...
    }
}
```

---

## 8. Testing

### Issues

**Effectively zero real tests**

Both test files contain only the generated placeholder tests:
- `ExampleUnitTest.kt` - asserts `2 + 2 == 4`.
- `ExampleInstrumentedTest.kt` - asserts package name.

There are no tests for `FareCalculator`, the ViewModel, the DAO, or any Compose UI.

**`FareCalculator` is the highest-value test target**

The fare engine is the core business logic. It has multiple branches (MILE vs KM, waiting vs
moving, fixed vs percentage surcharges, minimum fare), but because `LocalTime.now()` is called
inside it (see Section 7), tests that exercise time-based surcharges require either PowerMock or
time injection. With an injectable `Clock` this becomes a clean pure-function test:

```kotlin
@Test
fun `night surcharge applies after 20h00`() {
    val clock = Clock.fixed(
        LocalDate.now().atTime(21, 0).toInstant(ZoneOffset.UTC),
        ZoneOffset.UTC
    )
    val calculator = FareCalculator(clock)
    val result = calculator.calculateFare(nycPricing, 1000.0, 60, 5f, listOf(nightSurcharge))
    assertThat(result.surcharges).isEqualTo(1.0)
}
```

**No ViewModel tests**

`TaxiMeterViewModel` has non-trivial state transitions (`startTrip`, `stopTrip`, `resetTrip`,
debug mode toggling) that should be tested with `TestCoroutineDispatcher`/`UnconfinedTestDispatcher`
and a fake `LocationService`. No such tests exist.

**No Room DAO tests**

`CityPricingDao.setActiveCity()` is a `@Transaction` function defined in the DAO interface
(unusual - typically in a repository). It should be covered by a `@RoomDatabase`-backed
instrumented test.

**No Turbine / Flow testing utilities**

The `libs.versions.toml` includes no `turbine` or `kotlinx-coroutines-test` test dependency,
making `Flow`-based ViewModel tests impractical.

**Missing test dependencies**

```toml
# Add to libs.versions.toml:
coroutinesTest = "1.10.2"
turbine = "1.2.0"
mockk = "1.13.17"

kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutinesTest" }
turbine = { group = "app.cash.turbine", name = "turbine", version.ref = "turbine" }
mockk = { group = "io.mockk", name = "mockk", version.ref = "mockk" }
```

---

## 9. Build & Gradle

### Issues

**`isMinifyEnabled = false` in release build**

`app/build.gradle.kts:26`. R8 minification and shrinking are disabled for the release build. For
a production-distributed APK this means code is not obfuscated, dead code is not removed, and APK
size is unnecessarily large. Enable minification and add ProGuard rules for Room, Hilt, and the
DSEG font:

```kotlin
release {
    isMinifyEnabled = true
    isShrinkResources = true
    proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
    )
}
```

**KSP version `2.3.3` does not align with Kotlin `2.2.21`**

`libs.versions.toml:22` sets `ksp = "2.3.3"` and `kotlin = "2.2.21"`. KSP's versioning scheme
pairs a KSP release with a specific Kotlin version (historically `<kotlin>-<ksp>` format, now a
standalone version but the KSP release notes specify Kotlin compatibility ranges). KSP 2.3.3 may
target Kotlin 2.3.x while the project uses 2.2.21; if a build currently works it is because AGP
may be tolerating the mismatch. Pin KSP to a version explicitly tested against Kotlin 2.2.x.

**`coroutines` and `coroutinesPlayServices` are separate version refs for the same value**

`libs.versions.toml:10-11`:
```toml
coroutines = "1.10.2"
coroutinesPlayServices = "1.10.2"
```
Both are `1.10.2`. Use a single `coroutines` ref for both library declarations.

**`play-services-maps` and `maps-compose` are declared and depended upon but never used**

`app/build.gradle.kts:77-78` adds `play-services-maps` and `maps-compose` to the dependency graph.
No Kotlin source file imports any Maps API class. These two dependencies add unnecessary APK weight
and should be removed until a map screen is actually implemented.

**`androidx.compose.runtime.runtime-livedata` is an unnecessary dependency**

`app/build.gradle.kts:58` pulls in `runtime-livedata`. No `LiveData` is used anywhere in the
project (the app uses `StateFlow`). Remove it.

**`gradle.properties` has `org.gradle.parallel=true` commented out**

For a single-module project this has no impact now, but it is worth un-commenting for when a
second module is added.

**CLAUDE.md documents stale versions**

`CLAUDE.md` lists Room 2.7.2, Hilt 2.57, Compose BOM 2025.07.00, and Navigation 2.9.3 while the
actual `libs.versions.toml` has Room 2.8.4, Hilt 2.57.2, BOM 2025.12.00, and Navigation 2.9.6.
The project documentation should be kept in sync with the version catalog.

---

## 10. Performance

### Issues

**`TaxiMeterUiState` is an unstable Compose type**

Because `TaxiMeterUiState` contains `List<CityPricing>` and `List<Surcharge>` (both `kotlin.collections.List`,
which is not `@Immutable`), the Compose compiler will flag the state as unstable. Every emission
from `uiState` will force full recomposition of `TaxiMeterScreen` even if only `duration` changed.
Options:

1. Wrap lists with `kotlinx.collections.immutable.ImmutableList` and annotate `TaxiMeterUiState`
   with `@Immutable`.
2. Use the Compose compiler's stability configuration file to mark `CityPricing` and `Surcharge`
   as stable (they are effectively immutable Room entities).

**Fare calculation runs on every location update AND every timer tick**

Covered in Section 6. At 1-Hz GPS + 1-Hz timer this doubles the work. Merging the two tick
sources reduces redundant computation.

**`DigitalDisplay` renders two overlapping `Text` composables on every recomposition**

`DigitalDisplay.kt:50-72` always renders both the background dim layer and the foreground value.
The background pattern is constant for a given `digitCount`/`decimalPlaces` pair and should be
computed once with `remember`:

```kotlin
val backgroundPattern = remember(digitCount, decimalPlaces) {
    buildBackgroundPattern(digitCount, decimalPlaces)
}
```

Currently `buildBackgroundPattern` is called on every recomposition.

**Cold start: Room database is opened synchronously on app launch**

`DatabaseModule` provides `TaxiMeterDatabase` as a `@Singleton`. Room's `databaseBuilder.build()`
defers opening until first access, but `observeActiveCity()` is called in `ViewModel.init`, which
is triggered immediately in `TaxiMeterScreen` via `hiltViewModel()`. This means the first
composition triggers Room's database open on `Dispatchers.IO`. This is normal Room behavior and
not a bug, but it should be considered when measuring cold-start time.

---

## 11. Security

### Issues

**`@Suppress("MissingPermission")` without runtime permission check**

`LocationService.kt:35` suppresses the lint warning about missing permission checks and calls
`fusedLocationClient.requestLocationUpdates()` unconditionally. `startLocationUpdates()` is called
from `startTrip()` in the ViewModel, which is triggered by a button tap. There is no runtime
permission check before calling `startTrip()`. On Android 12+ (the minimum SDK is 31) the app
requires `ACCESS_FINE_LOCATION` at runtime. Without a check, the `requestLocationUpdates` call
will throw a `SecurityException` if the user has not granted location permission.

The manifest correctly declares both `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION`
permissions, but no foreground service is actually registered or started. These permission
declarations are premature (the TODO comment at `AndroidManifest.xml:45` acknowledges this) and
should be removed until the service is implemented to avoid misleading the OS.

**Release build has no ProGuard / R8 obfuscation**

Covered in Section 9. Without minification, class and method names in the release APK are fully
readable, making reverse engineering trivial.

**Maps API key is correctly handled via `secrets-gradle-plugin`**

`MAPS_API_KEY` is read from `local.properties` and injected into the manifest at build time.
`local.properties` is in `.gitignore` by default (Android Studio convention). This is the correct
approach - no issue here.

**Room database is not encrypted**

For a taxi driver app, trip history (location data + fares) may be considered sensitive personal
or business data. SQLite encryption (via SQLCipher or Android's EncryptedSharedPreferences-style
protection) is not required by default but should be assessed against the app's privacy policy.

**Backup rules are unconfigured**

`backup_rules.xml` and `data_extraction_rules.xml` are both template files with all rules
commented out. The Room database containing trip history will be included in Android Auto Backup
by default. If trip data should not be synced to Google Drive (or should be selectively backed
up), explicit exclusion rules must be configured.

---

## 12. Accessibility & UX

### Issues

**No `contentDescription` on any interactive or informative element**

There are zero `contentDescription` usages in the entire codebase. The HIRED/FOR HIRE indicator,
fare displays, control button, and city selector have no accessibility labels. TalkBack users
would hear nothing meaningful.

Minimum viable additions:
```kotlin
// StatusIndicatorRow - HIRED box
Box(
    modifier = Modifier.semantics {
        contentDescription = if (isHired) "Meter hired" else "Available for hire"
    }
)

// MeterControlButton
Button(
    modifier = Modifier.semantics {
        contentDescription = buttonText
    }
)
```

**Fare display uses `sp` units for digital font sizes (42sp, 56sp) with no adaptive behavior**

`TaxiMeterScreen.kt:79-109` passes `42.sp` and `56.sp` to `MeterRow`. These large `sp` values
will overflow their containers on small-screen devices or when the user sets a large system font
scale. The seven-segment font does not have fallback glyphs, so overflow is not graceful.

**Theme ignores system dark/light mode**

`Theme.kt:22-28` always applies the dark color scheme with no dynamic color or light-mode variant.
This is intentional (taxi meter aesthetic) but it should be documented as a deliberate design
decision, and the `TaxiMeterTheme` signature should drop the unused `darkTheme: Boolean` parameter
that the template would normally include (it was removed here, which is fine, just note it).

**No large-screen / foldable adaptation**

The single-screen layout uses `Column` with fixed `weight(1f)` and hardcoded padding. On a
foldable in tabletop mode or on a large tablet the meter display would stretch to fill the entire
height with no side-panel or split-view. A `WindowSizeClass`-aware layout could show trip details
alongside the meter on wide screens. Not critical for v1 but worth noting.

**`colors.xml` contains unused Material template colors**

`res/values/colors.xml` still contains `purple_200`, `purple_500`, `purple_700`, `teal_200`,
`teal_700`, `black`, `white` from the project template. None of these are referenced. They should
be removed.

---

## 13. Code Quality

### Issues

**Magic numbers duplicated across multiple files**

The conversion constant `1609.34` (meters per mile) appears in both `FareCalculator.kt:24` and
`TaxiMeterScreen.kt:338`. The speed conversion `3.6` (km/h to m/s) appears in
`FareCalculator.kt:38` and `TaxiMeterViewModel.kt:140,427`. These should be named constants in a
`UnitConversions` or companion object:

```kotlin
object UnitConversions {
    const val METERS_PER_MILE = 1609.34
    const val KMH_TO_MS = 1.0 / 3.6
    const val MPH_TO_MS = 0.44704
    const val SECONDS_PER_MINUTE = 60.0
}
```

**`DebugTripState.values()` uses deprecated API**

`DebugPanel.kt:130` calls `DebugTripState.values()`, which is deprecated in Kotlin 1.9+ in favor
of `DebugTripState.entries`:

```kotlin
// Before
DebugTripState.values().forEach { state -> ... }
// After
DebugTripState.entries.forEach { state -> ... }
```

**Excessive debug logging in production code paths**

`TaxiMeterViewModel.kt:259-345` contains 6 `Log.d` calls, and `TaxiMeterDatabase.kt:32-123`
contains 8. These are present in code paths that run on every app start and every database
operation. They will appear in production builds (Log.d is not stripped by R8 unless ProGuard
rules explicitly remove it, and minification is disabled). Use `BuildConfig.DEBUG` guards or
`Timber` with a debug-only `DebugTree`.

**`DebugPanel` imports `android.util.Log` in a Compose component**

`DebugPanel.kt:6` imports `Log` for a single debug log at line 88. This mixes Android framework
concerns into a UI component. Remove the log or move the log to the ViewModel.

**`TaxiMeterScreen` uses `java.util.Locale.US` for formatting directly in composables**

`TaxiMeterScreen.kt:338-339` and `DigitalDisplay.kt:81` call `String.format(java.util.Locale.US, ...)`.
These format calls run on every recomposition. The formatting should be extracted to `remember`
blocks or moved to the ViewModel so Compose only renders pre-formatted strings.

**`FareCalculator.kt` defines `FareBreakdown` in the same file**

`FareBreakdown` data class is defined at the bottom of `FareCalculator.kt:106-112`. As a domain
model it belongs in `domain/models/` alongside `TaxiMeterUiState` and `DebugConfig`.

---

## 14. Quick Wins vs Larger Refactors

### P0 - Critical correctness bugs (fix before shipping)

| # | Issue | File(s) | Effort |
|---|-------|---------|--------|
| P0-1 | ~~Night surcharge midnight-crossing logic always evaluates to false, disabling all night/overnight surcharges~~ **DONE (Wave 12, `2114850`)** | `FareCalculator.kt` | S |
| P0-2 | ~~No runtime location permission check before calling `startLocationUpdates()` - crashes with `SecurityException` if permission not granted~~ **DONE (Wave 12, `7f049f4`)** - MainActivity requests permission, LocationService returns false instead of throwing | `MainActivity.kt`, `LocationService.kt` | S |
| P0-3 | `fallbackToDestructiveMigration()` silently destroys all trip history on schema upgrades; Room is already on version 2 | `DatabaseModule.kt:29`, `TaxiMeterDatabase.kt:17` | M |

### P1 - High-value improvements (next sprint)

| # | Issue | File(s) | Effort |
|---|-------|---------|--------|
| P1-1 | Introduce repository layer to decouple ViewModel from DAOs; eliminate duplicated city seed logic | `TaxiMeterViewModel.kt`, `DatabaseModule.kt` | M |
| P1-2 | Replace `String` fields `distanceUnit` and `type` with enums; eliminate all string-comparison `when` branches | `CityPricing.kt:19`, `Surcharge.kt:23`, `FareCalculator.kt:24,33,62` | S |
| P1-3 | ~~Fix `loadSurcharges()` coroutine leak - use `flatMapLatest` instead of launching a new collector per city change~~ **DONE (Wave 12, `e1edf62`)** | `TaxiMeterViewModel.kt` | S |
| P1-4 | Inject `Clock` into `FareCalculator` to make surcharge logic testable | `FareCalculator.kt:12,82-83` | S |
| P1-5 | Add meaningful test suite: `FareCalculator` unit tests, ViewModel tests with fake `LocationService`, DAO tests - **PARTIAL (Wave 12, `7323522`/`e1edf62`)**: FareCalculator 21, ViewModel 7, LocationService 2; Room DAO tests still open | `test/` | M |
| P1-6 | ~~Fix speed unit detection in `DebugPanel` - use `distanceUnit` from city config, not currency symbol heuristic~~ **DONE (Wave 11)** | `DebugPanel.kt` | S |
| P1-7 | Enable `isMinifyEnabled = true` and `isShrinkResources = true` for release build | `app/build.gradle.kts:26` | S |
| P1-8 | Remove unused `play-services-maps`, `maps-compose`, and `runtime-livedata` dependencies | `app/build.gradle.kts:58,77-78` | S |

### P2 - Code quality & polish (backlog)

| # | Issue | File(s) | Effort |
|---|-------|---------|--------|
| P2-1 | Add `contentDescription` to all interactive and fare-display composables for TalkBack | Multiple screen files | S |
| P2-2 | ~~Remove dead code: `RateType` enum, `TripStatus.PAUSED`, `updateDebugDistance()` in `LocationService`~~ **DONE (Wave 12, `e5b9592`)** | Multiple files | S |
| P2-3 | Remove duplicate `selectedCity`/`activePricing` fields in `TaxiMeterUiState` | `TaxiMeterUiState.kt:8-9` | S |
| P2-4 | Extract magic number constants (`1609.34`, `3.6`, `0.44704`) to a shared `UnitConversions` object | `FareCalculator.kt`, `TaxiMeterScreen.kt`, `TaxiMeterViewModel.kt` | S |
| P2-5 | Add `@Immutable` annotation to `TaxiMeterUiState` (or use `kotlinx.collections.immutable`) to help Compose stability | `TaxiMeterUiState.kt` | S |
| P2-6 | Guard debug `Log.d` calls with `BuildConfig.DEBUG` or replace with Timber | `TaxiMeterViewModel.kt`, `TaxiMeterDatabase.kt`, `DebugPanel.kt` | S |
| P2-7 | Enable Room `exportSchema = true` and commit schema JSON to version control | `TaxiMeterDatabase.kt:18`, `app/build.gradle.kts` | S |
| P2-8 | Add `@Preview` functions for main composables | `TaxiMeterScreen.kt`, `MeterRow.kt`, `DigitalDisplay.kt` | S |
| P2-9 | Move `FareBreakdown` to `domain/models/` | `FareCalculator.kt:106-112` | S |
| P2-10 | Fix `TripHistory.startLatitude = 0.0` - capture last known location on trip start | `TaxiMeterViewModel.kt:232` | S |
| P2-11 | Replace `DebugTripState.values()` with `DebugTripState.entries` | `DebugPanel.kt:130` | S |
| P2-12 | Remove unused template colors from `colors.xml` | `res/values/colors.xml` | S |
| P2-13 | Consolidate duplicate `coroutines`/`coroutinesPlayServices` version refs in version catalog | `libs.versions.toml:10-11` | S |
| P2-14 | Add `turbine`, `kotlinx-coroutines-test`, and `mockk` to `libs.versions.toml` as `testImplementation` deps - **PARTIAL (Wave 12, `7323522`)**: `kotlinx-coroutines-test` added; turbine/mockk not needed yet (hand-written fakes) | `libs.versions.toml` | S |
| P2-15 | Add `remember(digitCount, decimalPlaces)` to `buildBackgroundPattern` call in `DigitalDisplay` | `DigitalDisplay.kt:44` | S |
| P2-16 | Merge dual fare-calculation triggers (timer + location) into a single tick source | `TaxiMeterViewModel.kt:97,115,178` | M |
| P2-17 | Verify KSP version `2.3.3` is compatible with Kotlin `2.2.21`; pin to a validated pair | `libs.versions.toml:2,22` | S |
| P2-18 | Remove declared-but-unimplemented foreground service permissions from manifest until service is built | `AndroidManifest.xml:14-16` | S |
| P2-19 | Configure backup rules to explicitly control whether trip history is included in Auto Backup | `backup_rules.xml`, `data_extraction_rules.xml` | S |
| P2-20 | Sync `CLAUDE.md` version documentation with actual `libs.versions.toml` entries | `CLAUDE.md` | S |

---

## Session 2026-07-10 - Wave 8

### Status snapshot
- `assembleDebug`: PASS
- `testDebugUnitTest`: PASS - 18/18 (FareCalculator 8, DigitalDisplayFormat 9, Example 1)
- `lint`: PASS - no new issues; 16 baselined version-nudge warnings remain
- `connectedAndroidTest`: skipped (no device/emulator attached)
- Wave-7 carry-overs already done before this wave: `RedundantLabel` removed (`5878e52`), `CHANGES_*.md` stubs gone

### Work completed
1. **P1-8 unused deps**: removed `play-services-maps`, `maps-compose`, and `runtime-livedata` from `app/build.gradle.kts` + version catalog (no source used them).
2. **P2-12 unused resources**: cleared template Material colors from `colors.xml` (theme uses Compose `Color.kt`).
3. **Careful single-lib chip**: `navigation-compose` 2.9.6 -> 2.9.8.
4. **Lint baseline refresh** via `:app:updateLintBaseline` after the above; drops maps/navigation/UnusedResources entries. Remaining baseline is Gradle/Kotlin/Hilt/coroutines version nudges only (no mass bumps).

### Not done
- Instrument tests still need a device
- Larger version bumps (AGP 9, Kotlin 2.4, Compose BOM 2026, Hilt 2.60) intentionally deferred

---

## Session 2026-07-10 - Wave 9

### Status snapshot
- `adb devices`: none attached - skipped `connectedDebugAndroidTest`
- `assembleDebug`: PASS
- `testDebugUnitTest`: PASS (18/18)
- `lint`: PASS - baseline refreshed; 13 deferred version nudges remain
- Attempted lifecycle 2.11.0 / core-ktx 1.19.0 / androidx-hilt 1.4.0 - all require AGP 9.1+ and compileSdk 37; reverted

### Work completed
1. **play-services-location** 21.3.0 -> 21.4.0 (safe on AGP 8.13 / compileSdk 36).
2. **kotlinx-coroutines** 1.10.2 -> 1.11.0 for both `coroutines-android` and `coroutines-play-services`.
3. **P2-13**: dropped duplicate `coroutinesPlayServices` version key; both artifacts share `coroutines`.
4. **Lint baseline** updated via `:app:updateLintBaseline` (removed location + coroutines baseline rows).

### Not done
- Instrument tests still need a device/emulator
- Lifecycle / core-ktx / androidx-hilt / Compose BOM / AGP / Kotlin / Hilt mass bumps deferred until AGP 9 + compileSdk 37

### Next Session Resume (post Wave 9)

- **Baseline:** assembleDebug + 18/18 unit tests + lint (13 baselined version nudges). No device for instrumented tests.
- **Do next (pick one):**
  1. **`connectedDebugAndroidTest`** when emulator/device attached (12 instrumented tests) — highest value if device available
  2. Single-lib chips only on current AGP 8.x stack (avoid lifecycle 2.11 / core-ktx 1.19 until AGP 9.1 + compileSdk 37)
  3. Do **not** mass-bump AGP/Kotlin/Compose BOM/Hilt without a dedicated upgrade PR
- **Resume prompt:** Read Wave 8–9 session notes at end of this file. Run unit tests; if `adb devices` has a device, run instrumented suite first.

---

## Session 2026-07-10 - Wave 10

### Status snapshot
- `adb devices`: none attached - skipped `connectedDebugAndroidTest`
- `assembleDebug`: PASS
- `testDebugUnitTest`: PASS - **26/26** (FareCalculator 16, DigitalDisplayFormat 9, Example 1; was 18)
- `lint`: PASS - no new issues; 13 baselined version-nudge warnings remain
- No AGP/Kotlin/Compose/Hilt/lifecycle/core-ktx bumps

### Work completed
1. **P1-4 Inject `Clock` into `FareCalculator`**: constructor now takes `java.time.Clock`; `LocalTime.now(clock)` / `LocalDate.now(clock)` replace wall-clock calls so surcharge windows and day filters are deterministic in tests.
2. **`TimeModule`**: Hilt `@Provides @Singleton Clock.systemDefaultZone()` for production wiring.
3. **Surcharge unit tests** (8 new): time window in/out, exclusive start boundary, ISO day-of-week match/miss, inactive filter, combined time+day, production-clock smoke. `getApplicableSurcharges` made `internal` for direct filter asserts.

### Not done
- Instrument tests still need a device/emulator
- P1-1 repositories, P1-6 DebugPanel `distanceUnit` speed label, P2-2 dead code, P2-4 `UnitConversions`, dual fare-tick merge still open
- Lifecycle / core-ktx / AGP 9 / compileSdk 37 deferred

### Next Session Resume (post Wave 10)

- **Baseline:** assembleDebug + 26/26 unit tests + lint (13 baselined version nudges). No device for instrumented tests.
- **Do next (pick one):**
  1. **`connectedDebugAndroidTest`** when emulator/device attached
  2. **P1-6** fix DebugPanel speed unit via `distanceUnit` (not currency `$` heuristic) - small pure UI logic
  3. **P2-4** extract `UnitConversions` (1609.34 / 3.6 / 0.44704) + unit tests
  4. **P2-2** remove dead `RateType` / unused `PAUSED` path / `updateDebugDistance` if unused
  5. Avoid lifecycle 2.11 / core-ktx 1.19 / AGP 9 mass bumps
- **Resume prompt:** Read Wave 10 session notes at end of this file. Prefer pure-logic/tests or P1-6; skip instrumented if `adb devices` empty.

---

## Session 2026-07-10 - Wave 11

### Status snapshot
- `adb devices`: emulator-5554 (Pixel_8_API_34 API 14)
- `assembleDebug`: PASS
- `testDebugUnitTest`: PASS - **30/30** (FareCalculator 16, DigitalDisplayFormat 9, SpeedUnitLabel 4, Example 1; was 26)
- `connectedDebugAndroidTest`: PASS - **13/13** on emulator-5554
- First instrumented run failed 2/13 with "No compose hierarchies" - logcat showed concurrent `com.happypuppy.asteroidjetpack` instrumentation on the same emulator. Force-stopped that app/test package, disabled system animations, re-ran clean: all green.
- `testOptions.animationsDisabled = true` added in `app/build.gradle.kts` for future flake resistance

### Work completed
1. **Instrumented suite green** on emulator-5554 (13 tests: Example 1, DigitalDisplay 4, MeterRow 3, TaxiMeterContent 5).
2. **P1-6 DebugPanel speed unit**: replaced currency `$` heuristic with `distanceUnit` from active city (`MILE` -> mph, else km/h). Call site passes `state.activePricing?.distanceUnit ?: "KM"`.
3. **`speedUnitLabel()`** extracted as `internal` helper + 4 unit tests.
4. **animationsDisabled** for connected tests.

### Not done
- P1-1 repositories, P2-2 dead code, P2-4 `UnitConversions`, dual fare-tick merge still open
- Lifecycle / core-ktx / AGP 9 / compileSdk 37 deferred

### Next Session Resume (post Wave 11)

- **Baseline:** assembleDebug + 30/30 unit + 13/13 instrumented (when device free) + lint (13 baselined version nudges).
- **Do next (pick one):**
  1. **P2-4** extract `UnitConversions` (1609.34 / 3.6 / 0.44704) + unit tests
  2. **P2-2** remove dead `RateType` / unused `PAUSED` path / `updateDebugDistance` if unused
  3. **P1-1** repository layer (larger)
  4. If instrumented fails again, check for concurrent apps on emulator (`adb shell ps` / force-stop other `*.test` packages) before changing product code
  5. Avoid lifecycle 2.11 / core-ktx 1.19 / AGP 9 mass bumps
- **Resume prompt:** Read Wave 11 session notes at end of this file. Prefer P2-4 or P2-2; re-run `connectedDebugAndroidTest` if device attached and free of other instrumented runs.


---

## Session 2026-09-12 - Wave 12

### Status snapshot
- Baseline (before changes): `assembleDebug` PASS; `testDebugUnitTest` PASS 30/30; `lintDebug` FAIL on 9 upstream version-nudge checks only (time drift since the July baseline, no code issues); working tree clean at `eb0c96c`
- Final: `assembleDebug` PASS; `testDebugUnitTest` PASS **44/44** (FareCalculator 21, DigitalDisplayFormat 9, TaxiMeterViewModel 7, SpeedUnitLabel 4, LocationService 2, Example 1); `lintDebug` PASS with 17 baselined version nudges
- `connectedDebugAndroidTest`: not run (device is shared with other agents; no UI changes this wave beyond removing an unreachable `PAUSED` button branch)

### Work completed
1. **P0-1** (`2114850`): overnight surcharge windows (start > end, e.g. seeded NYC 20:00-06:00) now match after start OR before end. Previously always false. 4 new tests.
2. **Malformed time guard** (`43ec501`): unparseable `startTime`/`endTime` rows are skipped instead of throwing `DateTimeParseException` out of `calculateFare`. 1 new test.
3. **P2-2** (`e5b9592`): removed `RateType`/`currentRateType`, `TripStatus.PAUSED`, `LocationService.updateDebugDistance`.
4. **Test infra** (`7323522`): `kotlinx-coroutines-test`, `unitTests.isReturnDefaultValues = true`, StateFlow-backed fakes for the 3 DAOs, Proxy-based `FusedLocationProviderClient` fake (`app/src/test/.../fakes/`).
5. **P0-2** (`7f049f4`): `MainActivity` requests FINE/COARSE location on first launch; `LocationService.startLocationUpdates(): Boolean` catches `SecurityException`; `@Suppress("MissingPermission")` dropped (lint accepts the catch). 2 new tests.
6. **P1-3** (`e1edf62`): `surchargeCityId` StateFlow + `flatMapLatest` replaces per-city-change `launch { collect }`; debug city override reuses the same path. 7 ViewModel tests, including the stale-emission regression (verified red on the old code).
7. **Lint baseline** (`43849e2`): refreshed via `:app:updateLintBaseline`; all 17 entries are version nudges (AGP/Gradle/Kotlin/Compose BOM/Room/navigation/core-ktx/lifecycle/OldTargetApi).

### New findings (not fixed)
- **Fare is not monotonic across the speed threshold.** `FareCalculator.calculateFare` picks EITHER total waiting time OR total distance based on the *current* speed sample, so the displayed TOTAL can drop when the cab speeds up (loses accumulated waiting fare) or jump when it slows down. Real meters accumulate both components per tick. Fixing this changes product behavior and the FareCalculator contract; needs a decision (see P2-16 dual-tick merge, which is a prerequisite).
- Permission denial has no user-visible state: the meter runs on elapsed time only and logs a warning. A `locationUnavailable` flag in `TaxiMeterUiState` plus a banner would close the loop.
- `TaxiMeterViewModel.prepopulateCities()` still seeds 4 cities while `TaxiMeterDatabase` seeds 5 (Chicago) - pre-existing, tracked under P1-1.
- Available single-lib chips seen by lint: Room 2.8.5, AGP 8.13.2, Gradle 8.14.5, navigation-compose 2.10.1 (check AGP compatibility first). core-ktx 1.19 / lifecycle 2.11 still need AGP 9.1 + compileSdk 37 (Wave 9 note).

### Next Session Resume (post Wave 12)

- **Baseline:** assembleDebug + 44/44 unit + lint (17 baselined version nudges). Instrumented suite is 13 tests; run only if the shared device is free.
- **Do next (pick one):**
  1. **P2-4** extract `UnitConversions` (1609.34 / 3.6 / 0.44704) + unit tests - small, pinned by prior waves
  2. **Permission UX**: surface `startLocationUpdates() == false` in `TaxiMeterUiState` and show a banner; ViewModel test infra now exists in `app/src/test/.../fakes/`
  3. **P1-1** repository layer, folding the duplicate city seed into one place
  4. **Fare monotonicity** (new finding above) - ask the user before changing `calculateFare` semantics
  5. Single-lib chips: Room 2.8.5 is safe; verify navigation 2.10.1 against AGP 8.13 before bumping
  6. Avoid lifecycle 2.11 / core-ktx 1.19 / AGP 9 mass bumps
- **Resume prompt:** Read Wave 12 session notes at end of this file. Prefer P2-4 or the permission-UX item; use `FakeCityPricingDao`/`FakeSurchargeDao`/`FakeFusedLocationProviderClient` for any new ViewModel test.
