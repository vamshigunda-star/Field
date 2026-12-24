# Left / right (one-sided) tests — plan

Status: **implemented 2026-12-24** with the recommended answers to every decision in §7 (weaker-side
headline; best trial everywhere; the 12 tests in §2.1; 10 / 15 % thresholds; dominance deferred).
Decision 4 (Y-Balance / Star Excursion unit vs norms) is **still open** — not changed.

Where the build differs from this plan:
- **No new index** on `test_results`: side is only filtered inside one event's rows, which the
  `eventId` index already narrows.
- **Test detail chart:** a Left/Right switch charts one side at a time instead of two crossing lines.
- **Stopwatch:** times one side for the whole group, then moves to the other side automatically
  (picker to switch). It does not alternate after every trial; the grid and QuickTest default to the
  side with fewer trials, which does alternate.
- **Triple Hop** description now says "on one leg".
- The MAX(createdAt) "latest result" DAO queries were removed, not just bypassed.

Goal: for tests done on each side of the body (single-leg stand, single-leg hop, side plank, handgrip …)
record LEFT and RIGHT scores separately, grade each one, show both, report the difference between them,
and still feed one fair number into averages and the radar.

---

## 1. How a score moves through the app today

### 1.1 Stored

```
Cell tap → score dialog / stopwatch → parseScore() → RecordTestResultUseCase
   → range check (validMin/validMax)
   → CalculatePercentileUseCase(testId, rawScore, whole-year age, sex)   ← norm_references
   → INSERT one row into test_results
```

One row = **one trial**: `eventId, individualId, testId, rawScore, ageAtTime, percentile,
classification, normVariantUsed, captureMethod, createdAt`. A 3-trial test makes 3 rows. The percentile
is a snapshot taken at save time, so changing norms later doesn't regrade history. Nothing in the row,
the test definition (`fitness_tests` / `tests.csv`) or the norms (`norms.csv`) knows about sides.

### 1.2 Graded

Each row is graded on its own. The norm lookup is `(test, sex, age bracket, score range) → percentile
20 / 60 / 90` (Needs Improvement / Healthy / Superior). Out-of-table scores clamp to the top or bottom band.

### 1.3 Reduced: many rows → one number

Every screen has to turn "several trial rows" into "this athlete's score on this test". Today each screen
does it its own way:

| Screen / feature | Groups rows by | Keeps |
|---|---|---|
| Radar | athlete + test, across all events | **latest** row (SQL `MAX(createdAt)`) |
| Athlete dashboard tiles, session average | test + event | **latest** trial |
| Session report leaderboard, flags | athlete + test in the event | **latest** trial |
| Reports home / group overview distribution | athlete + test | **latest** |
| Group overview trend strips | test + event date | **mean of every row** |
| Group leaderboard, event mode | athlete | **best** trial |
| Group leaderboard, all-time mode | athlete | **latest** |
| Testing grid cell | athlete + test in the event | newest row; trial count = row count |
| Stopwatch | athlete | row count vs `trialsPerAthlete` |
| Athlete × test detail | none | every row, one chart line |
| CSV exports | none | every row |

**A problem that exists today, before any left/right work:** for multi-trial tests (sprints ×3,
jumps ×3, balance ×3) the radar, dashboard and session report use the athlete's *last* trial, not the
*best* one. Standard protocol is that the best trial is the score of record. Usually the third sprint is
the slowest, because the athlete is tired, so the radar under-reports them. Only the event leaderboard
uses the best trial, so the two can disagree for the same athlete.

### 1.4 Radar

`GetAthleteRadarDataUseCase`:

1. Take the athlete's **latest row per test** (any event).
2. Skip rows with no percentile (no norm matched).
3. **Spoke value** = mean of those percentiles for the tests in that category ÷ 100. One spoke per category.
4. `RadarChart` draws spokes with data. The **overall number** is the mean of the tested spokes, and it is
   classified through `PerformanceThresholds`.

So every test counts once in its category, with whatever its latest trial's percentile was.

### 1.5 What breaks if we only add a `side` column

The agent's map of every consumer found that almost everything groups by `(athlete, test)` or
`(athlete, test, event)` and keeps one row. LEFT and RIGHT would collapse into one silently, and which
one survives would depend on which was saved last. Some places would double-count instead: averages
would weight a two-sided test twice, the radar's `testCount` would double, trial budgets would fill twice
as fast, and the grid would show "6 recorded" for 3 trials. The QuickTest and leaderboard lists would
crash on duplicate keys. **So the column alone is not enough. The real change is a single reduction rule
that every screen uses.**

---

## 2. Sports-science rules

### 2.1 Which tests are one-sided

Proposed `isBilateral = TRUE` (tested on each side):

