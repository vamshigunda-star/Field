# Spec: Longer app tour — create an event, record a score, read the test breakdown and trend

## 0. Open question (answer changes scope)

**The new steps write real data.** The current tour never writes: Group Testing opens the shipped
sample session. The new flow has the coach pick tests, tap **Start Group Testing** and type a score.
`CreateEventViewModel.createEvent()` inserts a `testing_events` row, and
`TestingGridViewModel.saveScore()` inserts a `test_results` row straight away. There is no draft
mode to borrow.

There are three ways to handle it:

- **A. Practice event, removed when the tour ends (this spec assumes A).** The event really is
  created and the score really is saved, so the coach sees the true screens. When the tour finishes
  or is skipped, the event is deleted. `test_results` and `event_test_cross_ref` both declare
  `onDelete = CASCADE` on the event, so one `deleteEventById` removes everything the tour wrote. If
  the app is killed mid-tour, the event is deleted on the next launch.
- **B. Keep it.** The practice event stays as the coach's first real event. It's simpler, but it
  leaves a "Tour practice" event in Reports, the Event Report and Backups.
- **C. Ask at Done:** "Keep the practice event?" This is A plus one dialog.

Pick B or C and only §5.2 and §5.7 change.

## 1. Objective & scope

- **As a coach** using Field for the first time, I want the tour to walk me through creating an
  event, entering a score, and reading an athlete's per-test results and trend, so that I've done
  each core task once before I do it for real.
- **In scope:**
  1. **Create event.** Group Testing opens **Create Testing Event** with the group and a name
     filled in. The coach opens *Muscular Endurance* and selects at least two tests (Push-Up Test
     (1 Min) and Plank Hold are suggested), then taps Start.
  2. **Live testing, split into several steps:** test tabs and the progress banner; the top-bar
     Leaderboard and Session Report; where scores go and the three capture methods (individual
     timer, group/heat timer, manual keypad); entering one score; how to finish.
  3. **Reports:** after the radar, the *Individual Test Breakdown* card, then tapping a test to see
     its trend chart (`NormBandLineChart` on `AthleteTestDetailScreen`).
  4. Practice-event cleanup (§0 A).
  5. Rework `TourController` from hand-written `when` blocks into a step table. Sixteen steps
     can't be maintained as two parallel switch statements.
- **Out of scope:** the stopwatch screens (the tour never opens them; see §6); spotlighting
  inside dialogs; changing the welcome prompt or the replay entry points; any schema, CSV or
  prepackaged-DB change.

## 2. Verified context

- **Read:**
  - `ui/tour/TourModels.kt`, `TourController.kt`, `TourSpotlightOverlay.kt`: 7 hard-coded steps;
    `next()`/`back()` are `when` blocks; TAP_TARGET steps consume the tap in
    `onTargetTapped`.
  - `ui/testing/CreateEventViewModel.kt` / `CreateEventScreen.kt`:
    - The route only takes `recommendationId` and `testIds`.
    - `missingRequirement()` requires group → name → ≥1 test.
    - The details item disappears while a category is open (`detailsCollapsed`).
    - Categories are items keyed `category_${id}`; Start lives in the Scaffold `bottomBar`.
  - `ui/testing/TestingGridViewModel.kt` / `TestingGridComponents.kt` / `TestingGridScreen.kt`:
    - A cell tap on a test where `FitnessTest.canUseStopwatch` (`isTimeBased && inputParadigm == CHRONO`)
      navigates to the stopwatch.
    - A long press on an unsaved timed cell opens `TimingChoiceDialog` (Individual Timer /
      Group / Heat Timer / Manual Keypad Entry).
    - Other tests open `ScoreEntryDialog` through `OnStartEditing`.
    - Top-bar actions are Leaderboard and Session Report.
    - `BackHandler(enabled = !tourActive)` is already in place.
  - `assets/test_categories.csv`, `tests.csv`:
    - `cat_muscular_endurance` holds `test_push_up_test_1_min` (MANUAL_ENTRY, reps) and
      `test_plank_hold` (INDIVIDUAL, CHRONO, so stopwatch-capable), plus 5 others.
  - `ui/athlete/AthleteDashboardScreen.kt`:
    - `AthleteBody` items: [header], radar, `IndividualTestBreakdownCard`, flags, missing tests.
    - A tile tap sends `OnNavigateToTest`, and ReportScreen routes it to `Screen.AthleteTestDetail`.
  - `ui/athlete/AthleteTestDetailScreen.kt`: the first item is the history card holding
    `NormBandLineChart`.
  - `data/local/entities/testing/TestResultEntity.kt`, `EventTestCrossRef.kt`: both CASCADE on
    event delete.
  - `TestingRepository.deleteEventById` exists.
  - `DiscardEmptyEventUseCase` is the model to copy.
  - Test fakes: `FakeTestingRepository`, `FakePeopleRepository`.
