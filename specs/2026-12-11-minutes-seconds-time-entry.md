# Spec: Minutes:seconds entry for timed scores in manual entry

## 1. Objective & scope
- **As a coach**, when I type a run time by hand (e.g. a 1 km run of 4 min 32 s), I want to
  key it as `4:32` instead of working out `272`, so that I don't do arithmetic at the
  trackside and don't mis-key long times.
- **Storage does not change.** Every timed score stays a `Double` of **seconds** in
  `test_results.rawScore`. Minutes:seconds is purely an input notation, converted to seconds
  before `onSave(Double)` is called — exactly how `StageScore` turns "8.10" into a Double today.
  Norms, percentiles, ranking, range checks, backup and reports see no difference.
- **In scope:**
  - A `Sec` / `Min:Sec` toggle in the two manual score-entry dialogs
    (`ScoreEntryDialog` in the testing grid, `QuickScoreEntryDialog` in Quick Test), shown
    only for tests whose unit is seconds and whose valid range can exceed a minute.
  - A keypad variant with a `:` key for the Min:Sec mode.
  - A sensible default mode per test (runs open in Min:Sec, holds open in Sec).
  - Pure-Kotlin parse/format helpers with unit tests.
- **Out of scope:**
  - **How times are displayed elsewhere.** `formatScore` keeps showing CHRONO as `"%.2f"`
    seconds (a 4:32 run reads `272.00` on reports, leaderboard, athlete detail). Showing
    `4:32.00` there is a sensible follow-up but touches ~11 files and CSV/PDF exports; keep it
    separate so this change stays reviewable.
  - The stopwatch's own edit dialog — it already shows `m:ss.cc` (`formatStopwatchTime`) and
    has its own centisecond keypad.
  - Remembering the coach's last-chosen mode across dialogs/app restarts.
  - Tests whose unit is `ms` or `min`/`minutes` (none in the catalog are entered this way;
    `test_light_response` is `ms` + NUMERIC). The toggle is seconds-only.
  - Custom Test Builder's validMin/validMax/cut-point fields (they still take seconds).

## 2. Verified context
- Read:
  - `domain/model/standards/ScoreFormat.kt` — `parseScore`/`formatScore`/`scoreInputText`;
    CHRONO formats as `"%.2f"`, parses with `toDoubleOrNull()`. `StageScore` is the precedent
    for "coach notation ↔ stored Double".
  - `domain/model/standards/FitnessTest.kt` — `InputParadigm.CHRONO`, `isTimeBased`
    (unit in `s, sec, second, seconds, min, minute, minutes, ms, time`), `canUseStopwatch`.
  - `ui/components/testing/TestInputModules.kt` — `TestInputSwitcher` routes CHRONO to
    `NumericInputModule` (the `else` branch). Keypad: 7-8-9 / 4-5-6 / 1-2-3 / `.` `0` ⌫,
    SAVE enabled when `value.toDoubleOrNull() != null`.
  - `ui/testing/TestingGridComponents.kt:557` `ScoreEntryDialog` and
    `ui/quicktest/QuickTestScreen.kt:828` `QuickScoreEntryDialog` — near-identical; both hold
    `scoreText` locally, range-check via `parseScore`, show "Valid range" via `formatScore`,
    and call `onSave(parseScore(scoreText, paradigm))`. Both already receive `unit`,
    `validMin`, `validMax`.
  - `ui/testing/stopwatch/StopwatchState.kt` — `formatStopwatchTime(ms)` → `"1:02.35"`;
    the existing on-device notation coaches already see for times.
  - `assets/tests.csv` — every CHRONO test uses unit `seconds`. Tests whose range passes 60 s:
    runs (`test_600m_run` 70–360, `test_1_km_run` 130–1500, `test_1.6_mile_run` 200–2500,
    `test_1_5_mile_run` 300–2400, `test_rockport_walk` 480–1800) and holds (`test_wall_sit`
    5–600, `test_plank_hold` 10–600, `test_hollow_hold`/`test_side_plank_hold` 5–300,
    `test_flexed_arm_hang` 1–180, `test_stork_stand` 1–180, `test_single_leg_stand` 1–120).
    Sprints/agility all max ≤ 45 s.
  - `app/src/test/.../domain/model/standards/StageScoreTest.kt` — test style to copy.