| Test | Side means | Note |
|---|---|---|
| Single-Leg Stand | stance leg | |
| Stork Stand | stance leg | |
| Single-Leg Hop & Hold | landing leg | |
| Single-Leg Hop | hopping leg | |
| Triple Hop | hopping leg | **[DECIDE]** the norms (500+ cm for teens) look like the single-leg triple hop, but the description doesn't say single-leg. Fix the description if so. |
| Single-Leg Squat | working leg | |
| Side Plank Hold | down side | |
| Knee-to-Wall | tested ankle | |
| Y-Balance | stance leg | **[DECIDE]** unit says `cm`, but the norms (80–130) look like the *composite % of limb length*. Fix the unit or the norms. |
| Star Excursion | stance leg | same question as Y-Balance |
| Back Scratch | arm on top | |
| Handgrip | hand | see §2.3 |

Kept two-footed or single-score: Flamingo (Eurofit counts falls on the preferred leg), Tandem Stand,
BESS (its stances are already built into the error total), Eyes-Closed Balance, and all
sprints, jumps and throws. **[DECIDE]** Confirm the list. It's one CSV column, easy to change later.

### 2.2 Protocol (what the app asks the coach to do)

- **`trialsPerAthlete` counts per side.** "3 trials" on Single-Leg Stand = 3 left + 3 right.
- **Alternate sides** (R1, L1, R2, L2 …) so fatigue and learning don't all fall on one side. The app
  suggests the next side but always lets the coach pick.
- **Start side:** right, by convention. Cosmetic only.

### 2.3 Grading each side

- **Each side is graded against the same norm table.** The catalog's norms are side-agnostic, which is
  how most of these sources publish them: a value for "a leg", not "the left leg". No norm change needed.
- **Handgrip:** adult male Healthy band is 42–56 kg, which is a single-hand value (sum-of-both-hands
  tables run about twice that). So grading each hand separately is consistent with the data. If a source
  only grades the dominant hand, that needs dominance (§2.6).
- The spare `variant` column in `norms.csv` could later carry side-specific norms (`DOMINANT` /
  `NON_DOMINANT`). Not needed now.

### 2.4 Score of record

1. **Per side: the best trial** (max or min by `isHigherBetter`). This is standard practice for
   maximal-effort tests.
2. **Per test: one headline number** for the radar, session averages, group distribution, flags and
   leaderboard ranking. Options:

| Headline rule | Single-Leg Stand L 35 s (Healthy), R 12 s (Needs Improvement) | Trade-off |
|---|---|---|
| **Weaker side** (recommended) | 12 s → Needs Improvement | Shows the deficit. Matches the screening purpose of balance and hop tests: a red side *is* a needs-improvement finding. |
| Better side | 35 s → Healthy | Matches "best trial", but hides a weak leg entirely. |
| Mean of sides | ~24 s / mean percentile 40 → Healthy | Looks balanced, but averages a red and a green into a yellow, which describes neither leg. |

**[DECIDE]** Recommendation: **weaker side**, one rule for every bilateral test. It's defined in one
place (§3.3), so changing it later is a one-line edit.

### 2.5 Asymmetry (the new insight)

Computed from the two best-per-side scores, same event only:

- **Stronger / weaker** follows `isHigherBetter`. For timed tests where lower is better, the faster side
  is stronger.
- **Asymmetry %** = (stronger − weaker) ÷ stronger × 100. Equivalently **LSI** = weaker ÷ stronger ×
  100, so asymmetry = 100 − LSI. This is the number physios and S&C coaches use.
- **The percentage is only shown when both scores are positive and the scale has a true zero** (time,
  distance, reps, kg). Reach tests (Back Scratch can be −9 cm) would give nonsense percentages. For those
  show the **absolute difference** in the test's unit ("4 cm difference").
- **Ceiling:** if both sides reach `validMax` (e.g. both legs hold 120 s on Single-Leg Stand), asymmetry
  is "not measurable" rather than 0%.
- **Thresholds** (common conventions, not diagnoses):
  - < 10 %: balanced
  - 10–15 %: worth watching
  - over 15 %: flag
  - Hop tests are often judged as LSI ≥ 90 % in return-to-sport criteria. The Y-Balance literature uses
    an anterior-reach difference over 4 cm. For v1, use one 10 / 15 % rule for everything, with these
    noted as possible per-test refinements.
  - **[DECIDE]** OK with 10 / 15?
- **Wording:** "Left 15 % weaker than right" — never "injury risk". Field is a screening tool and
  reports differences, not diagnoses.
- **Colour:** asymmetry is *not* a performance zone. It must not reuse the green / yellow / red zone
  colours, or it will read as a percentile. Use a neutral chip with an outline or amber accent.

### 2.6 Dominance (deferred)

