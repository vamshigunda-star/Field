# Spec: Athlete profile — Individual Test Breakdown and test History polish

Four UI fixes on Reports → Athlete Profile, plus the chart problems found while reproducing them.
No schema change: the database stays at version 17, and no domain model changes.

---

## 0. Open question (answer changes scope of item 3)

**What are "Last 10 / Last 25 / 1 Year / All" on the History card, and do they need to stay?**

They are `ChartRangeFilter` (`ui/report/components/NormBandLineChart.kt:47`). Each one trims which
attempts the chart plots:

| Chip | What it plots |
|---|---|
| Last 10 | The 10 most recent attempts |
| Last 25 | The 25 most recent attempts |
| 1 Year | Attempts from the last 365 days, **but if there are fewer than 2 it quietly shows the last 10** |
| All | Every attempt (the default) |

They only appear once a test has ≥ 10 attempts (`AthleteTestDetailScreen.kt:247`). For the
amounts of data a coach really has, they do very little:

- 11 attempts (Lara Croft, 1RM Squat on the emulator): "Last 10" hides one point, and "Last 25" and
  "1 Year" are both the same as "All".
- "Last 25" only differs from "All" past 25 attempts, which is about 2 years of monthly testing on
  one test.
- "1 Year" falls back silently to a different filter, so the chip can say "1 Year" over a chart
  that isn't one year.
- The chart already copes with dense data: it draws smaller dots above 20 points and only the
  latest dot above 45 (`NormBandLineChart.kt:422-441`).
- The fourth chip, "All", doesn't fit: on a phone it is pushed off the card entirely.

**This spec assumes: remove them.** The chart always shows every attempt. If you'd rather keep a
way to zoom in, the alternative is one "All time / Last 12 months" segmented control on its own row
under the title, shown only when attempts span more than a year. Say so and §5.3 changes. The rest
of the spec doesn't depend on this choice.

---

## 1. Objective & scope

- **As a coach**, I want the test breakdown and the test history chart to read cleanly at any
  font size, so I can scan an athlete's results without stray vertical text or mismatched sizes.
- **In scope**
  1. The count badge next to "Individual Test Breakdown" never wraps.
  2. Test rows in the breakdown use the event-report leaderboard row's type sizes and alignment
     (`AthleteLeaderRow`).
  3. Range chips removed from the History card (see §0).
  4. The chart's y-axis looks professional: round tick values, the unit as an axis caption (not
     glued onto the top tick), and labels that never get cut off.
  5. Chart defects found along the way: the benchmark badges are drawn under the data line,
     negative scores are clamped to 0, and same-day attempts repeat the same date label.
- **Out of scope** (listed in §8 as follow-ups): the Attempts list row styling, "Healthy" vs
  "Healthy Fitness Zone" label drift, minutes:seconds display for long times, and event-report
  Session Metrics showing 0/0/0.

## 2. Verified context

**Reproduced on the emulator** (`Medium_Phone`, 1080×2400 @ 420 dpi, dark theme, athlete
"Lara Croft"):

| # | Font scale 1.0 | Font scale 1.3 |
|---|---|---|
| 1. Count badge | "20" fits, with ~60 px to spare | **"2 / 0" stacked vertically** |
| 2. Row sizes | Name `titleMedium`, score `titleLarge` in zone colour, unit `labelMedium`. Three sizes on one line; "362.00" dominates | The name truncates first: "5-10-5 Shutt…" |
| 3. Range chips | (shown only at ≥ 10 attempts) | "1 Year" is one letter per line and "All" is off-screen |
| 4. Y-axis | Ticks 28.3 / 53.6 / 79 / 104 / "130 kg"; Ball Chase top tick reads "1 seconds" | Same |

**Files read**
- `ui/athlete/AthleteDashboardScreen.kt` — `IndividualTestBreakdownCard` (343–487) and
  `TestBreakdownItemRow` (489–597). The header `Row` at 382 gives the title `Text` no weight, so it
  takes the width first and the badge `Surface` gets the leftover space and wraps per character.
- `ui/report/components/AthleteRow.kt` — `AthleteLeaderRow`, the reference row (see §4).
- `ui/session/SessionReportScreen.kt:712` — `CollapsibleSectionHeader` (private), the reference
  header. Its badge has the same latent wrap bug: no `softWrap = false`.
