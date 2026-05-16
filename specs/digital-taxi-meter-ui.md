# Feature: Digital Taxi Meter Display UI

## Feature Description
Transform the existing taxi meter UI into a professional, retro-style digital display that resembles classic taxi meters seen in real cabs. The UI will feature seven-segment LCD-style digits with a characteristic red/orange glow effect on a dark background, displaying FARE, EXTRAS, and TOTAL amounts. The design mimics the aesthetic of traditional NYC taxi meters with their distinctive amber/red LED displays.

Key visual elements from the reference image:
- Dark/black background for high contrast
- Large seven-segment style digits in amber/orange/red colors
- Clear labels (FARE $, EXTRAS $, TOTAL $) in white/gray
- Teal/cyan accent button ("PRESS TO TIME OFF")
- Rate indicator showing current rate mode
- HIRED status indicator

## User Story
As a taxi driver or fare estimator
I want a taxi meter that looks like a real commercial meter with digital LED-style digits
So that passengers can easily read the fare and the app feels authentic and professional

## Problem Statement
The current UI uses standard Material Design text rendering which doesn't capture the authentic taxi meter aesthetic. Real taxi meters use distinctive seven-segment LED displays that are instantly recognizable and provide a professional, familiar experience for both drivers and passengers. The current green-on-dark-gray design lacks the visual impact and authenticity of traditional taxi meters.

## Solution Statement
Implement a custom seven-segment digital font display system using Jetpack Compose Canvas drawing or a custom digital font. The UI will be restructured to match the classic taxi meter layout with:
1. Stacked display rows for FARE, EXTRAS, and TOTAL
2. Custom seven-segment digit rendering in amber/orange colors
3. A "HIRED/FOR HIRE" status indicator
4. Rate indicator showing current pricing mode (Rate 1, Rate 2, etc.)
5. Control button styled as the classic teal "TIME OFF" button
6. Maintain all existing functionality (city selection, pricing database, GPS tracking)

## Relevant Files
Use these files to implement the feature:

- `app/src/main/java/com/happypuppy/taximeter/presentation/screens/TaxiMeterScreen.kt` - Main screen to be redesigned with digital display components
- `app/src/main/java/com/happypuppy/taximeter/ui/theme/Color.kt` - Add new taxi meter color palette (amber, orange-red digits, teal accents)
- `app/src/main/java/com/happypuppy/taximeter/ui/theme/Type.kt` - Define typography for digital display (if using font approach)
- `app/src/main/java/com/happypuppy/taximeter/ui/theme/Theme.kt` - Update theme with taxi meter specific styling
- `app/src/main/java/com/happypuppy/taximeter/domain/models/TaxiMeterUiState.kt` - Add extras amount field for separate tracking
- `app/src/main/java/com/happypuppy/taximeter/presentation/viewmodels/TaxiMeterViewModel.kt` - Update to track extras separately from base fare
- `app/src/main/java/com/happypuppy/taximeter/utils/FareCalculator.kt` - Ensure fare breakdown supports extras display
- `app/src/main/java/com/happypuppy/taximeter/data/database/entities/CityPricing.kt` - Reference for understanding pricing structure
- `app/src/main/java/com/happypuppy/taximeter/data/database/entities/Surcharge.kt` - Reference for extras/surcharges data

### New Files
- `app/src/main/java/com/happypuppy/taximeter/presentation/components/DigitalDisplay.kt` - Custom seven-segment digit composable component
- `app/src/main/java/com/happypuppy/taximeter/presentation/components/MeterRow.kt` - Composable for each meter row (label + digits)
- `app/src/main/res/font/dseg7_classic_regular.ttf` - Seven-segment digital font (DSEG font family, open source)

## Implementation Plan

### Phase 1: Foundation
Set up the digital display infrastructure by adding the seven-segment font and defining the taxi meter color palette. Create the base composable components for rendering digital digits.

### Phase 2: Core Implementation
Build the main digital display components:
1. Create the `DigitalDisplay` composable that renders numbers in seven-segment style
2. Create the `MeterRow` composable that combines label and digital display
3. Restructure `TaxiMeterScreen` with the new stacked layout (FARE, EXTRAS, TOTAL)
4. Add the HIRED/FOR HIRE status indicator
5. Style the control button with the teal taxi meter aesthetic