- **No schema change. No migration. Database stays at 17. No catalog/seed change.**
- **Drift noticed:**
  - The field-prompt-architect skill says DB version 15 and that `QuickTestScreen.kt` /
    `TestingGridComponents.kt` use 60/30 inline thresholds. Code says version 17 and both
    files already call `performanceZoneColors(...)`. The skill text is stale, not the code.
  - `ScoreEntryDialog` and `QuickScoreEntryDialog` are copy-pasted twins. This spec changes
    both identically rather than merging them; merging is a separate cleanup.
  - Both dialogs hard-code `Color(0xFF16A34A)` for the SAVE button in `NumericInputModule`
    (raw hex, not a theme token) — noted, not touched.

## 3. Files
| Action | Path | Purpose |
|---|---|---|
| MODIFY | `app/src/main/java/com/vamshi/field/domain/model/standards/ScoreFormat.kt` | Add `TimeEntry` object: parse/format `m:ss.cc` ↔ seconds, and the offer/default rule |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/components/testing/TestInputModules.kt` | `TimeEntryMode` param on `TestInputSwitcher`; `:` key + validity for Min:Sec |
| NEW | `app/src/main/java/com/vamshi/field/ui/components/testing/TimeEntryModeToggle.kt` | Small `SingleChoiceSegmentedButtonRow` "Sec \| Min:Sec" |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/testing/TestingGridComponents.kt` | `ScoreEntryDialog`: mode state, toggle, mode-aware parse/range text |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/quicktest/QuickTestScreen.kt` | `QuickScoreEntryDialog`: same change |
| NEW | `app/src/test/java/com/vamshi/field/domain/model/standards/TimeEntryTest.kt` | Parse/format/round-trip/rule tests |

## 4. Contracts

```kotlin
// domain/model/standards/ScoreFormat.kt  (pure Kotlin, no Android imports)

enum class TimeEntryMode { SECONDS, MINUTES_SECONDS }

/**
 * Coach notation for long times: "4:32" or "4:32.15". Input only — the stored score is
 * always seconds, so norms, ranking and range checks are untouched.
 */
object TimeEntry {
    private val SECOND_UNITS = setOf("s", "sec", "second", "seconds")

    /** Offer the toggle only for seconds-denominated tests that can run past a minute. */
    fun offersMinutes(unit: String, validMax: Double?): Boolean =
        unit.trim().lowercase() in SECOND_UNITS && (validMax == null || validMax > 60.0)

    /** Runs (min ≥ 60 s) open in Min:Sec; holds that can be 5 s open in Sec. */
    fun defaultMode(unit: String, validMin: Double?, validMax: Double?): TimeEntryMode =
        if (offersMinutes(unit, validMax) && (validMin ?: 0.0) >= 60.0)
            TimeEntryMode.MINUTES_SECONDS else TimeEntryMode.SECONDS

    /**
     * "4:32" → 272.0, "4:32.5" → 272.5, "0:59" → 59.0, "4" → 240.0 (whole minutes),
     * "4:" → 240.0. Null for: seconds part ≥ 60, more than one ':', a '.' in the minutes
     * part, negatives, empty, or anything non-numeric.
     */
    fun parse(text: String): Double?

    /** 272.0 → "4:32", 272.15 → "4:32.15", 59.0 → "0:59". Inverse of [parse]. */
    fun format(seconds: Double): String
}

