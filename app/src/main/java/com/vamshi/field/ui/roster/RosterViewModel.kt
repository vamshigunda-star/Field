package com.vamshi.field.ui.roster

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.SampleDataPreferences
import com.vamshi.field.domain.usecase.people.CountAthleteResultsUseCase
import com.vamshi.field.domain.usecase.people.CreateGroupUseCase
import com.vamshi.field.domain.usecase.people.DeleteGroupUseCase
import com.vamshi.field.domain.usecase.people.ManageRosterUseCase
import com.vamshi.field.domain.usecase.people.RegisterAthleteUseCase
import com.vamshi.field.domain.usecase.people.RegradeFailedException
import com.vamshi.field.domain.usecase.people.UpdateAthleteUseCase
import com.vamshi.field.ui.util.countOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.vamshi.field.domain.model.people.AgeBracket

enum class RosterTab {
    ATHLETES, GROUPS
}

data class RosterUiState(
    val currentTab: RosterTab = RosterTab.ATHLETES,
    val athleteSearchQuery: String = "",
    val groupSearchQuery: String = "",
    /** Committed filters and sort. Age brackets are the norm tables' own [AgeBracket]s. */
    val athleteFilters: AthleteFilters = AthleteFilters(),
    /** The Filters sheet's uncommitted edits; non-null exactly while the sheet is open. */
    val filterDraft: AthleteFilters? = null,
    val selectedAthleteIds: Set<String> = emptySet(),
    val expandedGroupIds: Set<String> = emptySet(),
    val groups: List<Group> = emptyList(),
    val groupMembers: Map<String, List<Individual>> = emptyMap(),
    val athleteGroups: Map<String, List<Group>> = emptyMap(),
    val selectedGroup: Group? = null,
    val allAthletes: List<Individual> = emptyList(),
    val showAddGroupDialog: Boolean = false,
    val showRegisterAthleteDialog: Boolean = false,
    /** Athlete whose details are being corrected; null when the edit sheet is closed. */
    val editingAthlete: Individual? = null,
    /** Results that a change of DOB or sex would re-grade; null if unknown. */
    val editAthleteResultCount: Int? = null,
    /** Set after the details saved but re-grading failed, so the next save retries it. */
    val editRegradePending: Boolean = false,
    val showAddToGroupDialog: Boolean = false,
    val showManageMembersDialog: String? = null, // Group ID
    val showDeleteAthleteConfirmation: String? = null,
    /** Results that deleting [showDeleteAthleteConfirmation] would also erase; null if unknown. */
    val deleteAthleteResultCount: Int? = null,
    val showRemoveMemberConfirmation: Pair<String, String>? = null,
    val showDeleteGroupConfirmation: Group? = null,
    val userMessage: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** The coach's Show sample data setting (not the tour's temporary override). */
    val showSampleData: Boolean = true,
    val sampleBannerDismissed: Boolean = false
) {
    val showSampleDataBanner: Boolean = showSampleData && !sampleBannerDismissed &&
        (allAthletes.any { DemoDataIds.isSampleAthlete(it.id) } || groups.any { DemoDataIds.isSampleGroup(it.id) })

    val filteredAthletes: List<Individual> =
        filterAndSortAthletes(allAthletes, athleteSearchQuery, athleteFilters, athleteGroups)

    /** The sheet's "Show N athletes": what the list would hold if the draft were applied. */
    val draftMatchCount: Int = filterDraft?.let {
        countMatchingAthletes(allAthletes, athleteSearchQuery, it, athleteGroups)
    } ?: 0

    /** Unspecified is offered as a filter only when some athlete actually has it. */
    val hasUnspecifiedSex: Boolean = allAthletes.any { it.sex == BiologicalSex.UNSPECIFIED }

    val filteredGroups: List<Group> = if (groupSearchQuery.isBlank()) {
        groups
    } else {
        groups.filter { it.name.contains(groupSearchQuery, ignoreCase = true) }
    }
}

