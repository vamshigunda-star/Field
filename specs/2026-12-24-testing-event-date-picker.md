# Spec: Let the coach set the date of a testing event

## 0. Open question (answer changes scope)
**Should the coach also be able to change the date of an event that already exists?**

- **Assumed here: no — date is chosen at creation only.** That covers the request ("enter data
  conducted on a different date") and needs no new use case or edit screen.
- If yes, add `UpdateEventDateUseCase` + `TestingRepository.updateEvent(...)` and a date row on the
  session report's overflow menu. Everything in §5.3 (results read the event date, not their own
  timestamp) is required either way, so it is not wasted.

Second, smaller call made on your behalf: **future dates are not selectable.** A testing event
records scores now; planning sessions ahead is a different feature (scheduling), and a future-dated
event would sort above every real one on the dashboard.

## 1. Objective & scope
- **As a coach**, I want to set the date a testing event took place, defaulting to today, so I can
  enter scores from a paper sheet or a day without the tablet and have them appear on the right day
  in every report and trend.
- **In scope:**
  - A date row on Create Testing Event showing today ("Today · Thu, 24 Dec 2026"), tapping opens a
    Material 3 `DatePickerDialog` (past or today only).
  - The chosen date stored as `TestingEvent.date` (the column already exists).
  - Everything downstream that should mean *when the test happened* reads the event date — today
    some of it reads `TestResult.createdAt` (when the score was typed), which makes a backdated
    event look like it happened today. See §2 Drift.
  - The athlete's age for norm lookup is their age **on the event date**, not on the day of entry.
- **Out of scope:**
  - Editing an existing event's date (§0).
  - Quick Test (`QuickTestViewModel` keeps `date = System.currentTimeMillis()` — it is a
    "right now" tool by design).
  - Time-of-day picking. Coaches think in days; see §5.4 for how the time part is filled.
  - Re-scoring already-saved results whose `ageAtTime` was captured at entry time.

## 2. Verified context
- **Read:**
  - `ui/testing/CreateEventViewModel.kt:287` — the only creation path; hard-codes
    `date = System.currentTimeMillis()`.
  - `domain/usecase/testing/CreateEventUseCase.kt` — already takes `date: Long`; validates name and
    tests only.
  - `domain/model/testing/TestingEvent.kt` / `TestingEventEntity.kt` — `date: Long` exists, plus an
    entity-only `createdAt`. **No schema change; database stays at 18.** Backup already carries the
    event date (`BackupRepositoryImpl.kt:72`, `timestamp = it.date`), so no DTO change either.
  - `ui/testing/CreateEventScreen.kt:464` — Event Name `OutlinedTextField`, the date row goes
    directly under it, same styling.
  - `ui/components/RegisterAthleteSheet.kt:64,183,195` — the existing `DatePickerDialog` +
    `PastOrTodayDates : SelectableDates` pattern to reuse.
  - `ui/testing/TestingGridViewModel.kt:275-284` and `ui/testing/stopwatch/StopwatchViewModel.kt:476,782`
    — `ageAtTime = athlete.currentAge` (age today, not on the event date). Both already load the
    event (`:137`, `:105`).
  - `domain/model/people/Individual.kt` — `currentAge` computed from `System.currentTimeMillis()`.
  - `data/repository/ReportsRepositoryImpl.kt` — group trends (`:220`), session lists, radar
    timeline (`GetAthleteRadarTimelineUseCase.kt:72`) already use `event.date`. **But:**
    - `:473-509` athlete test detail sorts by and displays `r.createdAt`;
    - `:576` `previousHeadline` orders readings by `TestReading.recordedAt` (= max trial
      `createdAt`) while comparing against `event.date`;
    - `:369` "latest event" fallback picks by `createdAt`.
  - `util/CsvExporter.kt:46,68` — the Date column prints `result.createdAt`.
- **Versions in play:** `composeBom = "2026.09.00"` (Material 3 `DatePicker`, `DatePickerDialog`,
  `SelectableDates` — already used, still `@ExperimentalMaterial3Api`).
- **Drift noticed:**
  - Two clocks for "when": reports mostly use `event.date`, while athlete test detail, CSV export
    and the "previous reading" delta use `TestResult.createdAt`. Harmless while the two were always
    the same day; this feature separates them, so unifying is in scope (§5.3).
  - `CreateEventViewModel` injects `PeopleRepository` and imports `data.storage.CustomPresetsStore`
    (a `data.*` import in `ui/`). Pre-existing; not touched here.
  - `Individual.currentAge` KDoc says "student" — lexicon drift, noted only.