/** Mode-aware wrappers used by the dialogs; delegate to parseScore/scoreInputText/formatScore. */
fun parseScore(text: String, paradigm: InputParadigm?, timeMode: TimeEntryMode): Double?
fun scoreInputText(raw: Double, paradigm: InputParadigm?, timeMode: TimeEntryMode): String
fun formatRangeBound(raw: Double, paradigm: InputParadigm?, timeMode: TimeEntryMode): String
```

Rules for `format`: work in **hundredths, rounded** (`(seconds * 100).roundToInt()`), the
same reason `StageScore.hundredths` rounds — 272.15 is 272.149999… in binary. Drop the
fraction when it is zero; otherwise always two digits (`"4:32.50"`, never `"4:32.5"`), matching
`formatStopwatchTime`. Seconds always two digits (`"4:05"`).

```kotlin
// ui/components/testing/TestInputModules.kt
@Composable
fun TestInputSwitcher(
    paradigm: InputParadigm,
    currentValue: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    allowNegative: Boolean = false,
    stageLimits: StageLimits? = null,
    timeMode: TimeEntryMode = TimeEntryMode.SECONDS   // NEW, default keeps every caller unchanged
)

// ui/components/testing/TimeEntryModeToggle.kt
@Composable
fun TimeEntryModeToggle(
    mode: TimeEntryMode,
    onModeChange: (TimeEntryMode) -> Unit,
    modifier: Modifier = Modifier
)
```

## 5. Implementation, layer by layer

**Step 1 — domain (`ScoreFormat.kt`).** Add `TimeEntryMode`, `TimeEntry`, and the three
mode-aware wrappers. The wrappers only branch when `timeMode == MINUTES_SECONDS` **and**
`paradigm != MULTI_STAGE`; otherwise they call the existing two-arg functions, so nothing
that doesn't pass a mode changes behaviour. Do not change the existing `formatScore` /
`parseScore` / `scoreInputText` — 23 call sites depend on them.

**Step 2 — keypad (`TestInputModules.kt`).** Pass `timeMode` into `NumericInputModule`
(the CHRONO path is the `else` branch). When `MINUTES_SECONDS`:
- Bottom row becomes `":"`, `"0"`, `"."`, ⌫ — four keys like the `allowNegative` row. `±` is
  never shown in this mode (times aren't negative).
- `":"` appends only if the text has no `:` yet and is non-empty (a leading `:` is a typo).
- `"."` appends only after a `:` and only if there's no `.` after it — decimals belong to the
  seconds part, so `"4.5"` can't be typed and misread as 4:50.
- SAVE enabled when `TimeEntry.parse(value) != null` (replaces `toDoubleOrNull()` for this mode).
- SECONDS mode: identical to today.

**Step 3 — toggle (`TimeEntryModeToggle.kt`).** Material 3 `SingleChoiceSegmentedButtonRow`
with two `SegmentedButton`s labelled `Sec` and `Min:Sec`. Check `SegmentedButton` is already
used in the app (`grep -rn SegmentedButton app/src/main`) and match its styling; if not, it's
in the Material 3 version already on the classpath — no new dependency.

**Step 4 — both dialogs, identical change.** In `ScoreEntryDialog` and `QuickScoreEntryDialog`:
1. `val offersMinutes = inputParadigm == InputParadigm.CHRONO && TimeEntry.offersMinutes(unit, validMax)`.
   Gate on CHRONO too, so a NUMERIC test with unit `seconds` (custom tests) isn't affected
   unless a later change wants it.
2. `var timeMode by rememberSaveable(<same keys as scoreText>) { mutableStateOf(if (offersMinutes) TimeEntry.defaultMode(unit, validMin, validMax) else TimeEntryMode.SECONDS) }`
   — `rememberSaveable` in `ScoreEntryDialog`, matching its `scoreText`; `QuickScoreEntryDialog`
   uses `remember(currentResult)` for `scoreText` today, so use the same there.
3. Seed `scoreText` with `scoreInputText(raw, inputParadigm, timeMode)` so a saved 272.0
   reopens as `4:32` in Min:Sec mode. Order matters: declare `timeMode` first.
4. Show `TimeEntryModeToggle` under the `"$testName • $unit"` line when `offersMinutes`.
5. On mode change: convert, don't clear. `val secs = parseScore(scoreText, paradigm, old)`;
   set `scoreText = secs?.let { scoreInputText(it, paradigm, new) } ?: ""`; then set the mode.
   A coach who typed `272` and flips to Min:Sec sees `4:32`.
6. Replace `parseScore(scoreText, inputParadigm)` in `isInRange` and in `onSubmit` with the
   3-arg form, and the two `formatScore(validMin/validMax, …)` in the "Valid range" text with
   `formatRangeBound(…, timeMode)` — so a 1 km run reads "Valid range: ≥ 2:10 and ≤ 25:00",
   not seconds the coach has to convert back.
7. Pass `timeMode = timeMode` to `TestInputSwitcher`.
8. Under the big value readout in Min:Sec mode, a small `labelSmall` hint
   `"= 272 s"` (the value that will be saved) when it parses. This is the coach's check that
   `4:32` was understood — cheap insurance against the one place this feature can go wrong.

`onSave(Double)` is untouched: it still receives seconds. No ViewModel, use case, repository
or DAO changes.

## 6. Constraints for this change
- **Seconds is the only stored unit.** Nothing writes minutes to `rawScore`. If a value ever
  reaches `onSave` in minutes, the range check (`RecordTestResultUseCase`) will reject it for
  runs (4.5 < validMin 130) — but for holds it would silently save 4.5 s. That is why parse
  lives in one tested function and the dialog shows the `= N s` echo.
- **Don't widen `parseScore`'s 2-arg behaviour** to accept `:` globally. It's used by Custom
  Test Builder and other paths that expect plain numbers; an explicit mode keeps it opt-in.
- **Floating point:** format/parse via rounded hundredths, never `toInt()` truncation
  (the stopwatch already hit 4.02 → 4.01 from truncation; see `secondsToMs`).
- **Locale:** build strings with integer formatting, not `String.format("%.2f")`, so a
  device in a comma-decimal locale doesn't render `4:32,15` that `parse` then rejects.

## 7. Verification
- **Unit — `TimeEntryTest.kt`** (JUnit4, copy `StageScoreTest` style):
  - `parse`: `"4:32"`→272.0, `"4:32.15"`→272.15, `"0:59"`→59.0, `"4"`→240.0, `"4:"`→240.0,
    `"25:00"`→1500.0; null for `"4:60"`, `"4:5:1"`, `"4.5:10"`, `":30"`, `""`, `"-1:00"`, `"a:10"`.
  - `format`: 272.0→`"4:32"`, 272.15→`"4:32.15"`, 272.5→`"4:32.50"`, 59.0→`"0:59"`,
    245.0→`"4:05"`.
  - Round trip: for every hundredth from 0 to 2500 s, `parse(format(x)) == x` (within 1e-9).
    This is the test that catches binary-fraction drift.
  - `offersMinutes`: true for (`seconds`, 1500), (`s`, null); false for (`seconds`, 12),
    (`ms`, 800), (`minutes`, 30).
  - `defaultMode`: `test_1_km_run` range → MINUTES_SECONDS; `test_plank_hold` → SECONDS;
    `test_40m_sprint` → SECONDS.
  - Optional: drive `offersMinutes`/`defaultMode` across `tests.csv` via the existing
    `TestCatalogCsv.kt` helper and assert every run test defaults to Min:Sec.
- **Build:** `gradlew assembleDebug` then `gradlew test`.
- **Manual (device):**
  1. Testing grid → a group with **1 km Run** → tap a cell → choose manual entry → dialog opens
     in **Min:Sec**. Type `4`, `:`, `3`, `2` → readout `4:32`, hint `= 272 s` → SAVE. Cell shows
     `272.00` (display unchanged, by design — see out of scope).
  2. Reopen the same cell → shows `4:32`. Flip to **Sec** → shows `272`. Flip back → `4:32`.
  3. Type `4:75` → SAVE disabled. Type `1:00` → "Valid range: ≥ 2:10 and ≤ 25:00" in red.
  4. **Plank Hold** → opens in **Sec**, toggle present. **40m Sprint** → no toggle, keypad as today.
  5. Quick Test screen: repeat 1 and 4.
  6. Rotate the device mid-entry in the grid dialog → mode and text survive.