- **Versions in play:** nothing new. No dependency changes.
- **Schema:** none. Room stays at **18**; no CSV or prepackaged-DB change.
- **Drift noticed:**
  - `CreateEventViewModel` imports `data.storage.CustomPresetsStore` and injects
    `PeopleRepository` directly. Both are existing violations; they're noted here but out of scope.
  - The `TourModels.kt` KDoc says "The tour reads the shipped sample data and never writes". That
    stops being true; update it.

## 3. Files

| Action | Path | Purpose |
|---|---|---|
| MODIFY | `domain/repository/TourPreferencesRepository.kt` | Add practice-event id get/set |
| MODIFY | `data/storage/OnboardingPreferencesStore.kt` | Key `tour_practice_event_id` |
| NEW | `domain/usecase/tour/DeleteTourPracticeEventUseCase.kt` | Delete the stored practice event, clear the key |
| MODIFY | `ui/tour/TourModels.kt` | New step list, chapters, availability, signals, copy |
| MODIFY | `ui/tour/TourController.kt` | Table-driven next/back, signals, practice event, step readiness |
| MODIFY | `ui/tour/TourSpotlightOverlay.kt` | Chapter label, gated Next, capture legend, `TAP_THROUGH` mode |
| NEW | `ui/testing/CaptureMethodCopy.kt` | Labels/icons shared by `TimingChoiceDialog` and the tour legend |
| MODIFY | `ui/navigation/Screen.kt` | `CreateEvent` route gains `groupId`, `eventName` |
| MODIFY | `ui/navigation/NavGraph.kt` | New nav requests; `LeaveDemoScreens` covers the new routes |
| MODIFY | `MainActivity.kt` | Wire `onPracticeEventCreated`; cleanup on finish and on cold start |
| MODIFY | `ui/dashboard/DashboardScreen.kt`, `DashboardViewModel.kt` | Group Testing → create event; drop the event lookup for the tour |
| MODIFY | `ui/testing/CreateEventViewModel.kt` | Prefill from the `groupId` / `eventName` args |
| MODIFY | `ui/testing/CreateEventScreen.kt` | Tags, signals (category opened, test count, event created) |
| MODIFY | `ui/testing/TestingGridScreen.kt`, `TestingGridComponents.kt` | Tags, entry-cell intercept, score-saved signal |
| MODIFY | `ui/athlete/AthleteDashboardScreen.kt` | Breakdown card / first row modifiers, scroll to the breakdown |
| MODIFY | `ui/report/ReportScreen.kt` | Pass the breakdown modifiers on the new steps |
| MODIFY | `ui/athlete/AthleteTestDetailScreen.kt` | Tag the trend chart card |
| MODIFY | `app/src/test/.../ui/tour/TourControllerTest.kt` | Rewrite for the new sequence |
| NEW | `app/src/test/.../domain/usecase/tour/DeleteTourPracticeEventUseCaseTest.kt` | |
| NEW | `app/src/test/.../ui/testing/CreateEventPrefillTest.kt` | |
| MODIFY | `DEVELOPMENT_CONTEXT.md` | Tour section: new steps, practice event |

## 4. Contracts

### 4.1 The new step list

The step names lose their numbers, because the numbers shift whenever a step is added. The counter
counts only the steps available for this run (see `isAvailable`).