- `ui/athlete/AthleteTestDetailScreen.kt` — History card (200–295).
- `ui/athlete/AthleteTestDetailViewModel.kt` — `selectedRange` (28), `OnSelectRange` (38, 113).
- `ui/report/components/NormBandLineChart.kt` — the whole chart.
- `ui/report/components/{ZoneChip,PercentileChip,DeltaArrow,MiniSparkline}.kt`.
- `domain/model/standards/ScoreFormat.kt` — `formatScore`: CHRONO → `%.2f`, whole → int,
  else `%.1f`, MULTI_STAGE → `StageScore.format`.
- `domain/model/reports/ReportsModels.kt:85` — `AthleteTestTile` (`sparkline`, `rawSparkline`,
  `deltaPercentile`).

**Drift noticed**
- `NormBandLineChart.kt:277` formats y-tick labels with `String.format("%.1f")`, which CLAUDE.md
  forbids for scores. On a multi-stage test a tick at 8.10 would print "8.1". §5.4 replaces it.
- `NormBandLineChart.kt:238` clamps the axis minimum to 0, but CLAUDE.md says scores can be
  negative (reach tests). A negative attempt is drawn pinned to the bottom edge.
- `AthleteTestTile.rawSparkline` is never read anywhere. And once §5.2 lands, `sparkline` isn't
  read either (see the §5.2 decision). Remove both in a separate cleanup; this spec doesn't touch
  the domain model.
- `PercentileChip.kt` builds `ClassifyPercentileUseCase()` at file level in `ui/`. That's
  pre-existing; not in scope.

## 3. Files

| Action | Path | Purpose |
|---|---|---|
| NEW | `app/src/main/java/com/vamshi/field/ui/components/CollapsibleSectionHeader.kt` | Event-report header moved here so both screens share one header (§5.1) |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/session/SessionReportScreen.kt` | Delete the private copy, import the shared one |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/athlete/AthleteDashboardScreen.kt` | Breakdown header + row restyle (§5.1, §5.2) |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/athlete/AthleteTestDetailScreen.kt` | Remove range chips; badge no-wrap (§5.3) |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/athlete/AthleteTestDetailViewModel.kt` | Drop `selectedRange` / `OnSelectRange` (§5.3) |
| NEW | `app/src/main/java/com/vamshi/field/ui/report/components/ChartAxis.kt` | Pure "nice ticks" maths + tick label formatting (§5.4) |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/report/components/NormBandLineChart.kt` | Remove `ChartRangeFilter`; y-axis, draw order, date dedupe (§5.3, §5.4, §5.5) |
| NEW | `app/src/test/java/com/vamshi/field/ui/report/components/ChartAxisTest.kt` | Unit tests for §5.4 |

## 4. Contracts

**Reference: what "leaderboard formatting" means, quoted from `AthleteLeaderRow`**

| Element | Value |
|---|---|
| Row container | `Surface`, `RoundedCornerShape(14.dp)`, border 1 dp `outlineVariant` (0.40 dark / 0.65 light), padding `horizontal = 14.dp, vertical = 12.dp` |
| Row layout | `Row(verticalAlignment = CenterVertically, spacedBy(12.dp))` |
| Primary line | `titleSmall`, `FontWeight.Bold`, `onSurface`, `maxLines = 1`, ellipsis |
| Secondary line | `"${formatScore(raw, paradigm)} ${unit}"`, `bodyMedium`, `FontWeight.Medium`, `onSurfaceVariant`, `maxLines = 1`, ellipsis; the two lines are `spacedBy(2.dp)` |
| Trailing column | `horizontalAlignment = End`, `spacedBy(4.dp)`: row of `PercentileChip` + `DeltaArrow` (`spacedBy(6.dp)`), then a zone tag |
| Zone tag | `Surface(RoundedCornerShape(5.dp), zone.background)` + `labelSmall` SemiBold `zone.text`, `maxLines = 1`, `softWrap = false`, padding 6 dp × 1.5 dp |
| Section header | `CollapsibleSectionHeader`: 20 dp primary icon, `titleMedium` Bold title, pill badge (`RoundedCornerShape(50)`, `labelSmall` Bold, padding 8 × 3 dp), 28 dp chevron circle, row padding 16 × 14 dp |

**Shared header (moved, with two fixes)**

```kotlin
// ui/components/CollapsibleSectionHeader.kt
@Composable
fun CollapsibleSectionHeader(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeColor: Color? = null,
    badgeTextColor: Color? = null
)
```

The body stays as it is today (SessionReportScreen.kt:712–780), except:
- The inner left `Row` gets `Modifier.weight(1f)`, and the title `Text` gets
  `Modifier.weight(1f, fill = false)`, `maxLines = 1` and `overflow = TextOverflow.Ellipsis`.
  A long title now shortens itself rather than squeezing the badge.
- The badge `Text` gets `maxLines = 1` and `softWrap = false`. **This is the fix for item 1.**

**Chart axis maths (pure, unit-tested)**

```kotlin
// ui/report/components/ChartAxis.kt
internal data class AxisScale(val min: Double, val max: Double, val step: Double) {
    val ticks: List<Double>  // min, min+step, … max (inclusive), computed with index * step to avoid drift
}