Dominant vs non-dominant is more meaningful than left vs right for healthy athletes. A 10 % gap
favouring the dominant leg is normal, but the same gap favouring the non-dominant leg is less expected.
It needs a new athlete field (preferred hand / foot), though. **Proposal: v1 stores anatomical L/R
(a fact that never changes) and adds dominance later as an athlete-profile field, which can reinterpret
every stored result without a migration.** **[DECIDE]**

---

## 3. Architecture

### 3.1 Database v17 → v18

```sql
ALTER TABLE test_results  ADD COLUMN side TEXT;                                   -- 'LEFT' | 'RIGHT' | NULL
ALTER TABLE fitness_tests ADD COLUMN isBilateral INTEGER NOT NULL DEFAULT 0;
CREATE INDEX index_test_results_eventId_individualId_testId_side
       ON test_results (eventId, individualId, testId, side);
```

- `side` is **nullable**. NULL means "not a one-sided test", or "recorded before v18" (§3.7).
- No unique constraint. Several trials per side is normal.
- Steps:
  1. Add `MIGRATION_17_18` with a KDoc in the house style.
  2. Bump `version = 18`, build once to export `18.json`, and commit it.
  3. Copy its `identityHash` into `ROOM_IDENTITY_HASH` and set `ROOM_SCHEMA_VERSION = 18` in
     `tools/build_prepackaged_db.py`.
  4. Add a 17→18 case to `MigrationTest`.

### 3.2 Catalog

- `tests.csv`: add an `isBilateral` column (TRUE/FALSE) and set it on the tests in §2.1.
- The build script and the `SeedDataManager` CSV reader both read the new column.
- Bump the catalog version **in both places** to `v34`, and the seed key to `data_seeded_version_v34`.
  The upsert carries the flag onto existing installs and touches no results.
- Custom Test Builder: a "Test each side (left / right)" switch → `CustomTestDraft.isBilateral`.

### 3.3 Domain

```kotlin
enum class BodySide { LEFT, RIGHT }                    // domain/model/testing/BodySide.kt

TestResult.side: BodySide? = null
FitnessTest.isBilateral: Boolean = false
```

**The one new concept: a *reading*.** This is the single reduction rule every screen uses, defined once
like `PerformanceThresholds`:

```kotlin
// domain/model/reports/TestReading.kt  (pure Kotlin, unit-tested)
data class SideScore(val best: TestResult, val trials: List<TestResult>)

data class TestReading(                 // one athlete × one test × one event
    val individualId: String, val testId: String, val eventId: String,
    val headline: TestResult,           // drives percentile, colour, rank, averages, radar
    val left: SideScore?, val right: SideScore?,   // null on single-score tests
    val unsided: SideScore?,            // single-score tests, and pre-v18 rows of bilateral tests
    val asymmetry: Asymmetry?           // null unless both sides exist in this event
)

data class Asymmetry(
    val weakerSide: BodySide,
    val percent: Double?,               // null when not ratio-scale or at ceiling (§2.5)
    val absoluteDifference: Double,
    val level: AsymmetryLevel           // BALANCED / WATCH / FLAG
)

object AsymmetryThresholds { const val WATCH = 10.0; const val FLAG = 15.0 }   // only home

fun List<TestResult>.toReadings(test: FitnessTest): List<TestReading>
// group by (athlete, test, event) → best trial per side → headline by the §2.4 rule
```

**[DECIDE] Fix the "latest trial" bug at the same time.** With readings, single-score tests
automatically use the **best** trial everywhere, the way the event leaderboard already does. It changes
numbers some coaches have already seen (usually upward), but it makes every screen agree. Recommendation: yes.

### 3.4 Write path

- `RecordTestResultUseCase(…, side: BodySide?)`:
  - A bilateral test **requires** a side.
  - A single-score test must have none. Reject the save otherwise.
- Grading is unchanged: each side row is graded by `CalculatePercentileUseCase` exactly as today.
- `TestingDao.getTrialCountForAthlete` gains a `side` parameter, so trial budgets count per side.

### 3.5 Every consumer, and its change

