# Field — Development Context

The architecture reference for **Field**, an offline-first Android app for coaches and PE
teachers to run fitness tests, record scores against published norms, and track athletes over
time. One coach per device; no server, no login password.

`CLAUDE.md` holds the short rules every change must follow. This file explains the system those
rules protect. When the two disagree, the code is right and both docs need fixing.

Last fully verified against the code: **2026-10-14**. Updated for left/right tests on
**2026-12-24** (Room v18, catalog `v36`).

---

## 1. Stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 (BOM 2026.09.00 → material3 1.4, adaptive 1.3) |
| Build | AGP 9.1 (supplies Kotlin itself — never apply `org.jetbrains.kotlin.android`), Gradle 9.7, KSP |
| DI | Hilt |
| Persistence | Room 3 (`androidx.room3`), schema exported to `app/schemas/`, explicit migrations only |
| Backup | Google Drive app-data folder, JSON via Gson (`domain/model/backup/`) |
| SDK | minSdk 26, targetSdk 36, compileSdk 37 |

`com.google.android.material` (XML) is **not** dead weight: the activity theme parent
`Theme.Material3.DayNight.NoActionBar` comes from it. Gson is **not** redundant with
kotlinx-serialization: Drive backups and `CustomPresetsStore` depend on it.

The build runs `tools/build_prepackaged_db.py` (Python must be on PATH) to regenerate
`assets/database/alearning.db` from the CSVs on every `preBuild`.

---

## 2. Architecture

```
Presentation (ui/) ──> Domain (domain/) <── Data (data/)
```

- **`domain/`** — pure Kotlin: models, repository interfaces, use cases. No Android, no Room.
  `java.util` is fine. Formatting helpers that both layers need (score text, ordinals) live here.
- **`data/`** — Room entities/DAOs, repository implementations, entity↔domain mappers, CSV
  seeding, Drive backup.
- **`ui/`** — Compose screens and Hilt ViewModels.
- **`util/`** — Android-side helpers outside the layers (`CsvExporter`).

### ViewModel contract
- One `StateFlow<XxxUiState>`; state holds domain models and primitives, with
  `isLoading` and `errorMessage`.
- One `onAction(XxxAction)` taking a sealed interface. Screens receive `uiState` + `onAction`,
  never the ViewModel.
- Mutate with `_uiState.update { it.copy(...) }`. Dialog/sheet visibility is UiState.
- ViewModels never navigate. Nav-only actions (e.g. `TestLibraryAction.OnCreateTest`) are
  intercepted by the screen's `onAction` wrapper and are a no-op in the ViewModel's `when`.
- Route arguments arrive through `SavedStateHandle`.

**Known debt:** the rule is "ViewModels depend on use cases only", but ten ViewModels
(Dashboard, Roster, QuickTest, Leaderboard, SessionReport, GroupOverview, AthleteDashboard,
AthleteTestDetail, ReportsHub, Settings) inject `domain.repository` interfaces directly. That is
inside the domain boundary, so it is tolerated; new code should add a use case instead.

---

## 3. Screens and navigation

Routes are in `ui/navigation/Screen.kt`, wired in `ui/navigation/NavGraph.kt`. Bottom nav:
**Home · Roster · Tests · Reports**.

