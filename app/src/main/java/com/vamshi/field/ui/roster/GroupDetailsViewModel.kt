package com.vamshi.field.ui.roster

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.usecase.people.DeleteGroupUseCase
import com.vamshi.field.domain.usecase.people.GroupDetails
import com.vamshi.field.domain.usecase.people.ManageRosterUseCase
import com.vamshi.field.domain.usecase.people.ObserveGroupDetailsUseCase
import com.vamshi.field.ui.util.countOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class GroupMemberItem(
    val id: String,
    val name: String,
    val initials: String,
    val detail: String,
    val hasMedicalAlert: Boolean,
    /** False for a sample athlete in a sample group, whose membership is fixed. */
    val canRemove: Boolean,
)

data class GroupDetailsUiState(
    val groupName: String = "",
    /** Location and cycle/term, joined; empty when neither is set. */
    val subtitle: String = "",
    val memberCountLabel: String = "",
    val medicalAlertLabel: String? = null,
    val isSample: Boolean = false,
    val memberQuery: String = "",
    /** [members] narrowed by [memberQuery]; what the list shows. */
    val visibleMembers: List<GroupMemberItem> = emptyList(),
    val hasMembers: Boolean = false,
    /** Whole roster for the Add athletes sheet, and who's already in the group. */
    val roster: List<Individual> = emptyList(),
    val memberIds: Set<String> = emptySet(),
    val showAddMembersSheet: Boolean = false,
    val pendingRemoval: GroupMemberItem? = null,
    val showDeleteConfirmation: Boolean = false,
    /** Set when the group is gone (deleted here or elsewhere); the screen navigates back. */
    val isGone: Boolean = false,
    val userMessage: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

sealed interface GroupDetailsAction {
    data class OnMemberQueryChanged(val query: String) : GroupDetailsAction
    data object OnShowAddMembers : GroupDetailsAction
    data object OnDismissAddMembers : GroupDetailsAction
    data class OnAddMember(val athleteId: String) : GroupDetailsAction
    data class OnRequestRemoveMember(val athleteId: String) : GroupDetailsAction
    data object OnConfirmRemoveMember : GroupDetailsAction
    data object OnDismissRemoveMember : GroupDetailsAction
    data object OnRequestDeleteGroup : GroupDetailsAction
    data object OnConfirmDeleteGroup : GroupDetailsAction
    data object OnDismissDeleteGroup : GroupDetailsAction
    data class OnShowUserMessage(val message: String) : GroupDetailsAction
    data object OnDismissUserMessage : GroupDetailsAction
    data object OnDismissError : GroupDetailsAction

    // Nav-only: handled by the screen, ignored by the ViewModel.
    data object OnNavigateBack : GroupDetailsAction
    data object OnUploadCsv : GroupDetailsAction
    data object OnStartTesting : GroupDetailsAction
    data object OnViewReport : GroupDetailsAction
    data class OnOpenAthlete(val athleteId: String) : GroupDetailsAction
}

/** Group Details: one group's roster, opened by tapping a group on the Roster's Groups tab. */
@HiltViewModel
class GroupDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeGroupDetails: ObserveGroupDetailsUseCase,
    private val manageRoster: ManageRosterUseCase,
    private val deleteGroup: DeleteGroupUseCase,
) : ViewModel() {

    val groupId: String = savedStateHandle["groupId"] ?: ""

    private val _uiState = MutableStateFlow(GroupDetailsUiState())
    val uiState: StateFlow<GroupDetailsUiState> = _uiState.asStateFlow()

    private var group: Group? = null
    private var members: List<GroupMemberItem> = emptyList()

    init {
        viewModelScope.launch {
            observeGroupDetails(groupId)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Couldn't load the group") } }
                .collect { details ->
                    if (details == null) {
                        _uiState.update { it.copy(isLoading = false, isGone = true) }
                    } else {
                        show(details)
                    }
                }
        }
    }

    fun onAction(action: GroupDetailsAction) {
        when (action) {
            is GroupDetailsAction.OnMemberQueryChanged -> _uiState.update {
                it.copy(memberQuery = action.query, visibleMembers = filter(members, action.query))
            }
            GroupDetailsAction.OnShowAddMembers -> _uiState.update {
                if (it.isSample) it.copy(userMessage = DemoDataIds.READ_ONLY_MESSAGE) else it.copy(showAddMembersSheet = true)
            }
            GroupDetailsAction.OnDismissAddMembers -> _uiState.update { it.copy(showAddMembersSheet = false) }
            is GroupDetailsAction.OnAddMember -> guarded { manageRoster.addStudentToGroup(groupId, action.athleteId) }
            is GroupDetailsAction.OnRequestRemoveMember -> _uiState.update { state ->
                state.copy(pendingRemoval = members.firstOrNull { it.id == action.athleteId && it.canRemove })
            }
            GroupDetailsAction.OnConfirmRemoveMember -> {
                val member = _uiState.value.pendingRemoval ?: return
                _uiState.update { it.copy(pendingRemoval = null) }
                guarded { manageRoster.removeStudentFromGroup(groupId, member.id) }
            }
            GroupDetailsAction.OnDismissRemoveMember -> _uiState.update { it.copy(pendingRemoval = null) }
            GroupDetailsAction.OnRequestDeleteGroup -> _uiState.update {
                if (it.isSample) it.copy(userMessage = DemoDataIds.READ_ONLY_MESSAGE) else it.copy(showDeleteConfirmation = true)
            }
            GroupDetailsAction.OnConfirmDeleteGroup -> confirmDelete()
            GroupDetailsAction.OnDismissDeleteGroup -> _uiState.update { it.copy(showDeleteConfirmation = false) }
            is GroupDetailsAction.OnShowUserMessage -> _uiState.update { it.copy(userMessage = action.message) }
            GroupDetailsAction.OnDismissUserMessage -> _uiState.update { it.copy(userMessage = null) }
            GroupDetailsAction.OnDismissError -> _uiState.update { it.copy(errorMessage = null) }
            GroupDetailsAction.OnNavigateBack,
            GroupDetailsAction.OnUploadCsv,
            GroupDetailsAction.OnStartTesting,
            GroupDetailsAction.OnViewReport,
            is GroupDetailsAction.OnOpenAthlete -> Unit
        }
    }

    private fun show(details: GroupDetails) {
        group = details.group
        val isSample = DemoDataIds.isSampleGroup(details.group.id)
        members = details.members.map { it.toItem(details.group.id) }
        val alerts = members.count { it.hasMedicalAlert }
        _uiState.update {
            it.copy(
                groupName = details.group.name,
                subtitle = listOfNotNull(details.group.location, details.group.cycle)
                    .filter { part -> part.isNotBlank() }
                    .joinToString(" · "),
                memberCountLabel = countOf(members.size, "athlete"),
                medicalAlertLabel = if (alerts > 0) countOf(alerts, "medical alert") else null,
                isSample = isSample,
                visibleMembers = filter(members, it.memberQuery),
                hasMembers = members.isNotEmpty(),
                roster = details.roster,
                memberIds = details.members.mapTo(HashSet()) { member -> member.id },
                isLoading = false,
            )
        }
    }

    private fun confirmDelete() {
        val target = group ?: return
        _uiState.update { it.copy(showDeleteConfirmation = false) }
        viewModelScope.launch {
            deleteGroup(target)
                .onSuccess { _uiState.update { it.copy(isGone = true) } }
                .onFailure { e -> _uiState.update { it.copy(errorMessage = e.message ?: "Couldn't delete the group") } }
        }
    }

    /** Runs a roster change; a refusal (sample data, a failed write) becomes a message, not a crash. */
    private fun guarded(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Couldn't change the group") }
            }
        }
    }

    private fun filter(items: List<GroupMemberItem>, query: String): List<GroupMemberItem> {
        val q = query.trim()
        return if (q.isEmpty()) items else items.filter { it.name.contains(q, ignoreCase = true) }
    }

    private fun Individual.toItem(groupId: String) = GroupMemberItem(
        id = id,
        name = fullName,
        initials = "${firstName.firstOrNull() ?: ' '}${lastName.firstOrNull() ?: ' '}".trim().uppercase(),
        detail = listOf(
            "Age $currentAge",
            when (sex) {
                BiologicalSex.MALE -> "Male"
                BiologicalSex.FEMALE -> "Female"
                BiologicalSex.UNSPECIFIED -> "Sex not given"
            },
        ).joinToString(" · "),
        hasMedicalAlert = isRestricted || !medicalAlert.isNullOrBlank(),
        canRemove = !DemoDataIds.isLockedMembershipRemoval(groupId, id),
    )
}
