package com.vamshi.field.ui.tour

import com.vamshi.field.domain.model.demo.SampleDataset
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import com.vamshi.field.domain.model.reports.ordinal

/**
 * The interactive first-run tour: four chapters through the workflows in `HowToUseGuides`
 * (roster → create an event → live testing → results), spotlighting the real controls instead of
 * showing slides.
 *
 * It reads the shipped sample data, and writes exactly one thing: the practice event created at
 * [TourStep.TAP_START] (with whatever score the coach enters into it), which is deleted when the
 * tour ends — see `DeleteTourPracticeEventUseCase`.
 */
enum class TourScreen { HOME, ROSTER, CREATE_EVENT, GRID, REPORTS, TEST_DETAIL, STAY }

enum class TourChapter(val label: String) {
    ROSTER("Roster"),
    CREATE_EVENT("Create an event"),
    LIVE_TESTING("Live testing"),
    RESULTS("Results"),
    NONE(""),
}

/** The steps in order. [screen] is where the step is shown; moving between screens navigates. */
enum class TourStep(val chapter: TourChapter, val screen: TourScreen) {
    TAP_ROSTER(TourChapter.ROSTER, TourScreen.HOME),
    ADD_ATHLETE(TourChapter.ROSTER, TourScreen.ROSTER),
    SELECT_ATHLETE(TourChapter.ROSTER, TourScreen.ROSTER),
    ADD_TO_GROUP(TourChapter.ROSTER, TourScreen.ROSTER),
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

    /**
     * Whether this step can run with what's on the device. Creating an event needs a group; the
     * test breakdown needs an athlete with results. Unavailable steps are skipped and not counted.
     */
    fun isAvailable(targets: TourDemoTargets): Boolean = when (this) {
        TAP_TEST_ROW, TREND_CHART -> targets.athleteId != null
        else -> when (chapter) {
            TourChapter.CREATE_EVENT, TourChapter.LIVE_TESTING -> targets.groupId != null
            else -> true
        }
    }
}

/** The steps this run of the tour shows, in order. */
fun availableTourSteps(targets: TourDemoTargets): List<TourStep> =
    TourStep.entries.filter { it.isAvailable(targets) }

/** A control the tour can spotlight. Tagged in the UI with `Modifier.tourTarget(id)`. */
enum class TourTargetId {
    NAV_ROSTER,
    ROSTER_ADD_ATHLETE,
    ROSTER_ATHLETE_SELECT,
    ROSTER_ADD_TO_GROUP,
    ROSTER_GROUP_CARD,
    HOME_GROUP_TESTING_CARD,
    CREATE_EVENT_CATEGORY,
    CREATE_EVENT_START,
    TESTING_GRID_TABS,
    TESTING_GRID_TOOLBAR,
    TESTING_GRID_ENTRY_ROW,
    TESTING_GRID_ENTRY_CELL,
    TESTING_GRID_FINISH,
    NAV_REPORTS,
    REPORTS_ATHLETE_RADAR,
    REPORTS_TEST_BREAKDOWN,
    REPORTS_TEST_ROW,
    TEST_DETAIL_TREND_CHART,
}

enum class TourAdvanceMode {
    /** The tour catches the tap on the control and navigates itself; the card shows a hint. */
    TAP_TARGET,

    /** Read-only explanation: the spotlight is not tappable and the card shows Next / Done. */
    NEXT_BUTTON,

    /**
     * The tap reaches the real control, which does its normal job; the screen then reports the
     * outcome with a [TourSignal] and the tour moves on. The card shows a hint.
     */
    TAP_THROUGH,
}

