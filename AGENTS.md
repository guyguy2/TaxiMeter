# TaxiMeter - AGENTS.md

> Repo-specific engineering and verification contracts (`CLAUDE.md` is a symlink to this file; workspace rules live in `/Users/guy/dev/android/AGENTS.md`).

## Project & Stack
- **Product Identity:** Passenger-side fare estimator (`com.happypuppy.taximeter`, `:app`). It lets riders estimate local taxi fares during any ride; it is not a driver tool or certified meter, so all UI copy uses "estimate" wording.
- **SDKs & Versions:** `minSdk = 31`, `targetSdk = 36`, `compileSdk = 36`, Java/Kotlin JVM target 11. See [gradle/libs.versions.toml](gradle/libs.versions.toml) for all AGP, Kotlin, Compose BOM, Room, Hilt, Location, and test dependency versions, and [README.md](README.md) for the user overview.
- **JDK Daemon Pinning:** The Gradle daemon is pinned to **JDK 21** in `gradle/gradle-daemon-jvm.properties` (Daemon JVM criteria) because Gradle 8.13 and Kotlin 2.2 fail on newer default JDKs (e.g., 25). Run `./gradlew ...` normally without setting `JAVA_HOME` to work around it; use `./gradlew updateDaemonJvm --jvm-version=<n>` if changing the daemon JDK.
- **Planning Source of Truth:** [PLAN.md](PLAN.md) is the single source for release waves, scope decisions, and session logs. Where it conflicts with [taxi-meter-prd.md](taxi-meter-prd.md), `PLAN.md` wins.

## Commands & Emulator Target
- **Unit tests & lint (`warningsAsErrors = true` with `app/lint-baseline.xml`):**
  ```bash
  ./gradlew testDebugUnitTest lintDebug assembleDebug
  ./gradlew testDebugUnitTest --tests "com.happypuppy.taximeter.utils.FareCalculatorTest"
  ```
- **Emulator verification:** Target an explicit `Pixel_10` serial (`ANDROID_SERIAL=emulator-NNNN ./gradlew connectedDebugAndroidTest` or `adb -s emulator-NNNN ...`). Never run bare `./gradlew connectedAndroidTest` or bare `adb`.

## Architecture & Repo-Specific Invariants
- **Packages (`app/src/main/java/com/happypuppy/taximeter/`):**
  - `data/database/` - Room v6 (`TaxiMeterDatabase`, `exportSchema = true`, `app/schemas/`, explicit `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`) with `CityPricing`, `Surcharge`, `TripHistory` (no `routePolyline`; stores breakdown + `actualPaidAmount`), and `ActiveTripSnapshot` entities + DAOs + `TaxiMeterTypeConverters`.
  - `data/rates/` & `data/preferences/` - Versioned `assets/rates/cities.json` parser, `RatesDatasetSynchronizer` (preserves `isUserEdited` rows), and `AppPreferences`.
  - `data/repository/` - `CityRepository`, `SurchargeRepository`, `TripRepository` with `safeRepoCall` `Result` wrappers and entity/domain mappers.
  - `di/` - Hilt modules (`CoroutinesModule`, `DatabaseModule`, `LocationModule`, `RepositoryModule`, `ServiceModule`, `TimeModule`, plus variant-specific `LocationBindingsModule` in `src/debug/` and `src/release/`).
  - `domain/models/` - `CityRate`, `SurchargeRule`, `TripRecord`, `ActiveTripState`, `TaxiMeterUiState`, `FareBreakdown`, `GpsFix`, `DebugConfig`.
  - `services/` - `LocationProvider`, `LocationService`, `DebugLocationController`, `TripSessionManager` (`@Singleton`), `TripTrackingService` (`foregroundServiceType="location"`), `TripServiceController`, `TripNotificationFormatter`.
  - `utils/` - Cumulative `FareCalculator` (injects `java.time.Clock`), `LocationFilter`, `NearestCitySelector`, `RateValidator`, `TripSummaryFormatter`, `UnitConversions`.
  - `presentation/` & `ui/theme/` - `navigation/TaxiMeterNavHost`, `screens/TaxiMeterScreen`, `viewmodels/TaxiMeterViewModel`, `rates/RatesEditorScreen`, `history/HistoryScreen` & `TripDetailScreen`, `about/AboutScreen`, `models/CityUiModel`, `components/` (`CityPickerSheet`, `DigitalDisplay`, `MeterRow`, `DebugPanel`), dark-only Material 3 theme (`Inter` + `DSEG7`).
- **Build, Permissions & Test Config (`app/build.gradle.kts`, `AndroidManifest.xml`):**
  - `testOptions` sets `animationsDisabled = true` and `unitTests.isReturnDefaultValues = true`.
  - Release build enables R8 (`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro`) with `debugSymbolLevel = "SYMBOL_TABLE"`.
  - Minimum permissions only: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS` (no `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_BACKGROUND_LOCATION`, or Maps API key).
  - Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`) excludes the Room `database` domain and includes only `sharedpref`.

## Testing
- **JVM unit tests (`app/src/test/`, `app/src/testDebug/`):** `FareCalculatorTest`, `LocationFilterTest`, `UnitConversionsTest`, `TaxiMeterViewModelTest`, `LocationServiceTest`, `DigitalDisplayFormatTest`, `SpeedUnitLabelTest`, `SplashThemeGuardTest`, `TypographyGuardTest`, `DebugOverrideWithDecoratorTest`, `DebugLocationProviderTest`, backed by hand-written fakes in `app/src/test/.../fakes/` (`FakeDaos`, `FakeFusedLocationProviderClient`, `FakeLocationProvider`, `GpsFixes`, `SchedulerClock`).
- **Compose UI instrumented tests (`app/src/androidTest/`):** `DigitalDisplayUiTest`, `MeterRowUiTest`, `LocationUnavailableBannerUiTest`, `TaxiMeterContentUiTest`.

## Agent Execution
- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
