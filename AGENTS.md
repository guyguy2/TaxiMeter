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
  - `data/database/` - Room DB (`TaxiMeterDatabase`) with `CityPricing`, `Surcharge`, and `TripHistory` entities + DAOs (`TaxiMeterDatabase.getDatabaseCallback()` seeds initial cities and surcharges).
  - `di/` - Hilt modules (`DatabaseModule`, `LocationModule`, `TimeModule`, plus variant-specific `LocationBindingsModule` in `src/debug/` and `src/release/`).
  - `domain/models/` - `TaxiMeterUiState`, `FareBreakdown`, `GpsFix`, `DebugConfig`.
  - `services/` - `LocationProvider`, `LocationService` (`FusedLocationProviderClient`; returns `false` cleanly if location permission is missing), and `DebugLocationController`.
  - `utils/` - Cumulative `FareCalculator` (injects `java.time.Clock` via `TimeModule`), `LocationFilter`, `UnitConversions`.
  - `presentation/` & `ui/theme/` - `TaxiMeterViewModel`, `TaxiMeterScreen` (stateful wrapper + stateless `TaxiMeterContent`), `DigitalDisplay` (`DSEG7` font), `MeterRow`, `DebugPanel`, Material 3 theme (`Inter` + `DSEG7`).
- **Build & Test Config (`app/build.gradle.kts`):**
  - `testOptions` sets `animationsDisabled = true` and `unitTests.isReturnDefaultValues = true`.
  - `secrets-gradle-plugin` injects `MAPS_API_KEY` from git-ignored `local.properties` into `AndroidManifest.xml`; Maps SDK dependencies are currently deferred until a map screen exists.
  - Release build currently has `isMinifyEnabled = false` (check [PLAN.md](PLAN.md) before Play release hardening).

## Testing
- **JVM unit tests (`app/src/test/`, `app/src/testDebug/`):** `FareCalculatorTest`, `LocationFilterTest`, `UnitConversionsTest`, `TaxiMeterViewModelTest`, `LocationServiceTest`, `DigitalDisplayFormatTest`, `SpeedUnitLabelTest`, `SplashThemeGuardTest`, `TypographyGuardTest`, `DebugOverrideWithDecoratorTest`, `DebugLocationProviderTest`, backed by hand-written fakes in `app/src/test/.../fakes/` (`FakeDaos`, `FakeFusedLocationProviderClient`, `FakeLocationProvider`, `GpsFixes`, `SchedulerClock`).
- **Compose UI instrumented tests (`app/src/androidTest/`):** `DigitalDisplayUiTest`, `MeterRowUiTest`, `LocationUnavailableBannerUiTest`, `TaxiMeterContentUiTest`.

## Agent Execution
- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