/** Outcomes a screen reports to the tour while a step waits on them. */
sealed interface TourSignal {
    data object AthleteSelected : TourSignal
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
    /** Hint shown in place of Next on a tap step. */
    val tapHint: String? = null,
    val showZoneLegend: Boolean = false,
    val showCaptureLegend: Boolean = false,
    /** Where a [TourAdvanceMode.TAP_TARGET] tap is caught, when it isn't the spotlit area itself. */
    val tapTargetId: TourTargetId? = null,
    /** On a Next step: the spotlit area still takes taps and scrolls (ticking tests). */
    val interactive: Boolean = false,
    /** Non-null when Next waits on the coach; shown while Next is disabled. */
    val gateHint: String? = null,
    /** False once going back would repeat something that can't be undone (creating the event). */
    val canGoBack: Boolean = true,
    val primaryActionLabel: String = "Next",
    /**
     * On a [TourAdvanceMode.TAP_THROUGH] step: offer Next while the control isn't on screen
     * (an empty or filtered roster), instead of waiting on a tap that can't happen. Never on a
     * step whose tap does work later steps rely on.
     */
    val nextWhenHidden: Boolean = false,
    /** Position among this run's available steps, 1-based. */
    val index: Int = 0,
    val totalSteps: Int = 0,
) {
    /** The control whose tap advances a TAP_TARGET step. */
    val tapId: TourTargetId? get() = tapTargetId ?: targetId
}

/**
 * The records the tour points at. Resolved from what's on the device when the tour starts,
 * since a coach replaying it may have deleted the shipped demo rows.
 */
data class TourDemoTargets(
    /** The group the practice event is created for. */
    val groupId: String? = null,
    /** The athlete whose report the Results chapter shows. */
    val athleteId: String? = null,
    /** The test category the coach is asked to open (Muscular Endurance). */
    val categoryId: String? = null,
)

data class TourUiState(
    val isActive: Boolean = false,
    val currentStep: TourStep = TourStep.TAP_ROSTER,
    val demoTargets: TourDemoTargets = TourDemoTargets(),
    /** The event the tour created at [TourStep.TAP_START]; deleted when the tour ends. */
    val practiceEventId: String? = null,
)

/** Navigation the tour asks the host for. Performed by the NavGraph, never by a ViewModel. */
sealed interface TourNavRequest {
    data object GoHome : TourNavRequest
    data object OpenRoster : TourNavRequest
    data class OpenCreateEvent(val groupId: String, val eventName: String) : TourNavRequest
    data class OpenTestingGrid(val eventId: String, val groupId: String) : TourNavRequest
    data class OpenReports(val athleteId: String?) : TourNavRequest
    data class OpenTestDetail(val athleteId: String, val testId: String) : TourNavRequest
    /** Leave Create Event, the testing grid or a test's detail if one is showing; else stay put. */
    data object LeaveDemoScreens : TourNavRequest
}

object TourDemoIds {
    const val GROUP = SampleDataset.AVENGERS
    /** Tony Stark: the season's biggest improver, so his report has a story to read. */
    const val ATHLETE = "sample_athlete_tony_stark"
    const val CATEGORY = "cat_muscular_endurance"
    const val PRACTICE_EVENT_NAME = "Tour practice"
    /** Fewest tests the coach picks before Next unlocks on [TourStep.PICK_TESTS]. */
    const val MIN_TESTS = 2
}

/**
 * Picks the records the tour points at, preferring the shipped demo rows and falling back to
 * whatever the coach has:
 *  - group: [TourDemoIds.GROUP], else the first group;
 *  - athlete: [TourDemoIds.ATHLETE], else [athleteWithResultsId] (someone with graded results);
 *  - category: [TourDemoIds.CATEGORY], else the first category.
 */
fun resolveTourDemoTargets(
    groupIds: List<String>,
    categoryIds: List<String>,
    athleteIds: List<String>,
    athleteWithResultsId: String?,
): TourDemoTargets = TourDemoTargets(
    groupId = TourDemoIds.GROUP.takeIf { it in groupIds } ?: groupIds.firstOrNull(),
    athleteId = TourDemoIds.ATHLETE.takeIf { it in athleteIds } ?: athleteWithResultsId,
    categoryId = TourDemoIds.CATEGORY.takeIf { it in categoryIds } ?: categoryIds.firstOrNull(),
)

