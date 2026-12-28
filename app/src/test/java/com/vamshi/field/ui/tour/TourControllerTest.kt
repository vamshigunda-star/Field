package com.vamshi.field.ui.tour

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TourControllerTest {

    private val demo = TourDemoTargets(
        groupId = TourDemoIds.GROUP,
        athleteId = TourDemoIds.ATHLETE,
        categoryId = TourDemoIds.CATEGORY,
    )
    private lateinit var controller: TourController
    private val nav = mutableListOf<TourNavRequest>()
    private var finishedCount = 0
    private val practiceIds = mutableListOf<String>()
    /** Records the order of navigation and finishing, to check Skip leaves before cleaning up. */
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        controller = TourController()
        nav.clear()
        finishedCount = 0
        practiceIds.clear()
        events.clear()
        controller.navigator = { nav += it; events += "nav:${it::class.simpleName}" }
        controller.onFinished = { finishedCount++; events += "finished" }
        controller.onPracticeEventCreated = { practiceIds += it }
    }

    /** Moves one step forward the way the coach would on that step. */
    private fun advanceFrom(step: TourStep) {
        when (step) {
            TourStep.SELECT_ATHLETE -> controller.onSignal(TourSignal.AthleteSelected)
            TourStep.OPEN_CATEGORY -> controller.onSignal(TourSignal.CategoryOpened)
            TourStep.PICK_TESTS -> {
                controller.onSignal(TourSignal.TestsSelected(2))
                controller.next()
            }
            TourStep.TAP_START -> controller.onSignal(TourSignal.EventCreated(PRACTICE, TourDemoIds.GROUP))
            TourStep.ENTER_SCORE -> controller.onSignal(TourSignal.ScoreSaved)
            TourStep.TAP_TEST_ROW -> controller.onTargetTapped(TourTargetId.REPORTS_TEST_ROW, TEST)
            else -> controller.next()
        }
    }

    private fun startAt(step: TourStep, targets: TourDemoTargets = demo) {
        controller.start(targets)
        while (controller.state.currentStep != step) advanceFrom(controller.state.currentStep)
        nav.clear()
        events.clear()
    }

    @Test
    fun start_activatesTheFirstStep_andGoesHome() {
        controller.requestStart()
        controller.start(demo)
        assertTrue(controller.state.isActive)
        assertFalse(controller.isStartRequested)
        assertEquals(TourStep.TAP_ROSTER, controller.state.currentStep)
        assertEquals(listOf<TourNavRequest>(TourNavRequest.GoHome), nav)
    }

    @Test
    fun forwardFlow_visitsEveryStep_withTheRightNavigation() {
        controller.start(demo)
        nav.clear()
        val visited = mutableListOf<Pair<TourStep, List<TourNavRequest>>>()
        while (controller.state.isActive) {
            val from = controller.state.currentStep
            advanceFrom(from)
            visited += (if (controller.state.isActive) controller.state.currentStep else from) to nav.toList()
            nav.clear()
            if (from == TourStep.DONE) break
        }
        val expected = listOf(
            TourStep.ADD_ATHLETE to listOf(TourNavRequest.OpenRoster),
            TourStep.SELECT_ATHLETE to emptyList(),
            TourStep.ADD_TO_GROUP to emptyList(),
            TourStep.SQUADS to emptyList(),
            TourStep.TAP_GROUP_TESTING to listOf(TourNavRequest.GoHome),
            TourStep.OPEN_CATEGORY to listOf(TourNavRequest.OpenCreateEvent(TourDemoIds.GROUP, TourDemoIds.PRACTICE_EVENT_NAME)),
            TourStep.PICK_TESTS to emptyList(),
            TourStep.TAP_START to emptyList(),
            // Create Event navigates to the new event's grid itself.
            TourStep.GRID_TABS to emptyList(),
            TourStep.GRID_TOOLBAR to emptyList(),
            TourStep.GRID_CAPTURE to emptyList(),
            TourStep.ENTER_SCORE to emptyList(),
            TourStep.FINISH_SESSION to emptyList(),
            TourStep.TAP_REPORTS to listOf(TourNavRequest.GoHome),
            TourStep.READ_ZONES to listOf(TourNavRequest.OpenReports(TourDemoIds.ATHLETE)),
            TourStep.TAP_TEST_ROW to emptyList(),
            TourStep.TREND_CHART to listOf(TourNavRequest.OpenTestDetail(TourDemoIds.ATHLETE, TEST)),
            TourStep.DONE to emptyList(),
            TourStep.DONE to emptyList(),
        )
        assertEquals(expected, visited)
        assertFalse(controller.state.isActive)
        assertEquals(1, finishedCount)
        assertEquals(listOf(PRACTICE), practiceIds)
    }

    @Test
    fun counter_countsEveryStepWithAGroupAndAnAthlete() {
        startAt(TourStep.GRID_TABS)
        val spec = controller.currentSpec!!
        assertEquals(TourStep.entries.size, spec.totalSteps)
        assertEquals(TourStep.GRID_TABS.ordinal + 1, spec.index)
    }

    @Test
    fun withNoGroup_theCreateAndLiveTestingStepsAreSkipped() {
        val noGroup = demo.copy(groupId = null)
        startAt(TourStep.SQUADS, noGroup)
        controller.next()
        assertEquals(TourStep.TAP_REPORTS, controller.state.currentStep)
        assertEquals(listOf<TourNavRequest>(TourNavRequest.GoHome), nav)
        assertEquals(10, controller.currentSpec!!.totalSteps)
        assertEquals(6, controller.currentSpec!!.index)
        controller.back()
        assertEquals(TourStep.SQUADS, controller.state.currentStep)
    }

    @Test
    fun withNoAthlete_theBreakdownStepsAreSkipped() {
        startAt(TourStep.READ_ZONES, demo.copy(athleteId = null))
        controller.next()
        assertEquals(TourStep.DONE, controller.state.currentStep)
    }

    @Test
    fun pickTests_staysLockedUntilTwoTestsAreTicked() {
        startAt(TourStep.PICK_TESTS)
        assertFalse(controller.isNextEnabled)
        controller.next()
        assertEquals(TourStep.PICK_TESTS, controller.state.currentStep)
        controller.onSignal(TourSignal.TestsSelected(1))
        controller.next()
        assertEquals(TourStep.PICK_TESTS, controller.state.currentStep)
        controller.onSignal(TourSignal.TestsSelected(TourDemoIds.MIN_TESTS))
        assertTrue(controller.isNextEnabled)
        controller.next()
        assertEquals(TourStep.TAP_START, controller.state.currentStep)
    }

    @Test
    fun signals_areIgnoredUnlessTheCurrentStepWaitsOnThem() {
        startAt(TourStep.TAP_GROUP_TESTING)
        controller.onSignal(TourSignal.CategoryOpened)
        controller.onSignal(TourSignal.ScoreSaved)
        controller.onSignal(TourSignal.EventCreated("someone_elses_event", TourDemoIds.GROUP))
        assertEquals(TourStep.TAP_GROUP_TESTING, controller.state.currentStep)
        assertNull(controller.state.practiceEventId)
        assertTrue(practiceIds.isEmpty())
    }

    @Test
    fun eventCreated_onStart_marksThePracticeEvent_withoutNavigating() {
        startAt(TourStep.TAP_START)
        controller.onSignal(TourSignal.EventCreated(PRACTICE, TourDemoIds.GROUP))
        assertEquals(TourStep.GRID_TABS, controller.state.currentStep)
        assertEquals(PRACTICE, controller.state.practiceEventId)
        assertEquals(listOf(PRACTICE), practiceIds)
        assertTrue(nav.isEmpty())
    }

    @Test
    fun tapThroughSteps_offerNoNext_andTheTourWaitsForTheSignal() {
        startAt(TourStep.ENTER_SCORE)
        assertEquals(TourAdvanceMode.TAP_THROUGH, controller.currentSpec!!.advanceMode)
        assertFalse(controller.onTargetTapped(TourTargetId.TESTING_GRID_ENTRY_CELL))
        assertEquals(TourStep.ENTER_SCORE, controller.state.currentStep)
        controller.onBlockingDialogShown(true)
        assertTrue(controller.isSuspended)
        controller.onSignal(TourSignal.ScoreSaved)
        assertEquals(TourStep.FINISH_SESSION, controller.state.currentStep)
        assertFalse(controller.isSuspended)
    }

    @Test
    fun back_afterTheEventIsCreated_cannotReturnToCreateEvent() {
        startAt(TourStep.GRID_TABS)
        assertFalse(controller.currentSpec!!.canGoBack)
        controller.back()
        assertEquals(TourStep.GRID_TABS, controller.state.currentStep)
        assertTrue(nav.isEmpty())
    }

    @Test
    fun back_fromReports_reopensThePracticeGrid() {
        startAt(TourStep.TAP_REPORTS)
        controller.back()
        assertEquals(TourStep.FINISH_SESSION, controller.state.currentStep)
        assertEquals(listOf<TourNavRequest>(TourNavRequest.OpenTestingGrid(PRACTICE, TourDemoIds.GROUP)), nav)
    }

    @Test
    fun back_withinOneScreen_doesNotNavigate_andAcrossScreensDoes() {
        startAt(TourStep.PICK_TESTS)
        controller.back()
        assertEquals(TourStep.OPEN_CATEGORY, controller.state.currentStep)
        assertTrue(nav.isEmpty())
        controller.back()
        assertEquals(TourStep.TAP_GROUP_TESTING, controller.state.currentStep)
        assertEquals(listOf<TourNavRequest>(TourNavRequest.GoHome), nav)
    }

    @Test
    fun back_fromTheTrendChart_returnsToReports() {
        startAt(TourStep.TREND_CHART)
        controller.back()
        assertEquals(TourStep.TAP_TEST_ROW, controller.state.currentStep)
        assertEquals(listOf<TourNavRequest>(TourNavRequest.OpenReports(TourDemoIds.ATHLETE)), nav)
    }

    @Test
    fun systemBack_onTheFirstStep_leavesTheTour_andLaterStepsBack() {
        startAt(TourStep.TAP_ROSTER)
        controller.back()
        assertEquals(TourStep.TAP_ROSTER, controller.state.currentStep)
        controller.onSystemBack()
        assertFalse(controller.state.isActive)
        assertEquals(1, finishedCount)

        setUp()
        startAt(TourStep.ADD_ATHLETE)
        controller.onSystemBack()
        assertEquals(TourStep.TAP_ROSTER, controller.state.currentStep)
    }

    @Test
    fun skip_fromEveryStep_leavesTheScreensFirst_thenFinishes() {
        for (step in TourStep.entries) {
            setUp()
            startAt(step)
            controller.skip()
            assertFalse(step.name, controller.state.isActive)
            assertEquals(step.name, listOf("nav:LeaveDemoScreens", "finished"), events)
        }
    }

    @Test
    fun skip_whenInactive_isANoOp() {
        controller.skip()
        assertEquals(0, finishedCount)
        assertTrue(nav.isEmpty())
    }

    @Test
    fun onTargetTapped_advancesOnlyForTheCurrentTapTarget() {
        startAt(TourStep.TAP_ROSTER)
        assertFalse(controller.onTargetTapped(TourTargetId.NAV_REPORTS))
        assertEquals(TourStep.TAP_ROSTER, controller.state.currentStep)
        assertTrue(controller.onTargetTapped(TourTargetId.NAV_ROSTER))
        assertEquals(TourStep.ADD_ATHLETE, controller.state.currentStep)
        // A double tap never skips a step.
        assertFalse(controller.onTargetTapped(TourTargetId.NAV_ROSTER))
        assertEquals(TourStep.ADD_ATHLETE, controller.state.currentStep)
    }

    @Test
    fun selectStep_movesOnOnlyWhenAnAthleteIsTicked() {
        startAt(TourStep.ADD_ATHLETE)
        // A stray selection signal before the tick step is ignored.
        controller.onSignal(TourSignal.AthleteSelected)
        assertEquals(TourStep.ADD_ATHLETE, controller.state.currentStep)
        controller.next()
        assertEquals(TourStep.SELECT_ATHLETE, controller.state.currentStep)
        assertEquals(TourAdvanceMode.TAP_THROUGH, controller.currentSpec!!.advanceMode)
        controller.onSignal(TourSignal.AthleteSelected)
        assertEquals(TourStep.ADD_TO_GROUP, controller.state.currentStep)
        // A second tick on the bar step doesn't skip ahead.
        controller.onSignal(TourSignal.AthleteSelected)
        assertEquals(TourStep.ADD_TO_GROUP, controller.state.currentStep)
        // The roster steps stay on Roster: no navigation between them.
        assertTrue(nav.isEmpty())
    }

    @Test
    fun selectStep_offersNextWhenTheCheckboxIsMissing_butScoreAndStartNeverDo() {
        assertTrue(tourStepSpec(TourStep.SELECT_ATHLETE, demo).nextWhenHidden)
        assertFalse(tourStepSpec(TourStep.TAP_START, demo).nextWhenHidden)
        assertFalse(tourStepSpec(TourStep.ENTER_SCORE, demo).nextWhenHidden)
        assertFalse(tourStepSpec(TourStep.OPEN_CATEGORY, demo).nextWhenHidden)
    }

    @Test
    fun breakdownStep_catchesTheRowTap_notTheCardItSpotlights() {
        startAt(TourStep.TAP_TEST_ROW)
        assertEquals(TourTargetId.REPORTS_TEST_BREAKDOWN, controller.currentSpec!!.targetId)
        assertFalse(controller.onTargetTapped(TourTargetId.REPORTS_TEST_BREAKDOWN))
        assertTrue(controller.onTargetTapped(TourTargetId.REPORTS_TEST_ROW, "test_plank_hold"))
        assertEquals(listOf<TourNavRequest>(TourNavRequest.OpenTestDetail(TourDemoIds.ATHLETE, "test_plank_hold")), nav)
    }

    @Test
    fun targetBounds_followTheCurrentStep_andIgnoreStaleUnregistration() {
        startAt(TourStep.TAP_ROSTER)
        val bounds = Rect(0f, 0f, 100f, 50f)
        controller.registerTarget(TourTargetId.NAV_ROSTER, bounds, owner = "a")
        assertEquals(bounds, controller.currentTargetBounds())
        val moved = Rect(10f, 10f, 110f, 60f)
        controller.registerTarget(TourTargetId.NAV_ROSTER, moved, owner = "b")
        controller.unregisterTarget(TourTargetId.NAV_ROSTER, owner = "a")
        assertEquals(moved, controller.currentTargetBounds())
        controller.unregisterTarget(TourTargetId.NAV_ROSTER, owner = "b")
        assertNull(controller.currentTargetBounds())
    }

    @Test
    fun zeroSizedBounds_countAsNotOnScreen() {
        startAt(TourStep.TAP_ROSTER)
        controller.registerTarget(TourTargetId.NAV_ROSTER, Rect(10f, 10f, 10f, 10f))
        assertNull(controller.currentTargetBounds())
    }

    @Test
    fun doneStep_hasNoTarget_andSaysDone() {
        val spec = tourStepSpec(TourStep.DONE, demo)
        assertNull(spec.targetId)
        assertEquals("Done", spec.primaryActionLabel)
    }

    @Test
    fun onlyPickTests_isGated_andInteractive() {
        val gated = TourStep.entries.filter { tourStepSpec(it, demo).gateHint != null }
        assertEquals(listOf(TourStep.PICK_TESTS), gated)
        assertTrue(tourStepSpec(TourStep.PICK_TESTS, demo).interactive)
    }

    @Test
    fun captureLegend_isShownOnlyWhereScoresGo() {
        val withLegend = TourStep.entries.filter { tourStepSpec(it, demo).showCaptureLegend }
        assertEquals(listOf(TourStep.GRID_CAPTURE), withLegend)
    }

    @Test
    fun zoneLegend_readsItsNumbersFromPerformanceThresholds() {
        val legend = tourZoneLegend()
        assertEquals(
            listOf(Classification.SUPERIOR, Classification.HEALTHY, Classification.NEEDS_IMPROVEMENT, Classification.NO_DATA),
            legend.map { it.zone },
        )
        assertTrue(legend[0].label.contains("${PerformanceThresholds.SUPERIOR_MIN}th"))
        assertTrue(legend[1].label.contains("${PerformanceThresholds.HEALTHY_MIN}th"))
        assertTrue(legend[1].label.contains("${PerformanceThresholds.SUPERIOR_MIN - 1}th"))
        assertTrue(legend[2].label.contains("${PerformanceThresholds.HEALTHY_MIN}th"))
        assertEquals("No norm", legend[3].label)
    }

    @Test
    fun saver_restoresTheStepTargetsAndPracticeEvent() {
        startAt(TourStep.GRID_CAPTURE)
        val saved = with(TourController.Saver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(controller)
        }!!
        val restored = TourController.Saver.restore(saved)!!
        assertEquals(controller.state, restored.state)
        assertEquals(PRACTICE, restored.state.practiceEventId)
    }

    private companion object {
        const val PRACTICE = "practice_event_1"
        const val TEST = "test_push_up_test_1_min"
    }
}