## 3. Files
| Action | Path | Purpose |
|---|---|---|
| MODIFY | `domain/model/people/Individual.kt` | Add `ageOn(epochMillis)`; `currentAge` delegates to it |
| MODIFY | `domain/usecase/testing/CreateEventUseCase.kt` | Reject a future date |
| NEW | `domain/model/testing/EventDate.kt` | Pure helpers: picker-UTC-midnight ↔ stored millis, `isToday` |
| MODIFY | `ui/testing/CreateEventViewModel.kt` | `eventDate` in state, picker actions, pass to use case |
| MODIFY | `ui/testing/CreateEventScreen.kt` | Date row + `DatePickerDialog`; date in `CompactEventDetailsBar` |
| NEW | `ui/components/PastOrTodayDates.kt` | Move `PastOrTodayDates` out of `RegisterAthleteSheet` to share it |
| MODIFY | `ui/components/RegisterAthleteSheet.kt` | Import the shared `PastOrTodayDates` |
| MODIFY | `ui/testing/TestingGridViewModel.kt` | `ageAtTime = athlete.ageOn(event.date)` |
| MODIFY | `ui/testing/stopwatch/StopwatchViewModel.kt` | Same, both new-trial call sites |
| MODIFY | `data/repository/ReportsRepositoryImpl.kt` | Test detail + `previousHeadline` + latest-event use event date |
| MODIFY | `util/CsvExporter.kt` | Date column = event date (callers pass the event map) |
| NEW | `app/src/test/.../domain/model/testing/EventDateTest.kt` | Conversion + timezone tests |
| NEW | `app/src/test/.../ui/testing/CreateEventDateTest.kt` | ViewModel default/select/pass-through |
| MODIFY/NEW | `app/src/test/.../domain/usecase/testing/CreateEventUseCaseTest.kt` | Future-date rejection |

(All `main` paths under `app/src/main/java/com/vamshi/field/`.)

## 4. Contracts

```kotlin
// domain/model/people/Individual.kt — inside the data class
/** Whole years on [epochMillis]. The norm lookup must use the age on the day the test happened. */
fun ageOn(epochMillis: Long): Int = ((epochMillis - dateOfBirth) / 31_557_600_000L).toInt()

val currentAge: Int
    get() = ageOn(System.currentTimeMillis())
```

```kotlin
// domain/model/testing/EventDate.kt  (pure Kotlin, java.time only)
package com.vamshi.field.domain.model.testing

/**
 * Material's DatePicker speaks UTC-midnight millis; TestingEvent.date is a real instant.
 * Converting with the device zone instead of UTC shifts the day for coaches west of UTC.
 */
object EventDate {
    /** Picker value → stored instant: that calendar day at [timeOfDay] in [zone]. */
    fun fromPicker(utcMidnightMillis: Long, timeOfDay: LocalTime, zone: ZoneId): Long

    /** Stored instant → picker value (UTC midnight of its local calendar day). */
    fun toPicker(epochMillis: Long, zone: ZoneId): Long

    fun isToday(epochMillis: Long, now: Long, zone: ZoneId): Boolean
}
```

```kotlin
// domain/usecase/testing/CreateEventUseCase.kt — new check, after the existing two
if (date > clock()) return Result.failure(IllegalArgumentException("Event date can't be in the future"))
// constructor gains `private val clock: () -> Long = System::currentTimeMillis` for tests.
// Hilt: keep the @Inject constructor; a defaulted lambda param needs @JvmOverloads-free handling —
// simplest is an `internal var clock` like GetAthleteRadarTimelineUseCase.zoneId.
```

```kotlin
// ui/testing/CreateEventViewModel.kt — additions only
data class CreateEventUiState(
    // …existing fields…
    /** Instant stored as TestingEvent.date. Today (now) until the coach picks another day. */
    val eventDate: Long = System.currentTimeMillis(),
    /** Derived in withDerived(); the screen shows "Today ·" when true. */
    val isEventDateToday: Boolean = true,
    val isDatePickerOpen: Boolean = false,
)

sealed interface CreateEventAction {
    // …existing…
    data object OpenDatePicker : CreateEventAction
    data object DismissDatePicker : CreateEventAction
    /** Raw DatePicker value (UTC midnight). The ViewModel converts it; the screen never does. */
    data class SelectEventDate(val pickerUtcMillis: Long) : CreateEventAction
}
```