/** Copy and behaviour for each step, without its position. Pure, so the tests can check it. */
fun tourStepSpec(step: TourStep, targets: TourDemoTargets): TourStepSpec = when (step) {
    TourStep.TAP_ROSTER -> TourStepSpec(
        step = step,
        targetId = TourTargetId.NAV_ROSTER,
        advanceMode = TourAdvanceMode.TAP_TARGET,
        title = "Build your roster",
        body = "Your athletes and groups live in Roster. Sample squads are already loaded so you can explore.",
        tapHint = "Tap Roster to continue",
    )
    TourStep.ADD_ATHLETE -> TourStepSpec(
        step = step,
        targetId = TourTargetId.ROSTER_ADD_ATHLETE,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Add an athlete",
        body = "Tap + to register one athlete: name, date of birth and sex, which pick the norms they're graded against. For a whole class, use Upload a CSV at the top.",
    )
    TourStep.SELECT_ATHLETE -> TourStepSpec(
        step = step,
        targetId = TourTargetId.ROSTER_ATHLETE_SELECT,
        advanceMode = TourAdvanceMode.TAP_THROUGH,
        title = "Select athletes",
        body = "Tick the box beside an athlete to select them. Tick as many as you like.",
        tapHint = "Tick the box",
        nextWhenHidden = true,
    )
    TourStep.ADD_TO_GROUP -> TourStepSpec(
        step = step,
        targetId = TourTargetId.ROSTER_ADD_TO_GROUP,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Add them to a group",
        body = "Tap Choose and pick a group to add everyone you ticked at once. Opening a group gives you Add athletes there too.",
    )
    TourStep.SQUADS -> TourStepSpec(
        step = step,
        targetId = TourTargetId.ROSTER_GROUP_CARD,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Squads & medical alerts",
        body = if (targets.groupId == TourDemoIds.GROUP) {
            "A group like The Avengers is tested together. On the Athletes tab, a red warning icon flags medical alerts such as Clint Barton's hearing loss."
        } else {
            "A group is tested together in one session. On the Athletes tab, a red warning icon flags medical alerts."
        },
    )
    TourStep.TAP_GROUP_TESTING -> TourStepSpec(
        step = step,
        targetId = TourTargetId.HOME_GROUP_TESTING_CARD,
        advanceMode = TourAdvanceMode.TAP_TARGET,
        title = "Create a testing event",
        body = "Group Testing starts a session for a whole group. Let's set one up.",
        tapHint = "Tap Group Testing to continue",
    )
    TourStep.OPEN_CATEGORY -> TourStepSpec(
        step = step,
        targetId = TourTargetId.CREATE_EVENT_CATEGORY,
        advanceMode = TourAdvanceMode.TAP_THROUGH,
        title = "Choose your tests",
        body = if (targets.categoryId == TourDemoIds.CATEGORY) {
            "We've filled in the group and a name. Tests are grouped by fitness area: open Muscular Endurance."
        } else {
            "We've filled in the group and a name. Tests are grouped by fitness area: open this one."
        },
        tapHint = "Tap the category to open it",
    )
    TourStep.PICK_TESTS -> TourStepSpec(
        step = step,
        targetId = TourTargetId.CREATE_EVENT_CATEGORY,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Pick at least two",
        body = if (targets.categoryId == TourDemoIds.CATEGORY) {
            "Try Push-Up Test (1 Min), which you count, and Plank Hold, which you time. Any two or more will do."
        } else {
            "Tick at least two tests. You can mix tests from different categories in one event."
        },
        interactive = true,
        gateHint = "Select at least ${TourDemoIds.MIN_TESTS} tests",
    )
    TourStep.TAP_START -> TourStepSpec(
        step = step,
        targetId = TourTargetId.CREATE_EVENT_START,
        advanceMode = TourAdvanceMode.TAP_THROUGH,
        title = "Start the session",
        body = "This creates a practice event. The tour removes it, and any scores you enter, when you finish.",
        tapHint = "Tap Start Group Testing",
    )
    TourStep.GRID_TABS -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TESTING_GRID_TABS,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "One tab per test",
        body = "Each test you picked is a tab. The banner tracks how many athletes have a score.",
        canGoBack = false,
    )
    TourStep.GRID_TOOLBAR -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TESTING_GRID_TOOLBAR,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Rankings and reports, live",
        body = "Leaderboard ranks the group as scores come in. Session Report summarises the event so far.",
    )
    TourStep.GRID_CAPTURE -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TESTING_GRID_ENTRY_ROW,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Where scores go",
        body = "Each row is an athlete. Tap the score box to record. On a timed test that opens the stopwatch; long-press it to choose how to capture:",
        showCaptureLegend = true,
    )
    TourStep.ENTER_SCORE -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TESTING_GRID_ENTRY_CELL,
        advanceMode = TourAdvanceMode.TAP_THROUGH,
        title = "Enter a score",
        body = "Tap the highlighted box, type a number and save. In the tour it always opens the keypad.",
        tapHint = "Tap the score box",
    )
    TourStep.FINISH_SESSION -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TESTING_GRID_FINISH,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Finish when you're done",
        body = "Scores save as you go, so nothing is lost if you stop early. Finish Testing closes the session and opens its report.",
    )
    TourStep.TAP_REPORTS -> TourStepSpec(
        step = step,
        targetId = TourTargetId.NAV_REPORTS,
        advanceMode = TourAdvanceMode.TAP_TARGET,
        title = "Review performance",
        body = "Reports turns raw scores into athlete profiles, event leaderboards and trends.",
        tapHint = "Tap Reports to continue",
    )
    TourStep.READ_ZONES -> TourStepSpec(
        step = step,
        targetId = TourTargetId.REPORTS_ATHLETE_RADAR,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Read the performance zones",
        body = "Every score is graded against published norms for the athlete's age and sex.",
        showZoneLegend = true,
    )
    TourStep.TAP_TEST_ROW -> TourStepSpec(
        step = step,
        targetId = TourTargetId.REPORTS_TEST_BREAKDOWN,
        tapTargetId = TourTargetId.REPORTS_TEST_ROW,
        advanceMode = TourAdvanceMode.TAP_TARGET,
        title = "Every test, one line each",
        body = "The breakdown lists each test with its latest score and zone.",
        tapHint = "Tap a test to see its history",
    )
    TourStep.TREND_CHART -> TourStepSpec(
        step = step,
        targetId = TourTargetId.TEST_DETAIL_TREND_CHART,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "Progress over time",
        body = "Each point is a session. Where the test has norms for this athlete, dashed lines mark the zone cut-offs, so you can see a score cross into a new zone.",
    )
    TourStep.DONE -> TourStepSpec(
        step = step,
        targetId = null,
        advanceMode = TourAdvanceMode.NEXT_BUTTON,
        title = "You're ready to coach!",
        body = "You can now build squads, run a testing event and read athlete profiles. Replay this tour anytime from Settings → Help or How to use Field.",
        primaryActionLabel = "Done",
    )
}

/** One legend entry: the zone and the percentile range it covers, from [PerformanceThresholds]. */
data class TourZoneLegendEntry(val zone: Classification, val label: String)

/** Step 6's legend. Built from [PerformanceThresholds] so the numbers can never drift. */
fun tourZoneLegend(): List<TourZoneLegendEntry> {
    val superior = PerformanceThresholds.SUPERIOR_MIN
    val healthy = PerformanceThresholds.HEALTHY_MIN
    return listOf(
        TourZoneLegendEntry(
            Classification.SUPERIOR,
            "Superior · ${ordinal(superior)}+",
        ),
        TourZoneLegendEntry(
            Classification.HEALTHY,
            "Healthy · ${ordinal(healthy)}–${ordinal(superior - 1)}",
        ),
        TourZoneLegendEntry(
            Classification.NEEDS_IMPROVEMENT,
            "Needs Improvement · below ${ordinal(healthy)}",
        ),
        TourZoneLegendEntry(
            Classification.NO_DATA,
            "No norm",
        ),
    )
}