sealed interface RosterAction {
    data class OnTabSelected(val tab: RosterTab) : RosterAction
    data class OnAthleteSearchQueryChanged(val query: String) : RosterAction
    data class OnGroupSearchQueryChanged(val query: String) : RosterAction
    /** Opens the Filters sheet with a draft copied from the committed filters. */
    data object OnOpenFilterSheet : RosterAction
    /** Closes the sheet and discards the draft. */
    data object OnDismissFilterSheet : RosterAction
    data class OnFilterDraftChanged(val draft: AthleteFilters) : RosterAction
    /** The sheet's Show button: commits the draft in one step. */
    data object OnApplyFilterDraft : RosterAction
    /** The applied-filter row's Clear all and the empty state's reset. Keeps the sort. */
    data object OnClearFilters : RosterAction
    data class OnRemoveSexFilter(val sex: BiologicalSex) : RosterAction
    data class OnRemoveAgeBracketFilter(val bracket: AgeBracket) : RosterAction
    data class OnRemoveGroupFilter(val groupId: String) : RosterAction
    data class OnToggleAthleteSelection(val id: String) : RosterAction
    data object OnClearAthleteSelection : RosterAction
    /** Expands a group card in place. Only the app tour uses it now; a coach's tap opens [OnOpenGroup]. */
    data class OnToggleGroupExpansion(val id: String) : RosterAction
    /** Nav-only: opens Group Details. Handled by the screen. */
    data class OnOpenGroup(val groupId: String) : RosterAction
    data class OnDeleteAthlete(val id: String) : RosterAction
    data class OnConfirmDeleteAthlete(val id: String) : RosterAction
    data object OnDismissDeleteConfirmation : RosterAction
    
    data object OnShowAddGroupDialog : RosterAction
    data object OnDismissAddGroupDialog : RosterAction
    data class OnCreateGroup(val name: String, val location: String?, val cycle: String?) : RosterAction
    data class OnDeleteGroup(val group: Group) : RosterAction
    data class OnConfirmDeleteGroup(val group: Group) : RosterAction
    data object OnDismissDeleteGroupConfirmation : RosterAction
    data object OnShowRegisterAthleteDialog : RosterAction
    data object OnDismissRegisterAthleteDialog : RosterAction
    data class OnRegisterAthlete(
        val firstName: String,
        val lastName: String,
        val dateOfBirth: Long,
        val sex: BiologicalSex,
        val email: String?,
        val medicalAlert: String?
    ) : RosterAction
    data class OnEditAthlete(val id: String) : RosterAction
    data object OnDismissEditAthlete : RosterAction
    data class OnSaveAthleteEdits(
        val id: String,
        val firstName: String,
        val lastName: String,
        val dateOfBirth: Long,
        val sex: BiologicalSex,
        val email: String?,
        val medicalAlert: String?
    ) : RosterAction
    data object OnShowAddToGroupDialog : RosterAction
    data object OnDismissAddToGroupDialog : RosterAction
    data class OnShowManageMembersDialog(val groupId: String) : RosterAction
    data object OnDismissManageMembersDialog : RosterAction
    data class OnAddAthleteToGroup(val groupId: String, val individualId: String) : RosterAction
    data class OnAddSelectedToGroup(val groupId: String) : RosterAction
    data class OnRemoveAthleteFromGroup(val groupId: String, val individualId: String) : RosterAction
    data class OnConfirmRemoveMember(val groupId: String, val individualId: String) : RosterAction
    data object OnDismissRemoveMemberConfirmation : RosterAction

    data class OnNavigateToAthleteReport(val individualId: String) : RosterAction
    data object OnNavigateBack : RosterAction
    data object OnDismissError : RosterAction
    data object OnDismissUserMessage : RosterAction
    /** Navigation only: opens the Upload CSV screen. Handled by the screen. */
    data object OnUploadCsv : RosterAction
    /** A message from another screen, e.g. the CSV import's "Imported 12 athletes". */
    data class OnShowUserMessage(val message: String) : RosterAction
    /** The banner's Hide: turns Show sample data off. */
    data object OnHideSampleData : RosterAction
    data object OnDismissSampleBanner : RosterAction
}