### Phase 3: Integration
Integrate the new UI with existing business logic:
1. Wire up fare breakdown to display FARE (base + distance), EXTRAS (surcharges), and TOTAL
2. Add rate indicator showing current pricing tier
3. Ensure city selection still works seamlessly
4. Maintain debug panel functionality
5. Test with all existing cities in the database

## Step by Step Tasks

### Step 1: Add Digital Font Resource
- Download DSEG7 Classic font (open source, free for commercial use)
- Create `app/src/main/res/font/` directory if it doesn't exist
- Add the TTF file as `dseg7_classic_regular.ttf`
- Verify font loads correctly in Android

### Step 2: Update Color Palette
- Edit `app/src/main/java/com/happypuppy/taximeter/ui/theme/Color.kt`
- Add taxi meter specific colors:
  - `MeterDigitAmber` - Primary digit color (amber/orange-red like #FF6B00 or #FF4400)
  - `MeterDigitDim` - Dimmed segment color for "off" segments
  - `MeterBackground` - Deep black (#000000 or #0A0A0A)
  - `MeterLabelWhite` - Label text color
  - `MeterButtonTeal` - Control button color (#00CED1 or similar)
  - `MeterHiredGreen` - HIRED indicator color

### Step 3: Create DigitalDisplay Composable
- Create new file `app/src/main/java/com/happypuppy/taximeter/presentation/components/DigitalDisplay.kt`
- Implement composable that:
  - Uses the DSEG7 font family
  - Displays a number with configurable decimal places
  - Shows dimmed "8.88" background for authentic LED effect
  - Supports configurable digit count (e.g., 4 digits for values up to 9999.99)
  - Uses the amber/orange-red color for lit segments

### Step 4: Create MeterRow Composable
- Create new file `app/src/main/java/com/happypuppy/taximeter/presentation/components/MeterRow.kt`
- Implement composable that combines:
  - Label text on the left (e.g., "FARE $")
  - DigitalDisplay on the right
  - Proper spacing and alignment
  - Consistent row height

### Step 5: Update TaxiMeterUiState
- Edit `app/src/main/java/com/happypuppy/taximeter/domain/models/TaxiMeterUiState.kt`
- Add fields for separated display values:
  - `displayFare: Double` - Base fare + distance fare (before extras)
  - `displayExtras: Double` - Surcharges/extras amount
  - `displayTotal: Double` - Total fare (already exists as currentFare)
  - `isHired: Boolean` - Whether meter is in HIRED mode
  - `currentRateNumber: Int` - Rate tier (1, 2, 3, etc.) for display

### Step 6: Update ViewModel for Display Values
- Edit `app/src/main/java/com/happypuppy/taximeter/presentation/viewmodels/TaxiMeterViewModel.kt`
- Update `calculateCurrentFare()` to populate:
  - `displayFare` from fareBreakdown (baseFare + distanceFare + timeFare)
  - `displayExtras` from fareBreakdown.surcharges
  - `displayTotal` remains as totalFare
- Update `isHired` based on trip status (IN_PROGRESS = hired)
- Calculate `currentRateNumber` based on speed/pricing tier

### Step 7: Redesign TaxiMeterScreen Layout
- Edit `app/src/main/java/com/happypuppy/taximeter/presentation/screens/TaxiMeterScreen.kt`
- Replace current layout with taxi meter design:
  - Remove Card-based layout
  - Add three MeterRow components stacked vertically (FARE, EXTRAS, TOTAL)
  - Add HIRED/FOR HIRE indicator at top
  - Add Rate indicator (Rate 1, Rate 2, etc.)
  - Style control button with teal color and "PRESS TO TIME OFF" or equivalent text
  - Keep city selector but style it to match theme
  - Move debug panel to bottom or collapsible section

### Step 8: Add Status Indicators
- Add HIRED/FOR HIRE text indicator that:
  - Shows "HIRED" in green when trip is in progress
  - Shows "FOR HIRE" or blank when idle
- Add Rate indicator showing current rate tier
- Position these at the bottom of the meter display

### Step 9: Style Control Button
- Update the START/STOP/RESET button to match taxi meter aesthetic:
  - Use teal/cyan background color
  - Rounded rectangle shape
  - Text like "PRESS TO START" / "PRESS TO TIME OFF" / "RESET"
  - Proper sizing for touch targets

### Step 10: Update Theme
- Edit `app/src/main/java/com/happypuppy/taximeter/ui/theme/Theme.kt`
- Force dark theme for taxi meter aesthetic
- Update color scheme to use taxi meter colors
- Ensure proper contrast ratios

### Step 11: Write Unit Tests
- Add tests for DigitalDisplay formatting logic
- Test that fare breakdown correctly splits into FARE, EXTRAS, TOTAL
- Test rate number calculation
- Test HIRED status transitions

### Step 12: Run Validation Commands
- Build the project and verify no compilation errors
- Run existing unit tests to ensure no regressions
- Manual testing on emulator to verify visual appearance

## Testing Strategy

### Unit Tests
- `DigitalDisplayTest.kt` - Test number formatting (decimal places, leading zeros)
- `TaxiMeterViewModelTest.kt` - Test display value calculations (fare/extras/total split)
- `FareCalculatorTest.kt` - Verify existing fare breakdown logic (should already exist)

### Integration Tests
- Test that city selection updates display correctly
- Test that trip start/stop updates HIRED status
- Test that surcharges appear in EXTRAS display

### Edge Cases
- Very large fare amounts (9999.99+) - ensure display handles overflow gracefully
- Zero extras - display should show 0.00
- Currency formatting for different cities (Yen has no decimals typically)
- Negative values should never occur but handle gracefully
- Font loading failure - fallback to monospace system font

## Acceptance Criteria
- [ ] Meter displays numbers in seven-segment digital font style
- [ ] Three distinct rows showing FARE, EXTRAS, and TOTAL amounts
- [ ] Digit color is amber/orange-red matching reference image aesthetic
- [ ] Background is dark/black for high contrast
- [ ] HIRED indicator shows when trip is in progress
- [ ] Rate indicator shows current pricing tier
- [ ] Control button styled with teal color matching taxi meter aesthetic
- [ ] City selection remains functional and styled appropriately
- [ ] All existing functionality works (GPS tracking, fare calculation, trip history)
- [ ] Debug panel remains accessible in debug builds
- [ ] App builds without errors
- [ ] All existing unit tests pass

## Validation Commands
Execute every command to validate the feature works correctly with zero regressions.

- `./gradlew clean` - Clean build artifacts
- `./gradlew assembleDebug` - Build debug APK to verify compilation
- `./gradlew test` - Run unit tests to validate no regressions
- `./gradlew lint` - Check for code quality issues
- `./gradlew connectedAndroidTest` - Run instrumented tests (if device available)

## Notes
- The DSEG font family is open source (SIL Open Font License) and specifically designed for seven-segment displays. Download from: https://github.com/keshikan/DSEG
- Alternative approach: Instead of using a font, the seven-segment display could be drawn using Canvas paths. This would give more control over segment styling (glow effects, segment gaps) but requires more code.
- The reference image shows a "Rate 1" indicator - this corresponds to the base rate vs. waiting rate in the existing pricing model
- Consider adding a subtle glow effect using `shadow()` modifier to enhance the LED appearance
- The "EXTRAS" amount maps to the surcharges from the existing fare breakdown
- Future enhancement: Add subtle scan line effect or CRT-style shader for extra authenticity

## Session 2026-05-16 Progress

### Status snapshot
- Build: `./gradlew assembleDebug` PASSES.
- Unit tests: `./gradlew test` PASSES — 18/18 tests across 3 classes.
- Lint: pre-existing `Instantiatable` error on `MainActivity` (false positive against `ComponentActivity` + `@AndroidEntryPoint`); not introduced by this session.

### Spec implementation status
Steps 1-10 of the implementation plan were already complete in the baseline commit (`0d8d66f`):

- Step 1: `app/src/main/res/font/dseg7_classic_regular.ttf` is in place.
- Step 2: `ui/theme/Color.kt` defines `MeterDigitAmber`, `MeterDigitRed`, `MeterDigitDim`, `MeterBackground`, `MeterPanelBackground`, `MeterLabelWhite`, `MeterLabelGray`, `MeterButtonTeal`, `MeterHiredGreen`, `MeterForHireRed`.
- Step 3: `presentation/components/DigitalDisplay.kt` renders via DSEG7 with a dimmed `8.88` background layer.
- Step 4: `presentation/components/MeterRow.kt` combines label + digital display.
- Step 5: `domain/models/TaxiMeterUiState.kt` exposes `displayFare`, `displayExtras`, `displayTotal`, `isHired`, `currentRateNumber`.
- Step 6: `presentation/viewmodels/TaxiMeterViewModel.kt` populates the display fields from `FareBreakdown` and computes `currentRateNumber` from speed vs. threshold.
- Steps 7-9: `presentation/screens/TaxiMeterScreen.kt` shows stacked FARE / EXTRAS / TOTAL rows, HIRED indicator, Rate indicator, and the teal control button.
- Step 10: `ui/theme/Theme.kt` forces a dark scheme for the taxi-meter aesthetic.

### Work completed this session (Step 11)
- Made `formatDigitalValue` and `buildBackgroundPattern` `internal` in `DigitalDisplay.kt` so the LED formatting can be unit-tested without Compose.
- Added `app/src/test/java/com/happypuppy/taximeter/presentation/components/DigitalDisplayFormatTest.kt` (9 tests) covering blank-segment padding, zero rendering, full-width display, decimal rounding, zero-decimal output, overflow behavior, background pattern shape, and width parity between value and background pattern.
- Added `app/src/test/java/com/happypuppy/taximeter/utils/FareCalculatorTest.kt` (8 tests) covering base fare flag drop, distance-rate path above speed threshold, waiting-rate path below threshold, fixed and percentage surcharges, the FARE/EXTRAS/TOTAL display split used by the digital meter rows, minimum fare enforcement, and the KM pricing path.

### Acceptance criteria
All boxes from the spec's acceptance criteria are met by the existing implementation plus the new tests, except the one Lint-related caveat noted above.

### Not done / out of scope this session
- Step 12 manual emulator verification (no device attached in this environment).
- `connectedAndroidTest` not run (no device).
- Pre-existing `MainActivity` Lint `Instantiatable` false positive left untouched — out of scope and unrelated to the UI work in this spec.

### Resume point
Future work: address the Lint false positive (either add a baseline or suppress with `tools:ignore="Instantiatable"` on the activity entry), wire optional preview composables for `DigitalDisplay` and `MeterRow`, and add Compose UI tests for `TaxiMeterScreen` rendering.

## Session 2026-05-16 — Wave 2

### Status snapshot
- Build: `./gradlew assembleDebug` PASSES.
- Unit tests: `./gradlew test` PASSES — 18/18 tests across 3 classes (1 Example + 9 DigitalDisplayFormat + 8 FareCalculator).
- Lint: `./gradlew lintDebug` PASSES. The pre-existing `MainActivity` `Instantiatable` false positive is now suppressed in the manifest.
- Android-test compilation: `./gradlew assembleDebugAndroidTest` PASSES. Instrumented tests not executed (no hardware/emulator available).

### Work completed this session
Addressed the three resume-point items from the previous session:

1. **Manifest Lint fix.** Added `tools:ignore="Instantiatable"` to the `MainActivity` entry in `app/src/main/AndroidManifest.xml`. The `tools` namespace was already declared on the root `<manifest>` element. This silences the false-positive Lint error caused by `ComponentActivity` + Hilt's `@AndroidEntryPoint` generated subclass, without changing runtime behaviour.

2. **`@Preview` composables.**
   - `presentation/components/DigitalDisplay.kt`: added five private `@Preview` composables covering zero value, typical fare, the red TOTAL variant, the no-decimals (Yen-style) configuration, and a stacked variant showing several values together. All previews render against `MeterBackground`.
   - `presentation/components/MeterRow.kt`: added two private `@Preview` composables for the full FARE / EXTRAS / TOTAL stack (matching how `TaxiMeterScreen` arranges them) and a zero-state variant.

3. **Compose UI tests for `TaxiMeterScreen` building blocks.** `TaxiMeterScreen` itself uses `hiltViewModel()`, so a full-screen UI test would require Hilt test plumbing that is out of scope for this session. Instead, added UI tests for the two leaf composables that compose the screen's digital meter rows:
   - `app/src/androidTest/java/com/happypuppy/taximeter/presentation/components/DigitalDisplayUiTest.kt` (4 tests) — verifies the formatted value, the dimmed "8888.88" background pattern, no-decimals rendering, and full-width values.
   - `app/src/androidTest/java/com/happypuppy/taximeter/presentation/components/MeterRowUiTest.kt` (3 tests) — verifies the FARE row label + padded value, the zero-state EXTRAS row, and a full-width TOTAL row.
   These tests rely on the DSEG7 padding convention where leading blanks become `!` (matching `formatDigitalValue` behaviour validated in unit tests).

### Not done / out of scope this session
- Step 12 manual emulator verification (still no hardware available).
- Instrumented tests were not executed — only compiled. Running them requires `./gradlew connectedAndroidTest` against a connected device or emulator.
- A full Compose UI test for `TaxiMeterScreen` (which is Hilt-injected) would require adding Hilt test infrastructure (HiltTestApplication, custom runner, fake bindings). Left for a future session.

### Resume point
Future work: run `./gradlew connectedAndroidTest` on a device to validate the new UI tests, optionally refactor `TaxiMeterScreen` to expose a stateless `TaxiMeterScreenContent(state, onAction)` so it can be unit-tested without Hilt, and consider adding a Lint baseline file to lock in the current zero-error state.

## Session 2026-05-16 — Wave 3

### Status snapshot
- Build: `./gradlew assembleDebug` PASSES.
- Unit tests: `./gradlew test` PASSES — 18/18 across 3 classes (1 Example + 9 DigitalDisplayFormat + 8 FareCalculator).
- Lint: `./gradlew lintDebug` PASSES.
- Android-test compilation: `./gradlew assembleDebugAndroidTest` PASSES. Instrumented tests not executed (no device available).

### Work completed this session
Addressed the wave 2 resume-point item #1 (refactor `TaxiMeterScreen` into a stateless content composable so it can be tested without Hilt) and added a Compose UI test for the stateless variant.

1. **Stateless content composable.** `presentation/screens/TaxiMeterScreen.kt` now exposes a new `TaxiMeterContent(state, actions, modifier)` composable that renders the full screen from a `TaxiMeterUiState` plus a `TaxiMeterActions` callback bundle. The original `TaxiMeterScreen` is now a thin wrapper that injects the `TaxiMeterViewModel` via `hiltViewModel()`, collects state with `collectAsStateWithLifecycle()`, binds the callbacks to ViewModel methods (`viewModel::selectCity`, `viewModel::startTrip`, etc.), and delegates to `TaxiMeterContent`. The internal helper composables (`CitySelector`, `StatusIndicatorRow`, `TripInfoRow`, `MeterControlButton`) are unchanged.
2. **`TaxiMeterActions` data class.** Bundles the nine UI callbacks (`onCitySelected`, `onStartTrip`, `onStopTrip`, `onResetTrip`, plus the five debug-panel callbacks). Defaults are no-ops, which keeps test/preview setup minimal.
3. **Compose UI test for the stateless variant.** Added `app/src/androidTest/java/com/happypuppy/taximeter/presentation/screens/TaxiMeterContentUiTest.kt` with 5 tests:
   - Idle "FOR HIRE" state renders zero values, Rate 1, FARE/EXTRAS/TOTAL labels, and the "PRESS TO START" button.
   - In-progress "HIRED" state renders padded LED values (`!!12.34`, `!!!1.50`, `!!13.84`), Rate 2, and the "PRESS TO STOP" button.
   - Completed state renders the "PRESS TO RESET" button.
   - Clicking "PRESS TO START" invokes `onStartTrip`.
   - Clicking "PRESS TO STOP" invokes `onStopTrip`.
   The tests construct a `TaxiMeterUiState` with a sample `CityPricing` and drive the composable directly — no Hilt plumbing required.

### Not done / out of scope this session
- Optional Lint baseline (wave 3 priority #2): skipped because lint is already PASS with zero errors. A baseline file would only be needed if we wanted to lock in current warnings, but there is no current motivation given the clean state.
- Pre-existing Kotlin deprecation warnings (`hiltViewModel` moved package, `MenuAnchorType` renamed) are unchanged — not introduced by this session and out of scope.
- Step 12 manual emulator verification and `connectedAndroidTest` execution still require a device.

### Resume point
Future work: address the two pre-existing Kotlin deprecation warnings in `TaxiMeterScreen.kt` (`hiltViewModel` package move and `MenuAnchorType` rename), and run `connectedAndroidTest` on a device to validate the now-12 instrumented tests (4 DigitalDisplayUiTest + 3 MeterRowUiTest + 5 TaxiMeterContentUiTest).