class TourDemoTargetsTest {

    private val groups = listOf("sample_group_comets", "sample_group_strikers")
    private val categories = listOf("cat_cardio", "cat_muscular_endurance")
    private val athletes = listOf("sample_athlete_groot_thomas", "sample_athlete_tony_mehta", "sample_athlete_gamora_pereira")

    @Test
    fun prefersTheShippedDemoRows() {
        val t = resolveTourDemoTargets(groups, categories, athletes, athleteWithResultsId = "sample_athlete_gamora_pereira")
        assertEquals(TourDemoTargets("sample_group_strikers", "sample_athlete_tony_mehta", "cat_muscular_endurance"), t)
    }

    @Test
    fun missingDemoGroup_fallsBackToTheFirstGroup() {
        assertEquals("group_a", resolveTourDemoTargets(listOf("group_a", "group_b"), categories, athletes, null).groupId)
        assertNull(resolveTourDemoTargets(emptyList(), categories, athletes, null).groupId)
    }

    @Test
    fun missingDemoAthlete_fallsBackToAnAthleteWithResults() {
        assertEquals("sample_athlete_gamora_pereira", resolveTourDemoTargets(groups, categories, listOf("sample_athlete_gamora_pereira"), "sample_athlete_gamora_pereira").athleteId)
        assertNull(resolveTourDemoTargets(groups, categories, listOf("sample_athlete_groot_thomas"), null).athleteId)
    }