@HiltViewModel
class RosterViewModel @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val registerAthlete: RegisterAthleteUseCase,
    private val updateAthlete: UpdateAthleteUseCase,
    private val createGroup: CreateGroupUseCase,
    private val deleteGroupUseCase: DeleteGroupUseCase,
    private val manageRoster: ManageRosterUseCase,
    private val countAthleteResults: CountAthleteResultsUseCase,
    private val sampleDataPreferences: SampleDataPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(RosterUiState())
    val uiState: StateFlow<RosterUiState> = _uiState.asStateFlow()

    // One live collector per group and per athlete. Each is a Room Flow and re-emits on its
    // own, so a list emission only has to start collectors for new ids and stop the ones for
    // removed ids. Launching for every id on every emission stacked a fresh set of permanent
    // collectors on each roster edit.
    private val groupMemberJobs = mutableMapOf<String, Job>()
    private val athleteGroupJobs = mutableMapOf<String, Job>()

    init {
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
        viewModelScope.launch {
            peopleRepository.getAllGroups()
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message, isLoading = false) } }
                .collect { groups ->
                    val ids = groups.mapTo(mutableSetOf()) { it.id }
                    _uiState.update { current ->
                        // A group hidden with the sample data mustn't stay selected or expanded.
                        val selected = current.selectedGroup?.takeIf { it.id in ids } ?: groups.firstOrNull()
                        current.copy(
                            groups = groups,
                            selectedGroup = selected,
                            expandedGroupIds = current.expandedGroupIds.filterTo(mutableSetOf()) { it in ids },
                            groupMembers = current.groupMembers.filterKeys { it in ids },
                            // Nor filter by: a deleted or hidden group would match nobody, invisibly.
                            athleteFilters = current.athleteFilters.copy(
                                groupIds = current.athleteFilters.groupIds.filterTo(mutableSetOf()) { it in ids }
                            ),
                            filterDraft = current.filterDraft?.let { draft ->
                                draft.copy(groupIds = draft.groupIds.filterTo(mutableSetOf()) { it in ids })
                            },
                            isLoading = false
                        )
                    }
                    syncJobs(groupMemberJobs, ids, ::loadGroupMembers)
                }
        }
        viewModelScope.launch {
            peopleRepository.getAllIndividuals()
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message) } }
                .collect { athletes ->
                    val ids = athletes.mapTo(mutableSetOf()) { it.id }
                    _uiState.update {
                        it.copy(
                            allAthletes = athletes,
                            athleteGroups = it.athleteGroups.filterKeys { id -> id in ids },
                            selectedAthleteIds = it.selectedAthleteIds.filterTo(mutableSetOf()) { id -> id in ids }
                        )
                    }
                    syncJobs(athleteGroupJobs, ids, ::loadAthleteGroups)
                }
        }
    }

    private fun syncJobs(jobs: MutableMap<String, Job>, ids: Set<String>, start: (String) -> Job) {
        (jobs.keys - ids).forEach { jobs.remove(it)?.cancel() }
        (ids - jobs.keys).forEach { jobs[it] = start(it) }
    }

    private fun loadGroupMembers(groupId: String): Job {
        return viewModelScope.launch {
            manageRoster.getStudentsInGroup(groupId)
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message) } }
                .collect { members ->
                    _uiState.update { current ->
                        val newMap = current.groupMembers.toMutableMap()
                        newMap[groupId] = members
                        current.copy(groupMembers = newMap)
                    }
                }
        }
    }

    private fun loadAthleteGroups(athleteId: String): Job {
        return viewModelScope.launch {
            peopleRepository.getGroupsForIndividual(athleteId)
                .catch { e -> _uiState.update { it.copy(errorMessage = e.message) } }
                .collect { groups ->
                    _uiState.update { current ->
                        val newMap = current.athleteGroups.toMutableMap()
                        newMap[athleteId] = groups
                        current.copy(athleteGroups = newMap)
                    }
                }
        }
    }

    fun onAction(action: RosterAction) {
        when (action) {
            is RosterAction.OnTabSelected -> _uiState.update { it.copy(currentTab = action.tab) }
            is RosterAction.OnAthleteSearchQueryChanged -> _uiState.update { it.copy(athleteSearchQuery = action.query) }
            is RosterAction.OnGroupSearchQueryChanged -> _uiState.update { it.copy(groupSearchQuery = action.query) }
            is RosterAction.OnOpenFilterSheet -> _uiState.update { it.copy(filterDraft = it.athleteFilters) }
            is RosterAction.OnDismissFilterSheet -> _uiState.update { it.copy(filterDraft = null) }
            is RosterAction.OnFilterDraftChanged -> _uiState.update {
                if (it.filterDraft == null) it else it.copy(filterDraft = action.draft)
            }
            is RosterAction.OnApplyFilterDraft -> _uiState.update {
                it.copy(athleteFilters = it.filterDraft ?: it.athleteFilters, filterDraft = null)
            }
            is RosterAction.OnClearFilters -> _uiState.update {
                it.copy(athleteFilters = it.athleteFilters.withoutFilters())
            }
            is RosterAction.OnRemoveSexFilter -> updateFilters { it.copy(sexes = it.sexes - action.sex) }
            is RosterAction.OnRemoveAgeBracketFilter ->
                updateFilters { it.copy(ageBrackets = it.ageBrackets - action.bracket) }
            is RosterAction.OnRemoveGroupFilter -> updateFilters { it.copy(groupIds = it.groupIds - action.groupId) }
            is RosterAction.OnToggleAthleteSelection -> toggleAthleteSelection(action.id)
            is RosterAction.OnClearAthleteSelection -> _uiState.update { it.copy(selectedAthleteIds = emptySet()) }
            is RosterAction.OnToggleGroupExpansion -> toggleGroupExpansion(action.id)
            is RosterAction.OnDeleteAthlete ->
                if (DemoDataIds.isSampleAthlete(action.id)) showReadOnly() else requestDeleteAthlete(action.id)
            is RosterAction.OnConfirmDeleteAthlete -> deleteAthlete(action.id)
            is RosterAction.OnDismissDeleteConfirmation -> _uiState.update {
                it.copy(showDeleteAthleteConfirmation = null, deleteAthleteResultCount = null)
            }
            
            is RosterAction.OnShowAddGroupDialog -> _uiState.update { it.copy(showAddGroupDialog = true) }
            is RosterAction.OnDismissAddGroupDialog -> _uiState.update { it.copy(showAddGroupDialog = false) }
            is RosterAction.OnCreateGroup -> addGroup(action.name, action.location, action.cycle)
            is RosterAction.OnDeleteGroup ->
                if (DemoDataIds.isSampleGroup(action.group.id)) showReadOnly()
                else _uiState.update { it.copy(showDeleteGroupConfirmation = action.group) }
            is RosterAction.OnConfirmDeleteGroup -> deleteGroup(action.group)
            is RosterAction.OnDismissDeleteGroupConfirmation -> _uiState.update { it.copy(showDeleteGroupConfirmation = null) }
            is RosterAction.OnShowRegisterAthleteDialog -> _uiState.update { it.copy(showRegisterAthleteDialog = true) }
            is RosterAction.OnDismissRegisterAthleteDialog -> _uiState.update { it.copy(showRegisterAthleteDialog = false) }
            is RosterAction.OnRegisterAthlete -> registerNewAthlete(action)
            is RosterAction.OnEditAthlete ->
                if (DemoDataIds.isSampleAthlete(action.id)) showReadOnly() else requestEditAthlete(action.id)
            is RosterAction.OnDismissEditAthlete -> _uiState.update {
                it.copy(editingAthlete = null, editAthleteResultCount = null, editRegradePending = false)
            }
            is RosterAction.OnSaveAthleteEdits -> saveAthleteEdits(action)
            is RosterAction.OnShowAddToGroupDialog ->
                // Sample athletes can't join any group, so a selection with one in it goes nowhere.
                if (_uiState.value.selectedAthleteIds.any(DemoDataIds::isSampleAthlete)) showReadOnly()
                else _uiState.update { it.copy(showAddToGroupDialog = true) }
            is RosterAction.OnDismissAddToGroupDialog -> _uiState.update { it.copy(showAddToGroupDialog = false) }
            is RosterAction.OnShowManageMembersDialog ->
                if (DemoDataIds.isSampleGroup(action.groupId)) showReadOnly()
                else _uiState.update { it.copy(showManageMembersDialog = action.groupId) }
            is RosterAction.OnDismissManageMembersDialog -> _uiState.update { it.copy(showManageMembersDialog = null) }
            is RosterAction.OnAddAthleteToGroup -> addAthleteToGroup(action.groupId, action.individualId)
            is RosterAction.OnAddSelectedToGroup -> addSelectedToGroup(action.groupId)
            is RosterAction.OnRemoveAthleteFromGroup ->
                if (DemoDataIds.isLockedMembershipRemoval(action.groupId, action.individualId)) showReadOnly()
                else _uiState.update { it.copy(showRemoveMemberConfirmation = action.groupId to action.individualId) }
            is RosterAction.OnConfirmRemoveMember -> removeAthleteFromGroup(action.groupId, action.individualId)
            is RosterAction.OnDismissRemoveMemberConfirmation -> _uiState.update { it.copy(showRemoveMemberConfirmation = null) }
            
            is RosterAction.OnDismissError -> _uiState.update { it.copy(errorMessage = null) }
            is RosterAction.OnDismissUserMessage -> _uiState.update { it.copy(userMessage = null) }
            is RosterAction.OnShowUserMessage -> _uiState.update { it.copy(userMessage = action.message) }
            is RosterAction.OnHideSampleData -> viewModelScope.launch { sampleDataPreferences.setShowSampleData(false) }
            is RosterAction.OnDismissSampleBanner ->
                viewModelScope.launch { sampleDataPreferences.setSampleDataBannerDismissed(true) }
            is RosterAction.OnUploadCsv -> Unit
            is RosterAction.OnOpenGroup -> Unit
            // Navigation actions handled by the screen composable
            is RosterAction.OnNavigateToAthleteReport -> Unit
            is RosterAction.OnNavigateBack -> Unit
        }
    }

    private fun updateFilters(change: (AthleteFilters) -> AthleteFilters) {
        _uiState.update { it.copy(athleteFilters = change(it.athleteFilters)) }
    }

    private fun showReadOnly() {
        _uiState.update { it.copy(userMessage = DemoDataIds.READ_ONLY_MESSAGE) }
    }

    /** Runs a roster write, turning a sample-data refusal into the read-only message. */
    private suspend fun guarded(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: SampleDataLockedException) {
        _uiState.update { it.copy(userMessage = e.message) }
        false
    }

    private fun toggleAthleteSelection(id: String) {
        _uiState.update { current ->
            val newSelected = if (current.selectedAthleteIds.contains(id)) {
                current.selectedAthleteIds - id
            } else {
                current.selectedAthleteIds + id
            }
            current.copy(selectedAthleteIds = newSelected)
        }
    }

    private fun toggleGroupExpansion(id: String) {
        _uiState.update { current ->
            val newExpanded = if (current.expandedGroupIds.contains(id)) {
                current.expandedGroupIds - id
            } else {
                current.expandedGroupIds + id
            }
            current.copy(expandedGroupIds = newExpanded)
        }
    }

    private fun addGroup(name: String, location: String?, cycle: String?) {
        viewModelScope.launch {
            createGroup(name, location, cycle)
                .onFailure { e -> _uiState.update { it.copy(errorMessage = e.message) } }
            _uiState.update { it.copy(showAddGroupDialog = false) }
        }
    }

    private fun registerNewAthlete(action: RosterAction.OnRegisterAthlete) {
        viewModelScope.launch {
            registerAthlete(
                firstName = action.firstName,
                lastName = action.lastName,
                dateOfBirth = action.dateOfBirth,
                sex = action.sex,
                email = action.email,
                medicalAlert = action.medicalAlert
            ).onFailure { e -> _uiState.update { it.copy(errorMessage = e.message) } }
            _uiState.update { it.copy(showRegisterAthleteDialog = false) }
        }
    }

    private fun requestEditAthlete(id: String) {
        val athlete = _uiState.value.allAthletes.find { it.id == id } ?: return
        viewModelScope.launch {
            // Counted up front so the sheet can say how many results a DOB/sex fix will re-grade.
            val count = runCatching { countAthleteResults(id) }.getOrNull()
            _uiState.update {
                it.copy(editingAthlete = athlete, editAthleteResultCount = count, editRegradePending = false)
            }
        }
    }

    private fun saveAthleteEdits(action: RosterAction.OnSaveAthleteEdits) {
        viewModelScope.launch {
            updateAthlete(
                id = action.id,
                firstName = action.firstName,
                lastName = action.lastName,
                dateOfBirth = action.dateOfBirth,
                sex = action.sex,
                email = action.email,
                medicalAlert = action.medicalAlert,
                forceRegrade = _uiState.value.editRegradePending
            ).onSuccess { outcome ->
                val regraded = if (outcome.regradedResults > 0) {
                    " · ${countOf(outcome.regradedResults, "result")} re-graded"
                } else ""
                _uiState.update {
                    it.copy(
                        editingAthlete = null,
                        editAthleteResultCount = null,
                        editRegradePending = false,
                        userMessage = "${outcome.athlete.fullName} updated$regraded"
                    )
                }
            }.onFailure { e ->
                // The sheet stays open. After a re-grade failure the details are already saved,
                // so the next save must force the re-grade rather than see "nothing changed".
                _uiState.update {
                    it.copy(
                        errorMessage = e.message ?: "Couldn't save the athlete's details",
                        editRegradePending = it.editRegradePending || e is RegradeFailedException
                    )
                }
            }
        }
    }

    private fun addAthleteToGroup(groupId: String, individualId: String) {
        viewModelScope.launch {
            guarded { manageRoster.addStudentToGroup(groupId, individualId) }
        }
    }

    private fun addSelectedToGroup(groupId: String) {
        val selectedIds = _uiState.value.selectedAthleteIds
        viewModelScope.launch {
            // Checked as a whole before writing, so a refused pick doesn't leave half the selection added.
            val allowed = selectedIds.none { DemoDataIds.isMixedRosterChange(groupId, it) }
            if (allowed) {
                guarded { selectedIds.forEach { athleteId -> manageRoster.addStudentToGroup(groupId, athleteId) } }
                _uiState.update { it.copy(selectedAthleteIds = emptySet(), showAddToGroupDialog = false) }
            } else {
                _uiState.update { it.copy(showAddToGroupDialog = false, userMessage = DemoDataIds.READ_ONLY_MESSAGE) }
            }
        }
    }

    private fun removeAthleteFromGroup(groupId: String, individualId: String) {
        viewModelScope.launch {
            guarded { manageRoster.removeStudentFromGroup(groupId, individualId) }
            _uiState.update { it.copy(showRemoveMemberConfirmation = null) }
        }
    }

    private fun requestDeleteAthlete(id: String) {
        viewModelScope.launch {
            // Counted before the dialog opens so its copy can say what else goes with the athlete.
            val count = runCatching { countAthleteResults(id) }.getOrNull()
            _uiState.update { it.copy(showDeleteAthleteConfirmation = id, deleteAthleteResultCount = count) }
        }
    }

    private fun deleteAthlete(id: String) {
        // Note: Repository needs a deleteIndividual method if we want to fully remove them.
        // IndividualEntity has isActive and isDeleted flags.
        viewModelScope.launch {
            val athlete = _uiState.value.allAthletes.find { it.id == id }
            if (athlete != null) {
                guarded { peopleRepository.deleteIndividual(athlete) }
            }
            _uiState.update { it.copy(showDeleteAthleteConfirmation = null, deleteAthleteResultCount = null) }
        }
    }

    private fun deleteGroup(group: Group) {
        viewModelScope.launch {
            deleteGroupUseCase(group)
                .onSuccess {
                    _uiState.update { current ->
                        current.copy(
                            showDeleteGroupConfirmation = null,
                            expandedGroupIds = current.expandedGroupIds - group.id,
                            selectedGroup = if (current.selectedGroup?.id == group.id) null else current.selectedGroup,
                            userMessage = "${group.name} deleted"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { current ->
                        current.copy(
                            showDeleteGroupConfirmation = null,
                            errorMessage = error.message ?: "Failed to delete group"
                        )
                    }
                }
        }
    }
}