| Screen | Route | Purpose |
|---|---|---|
| Welcome | `welcome` | First-launch introduction (3 pages) before Onboarding; once, only with no account. |
| Onboarding | `onboarding` | Coach name + optional email. No password (see §8). |
| RestoreBackup | `restore_backup` | Pre-onboarding Drive restore for a reinstalling coach. |
| Dashboard | `dashboard` | Home: stats, getting-started card, start group event / individual test. |
| Roster | `roster` | Groups and athletes; list-detail with the athlete dashboard on tablets. |
| ImportAthletes | `roster/import_csv?groupId=` | "Upload a CSV": bulk-add athletes (see §7). From the Roster header (no id) or Group Details (id = every athlete goes into that group). |
| GroupDetails | `roster/group/{groupId}` | Tapping a group on the Roster: its members, Upload a CSV, Add athletes, Start testing, Group report. |
| TestLibrary | `test_library` | Catalog by category, test detail, video, **New Test** FAB. |
| CustomTest | `custom_test?testId=` | Custom Test Builder. No id = create, id = edit a USER test. |
| Recommendations | `recommendations` | Suggested test batteries by setting (school level etc.). |
| CreateEvent | `create_event?recommendationId=` | Name an event, pick a group and tests. |
| TestingGrid | `testing_grid/{eventId}/{groupId}` | Athletes × tests grid; tap a cell to score. |
| Stopwatch | `stopwatch/{eventId}/{fitnessTestId}/{groupId}?athleteId=&timingMode=` | Timed tests, individual or heats. |
| QuickTest | `quick_test?athleteId=&testIds=&eventId=&mode=` | "Individual Test": one athlete, several tests. |
| Report | `reports` | Reports hub (Athlete Profile and Event Report tabs). |
| GroupOverview | `group/{groupId}` | Group health, sessions, trends. |
| SessionReport | `group/{groupId}/session/{sessionId}` | One event: leaderboard per test, absentees, flags, CSV export. |
| AthleteDashboard | `athlete/{athleteId}?contextSessionId=` | Athlete profile, radar, test tiles. |
| AthleteTestDetail | `athlete/{athleteId}/test/{testId}?contextSessionId=` | One test's history, norm-band chart, attempts. |
| Leaderboard | `leaderboard/{eventId}/{groupId}/{mode}` | Ranked results for an event or all-time. |
| Settings / HowToUse | `settings`, `how_to_use` | Backup/restore, guides. |

Reports drill-down: Reports hub → Group → Session → Athlete → Athlete×Test.
**Shared-body trap:** `SessionReportBody` and `AthleteBody` render both inside the hub's tabs and in
their standalone screens. UI added to one entry point usually needs adding to the other.

Adaptive layouts use `NavigableListDetailPaneScaffold`. On a phone the detail pane replaces the
list, so any top bar outside the scaffold must offer Back when
`navigator.canNavigateBack()` (see `TestLibraryScreen`, `RosterScreen`). adaptive 1.3 auto-focuses
the destination pane; a list pane that starts with a text field needs
`shouldAutoFocusCurrentDestination = false`.

---

## 4. Domain model

| Model | Notes |
|---|---|
| `Individual` | Athlete. `dateOfBirth` is epoch millis — **negative before 1970**. `currentAge` is the one age calculation (whole years). Edited in place from the roster (⋮ → Edit details) via `UpdateAthleteUseCase`. |
| `Group` | Squad/class; many-to-many with athletes. |
| `FitnessTest` | `unit`, `isHigherBetter`, `inputParadigm`, `timingMode`, `validMin/validMax`, `interpretationStrategy`, `source` (SEED/USER), `youtubeId`, `isBilateral` (tested on each side). |
| `NormReference` | Test × sex × age range × score range → percentile + classification. |
| `TestingEvent` | A session; tests attached via `event_test_cross_ref`. |
| `TestResult` | One trial. `rawScore`, `ageAtTime`, stored `percentile`/`classification` snapshot, `captureMethod`, `side` (LEFT/RIGHT on a bilateral test, else null). |
| `TestReading` | Derived, not stored: one athlete × test × session — best trial per side, headline (weaker side), `Asymmetry`. See §5.6. |

`InputParadigm` decides how a score is captured and printed:
`NUMERIC` keypad · `INCREMENTAL` +/- counter · `CHRONO` stopwatch · `MULTI_STAGE` level/shuttle
picker · `SCALE`. Custom tests choose a `MeasurementMethod` (Keypad / Counter / Stopwatch / Levels)
that maps onto paradigm + timing mode (`domain/model/standards/CustomTestDraft.kt`).

