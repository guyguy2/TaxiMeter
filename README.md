# TaxiMeter

A passenger-side Android fare estimator built with Kotlin, Jetpack Compose, and Material 3. Riders in any car can view a live seven-segment taxi meter display showing what a ride would cost under bundled, editable local city rates and surcharges.

> **Status:** Release hardening complete except physical-device verification (W7.10); Wave 8 Play Store submission prep in progress (see [PLAN.md](PLAN.md)). Not a certified taxi meter; all readouts are estimates only.

## Features

- **Cumulative Fare Estimation:** Monotonic distance and waiting-time fare calculation via GPS (`FusedLocationProviderClient` + `LocationFilter`) with speed-based rate switching and a foreground `TripTrackingService` so trips survive backgrounding and process death.
- **Seven-Segment Meter Display:** Classic `DSEG7` digital meter UI (`FARE`, `EXTRAS`, `TOTAL`, `HIRED`, distance, duration, and active rate indicators) alongside `Inter` typography and TalkBack-friendly semantics.
- **Bundled, Custom & Editable City Rates:** Versioned `assets/rates/cities.json` (13 verified major cities) with nearest-city auto-selection, searchable city picker, custom city creation/deletion with editable currency symbols, and full `RatesEditorScreen` (reset-to-default for bundled cities, `EDITED` indicator, active-trip lock).
- **Trip History & Detail:** `HistoryScreen` with totals and Undo delete, `TripDetailScreen` with fare breakdown, optional "What I Actually Paid" comparison, and `ACTION_SEND` share summary.
- **Offline-First & Debug Simulation:** Zero `INTERNET` permission, zero ads, and debug-only location simulation (`DebugLocationProvider`, `DebugPanel`) stripped from release builds.

## Tech Stack

- **Language & Build:** Kotlin 2.4.21, Gradle 9.9.3 Kotlin DSL, AGP 9.5.3 (built-in Kotlin), Version Catalog (`gradle/libs.versions.toml`), KSP, R8 minification & resource shrinking for release, JVM target 17, JDK 21 Gradle daemon (`gradle/gradle-daemon-jvm.properties`)
- **UI & Navigation:** Jetpack Compose, Material 3, Navigation Compose (`meter`, `history`, `trip_detail/{tripId}`, `rates/{cityId}`, `about`), AndroidX SplashScreen API
- **Architecture & DI:** Repository layer, process-scoped `TripSessionManager`, MVVM (`StateFlow`), Hilt
- **Data & Location:** Room v6 (`exportSchema = true`, explicit migrations `3->4->5->6`), Google Play Services Location, Kotlin Coroutines
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Room Migration Tests, Compose UI Tests, hand-written DAO/repository/location fakes

## Building & Testing

```bash
# Unit tests, lint, debug APK, and R8-minified release build
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease

# Instrumented Compose UI & Room migration tests (always pass an explicit emulator serial)
ANDROID_SERIAL=emulator-NNNN ./gradlew connectedDebugAndroidTest
```

## Privacy & Permissions

- **Minimum Permissions Only:** `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, and optional `POST_NOTIFICATIONS`. No `INTERNET`, `ACCESS_NETWORK_STATE`, or `ACCESS_BACKGROUND_LOCATION`.
- **On-Device Storage:** City rates, surcharges, and trip history stay on-device in Room (no GPS route trails stored; `routePolyline` dropped in Room v6).
- **Auto Backup:** `backup_rules.xml` and `data_extraction_rules.xml` exclude the Room database domain (`database`) and back up only lightweight `sharedpref` UI flags.

## License

[MIT](LICENSE)
