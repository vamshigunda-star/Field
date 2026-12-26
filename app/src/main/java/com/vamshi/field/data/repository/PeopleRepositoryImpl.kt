package com.vamshi.field.data.repository

import com.vamshi.field.data.local.daos.people.PeopleDao
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.mapper.people.toDomain
import com.vamshi.field.data.mapper.people.toEntity
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.GroupMembership
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.SampleDataPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * List streams drop the preloaded sample rows while sample data is hidden
 * ([SampleDataPreferences.effectiveShowSampleData]); lookups by id never do, so a screen already
 * open on a sample record keeps working. Writes refuse to change sample data
 * ([SampleDataLockedException]); `SeedDataManager` and restore write through their DAOs instead.
 */
class PeopleRepositoryImpl @Inject constructor(
    private val dao: PeopleDao,
    private val sampleData: SampleDataPreferences
) : PeopleRepository {

    private fun <T> Flow<List<T>>.hidingSamples(isSample: (T) -> Boolean): Flow<List<T>> =
        combine(sampleData.effectiveShowSampleData) { list, show ->
            if (show) list else list.filterNot(isSample)
        }

    private fun Flow<List<Individual>>.hidingSampleAthletes() =
        hidingSamples<Individual> { DemoDataIds.isSampleAthlete(it.id) }

    private fun Flow<List<Group>>.hidingSampleGroups() =
        hidingSamples<Group> { DemoDataIds.isSampleGroup(it.id) }

    // --- INDIVIDUALS ---
    override fun getAllIndividuals(): Flow<List<Individual>> {
        return dao.getAllIndividuals().map { list -> list.map { it.toDomain() } }.hidingSampleAthletes()
    }

    override fun getIndividualFlow(id: String): Flow<Individual?> {
        return dao.getIndividualByIdFlow(id).map { it?.toDomain() }
    }

    override fun searchIndividuals(query: String): Flow<List<Individual>> {
        return dao.searchIndividuals(query).map { list -> list.map { it.toDomain() } }.hidingSampleAthletes()
    }

    override suspend fun getIndividualById(id: String): Individual? {
        return dao.getIndividualById(id)?.toDomain()
    }

    override suspend fun insertIndividual(individual: Individual) {
        if (DemoDataIds.isSampleAthlete(individual.id)) throw SampleDataLockedException()
        dao.insertIndividual(individual.toEntity())
    }

    override suspend fun insertIndividuals(individuals: List<Individual>) {
        if (individuals.isEmpty()) return
        if (individuals.any { DemoDataIds.isSampleAthlete(it.id) }) throw SampleDataLockedException()
        dao.insertIndividuals(individuals.map { it.toEntity() })
    }

    override suspend fun importRoster(
        groups: List<Group>,
        individuals: List<Individual>,
        memberships: List<GroupMembership>,
    ) {
        if (groups.any { DemoDataIds.isSampleGroup(it.id) } ||
            individuals.any { DemoDataIds.isSampleAthlete(it.id) } ||
            memberships.any { DemoDataIds.isMixedRosterChange(it.groupId, it.individualId) }
        ) throw SampleDataLockedException()
        dao.importRoster(
            groups = groups.map { it.toEntity() },
            individuals = individuals.map { it.toEntity() },
            memberships = memberships.map { GroupMemberCrossRef(groupId = it.groupId, individualId = it.individualId) },
        )
    }

    override suspend fun updateIndividual(individual: Individual) {
        if (DemoDataIds.isSampleAthlete(individual.id)) throw SampleDataLockedException()
        val existing = dao.getIndividualById(individual.id)
            ?: throw IllegalArgumentException("Athlete not found")
        // The domain model doesn't carry createdAt or isDeleted; toEntity() would stamp
        // createdAt = now and revive a soft-deleted row, so both come from the stored row.
        dao.updateIndividual(
            individual.toEntity(createdAt = existing.createdAt).copy(isDeleted = existing.isDeleted)
        )
    }

    override suspend fun deleteIndividual(individual: Individual) {
        if (DemoDataIds.isSampleAthlete(individual.id)) throw SampleDataLockedException()
        dao.deleteIndividual(individual.toEntity())
    }

    // --- GROUPS ---
    override fun getAllGroups(): Flow<List<Group>> {
        return dao.getAllGroups().map { list -> list.map { it.toDomain() } }.hidingSampleGroups()
    }

    override fun getGroupFlow(id: String): Flow<Group?> {
        return dao.getGroupByIdFlow(id).map { it?.toDomain() }
    }

    override suspend fun getGroupById(id: String): Group? {
        return dao.getGroupById(id)?.toDomain()
    }

    override suspend fun insertGroup(group: Group) {
        if (DemoDataIds.isSampleGroup(group.id)) throw SampleDataLockedException()
        dao.insertGroup(group.toEntity())
    }

    override suspend fun deleteGroup(group: Group) {
        if (DemoDataIds.isSampleGroup(group.id)) throw SampleDataLockedException()
        dao.deleteGroup(group.toEntity())
    }

    // --- ROSTERING ---
    override fun getIndividualsInGroup(groupId: String): Flow<List<Individual>> {
        return dao.getIndividualsInGroup(groupId).map { list -> list.map { it.toDomain() } }
            .hidingSamples { DemoDataIds.isSampleGroup(groupId) || DemoDataIds.isSampleAthlete(it.id) }
    }

    override fun getGroupsForIndividual(individualId: String): Flow<List<Group>> {
        return dao.getGroupsForIndividual(individualId).map { list -> list.map { it.toDomain() } }
            .hidingSamples { DemoDataIds.isSampleAthlete(individualId) || DemoDataIds.isSampleGroup(it.id) }
    }

    override suspend fun addMemberToGroup(groupId: String, individualId: String) {
        if (DemoDataIds.isMixedRosterChange(groupId, individualId)) throw SampleDataLockedException()
        val crossRef = GroupMemberCrossRef(groupId = groupId, individualId = individualId)
        dao.addMemberToGroup(crossRef)
    }

    override suspend fun removeMemberFromGroup(groupId: String, individualId: String) {
        if (DemoDataIds.isLockedMembershipRemoval(groupId, individualId)) throw SampleDataLockedException()
        val crossRef = GroupMemberCrossRef(groupId = groupId, individualId = individualId)
        dao.removeMemberFromGroup(crossRef)
    }

    override fun getIndividualsByIds(ids: List<String>): Flow<List<Individual>> {
        return dao.getIndividualsByIds(ids).map { list -> list.map { it.toDomain() } }
    }
    
    override fun getGroupAthleteCounts(): Flow<Map<String, Int>> {
        return dao.getGroupAthleteCounts().combine(sampleData.effectiveShowSampleData) { counts, show ->
            if (show) counts else counts.filterKeys { !DemoDataIds.isSampleGroup(it) }
        }
    }
}
