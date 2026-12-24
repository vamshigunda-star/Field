package com.vamshi.field.ui.quicktest

import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.standards.InputParadigm
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TestCategory
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.usecase.standards.GetTestLibraryUseCase
import com.vamshi.field.domain.usecase.testing.CreateEventUseCase
import com.vamshi.field.domain.usecase.testing.RecordTestResultUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase

enum class QuickTestStep { SETUP, ENTER_SCORES, COMPLETE }

data class RecordedTestResult(
    val id: String? = null,
    val testId: String,
    val testName: String,
    val unit: String,
    val isHigherBetter: Boolean,
    val rawScore: Double,
    val percentile: Int?,
    val classification: String?,
    val inputParadigm: InputParadigm = InputParadigm.NUMERIC,
    // LEFT/RIGHT for a bilateral test: such a test has one entry per side.
    val side: BodySide? = null
)

/**
 * One entry per test: a bilateral test's weaker side (the same headline rule as the reports — see
 * domain TestReading), anything else as recorded. Drives "N tests completed" and the average, so a
 * two-sided test neither counts twice nor hides a weak leg.
 */
internal fun List<RecordedTestResult>.headlines(): List<RecordedTestResult> =
    groupBy { it.testId }.map { (_, entries) ->
        if (entries.size == 1) entries.single()
        else entries.reduce { a, b ->
            val aWorse = if (a.isHigherBetter) a.rawScore <= b.rawScore else a.rawScore >= b.rawScore
            if (aWorse) a else b
        }
    }

data class QuickTestUiState(
    val step: QuickTestStep = QuickTestStep.SETUP,
    val eventName: String = "",
    val allAthletes: List<Individual> = emptyList(),
    val athleteSearchQuery: String = "",
    val matchingAthletes: List<Individual> = emptyList(),
    val selectedAthlete: Individual? = null,
    val isGuest: Boolean = false,
    val guestSex: BiologicalSex = BiologicalSex.UNSPECIFIED,
    val guestAge: String = "",
    val categories: List<TestCategory> = emptyList(),
    val allTests: List<FitnessTest> = emptyList(),
    val expandedCategoryId: String? = null, // accordion: id of the single open category section, null = all collapsed
    val selectedTestIds: Set<String> = emptySet(),
    val selectedTests: List<FitnessTest> = emptyList(),
    val recordedResults: List<RecordedTestResult> = emptyList(),
    // recordedResults reduced to one per test; kept in step by the ViewModel.
    val headlineResults: List<RecordedTestResult> = emptyList(),
    val isSaving: Boolean = false,
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    val errorMessage: String? = null,
    /** True for the "Individual Test" entry point: only registered athletes are allowed, no guest/ad-hoc path. */
    val requireRegisteredAthlete: Boolean = false
)

sealed interface QuickTestAction {
    data class OnSetEventName(val name: String) : QuickTestAction
    data class OnAthleteQueryChange(val query: String) : QuickTestAction
    data class OnSelectAthlete(val athlete: Individual?) : QuickTestAction
    data class OnSetGuestSex(val sex: BiologicalSex) : QuickTestAction
    data class OnSetGuestAge(val age: String) : QuickTestAction
    data class OnToggleCategoryExpanded(val categoryId: String) : QuickTestAction
    data class OnToggleTest(val testId: String) : QuickTestAction
    data object OnConfirmSetup : QuickTestAction
    data class OnSaveScore(val testId: String, val rawScore: Double, val side: BodySide? = null) : QuickTestAction
    data class OnDeleteScore(val testId: String, val side: BodySide? = null) : QuickTestAction
    data object OnCompleteTest : QuickTestAction
    data object OnRequestDelete : QuickTestAction
    data object OnConfirmDelete : QuickTestAction
    data object OnDismissDelete : QuickTestAction
    data object OnNavigateBack : QuickTestAction
    data object OnDismissError : QuickTestAction
}