| # | `TourStep` | Chapter | Screen | Target | Advance |
|---|---|---|---|---|---|
| 1 | `TAP_ROSTER` | Roster | HOME | `NAV_ROSTER` | TAP_TARGET |
| 2 | `SQUADS` | Roster | ROSTER | `ROSTER_GROUP_CARD` | NEXT |
| 3 | `TAP_GROUP_TESTING` | Create an event | HOME | `HOME_GROUP_TESTING_CARD` | TAP_TARGET → create event |
| 4 | `OPEN_CATEGORY` | Create an event | CREATE_EVENT | `CREATE_EVENT_CATEGORY` | TAP_THROUGH, waits for `CategoryOpened` |
| 5 | `PICK_TESTS` | Create an event | CREATE_EVENT | `CREATE_EVENT_CATEGORY` | NEXT, gated on ≥ 2 tests |
| 6 | `TAP_START` | Create an event | CREATE_EVENT | `CREATE_EVENT_START` | TAP_THROUGH, waits for `EventCreated` |
| 7 | `GRID_TABS` | Live testing | GRID | `TESTING_GRID_TABS` (tabs + progress banner) | NEXT, no Back |
| 8 | `GRID_TOOLBAR` | Live testing | GRID | `TESTING_GRID_TOOLBAR` (Leaderboard + Session Report) | NEXT |
| 9 | `GRID_CAPTURE` | Live testing | GRID | `TESTING_GRID_ENTRY_ROW` | NEXT, capture legend |
| 10 | `ENTER_SCORE` | Live testing | GRID | `TESTING_GRID_ENTRY_CELL` | TAP_THROUGH, waits for `ScoreSaved` |
| 11 | `FINISH_SESSION` | Live testing | GRID | `TESTING_GRID_FINISH` | NEXT |
| 12 | `TAP_REPORTS` | Results | HOME | `NAV_REPORTS` | TAP_TARGET |
| 13 | `READ_ZONES` | Results | REPORTS | `REPORTS_ATHLETE_RADAR` | NEXT, zone legend |
| 14 | `TAP_TEST_ROW` | Results | REPORTS | `REPORTS_TEST_BREAKDOWN` | TAP_TARGET on the first row |
| 15 | `TREND_CHART` | Results | TEST_DETAIL | `TEST_DETAIL_TREND_CHART` | NEXT |
| 16 | `DONE` | — | (stay) | none | Done |

- **Step 12 navigates to HOME first,** so that the Reports tab is a real tap, as it is today.
- **Step 14 merges "show the breakdown" and "tap a test" into one step.** The spotlight covers the
  whole card. The card text explains it and asks the coach to tap a test. Only the first row's tap
  is consumed (target id `REPORTS_TEST_ROW`), but the cutout is the card.
  - Two ids are needed because the spotlight (the card) and the tap (the first row) differ. Model
    this as `TourStepSpec.tapTargetId: TourTargetId? = null`, which defaults to `targetId`.

