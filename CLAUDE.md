# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is an Android taxi meter application built with Jetpack Compose that calculates taxi fares based on real-time GPS tracking. The app uses MVVM architecture with Hilt dependency injection, Room database, and Google Play Services for location tracking.

## Build Commands

```bash
# Build the project
./gradlew build

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run unit tests
./gradlew test

# Run instrumented tests
./gradlew connectedAndroidTest

# Clean build
./gradlew clean

# Generate lint report
./gradlew lint

# Run specific test class
./gradlew test --tests "com.happypuppy.taximeter.ExampleUnitTest"
```

## Architecture Overview

- **Package Structure**: `com.happypuppy.taximeter`
- **Architecture**: MVVM with Repository pattern
- **Database**: Room (SQLite) with 3 main entities: CityPricing, Surcharge, TripHistory
- **DI Framework**: Hilt
- **Location Services**: Google Play Services Location API
- **UI**: Jetpack Compose with Material 3

### Key Modules

- `data/database/`: Room database, DAOs, and entities
- `di/`: Hilt dependency injection modules (DatabaseModule, LocationModule)
- `domain/models/`: UI state models and business logic data classes
- `presentation/`: Compose screens and ViewModels
- `services/`: Background location tracking service
- `utils/`: Fare calculation engine and utilities

## Core Features

1. **Real-time fare calculation** based on distance, time, and configurable city pricing
2. **GPS location tracking** with speed detection for rate switching
3. **Multi-city pricing support** with different rate structures
4. **Surcharge system** for time-based and fixed additional charges
5. **Trip history tracking** with database persistence

## Database Schema

- **CityPricing**: City-specific fare rates (base fare, per-mile/km rates, waiting rates)
- **Surcharge**: Additional charges (night surcharge, airport fees, rush hour)
- **TripHistory**: Trip records with start/end locations and fare breakdowns

## Development Notes

- **Minimum SDK**: 31 (Android 12)
- **Target SDK**: 36
- **Kotlin version**: 2.2.0
- **Compose version**: 2025.07.00
- **JDK**: The Gradle daemon is pinned to JDK 21 via `gradle/gradle-daemon-jvm.properties` (Daemon JVM criteria). Gradle 8.13 and Kotlin 2.2 fail on newer default JDKs (for example 25). Run `./gradlew ...` normally; the launcher JDK can be any version and the daemon runs on JDK 21, found in `~/.gradle/jdks` or auto-downloaded through the foojay toolchain resolver in `settings.gradle.kts`. Do not set `JAVA_HOME` to work around it. To change the version run `./gradlew updateDaemonJvm --jvm-version=<n>`.

## Google Maps API Setup

The app requires Google Maps API key configuration:
1. Add `MAPS_API_KEY` to `local.properties`
2. The key is automatically injected via secrets-gradle-plugin into AndroidManifest.xml

## Testing Strategy

- Unit tests for fare calculation logic in `utils/FareCalculator`
- ViewModel tests for state management
- Database tests for CRUD operations
- UI tests for Compose components

## Key Dependencies

- **Room**: 2.7.2 for local database
- **Hilt**: 2.57 for dependency injection
- **Play Services Location**: 21.3.0 for GPS tracking
- **Compose Navigation**: 2.9.3 for screen navigation
- **Coroutines**: 1.10.2 for asynchronous operations

## Common Development Tasks

- To add a new city: Modify database prepopulation in `TaxiMeterDatabase.kt`
- To adjust fare calculation: Edit logic in `utils/FareCalculator.kt`
- To modify UI: Update Compose screens in `presentation/screens/`
- To add new pricing rules: Extend the `Surcharge` entity and related logic

## Product Requirements

See `taxi-meter-prd.md` for detailed product requirements including fare calculation algorithms, database schema specifications, and implementation guidelines.

## Plan and Status

See `PLAN.md` for the release plan, wave status, and session log. It is the single source for planning and progress; where it conflicts with the PRD, the plan wins.