Use-case packages: `auth`, `backup`, `people`, `reports`, `standards`, `testing`
(`domain/usecase/*`). Score recording always goes through `RecordTestResultUseCase`, which range-
checks against `validMin/validMax` and calls `CalculatePercentileUseCase` for `NORM_LOOKUP` tests.

---

## 5. Data rules that look like trivia but are load-bearing

### 5.1 Performance zones
Superior ≥ 80 · Healthy 40–79 · Needs Improvement < 40 · Grey = no norm matched (absence of data,
not a fourth category). Numbers live only in `domain/model/reports/PerformanceThresholds.kt`.
Composables get colours from `performanceZoneColors(percentile)` in
`ui/theme/PerformanceZoneColors.kt`. An inline percentile threshold or a hard-coded colour for a
classification anywhere under `ui/` is a defect — four screens once used four different cut-offs.

### 5.2 Age
- Age is **whole completed years**: `Individual.currentAge`. Do not re-derive it from millis.
- `StandardsRepositoryImpl` floors any age before querying norms. Norm brackets are integers with
  gaps between rows (5–12, 13–19…), so a fractional 12.6 matched no row and fell through to a
  closest-age fallback that graded the child against 13–19 norms. Reports show the **stored**
  grade; only the test-detail norm-band chart (and athlete re-grading, below) looks norms up again
  from a stored age, so the floor must stay at the lookup boundary, not only at capture.
- Brackets (`domain/model/people/AgeBracket.kt`): Childhood 5–12, Adolescence 13–19,
  Adults 20–40, Adults 41–62, Older Adults 63–115.
- Date of birth: future dates are rejected (use case + date picker). Do **not** reject
  `dateOfBirth <= 0` — that is every birth date before 1970.

### 5.3 Multi-stage scores (Beep, Yo-Yo, custom "Levels" tests)
Stored as one Double: `level + shuttle / 100`. Level 8 shuttle 1 = `8.01`, level 8 shuttle 10 =
`8.10`. It still sorts, ranks and range-checks as a number. Coaches read and type `level.shuttle`
text (`"8.10"`).

- `domain/model/standards/ScoreFormat.kt` owns this: `StageScore`, `formatScore(raw, paradigm)`,
  `parseScore(text, paradigm)`, `scoreInputText(raw, paradigm)`.
- **Never print a `rawScore` with `%.1f` or `toString()`.** Use `formatScore` with the test's
  paradigm; a stage score printed as a decimal reads 8.1 for shuttle 10. Display models that carry
  a raw score also carry `inputParadigm` (`LeaderboardRow`, `LeaderboardEntry`,
  `RecordedTestResult`) for this reason.
- **Never parse score text with `toDouble()`.** Use `parseScore`; `"8.10".toDouble()` is shuttle 1.
- Averages of stage scores are meaningless (8.10 and 9.05 "average" to level 8 shuttle 58); the
  session summary shows the median for stage tests.
- CSV export writes `Level 8, Shuttle 10` because spreadsheets turn `8.10` into 8.1.
- `norms.csv` and `tests.csv` use the same encoding for Beep/Yo-Yo bounds (e.g. Beep max 21.16).
- Shuttles are capped at 99 (two digits of the encoding).

### 5.4 Negative scores
Reach tests (Toe Touch, Shoulder Flexibility, Back Scratch, Trunk Flexion) record a gap as a
negative number. The keypad shows `±` when the test's `validMin < 0`; the Custom Test Builder keeps
a leading minus.

### 5.5 Formatting helpers
- Ordinals: `ordinal(n)` in `domain/model/reports/Ordinal.kt` (71st, 92nd, 11th). Never append
  `"th"`. `HeroNumber(ordinal = true)` keeps the suffix right while the number animates.
- Plurals: `countOf(n, "athlete")` in `ui/util/Plurals.kt`.
- Locale-aware number formatting in Compose: `LocalLocale.current.platformLocale` (lint
  `NonObservableLocale`).

