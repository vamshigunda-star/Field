package com.vamshi.field.ui.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.reports.AthleteDashboardData
import com.vamshi.field.domain.model.reports.ReportsHomeData
import com.vamshi.field.domain.model.reports.SessionReportData
import com.vamshi.field.domain.repository.ReportsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.util.Collections
import java.util.LinkedHashMap

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.ReportsHintPreferences
import com.vamshi.field.domain.repository.SampleDataPreferences
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.usecase.testing.AthleteRadarData
import com.vamshi.field.domain.usecase.testing.GetAthleteRadarDataUseCase
import com.vamshi.field.domain.usecase.testing.AthleteRadarTimeline
import com.vamshi.field.domain.usecase.testing.GetAthleteRadarTimelineUseCase
import com.vamshi.field.ui.athlete.RadarGhostMode
import com.vamshi.field.ui.athlete.RadarTimelinePlayer
import com.vamshi.field.ui.athlete.RadarTimelineState
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.standards.FitnessTest

// ── UI State ──────────────────────────────────────────────────────────────────

data class ReportsHubUiState(
    val athleteRoster: List<Pair<String, String>> = emptyList(),
    val homeData: ReportsHomeData? = null,
    val selectedTab: ReportsHubTab = ReportsHubTab.ATHLETE_PROFILE,
    val isLoadingHome: Boolean = true,

    // Athlete Profile tab
    val selectedAthleteId: String? = null,
    val athleteData: AthleteDashboardData? = null,
    val athleteRadarData: AthleteRadarData? = null,
    /** Radar time-lapse for the selected athlete, same as on the athlete dashboard. */
    val athleteRadarTimeline: RadarTimelineState = RadarTimelineState(),
    val isLoadingAthlete: Boolean = false,
    val selectedAthleteTestId: String? = null,

    // Event Report tab
    val selectedEventId: String? = null,
    val selectedEventGroupId: String? = null,
    val eventData: SessionReportData? = null,
    val isLoadingEvent: Boolean = false,
    val selectedEventTestId: String? = null,
    val isSwitcherOpen: Boolean = false,
    val isInsightSheetOpen: Boolean = false,

    val errorMessage: String? = null,
    val isExporting: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val isEventDeleted: Boolean = false,
    /** One-shot snackbar text, e.g. the sample-data read-only message. */
    val userMessage: String? = null,
    /** The coach's Show sample data setting (not the tour's temporary override). */
    val showSampleData: Boolean = true,
    val sampleBannerDismissed: Boolean = false,
    /**
     * The "Norms are a guide" card under the tabs: shown on the coach's first visit to Reports
     * only (for as long as that visit's ViewModel lives). Afterwards the header's info button
     * opens the same explanation.
     */
    val showNormsCard: Boolean = false
) {
    val showSampleDataBanner: Boolean = showSampleData && !sampleBannerDismissed &&
        athleteRoster.any { (id, _) -> DemoDataIds.isSampleAthlete(id) }
}

// ── Actions ───────────────────────────────────────────────────────────────────

enum class ReportsHubTab { ATHLETE_PROFILE, EVENT_REPORT }

sealed interface ReportsHubAction {
    data class SelectTab(val tab: ReportsHubTab) : ReportsHubAction
    /** Open Event Report on a specific event — sent when a coach finishes testing. */
    data class OpenEvent(val eventId: String, val groupId: String) : ReportsHubAction
    data class SelectAthlete(val id: String) : ReportsHubAction
    /** Open Athlete Profile on a specific athlete — sent by Home's Athlete Stats card. */
    data class OpenAthlete(val athleteId: String) : ReportsHubAction
    data class SelectEvent(val eventId: String, val groupId: String) : ReportsHubAction
    data class SelectEventTest(val testId: String) : ReportsHubAction
    data object OnOpenSwitcher : ReportsHubAction
    data object OnDismissSwitcher : ReportsHubAction
    data object OnOpenInsight : ReportsHubAction
    data object OnDismissInsight : ReportsHubAction
    data class OnSwitchSession(val sessionId: String) : ReportsHubAction
    data object DismissError : ReportsHubAction
    data class OnTimelineScrub(val index: Int) : ReportsHubAction
    data object OnTimelinePlayPause : ReportsHubAction
    data class OnGhostModeChange(val mode: RadarGhostMode) : ReportsHubAction
    
