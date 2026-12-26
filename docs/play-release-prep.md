# Taxi Meter - Google Play Release Prep (Wave 8)

Local draft of store listing copy, Data Safety form answers, and `FOREGROUND_SERVICE_LOCATION` review justification for `com.happypuppy.taximeter` (`versionCode = 1`, `versionName = "1.0.0"`).

> **Status:** Local drafts ready (`docs/privacy.html`, `docs/play-release-prep.md`). Publish `docs/privacy.html` to a public HTTPS URL (for example GitHub Pages), capture phone screenshots + FGS demo video, and verify live Play Console form labels before submitting.

---

## 1. Play Store Listing Copy (W8.4)

### App Name (27 / 30 characters)

```text
Taxi Meter - Fare Estimator
```

*(Alternative concise title matching `strings.xml` `app_name`: `Taxi Meter` - 10 characters. Use `Taxi Meter - Fare Estimator` on the store listing so users and reviewers immediately recognize it as a passenger-side estimator.)*

### Short Description (78 / 80 characters)

```text
Offline, ad-free passenger taxi fare estimator with classic LED meter display.
```

### Full Description (2,415 / 4,000 characters)

```text
See what your ride would cost with a local taxi - right from the passenger seat.

Taxi Meter is a passenger-side taxi fare estimator with a classic seven-segment LED digital meter display. Whether you are riding in a friend's car, comparing a ride-hail quote, or following along in a cab, Taxi Meter estimates your local fare in real time using on-device GPS and bundled city rate schedules.

IMPORTANT DISCLAIMER
Taxi Meter is a passenger-side fare estimator for reference only. It is NOT a certified taxi meter and is not intended for commercial driver billing. Estimates depend on device GPS accuracy (which can vary inside pockets, tunnels, or dense urban areas) and bundled city tariffs that may be out of date or exclude tolls, tips, airport fees, or special tariff tiers. Always verify or customize your city's rates before relying on an estimate.

OFFLINE, AD-FREE, AND PRIVATE BY DESIGN
- 100% offline: declares zero INTERNET permission and makes zero network requests.
- Zero ads, zero subscriptions, zero accounts, and zero analytics or tracking SDKs.
- All GPS readings stay strictly on your device. No GPS route trails or polylines are saved.
- Local trip history stays on your device and is excluded from cloud Auto Backup.

KEY FEATURES
- Classic Seven-Segment Display: High-contrast dark hardware faceplate with FARE, EXTRAS, TOTAL, HIRED / FOR HIRE, active rate indicator, distance, and elapsed duration.
- Monotonic Cumulative Fare Engine: Tracks distance at or above the city speed threshold and waiting time below it, so estimates never drop mid-trip.
- Screen-Off Trip Tracking: A user-started location foreground service keeps measuring when your phone locks or you switch apps, with a live ongoing notification and one-tap Stop control.
- 13 Bundled Major Cities: New York City, San Francisco, Chicago, Los Angeles, Boston, Washington, D.C., Seattle, Las Vegas, Miami, London, Tokyo, Paris, and Toronto - with nearest-city auto-selection and regulator source attribution.
- Full Rate & Surcharge Editor: Customize base fare, per-mile or per-km rate, waiting rate, speed threshold, minimum fare, included initial distance, and fixed or percentage surcharges, with one-tap reset to bundled defaults.
- Trip History & Comparison: Review saved fare breakdowns, record "What I Actually Paid" to see the difference versus the estimate, and share a plain-text trip summary via Android's share sheet.
```

### Listing Metadata & Visual Assets Checklist

- **Package ID:** `com.happypuppy.taximeter`
- **Category:** `Maps & Navigation` (alternative: `Travel & Local`)
- **Free / Paid:** Free, no ads, no in-app purchases
- **Content Rating:** Everyone (utility tool, no UGC, no ads, no network sharing)
- **Target Audience:** General utility (18+ / not directed to children; avoids Kids & Families policy scope because location permissions are required)
- **Privacy Policy URL (pending public hosting):** `https://guyguy2.github.io/TaxiMeter/privacy.html`
- **Existing store graphics in repo:**
  - `docs/store-assets/icon_512.png` (512x512)
  - `docs/store-assets/feature_graphic_1024x500.png` (1024x500)
- **Screenshots to capture before submission (phone 16:9 / 9:16, minimum 2, recommended 5-6):**
  1. Active trip on `TaxiMeterScreen` showing `HIRED`, amber `FARE`/`EXTRAS`, red `TOTAL`, green distance/duration telemetry, and city header.
  2. Idle `FOR HIRE` meter screen with city picker sheet open (`NEAREST` badge + rate summaries).
  3. `RatesEditorScreen` showing tariff inputs, surcharges, and official rate source link.
  4. `HistoryScreen` showing saved trip estimates and totals summary card.
  5. `TripDetailScreen` showing itemized fare breakdown and "What I Actually Paid" comparison.
  6. `AboutScreen` showing estimator disclaimer and `Offline · Ad-free · No data collected` badge.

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

### Demo Video Shot-List (45-60 seconds, portrait 1080p, unlisted YouTube link)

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