### 5.6 Trials, sides and readings
A test stores one `test_results` row per trial, and a bilateral test (`isBilateral`) one per trial
per side. Every screen reduces rows through `toReadings` in `domain/model/reports/TestReading.kt`:

1. group by athlete × test × session;
2. per side, the **best trial** is the score of record;
3. the **headline** is the weaker side's best (bilateral) or the best trial (single-score). It drives
   percentile, colour, rank, session/group averages, flags (incl. `FlagType.ASYMMETRY`) and the radar;
4. `Asymmetry` = |L − R| ÷ larger × 100 (equivalently 100 − LSI). No percentage when the scale has no
   true zero (negative reach scores) or both sides hit `validMax`. `AsymmetryThresholds`: 10 % watch,
   15 % flag.

Before v18 each screen chose its own row: radar, dashboard and session report the *latest* trial,
the event leaderboard the *best*, trend strips the mean of every row. They disagreed, and a third
sprint run tired dragged the radar down. The MAX(createdAt) "latest result" DAO queries were removed
for that reason; don't reintroduce them.

Capture: `trialsPerAthlete` counts per side. The grid splits a bilateral cell into L | R and the score
dialog has a side picker (defaults to the side with fewer trials, right on a tie). The stopwatch times
one side at a time for the whole group and moves to the other side when one is done. QuickTest keeps
one entry per test × side. `RecordTestResultUseCase` requires a side for a new bilateral trial and
refuses one on a single-score test; a correction of a pre-v18 row may keep `side = null`.

Pre-v18 rows of a now-bilateral test (`side = NULL`) stay "side not recorded": headline as before,
no asymmetry, never assigned to a leg. Plan and sports-science rationale:
`specs/2026-12-24-left-right-tests.md`.

---

## 6. Database (Room v18)

Tables: `individuals`, `groups`, `group_members`, `test_categories`, `fitness_tests`,
`norm_references`, `testing_events`, `event_test_cross_ref`, `test_results`, `users`,
`recommendation_categories`, `recommendation_tests`, `catalog_metadata`.

- Schemas are exported to `app/schemas/com.vamshi.field.data.AppDatabase/<n>.json` and must be
  committed — `MigrationTest` (androidTest) needs the before and after JSON.
- Migrations are explicit. `fallbackToDestructiveMigration()` was removed on purpose; never re-add.
- `test_results.testId` is a RESTRICT foreign key: a catalog test with results can't be deleted,
  only archived (`isDeleted = 1`). `getTestById` must not filter archived tests — reports name them.
- `pending_test_entries` was dead scaffolding, dropped in v16. Don't resurrect it.

### Seeding and the catalog
The catalog source of truth is the CSVs in `app/src/main/assets/`: `test_categories.csv`,
`tests.csv`, `norms.csv`, `recommendation_categories.csv`, `recommendation_tests.csv`.

1. `build_prepackaged_db.py` builds `assets/database/alearning.db` from them (Room loads it with
   `createFromAsset`) and stamps `catalog_metadata.catalog_version`.
2. On launch `SeedDataManager` skips CSV import when that stamp equals its `CATALOG_VERSION`
   (fast fresh install); otherwise, or when the `KEY_SEEDED_VERSION` pref is unset, it re-imports.
3. Re-import upserts categories/tests and replaces norms and recommendations **scoped to
   `source = 'SEED'`**. It never touches events, results, athletes, groups, or USER tests/norms.
4. Tests and categories dropped from the CSVs are listed in `SeedDataManager.RETIRED_*_IDS`; the
   import deletes them, or hides a test that has results (`StandardsDao.retireSeedCatalog`).
   Body Composition (BMI, waist, waist-to-hip) was retired in v35: "lower is better" graded an
   underweight BMI as Superior, and its norms covered adults only.