@HiltViewModel
class QuickTestViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val peopleRepository: PeopleRepository,
    private val getTestLibrary: GetTestLibraryUseCase,
    private val createEventUseCase: CreateEventUseCase,
    private val recordResult: RecordTestResultUseCase,
    private val calculatePercentile: CalculatePercentileUseCase,
    private val testingRepository: com.vamshi.field.domain.repository.TestingRepository,
    private val discardEmptyEvent: com.vamshi.field.domain.usecase.testing.DiscardEmptyEventUseCase
) : ViewModel() {

    private val athleteId: String? = savedStateHandle["athleteId"]
    private val initialTestIds: Set<String> = savedStateHandle.get<String>("testIds")
        ?.split(",")
        ?.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
        ?.toSet()
        ?: emptySet()
    private val requireRegisteredAthlete: Boolean = savedStateHandle.get<String>("mode") == "individual"

    private val _uiState = MutableStateFlow(
        QuickTestUiState(selectedTestIds = initialTestIds, requireRegisteredAthlete = requireRegisteredAthlete)
    )
    val uiState: StateFlow<QuickTestUiState> = _uiState.asStateFlow()

    private var hasInitializedAthlete: Boolean = false

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                combine(getTestLibrary.getCategories(), getTestLibrary.getAllTests()) { categories, tests ->
                    categories to tests
                }.collect { (categories, tests) ->
                    _uiState.update { state ->
                        state.copy(
                            categories = categories,
                            allTests = tests,
                            expandedCategoryId = state.expandedCategoryId
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message, isLoading = false) }
            }
        }

        viewModelScope.launch {
            peopleRepository.getAllIndividuals().collect { athletes ->
                if (!hasInitializedAthlete) {
                    val selectedAthlete = athleteId?.let { id -> athletes.find { it.id == id } }
                    _uiState.update {
                        it.copy(
                            allAthletes = athletes,
                            isLoading = false,
                            selectedAthlete = selectedAthlete,
                            athleteSearchQuery = selectedAthlete?.fullName ?: ""
                        )
                    }
                    hasInitializedAthlete = true
                } else {
                    _uiState.update { it.copy(allAthletes = athletes) }
                }
            }
        }
    }

    fun onAction(action: QuickTestAction) {
        when (action) {
            is QuickTestAction.OnSetEventName -> _uiState.update { it.copy(eventName = action.name) }
            is QuickTestAction.OnAthleteQueryChange -> {
                val query = action.query
                val matching = if (query.isBlank()) emptyList() else {
                    _uiState.value.allAthletes.filter { 
                        it.firstName.contains(query, ignoreCase = true) || 
                        it.lastName.contains(query, ignoreCase = true) 
                    }
                }
                // Typing clears the selection, so a non-blank query is a guest until a registered
                // athlete is picked. Setting this only on proceed hid the age/sex form, and guest
                // scores were graded as UNSPECIFIED sex -- which no norm row matches.
                _uiState.update { it.copy(
                    athleteSearchQuery = query,
                    matchingAthletes = matching,
                    selectedAthlete = null,
                    isGuest = !it.requireRegisteredAthlete && query.isNotBlank()
                ) }
            }
            is QuickTestAction.OnSelectAthlete -> {
                _uiState.update { it.copy(
                    selectedAthlete = action.athlete,
                    athleteSearchQuery = action.athlete?.fullName ?: "",
                    matchingAthletes = emptyList(),
                    isGuest = !it.requireRegisteredAthlete && action.athlete == null
                ) }
            }
            is QuickTestAction.OnSetGuestSex -> _uiState.update { it.copy(guestSex = action.sex) }
            is QuickTestAction.OnSetGuestAge -> _uiState.update { it.copy(guestAge = action.age) }
            is QuickTestAction.OnToggleCategoryExpanded -> {
                _uiState.update {
                    it.copy(expandedCategoryId = if (it.expandedCategoryId == action.categoryId) null else action.categoryId)
                }
            }
            is QuickTestAction.OnToggleTest -> {
                val current = _uiState.value.selectedTestIds
                _uiState.update {
                    it.copy(selectedTestIds = if (action.testId in current) current - action.testId else current + action.testId)
                }
            }
            is QuickTestAction.OnConfirmSetup -> {
                val state = _uiState.value
                if (state.athleteSearchQuery.isBlank()) {
                    _uiState.update { it.copy(errorMessage = "Please enter a name") }
                    return
                }
                if (state.requireRegisteredAthlete && state.selectedAthlete == null) {
                    _uiState.update { it.copy(errorMessage = "Select a registered athlete to continue") }
                    return
                }
                if (state.selectedTestIds.isEmpty()) {
                    _uiState.update { it.copy(errorMessage = "Select at least one test") }
                    return
                }
                confirmSetupAndProceed()
            }
            is QuickTestAction.OnSaveScore -> saveScore(action.testId, action.rawScore, action.side)
            is QuickTestAction.OnDeleteScore -> deleteScore(action.testId, action.side)
            is QuickTestAction.OnCompleteTest -> {
                if (_uiState.value.recordedResults.isEmpty()) {
                    _uiState.update { it.copy(errorMessage = "Enter a test result before completing this test.") }
                } else {
                    _uiState.update { it.copy(step = QuickTestStep.COMPLETE) }
                }
            }
            is QuickTestAction.OnRequestDelete -> _uiState.update { it.copy(showDeleteConfirmation = true) }
            is QuickTestAction.OnConfirmDelete -> confirmDelete()
            is QuickTestAction.OnDismissDelete -> _uiState.update { it.copy(showDeleteConfirmation = false) }
            is QuickTestAction.OnDismissError -> _uiState.update { it.copy(errorMessage = null) }
            is QuickTestAction.OnNavigateBack -> {
                val currentState = _uiState.value
                if (currentState.step == QuickTestStep.ENTER_SCORES) {
                    _uiState.update { it.copy(step = QuickTestStep.SETUP) }
                } else if (currentState.step == QuickTestStep.COMPLETE) {
                    // Navigate handled in UI
                }
            }
        }
    }

    private fun confirmDelete() {
        val eventId = createdEventId ?: return
        _uiState.update { it.copy(isDeleting = true, showDeleteConfirmation = false) }
        viewModelScope.launch {
            try {
                // Only the scores recorded on this screen. Deleting every result of the event wiped
                // earlier sessions' scores when the screen was opened to resume an existing event.
                _uiState.value.recordedResults.mapNotNull { it.id }.forEach { id ->
                    testingRepository.deleteResultById(id)
                }
                // An event this screen created and that is now empty goes too; it used to linger in
                // Reports with no results.
                if (eventCreatedHere) discardEmptyEvent(eventId)
                eventCreatedHere = false
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        step = QuickTestStep.SETUP,
                        selectedTestIds = emptySet(),
                        recordedResults = emptyList(),
                        headlineResults = emptyList()
                    )
                }
                createdEventId = null
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Delete failed: ${e.message}", isDeleting = false) }
            }
        }
    }

    private fun confirmSetupAndProceed() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                selectedTests = state.allTests.filter { test -> test.id in state.selectedTestIds },
                step = QuickTestStep.ENTER_SCORES,
                isGuest = !state.requireRegisteredAthlete && state.selectedAthlete == null
            )
        }
    }

    private fun saveScore(testId: String, rawScore: Double, side: BodySide?) {
        val state = _uiState.value
        val test = state.selectedTests.find { it.id == testId } ?: return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val recorded: RecordedTestResult = if (state.selectedAthlete != null) {
                    val athlete = state.selectedAthlete
                    val eventId = ensureEventExists()
                    val ageYears = athlete.currentAge.toFloat()
                    // Re-entering a score replaces the saved row (same id); a fresh id used to leave
                    // the old score in Room and in every report.
                    val existingId = state.recordedResults.find { it.testId == testId && it.side == side }?.id

                    val result = if (existingId != null) {
                        recordResult(
                            eventId = eventId,
                            individualId = athlete.id,
                            testId = test.id,
                            rawScore = rawScore,
                            ageAtTime = ageYears,
                            sex = athlete.sex,
                            resultId = existingId,
                            side = side
                        )
                    } else {
                        recordResult(
                            eventId = eventId,
                            individualId = athlete.id,
                            testId = test.id,
                            rawScore = rawScore,
                            ageAtTime = ageYears,
                            sex = athlete.sex,
                            side = side
                        )
                    }
                    RecordedTestResult(
                        id = result.id,
                        testId = test.id,
                        testName = test.name,
                        unit = test.unit,
                        isHigherBetter = test.isHigherBetter,
                        inputParadigm = test.inputParadigm,
                        rawScore = rawScore,
                        percentile = result.percentile,
                        classification = result.classification,
                        side = side
                    )
                } else {
                    val age = state.guestAge.toDoubleOrNull() ?: 18.0
                    val pr = calculatePercentile(test.id, rawScore, age, state.guestSex)
                    RecordedTestResult(
                        testId = test.id,
                        testName = test.name,
                        unit = test.unit,
                        isHigherBetter = test.isHigherBetter,
                        inputParadigm = test.inputParadigm,
                        rawScore = rawScore,
                        percentile = pr?.percentile,
                        classification = pr?.classification,
                        side = side
                    )
                }

                _uiState.update {
                    val newResults = it.recordedResults.filterNot { r -> r.testId == testId && r.side == side } + recorded
                    it.copy(recordedResults = newResults, headlineResults = newResults.headlines(), isSaving = false)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message, isSaving = false) }
            }
        }
    }

    private fun deleteScore(testId: String, side: BodySide?) {
        val state = _uiState.value
        val existingResult = state.recordedResults.find { it.testId == testId && it.side == side } ?: return
        
        viewModelScope.launch {
            try {
                if (existingResult.id != null) {
                    testingRepository.deleteResultById(existingResult.id)
                }
                _uiState.update { 
                    val remaining = it.recordedResults.filterNot { r -> r.testId == testId && r.side == side }
                    it.copy(recordedResults = remaining, headlineResults = remaining.headlines())
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Delete failed: ${e.message}") }
            }
        }
    }

    private var createdEventId: String? = savedStateHandle.get<String>("eventId")
    // True only when ensureEventExists() made the event, so deleting never removes a resumed one.
    private var eventCreatedHere = false

    private suspend fun ensureEventExists(): String {
        createdEventId?.let { return it }

        val state = _uiState.value
        val eventName = state.eventName.ifBlank {
            val dateFormat = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
            "Quick Test - ${dateFormat.format(Date())}"
        }

        val result = createEventUseCase(
            name = eventName,
            date = System.currentTimeMillis(),
            groupId = null,
            testIds = state.selectedTestIds.toList()
        )

        val event = result.getOrThrow()
        createdEventId = event.id
        eventCreatedHere = true
        return event.id
    }
}