```kotlin
// ui/tour/TourModels.kt
enum class TourScreen { HOME, ROSTER, CREATE_EVENT, GRID, REPORTS, TEST_DETAIL, STAY }

enum class TourChapter(val label: String) {
    ROSTER("Roster"), CREATE_EVENT("Create an event"), LIVE_TESTING("Live testing"), RESULTS("Results"), NONE("")
}

enum class TourStep(val chapter: TourChapter, val screen: TourScreen) {
    TAP_ROSTER(TourChapter.ROSTER, TourScreen.HOME),
    SQUADS(TourChapter.ROSTER, TourScreen.ROSTER),
    TAP_GROUP_TESTING(TourChapter.CREATE_EVENT, TourScreen.HOME),
    OPEN_CATEGORY(TourChapter.CREATE_EVENT, TourScreen.CREATE_EVENT),
    PICK_TESTS(TourChapter.CREATE_EVENT, TourScreen.CREATE_EVENT),
    TAP_START(TourChapter.CREATE_EVENT, TourScreen.CREATE_EVENT),
    GRID_TABS(TourChapter.LIVE_TESTING, TourScreen.GRID),
    GRID_TOOLBAR(TourChapter.LIVE_TESTING, TourScreen.GRID),
    GRID_CAPTURE(TourChapter.LIVE_TESTING, TourScreen.GRID),
    ENTER_SCORE(TourChapter.LIVE_TESTING, TourScreen.GRID),
    FINISH_SESSION(TourChapter.LIVE_TESTING, TourScreen.GRID),
    TAP_REPORTS(TourChapter.RESULTS, TourScreen.HOME),
    READ_ZONES(TourChapter.RESULTS, TourScreen.REPORTS),
    TAP_TEST_ROW(TourChapter.RESULTS, TourScreen.REPORTS),
    TREND_CHART(TourChapter.RESULTS, TourScreen.TEST_DETAIL),
    DONE(TourChapter.NONE, TourScreen.STAY);

    /** The create/record chapters need a group to create an event for. */
    fun isAvailable(targets: TourDemoTargets): Boolean = when (chapter) {
        TourChapter.CREATE_EVENT, TourChapter.LIVE_TESTING -> targets.groupId != null
        else -> when (this) {
            TAP_TEST_ROW, TREND_CHART -> targets.athleteId != null
            else -> true
        }
    }
}

enum class TourTargetId {
    NAV_ROSTER, ROSTER_GROUP_CARD, HOME_GROUP_TESTING_CARD,
    CREATE_EVENT_CATEGORY, CREATE_EVENT_START,
    TESTING_GRID_TABS, TESTING_GRID_TOOLBAR, TESTING_GRID_ENTRY_ROW, TESTING_GRID_ENTRY_CELL, TESTING_GRID_FINISH,
    NAV_REPORTS, REPORTS_ATHLETE_RADAR, REPORTS_TEST_BREAKDOWN, REPORTS_TEST_ROW, TEST_DETAIL_TREND_CHART,
}
// TESTING_GRID_CONTENT is renamed to TESTING_GRID_TABS.

enum class TourAdvanceMode {
    TAP_TARGET,    // unchanged: the tap is consumed and the tour navigates
    NEXT_BUTTON,   // unchanged
    /** The tap reaches the real control; the screen reports the outcome with a [TourSignal]. */
    TAP_THROUGH,
}

/** Outcomes a screen reports while the tour waits on a TAP_THROUGH step or a gate. */
sealed interface TourSignal {
    data object CategoryOpened : TourSignal
    data class TestsSelected(val count: Int) : TourSignal
    data class EventCreated(val eventId: String, val groupId: String) : TourSignal
    data object ScoreSaved : TourSignal
}

data class TourStepSpec(
    val step: TourStep,
    val targetId: TourTargetId?,
    val advanceMode: TourAdvanceMode,
    val title: String,
    val body: String,
    val tapHint: String? = null,
    val showZoneLegend: Boolean = false,
    val showCaptureLegend: Boolean = false,
    /** Where the tap is caught on a TAP_TARGET step, when it isn't the spotlit area. */
    val tapTargetId: TourTargetId? = null,
    /** Null = Next always enabled. Else the hint shown on a disabled Next until the gate opens. */
    val gateHint: String? = null,
    val canGoBack: Boolean = true,
    val primaryActionLabel: String = "Next",
    /** Filled in by the controller: position among the available steps. */
    val index: Int = 0,
    val totalSteps: Int = 0,
)

data class TourDemoTargets(
    val groupId: String? = null,
    val athleteId: String? = null,
    /** cat_muscular_endurance, or the first category if a future catalog drops it. */
    val categoryId: String? = null,
)
// eventId / eventGroupId / TourEventCandidate are removed: the tour no longer opens the sample session.

data class TourUiState(
    val isActive: Boolean = false,
    val currentStep: TourStep = TourStep.TAP_ROSTER,
    val demoTargets: TourDemoTargets = TourDemoTargets(),
    /** The event the tour created at TAP_START. Deleted when the tour ends. */
    val practiceEventId: String? = null,
)

sealed interface TourNavRequest {
    data object GoHome : TourNavRequest
    data object OpenRoster : TourNavRequest
    data class OpenCreateEvent(val groupId: String, val eventName: String) : TourNavRequest
    data class OpenTestingGrid(val eventId: String, val groupId: String) : TourNavRequest
    data class OpenReports(val athleteId: String?) : TourNavRequest
    data class OpenTestDetail(val athleteId: String, val testId: String) : TourNavRequest
    /** Pop Create Event / the grid / test detail back to Home; elsewhere, stay put. */
    data object LeaveDemoScreens : TourNavRequest
}

object TourDemoIds {
    const val GROUP = "group_varsity_id"
    const val ATHLETE = "athlete_alex"
    const val CATEGORY = "cat_muscular_endurance"
    const val SUGGESTED_TEST_IDS = "test_push_up_test_1_min,test_plank_hold" // copy only, never pre-checked
    const val PRACTICE_EVENT_NAME = "Tour practice"
    const val MIN_TESTS = 2
}
```

### 4.2 Controller

```kotlin
class TourController {
    // existing: state, isStartRequested, navigator, onFinished, register/unregister, currentTargetBounds
    /** Called when the tour creates its practice event, so the host can persist the id. */
    var onPracticeEventCreated: (String) -> Unit = {}

    /** Transient gate state for PICK_TESTS. Not saved: CreateEventScreen re-reports it on recomposition. */
    var selectedTestCount: Int by mutableIntStateOf(0); private set

    val isNextEnabled: Boolean   // false only on PICK_TESTS while selectedTestCount < MIN_TESTS

    fun onSignal(signal: TourSignal)
    fun start(demoTargets: TourDemoTargets)
    fun next(); fun back(); fun onSystemBack(); fun skip(); fun complete()
    fun onTargetTapped(id: TourTargetId): Boolean
}
```