### Sample data (`domain/model/demo/`, `data/seed/SampleDataSeeder.kt`)
Every install opens with a sample season so a coach can explore before entering anything: two
squads (Cosmos and Nova; 10 athletes each, named after well-known film characters) and nine completed
events (full 13-test batteries plus shorter check-ins) spread over ~9 months.
- **`SampleDataset`** holds the roster, events and each athlete's story: an ability per fitness
  quality in *band units* (0 = middle of the Healthy zone for their sex and age, ±1 ≈ the
  Superior / Needs Improvement cut-off), a season trend, consistency, absences, a left/right gap.
  Stories the tests pin (`SampleDataPlanTest`): Tony improves red → yellow, Clint's endurance
  declines, Bucky's right-leg hop gap closes (FLAG → BALANCED), Groot's agility grows
  red → green, Thor misses mid-season, Adam joins mid-season, Peter Parker (17) is
  graded on 13–19 norms.
- **`SampleDataPlan`** turns it into rows deterministically. Dates are relative to the day it is
  seeded, which is why the sample season is **not** in the prepackaged asset (its dates would
  freeze at build time). Each battery test has a recording step chosen so no score falls in a gap
  between norm bands.
- **`SampleDataSeeder`** runs after the catalog seed and grades every score with
  `CalculatePercentileUseCase`: the sample percentiles are the app's real output. It seeds on a
  fresh install, replaces the first sample set (Varsity Football, `DemoDataIds.LEGACY_*`) wherever
  it finds it (upgrade, or an old backup restored), and re-seeds when `SampleDataset.VERSION` is
  bumped (pref `sample_data_version`). Deletes go through `SampleDataDao` and are scoped to sample
  ids: sample events, practice events on a sample group, and solo events with only sample results.
- `DemoDataIds` derives the read-only lock and the Show sample data filter from `SampleDataset`
  plus the legacy ids. **Changing an id strands old rows on existing installs; change names,
  stories or events freely and bump `VERSION`.** Team names and venues stay generic
  (Cosmos, Nova). Ids still say strikers/comets and the 1.0.16 surnames: they shipped, so they stay.

**Whenever a CSV changes:** bump `CATALOG_VERSION` in both `SeedDataManager` and the script, and
`KEY_SEEDED_VERSION` (currently `v36` / `data_seeded_version_v36`). **Whenever the schema changes:**
build once to export the JSON, copy its `identityHash` into `ROOM_IDENTITY_HASH` in the script, and
regenerate — Room refuses an asset whose hash disagrees.

### Norm data contract
Each `norms.csv` row's percentile must classify to its own label: Needs Improvement 20, Healthy
Fitness Zone 60, Superior 90. Coverage per test: 2 sexes × 5 brackets × 3 classes = 30 rows.
`SeedNormsConsistencyTest` enforces it. Known gap: 11 adult-only tests keep the source decade
bands and have no under-20 norms — a data decision, not a bug.

Custom-test norms: two coach cut points → three bands (20/60/90). "Same standard for all athletes"
writes MALE + FEMALE + UNSPECIFIED rows. Bands are contiguous; `findNormResult` orders by
percentile DESC to break boundary ties.

An empty or grey report almost always means **no norm matched** for that test/sex/age — check the
`CalculatePercentile` log tag before debugging UI.

---

## 7. Key flows

### Score entry (grid and Individual Test)
```
Cell tap → ScoreEntryDialog / QuickScoreEntryDialog
  → TestInputSwitcher (keypad | counter | stage picker), text in scoreText
  → parseScore(scoreText, paradigm) → range check → onSave(Double)
  → ViewModel → RecordTestResultUseCase(rawScore, ageAtTime = currentAge, sex)
      → validMin/validMax check → CalculatePercentileUseCase (whole-year age)
      → insert TestResult with percentile/classification snapshot
```
Timed tests (`timingMode != MANUAL_ENTRY`) route to the Stopwatch instead. Stopwatch results are
held in the ViewModel (`sessionResults`) and the Room Flow is only backfill — don't make post-write
UI depend on a Flow re-emitting; it can lag or miss an invalidation.

