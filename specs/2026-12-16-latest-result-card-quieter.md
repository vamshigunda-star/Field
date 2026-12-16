# Spec: Make "Latest result" on the test History screen less prominent

Small UI change to one composable. No schema change, no ViewModel change.

## Is the card needed?

**Mostly not.** Everything on it is already on the same screen, except one thing:

| On the Latest result card | Also shown on this screen? |
|---|---|
| Date | Yes: the first row of Attempts, and the last point on the chart |
| Score + unit | Yes: the first row of Attempts (in the same large blue style) |
| Zone ("Needs Improvement") | Yes: the first row of Attempts |
| **Percentile ("20th")** | **No.** Attempt rows don't show it (`AttemptRowView`, `AthleteTestDetailScreen.kt:462`) |

It's also the loudest thing on the screen:
- The whole card is tinted in the zone colour (`colors.bg` at 0.30 dark / 0.85 light).
- The score is `headlineSmall` in the zone colour.
- The zone chip wraps onto two lines at font scale 1.3.
- It takes about 140 dp between the chart and the attempts.

So deleting it outright would lose the percentile.

**Decision (change it if you disagree):** drop the separate card. Put one compact, neutral
"Latest" line inside the History card, under the chart. It keeps the percentile without
shouting. The alternative is to delete the card and add a `PercentileChip` to each attempt row
instead. That's more change to a row that is itself due for a restyle (follow-up 1 in the
2026-12-16 polish spec).

## Change

File: `app/src/main/java/com/vamshi/field/ui/athlete/AthleteTestDetailScreen.kt`

1. Delete the `// 2. Middle: Latest Result Card` `item { … }` block (the `Card` tinted with
   `zoneColors(cls, isDark)`).
2. Inside the History card's `Column`, after the `NormBandLineChart` / "Record 2 or more…"
   branch, add a latest line when `latest != null`:
   - A `HorizontalDivider` in `outlineVariant` at 0.45 alpha. This is the same divider the
     breakdown card's footer uses.
   - A `Row(verticalAlignment = CenterVertically, spacedBy(12.dp))`, using the same sizes as
     `AthleteLeaderRow`:
     - **Left** `Column(Modifier.weight(1f), spacedBy(2.dp))`:
       - `"Latest · ${df.format(Date(latest.date))}"`: `labelMedium`, `onSurfaceVariant`.
       - `"${formatScore(latest.rawScore, data.test.inputParadigm)} ${data.test.unit}"`:
         `titleSmall` Bold, `onSurface`. Neutral colour, not zone colour.
     - **Right** `Column(horizontalAlignment = End, spacedBy(4.dp))`:
       - `PercentileChip(latest.percentile)`.
       - The small zone tag (`Surface(RoundedCornerShape(5.dp), zone.background)` + `labelSmall`
         SemiBold, `maxLines = 1`, `softWrap = false`), as in `AthleteLeaderRow:147-165`.
       - Label: `latest.classificationLabel?.takeIf { it.isNotBlank() } ?: zoneLabel(cls)`. This
         is the same label logic as today, so this change doesn't touch the "Healthy" vs
         "Healthy Fitness Zone" wording.
3. Remove any locals or imports that only the old card used (the `zoneColors` call, and
   `headlineSmall`/`colors.fg` styling). Keep `latest`, `df` and `isDark`; other blocks use them.

The zone colour still appears, but only in the two small chips, as on the leaderboard and the
breakdown rows.

## Constraints

- Scores go through `formatScore`, and zone colours through `performanceZoneColors` /
  `zoneColors`. No hex values and no re-typed thresholds.
- With 0 attempts `latest` is null: render nothing. Don't show an empty "Latest" row.

## Verification

- `gradlew assembleDebug`, then `gradlew test`. No new unit test: this is layout only.
- Emulator, Lara Croft, at font scale 1.0 and 1.3:
  - **1RM Squat:** under the chart, the line reads "Latest · Oct 7, 2026 / 66 kg" on the left
    and "60th" over a one-line "Healthy Fitness Zone" tag on the right. There's no tinted card,
    and Attempts now starts directly below the History card.
  - **Ball Chase:** the same, with "6.07 seconds", "20th" and "Needs Improvement" on one line.
  - **An athlete with exactly 1 attempt:** "Record 2 or more attempts…" with the Latest line
    under it.
