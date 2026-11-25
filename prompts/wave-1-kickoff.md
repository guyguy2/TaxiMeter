# Wave 1 kickoff prompt

Operational prompt for starting Wave 1 in a fresh session. `PLAN.md` stays the source of truth for plan content and status; this file only says how to run the wave with subagents.

---

Start Wave 1 of the Play Store release plan for this Android app (/Users/guy/dev/android/TaxiMeter), using subagents in parallel where the work is independent.

READ FIRST
- PLAN.md is the single source for planning and status. Read it fully, especially "Product definition", "How each wave runs", and Wave 1.
- CLAUDE.md for project conventions. Global rules: no emojis, no em dashes (U+2014), use fd/rg/eza/sd, minimal focused changes, bug fix = failing test first.

SETUP (you, the orchestrator, do this before spawning anything)
1. Run `git status`. The planning-doc consolidation may still be uncommitted: PLAN.md (new), prompts/wave-1-kickoff.md (new), CLAUDE.md (modified), and staged deletions of IMPROVEMENTS.md, digital_taxi_display.md, specs/digital-taxi-meter-ui.md. If so, commit them as one commit "docs: consolidate planning into PLAN.md". Worktrees branch from HEAD, so this must land first.
2. Create an integration branch `plan-w1` from main and work there. Never push. Do not merge into main; leave that to me.
3. Build environment: the default JDK 25 breaks the build. In EVERY gradle command use
   export JAVA_HOME="/Users/guy/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home"
   A fresh git worktree has no local.properties (untracked; holds sdk.dir and MAPS_API_KEY). Each worktree needs a copy from the main checkout. Never print, log or commit its contents.
4. Baseline check on plan-w1: `./gradlew assembleDebug testDebugUnitTest lintDebug` must pass (44 unit tests).

STREAMS (spawn with the `implementer` agent type, isolation "worktree", max 3 at once because each Gradle build is heavy)

Stream A - build foundation (W1.1 + W1.6)
 Owns: gradle/gradle-daemon-jvm.properties, gradle.properties, app/build.gradle.kts, DebugPanel.kt (values() -> entries only), the JDK note in CLAUDE.md.
 Tasks: pin JDK 21 via Gradle daemon JVM criteria (`./gradlew updateDaemonJvm --jvm-version=21`) and PROVE it by building from a shell whose default JDK is 25 with JAVA_HOME unset. If that approach does not work, fall back to a toolchain or a documented JAVA_HOME and report why. Migrate `kotlinOptions` to `compilerOptions` if it warns. Enable org.gradle.parallel.

Stream B - fare engine (W1.2 + W1.5)
 Owns: utils/FareCalculator.kt, new utils/UnitConversions.kt, domain/models/FareBreakdown.kt (move), FareCalculatorTest, new UnitConversionsTest. May make the smallest edits needed in TaxiMeterViewModel.kt and TaxiMeterScreen.kt to keep the app compiling and tests green.
 Task: replace the either/or fare logic with a cumulative accumulator. Per tick, add distance fare for distance at or above the threshold speed and waiting fare for seconds below it. Both components only grow. WRITE THESE FAILING TESTS FIRST: monotonic total across a speed sequence crossing the threshold both ways; stop-and-go trip equals the sum of its legs; flag drop and minimum fare still apply; percentage surcharges apply to the running subtotal; existing surcharge/time-window tests keep passing. Default decisions unless blocked: percentage surcharges apply to base + distance + waiting so far; minimum fare applies to the final total. Report any other semantics you chose.

Stream D (optional, independent, new files only) - pulled forward from W2.3
 Owns: new utils/LocationFilter.kt (or similar) and its unit test. Do NOT wire it into LocationService or the ViewModel.
 Task: pure function(s) for the GPS accuracy and jitter filter: drop fixes with poor accuracy (named constant), ignore displacement smaller than fix accuracy at near-zero speed, ignore implausible jumps. Tests on synthetic fix sequences: stationary noise adds zero distance, straight drive adds expected distance, a bad fix is dropped.

Stream C - ViewModel (W1.3 + W1.4). START ONLY AFTER A and B are merged into plan-w1, from the merged tip.
 Owns: TaxiMeterViewModel.kt, TaxiMeterViewModelTest.
 Tasks: (W1.3) one loop in the ViewModel owns fare recalculation; location updates only update position and distance, removing the double calculateCurrentFare() per second. (W1.4) in debug override, calculateCurrentFare() passes totalDistance while state.distance comes from the debug data, so debug fares look like they use zero distance: reproduce with a failing ViewModel test first, then fix. Use the existing fakes in app/src/test/.../fakes/.

RULES FOR EVERY SUBAGENT (put these in each brief; subagents start with no context)
- Goal, the exact files they own, and "do not touch other files; do not edit PLAN.md".
- JAVA_HOME line above; copy local.properties into the worktree; never print or commit it.
- Failing test first for behavior changes; project test style; no mocking libraries (hand-written fakes).
- One focused commit per task, subject ending "(Plan W1)", conventional-commit style, no emojis, no em dashes. Never push.
- Do not run connectedAndroidTest (one shared device; the orchestrator decides).
- Before finishing: `./gradlew assembleDebug testDebugUnitTest lintDebug` on their branch. Do not edit lint-baseline.xml to hide new warnings.
- Final report: branch name, commit hashes, test count before and after, decisions taken, anything not done or surprising.

INTEGRATION AND CLOSE
1. Merge A, B (and D if done) into plan-w1. Resolve conflicts, run the gate. Then spawn Stream C from that tip, merge it, run the gate.
2. Spawn the `reviewer` agent on plan-w1 versus main with the Wave 1 section of PLAN.md as the brief. It reports only. Fix real findings (tests first), dismiss the rest with a reason.
3. Final gate: `./gradlew assembleDebug testDebugUnitTest lintDebug`. If `adb devices` shows a free device and no other instrumented runs are on it, also run `./gradlew connectedDebugAndroidTest`; otherwise say it was skipped.
4. Tick the finished W1.x boxes in PLAN.md (note Stream D as partial W2.3: filter done, wiring still open). Append a dated entry to "Session log": status snapshot with test counts, work done, semantics decisions from stream B, not done, and a resume block pointing at Wave 2.
5. Report to me: what merged, test counts, decisions that changed product behavior, and open issues. Do not merge into main and do not push.

Stop and ask me if: the JDK pin cannot be made to work, the fare accumulation needs a product decision beyond the defaults above, or any gate fails twice on the same cause.
