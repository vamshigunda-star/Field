package com.vamshi.field.ui.tour

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Holds the tour's state and the on-screen bounds of the controls it spotlights.
 *
 * Created once above the NavHost ([rememberTourController]) so the step and the target bounds
 * survive tab switches and route changes, and handed down through [LocalTourController].
 * It is a plain UI state holder, not a ViewModel: it navigates only by asking [navigator]
 * (wired to the NavController by the host) and persists through [onFinished] and
 * [onPracticeEventCreated].
 *
 * The step order is [TourStep]'s, minus the steps [TourStep.isAvailable] rules out. Moving to a
 * step shown on another screen asks for that screen. Every transition is guarded on the current
 * step, so a double tap or a late signal can never skip a step.
 */
@Stable
class TourController internal constructor(
    initialState: TourUiState = TourUiState(),
    initialStartRequested: Boolean = false,
) {
    var state: TourUiState by mutableStateOf(initialState)
        private set

    /**
     * Set by an entry point that isn't Home (How to use Field, Settings). Home starts the tour
     * once it has loaded the sample data, since it is the screen that can resolve the targets.
     */
    var isStartRequested: Boolean by mutableStateOf(initialStartRequested)
        private set

    /**
     * Tests ticked on Create Event, for [TourStep.PICK_TESTS]'s gate. Not saved: the screen
     * reports it again whenever it composes.
     */
    var selectedTestCount: Int by mutableIntStateOf(0)
        private set

    /**
     * True while a screen shows a dialog the coach must use (the score keypad). The overlay then
     * draws nothing, since the dialog is its own window above it.
     */
    var isSuspended: Boolean by mutableStateOf(false)
        private set

    /**
     * The coach folded the tour card down to its title, to see more of the screen. Kept across
     * steps until they open it again; not saved.
     */
    var isCardCollapsed: Boolean by mutableStateOf(false)

    /** Performs the tour's navigation. Set by the host on every composition. */
    var navigator: (TourNavRequest) -> Unit = {}

    /** Called once when the tour ends, finished or skipped: persist it and remove the practice event. */
    var onFinished: () -> Unit = {}

    /** Called when the tour has created its practice event, so the host can remember the id. */
    var onPracticeEventCreated: (String) -> Unit = {}

    private val targetBounds = mutableStateMapOf<TourTargetId, Rect>()
    private val targetOwners = HashMap<TourTargetId, Any>()

    /** The test whose row was tapped on [TourStep.TAP_TEST_ROW]; its detail screen opens next. */
    private var tappedTestId: String? = null

    val currentSpec: TourStepSpec?
        get() {
            val s = state.takeIf { it.isActive } ?: return null
            val steps = availableTourSteps(s.demoTargets)
            return tourStepSpec(s.currentStep, s.demoTargets).copy(
                index = steps.indexOf(s.currentStep) + 1,
                totalSteps = steps.size,
            )
        }

    /** False only while a gated step (picking tests) waits on the coach. */
    val isNextEnabled: Boolean
        get() = state.currentStep != TourStep.PICK_TESTS || selectedTestCount >= TourDemoIds.MIN_TESTS

    fun requestStart() {
        isStartRequested = true
    }

    fun start(demoTargets: TourDemoTargets) {
        isStartRequested = false
        selectedTestCount = 0
        isSuspended = false
        isCardCollapsed = false
        state = TourUiState(isActive = true, currentStep = TourStep.TAP_ROSTER, demoTargets = demoTargets)
        navigator(TourNavRequest.GoHome)
    }

    fun next() {
        if (!state.isActive) return
        if (!isNextEnabled) return
        val target = neighbour(+1)
        if (target == null) {
            complete()
            return
        }
        moveTo(target)
    }

    /** One step back. A no-op on the first step and wherever [TourStepSpec.canGoBack] is false. */
    fun back() {
        if (!state.isActive) return
        if (currentSpec?.canGoBack == false) return
        val target = neighbour(-1) ?: return
        moveTo(target)
    }

    /** System Back: a step back, or leaving the tour from step 1. Never strands the coach. */
    fun onSystemBack() {
        if (neighbour(-1) == null) skip() else back()
    }

    /** Ends the tour now, leaving Create Event, the grid or a test's detail if one is open. */
    fun skip() {
        if (!state.isActive) return
        // Navigate first, then finish: the practice event is deleted only once its grid is gone.
        navigator(TourNavRequest.LeaveDemoScreens)
        finish()
    }

    /** The coach finished the last step. They stay where they are. */
    fun complete() {
        if (!state.isActive) return
        finish()
    }

    /**
     * Called by a spotlighted control when it is tapped. Returns `true` when the tour handled the
     * tap (it advanced and asked for the navigation itself), so the caller must not run its own
     * click behaviour. [testId] identifies the tapped test on [TourStep.TAP_TEST_ROW].
     */
    fun onTargetTapped(id: TourTargetId, testId: String? = null): Boolean {
        val spec = currentSpec ?: return false
        if (spec.advanceMode != TourAdvanceMode.TAP_TARGET || spec.tapId != id) return false
        tappedTestId = testId
        next()
        return true
    }

    /** An outcome reported by a screen. Ignored unless it is what the current step waits on. */
    fun onSignal(signal: TourSignal) {
        if (!state.isActive) return
        val step = state.currentStep
        when (signal) {
            TourSignal.AthleteSelected -> if (step == TourStep.SELECT_ATHLETE) next()
            TourSignal.CategoryOpened -> if (step == TourStep.OPEN_CATEGORY) next()
            is TourSignal.TestsSelected -> selectedTestCount = signal.count
            is TourSignal.EventCreated -> if (step == TourStep.TAP_START) {
                state = state.copy(practiceEventId = signal.eventId, currentStep = TourStep.GRID_TABS)
                // No navigation: Create Event is already on its way to this event's grid.
                onPracticeEventCreated(signal.eventId)
            }
            TourSignal.ScoreSaved -> if (step == TourStep.ENTER_SCORE) {
                isSuspended = false
                next()
            }
        }
    }

    fun onBlockingDialogShown(shown: Boolean) {
        isSuspended = shown
    }

    fun registerTarget(id: TourTargetId, boundsInRoot: Rect, owner: Any = id) {
        targetOwners[id] = owner
        if (targetBounds[id] != boundsInRoot) targetBounds[id] = boundsInRoot
    }

    /** Forgets [id]'s bounds, unless another composable has registered it since. */
    fun unregisterTarget(id: TourTargetId, owner: Any = id) {
        if (targetOwners[id] !== owner) return
        targetOwners.remove(id)
        targetBounds.remove(id)
    }

    /** Bounds of the current step's target in root coordinates, or null while it isn't on screen. */
    fun currentTargetBounds(): Rect? {
        val id = currentSpec?.targetId ?: return null
        return targetBounds[id]?.takeIf { it.width > 0f && it.height > 0f }
    }

    private fun neighbour(direction: Int): TourStep? {
        val steps = availableTourSteps(state.demoTargets)
        return steps.getOrNull(steps.indexOf(state.currentStep) + direction)
    }

    private fun moveTo(step: TourStep) {
        val from = state.currentStep
        state = state.copy(currentStep = step)
        if (step.screen != from.screen && step.screen != TourScreen.STAY) requestFor(step)?.let(navigator)
    }

    private fun requestFor(step: TourStep): TourNavRequest? {
        val targets = state.demoTargets
        return when (step.screen) {
            TourScreen.HOME -> TourNavRequest.GoHome
            TourScreen.ROSTER -> TourNavRequest.OpenRoster
            TourScreen.CREATE_EVENT -> targets.groupId?.let {
                selectedTestCount = 0
                TourNavRequest.OpenCreateEvent(it, TourDemoIds.PRACTICE_EVENT_NAME)
            }
            TourScreen.GRID -> {
                val eventId = state.practiceEventId ?: return null
                val groupId = targets.groupId ?: return null
                TourNavRequest.OpenTestingGrid(eventId, groupId)
            }
            TourScreen.REPORTS -> TourNavRequest.OpenReports(targets.athleteId)
            TourScreen.TEST_DETAIL -> {
                val athleteId = targets.athleteId ?: return null
                val testId = tappedTestId ?: return null
                TourNavRequest.OpenTestDetail(athleteId, testId)
            }
            TourScreen.STAY -> null
        }
    }

    private fun finish() {
        state = TourUiState()
        isStartRequested = false
        isSuspended = false
        selectedTestCount = 0
        tappedTestId = null
        onFinished()
    }

    companion object {
        /** Survives rotation and process death, so turning the phone doesn't end the tour. */
        val Saver: Saver<TourController, Any> = listSaver(
            save = { c ->
                val s = c.state
                listOf(
                    s.isActive,
                    s.currentStep.name,
                    s.demoTargets.groupId,
                    s.demoTargets.athleteId,
                    s.demoTargets.categoryId,
                    s.practiceEventId,
                    c.isStartRequested,
                )
            },
            restore = { v ->
                TourController(
                    initialState = TourUiState(
                        isActive = v[0] as Boolean,
                        currentStep = TourStep.entries.firstOrNull { it.name == v[1] } ?: TourStep.TAP_ROSTER,
                        demoTargets = TourDemoTargets(
                            groupId = v[2] as String?,
                            athleteId = v[3] as String?,
                            categoryId = v[4] as String?,
                        ),
                        practiceEventId = v[5] as String?,
                    ),
                    initialStartRequested = v[6] as Boolean,
                )
            },
        )
    }
}

/** Null outside the app's root (previews, tests): every tour hook is then a no-op. */
val LocalTourController = staticCompositionLocalOf<TourController?> { null }

@Composable
fun rememberTourController(): TourController =
    rememberSaveable(saver = TourController.Saver) { TourController() }

/**
 * Reports this element's bounds to the tour while a tour is running, so the overlay can cut a
 * spotlight around it. A no-op otherwise, so tagging a control costs nothing day to day.
 */
fun Modifier.tourTarget(id: TourTargetId): Modifier = composed {
    val controller = LocalTourController.current
    if (controller == null || !controller.state.isActive) {
        Modifier
    } else {
        val owner = remember { Any() }
        DisposableEffect(controller, id) {
            onDispose { controller.unregisterTarget(id, owner) }
        }
        Modifier.onGloballyPositioned { coordinates ->
            if (coordinates.isAttached) controller.registerTarget(id, coordinates.boundsInRoot(), owner)
        }
    }
}
