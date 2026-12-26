package com.vamshi.field.data.repository

import com.vamshi.field.data.local.daos.people.PeopleDao
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.mapper.people.toDomain
import com.vamshi.field.data.mapper.people.toEntity
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class PeopleRepositoryImpl @Inject constructor(
    private val dao: PeopleDao
) : PeopleRepository {

    // --- INDIVIDUALS ---
    override fun getAllIndividuals(): Flow<List<Individual>> {
        return dao.getAllIndividuals().map { list -> list.map { it.toDomain() } }
    }

    override fun getIndividualFlow(id: String): Flow<Individual?> {
        return dao.getIndividualByIdFlow(id).map { it?.toDomain() }
    }

    override fun searchIndividuals(query: String): Flow<List<Individual>> {
        return dao.searchIndividuals(query).map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getIndividualById(id: String): Individual? {
        return dao.getIndividualById(id)?.toDomain()
    }

    override suspend fun insertIndividual(individual: Individual) {
        dao.insertIndividual(individual.toEntity())
    }

    override suspend fun insertIndividuals(individuals: List<Individual>) {
        if (individuals.isEmpty()) return
        dao.insertIndividuals(individuals.map { it.toEntity() })
    }

    override suspend fun updateIndividual(individual: Individual) {
        val existing = dao.getIndividualById(individual.id)
            ?: throw IllegalArgumentException("Athlete not found")
        // The domain model doesn't carry createdAt or isDeleted; toEntity() would stamp
        // createdAt = now and revive a soft-deleted row, so both come from the stored row.
        dao.updateIndividual(
            individual.toEntity(createdAt = existing.createdAt).copy(isDeleted = existing.isDeleted)
        )
    }

    override suspend fun deleteIndividual(individual: Individual) {
        dao.deleteIndividual(individual.toEntity())
    }

    // --- GROUPS ---
    override fun getAllGroups(): Flow<List<Group>> {
        return dao.getAllGroups().map { list -> list.map { it.toDomain() } }
    }

    override fun getGroupFlow(id: String): Flow<Group?> {
        return dao.getGroupByIdFlow(id).map { it?.toDomain() }
    }

    override suspend fun getGroupById(id: String): Group? {
        return dao.getGroupById(id)?.toDomain()
    }

    override suspend fun insertGroup(group: Group) {
        dao.insertGroup(group.toEntity())
    }

    override suspend fun deleteGroup(group: Group) {
        dao.deleteGroup(group.toEntity())
    }

    // --- ROSTERING ---
    override fun getIndividualsInGroup(groupId: String): Flow<List<Individual>> {
        return dao.getIndividualsInGroup(groupId).map { list -> list.map { it.toDomain() } }
    }

    override fun getGroupsForIndividual(individualId: String): Flow<List<Group>> {
        return dao.getGroupsForIndividual(individualId).map { list -> list.map { it.toDomain() } }
    }

    override suspend fun addMemberToGroup(groupId: String, individualId: String) {
        val crossRef = GroupMemberCrossRef(groupId = groupId, individualId = individualId)
        dao.addMemberToGroup(crossRef)
    }

    override suspend fun removeMemberFromGroup(groupId: String, individualId: String) {
        val crossRef = GroupMemberCrossRef(groupId = groupId, individualId = individualId)
        dao.removeMemberFromGroup(crossRef)
    }

    override fun getIndividualsByIds(ids: List<String>): Flow<List<Individual>> {
        return dao.getIndividualsByIds(ids).map { list -> list.map { it.toDomain() } }
    }
    
    override fun getGroupAthleteCounts(): Flow<Map<String, Int>> {
        return dao.getGroupAthleteCounts()
    }
}
