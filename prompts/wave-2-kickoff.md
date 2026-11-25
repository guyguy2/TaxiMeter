# Wave 2 kickoff prompt

Operational prompt for starting Wave 2 in a fresh session. `PLAN.md` stays the source of truth for plan content and status; this file only says how to run the wave with subagents.

---

Start Wave 2 of the Play Store release plan for this Android app (/Users/guy/dev/android/TaxiMeter), using subagents in parallel where the work is independent.

READ FIRST
- PLAN.md is the single source for planning and status. Read it fully, especially "Product definition", "How each wave runs", Wave 2, and the Wave 1 entry in "Session log" (it lists deferred review items that belong to this wave).
- CLAUDE.md for project conventions. Global rules: no emojis, no em dashes (U+2014), use fd/rg/eza/sd, minimal focused changes, bug fix = failing test first.

SETUP (you, the orchestrator, do this before spawning anything)
1. Run `git status`. Wave 1 should be merged into main. If it is not, stop and ask. Commit or stash nothing that is not yours.
2. Create an integration branch `plan-w2` from main and work there. Never push. Do not merge into main; leave that to me.
3. Build environment: the Gradle daemon JVM is pinned to JDK 21 via gradle/gradle-daemon-jvm.properties, so plain `./gradlew ...` works with JAVA_HOME unset. If a build fails with a bare JDK version error, fall back to
   export JAVA_HOME="/Users/guy/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home"
   A fresh git worktree has no local.properties (untracked; holds sdk.dir and MAPS_API_KEY). Each worktree needs a copy from the main checkout. Never print, log or commit its contents.
4. Baseline check on plan-w2: `./gradlew assembleDebug testDebugUnitTest lintDebug` must pass (101 unit tests). If lint fails only on new upstream version nudges (GradleDependency, AndroidGradlePluginVersion, NewerVersionAvailable), refresh the baseline with `./gradlew updateLintBaseline` in its own commit "chore(lint): refresh baseline for upstream version nudges (Plan W2)", after confirming from the diff that nothing else changed.

STREAMS (spawn with the `implementer` agent type, isolation "worktree", max 3 at once because each Gradle build is heavy)

Stream A - threshold unit (W2.8). Independent; runs in parallel with B.
 Owns: utils/FareCalculator.kt, FareCalculatorTest, data/database/entities/CityPricing.kt (comment only), and the single rate-indicator line in TaxiMeterViewModel.kt (`currentRateNumber`, around the speedThresholdMs computation) plus its test.
 Decision (made by the user): `CityPricing.speedThreshold` is read as mph for MILE cities and km/h for KM cities. Today the engine reads it as km/h for every city, so New York's 12 means about 7.5 mph.
 Task: failing tests first (a MILE city with threshold 12 treats 12 mph, about 5.36 m/s, as the boundary, at-or-above bills distance, below bills waiting; a KM city is unchanged; the Float-rounding case from Wave 1 still bills as distance). Then put the threshold-to-m/s conversion in ONE helper that both the calculator and the ViewModel rate indicator use, and fix the "(mph/kph)" comment. Check the debug panel speed range still lets the tester cross the threshold in both unit systems. Keep the Float comparison fix from Wave 1 (compare against the Float-rounded threshold).

Stream B - provider abstraction (W2.1 + W2.2). Independent of A; runs in parallel.
 Owns: services/LocationService.kt (and anything new under services/ or a new location/ package), di/LocationModule.kt, a debug-only source set or build-type binding, LocationServiceTest and the location fakes in app/src/test/.../fakes/. May make the smallest edits needed in TaxiMeterViewModel.kt to depend on the interface and keep tests green; do not restructure the ViewModel.
 Tasks: (W2.1) a `LocationProvider` interface bound in `LocationModule`; the ViewModel depends on the interface; the real implementation wraps `FusedLocationProviderClient`. (W2.2) move `enableDebugMode`, `setDebugLocationData` and the simulated `Location` out of the production class into a separate implementation or decorator that exists only in debug builds (for example `src/debug` with a `src/release` no-op or a build-type-specific Hilt module). The ViewModel's debug override must keep working in debug builds. PROVE the release variant has no debug location code: `./gradlew assembleRelease` (or `lintRelease` plus a check of the compiled classes with `rg`/`javap`), and report the evidence. If assembleRelease needs signing config that does not exist, use `compileReleaseKotlin` and inspect its output instead.