Stored percentiles are a snapshot at recording time, and every screen — reports included — shows
the stored value. Changing norms does not regrade history.

**One exception: correcting an athlete.** When a coach fixes an athlete's date of birth or sex,
`UpdateAthleteUseCase` calls `RegradeAthleteResultsUseCase`, which rewrites that athlete's
`ageAtTime` (`ageOn(event.date)`), `percentile`, `classification` and `normVariantUsed` against
today's norms. Score, side, timestamps and ids are untouched, and range/side validation is not
re-run. Without this the fix would change nothing visible.

**Never save an existing athlete through `insertIndividual`.** It is `ABORT` on purpose: under
`REPLACE`, SQLite deletes the old row first, and `test_results` / `group_members` cascade on that
delete — every result and membership would vanish. Edits go through `PeopleDao.updateIndividual`
(`@Update`), and `PeopleRepositoryImpl.updateIndividual` keeps the stored `createdAt`/`isDeleted`.
The edit starts from the stored athlete so `isRestricted`, `isActive` and `notes` (not on the form)
survive. `PeopleDaoUpdateTest` covers this. `insertGroup` is still `REPLACE` — fix it the same way
before anyone builds group editing.

### Bulk athlete import (Upload a CSV)
Roster header or Group Details → `ImportAthletesScreen`. The format is defined once in
`domain/model/people/csv/AthleteCsv.kt` (`AthleteCsvFormat`): six core columns that must all be
present (`first_name`, `last_name`, `date_of_birth`, `sex`, `email`, `medical_alert`) plus an
optional `group` column that may be left out entirely, so files written before it still import.
Any order, headers case-insensitive; the template and the on-screen guide come from the same constants.
- **Groups.** From the Roster, a row's `group` puts the athlete in that group; names match existing
  groups trimmed, case-insensitively, spaces collapsed (`ImportGroups`), and missing groups are
  created. Refused: a sample group's name, or a name two existing groups share. From Group Details
  (`groupId` route arg) every row goes into that group, and a `group` value naming another group is
  an error, not a silent move.
- **All-or-nothing.** `AthleteCsvValidator` checks the whole file and returns either every athlete
  or every error with its line number, never a mix. `ImportAthletesUseCase` saves new groups,
  athletes and memberships through `PeopleDao.importRoster` — one `@Transaction`, groups and athletes
  `ABORT`, memberships `IGNORE` — so a failure leaves no half-created group or ungrouped half-roster.
- **Parser.** `Rfc4180Reader`, not `util/CsvParser` (which silently drops malformed rows and can't
  read `""`). Line numbers are physical lines, correct after a quoted line break.
- **Dates** are strict `YYYY-MM-DD` (DD/MM vs MM/DD is ambiguous), stored as UTC midnight like the
  date picker, pre-1970 allowed, future and > 115 years refused. Excel rewrites dates in the local
  format on save; the error message says so.
- **Duplicates** (trimmed, case-insensitive first + last name + birth day) are refused within the
  file. Against the roster: a row with no group is refused as before; a row that puts the athlete in
  a group adds the **existing** athlete to it instead (`AthleteImportRow.existingAthleteId`), keeping
  their saved details, so one athlete can belong to several groups without a second record. Rows
  already in their group change nothing and are reported as such, so re-uploading a file is safe.
  `AthleteDuplicateKey` rounds stored birth dates to the nearest day. The import re-reads the
  roster and the groups, since either can change between preview and Import.
- **The file is never stored.** `ui/roster/CsvFileAccess` reads it once into memory (≤ 1 MB, strict
  UTF-8 so a Windows-1252 file is refused rather than garbled); the text lives only in the
  ViewModel. Limit 2,000 rows per file. No schema change: groups and `group_members` already existed
  and are already in the Drive backup.

### Group Details
Tapping a group card on the Roster opens `GroupDetailsScreen` (it used to expand in place). Cards
still expand in place for the app tour's Squads step only (`OnToggleGroupExpansion`). The screen
reads through `ObserveGroupDetailsUseCase`; member changes go through `ManageRosterUseCase`, delete
through `DeleteGroupUseCase`, so the sample-data lock applies as on the Roster.

