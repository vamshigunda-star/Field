package com.vamshi.field.data.local.daos.demo

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.testing.EventTestCrossRef
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity

/**
 * Writes for the preloaded sample data only (`SampleDataSeeder`). Every delete here is scoped to
 * the ids it is handed, which come from `DemoDataIds` / `SampleDataset`; nothing here can reach
 * a coach's own groups, athletes or events.
 */
@Dao
interface SampleDataDao {

    @Query("SELECT COUNT(*) FROM `groups` WHERE id IN (:ids)")
    suspend fun countGroups(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM individuals WHERE id IN (:ids)")
    suspend fun countIndividuals(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM testing_events WHERE id IN (:ids)")
    suspend fun countEvents(ids: List<String>): Int

    /**
     * Solo events (Quick / Individual Test, no group) whose results are all for [athleteIds]:
     * practice on sample athletes, which `DemoDataIds.isSampleEvent` already counts as sample.
     * An event with any other athlete's result is a coach's and is never returned.
     */
    @Query("""
        SELECT e.id FROM testing_events e
        WHERE e.groupId IS NULL
          AND EXISTS (SELECT 1 FROM test_results r WHERE r.eventId = e.id)
          AND NOT EXISTS (
              SELECT 1 FROM test_results r
              WHERE r.eventId = e.id AND r.individualId NOT IN (:athleteIds)
          )
    """)
    suspend fun soloEventsOnlyFor(athleteIds: List<String>): List<String>

    /** The shipped sample events, and any practice event a coach ran on a sample group. */
    @Query("DELETE FROM testing_events WHERE id IN (:eventIds) OR groupId IN (:groupIds)")
    suspend fun deleteEvents(eventIds: List<String>, groupIds: List<String>)

    /** Cascades to their memberships and results. */
    @Query("DELETE FROM individuals WHERE id IN (:ids)")
    suspend fun deleteIndividuals(ids: List<String>)

    @Query("DELETE FROM `groups` WHERE id IN (:ids)")
    suspend fun deleteGroups(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGroups(groups: List<GroupEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertIndividuals(individuals: List<IndividualEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMemberships(memberships: List<GroupMemberCrossRef>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvents(events: List<TestingEventEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEventTests(crossRefs: List<EventTestCrossRef>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResults(results: List<TestResultEntity>)

    /**
     * Removes one sample set. Order is load-bearing: events first, because deleting a group
     * would otherwise orphan its events (testing_events.groupId is ON DELETE SET NULL) and turn
     * them into solo events nobody can trace back to the samples.
     */
    @Transaction
    suspend fun removeSampleSet(groupIds: List<String>, athleteIds: List<String>, eventIds: List<String>) {
        val soloPractice = soloEventsOnlyFor(athleteIds)
        deleteEvents(eventIds + soloPractice, groupIds)
        deleteIndividuals(athleteIds)
        deleteGroups(groupIds)
    }

    /**
     * Replaces every sample set (current and legacy, named by the caller) with a fresh one, in one
     * transaction: a failure leaves the previous sample data exactly as it was.
     */
    @Transaction
    suspend fun replaceSampleData(
        removeGroupIds: List<String>,
        removeAthleteIds: List<String>,
        removeEventIds: List<String>,
        groups: List<GroupEntity>,
        individuals: List<IndividualEntity>,
        memberships: List<GroupMemberCrossRef>,
        events: List<TestingEventEntity>,
        eventTests: List<EventTestCrossRef>,
        results: List<TestResultEntity>,
    ) {
        removeSampleSet(removeGroupIds, removeAthleteIds, removeEventIds)
        insertGroups(groups)
        insertIndividuals(individuals)
        insertMemberships(memberships)
        insertEvents(events)
        insertEventTests(eventTests)
        insertResults(results)
    }
}