    @Test
    fun missingMuscularEndurance_fallsBackToTheFirstCategory() {
        assertEquals("cat_cardio", resolveTourDemoTargets(groups, listOf("cat_cardio"), athletes, null).categoryId)
        assertNull(resolveTourDemoTargets(groups, emptyList(), athletes, null).categoryId)
    }

    @Test
    fun copy_namesTheSampleRowsOnlyWhenTheyAreThere() {
        val demo = resolveTourDemoTargets(groups, categories, athletes, null)
        assertTrue(tourStepSpec(TourStep.SQUADS, demo).body.contains("Riverside Strikers"))
        assertFalse(tourStepSpec(TourStep.SQUADS, demo.copy(groupId = "group_a")).body.contains("Riverside Strikers"))
        assertTrue(tourStepSpec(TourStep.OPEN_CATEGORY, demo).body.contains("Muscular Endurance"))
        assertFalse(tourStepSpec(TourStep.PICK_TESTS, demo.copy(categoryId = "cat_cardio")).body.contains("Plank"))
    }
}

class TourCardPlacementTest {

    private val screen = IntSize(1080, 2400)
    private val card = IntSize(900, 600)

    private fun place(hole: Rect?) = placeTourCard(screen, card, hole, marginPx = 40, gapPx = 30, safeTop = 100, safeBottom = 80)

