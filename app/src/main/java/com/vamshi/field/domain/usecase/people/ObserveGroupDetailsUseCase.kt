package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/** A group with its members, plus the whole roster to add from. */
data class GroupDetails(
    val group: Group,
    /** Ordered by last name, as the roster query returns them. */
    val members: List<Individual>,
    val roster: List<Individual>,
)

/** Streams one group for its details screen; null once the group is deleted. */
class ObserveGroupDetailsUseCase @Inject constructor(
    private val repository: PeopleRepository,
) {
    operator fun invoke(groupId: String): Flow<GroupDetails?> = combine(
        repository.getGroupFlow(groupId),
        repository.getIndividualsInGroup(groupId),
        repository.getAllIndividuals(),
    ) { group, members, roster ->
        group?.let { GroupDetails(it, members, roster) }
    }
}