| Consumer | Change |
|---|---|
| **Radar** (`GetAthleteRadarDataUseCase`) | Use the **latest event's reading** per test and its headline percentile. `testCount` = distinct tests. Replace the SQL `getLatestResultPerTestForIndividual` with readings over the athlete's results. A one-sided test still counts **once** in its category spoke. |
| Athlete dashboard tiles | Tile = latest reading. Bilateral tiles show `L 35 s · R 12 s` under the headline, plus an asymmetry chip. Delta / sparkline use headline percentiles per event. `sessionTestCount` = reading count. |
| Athlete × test detail | Two chart series (L, R) on the norm-band chart, or one for single-score tests. Attempts list grouped by event, with side labels. Deltas compare the same side with the same side. Peer list ranks by headline. |
| Session report / ReportsHub event tab | Leaderboard rows = readings, ranked by headline, with L/R in the row. A new **"Asymmetry"** flag type (FLAG level only). REGRESSION compares headline with the previous headline. |
| Reports home, group overview, group trend | Averages over **readings**, not rows. This also fixes the trend strips' "mean of every trial row". |
| `CalculateAthleteSessionAvgUseCase`, `GetAthleteFlagsUseCase` | Take readings, so a two-sided test can't count twice. |
| Group leaderboard (both modes) | Readings, ranked by headline. Keyed by athlete, which stays unique. |
| **Testing grid** | Cell for a bilateral test shows two halves, `L │ R`, each coloured by its own percentile. The dialog has a L/R segmented toggle (defaults to the side still missing). Counters show readings, not rows. |
| **Stopwatch** | Trial budget = `trialsPerAthlete` **per side**. The athlete chip shows `L 2/3 · R 1/3`. The side toggle sits above the start button and auto-alternates. Heats: every athlete in the heat runs the same side. |
| QuickTest | One entry per test holding its side scores, so the list key stays unique. |
| CSV exports | Add `Side` and `Trial` columns, every row (lossless). The event export also gets a per-athlete summary with Left best, Right best, Headline and Asymmetry %. |
| Row counts (delete-athlete dialog, test-library "N results") | Stay raw counts, but are worded "results". |
| Backup | `BackupTestResult.side: String?`, `BackupFitnessTest.isBilateral: Boolean?`, both read with null-safe defaults (Gson skips Kotlin defaults). Update `BackupJsonContractTest`. The `domain.model.backup.**` keep rule already covers the new fields. Verify on a release APK. |

### 3.6 Display rules

- Score text always goes through `formatScore`, and percentile colours through `performanceZoneColors`.
  Each side is coloured by its own percentile.
- `ordinal()` and `countOf()` as usual. Side labels are "Left" / "Right", shortened to "L" / "R" in tight
  cells.
- An asymmetry chip only appears when both sides exist in the same event.

### 3.7 Existing data

Rows saved before v18 on a test that becomes bilateral have `side = NULL`. They become
`TestReading.unsided`: shown as "side not recorded", used for the headline the old way (best row), and
excluded from asymmetry. Nothing is rewritten or guessed.

---

## 4. Build order (each step builds and passes tests)

1. **Domain core:** `BodySide`, `TestReading`, `toReadings`, `Asymmetry`, `AsymmetryThresholds`, with
   unit tests. Cover higher- and lower-is-better, negative scores, ceiling, legacy NULL rows, one side
   missing, and the headline rule.
2. **Schema + catalog:** migration 17→18, entity/mapper/domain fields, `tests.csv` column, build script
   hash and versions, seed key, `MigrationTest`, backup DTOs + contract test.
3. **Write path:** `RecordTestResultUseCase` side validation, per-side trial counts.
4. **Read side:** move every consumer in §3.5 onto readings (repository, radar, flags, leaderboard).
   Single-score tests should look the same, except best-trial-instead-of-latest if approved.
5. **Capture UI:** grid cell + dialog toggle, stopwatch per-side flow, QuickTest, Custom Test Builder switch.
6. **Display UI:** dashboard tile, test detail two-series chart, session report, asymmetry chip and flag,
   CSV.
7. **Docs:** CLAUDE.md (DB v18, the readings rule, asymmetry thresholds), DEVELOPMENT_CONTEXT §4–§7.
8. **Verify on device:** record a bilateral test in the grid, stopwatch and QuickTest; check the radar,
   dashboard, report and CSV; back up and restore on a **release** APK.

## 5. Tests to add

- `TestReadingTest` (domain): the cases in step 1.
- `RecordTestResultUseCaseTest`: side required / forbidden.
- `MigrationTest` 17→18: columns exist, the default is 0, existing rows keep `side = NULL`.
- `BackupJsonContractTest`: the new keys, plus an old backup without them restores.
- Radar use case test: a bilateral test counts once, using the weaker side's percentile.

## 6. Out of scope

- Dominance (§2.6)
- Side-specific norms
- Per-test asymmetry thresholds
- Y-Balance per-direction (anterior / posteromedial / posterolateral) capture

## 7. Decisions needed

1. Headline rule: **weaker side** (recommended) / better side / mean.
2. Use best trial instead of latest trial for *all* multi-trial tests, fixing the existing inconsistency: **yes** (recommended).
3. Bilateral test list in §2.1, including Triple Hop and Handgrip.
4. Y-Balance / Star Excursion unit vs norms mismatch: fix now or separately.
5. Asymmetry thresholds 10 % watch / 15 % flag.
6. Dominance deferred to a later release.