- **`next()` / `back()`:**
  - Move to the next or previous *available* step.
  - If that step's `screen` differs from the current one, call `navigator(requestFor(step))`.
  - One private `requestFor(step)` maps a screen to its request:

| Screen | Request |
|---|---|
| HOME | `GoHome` |
| ROSTER | `OpenRoster` |
| CREATE_EVENT | `OpenCreateEvent(groupId, PRACTICE_EVENT_NAME)` |
| GRID | `OpenTestingGrid(practiceEventId, groupId)`, or null without one |
| REPORTS | `OpenReports(athleteId)` |
| TEST_DETAIL | handled by the tap itself (§5.6) |
| STAY | null |

  - **Exception:** going back from TEST_DETAIL to REPORTS is `OpenReports(athleteId)`, since
    navigating to the Report tab pops test detail anyway.
- **`back()` rules:**
  - No-op when `spec.canGoBack == false`. `GRID_TABS` sets it, because the event already exists
    and Create Event would make a second one.
  - From `TAP_REPORTS` back to `FINISH_SESSION`, it reopens the practice grid.
- **`onSignal` acts only when the signal matches the current step:**

| Signal | On step | Effect |
|---|---|---|
| `CategoryOpened` | `OPEN_CATEGORY` | `next()` |
| `TestsSelected(n)` | `PICK_TESTS` | sets `selectedTestCount = n` |
| `EventCreated(id, g)` | `TAP_START` | sets `practiceEventId = id`, calls `onPracticeEventCreated(id)`, then moves to `GRID_TABS` without navigating (CreateEventScreen already navigates to the grid) |
| `ScoreSaved` | `ENTER_SCORE` | `next()` |

- **`skip()` / `complete()`:** both call `finish()`. That calls `onFinished()`, which deletes the
  practice event (§5.7).
  - `skip()` still sends `LeaveDemoScreens` first. Navigation happens before deletion, so the grid
    never observes its own event vanishing.
  - `complete()` on `DONE` leaves the coach on test detail.
- **Saver:** add `practiceEventId` and `demoTargets.categoryId`, and drop the removed fields.

### 4.3 Domain

```kotlin
// domain/repository/TourPreferencesRepository.kt (add)
suspend fun getTourPracticeEventId(): String?
suspend fun setTourPracticeEventId(eventId: String?)

// domain/usecase/tour/DeleteTourPracticeEventUseCase.kt
class DeleteTourPracticeEventUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val tourPreferences: TourPreferencesRepository,
) {
    /** Deletes the tour's practice event (its results and test links cascade) and forgets it. */
    suspend operator fun invoke() {
        val id = tourPreferences.getTourPracticeEventId() ?: return
        testingRepository.deleteEventById(id)
        tourPreferences.setTourPracticeEventId(null)
    }
}
```

### 4.4 Create Event prefill

```kotlin
// Screen.kt
data object CreateEvent : Screen("create_event?recommendationId={recommendationId}&testIds={testIds}&groupId={groupId}&eventName={eventName}") {
    fun createRoute(recommendationId: String? = null, testIds: List<String> = emptyList(),
                    groupId: String? = null, eventName: String? = null): String // eventName Uri.encode'd
}
```

- `CreateEventViewModel` reads `savedStateHandle["groupId"]` and `["eventName"]`, and applies them
  once:
  - `eventName` straight away.
  - `groupId` on the first `groups` emission that contains it, guarded by a
    `prefillGroupApplied` flag like `requestedTestsApplied`. A missing group is ignored.
- Add the two `navArgument`s (nullable, default null) in NavGraph.

### 4.5 Shared capture-method copy

```kotlin
// ui/testing/CaptureMethodCopy.kt
enum class CaptureMethodCopy(val title: String, val description: String, val icon: ImageVector) {
    INDIVIDUAL("Individual Timer", "Dedicated timer for one athlete", Icons.Default.Person),
    GROUP("Group / Heat Timer", "Mass start with split tap capture", Icons.Default.Groups),
    MANUAL("Manual Keypad Entry", "Type in pre-recorded score numbers", Icons.Default.Edit),
}
```

`TimingChoiceDialog` reads its three cards from this enum. The tour legend renders the same three
entries, so the tour can never describe options the dialog doesn't offer.

## 5. Implementation, layer by layer

### 5.1 Data

- `OnboardingPreferencesStore`: key `tour_practice_event_id`.
  - Get with `prefs.getString`; set with `edit { if (v == null) remove(k) else putString(k, v) }`.
  - It's a suspend one-shot, not a Flow; nothing observes it.

