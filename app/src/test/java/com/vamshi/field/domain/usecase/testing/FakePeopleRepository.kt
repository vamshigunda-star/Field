package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.GroupMembership
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory [PeopleRepository] test double, in the same hand-written style as
 * [FakeTestingRepository].
 *
 * Membership is a real join rather than a shortcut — athletes are stored once and groups hold
 * ids — so a test that drops an athlete from a group sees the roster change everywhere the app
 * would.
 */
class FakePeopleRepository : PeopleRepository {

    private val individuals = MutableStateFlow<List<Individual>>(emptyList())
    private val groups = MutableStateFlow<List<Group>>(emptyList())

    /** groupId -> member ids, insertion-ordered. */
    private val membership = MutableStateFlow<Map<String, List<String>>>(emptyMap())

    fun givenGroupWithAthletes(group: Group, athletes: List<Individual>) {
        groups.value = groups.value.filterNot { it.id == group.id } + group
        individuals.value = individuals.value.filterNot { existing ->
            athletes.any { it.id == existing.id }
        } + athletes
        membership.value = membership.value + (group.id to athletes.map { it.id })
    }

    // --- Individuals ---

    override fun getAllIndividuals(): Flow<List<Individual>> = individuals

    override fun getIndividualFlow(id: String): Flow<Individual?> =
        individuals.map { list -> list.find { it.id == id } }

    override fun searchIndividuals(query: String): Flow<List<Individual>> =
        individuals.map { list -> list.filter { it.fullName.contains(query, ignoreCase = true) } }

    override suspend fun getIndividualById(id: String): Individual? =
        individuals.value.find { it.id == id }

    override suspend fun insertIndividual(individual: Individual) {
        individuals.value = individuals.value.filterNot { it.id == individual.id } + individual
    }

    /** Mirrors the DAO's single transaction: a clashing id rejects the whole batch. */
    override suspend fun insertIndividuals(individuals: List<Individual>) {
        val ids = individuals.map { it.id }
        require(ids.toSet().size == ids.size && ids.none { id -> this.individuals.value.any { it.id == id } }) {
            "Duplicate athlete id"
        }
        this.individuals.value = this.individuals.value + individuals
    }

    /** Mirrors the DAO's single transaction: any clash rejects groups, athletes and memberships alike. */
    override suspend fun importRoster(
        groups: List<Group>,
        individuals: List<Individual>,
        memberships: List<GroupMembership>,
    ) {
        require(groups.none { g -> this.groups.value.any { it.id == g.id } }) { "Duplicate group id" }
        val ids = individuals.map { it.id }
        require(ids.toSet().size == ids.size && ids.none { id -> this.individuals.value.any { it.id == id } }) {
            "Duplicate athlete id"
        }
        val groupIds = this.groups.value.map { it.id }.toSet() + groups.map { it.id }
        val athleteIds = this.individuals.value.map { it.id }.toSet() + ids
        require(memberships.all { it.groupId in groupIds && it.individualId in athleteIds }) { "Foreign key" }
        this.groups.value = this.groups.value + groups
        this.individuals.value = this.individuals.value + individuals
        memberships.forEach { addMemberToGroup(it.groupId, it.individualId) }
    }

    override suspend fun updateIndividual(individual: Individual) {
        require(individuals.value.any { it.id == individual.id }) { "Athlete not found" }
        individuals.value = individuals.value.map { if (it.id == individual.id) individual else it }
    }

    override suspend fun deleteIndividual(individual: Individual) {
        individuals.value = individuals.value.filterNot { it.id == individual.id }
        membership.value = membership.value.mapValues { (_, ids) -> ids - individual.id }
    }

    // --- Groups ---

    override fun getAllGroups(): Flow<List<Group>> = groups

    override fun getGroupFlow(id: String): Flow<Group?> =
        groups.map { list -> list.find { it.id == id } }

    override suspend fun getGroupById(id: String): Group? = groups.value.find { it.id == id }

    override suspend fun insertGroup(group: Group) {
        groups.value = groups.value.filterNot { it.id == group.id } + group
    }

    override suspend fun deleteGroup(group: Group) {
        groups.value = groups.value.filterNot { it.id == group.id }
        membership.value = membership.value - group.id
    }

    // --- Rostering ---

    override fun getIndividualsInGroup(groupId: String): Flow<List<Individual>> =
        membership.map { map ->
            map[groupId].orEmpty().mapNotNull { id -> individuals.value.find { it.id == id } }
        }

    override fun getGroupsForIndividual(individualId: String): Flow<List<Group>> =
        membership.map { map ->
            map.filterValues { individualId in it }.keys
                .mapNotNull { id -> groups.value.find { it.id == id } }
        }

    override suspend fun addMemberToGroup(groupId: String, individualId: String) {
        val current = membership.value[groupId].orEmpty()
        if (individualId !in current) {
            membership.value = membership.value + (groupId to current + individualId)
        }
    }

    override suspend fun removeMemberFromGroup(groupId: String, individualId: String) {
        membership.value = membership.value +
            (groupId to membership.value[groupId].orEmpty().filterNot { it == individualId })
    }

    override fun getIndividualsByIds(ids: List<String>): Flow<List<Individual>> =
        individuals.map { list -> list.filter { it.id in ids } }

    override fun getGroupAthleteCounts(): Flow<Map<String, Int>> =
        membership.map { map -> map.mapValues { (_, ids) -> ids.size } }
}