### Auth gate
`AuthGateViewModel` → `ResumeSessionUseCase`: an existing coach on the device → Dashboard, none →
Welcome if `welcome_completed` (in `alearning_prefs`) is unset, else Onboarding. The 5 s timeout
and any error fall back the same way (Welcome or Onboarding), because the very first launch is
also the slowest. An account always wins over the flag, so updating coaches never see Welcome, and
opening an account backfills the flag. "Get Started"/"Skip" writes it (synchronously) before
navigating, so a registration interrupted after Welcome resumes at Onboarding. Field has **no password, lock screen or
sign-out by design** — a forgotten password must never lock a coach out of athlete data; the
device lock is the boundary. `users.passwordHash/passwordSalt` are vestigial, kept to avoid a
schema bump and for backup compatibility.

### Interactive app tour (`ui/tour/`)
A 19-step spotlight tour over the real screens, in four chapters: Roster (tab, + to add an athlete,
tick one, the Add to Group bar, Cosmos squad) →
Create an event (Group Testing, open Muscular Endurance, pick ≥ 2 tests, Start) → Live testing
(tabs, toolbar, capture-method legend, enter one score, Finish) → Results (Reports tab, radar,
Individual Test Breakdown, tap a test → trend chart) → done. The step table is `TourStep` in
`TourModels.kt`; steps whose sample record is missing are skipped (`availableTourSteps`).
- **Practice event.** Start creates a real event ("Tour practice"). Its id is kept in prefs
  (`tour_practice_event_id`) and `DeleteTourPracticeEventUseCase` deletes it on Done, on Skip, and
  on a cold start with no tour running (app killed mid-tour); its results and cross-refs go with
  it by cascade. Nothing else the tour does writes rows: the Roster steps explain adding an athlete
  and adding to a group without doing either. The tick on `SELECT_ATHLETE` is UI-only selection;
  `RosterScreen` clears it when the tour moves past the bar step, ends, or leaves Roster.
- Advance modes: TAP_TARGET (tap consumed, tour navigates), NEXT_BUTTON (read-only; `interactive`
  lets touches through, e.g. picking tests, with Next gated on 2 selected), TAP_THROUGH (the real
  control works and the screen reports a `TourSignal`). The overlay steps aside while the keypad
  dialog is open (`onBlockingDialogShown`), since a dialog is its own window.
- `TourController` (state + target bounds) is created in `MainActivity` above the NavHost and
  handed down via `LocalTourController`. It navigates only through `TourNavRequest`s, performed by
  `NavHostController.handleTourNavRequest` in `NavGraph.kt`. Controls opt in with
  `Modifier.tourTarget(id)`, a no-op while no tour runs.
- The card is kept small (light 0.42 scrim, titleMedium/bodyMedium, ✕ to skip) and folds to its
  title and buttons: by the coach (chevron, kept across steps), or by itself when the full card is
  taller than the room beside the spotlight (`tourCardFreeSpace`), so it never sits over a tall
  target like the radar or a trend chart. The zones legend stays when folded. `placeTourCard`
  falls back to the roomier side of the target before pinning to the bottom.
- `TourSpotlightOverlay` sits after the Scaffold in `AdaptiveNavigationWrapper`, so it covers the
  bottom bar and rail. Input is blocked by transparent boxes around the cut-out (never over it on a
  tap step), because Compose can't pass a parent's touch through to a sibling below.
- Back: the overlay's `BackHandler` is re-keyed per step so it is the newest callback, and
  `TestingGridScreen` disables its own leave-dialog handler while a tour runs.
- The welcome offer is armed **only** by `OnboardingViewModel` (`tour_prompt_pending`, default
  false), and cleared by a restore, so restoring or updating coaches never see it. Replay from
  Getting Started, How to use Field, or Settings → Help.