### 5.2 Domain

- Add `DeleteTourPracticeEventUseCase` in a new `domain/usecase/tour/` package.
- No DI change: a constructor-injected use case needs no binding, and `TourPreferencesRepository`
  is already bound in `RepositoryModule`.

### 5.3 Tour models and controller

- Rewrite `tourStepSpec(step, targets)` with the copy below.
  - The controller fills `index`/`totalSteps` from
    `TourStep.entries.filter { it.isAvailable(targets) }`.
  - Keep the copy short: the card is ~360dp wide.

| Step | Title | Body |
|---|---|---|
| TAP_GROUP_TESTING | Create a testing event | Group Testing starts a session for a whole group. Let's set one up — tap it. |
| OPEN_CATEGORY | Choose your tests | We've filled in the group and a name. Tests are grouped by fitness area — open **Muscular Endurance**. |
| PICK_TESTS | Pick at least two | Try **Push-Up Test (1 Min)**, which you count, and **Plank Hold**, which you time. Pick any two or more. Gate hint: "Select at least 2 tests (n selected)" |
| TAP_START | Start the session | Tap **Start Group Testing**. This is a practice event; the tour removes it when you finish. |
| GRID_TABS | One tab per test | Each test you picked is a tab. The banner tracks how many athletes are done. |
| GRID_TOOLBAR | Rankings and reports, live | Leaderboard ranks the group as scores come in. Session Report summarises the event. |
| GRID_CAPTURE | Where scores go | Each row is an athlete. Tap a timed test to open its stopwatch; long-press for the other ways to capture: (capture legend) |
| ENTER_SCORE | Enter a score | Tap the highlighted cell, type a number and save. In the tour this always opens the keypad. |
| FINISH_SESSION | Finish when you're done | Finish Testing closes the session and opens its report. Scores save as you go, so nothing is lost if you stop early. |
| READ_ZONES | (unchanged) | |
| TAP_TEST_ROW | Every test, one line each | The breakdown lists each test with its latest score and zone. Tap a test to see its history. |
| TREND_CHART | Progress over time | Each point is a session. The shaded bands are the norm zones, so you can see when an athlete crosses into a new zone. |
| DONE | (existing copy) | |

- Before writing the TREND_CHART text, check that `NormBandLineChart` really draws zone bands
  for that test. If it doesn't, drop the second sentence rather than describe a chart that
  doesn't exist.

### 5.4 Overlay (`TourSpotlightOverlay.kt`)

- **Chapter label:** shown above the title when `chapter != NONE` (`labelMedium`, `primaryText`).
  The step pill stays "n of 16".
- **Back button:** hidden when `!spec.canGoBack`.
- **Gated Next:** when `!controller.isNextEnabled`, Next is disabled and `gateHint` shows above
  the button row.
- **Capture legend:** when `showCaptureLegend`, a `Column` of the three `CaptureMethodCopy` rows
  (icon + title + one line of description). It's built like the zone legend, but with icons
  instead of `ZoneChip`s.
- **TAP_THROUGH input:**
  - Same as TAP_TARGET: four blockers around the hole, so the hole passes touches.
  - The card shows `tapHint`, not Next.
  - The difference lives in the controls: they don't call `onTargetTapped` for these steps.
- **Spotlight on a `tapTargetId` step:** the cutout uses `targetId`; only `tapTargetId`'s tap is
  consumed.
- **Dialogs:** `ScoreEntryDialog` is a separate window above the overlay, so it gets its own touches.
  - While the grid has `editingCell != null` on ENTER_SCORE, the grid reports
    `controller.setSuspended(true)` (a transient, unsaved `mutableStateOf`). The overlay then draws
    nothing, so the dialog isn't sitting on two scrims.
  - Add `setSuspended` to the controller contract.

### 5.5 Screens

- **DashboardScreen:**
  - `OnCreateEventClick` keeps today's guard.
  - The tour's consumed tap now navigates through `OpenCreateEvent`, via `next()`.
  - `DashboardViewModel` drops the `events` input to `withTourTargets()`.
  - `resolveTourDemoTargets(groupIds, categoryIds, athleteIds, athleteWithResultsId)` needs the
    category ids. Get them from `GetTestLibraryUseCase.getCategories()`; add that use case to the
    ViewModel if it isn't already there.
