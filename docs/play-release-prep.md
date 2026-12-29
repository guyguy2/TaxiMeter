# Taxi Meter - Google Play Release Prep (Wave 8)

Local draft of store listing copy, Data Safety form answers, and `FOREGROUND_SERVICE_LOCATION` review justification for `com.happypuppy.taximeter` (`versionCode = 1`, `versionName = "1.0.0"`).

> **Status:** Local listing copy (`docs/store-assets/store_listing.md`, `short_desc.txt`, `full_desc.txt`, `release_notes.txt`), icon, feature graphic, and phone screenshots are finalized in `docs/store-assets/`; `docs/privacy.html` is live at `https://guyguy2.github.io/TaxiMeter/privacy.html`; and the unlisted `FOREGROUND_SERVICE_LOCATION` demo video is uploaded (`https://youtube.com/shorts/FoBGrtEMYBE`). Verify live Play Console form labels before submitting.

---

## 1. Play Store Listing Copy (W8.4)

Canonical copy lives in `docs/store-assets/`:
- [`docs/store-assets/store_listing.md`](store-assets/store_listing.md) - metadata, App Content declarations, permissions audit, and asset checklist
- [`docs/store-assets/short_desc.txt`](store-assets/short_desc.txt) - short description (`<= 80` chars)
- [`docs/store-assets/full_desc.txt`](store-assets/full_desc.txt) - full description (`<= 4,000` chars)
- [`docs/store-assets/release_notes.txt`](store-assets/release_notes.txt) - `1.0.0 (1)` release notes (`<= 500` chars)

### App Name (27 / 30 characters)

```text
Taxi Meter - Fare Estimator
```

*(Alternative concise title matching `strings.xml` `app_name`: `Taxi Meter` - 10 characters. Use `Taxi Meter - Fare Estimator` on the store listing so users and reviewers immediately recognize it as a passenger-side estimator.)*

### Short Description (71 / 80 characters)

```text
Passenger taxi fare estimator with LED display. 100% offline & ad-free.
```

### Full Description (2,999 / 4,000 characters)

See [`docs/store-assets/full_desc.txt`](store-assets/full_desc.txt) for the single source of truth.

### Listing Metadata & Visual Assets Checklist

- **Package ID:** `com.happypuppy.taximeter`
- **Category:** `Maps & Navigation` (alternative: `Travel & Local`)
- **Free / Paid:** Free, no ads, no in-app purchases
- **Content Rating:** Everyone (utility tool, no UGC, no ads, no network sharing)
- **Target Audience:** General utility (18+ / not directed to children; avoids Kids & Families policy scope because location permissions are required)
- **Privacy Policy URL (pending public hosting):** `https://guyguy2.github.io/TaxiMeter/privacy.html`
- **Store graphics in repo:**
  - `docs/store-assets/icon_512.png` (512x512, finalized from `#328`)
  - `docs/store-assets/feature_graphic_1024x500.png` (1024x500, refreshed with `#328` icon and Happy Puppy mascot)
- **Phone screenshots in `docs/store-assets/`:**
  1. `phone_01_meter_active.png` - Active trip on `TaxiMeterScreen` showing `HIRED`, amber `FARE`/`EXTRAS`, red `TOTAL`, green distance/duration telemetry, and city header.
  2. `phone_02_city_picker.png` - City picker sheet with `NEAREST` badge and bundled rate summaries.
  3. `phone_03_rates_editor.png` - `RatesEditorScreen` showing tariff inputs, surcharges, and official rate source link.
  4. `phone_04_history.png` - `HistoryScreen` showing saved trip estimates and totals summary card.
  5. `phone_05_trip_detail.png` - `TripDetailScreen` showing itemized fare breakdown and "What I Actually Paid" comparison.
  6. `phone_06_about.png` - `AboutScreen` showing estimator disclaimer, `Offline · Ad-free · No data collected` trust pill, `Rate on Google Play`, and Happy Puppy Apps logo.

---

## 2. Google Play Data Safety Form Answers (W8.2)

Verify exact current wording in Play Console (`App content -> Data safety`), using these answers that match the compiled `AndroidManifest.xml`, `backup_rules.xml`, and `data_extraction_rules.xml`:

| Play Console Prompt | Answer | Basis in Codebase |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | Per Play Data Safety policy, "collect" means transmitting data off the user's device. `AndroidManifest.xml` declares zero `INTERNET` and zero `ACCESS_NETWORK_STATE` permissions; zero ad/analytics/crash SDKs are bundled; Room `database` (trip history & coordinates) is excluded from Android Auto Backup and device transfer. |
| Is all of the user data collected by your app encrypted in transit? | *(N/A - no data collected)* | No data leaves the device. |
| Do you provide a way for users to request that their data is deleted? | *(N/A - no account/server data)* | All local data can be deleted in-app (delete single trip / Clear all trips / Reset rates) or via Android Settings / uninstall. |
| Privacy policy URL | `https://guyguy2.github.io/TaxiMeter/privacy.html` | Drafted in `docs/privacy.html`; must be live over HTTPS before Play submission. |

### Declared Permissions Audit (`app/src/main/AndroidManifest.xml`)

