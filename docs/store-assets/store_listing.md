# Taxi Meter - Google Play Store Listing & App Content Reference (`en-US`)

- **Package:** `com.happypuppy.taximeter`
- **App type:** App - Free
- **Category:** Maps & Navigation
- **Contact email:** `happypuppydev@gmail.com`
- **Website:** `https://github.com/guyguy2/TaxiMeter`
- **Privacy Policy URL:** `https://guyguy2.github.io/TaxiMeter/privacy.html`

> **Pending before submission:** Publish `docs/privacy.html` to a live HTTPS URL (for example GitHub Pages once the GitHub repository is published), record the `FOREGROUND_SERVICE_LOCATION` demo video, and verify live Play Console form labels.

---

## 1. Main Store Listing (`en-US`)

### App name (27 / 30 chars)
```text
Taxi Meter - Fare Estimator
```

*(Alternative concise title matching `strings.xml` `app_name`: `Taxi Meter` - 10 chars. `Taxi Meter - Fare Estimator` clarifies passenger-side estimate positioning for users and Play reviewers.)*

### Short description (71 / 80 chars)
See `short_desc.txt`.

### Full description
See `full_desc.txt`.

### Release notes for `1.0.0 (1)`
See `release_notes.txt`.

---

## 2. Play Console App Content Declarations

- **Privacy Policy:** `https://guyguy2.github.io/TaxiMeter/privacy.html` (source: `docs/privacy.html`; must be live over HTTPS before submission)
- **App Access:** All functionality is available without special access (no login or account).
- **Ads:** No, my app does not contain ads.
- **Content Rating (IARC):** Category = Utility, Productivity, Communication, or Other; all violence/sexuality/language/controlled substance/sharing/purchases questions = **No** (expected rating: Everyone / PEGI 3 / USK 0).
- **Target Audience & Content:** `18+` (general passenger utility; not directed to children, avoids Kids & Families scope because location permissions are required).
- **Data Safety:** Does your app collect or share any of the required user data types? **No** (zero `INTERNET` and `ACCESS_NETWORK_STATE` permissions; zero ad/analytics/crash SDKs; Room `database` excluded from Android Auto Backup and device transfer via `backup_rules.xml` and `data_extraction_rules.xml`).
- **News Apps:** No.
- **COVID-19 Contact Tracing and Status Apps:** No.
- **Government Apps:** No.
- **Financial Features:** My app does not provide any financial features.
- **Health Apps:** My app does not have any health features.
- **Advertising ID:** No (app does not use advertising ID).
- **Foreground Service (`FOREGROUND_SERVICE_LOCATION`):** Required justification and demo video shot-list are maintained in [`../play-release-prep.md`](../play-release-prep.md).

---

## 3. Declared Permissions Audit (`app/src/main/AndroidManifest.xml`)

- `ACCESS_FINE_LOCATION` (runtime): On-device GPS distance and speed calculation during an active user-started trip; one-shot nearest-city lookup on first launch.
- `ACCESS_COARSE_LOCATION` (runtime): Companion permission for Android 12+ location grant flow; falls back to time-only estimation if approximate-only is granted.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_LOCATION` (install + Play declaration): Keeps GPS distance estimation active when the screen locks or app backgrounds during a user-started trip.
- `POST_NOTIFICATIONS` (optional runtime, API 33+): Displays the ongoing trip fare estimate notification with a one-tap Stop action.
- Explicitly **not** declared: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_BACKGROUND_LOCATION`.

---

## 4. Store Assets Checklist (`docs/store-assets/`)

- `icon_512.png` - 512x512 opaque PNG Play Store icon (synced from finalized `#328` asset)
- `feature_graphic_1024x500.png` - 1024x500 opaque PNG banner with Happy Puppy mascot in 16:9 safe zone
- `phone_01_meter_active.png` - Active `HIRED` trip with amber `FARE`/`EXTRAS`, red `TOTAL`, green distance/duration, and city header
- `phone_02_city_picker.png` - City picker sheet with `NEAREST` badge and bundled rate summaries
- `phone_03_rates_editor.png` - `RatesEditorScreen` with tariff inputs, surcharges, and official source attribution
- `phone_04_history.png` - `HistoryScreen` with saved trip estimates and totals summary
- `phone_05_trip_detail.png` - `TripDetailScreen` with itemized fare breakdown and "What I Actually Paid" comparison
- `phone_06_about.png` - `AboutScreen` showing estimator disclaimer, trust pill, `Rate on Google Play`, and Happy Puppy Apps logo