- **CreateEventScreen** (all tour calls go through `LocalTourController.current`; no ViewModel
  change beyond §4.4):
  - Tag the `category_${targets.categoryId}` card with `CREATE_EVENT_CATEGORY`, and the bottom-bar
    Start `Surface` with `CREATE_EVENT_START`.
  - On OPEN_CATEGORY, scroll the list to that category's index.
  - `LaunchedEffect(uiState.expandedCategoryId)` sends `CategoryOpened` when it equals
    `targets.categoryId`.
  - `LaunchedEffect(uiState.selectedTestIds.size)` sends `TestsSelected(size)`.
  - In the existing `LaunchedEffect(uiState.eventCreated)`, send `EventCreated(eventId, groupId)`
    *before* `onEventCreated(...)` navigates.
  - Leave the Create Event Back arrow and the system Back alone. The tour's newest-registered
    `BackHandler` already wins over system Back; the top-bar arrow sits outside the hole, so it's
    blocked.
- **TestingGridScreen / LiveEntryPhase:**
  - **Tags:**
    - The `Column` holding `TestingProgressBanner` + `ScrollableTabRow` → `TESTING_GRID_TABS`.
    - A `Row` wrapper around the two top-bar `IconButton`s → `TESTING_GRID_TOOLBAR`.
    - The bottom Finish button → `TESTING_GRID_FINISH`.
  - **Entry cell,** resolved in the screen from `gridData`, never in the ViewModel:
    - **Test:** the first of `gridData.tests` with `!canUseStopwatch`, else the first test.
    - **Athlete:** the first of `gridData.students` with `!isRestricted` and
      `id != targets.athleteId`, else the first non-restricted athlete. This keeps the report
      athlete free of practice scores.
    - Compute it in a `remember(gridData)`; it's O(N) and must stay out of composition.
  - **On GRID_CAPTURE and ENTER_SCORE:**
    - Send `OnSelectTestTab(index of entry test)`.
    - Pass `tourEntry: Pair<athleteId, testId>?` into `LiveEntryPhase`, which tags that
      `AthleteRow` as `TESTING_GRID_ENTRY_ROW` and its `ScoreCell` as `TESTING_GRID_ENTRY_CELL`.
  - **Intercept:** on ENTER_SCORE, `onCellClick` / `onCellLongPress` for the entry cell send
    `OnStartEditing(athlete, test)` directly. The tour then never enters the stopwatch, even for a
    timed test.
  - **Score saved:** `LaunchedEffect(entryResult)`, where `entryResult =
    gridData.resultByAthleteAndTest[entry]`, sends `ScoreSaved` once it becomes non-null.
- **ReportScreen / AthleteBody:**
  - Add a `breakdownModifier: Modifier = Modifier` param, plus `firstRowModifier` threaded into
    `IndividualTestBreakdownCard` → the first `TestBreakdownItemRow`. Use the same
    `@Suppress("ModifierParameter")` pattern as `radarModifier`.
  - Replace `scrollToRadar: Boolean` with `scrollTo: AthleteBodyScrollTarget?`
    (`RADAR`, `BREAKDOWN`).
  - The first row's click runs
    `if (controller?.onTargetTapped(REPORTS_TEST_ROW) == true) navigator(OpenTestDetail(athleteId, testId))`.
    - Simpler alternative: the controller's TAP_TEST_ROW `next()` emits `OpenTestDetail` using the
      tapped test id. Pass the id through `onTargetTapped(id, payload: String? = null)`.
    - Pick one and keep it in the controller.
- **AthleteTestDetailScreen:** tag the first item's history `Card` with `TEST_DETAIL_TREND_CHART`.

### 5.6 Navigation (`NavGraph.handleTourNavRequest`)

| Request | Action |
|---|---|
| `OpenCreateEvent` | pop to Dashboard, then `navigate(Screen.CreateEvent.createRoute(groupId = …, eventName = …)) { launchSingleTop = true }` |
| `OpenTestingGrid` | unchanged |
| `OpenTestDetail` | `navigate(Screen.AthleteTestDetail.createRoute(athleteId, testId))` |
| `LeaveDemoScreens` | pop to Dashboard when the current route is CreateEvent, TestingGrid or AthleteTestDetail |

- When Create Event navigates to the grid after the event is created (today's `onEventCreated`
  path), Create Event must drop out of the back stack, so tour Back can never reach it. Check what
  `onEventCreated` does in NavGraph today. If it doesn't already pop CreateEvent, add `popUpTo`
  (CreateEvent, inclusive) there; that's right outside the tour too.

### 5.7 Host (`MainActivity`)