## 5. Implementation, layer by layer

### 5.1 Domain
1. `Individual.ageOn(...)` as above; `currentAge` delegates. This keeps *one* age formula, honouring
   the CLAUDE.md "never re-derive age from millis" rule.
2. `EventDate` helpers. `fromPicker`: `Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
   .atTime(timeOfDay).atZone(zone).toInstant().toEpochMilli()`. `toPicker`: the reverse via
   `LocalDate.atStartOfDay(ZoneOffset.UTC)`.
3. `CreateEventUseCase`: future-date guard (defence in depth — the picker already blocks it).

### 5.2 Presentation
4. `CreateEventViewModel`:
   - `OpenDatePicker` / `DismissDatePicker` toggle `isDatePickerOpen`.
   - `SelectEventDate`: if the picked day is today → `eventDate = System.currentTimeMillis()`;
     otherwise `EventDate.fromPicker(picked, LocalTime.now(zone), zone)` (see §5.4). Close the
     picker, run `withDerived()`.
   - `withDerived()` also sets `isEventDateToday`.
   - `createEvent()`: pass `date = state.eventDate` instead of `System.currentTimeMillis()`.
   - Keep the date **out** of `missingRequirement` — it always has a valid value.
5. `CreateEventScreen`:
   - Directly under Event Name, a read-only row styled like the name field (14 dp shape, same
     colours): leading `Icons.Default.CalendarMonth`, label "Test date", value
     "Today · Thu, 24 Dec 2026" or "Mon, 14 Dec 2026", trailing `Icons.Default.Edit`. Whole row is
     clickable → `OpenDatePicker`. Use a `Surface`/`OutlinedCard` with `Role.Button`, not a disabled
     `OutlinedTextField` (disabled fields read as greyed-out and fail TalkBack's "button" role).
   - Format with `DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())` remembered
     once — formatting a single value in composition is fine, no list involved.
   - When `isDatePickerOpen`: `DatePickerDialog` with `rememberDatePickerState(
     initialSelectedDateMillis = EventDate.toPicker(uiState.eventDate, zone),
     selectableDates = PastOrTodayDates)`; confirm button "OK" sends
     `SelectEventDate(state.selectedDateMillis!!)` (disable it while null), "Cancel" dismisses.
     Use the default `DatePicker` (calendar grid with the mode toggle to type a date) — that is the
     modern M3 picker; no third-party library.
   - Show a small "Backdated" `AssistChip`-style tag beside the value when not today, so a coach
     who changed it by accident sees it before tapping Start.
   - `CompactEventDetailsBar`: append " · 14 Dec" when not today, so the collapsed bar doesn't hide
     a backdated event.
6. Move `PastOrTodayDates` to `ui/components/PastOrTodayDates.kt` (`internal`), update
   `RegisterAthleteSheet` import. Same behaviour, now shared.

### 5.3 Make "when it happened" mean the event date everywhere
7. Age at test: `TestingGridViewModel` (`:277`) and `StopwatchViewModel` (`:476`, `:782`) use
   `athlete.ageOn(event.date)`; both already hold the loaded event — keep it in a field if it is
   currently a local. Without this, a 13-year-old tested in November but entered after their
   December birthday is graded as 14 — possibly the next age bracket.
8. `ReportsRepositoryImpl`:
   - Athlete test detail (`:473`): sort by `(eventDate, createdAt)` where
     `eventDate = allEvents[r.eventId]?.date ?: r.createdAt`; `AttemptRow.date` and
     `NormBandsForAge.date` use that `eventDate`. `createdAt` remains the tiebreak so trial order
     inside one event is unchanged. Build an `associateBy { it.id }` map once instead of the
     current `allEvents.find` per row.
   - `previousHeadline` (`:576`): order by the reading's event date
     (`eventDates[reading.eventId] ?: reading.recordedAt`), not `recordedAt`. Today a backdated
     event's readings have `recordedAt` = entry day, so they'd be skipped as "previous" for any
     session dated before the entry day — the "change since last" arrows would compare against the
     wrong session.
   - Latest-event fallback (`:369`): pick by event date.
   - Leave `TestReading.recordedAt` itself alone (domain, used within an event); the repository
     supplies event dates.
9. `CsvExporter`: Date column prints the event's date (`yyyy-MM-dd`, drop `HH:mm` — the time part
   of a backdated event is synthetic). Callers already have events or can pass a
   `Map<String, Long>` of eventId → date; fall back to `createdAt` when absent.

