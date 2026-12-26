package com.vamshi.field.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.data.storage.OnboardingPreferencesStore
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.repository.TourPreferencesRepository
import com.vamshi.field.domain.usecase.standards.GetTestLibraryUseCase
import com.vamshi.field.domain.usecase.auth.ObserveCurrentUserUseCase
import com.vamshi.field.domain.usecase.reports.HomeInsights
import com.vamshi.field.domain.usecase.reports.ObserveHomeInsightsUseCase
import com.vamshi.field.ui.tour.TourDemoTargets
import com.vamshi.field.ui.tour.resolveTourDemoTargets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val availableEvents: List<TestingEvent> = emptyList(),
    val groups: List<Group> = emptyList(),
    val activeAthletes: Int = 0,
    val scheduledTestCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** Coach's first name for the greeting; defaults to empty (shows "Coach"). */
    val coachFirstName: String = "",
    /** Coach's last name; included so the greeting can use a full name if desired. */
    val coachLastName: String = "",
    /** Whether the user has dismissed the Getting Started checklist. */
    val isGettingStartedDismissed: Boolean = false,
    /** Athlete radar and top three for the Insights section; real data only. */
    val insights: HomeInsights = HomeInsights(),
    val isInsightsLoading: Boolean = true,
    /** The one-time "Want a tour?" offer, armed only by a fresh onboarding. */
    val showTourWelcomePrompt: Boolean = false,
    /** The sample group, event and athlete the tour points at, resolved from what's on device. */
    val tourDemoTargets: TourDemoTargets = TourDemoTargets()
)

sealed interface DashboardAction {
    data object OnCreateEventClick : DashboardAction
    data object OnQuickTestClick : DashboardAction
    data object OnIndividualTestClick : DashboardAction
    data object OnRosterClick : DashboardAction
    data object OnTestLibraryClick : DashboardAction
    data object OnRecommendationsClick : DashboardAction
    data object OnSettingsClick : DashboardAction
    data object OnDismissError : DashboardAction
    /** Nav-only: opens the full leaderboard behind the Insights podium. */
    data class OnPickLeaderboardEvent(val eventId: String, val groupId: String) : DashboardAction
    data object OnDismissGettingStarted : DashboardAction
    /** Nav-only: opens the "How to use Field" page. */
    data object OnHowToUseClick : DashboardAction
    /** Nav-only: opens the list of every testing event. */
    data object OnHistoryClick : DashboardAction
    /** Nav-only: opens the athlete shown on the Insights radar. */
    data class OnOpenAthleteClick(val athleteId: String) : DashboardAction
    /** Clears the welcome offer; the screen then starts the tour with [DashboardUiState.tourDemoTargets]. */
    data object OnStartTour : DashboardAction
    /** "Skip for now" on the welcome offer. */
    data object OnDismissTourPrompt : DashboardAction
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val testingRepository: TestingRepository,
    private val observeCurrentUser: ObserveCurrentUserUseCase,
    private val onboardingPreferencesStore: OnboardingPreferencesStore,
    private val observeHomeInsights: ObserveHomeInsightsUseCase,
    private val tourPreferences: TourPreferencesRepository,
    private val getTestLibrary: GetTestLibraryUseCase
) : ViewModel() {

    private var athleteIds: List<String> = emptyList()
    private var categoryIds: List<String> = emptyList()

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboardData()
        observeCoachName()
        observeOnboardingPreferences()
        observeInsights()
        observeTourPrompt()
        observeTourCategories()
    }

    private fun observeTourCategories() {
        viewModelScope.launch {
            getTestLibrary.getCategories()
                .catch { /* non-critical — the tour then has no category to open */ }
                .collect { categories ->
                    categoryIds = categories.map { it.id }
                    _uiState.update { it.withTourTargets() }
                }
        }
    }

    private fun observeTourPrompt() {
        viewModelScope.launch {
            tourPreferences.observeTourPromptPending()
                .catch { /* non-critical — the tour is still reachable from Settings */ }
                .collect { pending -> _uiState.update { it.copy(showTourWelcomePrompt = pending) } }
        }
    }

    /** Re-resolved whenever the roster, groups, categories or insights change. */
    private fun DashboardUiState.withTourTargets(): DashboardUiState = copy(
        tourDemoTargets = resolveTourDemoTargets(
            groupIds = groups.map { it.id },
            categoryIds = categoryIds,
            athleteIds = athleteIds,
            athleteWithResultsId = insights.athleteRadar?.athleteId
        )
    )

    private fun observeInsights() {
        viewModelScope.launch {
            observeHomeInsights()
                // Insights are a bonus: if they fail, Home still works, so show the empty card.
                .catch { _uiState.update { it.copy(isInsightsLoading = false) } }
                .collect { insights ->
                    _uiState.update { it.copy(insights = insights, isInsightsLoading = false).withTourTargets() }
                }
        }
    }

    fun onAction(action: DashboardAction) {
        when (action) {
            is DashboardAction.OnDismissError -> {
                _uiState.update { it.copy(errorMessage = null) }
            }
            DashboardAction.OnDismissGettingStarted -> {
                viewModelScope.launch {
                    onboardingPreferencesStore.setGettingStartedDismissed(true)
                }
                _uiState.update { it.copy(isGettingStartedDismissed = true) }
            }
            DashboardAction.OnStartTour, DashboardAction.OnDismissTourPrompt -> {
                _uiState.update { it.copy(showTourWelcomePrompt = false) }
                viewModelScope.launch { tourPreferences.setTourPromptPending(false) }
            }
            is DashboardAction.OnPickLeaderboardEvent -> Unit // navigation only, handled by the Screen
            else -> Unit
        }
    }

    private fun observeOnboardingPreferences() {
        viewModelScope.launch {
            onboardingPreferencesStore.observeGettingStartedDismissed()
                .collect { dismissed ->
                    _uiState.update { it.copy(isGettingStartedDismissed = dismissed) }
                }
        }
    }

    private fun observeCoachName() {
        viewModelScope.launch {
            observeCurrentUser()
                .catch { /* non-critical — greeting degrades to "Coach" */ }
                .collect { user ->
                    _uiState.update {
                        it.copy(
                            coachFirstName = user?.firstName ?: "",
                            coachLastName = user?.lastName ?: ""
                        )
                    }
                }
        }
    }

    private fun loadDashboardData() {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            peopleRepository.getAllIndividuals()
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message) } }
                .collect { athletes ->
                    athleteIds = athletes.map { it.id }
                    _uiState.update { it.copy(activeAthletes = athletes.size).withTourTargets() }
                }
        }
        viewModelScope.launch {
            peopleRepository.getAllGroups()
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message) } }
                .collect { groups ->
                    _uiState.update { it.copy(groups = groups).withTourTargets() }
                }
        }
        viewModelScope.launch {
            testingRepository.getAllEvents()
                .catch { e ->
                    _uiState.update { it.copy(errorMessage = e.message, isLoading = false) }
                }
                .collect { events ->
                    _uiState.update {
                        it.copy(
                            availableEvents = events.sortedByDescending { it.date },
                            scheduledTestCount = events.size,
                            isLoading = false
                        ).withTourTargets()
                    }
                }
        }
    }
}
