package com.vamshi.field.domain.repository

import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual

import kotlinx.coroutines.flow.Flow

interface PeopleRepository {

    // --- Individuals ---
    fun getAllIndividuals(): Flow<List<Individual>>

    fun getIndividualFlow(id: String): Flow<Individual?>

    fun searchIndividuals(query: String): Flow<List<Individual>>

    suspend fun getIndividualById(id: String): Individual?

    suspend fun insertIndividual(individual: Individual)

    /** Inserts all of [individuals] in one transaction: either every athlete is saved or none is. */
    suspend fun insertIndividuals(individuals: List<Individual>)

    /**
     * Updates an existing athlete in place. Never deletes the row, so their results and group
     * memberships stay. Throws [IllegalArgumentException] if no athlete has this id.
     */
    suspend fun updateIndividual(individual: Individual)

    suspend fun deleteIndividual(individual: Individual)

    // --- Groups ---
    fun getAllGroups(): Flow<List<Group>>

    fun getGroupFlow(id: String): Flow<Group?>

    suspend fun getGroupById(id: String): Group?

    suspend fun insertGroup(group: Group)

    suspend fun deleteGroup(group: Group)

    // --- Rostering (The "Junction" Logic) ---
    // Note: In the domain layer, we prefer to talk about "adding a student to a Group"
    // rather than "inserting a cross-ref entity."

    fun getIndividualsInGroup(groupId: String): Flow<List<Individual>>

    fun getGroupsForIndividual(individualId: String): Flow<List<Group>>

    suspend fun addMemberToGroup(groupId: String, individualId: String)

    suspend fun removeMemberFromGroup(groupId: String, individualId: String)
    fun getIndividualsByIds(ids: List<String>): Flow<List<Individual>>
    fun getGroupAthleteCounts(): Flow<Map<String, Int>>
}