Stream C - location pipeline (W2.3 + W2.4 + W2.5). START ONLY AFTER B IS MERGED into plan-w2 (and A, if done), from the merged tip.
 Owns: TaxiMeterViewModel.kt (location path), the provider implementation from B, utils/LocationFilter.kt, their tests.
 Tasks:
 - (W2.3 wiring) feed fixes through `LocationFilter` before they add distance. The filter already exists and has tests; wire it, do not rewrite it. Also address the deferred review items: a re-anchor path in `LocationFilter` after N consecutive implausible fixes that agree with each other (failing test first), and tighten the `slowCreep` test assertion.
 - (W2.4) prefer Doppler speed (`Location.speed` when `hasSpeed()`), fall back to distance over time. Also handle stale speed when fixes stop arriving (a tunnel): if no fix for a few seconds, treat the speed as unknown or zero so waiting time is billed (failing ViewModel test first; the test needs a fake clock or injected time source, so inject one instead of calling `System.currentTimeMillis()` in the new code).
 - (W2.5) capture the real start coordinates so `TripHistory.startLatitude/Longitude` are set (test with the fake trip DAO).
 - Real-GPS branch coverage: `android.location.Location` is stubbed in JVM tests, so introduce a small domain type for a fix (for example the existing `GpsFix`) at the provider boundary so the ViewModel path can be tested on the JVM with synthetic sequences.
 - Clear `lastLocation` when debug override is toggled off mid-trip (deferred debug-only review item), with a test.

Stream D - permission and availability state (W2.6). START ONLY AFTER C is merged, from the merged tip.
 Owns: domain/models/TaxiMeterUiState.kt, TaxiMeterViewModel.kt, TaxiMeterViewModelTest, presentation/screens/TaxiMeterScreen.kt, MainActivity.kt (permission request hook only), new strings in strings.xml, and a Compose UI test in the existing androidTest style.
 Task: add `locationUnavailable` (permission denied or location off) to `TaxiMeterUiState` and show a banner with a "grant permission" action. Today a denial only logs a warning and the meter silently runs on elapsed time. Failing ViewModel test first for the permission-denied state. Add a stateless composable with a `@Preview` and an instrumented UI test; do not run the instrumented test yourself (the orchestrator does).

NOT IN THIS WAVE: W2.7 (callback thread) is deferred to Wave 3.

RULES FOR EVERY SUBAGENT (put these in each brief; subagents start with no context)
- Goal, the exact files they own, and "do not touch other files; do not edit PLAN.md".
- Gradle and local.properties instructions from SETUP step 3; never print or commit local.properties; add files by name, never `git add -A`.
- Failing test first for behavior changes; project test style (JUnit4, kotlinx-coroutines-test, hand-written fakes, no mocking libraries).
- One focused commit per task, subject ending "(Plan W2)", conventional-commit style, no emojis, no em dashes, body ends with the attribution line given in the session's system reminder. Never push.
- Do not run connectedAndroidTest (one shared device; the orchestrator decides).
- Before finishing: `./gradlew assembleDebug testDebugUnitTest lintDebug` on their branch. Do not edit lint-baseline.xml to hide new warnings.
- Final report: branch name, commit hashes, test count before and after, decisions taken, anything not done or surprising.

INTEGRATION AND CLOSE
1. Merge A and B into plan-w2. Resolve conflicts (both touch TaxiMeterViewModel.kt in small places), run the gate. Then spawn Stream C from that tip, merge it, run the gate. Then Stream D from that tip, merge, gate.
2. Spawn the `reviewer` agent on plan-w2 versus main with the Wave 2 section of PLAN.md as the brief. It reports only. Fix real findings (tests first), dismiss the rest with a reason.
3. Final gate: `./gradlew assembleDebug testDebugUnitTest lintDebug`, plus the release-variant check from Stream B ("no debug location code in release"). If `adb devices` shows a free device and no other instrumented runs are on it, also run `./gradlew connectedDebugAndroidTest`; otherwise say it was skipped.
4. Tick the finished W2.x boxes in PLAN.md (W2.7 stays open, marked deferred to Wave 3). Append a dated entry to "Session log": status snapshot with test counts, work done, decisions that changed product behavior, not done, and a resume block pointing at Wave 3.
5. Report to me: what merged, test counts, decisions that changed product behavior, and open issues. Do not merge into main and do not push.

Stop and ask me if: the debug-only split cannot be made to work with Hilt and the release build, the Doppler or stale-speed handling needs a product decision beyond the defaults above, any gate fails twice on the same cause, or a task needs a file outside its owner list.