| Permission | Required? | Purpose |
|---|---|---|
| `ACCESS_FINE_LOCATION` | Runtime | On-device GPS distance & speed calculation during an active user-started trip; one-shot nearest-city lookup on first launch. |
| `ACCESS_COARSE_LOCATION` | Runtime | Companion permission for Android 12+ location grant flow; if approximate-only is granted, UI warns that precise location is needed for distance and falls back to time-only estimation. |
| `FOREGROUND_SERVICE` | Install | Required to run `TripTrackingService` while a trip is active. |
| `FOREGROUND_SERVICE_LOCATION` | Install + Play Console declaration | Keeps GPS distance measurement alive when the passenger locks the screen or switches apps during an active trip. |
| `POST_NOTIFICATIONS` | Optional runtime (API 33+) | Displays the ongoing trip fare notification with a one-tap Stop action; denial does not block trips. |

Explicitly **not** declared: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_BACKGROUND_LOCATION`.

---

## 3. `FOREGROUND_SERVICE_LOCATION` Declaration & Demo Video (W8.3)

### Play Console Declaration Justification (Copy-Paste Ready)

> **Core User-Facing Functionality:**
> Taxi Meter is a passenger-side taxi fare estimator. When a passenger explicitly taps "PRESS TO START" (or "Resume" on a recovered trip), the app starts `TripTrackingService` (`android:foregroundServiceType="location"`) to measure GPS distance traveled and waiting time for the live fare estimate while the ride is in progress. Passengers routinely lock their phone, put it in a pocket, or switch to another app (such as maps or messaging) during a 10 to 45 minute ride; without a location foreground service, Android suspends location updates and the distance-based fare estimate stops accruing.
>
> **User Control & Transparency:**
> - The foreground service starts strictly from an explicit foreground tap by the user (`PRESS TO START` or `Resume`), never from a background trigger or boot receiver.
> - While active, a persistent, non-dismissible notification displays the active city, live running fare estimate, elapsed duration, distance, and a one-tap "Stop" action that immediately stops the service and location updates.
> - The service uses `START_NOT_STICKY`. If the OS kills the process mid-trip, it does not auto-restart in the background; instead, the next time the user opens the app, a banner lets them explicitly choose "Resume" (foreground tap) or "Finish".
> - The app does not declare `ACCESS_BACKGROUND_LOCATION` or `INTERNET`. All location readings remain strictly on-device.
>
> **Why Alternatives Are Not Suitable:**
> Deferred/batched APIs (`WorkManager`, `JobScheduler`, or geofencing) cannot provide continuous second-by-second distance integration, speed-threshold switching between distance and waiting tariffs, or live running fare updates while the passenger's screen is off.

### Demo Video (Recorded & Uploaded - Unlisted YouTube)

- **YouTube URL (Unlisted):** `https://youtube.com/shorts/FoBGrtEMYBE` (standard watch alias: `https://youtu.be/FoBGrtEMYBE`)
- **Title:** `Taxi Meter - FOREGROUND_SERVICE_LOCATION Demo (Google Play Review)`
- **Specs:** 53.7s (`0:54`), portrait 1080x2424, H.264 30fps, recorded on `Pixel_10` with signed release APK (including `d03be7d` notification cleanup fix).
- **Verified sequence:** idle NYC meter -> explicit `PRESS TO START` + notification permission prompt -> live `HIRED` GPS accrual -> ongoing notification (`Est. $5.01`, `00:17`, `0.12 mi`) -> backgrounded Home screen continuity -> updated notification (`Est. $5.90`, `00:34`, `0.35 mi`) -> one-tap `Stop` clearing notification & location indicator immediately -> Trip History & Trip Details breakdown (`$6.36`, `0.48 mi`, `00:38`).

#### Shot-List Reference (45-60 seconds, portrait 1080p, unlisted YouTube link)

Record on a physical Android device or `Pixel_10` emulator with mock route playback (enable Android Developer Options -> Show taps so reviewers see every user gesture clearly):

1. **0:00 - 0:08 | App launch & idle state**
   - Launch `Taxi Meter`. Show the seven-segment `FOR HIRE` meter faceplate (`DIGITAL FARE ESTIMATOR - ESTIMATE ONLY`), selected city (e.g., `New York City`), and `PRESS TO START` button.
2. **0:08 - 0:16 | Explicit user start & permission**
   - Tap `PRESS TO START`. (If on fresh install, accept "While using the app" Precise Location and Notifications.)
   - Show meter transition to `HIRED`, `PRESS TO STOP`, and initial flag drop (`FARE $3.00`).
3. **0:16 - 0:28 | Live foreground fare accumulation & notification**
   - Move along a short simulated or real route (~0.3-0.5 mi) so `DISTANCE`, `DURATION`, `FARE`, and `TOTAL` increment live.
   - Pull down the Android notification shade to clearly show the persistent `New York City - Estimated fare` notification with running dollar total, distance, duration, and `Stop` action button.
4. **0:28 - 0:44 | Background / screen-off continuity (core FGS requirement)**
   - Press Home to leave Taxi Meter in the background (or briefly lock and wake the lock screen) while movement continues for ~10-15 seconds.
   - Pull down the notification shade again to demonstrate that the ongoing notification's estimated fare, distance, and duration continued updating while the app was backgrounded.
5. **0:44 - 0:55 | Immediate stop & saved trip result**
   - Tap `Stop` directly on the notification (or tap the notification to return to Taxi Meter and tap `PRESS TO STOP`).
   - Show the ongoing notification disappear immediately (confirming the foreground service stopped), then tap the Trip History icon -> open the newly saved trip to show the completed fare breakdown.