    @Test
    fun noTarget_centresTheCard() {
        assertEquals(IntOffset(90, 900), place(null))
    }

    @Test
    fun bottomBarTarget_putsTheCardAbove() {
        val hole = Rect(300f, 2200f, 500f, 2300f)
        val p = place(hole)
        assertEquals(2200 - 30 - 600, p.y)
    }

    @Test
    fun topTarget_putsTheCardBelow() {
        val hole = Rect(40f, 300f, 1040f, 700f)
        assertEquals(730, place(hole).y)
    }

    @Test
    fun railTarget_putsTheCardBeside() {
        val wide = IntSize(2560, 1600)
        val hole = Rect(0f, 500f, 160f, 600f)
        val p = placeTourCard(wide, card, hole, marginPx = 40, gapPx = 30, safeTop = 50, safeBottom = 50)
        assertEquals(190, p.x)
    }

    @Test
    fun tallTargetWithRoomAboveOnly_putsTheCardAbove_notOverIt() {
        // A radar or trend chart: too tall for the card below, some room above.
        val hole = Rect(0f, 700f, 1080f, 2300f)
        val p = place(hole)
        assertEquals(140, p.y)
        assertTrue(p.y < hole.top)
    }

    @Test
    fun freeSpace_isTheRoomierSideOfTheTarget() {
        val hole = Rect(0f, 700f, 1080f, 2000f)
        val free = tourCardFreeSpace(screen, hole, marginPx = 40, gapPx = 30, safeTop = 100, safeBottom = 80)
        // Above: 700 - 30 - 100 - 40 = 530. Below: 2400 - 80 - 40 - 2000 - 30 = 250.
        assertEquals(530, free)
    }

