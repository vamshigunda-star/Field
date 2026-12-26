package com.vamshi.field.data.local.daos.people

import androidx.room3.*
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PeopleDao {

    // --- INDIVIDUALS ---

    // ABORT, never REPLACE. SQLite resolves a REPLACE conflict by deleting the existing row,
    // and that delete fires ON DELETE CASCADE on group_members and test_results — re-saving an
    // athlete this way silently erased every result they had. Edits go through updateIndividual.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertIndividual(individual: IndividualEntity)

    /**
     * Bulk CSV import. A list @Insert runs in one transaction, so if any row conflicts the whole
     * batch rolls back: a half-imported roster is never left behind. ABORT for the same reason
     * as [insertIndividual].
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertIndividuals(individuals: List<IndividualEntity>)

    /** In-place UPDATE: no delete, so no cascade. Returns rows changed (0 = no such athlete). */
    @Update
    suspend fun updateIndividual(individual: IndividualEntity): Int

    @Delete
    suspend fun deleteIndividual(individual: IndividualEntity)

    @Query("SELECT * FROM individuals WHERE id = :id LIMIT 1")
    suspend fun getIndividualById(id: String): IndividualEntity?

    @Query("SELECT * FROM individuals WHERE id = :id LIMIT 1")
    fun getIndividualByIdFlow(id: String): Flow<IndividualEntity?>

    @Query("SELECT * FROM individuals WHERE isDeleted = 0 ORDER BY firstName ASC")
    fun getAllIndividuals(): Flow<List<IndividualEntity>>

    @Query("SELECT * FROM individuals WHERE id IN (:ids) AND isDeleted = 0")
    fun getIndividualsByIds(ids: List<String>): Flow<List<IndividualEntity>>

    // Feature: Search Bar (Finds students by name)
    @Query("""
        SELECT * FROM individuals 
        WHERE (firstName LIKE '%' || :query || '%' OR lastName LIKE '%' || :query || '%') 
        AND isDeleted = 0 
        ORDER BY firstName ASC
    """)
    fun searchIndividuals(query: String): Flow<List<IndividualEntity>>

    // --- GROUPS ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: GroupEntity)

    @Delete
    suspend fun deleteGroup(group: GroupEntity)

    @Query("SELECT * FROM `groups` WHERE isDeleted = 0 ORDER BY name ASC")
    fun getAllGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM `groups` WHERE id = :id LIMIT 1")
    suspend fun getGroupById(id: String): GroupEntity?

    @Query("SELECT * FROM `groups` WHERE id = :id LIMIT 1")
    fun getGroupByIdFlow(id: String): Flow<GroupEntity?>

    // --- ROSTERING (Many-to-Many Relationships) ---

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMemberToGroup(crossRef: GroupMemberCrossRef)

    /** ABORT, not [insertGroup]'s REPLACE: an import only ever creates new groups. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGroups(groups: List<GroupEntity>)

    /** IGNORE: a membership that already exists stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMembersToGroups(crossRefs: List<GroupMemberCrossRef>)

    /**
     * CSV import with groups, in one transaction. Order is load-bearing: memberships hold foreign
     * keys to both the new groups and the new athletes, so those land first. Any failure rolls the
     * whole import back — no half-created groups or ungrouped half-rosters.
     */
    @Transaction
    suspend fun importRoster(
        groups: List<GroupEntity>,
        individuals: List<IndividualEntity>,
        memberships: List<GroupMemberCrossRef>,
    ) {
        if (groups.isNotEmpty()) insertGroups(groups)
        if (individuals.isNotEmpty()) insertIndividuals(individuals)
        if (memberships.isNotEmpty()) addMembersToGroups(memberships)
    }

    @Delete
    suspend fun removeMemberFromGroup(crossRef: GroupMemberCrossRef)

    // Feature: Get all students in a specific group (e.g., "Class 9A Roster")
    @Query("""
        SELECT i.* FROM individuals AS i
        INNER JOIN group_members AS gm ON i.id = gm.individualId
        WHERE gm.groupId = :groupId AND i.isDeleted = 0
        ORDER BY i.lastName ASC
    """)
    fun getIndividualsInGroup(groupId: String): Flow<List<IndividualEntity>>

    // Feature: Get all groups a student belongs to (e.g., "John's Teams")
    @Query("""
        SELECT g.* FROM `groups` AS g
        INNER JOIN group_members AS gm ON g.id = gm.groupId
        WHERE gm.individualId = :studentId AND g.isDeleted = 0
    """)
    fun getGroupsForIndividual(studentId: String): Flow<List<GroupEntity>>

    @Query("""
        SELECT gm.groupId, COUNT(gm.individualId) as count 
        FROM group_members gm 
        INNER JOIN individuals i ON gm.individualId = i.id 
        WHERE i.isDeleted = 0 
        GROUP BY gm.groupId
    """)
    fun getGroupAthleteCounts(): Flow<Map<@MapColumn(columnName = "groupId") String, @MapColumn(columnName = "count") Int>>

    @Query("SELECT COUNT(*) FROM individuals")
    suspend fun getIndividualCount(): Int
}