/** Round axis bounds that enclose [values] with ~[targetTicks] intervals (step from 1, 2, 2.5, 5 × 10ⁿ). */
internal fun niceAxis(values: List<Double>, targetTicks: Int = 4, integerSteps: Boolean = false): AxisScale

/** Tick label: just enough decimals for [step] ("30", "2.5", "0.25"); whole levels for multi-stage. */
internal fun formatTick(value: Double, step: Double, paradigm: InputParadigm): String
```

**ViewModel (after §5.3)**

```kotlin
data class AthleteTestDetailUiState(
    // … unchanged fields, minus:  val selectedRange: ChartRangeFilter = ChartRangeFilter.ALL
)
sealed interface AthleteTestDetailAction {
    // … unchanged, minus:  data class OnSelectRange(val range: ChartRangeFilter)
}
```

## 5. Implementation

### 5.1 Breakdown header: item 1

1. Create `ui/components/CollapsibleSectionHeader.kt` with the contract above. Delete the private
   copy in `SessionReportScreen.kt` and import the shared one. The event report must look the
   same as before apart from the no-wrap fixes.
2. In `IndividualTestBreakdownCard`, replace the hand-built header `Row` (lines 367–430) with:
   ```kotlin
   CollapsibleSectionHeader(
       title = "Individual Test Breakdown",
       badgeText = countOf(tiles.size, "test"),   // ui/util/Plurals.kt, e.g. "20 tests"
       isExpanded = expanded,
       onToggle = onToggle,
       icon = Icons.Default.Assessment
   )
   ```
   - **Subtitle removed.** "Showing 1 preview • 20 tests recorded" repeats the badge and the
     "Show all 20 tests" footer, and "1 preview" isn't something a coach says. The leaderboard
     header has no subtitle.
   - The badge reads "20 tests" rather than a bare "20": a bare number next to a title is what
     made it ambiguous in the first place. This matches "2 athletes" on the event report.
   - The `rotationAngle` and `isDark` locals that only the old header used go with it.
3. Card container: match the leaderboard card. Use `RoundedCornerShape(20.dp)`, elevation `1.dp`,
   and border `BorderStroke(1.dp, outlineVariant.copy(alpha = if (isDark) 0.35f else 0.50f))`.
   Today it's 24 dp, elevation 2 and no border.
4. The tile list `Column` uses padding `start = 16, end = 16, bottom = 16` with `spacedBy(8.dp)`,
   as the leaderboard does. The footer stays as it is.

### 5.2 Breakdown row: item 2

Rewrite `TestBreakdownItemRow` to the leaderboard layout (§4 table). Keep the
`clearAndSetSemantics` description exactly as it is: TalkBack output doesn't change.

```
┌──────────────────────────────────────────────────────────┐
│ 1 km Run                                   20th  ↘ -3     │
│ 362.00 seconds                      Needs Improvement     │
└──────────────────────────────────────────────────────────┘
```

- `Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), …)`, with the same colours and
  border as `AthleteLeaderRow`. Padding is 14 × 12 dp.
- Left `Column(Modifier.weight(1f), spacedBy(2.dp))`:
  - `tile.test.name`: `titleSmall` Bold, one line, ellipsis.
  - `scoreText?.let { "$it ${tile.test.unit}" } ?: "Not tested"`: `bodyMedium` Medium
    `onSurfaceVariant`, one line, ellipsis. **The score is no longer zone-coloured or larger than
    the name.** The zone is shown by the chips, as on the leaderboard. That removes the size
    mismatch the coach reported.
- Trailing `Column(horizontalAlignment = End, spacedBy(4.dp))`:
  - `Row(spacedBy(6.dp))`: `PercentileChip(percentile)` when non-null, then
    `tile.deltaPercentile?.takeIf { it != 0 }?.let { DeltaArrow(it) }`. Reuse `DeltaArrow`; drop
    the inline "↑ 30 pts" text.
  - The zone tag, built exactly as in `AthleteLeaderRow:147-165`, with text
    `zoneLabel(tile.classification)`. It's skipped for `NO_DATA`.
- **Removed:** the chevron (leaderboard rows have none; the whole row is the target) and the
  `MiniSparkline`.
  *Decision made for you:* the sparkline doesn't fit the leaderboard's two-column alignment on a
  phone at font scale 1.3. The left column would drop below ~80 dp and the name would truncate
  again, which is the bug being fixed. One tap opens the full chart, and `DeltaArrow` carries the
  direction. If you want it back, the place is a fixed 56 × 20 dp slot before the trailing column,
  shown only when the window width class isn't Compact.

### 5.3 History card: item 3 (assuming "remove", per §0)

1. `NormBandLineChart.kt`: delete `enum class ChartRangeFilter` (47–66), the `selectedRange`
   parameter, and the `filteredPoints` remember (89–91). Use `points` directly. Keep the
   `if (points.isEmpty()) return` guard.
2. `AthleteTestDetailViewModel.kt`: delete `selectedRange`, `OnSelectRange` and its `when`
   branch, and the `ChartRangeFilter` import.
3. `AthleteTestDetailScreen.kt`: delete the chips block (247–266), the `selectedRange =` argument
   and the import. The header becomes title + attempts badge only, so `SpaceBetween` can go. Give
   the attempts badge `Text` `maxLines = 1, softWrap = false`, the same latent wrap bug as item 1.

### 5.4 Y-axis: item 4

All in `NormBandLineChart.kt`, using `ChartAxis.kt`.

1. **Hoist the scale out of the `Canvas`.** Compute these in one `remember(points, bands,
   isHigherBetter, inputParadigm, density)`:
   - `allValues` = scores + `avgSuperior` + `avgHealthy`;
   - `scale = niceAxis(allValues, targetTicks = 4, integerSteps = inputParadigm == MULTI_STAGE)`;
   - `tickLabels = scale.ticks.map { formatTick(it, scale.step, inputParadigm) }`;
   - `leftPaddingPx = maxOf(labelWidths) + 10.dp` (at least 28 dp), with the widths measured by
     `textMeasurer`.

   The `pointerInput` blocks and the `Canvas` both read this one `leftPaddingPx`. Today it's a
   fixed 44 dp, so "130 kg" is pushed past the card edge. The scale also stops being recomputed
   on every scrub frame.
2. **`niceAxis` algorithm.** Pad the raw range by 8% on each side. If every raw value is ≥ 0,
   clamp the padded minimum at 0; otherwise leave it, because negative reach scores must plot
   where they are. Then:
   `rough = span / targetTicks`, `mag = 10^floor(log10(rough))`, and
   `step = mag × first of {1, 2, 2.5, 5, 10} ≥ rough/mag`. With `integerSteps`,
   `step = max(1.0, ceil(step))`. Then `min = floor(lo/step)·step` and `max = ceil(hi/step)·step`.
   A zero span (one value, or all equal) widens to ±max(|v|·0.1, 1) first. Ticks run through
   `max` with a small epsilon so floating-point error can't drop the last tick.
   *Example:* squat 66–118 kg with benchmarks 40, 70 → 0 / 30 / 60 / 90 / 120, not
   28.3 / 53.6 / 79 / 104 / 130.
3. **`formatTick`.** For MULTI_STAGE, print the whole level (`value.toInt().toString()`), since
   the ticks are whole levels by (2). Otherwise use the decimals the step needs:
   `BigDecimal(step.toString()).stripTrailingZeros().scale().coerceAtLeast(0)`, formatted with
   `Locale.getDefault()` to match `formatScore`. Never `%.1f`.
4. **The unit becomes an axis caption, not part of a tick.** Drop the `i == ySteps` unit append
   (line 278). Draw one caption at the top-left of the canvas (x = 0, inside `topPaddingPx`),
   left-aligned, 10 sp Medium `onSurfaceVariant`:
   - higher-is-better: `unit` (e.g. `kg`)
   - lower-is-better: `"$unit · lower is better"` (e.g. `seconds · lower is better`)

   The second form explains why the axis runs upside-down on timed tests: Ball Chase currently
   shows "1 seconds" at the top and 7.7 at the bottom with no hint. Raise `topPaddingPx` from
   24 dp to 28 dp so the caption clears the top tick. Skip the caption when `unit` is blank.
5. Tick labels stay right-aligned against the plot, 10 sp, `onSurfaceVariant` at 0.8 alpha.
   `getY` uses `scale.min` / `scale.max` in place of `effectiveMinY` / `effectiveMaxY`. The
   gridline loop iterates over `scale.ticks` (4–6 lines), not a fixed `0..4`.

### 5.5 Chart defects found while reproducing

1. **Badges under the line.** "Superior (2.45)" and "Healthy (3.30)" are crossed by the data line
   on Ball Chase ("Sup|rior"). Move the two benchmark-badge `drawRoundRect` + `drawText` calls to
   after the data points (step 5), before the scrub tooltip. The dashed benchmark *lines* stay
   where they are, under the data.
2. **Repeated dates.** Three attempts on Nov 26 render "Nov 26 / Nov 26 / Nov 26". When choosing
   tick indices, skip any tick whose formatted label equals the previously drawn label. The
   vertical gridline is skipped with it.

## 6. Constraints for this change

- **One header, not two.** The event report and the breakdown must both import
  `ui/components/CollapsibleSectionHeader`. Copying it into `AthleteDashboardScreen` would bring
  back the drift this change removes.
- **Scores keep going through `formatScore`.** That covers the row's secondary line and the scrub
  tooltip. Only tick labels use `formatTick`, because ticks are axis values, not recorded scores.
- **Zone colours** still come from `performanceZoneColors` / `zoneColors`. Don't put a hex or a
  threshold in the row.
- `NormBandLineChart` has one caller (`AthleteTestDetailScreen`). Removing the `selectedRange`
  parameter can't break anything else; check with `grep -rn "NormBandLineChart(" app/src`.

## 7. Verification

- **Unit, `ChartAxisTest`** (new, JUnit4, alongside `LastEventSummaryTest`):
  - `niceAxis(listOf(66.0, 118.0, 40.0, 70.0))` → min 0, max 120, step 30.
  - Lower-is-better data `listOf(1.81, 6.91, 6.07, 2.45, 3.30)` → step 2 (or 2.5); every value is
    inside the bounds and min = 0.
  - Negative values `listOf(-4.0, 12.0)` → min < 0 (today's code clamps it: this case **fails on
    the current implementation**).
  - Single value `listOf(10.0)` → non-zero span, at least 2 ticks.
  - `integerSteps = true` with `listOf(6.05, 8.10)` → step ≥ 1, and every tick is a whole number.
  - `formatTick(2.5, 2.5, NUMERIC) == "2.5"`, `formatTick(30.0, 30.0, NUMERIC) == "30"`,
    `formatTick(8.0, 1.0, MULTI_STAGE) == "8"`.
- **Build:** `gradlew assembleDebug`, then `gradlew test`.
- **Manual** (emulator `Medium_Phone`, athlete Lara Croft), at font scale 1.0 **and** 1.3
  (`adb shell settings put system font_scale 1.3`, then reset to 1.0):
  1. Reports → Athlete Profile → scroll to Individual Test Breakdown. The badge reads "20 tests"
     on one line, and there's no subtitle.
  2. Expand. Every row shows the name over "score unit", with the percentile + delta over the
     zone tag on the right. "5-10-5 Shuttle Run" is no longer truncated at 1.0.
  3. Open **1RM Squat** (11 attempts). There are no range chips. The y-axis reads 0 / 30 / 60 /
     90 / 120 with a "kg" caption, all 11 points plot, and the "Superior (70)" badge sits above
     the line.
  4. Back → open **Ball Chase Test** (3 same-day attempts). The caption reads "seconds · lower is
     better", the ticks are round, the badges aren't crossed by the line, and there's one
     "Nov 26" date label.
  5. Event Report → any event with results → Leaderboard. The header looks as it did before
     (shared component, no regression).
  6. Light theme: repeat 1–3 once.

*Why this wasn't caught:* every screen was checked at font scale 1.0 on a 1080 px-wide emulator,
where the count badge has ~60 px to spare. One pass at 1.3 shows all three wrap bugs.

## 8. Other UI issues noticed (not in this spec; each is a small follow-up)

1. **Attempts list scores are ElectricBlue `headlineSmall`**, not zone-coloured, and larger than
   the date. That's the same mismatch as item 2, on the next card down. The natural next step is
   to restyle it to this leaderboard row.
2. **"Healthy" vs "Healthy Fitness Zone".** The breakdown and charts use `zoneLabel()`
   ("Healthy"). The Latest-result card and the Attempts rows use the norm row's
   `classificationLabel` ("Healthy Fitness Zone"), which wraps onto two lines in the Latest-result
   chip at font scale 1.3.
3. **Long times read as "362.00 seconds".** The 1 km run is 6:02.00. Input already accepts m:ss
   (`TimeEntry`, the 2026-12-11 spec), but display doesn't.
4. **Event Report → Session Metrics shows Max 0 / Avg 0 / Min 0** for a test with no results
   ("all testing", 1 km Run). It should read "—".