    @Test
    fun freeSpace_withoutATarget_isTheWholeSafeHeight() {
        assertEquals(2400 - 100 - 80 - 80, tourCardFreeSpace(screen, null, 40, 30, 100, 80))
    }

    @Test
    fun freeSpace_besideATallTargetInLandscape_isTheWholeHeight() {
        val wide = IntSize(2400, 1080)
        val hole = Rect(200f, 150f, 1100f, 1000f)
        assertEquals(1080 - 50 - 50 - 80, tourCardFreeSpace(wide, hole, 40, 30, 50, 50, cardWidth = 900))
    }

    @Test
    fun targetFillingTheScreen_keepsTheCardOnScreen() {
        val hole = Rect(0f, 150f, 1080f, 2300f)
        val p = place(hole)
        assertEquals(2400 - 80 - 40 - 600, p.y)
    }

    @Test
    fun tallTargetInLandscape_putsTheCardBesideIt() {
        val wide = IntSize(2400, 1080)
        val hole = Rect(200f, 150f, 1100f, 1000f)
        val p = placeTourCard(wide, card, hole, marginPx = 40, gapPx = 30, safeTop = 50, safeBottom = 50)
        assertEquals(1130, p.x)
    }

    @Test
    fun tallTargetOnTheRight_putsTheCardToItsLeft() {
        val wide = IntSize(2400, 1080)
        val hole = Rect(1300f, 150f, 2300f, 1000f)
        val p = placeTourCard(wide, card, hole, marginPx = 40, gapPx = 30, safeTop = 50, safeBottom = 50)
        assertEquals(1300 - 30 - 900, p.x)
    }
}
