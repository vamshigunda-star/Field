package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ManageRosterUseCase @Inject constructor(
    private val repository: PeopleRepository
) {
    /** Throws [SampleDataLockedException] if a sample group or sample athlete is involved. */
    suspend fun addStudentToGroup(groupId: String, individualId: String) {
        if (DemoDataIds.isMixedRosterChange(groupId, individualId)) throw SampleDataLockedException()
        repository.addMemberToGroup(groupId, individualId)
    }

    /** Throws [SampleDataLockedException] for a sample athlete in a sample group. */
    suspend fun removeStudentFromGroup(groupId: String, individualId: String) {
        if (DemoDataIds.isLockedMembershipRemoval(groupId, individualId)) throw SampleDataLockedException()
        repository.removeMemberFromGroup(groupId, individualId)
    }

    fun getStudentsInGroup(groupId: String): Flow<List<Individual>> {
        return repository.getIndividualsInGroup(groupId)
    }
}
