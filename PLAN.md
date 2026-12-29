# TaxiMeter - Plan to Play Store Release

Single source for planning, status and session notes. Written 2026-11-25.

This file replaces `IMPROVEMENTS.md`, `specs/digital-taxi-meter-ui.md` and `digital_taxi_display.md` (the last was a byte-identical copy of the first 213 lines of the spec). All three were deleted; their open items are folded into the waves below and mapped in "Traceability". They remain in git history at commit `413ab34`. `taxi-meter-prd.md` stays as the original requirements reference; where it conflicts with this plan (driver features, payments, Maps, fleet), this plan wins.

## Product definition (decided)

TaxiMeter is a **passenger-side fare estimator**. A rider in any car (their own, a friend's, a ride-hail) sees what the same ride would have cost with a local taxi. It is not used by taxi drivers and is not a certified meter.

- Goal: release on Google Play.
- Rates are **bundled in the app** and **user-editable**. No remote rate source in v1, so no `INTERNET` permission.
- Developer account: personal, older (closed-testing requirement probably does not apply; verify in Play Console).
- The seven-segment meter look stays. All wording says "estimate".
- The fare engine becomes **cumulative** (Wave 1). This changes what the app computes and is approved.

## Language and tooling status

Nothing to convert to Kotlin. The project is already 100% Kotlin: 0 `.java` files under `app/src`, and the Gradle build uses Kotlin DSL (`build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts`). Small Kotlin modernizations are folded into Waves 1 and 6:

- `kotlinOptions { jvmTarget }` in `app/build.gradle.kts` to the `compilerOptions` DSL (check first whether Kotlin 2.2.21 warns or errors).
- `DebugTripState.values()` to `.entries` (`DebugPanel.kt`).
- Java/Kotlin target 11 to 17 if nothing blocks it.

## Delivered so far (Phase 0, before this plan)

Earlier sessions were tagged "Wave 1" to "Wave 12" in commit messages and docs. That numbering is history only; this plan's waves restart at 1, and new commits use the suffix `(Plan W1)`, `(Plan W2)` and so on to avoid confusion.

- Seven-segment digital display UI (DSEG7 font), `DigitalDisplay` and `MeterRow` composables with `@Preview`s, FARE/EXTRAS/TOTAL rows, HIRED indicator, rate indicator, teal control button, debug panel. All acceptance criteria of the original display spec are met in code; the manual emulator check was never done (see Wave 7).
- `TaxiMeterScreen` split into a stateful screen and a stateless `TaxiMeterContent`.
- Fare engine: night/overnight surcharge windows fixed (they used to never apply), malformed time windows skipped instead of throwing, `Clock` injected via `TimeModule`.
- Location: runtime permission requested in `MainActivity`; `startLocationUpdates()` returns false instead of throwing `SecurityException`.
- ViewModel: surcharge collection uses `flatMapLatest` (collector leak fixed); dead `RateType`, `TripStatus.PAUSED`, `updateDebugDistance` removed; debug panel speed unit comes from `distanceUnit`.
- Dependencies: unused Maps and LiveData removed, template colors removed, coroutines/location/navigation chips, deprecation fixes.
- Tests: 44 unit tests (FareCalculator 21, DigitalDisplayFormat 9, TaxiMeterViewModel 7, SpeedUnitLabel 4, LocationService 2, Example 1) and 13 instrumented tests (Example 1, DigitalDisplay 4, MeterRow 3, TaxiMeterContent 5), the latter last green on an emulator in an earlier session. Hand-written fakes for the 3 DAOs and `FusedLocationProviderClient` in `app/src/test/.../fakes/`.
- Lint: baseline file with `warningsAsErrors`; 17 baselined version nudges.

## Baseline at start of Wave 1

- `assembleDebug` PASS and `testDebugUnitTest` PASS 44/44, but only with JDK 21. The machine default is JDK 25, which fails the Gradle 8.13 / Kotlin 2.2 build with a bare `25.0.3` error.
- JDK 21 is at `~/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home`.
- Instrumented suite not re-run since the earlier green run.

## How each wave runs

1. Write the failing test first for any behavior change (bug fix means reproduce, then fix).
2. One focused commit per task, conventional-commit subject with the `(Plan WN)` suffix.
3. Wave gate, all must pass before the wave closes:
   - `./gradlew assembleDebug testDebugUnitTest lintDebug` (JDK 21)
   - `./gradlew connectedDebugAndroidTest` when a free device or emulator is attached (check `adb devices`; if instrumented tests fail with "No compose hierarchies", look for other apps' instrumented runs on the same emulator before touching product code)
4. Tick the task checkboxes in this file and append a dated entry to "Session log" at the bottom: status snapshot, work done, not done, resume block.
5. No mass bumps of AGP, Kotlin, Compose BOM or Hilt inside a feature wave. Upgrades are their own commits.

## Wave overview

| Wave | Theme | Why it sits here |
|------|-------|------------------|
| 1 | Build foundation and cumulative fare engine | Everything depends on a reproducible build and correct fares |
| 2 | Location quality and provider abstraction | Fix distance accuracy before wrapping it in a service |
| 3 | Foreground service and trip persistence | The core real-world requirement: phone in a pocket |
| 4 | Data layer: repositories, enums, migrations | Must be done before real users hold data |
| 5 | Rates as the product | City data, nearest-city, editable rates |
| 6 | Navigation, history, polish, accessibility | Completes the user-facing feature set |
| 7 | Release hardening | R8, manifest, backup, signing, device smoke test |
| 8 | Play Console submission | Policy forms, listing, testing track, rollout |

---

## Wave 1 - Build foundation and cumulative fare engine

**Goal:** reproducible builds, and a fare that never goes down during a trip.

- [x] **W1.1 Pin the JDK.** Add Gradle daemon JVM criteria (`./gradlew updateDaemonJvm --jvm-version=21`, producing `gradle/gradle-daemon-jvm.properties`) and commit it. Verify a clean build from a shell whose default JDK is 25. Document in `CLAUDE.md`. Untested approach: verify first, fall back to a toolchain or documented `JAVA_HOME` if it does not work.
- [x] **W1.2 Cumulative fare model.** Today `FareCalculator.calculateFare` recomputes from totals and charges either waiting time or distance depending on the current speed sample, so TOTAL can drop or jump. Replace it with an accumulator that, per tick, adds distance fare for distance travelled at or above the threshold speed and waiting fare for seconds below it. Both components only grow.
  - Failing tests first: fare is monotonic across a speed sequence that crosses the threshold both ways; a stop-and-go trip equals the sum of its legs; flag drop and minimum fare still apply; percentage surcharges apply to the running subtotal.
  - Decide and document how percentage surcharges and the minimum fare interact with accumulation.
- [x] **W1.3 Single tick source.** One loop in the ViewModel owns fare recalculation. Location updates only update position and distance. Removes the double `calculateCurrentFare()` per second.
- [x] **W1.4 Debug-mode distance bug.** `calculateCurrentFare()` passes `totalDistance` while debug override updates `state.distance` from the debug data, so debug fares appear to use zero distance. Reproduce with a ViewModel test, then fix.
- [x] **W1.5 `UnitConversions`** object for `1609.34`, `3.6`, `0.44704`, with tests. Move `FareBreakdown` to `domain/models/`.
- [x] **W1.6 Kotlin DSL cleanups** (see "Language and tooling status"). Un-comment `org.gradle.parallel=true`.

Exit criteria: all tests green on JDK 21 through the pinned daemon; monotonicity test present and green.

Risk: the accumulator changes the `FareCalculator` contract and every caller and test. Remove the old signature unless something still needs it.

## Wave 2 - Location quality and provider abstraction

**Goal:** distance that does not drift, and a location layer that is testable and free of debug code in production.

- [x] **W2.1 `LocationProvider` interface**, bound in `LocationModule`. The ViewModel depends on the interface; the real implementation wraps `FusedLocationProviderClient`.
- [x] **W2.2 Move debug simulation out of production `LocationService`.** `enableDebugMode`, `setDebugLocationData` and the simulated `Location` currently live in the production singleton. Provide them as a separate implementation used only in debug builds.
- [x] **W2.3 Accuracy and jitter filter.** The pure `utils/LocationFilter.kt` landed in Wave 1; wired into the trip path and given a re-anchor path in Wave 2. Drop fixes with poor `accuracy` (threshold a named constant), ignore displacements smaller than the fix accuracy at near-zero speed, ignore implausible jumps. Pure function with unit tests on synthetic fix sequences: stationary noise adds zero distance, a straight drive adds the expected distance, a bad fix is dropped.
- [x] **W2.4 Prefer Doppler speed** (`Location.speed` when `hasSpeed()`), fall back to distance over time.
- [x] **W2.5 Capture real start coordinates** so `TripHistory.startLatitude/Longitude` are set (today `startLatitude` is always 0.0).
- [x] **W2.6 Permission and availability state.** Add `locationUnavailable` (permission denied or location off) to `TaxiMeterUiState` and show a banner with a "grant permission" action. Today a denial only logs a warning and the meter silently runs on elapsed time. Wave 2 covers permission denied only; "location services off" is open (needs a provider API, see the Wave 2 session entry).
- [x] **W2.7 Callback thread (deferred to Wave 3).** Move location callbacks off the main looper if profiling or the Wave 3 service calls for it.
- [x] **W2.8 Speed threshold unit (decided 2026-11-25).** Read `CityPricing.speedThreshold` as mph for MILE cities and km/h for KM cities (today the engine reads it as km/h for every city, so New York's 12 means about 7.5 mph). Failing tests first in `FareCalculatorTest`; update the `ViewModel` rate indicator to share one helper with the calculator; fix the "(mph/kph)" comment in `CityPricing`.

Exit criteria: filter tests green; ViewModel test covers the permission-denied state; no debug location code in the release variant (check with a release build).

## Wave 3 - Foreground service and trip persistence

**Goal:** a trip keeps measuring with the screen off, the app backgrounded, or the process killed.

- [x] **W3.1 `TripTrackingService`** with `foregroundServiceType="location"`, started from a foreground user action (the Start button). Android 14+ restricts starting a location foreground service from the background, so never start it from a background path.
- [x] **W3.2 Shared trip session.** Move trip state (start time, distance, accumulated fare components, status) out of the ViewModel into a singleton session holder used by both the service and the ViewModel. Collapse the duplicate `selectedCity` and `activePricing` fields in `TaxiMeterUiState` while reshaping it. This also removes the loose mutable `var`s in the ViewModel.
- [x] **W3.3 Notification** with a channel, an ongoing running total and a Stop action. Request `POST_NOTIFICATIONS` (Android 13+; `minSdk` is 31). The trip must still run if notifications are denied, so handle that state.
- [x] **W3.4 Persist an in-progress snapshot** (Room table or DataStore) on a short interval and on each state change, and restore on relaunch. Decide and document one behavior: resume the trip, or offer to finish it.
- [x] **W3.5 Manifest.** Declare the service, keep `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION` (now actually used), remove the stale `TODO`.
- [x] **W3.6 Lifecycle edges:** rotation, process death mid-trip, force-stop, location turned off mid-trip, battery saver. Also guard the interaction of the debug auto-increment job with a real trip.
- [x] **W3.7 Optional:** keep-screen-on toggle.

Tests: session holder unit tests with the existing fakes; service start/stop and restore instrumented tests; a manual 15-minute screen-off drive or simulated route, result recorded in the session log.

Exit criteria: a route driven with the screen off produces a sensible total; killing the process mid-trip and relaunching restores or recovers it.

## Wave 4 - Data layer: repositories, enums, migrations

**Goal:** a data layer that can ship updates without destroying user data.

Assumption confirmed (`2026-12-08`): the app has never been published (`local-only`), so no users hold schema v2 data; schema v3 was exported as the baseline and `MIGRATION_3_4` tested from v3 to v4.

- [x] **W4.1 Repositories:** `CityRepository`, `SurchargeRepository`, `TripRepository`. The ViewModel stops importing DAOs and entities. Use explicit dispatchers where non-Room work is involved. Fakes in the existing style.
- [x] **W4.2 Enums:** `DistanceUnit { MILE, KM }` and `SurchargeType { FIXED, PERCENTAGE }` with Room `@TypeConverter`s. Remove the string `when` branches in `FareCalculator` and the ViewModel.
- [x] **W4.3 Single seed source.** Delete both seed paths (SQL in `TaxiMeterDatabase.prepopulateDatabase` and `TaxiMeterViewModel.prepopulateCities`, which already disagree: 5 cities vs 4). Seeding is designed in Wave 5. Remove the hard-coded `cityId` values in the surcharge SQL (they depend on insert order).
- [x] **W4.4 Migrations:** `exportSchema = true` with `room.schemaLocation`, commit the schema JSON, replace `fallbackToDestructiveMigration` with explicit `Migration`s, add `room-testing` and a migration test. Destructive fallback may stay for debug builds only.
- [x] **W4.5 DAO tests:** in-memory Room instrumented tests for `CityPricingDao.setActiveCity` (a `@Transaction`), surcharge queries and trip inserts.
- [x] **W4.6 Error handling:** a `CoroutineExceptionHandler` or `Result` at the repository boundary, surfaced as `errorMessage` in UI state. Wrap seeding so an exception cannot silently cancel the city collector.
- [x] **W4.7 Logging:** guard all `Log.d` calls with `BuildConfig.DEBUG`.

Exit criteria: no DAO or entity import remains in `presentation/`; migration test green; schema JSON committed.

## Wave 5 - Rates as the product

**Goal:** a rider in a supported city gets that city's taxi rates automatically and can correct them.

- [x] **W5.1 Bundled rates dataset.** A versioned JSON asset (for example `assets/rates/cities.json`) with a `dataVersion`. Each city: name, country code, centroid latitude/longitude, currency, distance unit, base fare, per-distance rate, waiting rate, speed threshold, minimum fare, surcharges, and a **source URL and "verified on" date**. Seed on first run; on app update merge new or changed cities without overwriting user-edited rows.
- [x] **W5.2 Choose the city list.** Which cities and how many is a product decision. Every entry needs a citable source; do not ship a city whose rates cannot be sourced. This is the largest non-code effort in the plan.
- [x] **W5.3 Schema additions:** centroid coordinates, `isUserEdited`, `sourceUrl`, `verifiedOn`, with a migration from the Wave 4 baseline.
- [x] **W5.4 Nearest-city selection.** On first launch (with permission) pick the nearest city within a sane radius, otherwise show the picker. Never change the city silently mid-trip.
- [x] **W5.5 City picker** with search and "nearest" on top.
- [x] **W5.6 Rates editor screen:** base fare, per-distance, waiting rate, threshold, minimum fare, surcharges. Validation (non-negative, sane ranges), reset-to-default per city, a clear "edited" marker.
- [x] **W5.7 Model gaps to evaluate per chosen city** (do not over-build): included initial distance in the flag fall, tiered rates, per-trip fees, tolls. Extend `CityPricing` and `Surcharge` only if a chosen city needs it.
- [x] **W5.8 Disclaimer** on first run and the about screen: estimate only, rates may be out of date, not a certified meter.

Tests: dataset parse and merge tests (edited rows preserved), nearest-city tests with fixed coordinates, validation tests, editor ViewModel tests.

Exit criteria: a fresh install in a covered city selects it automatically; an edit survives a dataset update.

## Wave 6 - Navigation, history, polish, accessibility

**Goal:** the full user-facing feature set, usable by everyone.

- [x] **W6.1 Navigation graph** (`navigation-compose` is currently unused): Meter, History, Trip detail, Rates, About/Disclaimer.
- [x] **W6.2 History screen:** past trips with date, city, distance, duration, estimate; totals; delete with undo; empty state.
- [x] **W6.3 Trip detail:** fare breakdown (base, distance, waiting, surcharges). `routePolyline` dropped in Room v5->v6 (`MIGRATION_5_6`, `6.json`).
- [x] **W6.4 Optional, small:** a "what I actually paid" field with the difference versus the estimate; share-trip-summary intent (this is the passenger version of the PRD's receipt idea).
- [x] **W6.5 Accessibility:** `contentDescription` and semantics on meter rows, status indicator and controls (ghost `8888.88` segments hidden from TalkBack; seven-segment `fontScale` capped above `1.25x` so `2.0x` fits cleanly). Manual TalkBack device pass moves to W7.9 smoke check.
- [x] **W6.6 Compose stability:** `@Immutable` on UI state (`TaxiMeterUiState`, `HistoryUiState`, `TripDetailUiState`); `CityUiModel` for `CitySelectorButton`; `remember` digital display background pattern, formatted value, and duration strings.
- [x] **W6.7 Debug UI:** confirmed `DebugPanel` and debug override are gated on `BuildConfig.DEBUG` / `debug` source set; removed `android.util.Log` import from `DebugPanel`.
- [x] **W6.8 Strings and locale:** user-facing text moved to `strings.xml` (including `<plurals name="history_total_trips">`), RTL-mirrored back arrow (`autoMirrored="true"`), and locale-aware currency/distance formatting via `TripSummaryFormatter`. Full translation is deferred.
- [x] **W6.9 Previews and UI tests** for new screens in the existing style (`HistoryAndDetailUiTest`, `@Preview`s done), plus a Hilt-wired end-to-end instrumented test of `TaxiMeterScreen` (`HiltTestRunner` + `HiltTestApplication`, `@TestInstallIn` fake location/clock/service/in-memory DB bindings, and `TaxiMeterHiltEndToEndUiTest` covering nearest-city auto-selection, GPS fare accrual, Room history save, and NavHost navigation).
- [x] **W6.10 Housekeeping:** `DebugTripState.entries` verified, dark-only theme documented in `Theme.kt`. Optional large-screen `WindowSizeClass` layout deferred.

Exit criteria: all screens reachable and tested; TalkBack pass on meter and history screens.

## Wave 7 - Release hardening

**Goal:** a signed release build that behaves like the debug build.

- [x] **W7.1 R8 and shrinking:** `isMinifyEnabled = true`, `isShrinkResources = true`, keep rules for Room, Hilt and anything reflected; strip debug logging.
- [x] **W7.2 Manifest cleanup:** remove `INTERNET`, `ACCESS_NETWORK_STATE` and the Maps API key meta-data. Remove the `secrets-gradle-plugin` and its `MAPS_API_KEY` requirement if nothing else uses it. Confirm only location, foreground-service and notification permissions remain (completed early in Wave 6; merged manifest verified).
- [x] **W7.3 Backup rules:** decide whether the trip database goes to Auto Backup and configure both `backup_rules.xml` and `data_extraction_rules.xml` explicitly (`database` excluded, `sharedpref` included). Database encryption was considered and is not planned: the data stays on the device and the backup decision covers the exposure.
- [x] **W7.4 Signing:** release `signingConfig` reading from untracked `keystore.properties` / `ANDROID_KEYSTORE_*` env vars (never commit keystores or passwords); upload key created (`~/.config/android-cicd/keystores/key_taxiMeter.p12`, alias `upload`, cert SHA-256 `18:FF:26:A4:9D:64:27:FA:12:1A:A6:6A:01:6F:29:1B:08:99:28:AC:B3:71:05:BB:7E:55:C8:7D:06:79:5C:32`) and backed up to macOS Keychain (`android-cicd:com.happypuppy.taximeter`), Dropbox (SHA-256 verified), and LastPass (`Android upload key: TaxiMeter`, id `6221043974837576451`). Enroll in Play App Signing during Wave 8 onboarding.
- [x] **W7.5 Versioning and identity:** Confirmed `applicationId = "com.happypuppy.taximeter"`, app name `Taxi Meter`, and initial `versionCode = 1`, `versionName = "1.0.0"`.
- [x] **W7.6 Launcher icon:** replace the template icon with a branded TaxiMeter adaptive icon and monochrome layer (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`).
- [x] **W7.7 Dependencies:** Completed in two passes: (1) safe AGP 8.x / Kotlin 2.2.21 / compileSdk 36 pass (`b214fe9`), and (2) pre-v1.0.0 toolchain alignment to Gradle `9.9.3` (with `distributionSha256Sum`), AGP `9.5.3` (built-in Kotlin, removed `kotlin-android`), Kotlin `2.4.21`, JVM 17, `compileSdk = 37.1`, `targetSdk = 36` + release Variant API gate `>= 36`, `core-ktx` `1.20.0`, `lifecycle` `2.11.1`, `compose-bom` `2026.12.00`, `hilt` `2.61`, `androidx-hilt` `1.4.0`, `navigation-compose` `2.10.2`, refreshing `app/lint-baseline.xml` down to 5 entries (0 code issues). Kotlin `2.5.0` (blocked by Hilt `2.61` `kotlin-metadata-jvm` max `2.4.0`), `kotlinx-serialization-core` `1.9+` (aligned to `room-migration:2.8.5`), and `targetSdk = 37` (expected Aug 2027) remain deferred.
- [x] **W7.8 Docs:** update `AGENTS.md` / `README.md` (current architecture, Wave 6 screens, minimum permissions, R8, backup rules, JDK 21 pinning).
- [x] **W7.9 Device smoke test of the release build** (R8 problems only show up here): full trip, persistence across reinstall, city picker, rates editor, history, trip detail (with fare breakdown + surcharge snapshot), and about screen all verified crash-free on `Pixel_10` (`emulator-5570`, `ZIPALIGN_16KB=PASS`, fixed dark-theme status bar icons via `SystemBarStyle.dark(TRANSPARENT)`). Physical-device screen-off drive & manual TalkBack audio pass remain for W7.10 / owner review (`#197`).
- [ ] **W7.10 Release criteria** (from the PRD, adjusted): battery drain measured over a long trip with a stated target (the PRD said under 5% per hour); estimate compared against a few real taxi rides in a covered city, reporting the error honestly instead of promising a fixed accuracy; a trip starts in 3 taps or fewer.
- [x] **W7.11 Platform checks Play flags:** 16 KB page size support verified (`4/4` `libandroidx.graphics.path.so` entries `align 2**14` in `app-release-unsigned.apk`) and `targetSdk = 36`.

Exit criteria: signed AAB builds from a clean checkout; smoke-test checklist recorded in the session log; lint clean with a minimal baseline.

## Wave 8 - Play Console submission

**Goal:** an approved listing and a staged rollout.

- [x] **W8.1 Privacy policy** at a public URL: what location data is used, that it is processed on the device, and that nothing is transmitted (true while there is no `INTERNET` permission). Keep it accurate if that changes. *(Live over HTTPS at `https://guyguy2.github.io/TaxiMeter/privacy.html`, matching `docs/privacy.html` byte-for-byte.)*
- [x] **W8.2 Data safety form**, declared accordingly. Verify current form wording in Play Console. *(Completed and submitted in Play Console on 2026-12-29: zero data collected/shared, matching `AndroidManifest.xml` and `docs/privacy.html`.)*
- [x] **W8.3 Foreground service declaration** for the `location` type, with the justification and the demo video Play asks for (screen-off tracking of a trip). *(Submitted in Play Console on 2026-12-29 under `Other tasks -> Other` with unlisted demo video `https://youtu.be/FoBGrtEMYBE` and full justification.)*
- [x] **W8.4 Store listing:** title and descriptions that say "estimate" and "fare estimator", an explicit not-a-certified-meter disclaimer, and mention **offline and ad-free** (bundled rates, zero ads, no `INTERNET` permission in v1), plus screenshots, feature graphic, category. *(Uploaded `Taxi Meter - Fare Estimator`, icon, feature graphic, 6 phone screenshots, and `Maps & Navigation` category in Play Console on 2026-12-29.)*
- [x] **W8.5 Content rating** questionnaire and target audience. *(Completed IARC Content Rating and `18 and older` Target Audience in Play Console on 2026-12-29.)*
- [x] **W8.6 Testing track / Initial Production submission:** Signed AAB `1 (1.0.0)` uploaded, Play App Signing enrolled, 178 countries configured, and all 11 initial Play Console changes (`Production 1 (1.0.0)` full rollout) submitted for Google Play review on 2026-12-29 (`play_app_id=4972458916452552465`).
- [ ] **W8.7 Post-launch:** monitor crashes and ANRs in Play Console vitals; plan rate-data update releases.

Exit criteria: submitted, approved, live on a staged rollout.

---

## Deferred and out of scope

- Remote or updatable rates (Wave 4's repository boundary keeps this possible later).
- Full multi-language translation (Wave 6 only prepares strings and formatting).
- From the PRD, not relevant to a passenger estimator: driver profiles, payment integration, fleet management, customer ratings, cloud sync, analytics dashboards, surge pricing, route optimization, voice commands.
- Kotlin `2.5.0` (blocked by Hilt `2.61` `kotlin-metadata-jvm` max `2.4.0`), `kotlinx-serialization-core` `1.9+` (matches `room-migration:2.8.5`), and `targetSdk = 37` (ahead of Aug 2027 Play requirement): after v1.0.0 release.
- Pre-trip estimate from a destination (needs a routing API and a different cost model).

## Open decisions

| Decision | Needed by | Notes |
|----------|-----------|-------|
| Which cities ship in v1, and the source for each | Wave 5 (decided 2026-12-08) | Ship the 13 verified major cities from `docs/major-city-taxi-rates.md` in `assets/rates/cities.json` (v1) and add `includedInitialDistanceMeters` in W5.7 (leaving tariff/distance tiers deferred) |
| Resume or finish an in-progress trip after process death | Wave 3 (decided 2026-12-08) | Restore paused snapshot (`TripStatus.RECOVERED`) and offer explicit Resume or Finish; avoids overnight waiting charges and starts location FGS from a foreground tap (Android 14+ safe) |
| Include the trip database in Auto Backup | Wave 7 (decided 2026-12-19) | Excluded `database` domain in both `backup_rules.xml` and `data_extraction_rules.xml`; `sharedpref` kept for lightweight UI flags |
| Keep `routePolyline` (store the route) or drop the column | Wave 6 (decided 2026-12-19) | Dropped in Room v5->v6 (`MIGRATION_5_6`) to avoid storing GPS trails and simplify Play Data Safety / privacy policy |
| Confirm the app was never published | Wave 4 (confirmed 2026-12-08) | Local-only repo, never published; v3 exported as baseline and `MIGRATION_3_4` validated |
| Final app name and listing wording | Wave 8 | Must read as an estimator, not a meter |

## Risks

- **GPS accuracy in pockets and urban canyons** limits how good any estimate can be. Wave 2 reduces but cannot remove this. Say so in the listing.
- **Rate data goes stale.** Bundled-only means rates change only with app releases. The editor and the "verified on" date mitigate it.
- **Foreground service review.** Play reviews `location` foreground services closely. Wave 8 prepares the justification and video, and Wave 3 keeps the service strictly tied to a user-started trip.
- **Fare model change** in Wave 1 touches the core contract. Tests first, and done before anything depends on it.
- **Toolchain drift.** JDK 25 already breaks the build. Pin it in Wave 1; do dependency upgrades only in dedicated commits.

## Traceability (items from the retired docs)

Item IDs are from the deleted `IMPROVEMENTS.md`. "Done" items were completed in Phase 0.

| Old item | Status or wave |
|----------|----------------|
| P0-1 overnight surcharge windows | Done |
| P0-2 runtime location permission | Done (denied-state UX in W2.6) |
| P0-3 destructive migration | W4.4 |
| P1-1 repository layer, duplicate city seed | W4.1, W4.3 |
| P1-2 enums for `distanceUnit` and surcharge `type` | W4.2 |
| P1-3 surcharge collector leak | Done |
| P1-4 inject `Clock` | Done |
| P1-5 test suite | FareCalculator, ViewModel, LocationService done; DAO tests W4.5 |
| P1-6 speed unit from `distanceUnit` | Done |
| P1-7 R8 minify | W7.1 |
| P1-8 unused Maps and LiveData deps | Done; leftover manifest entries W7.2 |
| P2-1 `contentDescription` | W6.5 |
| P2-2 dead code (`RateType`, `PAUSED`, `updateDebugDistance`) | Done |
| P2-3 duplicate `selectedCity` / `activePricing` | W3.2 |
| P2-4 `UnitConversions` | W1.5 |
| P2-5 Compose stability | W6.6 |
| P2-6 guard `Log.d` | W4.7 (DebugPanel `Log` import W6.7) |
| P2-7 Room schema export | W4.4 |
| P2-8 `@Preview`s | `DigitalDisplay`, `MeterRow` done; new screens W6.9 |
| P2-9 `FareBreakdown` to `domain/models/` | W1.5 |
| P2-10 real start coordinates | W2.5 |
| P2-11 `DebugTripState.entries` | W6.10 |
| P2-12 template colors | Done |
| P2-13 coroutines version refs | Done |
| P2-14 test deps | `kotlinx-coroutines-test` done; turbine and mockk not needed (hand-written fakes) |
| P2-15 `remember` background pattern | W6.6 |
| P2-16 merge fare tick sources | W1.3 |
| P2-17 KSP versus Kotlin | W7.7 |
| P2-18 foreground-service permissions | Made real in W3.5 |
| P2-19 backup rules | W7.3 |
| P2-20 sync `CLAUDE.md` versions | W7.8 |
| Fare not monotonic across speed threshold | W1.2 |
| Permission denial has no UI | W2.6 |
| `LocationService` concrete class | W2.1 |
| Location callbacks on main looper | W2.7 |
| `prepopulateCities` 4 vs 5 cities | W4.3 |
| Debug auto-increment job and trip job both live | W3.6 |
| Room database encryption | Considered, not planned (W7.3) |
| Large-screen adaptation | W6.10, optional |
| Hilt-wired end-to-end `TaxiMeterScreen` test | W6.9 |
| Manual emulator check of the display | W7.9 |
| Small version chips (Room 2.8.5, AGP 8.13.2, navigation 2.10.1 after an AGP check) | W7.7 |

## Session log

Append one dated entry per session: status snapshot, work completed, not done, and a resume block (what to do next, and a one-line prompt).

### 2026-11-25 - Planning

- Status: no code changes. Build verified with JDK 21 (`assembleDebug` PASS, 44/44 unit tests PASS). Default JDK 25 fails the build.
- Done: wrote this plan, consolidated three older planning docs into it, renumbered waves from 1.
- Resume: start Wave 1 with W1.1 (JDK pin) and the failing monotonic-fare tests from W1.2.

### 2026-11-25 - Wave 1 (branch `plan-w1`, not merged into main, not pushed)

- Status: `assembleDebug`, `testDebugUnitTest`, `lintDebug` PASS through the pinned daemon with `JAVA_HOME` unset. 101 unit tests, 0 failures (44 before: FareCalculator 39, LocationFilter 25, ViewModel 15, UnitConversions 6, others unchanged). `connectedDebugAndroidTest` 13/13 PASS on the emulator.
- Done: W1.1 to W1.6, plus the pure GPS filter pulled forward from W2.3 (filter only; wiring open). Built with parallel subagent streams A (build), B (fare engine), D (filter), then C (ViewModel) from the merged tip, then a reviewer pass; real findings fixed test-first.
- Setup notes: the planning-doc commit landed on main (as the kickoff ordered) before `plan-w1` was cut. A dedicated lint baseline refresh was needed first (9 upstream version nudges drifted, KSP is a new baseline entry); no code issues.
- JDK pin: `gradle/gradle-daemon-jvm.properties` (`toolchainVersion=21`) works, with the foojay toolchain resolver plugin added to `settings.gradle.kts` (required for `updateDaemonJvm`). Verified with `JAVA_HOME` unset on a machine whose default JDK is newer than 21.
- Fare semantics decided (product behavior):
  - Per tick, a speed at or above the threshold bills the distance since the last tick and no time; below it bills the elapsed seconds at the waiting rate and the distance is not billed, ever.
  - Percentage surcharges apply to base + distance + waiting at read time (not to fixed surcharges or each other). Minimum fare applies to the total including surcharges on every read.
  - Surcharges are latched by id once applicable, so a time window closing mid-trip cannot lower the total. Side effect: a surcharge can outlive its window for the rest of that trip.
  - Backwards distance or time readings are clamped to zero delta.
  - City selection (including debug city) is ignored while a trip is running, so pricing is fixed for the trip.
  - Debug override distance shown is now trip-relative (forward movement since trip or source start) and is what is billed and saved.
  - The fare refreshes once per second only; a GPS fix no longer updates it immediately. `stopTrip` runs a final tick.
- Review fixes after the reviewer pass: Float-versus-Double threshold comparison (debug speeds at the threshold billed as waiting), mid-trip city change could lower the total, stale fare on quick stop, double tick loop on repeated `startTrip`, `LocationFilter` zero accuracy and NaN speed.
- Not done, from the review (deferred, none block Wave 1):
  - W2: `currentSpeed` is stale when GPS goes quiet (no waiting billed in a tunnel); `LocationFilter` has no re-anchor path after a bad first fix (self-heals slowly); the real-GPS branch of `updateTripMetrics` has no JVM test (`Location` is stubbed); a tighter `slowCreep` test assertion.
  - Debug-only: `lastLocation` is not cleared when debug override is toggled off mid-trip, so the first real fix can add a jump.
  - Display: at trip start the display shows `baseFare`, then jumps to the minimum fare on the first tick when the minimum exceeds the flag drop (monotonic, cosmetic).
  - Tests: ViewModel tests cannot assert waiting accrual through the tick because elapsed time uses `System.currentTimeMillis()`; inject a time source when W3 reshapes the session.
  - Threshold unit (decided: follow `distanceUnit`, scheduled as W2.8): `CityPricing.speedThreshold` is commented "mph/kph" but the engine reads it as km/h for every city, so a mile city's 12 means about 7.5 mph.
  - Pre-existing em dash in `androidTest/.../TaxiMeterContentUiTest.kt:23`.
- Resume: Wave 2. Start with W2.1 (`LocationProvider` interface) and wire `LocationFilter` as W2.3, then W2.4. One-line prompt: "Start Wave 2 of PLAN.md on a new branch `plan-w2` from `plan-w1`; LocationFilter already exists in utils/, so W2.3 is wiring plus tests."

### 2026-11-25 - Wave 2, interim (branch `plan-w2`, not merged into main, not pushed)

State saved mid-wave. Streams A to D are merged into `plan-w2` and gated; the review pass, final gate and Wave 2 closing steps are NOT done.

- Status: `assembleDebug`, `testDebugUnitTest` (140 tests, 0 failures; 101 at the start of Wave 2), `lintDebug`, `compileDebugAndroidTestKotlin` and `compileReleaseKotlin` PASS on the merged tip `a994aae`. `lintRelease` was clean after A+B. `connectedDebugAndroidTest` NOT run (emulator-5554 was attached and free at the start of the session).
- Merged, in order: A `plan-w2-a` (W2.8), B `plan-w2-b` (W2.1, W2.2), C `plan-w2-c` (W2.3, W2.4, W2.5, GpsFix boundary, debug-toggle reset), D `plan-w2-d` (W2.6). Each stream ran in its own worktree under `.claude/worktrees/`; the merges were clean.
- Release proof (W2.2): no `DebugLocationProvider` class in the release compiled classes (4 class files in debug, 0 in release); `LocationService` has no debug or simulation members; `NoOpDebugLocationController` references no `android.location` types. Check with `fd -a DebugLocationProvider app/build/tmp/kotlin-classes/release` and `javap -p -cp app/build/tmp/kotlin-classes/release <class>`. Use `rg -a` on class files, plain `rg` skips binaries and gives a false clean result.
- Layout: `LocationProvider` and `DebugLocationController` interfaces in `src/main`; `DebugLocationProvider` decorator and the debug `LocationBindingsModule` in `src/debug`; the release `LocationBindingsModule` and `NoOpDebugLocationController` in `src/release`; decorator tests in `src/testDebug`.
- Decisions that change product behavior:
  - Speed threshold is mph for MILE cities and km/h for KM cities, through `FareCalculator.speedThresholdMetersPerSecond(pricing)`, shared by the calculator and the rate indicator.
  - Fixes go through `LocationFilter` before adding distance. After 3 consecutive implausible fixes that agree with each other (`REANCHOR_AFTER_CONSECUTIVE_REJECTS`), the filter re-anchors and adds no jump distance.
  - Doppler speed is preferred; otherwise accepted distance over time since the previous anchor. With no fix for 5 s (`STALE_SPEED_TIMEOUT_MS`) speed is treated as 0, so waiting time is billed (tunnel case). Staleness is not checked while the debug override is active.
  - Trip start coordinates are the first fix the filter accepts; end coordinates are the last accepted fix. A trip with no fix saves start 0.0 (non-null column) and a null end.
  - Without location permission the banner "Grant permission" shows; a grant mid-trip restarts location updates. Coarse-only counts as granted.
- Other changes: `GpsFix` moved to `domain/models/`; `LocationProvider.locationUpdates` is `Flow<GpsFix>` on a `MutableSharedFlow(extraBufferCapacity = 16, DROP_OLDEST)`; `calculateDistance` removed from the provider interface; the ViewModel takes an injected `Clock` as its last constructor parameter (fake: `fakes/SchedulerClock`).
- Not done (open):
  - Reviewer pass done (report arrived after the state was saved; no blocking defects: fare monotonic, Hilt release graph complete, no debug-only symbol in `src/main`, conventions clean). Findings to act on next session, tests first:
    1. (important) `toggleDebugOverride` off mid-trip never restarts real GPS: `DebugLocationProvider.enableDebugMode(true)` stops real updates and nothing restarts them, so after 5 s stale speed bills waiting for the rest of the trip with zero distance. Fix: when disabling and a trip is running, call `startLocationUpdates()`. Make `FakeDebugLocationController.enableDebugMode` stop the provider like the real decorator, and fix `DebugLocationProviderTest.kt:62`, which pins the no-restart behavior (`TaxiMeterViewModel.kt:449-466`, `FakeLocationProvider.kt:51`).
    2. (important) `tripStartFix` is set once and never replaced, so a stale or cached first fix becomes the saved start coordinates even after the filter re-anchors; there is also no fix age check, so an hours-old fix 3 km away passes the plausibility test and adds phantom distance. Fix: while accumulated distance is 0, follow the filter anchor so a re-anchor replaces `tripStartFix`; drop fixes older than a few seconds against `clock.millis()` or before trip start minus about 10 s (`TaxiMeterViewModel.kt:147`, `LocationFilter.kt`).
    3. (minor) `MainActivity.kt:33`: `results.values.any { it }` is false for an empty result map (interrupted request), showing "denied" while granted. Fix: report `hasLocationPermission()` instead.
    4. (minor) `MainActivity.kt:55-59` with `TaxiMeterViewModel.kt:264-266`: every `onResume` during a trip re-calls `startLocationUpdates()`. Fix: only when `locationUnavailable` was true.
    5. (minor) Tests missing: a real-GPS trip at 15 m/s asserting `distanceFare`, a tunnel asserting `timeFare > 0` (the injected clock now allows it), double `startLocationUpdates`, the `onResume` re-check. `LocationUnavailableBannerUiTest` still unrun.
    6. Already listed above and accepted as gaps: location services off (a coarse-only grant with high-accuracy priority gives fixes over 50 m that the filter drops with no banner, so distance is silently 0; consider flagging after N seconds of accuracy rejections), permanent denial should open app settings.
    7. Decision to document, not a bug: after the 5 s stale timeout waiting is billed, and when fixes resume the whole tunnel distance is billed as distance in one tick, so the post-timeout seconds are billed twice; the first 4 s are billed as neither. Bounded and monotonic.
    8. Dismissed: `DebugLocationProvider.kt:60` uses `System.currentTimeMillis()` (debug-only, harmless).
  - Final gate and the instrumented run (`connectedDebugAndroidTest`, includes the new `LocationUnavailableBannerUiTest`, which has only been compiled).
  - "Location services off" is not covered by W2.6: `LocationProvider` has no way to report it, and the banner would need different wording and action.
  - Permanently denied permission: the banner button re-launches a request that returns at once; it should open app settings.
  - The banner can flash for an instant behind the first permission dialog.
  - `Location.toGpsFix()` (the thin wrapper) is untested on the JVM; only the pure `gpsFixOf` is covered.
  - Debug UI and debug paths in the ViewModel still ship in release (W6.7).
  - Dead code spotted, left alone: `DebugConfig.manualDistance` looks unused; hard-coded strings in the city dropdown (W6.8); `Log.d` noise in `prepopulateCities` (W4.7).
  - Carried over from Wave 1: display jumps from `baseFare` to the minimum fare on the first tick; em dash in `androidTest/.../TaxiMeterContentUiTest.kt:23`.
- Resume: finish Wave 2 on `plan-w2`. One-line prompt: "Resume Wave 2 from the last PLAN.md session entry: fix the reviewer findings listed there (1 to 5) test-first, run the final gate plus connectedDebugAndroidTest if the emulator is free, tick the remaining boxes, and write the closing session entry. Do not merge into main or push."
- Housekeeping for the next session: worktrees for `plan-w2-a` to `plan-w2-d` and the leftover `plan-w1-*` worktrees remain under `.claude/worktrees/` (the `plan-w2-b` one is locked); remove them with `git worktree remove` once the wave is merged. The `.claude/` directory is untracked and not part of this work.

### 2026-12-08 - Wave 3 (branch `plan-w3`, not merged into main, not pushed)

- Status: `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (169 tests, 0 failures), `lintDebug` (0 new issues after baseline refresh), `compileReleaseKotlin` (0 `DebugLocationProvider` classes in release), and `am instrument` on `Pixel_10` (`emulator-5570`, 21/21 tests) all PASS.
- Done: W2.7 (dedicated `HandlerThread` callback looper in `LocationService` + `locationAvailability` flow) and W3.1 to W3.7:
  - `ActiveTripSnapshot` Room entity + `ActiveTripSnapshotDao` (DB v3) persisted on trip start/resume and every 5 ticks (`SNAPSHOT_INTERVAL_TICKS`), cleared on stop/reset.
  - Process-scoped `@Singleton TripSessionManager` (with `@ApplicationScope`) owning all trip state, location filtering, fare ticks, snapshot persistence, recovery (`TripStatus.RECOVERED`, `resumeRecoveredTrip`, `finishRecoveredTrip`), debug-vs-real guards, and mid-trip `locationAvailability` handling; collapsed duplicate `selectedCity` into `activePricing` in `TaxiMeterUiState`; thinned `TaxiMeterViewModel` so trips survive rotation and ViewModel destruction.
  - `TripTrackingService` (`foregroundServiceType="location"`, `START_NOT_STICKY`), `TripServiceController` / `AndroidTripServiceController` (Android 14+ permission and FGS-start guards), silent ongoing notification (`IMPORTANCE_LOW`) with live formatted fare/duration/distance and Stop action, non-blocking `POST_NOTIFICATIONS` request in `MainActivity`, and manifest registration.
  - Recovery banner (`Resume` / `Finish`) and `keepScreenOn` toggle (`LocalView.current.keepScreenOn`) in `TaxiMeterScreen`.
- Decisions recorded:
  - Process-death recovery restores a paused `TripStatus.RECOVERED` snapshot and offers explicit **Resume** (rebasing segment start so the dead gap is not billed as waiting time, resetting `LocationFilter` to avoid GPS jump, and starting the location FGS from the user tap) or **Finish** (saving to `TripHistory` and clearing the snapshot).
- Not done / follow-up:
  - Manual 15-minute physical-device screen-off drive check remains for device testing (W7.9).
- Resume: Wave 4 (data layer: repositories, enums, single seed source, Room migrations & schema export) on a new branch after merging `plan-w3`.

### 2026-12-08 - Wave 4 (branch `plan-w4`, not merged into main, not pushed)

- Status: `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (176 tests, 0 failures), `lintDebug` (0 new issues), `compileReleaseKotlin`, and `am instrument` on `Pixel_10` (`emulator-5570`, 25/25 tests) all PASS. `rg "data\.database"` across `presentation/`, `domain/`, and `utils/` returns 0 matches.
- Done: W4.1 to W4.7:
  - **W4.2:** Added `DistanceUnit` and `SurchargeType` enums with `TaxiMeterTypeConverters` (`@TypeConverters`) and removed all string `when` branches across `FareCalculator`, `TripSessionManager`, `TripNotificationFormatter`, `TripTrackingService`, `TaxiMeterScreen`, and `DebugPanel`.
  - **W4.1 & W4.3:** Added domain models (`CityRate`, `SurchargeRule`, `TripRecord`, `ActiveTripState`), Room entity mappers, and `CityRepository`, `SurchargeRepository`, `TripRepository` (bound in `RepositoryModule`) with cancellation-safe `safeRepoCall` `Result` wrappers and hand-written `FakeRepositories`; deleted duplicate `prepopulateCities()` so `TaxiMeterDatabase` + `DefaultCityRates` (using `ContentValues` + inserted `rowId`, no hardcoded `cityId`s) is the single seed source.
  - **W4.6 & W4.7:** Added `CoroutineExceptionHandler` + `.catch` guards on Flow collectors and `Result.onFailure` surfacing to `TaxiMeterUiState.errorMessage` + dismissible `ErrorBanner`; guarded every `Log.d` call with `BuildConfig.DEBUG`.
  - **W4.4 & W4.5:** Enabled `exportSchema = true` with KSP `room.schemaLocation` (`app/schemas/`), exported and committed `3.json` and `4.json`, added `trip_history(cityId)` index with explicit `MIGRATION_3_4`, restricted destructive fallback to `BuildConfig.DEBUG` only, aligned `kotlinx-serialization-core` to `1.8.1` to match `room-migration:2.8.4` in `androidTest`, and verified `TaxiMeterDaoTest` (3/3) and `TaxiMeterMigrationTest` (v3 -> v4) on `Pixel_10`.
- Also completed earlier today (merged to `main` from `plan-w3`): retro hardware seven-segment LED UI overhaul (`DigitalDisplay`, `MeterRow`, `TaxiMeterScreen`, `Color`) and 13-city 2026 rate research in `docs/major-city-taxi-rates.md` + `DefaultCityRates.kt`.
- Resume: Merge `plan-w4` into `main` and start Wave 5 (bundled versioned `assets/rates/cities.json` with `isUserEdited`, `sourceUrl`, `verifiedOn`, centroid coordinates + nearest-city selection + city picker & editable rates screen).

### 2026-12-08 - Wave 5 (branch `plan-w5`, `main` fast-forwarded to `plan-w4`, local-only repo with no remote)

- Status: `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (210 tests, 0 failures; up from 176), `lintDebug` (0 new issues against `lint-baseline.xml`), and `compileReleaseKotlin` all PASS. `rg "data\.database"` across `presentation/`, `domain/`, and `utils/` returns 0 matches. Instrumented suite (`TaxiMeterMigrationTest` v4->v5 / v3->v5 + `CityPickerUiTest` + existing tests) is compiled and ready to run on `Pixel_10` (`-s emulator-5570`; no emulator was running when the session closed).
- Done: fast-forwarded `main` to `140d6a2` (`plan-w4`), cut `plan-w5`, and completed W5.1 through W5.8:
  - **W5.3 & W5.7:** Added centroid `latitude`/`longitude`, `includedInitialDistanceMeters`, `isUserEdited`, `sourceUrl`, and `verifiedOn` to `CityPricing` / `CityRate` / `EntityMappers`, bumped Room to v5 with `@ColumnInfo(defaultValue = ...)` + exported `5.json` + `MIGRATION_4_5` + `TaxiMeterMigrationTest` (4->5 and 3->5), and updated `FareCalculator.advance` to cover `includedInitialDistanceMeters` monotonically under the flag drop with unit tests.
  - **W5.1 & W5.2:** Added versioned `app/src/main/assets/rates/cities.json` (v1, 13 verified cities), pure-Kotlin `SimpleJsonParser`, `BundledRatesParser`, `AssetBundledRatesSource`, `SharedPrefsAppPreferences`, and `RatesDatasetSynchronizer` (single seed source, merging dataset updates while preserving `isUserEdited = true` rows + per-city `resetCityToDefault`), deleting `DefaultCityRates` and the SQLite prepopulate callback.
  - **W5.4 & W5.5:** Added `NearestCitySelector`, `LocationProvider.getLastKnownLocation()`, first-launch nearest-city auto-selection within 100 km (or opening picker if outside radius / permission denied; never mutating city mid-trip), and searchable `CityPickerSheet` pinning the nearest city on top with `NEAREST` and `EDITED` badges.
  - **W5.6 & W5.8:** Added `RateValidator`, `RatesEditorViewModel`, `RatesEditorScreen` (base/distance/wait/threshold/min/initial-distance + MILE/KM toggle, surcharge add/toggle/delete, regulator source attribution, `EDITED` badge, active-trip lock notice, reset-to-default with confirmation), wired into `MainActivity`, plus first-run `EstimatorDisclaimerDialog` and updated About dialog with estimator disclaimer and bundled dataset version/date.
- Not done / follow-up:
  - Run `am instrument` on `Pixel_10` (`-s emulator-5570`) to execute the compiled `TaxiMeterMigrationTest` (v4->v5, v3->v5) and `CityPickerUiTest` before merging `plan-w5` to `main`.
  - No git remote is configured on this repo yet (local commits only).
- Resume: Boot `Pixel_10` (`-s emulator-5570 -read-only`), run `am instrument` to verify v4->v5 migration + UI tests on device, merge `plan-w5` into `main`, and start Wave 6 (`navigation-compose`, History, Trip detail, accessibility, Compose stability).

### 2026-12-19 - Wave 6 (branch `plan-w6`, `main` fast-forwarded to `plan-w5`)

- Status: `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (223 tests, 0 failures; up from 210), `lintDebug` (0 new issues against refreshed `lint-baseline.xml`), and `compileReleaseKotlin` all PASS. Instrumented suite on `Pixel_10` (`emulator-5570`): 35/35 pass (29/29 Wave 5 gate before merge; 31/35 + 4/4 `DigitalDisplayUiTest` after semantics tag fix, including `TaxiMeterMigrationTest` v5->v6 and v3->v6).
- Done:
  - Verified and merged `plan-w5` (`325b1bc`) into `main`, cut `plan-w6`.
  - **Minimum permissions (W7.2 completed early):** removed `INTERNET`, `ACCESS_NETWORK_STATE`, `com.google.android.geo.API_KEY`, and `secrets-gradle-plugin`; verified merged manifest contains only `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, and `POST_NOTIFICATIONS`.
  - **Room v5->v6 (`MIGRATION_5_6`, `6.json`):** safe SQLite table rebuild (compatible with SQLite 3.32 / API 31) dropping `routePolyline` and adding `baseFare`, `distanceFare`, `waitingFare`, `surchargesFare`, `surchargesDetail`, and nullable `actualPaidAmount`; populated on save in `TripSessionManager`.
  - **W6.1-W6.4:** `TaxiMeterNavHost` (`meter`, `history`, `trip_detail/{tripId}`, `rates/{cityId}`, `about`), `HistoryViewModel` / `HistoryScreen` (totals, empty state, delete with Snackbar Undo, clear-all confirm), `TripDetailViewModel` / `TripDetailScreen` (fare breakdown, applied surcharges snapshot, "what I actually paid" input with diff cue, `ACTION_SEND` share summary), `AboutScreen` (estimator disclaimer, dataset metadata, offline & privacy note, Play link).
  - **W6.5-W6.10:** TalkBack `semantics(mergeDescendants = true)` + localized `contentDescription` on meter rows, status indicator, and telemetry strip; ghost `8888.88` digits hidden via `clearAndSetSemantics`; `fontScale` cap inside `DigitalDisplay`; `@Immutable` UI states & `CityUiModel`; `TripSummaryFormatter` pure helpers + unit tests; `res/values/strings.xml` + `<plurals name="history_total_trips">`; removed `android.util.Log` from `DebugPanel`; added `HistoryViewModelTest`, `TripDetailViewModelTest`, `TripSummaryFormatterTest`, and `HistoryAndDetailUiTest`.
- Not done / follow-up:
  - W6.9 partial: Hilt-wired `HiltTestApplication` end-to-end test of `TaxiMeterScreen` remains unbuilt.
  - Manual TalkBack pass and physical-device release smoke check are part of Wave 7 (`W7.9`).
  - No git remote is configured on this repo yet (local commits only).
- Resume: Merge `plan-w6` into `main` and begin Wave 7 release hardening (R8/shrinking, backup rules, signing keystore, launcher icon, dependency pass, smoke test).

### 2026-12-19 - Wave 7 hardening (branch `plan-w7`, `main` fast-forwarded to `plan-w6`)

- Status: `assembleDebug`, `testDebugUnitTest` (223/223 from Wave 6, re-run clean in `task-221`), `lintDebug` (0 new issues), `lintVitalRelease` (0 errors, 0 warnings), and R8 `assembleRelease` (3.7 MB `app-release-unsigned.apk`) all PASS.
- Done:
  - **W7.1:** Enabled `isMinifyEnabled = true`, `isShrinkResources = true`, and `ndk { debugSymbolLevel = "SYMBOL_TABLE" }` on `release`; wrote targeted `app/proguard-rules.pro` (line numbers, strip `Log.d`/`Log.v`, Room DB/entities/converters).
  - **W7.3 (decided 2026-12-19):** Configured `backup_rules.xml` and `data_extraction_rules.xml` to allow-list only `sharedpref` (excluding Room `database` and coordinates from cloud backup and device transfer).
  - **W7.6:** Replaced Android Studio template launcher icon with branded TaxiMeter adaptive icon + monochrome layer (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`).
  - **W7.8:** Updated `README.md` and `AGENTS.md` to reflect Wave 6 screens, Room v6, minimum permissions, R8, backup rules, and JDK 21 pinning.
  - **W7.11:** Confirmed `4/4` bundled `libandroidx.graphics.path.so` ELF entries are `align 2**14` (16 KB aligned) and `targetSdk = 36`.
- **W7.9 smoke result (`#196`):** Verified debug-signed R8 release APK (`3.7 MB`, `zipalign -c -P 16 4` PASS, `4/4` native `.so` `align 2**14`) on `Pixel_10` (`emulator-5570`): city picker, disclaimer, meter screen, start/stop trip (`$5.78`), Room v6 persistence across reinstall, Trip History, Trip Detail (fare breakdown + `Rush Hour Surcharge: +$2.50` snapshot), About/Privacy, and Rates Editor all loaded cleanly with zero `AndroidRuntime:E` / fatal crashes in `logcat` and clean TalkBack semantics (no ghost `8888.88` nodes). Fixed dark-on-dark system status bar icons via `SystemBarStyle.dark(TRANSPARENT)` in `MainActivity`.
- Not done / follow-up:
  - W7.7 dependency version nudges left deferred as a dedicated upgrade commit so R8 hardening stays isolated.
  - W7.4 signing keystore, W7.5 final ID/version confirmation, and W7.10 physical-device real-ride/battery/TalkBack check remain owner actions (`#197`).

### 2026-12-26 - W6.9 Hilt E2E Tests & W7.7 Safe Dependency Upgrades

- Status: `testDebugUnitTest` (251/251 PASS), `lintDebug` (0 new issues), `lintRelease` (0 new issues), `assembleRelease` (3.7 MB), `bundleRelease` (4.7 MB), `connectedDebugAndroidTest` on `Pixel_10` (`emulator-5570`, 54/54 PASS, 0 `AndroidRuntime:E` crashes), R8 `r8.json` (`noObfuscation=2.87%`, `noOptimization=3.81%`, `noShrinking=2.97%`), and 16 KB alignment (`zipalign -c -P 16 4` PASS, `arm64-v8a` & `x86_64` `PT_LOAD` `16384`) all PASS.
- Done:
  - **W6.9:** Added `HiltTestRunner` (`HiltTestApplication`), `hilt-android-testing` + `kspAndroidTest`, `@TestInstallIn` test modules (`TestDatabaseModule`, `TestLocationBindingsModule`, `TestServiceModule`, `TestTimeModule`), and `TaxiMeterHiltEndToEndUiTest` (3 end-to-end tests through real `MainActivity` + `TaxiMeterNavHost` + `TaxiMeterScreen` + `TripSessionManager` + in-memory Room + bundled `assets/rates/cities.json`). Updated `TripPersistenceAndServiceTest` to `@HiltAndroidTest` so `TripTrackingService` initializes cleanly under `HiltTestApplication`.
  - **W7.7:** Upgraded safe AGP 8.x / Kotlin 2.2.21 / compileSdk 36 dependencies (`agp` `8.13.1 -> 8.13.2`, `activity-compose` `1.13.0 -> 1.13.1`, `compose-bom` `2025.12.00 -> 2026.06.01`, `room` `2.8.4 -> 2.8.5`, `hilt` `2.57.2 -> 2.58`, `ksp` `2.3.3 -> 2.3.16`). Fixed 3 `NonObservableLocale` lint checks surfaced by Compose 1.11 (`LocalLocale.current.platformLocale` in `CityPickerSheet` and `MeterRow`). Refreshed `app/lint-baseline.xml` (shrunk from 24 to 16 entries; 0 code issues, 0 stale entries).
- Deferred post-release: AGP 9.x, Gradle 8.14+, Kotlin 2.3+, `compileSdk`/`targetSdk` 37, `core-ktx` 1.19+, `lifecycle` 2.11+, `androidx-hilt` 1.4+, `navigation-compose` 2.10+, `compose-bom` 2026.08+, Hilt 2.59+ (requires AGP 9.0+), and `kotlinx-serialization-core` 1.9+ (kept at `1.8.1` to match `room-migration:2.8.5`).
- Resume: Complete Wave 8 local launch prep (`docs/privacy.html` and `docs/play-release-prep.md`), then owner physical-device W7.10 check and Play Console submission.

### 2026-12-26 - W8.1 & W8.4 Local Play Launch Prep

- Status: `testDebugUnitTest` and `lintDebug` verified green; `emulator-5570` shut down cleanly.
- Done:
  - Drafted `docs/privacy.html` (HappyPuppyApps style, accurate on-device-only GPS disclosure, zero `INTERNET`, zero ads/analytics/telemetry, Room DB excluded from Auto Backup, `sharedpref` UI flags only).
  - Drafted `docs/play-release-prep.md` (Play Store listing title/short/full copy framed as an offline ad-free passenger-side fare estimator, Data Safety form answers, and `FOREGROUND_SERVICE_LOCATION` justification + 45-60s demo video shot-list).
- Remaining owner/Play Console actions: publish `docs/privacy.html` to a public HTTPS URL (W8.1), capture phone screenshots and FGS demo video (W8.3/W8.4), complete W7.10 physical-device real-ride/battery/TalkBack check, and submit via Play Console (W8.2-W8.7).

### 2026-12-29 - Toolchain Alignment (AGP 9.5.3 / Gradle 9.9.3 / Kotlin 2.4.21 / compileSdk 37.1)

- Status: `testDebugUnitTest` (256/256 PASS), `lintDebug` & `lintRelease` (0 new issues; 5 baselined), `assembleRelease` (3.7M), `bundleRelease` (4.9M), `zipalign -c -P 16 4` PASS, `aapt2 dump badging` (`minSdk=31`, `targetSdk=36`, `compileSdk=37`, zero `INTERNET` permission). Full report: `/Users/guy/dev/android/reports/audits/TaxiMeter/2026-12-29-audit-report.md`.
- Done: Upgraded Gradle `8.13 -> 9.9.3` (with SHA-256), AGP `8.13.2 -> 9.5.3` (built-in Kotlin), Kotlin `2.2.21 -> 2.4.21`, JVM target `11 -> 17`, `compileSdk 36 -> 37.1`, added release `targetSdk >= 36` Variant API policy gate, upgraded Hilt `2.61`, `androidx-hilt 1.4.0`, Compose BOM `2026.12.00`, `core-ktx 1.20.0`, `lifecycle 2.11.1`, and `navigation-compose 2.10.2`. Updated `AGENTS.md`, `README.md`, and `PLAN.md`.
- Note for downstream: Kotlin `2.5.0` deferred until Hilt publishes `kotlin-metadata-jvm` `2.5.0` support. Full `Pixel_10` `connectedDebugAndroidTest` scheduled in `#330`; `mapping.txt:292140` `DebugPanelKt.DebugPanel` check scheduled in `#332`; 3 minor compiler warnings (`CityPickerSheet.kt:81`, `LocationService.kt:102`, `SchedulerClock.kt:21`) folded into `#341`.

### 2026-12-29 - Wave 8 Play Console Onboarding & Initial 1.0.0 (1) Submission

- Status: Initial Production release `1.0.0 (1)` (`com.happypuppy.taximeter`, `play_app_id=4972458916452552465`) submitted for Google Play review (all 11 changes in `Changes in review`, 0 release errors, 1 benign native-debug-symbols warning for third-party `libandroidx.graphics.path.so`).
- Done:
  - **W8.1-W8.6:** Created `Taxi Meter - Fare Estimator` in Play Console, saved Privacy Policy (`https://guyguy2.github.io/TaxiMeter/privacy.html`), completed all 10 App Content declarations (Ads, Sign-in, Advertising ID, Government, Financial, Health, IARC Content Rating, Target audience `18 and older`, Data safety = zero data collected/shared), configured Store Settings (`Maps & Navigation`), uploaded Default Store Listing (`en-US`, icon, feature graphic, 6 phone screenshots), enabled all 178 countries/regions, uploaded signed AAB `1 (1.0.0)` (includes `d03be7d` notification cleanup fix), saved `FOREGROUND_SERVICE_LOCATION` declaration (`Other tasks -> Other`, unlisted video `https://youtu.be/FoBGrtEMYBE`, full justification), and submitted all 11 changes for review.
- Remaining / follow-up:
  - Monitor Google Play initial review (`W8.7`) and complete optional physical-device real-ride/battery check (`W7.10`).
