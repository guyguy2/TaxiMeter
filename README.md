# TaxiMeter

A passenger-side Android fare estimator built with Kotlin, Jetpack Compose, and Material 3. Riders in any car can view a live seven-segment taxi meter display showing what the trip would cost under configurable local city rates and surcharges.

> **Status:** Active development (see [PLAN.md](PLAN.md) for wave progress and release readiness tasks).

## Features

- **Real-Time Fare Estimation:** Cumulative distance and waiting-time fare calculation via GPS (`FusedLocationProviderClient`) with speed-based rate switching.
- **Seven-Segment Meter Display:** Classic `DSEG7` digital meter UI (`FARE`, `EXTRAS`, `TOTAL`, `HIRED`, and active rate indicators) alongside `Inter` typography.
- **Multi-City Pricing & Surcharges:** Local Room database pre-populated with city rate profiles (`CityPricing`) and time-window or fixed surcharges (`Surcharge`).
- **Trip History & Unit Support:** Persistent trip records (`TripHistory`) with metric/imperial unit conversion.
- **Debug Location Simulator:** Debug-build location override and panel (`DebugLocationController`, `DebugPanel`) for testing routes and speeds without moving.

## Tech Stack

- **Language & Build:** Kotlin, Gradle Kotlin DSL, Version Catalog (`gradle/libs.versions.toml`), KSP, JDK 21 Gradle daemon (`gradle/gradle-daemon-jvm.properties`)
- **UI:** Jetpack Compose, Material 3, AndroidX SplashScreen API
- **Architecture & DI:** MVVM (`StateFlow`), Hilt
- **Data & Location:** Room (SQLite), Google Play Services Location (`FusedLocationProviderClient`), Kotlin Coroutines
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Compose UI Tests, hand-written DAO & location fakes

## Building & Testing

```bash
# Unit tests, lint, and debug APK
./gradlew testDebugUnitTest lintDebug assembleDebug

# Instrumented Compose UI tests (always pass an explicit emulator serial)
ANDROID_SERIAL=emulator-NNNN ./gradlew connectedDebugAndroidTest
```

Note: `secrets-gradle-plugin` expects `MAPS_API_KEY` in `local.properties` for manifest placeholder injection (`AndroidManifest.xml`).

## Privacy & Permissions

- **Local Storage:** City rates, surcharges, and trip history are stored locally on-device in Room with no accounts or ads.
- **Location:** `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` are used to track trip distance and speed for fare estimation.
- **Network Metadata:** `INTERNET` / `ACCESS_NETWORK_STATE` permissions and `MAPS_API_KEY` metadata are declared in `AndroidManifest.xml` for future Maps integration; current rate tables are bundled locally.
