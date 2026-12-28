# CLAUDE.md
This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

---

## Central Source of Truth
**CRITICAL**: The architecture reference for Field is `DEVELOPMENT_CONTEXT.md` — screens, data
flows, the database, and the data rules below explained in full. Read it before structural changes.
`AGENTS.md` (Codex) and `GEMINI.md` (Gemini) point back here; keep facts in this file and
`DEVELOPMENT_CONTEXT.md` only, so they can't drift apart again.

## App Overview
**Field** is an offline-first fitness testing and performance tracking app for coaches and fitness professionals.
**Primary user:** A single coach managing multiple athlete groups.
**Platform:** Android (Kotlin, Jetpack Compose, Material 3).
**Data:** Fully offline. Room database (Current Version: 18).

---

## Build & Test Commands

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew test                   # Unit tests
./gradlew connectedAndroidTest   # Instrumented tests
./gradlew lint                   # Run lint checks
```
On Windows, use `gradlew` (without `./`).

**Release builds are minified (R8); debug is not.** Anything reflected over by Gson — the Drive
backup DTOs in `domain/model/backup/` and `CustomPresetsStore.StoredPreset` — needs a keep rule in
`app/proguard-rules.pro`, and `BackupJsonContractTest` pins the backup key names. Verify
backup/restore on a release APK, never only on debug.

---

## Architecture Strictness (Clean Architecture)
```
Presentation (ui/) → Domain (domain/) ← Data (data/)
```
- **`domain/`** — Zero Android or Room imports. Pure Kotlin.
- **`data/`** — Room entities, DAOs, repository implementations.
- **`ui/`** — Jetpack Compose, ViewModels (Hilt injected).
  - *Strict Rule*: ViewModels NEVER import from `data/`. They depend solely on use cases from `domain/`.
  - *Strict Rule*: ViewModels do not navigate. They expose a single `StateFlow<UiState>` and accept intents via `onAction`.

---

## Database & Seeding
- **Version:** Room database is currently at **Version 18**.
- **Seeding:** The DB ships prepackaged (`createFromAsset("database/alearning.db")`, built by `tools/build_prepackaged_db.py` from the CSVs in `assets/`). `SeedDataManager` then tops up from those CSVs unless the prepackaged catalog is already current.
- **Catalog stamp:** the build script writes its catalog generation into `catalog_metadata`
  (`catalog_version` → e.g. `v36`), and `SeedDataManager` skips the CSV import outright when that
  stamp matches `SeedDataManager.CATALOG_VERSION`. This is what makes a fresh install fast: the
  asset and the CSVs are generated from the same source at build time, so importing them again
  rewrites ~2.4k identical norm rows. Skipping it cut first launch from 13.6s to 6.2s.
  **Bump `CATALOG_VERSION` in `SeedDataManager` and `build_prepackaged_db.py` together** whenever
  the CSVs change. A mismatch is safe — it just falls back to CSV seeding — but a stale match is
  not, so never leave the script behind.
- **Prepackaged schema:** `build_prepackaged_db.py` hardcodes `ROOM_SCHEMA_VERSION` and
  `ROOM_IDENTITY_HASH`, which must match `app/schemas/com.vamshi.field.data.AppDatabase/<n>.json`.
  Room refuses to open an asset whose identity hash disagrees with the compiled schema, so any
  schema change means: build once to export the new JSON, copy its `identityHash` into the script,
  then regenerate.
- **Seed Flag:** Guarded by a versioned SharedPreferences key (`KEY_SEEDED_VERSION` in `SeedDataManager`, currently `data_seeded_version_v36`).
- **Removing a catalog test or category:** upserting never removes rows, so deleting it from the
  CSVs is not enough for existing installs. Add its id to `RETIRED_TEST_IDS` /
  `RETIRED_CATEGORY_IDS` in `SeedDataManager`: the CSV import then deletes it, or hides it
  (`isDeleted`) if results point at it. Body Composition was retired this way in v35.
- **Sample data** (two squads, Cosmos and Nova, a graded season of events) is seeded at first launch by
  `SampleDataSeeder` from `domain/model/demo/SampleDataset.kt`, not shipped in the asset, so its
  dates stay relative to the install. Scores are graded by `CalculatePercentileUseCase`. Change the
  dataset → bump `SampleDataset.VERSION`; never change its ids. See `DEVELOPMENT_CONTEXT.md` §6.
- **Reseeding is safe:** bumping the seed key re-imports the catalog by upserting `test_categories`/`fitness_tests` and wholesale-replacing `norm_references` and the recommendation tables. It must NEVER delete user-generated data (`testing_events`, `test_results`, `event_test_cross_ref`, athletes, groups).

---

## Presentation / UI Component Rules
- Use adaptive layouts (`ListDetailPaneScaffold`) for dynamic screen sizing (Tablets vs Mobile).
- Performance color zones are defined in **one** place: `domain/model/reports/PerformanceThresholds.kt`.
  - Green / Superior (≥ 80th percentile)
  - Yellow / Healthy-Average (40–79th percentile)
  - Red / Needs Improvement (< 40th percentile)
  - Grey — no norm matched. The absence of data, not a fourth category.
  - *Never re-type these numbers in a Composable.* Call `performanceZoneColors(percentile)` from
    `ui/theme/PerformanceZoneColors.kt`. Composables can't inject `ClassifyPercentileUseCase`,
    and every screen that worked around that grew its own thresholds — the grid sat at 60/30,
    the radar at 75/40 and the trend bands at 70/35 while the reports used 80/40, so one athlete
    could read Yellow on one screen and Red on the next.
- **Blue text uses `colorScheme.primaryText`, never `primary`** (`ui/theme/TextColors.kt`). Electric
  Blue is a fill colour: as text on the dark surface it's ~2.5:1. `primaryText` lifts it in dark
  mode and is identical to `primary` in light. Fills, borders and icon tints keep `primary`. Use
  `FieldTextButton` / `FieldOutlinedButton` (`ui/components/FieldButtons.kt`) instead of Material's,
  whose labels default to `primary`.
- Lists inside Compose MUST use `key = { it.id }` to avoid `O(N)` recomposition lag.
- Complex state derivations (like O(N) list find operations) must be hoisted to the ViewModel/UseCase and never computed in the Composable render phase.

---

## Score, Age & Date Rules
Each of these was a shipped bug. Details in `DEVELOPMENT_CONTEXT.md` §5.
- **Never print a `rawScore` with `%.1f`/`toString()` or parse score text with `toDouble()`.** Use
  `formatScore(raw, paradigm)` / `parseScore(text, paradigm)` from
  `domain/model/standards/ScoreFormat.kt`. Multi-stage tests (Beep, Yo-Yo, custom "Levels") store
  `level + shuttle/100` (8.10 = level 8 shuttle 10; 8.01 = shuttle 1) and show `"8.10"`. The old
  `"8.10".toDouble()` made shuttle 10 equal shuttle 1. `norms.csv`/`tests.csv` use the same encoding.
- **Age is whole years:** `Individual.currentAge`. Never re-derive it from millis. Norm lookup floors
  age in `StandardsRepositoryImpl` — fractional ages fell between integer brackets and were graded
  against the next bracket's norms.
- **`dateOfBirth` is negative before 1970.** Reject future dates, never `<= 0`.
- **Scores can be negative** (reach tests). Don't strip `-` from score input.
- Ordinals via `ordinal(n)` (`domain/model/reports/Ordinal.kt`), counts via `countOf(n, "athlete")`
  (`ui/util/Plurals.kt`). No hard-coded `"th"` or `"$n athletes"`.

## Trials, Sides & Readings
- **Never pick "the latest row" or "the best row" for an athlete × test yourself.** Reduce rows with
  `toReadings` (`domain/model/reports/TestReading.kt`): one reading per athlete × test × session,
  scored by its **best trial**; for a bilateral test (`FitnessTest.isBilateral`, rows carry
  `TestResult.side` LEFT/RIGHT) the **headline is the weaker side's best**. The headline drives
  percentile, rank, averages, flags and the radar, so a two-sided test counts once and a red leg is
  never hidden. Screens used to keep the latest trial (the tired one) and the leaderboard the best,
  and with sides either rule silently kept one leg.
- **`trialsPerAthlete` counts per side** on a bilateral test. `RecordTestResultUseCase` refuses a new
  bilateral trial without a side, and a side on a single-score test.
- `side = NULL` on a bilateral test is a result recorded before v18: shown as unsided, never guessed.
- Left/right difference: `Asymmetry` (gap ÷ larger value), thresholds only in `AsymmetryThresholds`
  (10 % watch / 15 % flag). No percentage on reach tests (negative scores) or when both sides hit
  `validMax`. Not a performance zone: never colour it green/yellow/red. Say "Left 15 % weaker", never
  "injury risk".

---

## Age Brackets
Defined once in `domain/model/people/AgeBracket.kt` and shared by norm lookup and the roster filter:

| Bracket | Ages |
|---|---|
| Childhood | 5–12 |
| Adolescence | 13–19 |
| Adults | 20–40 |
| Adults | 41–62 |
| Older Adults | 63–115 |

Adulthood stays split at 40/41 because the published normative tables grade adults by age —
collapsing it would judge a 60-year-old against 20-year-old cutoffs.

Brackets follow established developmental and fitness-assessment frameworks (LTAD) — the same raw
score means different things at different stages, which is why norms are bracketed at all.

---

## Norm Data Contract (`assets/norms.csv`)
The published standards use five classifications (Superior / Above Average / Average / Below
Average / Poor). Field consolidates them into three and stores a representative percentile per band.
**A row's `percentile` must classify to its own `classification`** under `PerformanceThresholds`:

| Classification | Encoded percentile |
|---|---|
| Needs Improvement | 20 (any value < 40) |
| Healthy Fitness Zone | 60 (any value 40–79) |
| Superior | 90 (any value ≥ 80) |

This is not cosmetic. "Needs Improvement" was previously encoded as **40**, which sits exactly on
the Healthy boundary, so every below-standard result in the app rendered as Yellow regardless of
what the UI did. `SeedNormsConsistencyTest` asserts the contract.

Expected coverage per test: 2 sexes × 5 age brackets × 3 classifications = **30 rows**.

**Known gap:** 7 adult-only tests (push-up, curl-up, Cooper 12-min, trunk flexion, flexed-arm
hang, BESS, back-scratch) still carry
the source standards' decade bands (20–29, 30–39, …) rather than Field's brackets, and have no
childhood or adolescence rows at all. Those tests return no norm for an athlete under 20.
Rebracketing them means discarding validated age-grading, so it is a data decision, not a
code change — `SeedNormsConsistencyTest` prints the current list rather than failing on it.