- Inject `DeleteTourPracticeEventUseCase`.
- `onPracticeEventCreated = { id -> lifecycleScope.launch { tourPreferences.setTourPracticeEventId(id) } }`.
- `onFinished` additionally runs `deletePracticeEvent()` in the same launch.
- **Cold start:** one `LaunchedEffect(Unit)` runs `deletePracticeEvent()` if
  `!tourController.state.isActive`. That clears an orphan left by a killed process. A tour restored
  by `rememberSaveable` keeps its event.

## 6. Constraints for this change

- **Never delete anything the coach made.** The use case deletes only the id the tour stored at
  `EventCreated`.
  - The id is stored only from `TourSignal.EventCreated`, and that signal is acted on only on
    `TAP_START`. A coach creating an event normally can never be marked as practice.
  - Test this explicitly.
- **The tour never enters the stopwatch.**
  - `StopwatchViewModel` persists heats and pending entries.
  - A half-finished timed heat from the tour would outlive the event deletion in
    `PendingTestEntry` storage. Check whether those rows cascade before relaxing this.
- **Medical alerts:** the entry athlete skips `isRestricted` athletes, but the row still shows its
  warning icon. Don't hide it.
- **The 80/40 thresholds** stay in `tourZoneLegend()` / `PerformanceThresholds`. Nothing new
  re-types them.
- **No `data.*` import in `ui/tour/`.** Cleanup goes through the domain use case.

## 7. Verification

- **Unit (`TourControllerTest`, rewritten):**
  - Forward walk through all 16 steps emits the expected nav requests.
  - With `groupId = null`, the create and live-testing steps are skipped, and the counter shows 8
    steps.
  - `back()` on `GRID_TABS` is a no-op.
  - `TestsSelected(1)` keeps Next disabled on PICK_TESTS; `TestsSelected(2)` enables it.
  - A signal for another step is ignored: `EventCreated` on `OPEN_CATEGORY` stores no id.
  - `EventCreated` on `TAP_START` stores the id, calls `onPracticeEventCreated`, and emits no nav.
  - `skip()` from a grid step emits `LeaveDemoScreens` before `onFinished`.
  - The Saver round-trips `practiceEventId`.
- **Unit (`DeleteTourPracticeEventUseCaseTest`, using `FakeTestingRepository` plus a fake prefs):**
  - It deletes the stored id and clears it.
  - It's a no-op when nothing is stored.
  - It never touches another event.
- **Unit (`CreateEventPrefillTest`):**
  - The group prefill waits for the group to load.
  - An unknown group is ignored.
  - The name is applied once and not re-applied after the coach edits it.
- **Placement:** keep `TourCardPlacementTest` green. The new gate hint and legend make cards taller,
  so look at the GRID_CAPTURE card on a phone, where it's tallest.
- **Build:** `gradlew assembleDebug`, then `gradlew testDebugUnitTest`, then `gradlew lintDebug`
  (no new warnings in the touched files).
- **Manual, emulator:**
  1. **Fresh install, onboard, Start tour.** Steps 1–2 are unchanged.
  2. **Step 3: tap Group Testing.** Create Event opens with Varsity Football and "Tour practice"
     filled in.
  3. **Step 4.** Taps outside the Muscular Endurance header are blocked. Opening it advances the
     tour.
  4. **Step 5.** Select 1 test: Next stays disabled and shows "1 selected". Select Plank Hold too:
     Next enables.
  5. **Step 6: tap Start.** The grid opens, the card reads "Live testing · 7 of 16", and Back is
     hidden.
  6. **Steps 7–9.** The spotlights land on the tabs + banner, the two top-bar icons, and the
     athlete row. Step 9 shows the three capture rows.
  7. **Step 10: tap the cell.** The keypad opens even if the entry test is Plank Hold. Save: the
     overlay comes back on step 11 with the score in the cell.
  8. **Steps 12–15.** Tap Reports, see the radar, then the breakdown card. Tapping its first row
     opens test detail with the chart spotlit.
  9. **Done.** `testing_events`, `test_results` and `event_test_cross_ref` counts equal the
     pre-tour counts (use the `counts.sh` helper).
  10. **Skip on step 8.** Back on Home, and the counts again equal the pre-tour counts.
  11. **Kill and relaunch on step 9** (`adb shell am kill` while backgrounded).
      - If the tour restores, the event survives until Done.
      - If it doesn't, the counts are back to pre-tour after relaunch.
  12. **Outside the tour:** Group Testing → Create Event → Start still works, and that event
      survives a later tour Done.
  13. **Landscape and dark mode:** check steps 5, 9 and 14.