### 5.4 The time part of a backdated date
The picker gives a day, `TestingEvent.date` is an instant. For "today" keep the real now (unchanged
behaviour). For another day use **that day at the current local time-of-day**. Midnight would put
every backdated event before any same-day real event; noon would collide oddly with real morning
sessions; current time keeps two events made on the same day in creation order. The dashboard's
`formatEventMetadata` shows a time — acceptable, but if it reads wrong in manual testing, show the
time only when the event is today.

## 6. Constraints for this change
- **No schema change.** `testing_events.date` exists; do not add a column, do not bump past 18, do
  not touch `build_prepackaged_db.py`.
- **Never overwrite `TestResult.createdAt` with the event date.** It orders trials within an event
  (`toReadings`, stopwatch in-place corrections at `StopwatchViewModel.kt:647-655` rely on it) and
  is the honest "entered at" record.
- **UTC vs device zone** in picker conversion: the DatePicker value is UTC midnight. Converting it
  with `ZoneId.systemDefault()` shifts the day for any coach west of UTC. All conversion lives in
  `EventDate`, never inline in the Composable.
- ViewModel state changes via `_uiState.update { … }` only; the date row's state is hoisted (no
  `remember { mutableStateOf }` for the selected date in the screen — `isDatePickerOpen` lives in
  `UiState` so rotation doesn't lose it).

## 7. Verification
- **Unit:**
  - `EventDateTest`: `fromPicker`/`toPicker` round-trip for `Asia/Kolkata`, `America/Los_Angeles`,
    `Pacific/Kiritimati` (UTC+14), and a DST-transition day in `Europe/London`; `isToday` around
    local midnight.
  - `CreateEventDateTest` (copy setup from `CreateEventMissingRequirementTest`): default is today
    and `isEventDateToday`; `SelectEventDate` for a past day sets that day and clears the flag;
    `CreateEvent` passes the chosen date to `CreateEventUseCase` (fake repository captures it).
  - `CreateEventUseCaseTest`: future date → failure, nothing saved.
  - `Individual.ageOn`: day before vs day of a birthday; `currentAge == ageOn(now)`.
  - Reports: two events for one athlete — event A dated 1 Dec but created 24 Dec, event B dated
    15 Dec created 15 Dec. Assert test-detail order is A, B; B's previous headline is A; CSV date
    for A is `2026-12-01`. **This test fails today.**
- **Build:** `gradlew assembleDebug`, then `gradlew test`.
- **Manual (device):**
  1. Create Testing Event → row shows "Today · <date>". Start an event without touching it →
     dashboard shows it as today (unchanged behaviour).
  2. Tap the row → calendar opens on today; tomorrow is greyed out. Switch to text-input mode, type
     a date → OK. Row shows the date and "Backdated".
  3. Open a test category so the summary bar collapses → it shows the short date.
  4. Rotate while the picker is open → picker stays open.
  5. Enter scores for an athlete whose birthday falls between the chosen date and today → the
     percentile matches the norm for their *earlier* age.
  6. Athlete profile → test detail: the backdated session sits in date order with the right date;
     group overview trend places it on the chosen day; export CSV and check the Date column.
  7. Set device timezone to `America/New_York`, repeat step 2 → the same calendar day is stored and
     shown (no off-by-one).

Why it wasn't caught before: event date and result `createdAt` were always the same moment, so no
test could tell which one a screen was reading.

## Implementation notes (2026-12-24)
- **Wider than §5.3 planned.** Ordering by save time wasn't limited to `previousHeadline`: the
  leaderboard's "improved" arrow, the radar's "latest reading" and the dashboard tiles all order by
  `TestReading.recordedAt`. Rather than patch each, `TestReading` gained `eventDate: Long?` and
  `recordedAt` now returns it (falling back to the newest trial's `createdAt`). `toReadings` takes
  an optional `eventDateOf`; `ReportsRepositoryImpl.readingsOf`, `GetGroupLeaderboardUseCase` and
  `GetAthleteRadarDataUseCase` pass it. Trials inside one event still order by `createdAt`.
- `PastOrTodayDates` now compares calendar days. The old millis comparison greyed out today just
  after midnight east of UTC and offered tomorrow in the evening west of UTC; the birth-date picker
  gets the fix too.
- CSV Date column is now `yyyy-MM-dd` (no time).
- `BackdatedEventOrderingTest` fails on the pre-change leaderboard and passes now.