    data class OnNavigateToAthleteDashboard(val athleteId: String) : ReportsHubAction
    data class OnStartQuickTest(val athleteId: String, val testIds: List<String>) : ReportsHubAction

    data object ExportAthleteCsv : ReportsHubAction
    data object ExportEventCsv : ReportsHubAction
    data object RequestDeleteEvent : ReportsHubAction
    data object ConfirmDeleteEvent : ReportsHubAction
    data object DismissDeleteEvent : ReportsHubAction
    data object DismissUserMessage : ReportsHubAction
    /** The banner's Hide: turns Show sample data off. */
    data object HideSampleData : ReportsHubAction
    data object DismissSampleBanner : ReportsHubAction
}

// ── ViewModel ─────────────────────────────────────────────────────────────────

@HiltViewModel
class ReportsHubViewModel @Inject constructor(
    private val reports: ReportsRepository,
    private val testingRepository: TestingRepository,
    private val peopleRepository: PeopleRepository,
    private val standardsRepository: StandardsRepository,
    private val getAthleteRadarData: GetAthleteRadarDataUseCase,
    private val getAthleteRadarTimeline: GetAthleteRadarTimelineUseCase,
    private val sampleDataPreferences: SampleDataPreferences,
    private val reportsHintPreferences: ReportsHintPreferences,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    // The tab lives here, not in the composable: a coach who opens an event's grid from
    // Event Report and comes back expects to land on Event Report, not the first tab.
    private val _uiState = MutableStateFlow(
        ReportsHubUiState(
            selectedTab = savedStateHandle.get<String>(KEY_SELECTED_TAB)
                ?.let { saved -> ReportsHubTab.entries.firstOrNull { it.name == saved } }
                ?: ReportsHubTab.ATHLETE_PROFILE
        )
    )
    val uiState: StateFlow<ReportsHubUiState> = _uiState.asStateFlow()

    private val _exportEvent = kotlinx.coroutines.flow.MutableSharedFlow<ExportRequest>()
    val exportEvent = _exportEvent.asSharedFlow()

    sealed interface ExportRequest {
        data class Athlete(
            val athlete: Individual,
            val results: List<TestResult>,
            val tests: Map<String, FitnessTest>,
            /** eventId → event date; the CSV's Date column is when the test happened. */
            val eventDates: Map<String, Long> = emptyMap()
        ) : ExportRequest

        data class Event(
            val eventName: String,
            val results: List<Pair<Individual, TestResult>>,
            val tests: Map<String, FitnessTest>,
            val eventDate: Long? = null
        ) : ExportRequest
    }

    private var athleteJob: Job? = null

    private val timelinePlayer = RadarTimelinePlayer(
        scope = viewModelScope,
        read = { _uiState.value.athleteRadarTimeline },
        write = { transform -> _uiState.update { it.copy(athleteRadarTimeline = transform(it.athleteRadarTimeline)) } }
    )
    private var eventJob: Job? = null

    init {
        // 0. First visit only: show the norms card, and record it as seen straight away.
        viewModelScope.launch {
            try {
                if (!reportsHintPreferences.isNormsCardSeen()) {
                    _uiState.update { it.copy(showNormsCard = true) }
                    reportsHintPreferences.setNormsCardSeen()
                }
            } catch (e: Exception) {
                // Non-fatal: the header button still opens the explanation.
            }
        }

        // 1. Immediately stream the athlete roster for instant search / dropdown opening (< 50ms)
        viewModelScope.launch {
            peopleRepository.getAllIndividuals()
                .catch { /* non-fatal, fallback to empty */ }
                .collect { list ->
                    _uiState.update { it.copy(athleteRoster = list.map { ind -> ind.id to ind.fullName }) }
                }
        }

        // 2. Observe home analytics metrics
        viewModelScope.launch {
            reports.observeHome()
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message, isLoadingHome = false) } }
                .collect { data ->
                    _uiState.update { it.copy(homeData = data, isLoadingHome = false) }

                    autoSelect(data)
                }
        }

        viewModelScope.launch {
            sampleDataPreferences.showSampleData.collect { show ->
                _uiState.update { it.copy(showSampleData = show) }
            }
        }
        viewModelScope.launch {
            sampleDataPreferences.sampleDataBannerDismissed.collect { dismissed ->
                _uiState.update { it.copy(sampleBannerDismissed = dismissed) }
            }
        }
        // Hiding sample data while a sample athlete or event is open: drop the selection, then
        // pick the first real one. Lookups by id aren't filtered, so it wouldn't go on its own.
        viewModelScope.launch {
            sampleDataPreferences.effectiveShowSampleData.collect { show ->
                if (!show) {
                    clearHiddenSelection()
                    _uiState.value.homeData?.let(::autoSelect)
                }
            }
        }
    }

    private fun clearHiddenSelection() {
        val state = _uiState.value
        if (state.selectedAthleteId?.let(DemoDataIds::isSampleAthlete) == true) {
            athleteJob?.cancel()
            timelinePlayer.update { it.pause() }
            _uiState.update {
                it.copy(
                    selectedAthleteId = null,
                    athleteData = null,
                    athleteRadarData = null,
                    athleteRadarTimeline = RadarTimelineState(),
                    isLoadingAthlete = false,
                    selectedAthleteTestId = null
                )
            }
        }
        val eventId = state.selectedEventId
        if (eventId != null && (DemoDataIds.isPreloadedEvent(eventId) || DemoDataIds.isSampleGroup(state.selectedEventGroupId))) {
            eventJob?.cancel()
            _uiState.update {
                it.copy(
                    selectedEventId = null,
                    selectedEventGroupId = null,
                    eventData = null,
                    isLoadingEvent = false,
                    selectedEventTestId = null,
                    isSwitcherOpen = false,
                    isInsightSheetOpen = false
                )
            }
        }
    }

    private fun autoSelect(data: ReportsHomeData) {
        // Auto-load first athlete from flags list if nothing selected yet
        if (_uiState.value.selectedAthleteId == null) {
            val firstId = data.flags.firstOrNull()?.individualId
                ?: _uiState.value.athleteRoster.firstOrNull()?.first
            if (firstId != null) loadAthlete(firstId)
        }

        // Auto-load first event session if nothing selected yet
        if (_uiState.value.selectedEventId == null) {
            val firstValid = data.recentSessions.firstOrNull { it.groupId != null }
            if (firstValid != null) {
                loadEvent(firstValid.event.id, firstValid.groupId!!)
            }
        }
    }

    fun onAction(action: ReportsHubAction) {
        when (action) {
            is ReportsHubAction.SelectTab -> {
                savedStateHandle[KEY_SELECTED_TAB] = action.tab.name
                _uiState.update { it.copy(selectedTab = action.tab) }
            }
            is ReportsHubAction.OpenEvent -> {
                savedStateHandle[KEY_SELECTED_TAB] = ReportsHubTab.EVENT_REPORT.name
                _uiState.update { it.copy(selectedTab = ReportsHubTab.EVENT_REPORT) }
                loadEvent(action.eventId, action.groupId)
            }
            is ReportsHubAction.OpenAthlete -> {
                savedStateHandle[KEY_SELECTED_TAB] = ReportsHubTab.ATHLETE_PROFILE.name
                _uiState.update { it.copy(selectedTab = ReportsHubTab.ATHLETE_PROFILE) }
                loadAthlete(action.athleteId)
            }
            is ReportsHubAction.SelectAthlete -> loadAthlete(action.id)
            is ReportsHubAction.SelectEvent -> loadEvent(action.eventId, action.groupId)
            is ReportsHubAction.SelectEventTest -> _uiState.update { it.copy(selectedEventTestId = action.testId) }
            ReportsHubAction.OnOpenSwitcher -> _uiState.update { it.copy(isSwitcherOpen = true) }
            ReportsHubAction.OnDismissSwitcher -> _uiState.update { it.copy(isSwitcherOpen = false) }
            ReportsHubAction.OnOpenInsight -> _uiState.update { it.copy(isInsightSheetOpen = true) }
            ReportsHubAction.OnDismissInsight -> _uiState.update { it.copy(isInsightSheetOpen = false) }
            is ReportsHubAction.OnSwitchSession -> {
                val groupId = _uiState.value.selectedEventGroupId
                if (groupId != null) {
                    _uiState.update { it.copy(isSwitcherOpen = false, isLoadingEvent = true, eventData = null) }
                    loadEvent(action.sessionId, groupId)
                } else {
                    _uiState.update { it.copy(isSwitcherOpen = false) }
                }
            }
            ReportsHubAction.DismissError -> _uiState.update { it.copy(errorMessage = null) }
            is ReportsHubAction.OnTimelineScrub -> timelinePlayer.update { it.scrubTo(action.index) }
            ReportsHubAction.OnTimelinePlayPause ->
                timelinePlayer.update { if (it.isPlaying) it.pause() else it.play() }
            is ReportsHubAction.OnGhostModeChange -> timelinePlayer.update { it.withGhostMode(action.mode) }
            ReportsHubAction.ExportAthleteCsv -> exportAthleteResults()
            ReportsHubAction.ExportEventCsv -> exportEventResults()
            ReportsHubAction.RequestDeleteEvent -> {
                val eventId = _uiState.value.eventData?.event?.id
                if (eventId != null && DemoDataIds.isPreloadedEvent(eventId)) {
                    _uiState.update { it.copy(userMessage = DemoDataIds.READ_ONLY_MESSAGE) }
                } else {
                    _uiState.update { it.copy(showDeleteDialog = true) }
                }
            }
            ReportsHubAction.DismissUserMessage -> _uiState.update { it.copy(userMessage = null) }
            ReportsHubAction.HideSampleData -> viewModelScope.launch { sampleDataPreferences.setShowSampleData(false) }
            ReportsHubAction.DismissSampleBanner ->
                viewModelScope.launch { sampleDataPreferences.setSampleDataBannerDismissed(true) }
            ReportsHubAction.DismissDeleteEvent -> _uiState.update { it.copy(showDeleteDialog = false) }
            ReportsHubAction.ConfirmDeleteEvent -> deleteEvent()
            is ReportsHubAction.OnNavigateToAthleteDashboard,
            is ReportsHubAction.OnStartQuickTest -> { /* Handled in UI navigation layer */ }
        }
    }

    private data class CachedAthleteReport(
        val athleteData: AthleteDashboardData,
        val radarData: AthleteRadarData?,
        val timeline: AthleteRadarTimeline?,
        val testId: String?
    )

    private data class CachedEventReport(
        val eventData: SessionReportData,
        val testId: String?
    )

    private val athleteCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedAthleteReport>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAthleteReport>?): Boolean {
                return size > 25
            }
        }
    )

    private val eventCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedEventReport>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEventReport>?): Boolean {
                return size > 15
            }
        }
    )

    private fun loadAthlete(id: String) {
        athleteJob?.cancel()
        val cached = athleteCache[id]
        // Another athlete starts at their latest session, not paused mid-way through the last
        // athlete's history. The ghost choice is the coach's, so it carries over.
        val freshTimeline = RadarTimelineState(ghostMode = _uiState.value.athleteRadarTimeline.ghostMode)
        if (cached != null) {
            _uiState.update {
                it.copy(
                    selectedAthleteId = id,
                    athleteData = cached.athleteData,
                    athleteRadarData = cached.radarData,
                    athleteRadarTimeline = freshTimeline.withTimeline(cached.timeline),
                    selectedAthleteTestId = cached.testId,
                    isLoadingAthlete = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedAthleteId = id,
                    athleteRadarTimeline = freshTimeline,
                    isLoadingAthlete = true
                )
            }
        }
        timelinePlayer.sync()

        athleteJob = viewModelScope.launch {
            reports.observeAthleteDashboard(id, null)
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message, isLoadingAthlete = false) } }
                .collect { data ->
                    if (data != null) {
                        // Recomputed on every emission. It used to be a single Deferred started
                        // before collect, so a re-emission after a result was added or deleted
                        // got the radar from when the tab first opened.
                        val radar = try { getAthleteRadarData(id) } catch (_: Exception) { null }
                        val timeline = try { getAthleteRadarTimeline(id) } catch (_: Exception) { null }
                        val initialTestId = data.tiles.firstOrNull()?.test?.id
                        _uiState.update { state ->
                            val validTestId = if (state.selectedAthleteTestId != null && data.tiles.any { it.test.id == state.selectedAthleteTestId }) {
                                state.selectedAthleteTestId
                            } else {
                                initialTestId
                            }
                            athleteCache[id] = CachedAthleteReport(data, radar, timeline, validTestId)
                            state.copy(
                                athleteData = data,
                                athleteRadarData = radar,
                                athleteRadarTimeline = state.athleteRadarTimeline.withTimeline(timeline),
                                isLoadingAthlete = false,
                                selectedAthleteTestId = validTestId
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                athleteData = null,
                                athleteRadarData = null,
                                athleteRadarTimeline = it.athleteRadarTimeline.withTimeline(null),
                                isLoadingAthlete = false
                            )
                        }
                    }
                }
        }
    }

    private fun loadEvent(eventId: String, groupId: String) {
        eventJob?.cancel()
        val cached = eventCache[eventId]
        if (cached != null) {
            _uiState.update {
                it.copy(
                    selectedEventId = eventId,
                    selectedEventGroupId = groupId,
                    eventData = cached.eventData,
                    selectedEventTestId = cached.testId,
                    isLoadingEvent = false,
                    isEventDeleted = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedEventId = eventId,
                    selectedEventGroupId = groupId,
                    isLoadingEvent = true,
                    eventData = null,
                    selectedEventTestId = null,
                    isEventDeleted = false
                )
            }
        }

        eventJob = viewModelScope.launch {
            reports.observeSessionReport(groupId, eventId)
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message, isLoadingEvent = false) } }
                .collect { data ->
                    if (data != null) {
                        val initialTestId = data.tests.firstOrNull()?.id
                        eventCache[eventId] = CachedEventReport(data, initialTestId)
                        _uiState.update { state ->
                            state.copy(
                                eventData = data,
                                isLoadingEvent = false,
                                selectedEventTestId = state.selectedEventTestId ?: initialTestId
                            )
                        }
                    } else {
                        _uiState.update { it.copy(eventData = null, isLoadingEvent = false) }
                    }
                }
        }
    }
    
    private fun exportAthleteResults() {
        val athlete = _uiState.value.athleteData?.athlete ?: return
        val athleteId = _uiState.value.selectedAthleteId ?: return
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            try {
                val results = testingRepository.getAllResultsForIndividual(athleteId).first()
                val tests = standardsRepository.getAllTests().first().associateBy { it.id }
                _uiState.update { it.copy(isExporting = false) }
                val eventDates = testingRepository.getAllEvents().first().associate { it.id to it.date }
                _exportEvent.emit(ExportRequest.Athlete(athlete, results, tests, eventDates))
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Export failed: ${e.message}", isExporting = false) }
            }
        }
    }

    private fun exportEventResults() {
        val data = _uiState.value.eventData ?: return
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            try {
                val results = testingRepository.getEventResults(data.event.id).first()
                val athleteIds = results.map { it.individualId }.distinct()
                val athletesMap = peopleRepository.getIndividualsByIds(athleteIds).first().associateBy { it.id }
                val tests = standardsRepository.getAllTests().first().associateBy { it.id }
                
                val pairedResults = results.mapNotNull { result ->
                    athletesMap[result.individualId]?.let { it to result }
                }
                
                _uiState.update { it.copy(isExporting = false) }
                _exportEvent.emit(ExportRequest.Event(data.event.name, pairedResults, tests, data.event.date))
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Export failed: ${e.message}", isExporting = false) }
            }
        }
    }

    private fun deleteEvent() {
        val eventId = _uiState.value.eventData?.event?.id ?: return
        viewModelScope.launch {
            try {
                testingRepository.deleteEventById(eventId)
                eventCache.remove(eventId)
                _uiState.update { 
                    it.copy(
                        showDeleteDialog = false, 
                        isEventDeleted = true, 
                        selectedEventId = null, 
                        eventData = null 
                    ) 
                }
            } catch (e: SampleDataLockedException) {
                _uiState.update { it.copy(showDeleteDialog = false, userMessage = e.message) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(showDeleteDialog = false, errorMessage = "Failed to delete: ${e.message}")
                }
            }
        }
    }

    private companion object {
        const val KEY_SELECTED_TAB = "reports_selected_tab"
    }
}