- Sample records are resolved at start (`resolveTourDemoTargets`) with fallbacks, since a coach
  may have deleted `sample_group_strikers` / `sample_athlete_tony_mehta` / the Muscular Endurance category.

### Backup / restore
`BackupDataUseCase` / `RestoreDataUseCase` serialise to JSON (Gson) in the Drive app-data folder.
- Gson bypasses Kotlin constructor defaults: a new payload field missing from an older backup comes
  back `null` through a non-null type. New fields must be nullable and read with `.orEmpty()`.
- `BackupJsonContractTest` pins key names. Backup DTOs and `CustomPresetsStore.StoredPreset` need
  R8 keep rules in `app/proguard-rules.pro`. Release builds are minified; debug is not — verify
  backup/restore on a release APK.
- Backups carry USER catalog rows and restore them before results (the RESTRICT FK would otherwise
  abort the restore).

### Video
`TestVideoPreview` → `VideoPlayerModal` (WebView IFrame player). The `https://<packageName>` origin
passed to `loadDataWithBaseURL` and the player is load-bearing; YouTube rejects a missing or
spoofed origin. Dead video IDs still serve a grey thumbnail — verify `youtube_id`s with the oEmbed
endpoint, not the thumbnail.

---

## 8. Design system

- Every screen uses `ui/components/AppTopBar.kt`. Trailing actions use `AppTopBarActionButton`.
- Colour tokens only (`surface`, `onSurface`, `onSurfaceVariant`, `primary`, `outline`,
  `SportOrange`…). `ui/theme/Color.kt` is generated from `design.md` by `generateColorsFromDesign`.
- Filter chips: `ui/components/AppFilterChip.kt`. M3 default SegmentedButton/FilterChip colours
  render lavender in this theme — give them explicit colours.
- Motion: `ui/theme/Motion.kt` (`FieldMotion`). material3 1.4's Expressive motion APIs are internal.
- `ModalBottomSheet` already insets for the keyboard (its default `contentWindowInsets` includes the
  IME). Make sheet content scrollable; adding `imePadding()` on top double-pads.
- Compose draws children in order and hit-tests the last-placed child first, so an `IconButton`
  placed after an `AndroidView` in a `Box` does receive taps.
- Lazy lists use stable keys (`key = { it.id }`); O(N) derivations belong in the ViewModel.
- English only, by decision.

---

## 9. Testing and verification

```
gradlew assembleDebug            # also regenerates the prepackaged DB
gradlew testDebugUnitTest        # JVM unit tests (~160)
gradlew connectedAndroidTest     # instrumented, incl. MigrationTest
gradlew lint
```

- Domain rules have unit tests beside them (`app/src/test/.../domain/...`). Fakes:
  `FakePeopleRepository`, `FakeTestingRepository`, `FakeStandardsRepository`.
- A build failure in `mergeDebugJavaResource … zip-cache` is stale incremental state, not code:
  delete `app/build/intermediates/incremental/debug-mergeJavaRes`.
- First launch takes ~6 s in debug; that is not a hang.
- Drive the real app for anything involving score entry, sheets, or navigation — several defects
  in this file were invisible to unit tests.

---

## 10. Reviewing audit reports

Automated audits of this repo have repeatedly reported things that are not defects. Verify each
claim against the code before acting:

- "Remove `com.google.android.material` / Gson" — both are used (§1).
- "Add `imePadding()` to bottom sheets" — double-pads (§8); the fix is scrolling.
- "WebView intercepts the overlaid close button" — Compose hit-test order says otherwise (§8).
- "Room DB vN" — read `AppDatabase.kt`; audits often quote a stale version.
- Repo-root clutter (`room3-*.jar`, `.bak-*/`, scratch files) is untracked local state, not part of
  the build. Ask before deleting; it is unrecoverable.

Conversely, audits have found real crashes (the stage picker parsing `""`), so read them — just
don't apply their fixes blind.
