package com.vamshi.field.data.local.daos.people

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.domain.model.people.BiologicalSex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A CSV import with groups is one transaction: new groups, new athletes and memberships land
 * together or not at all, and an existing membership is left alone rather than failing the batch.
 */
@RunWith(AndroidJUnit4::class)
class PeopleDaoImportRosterTest {

    private lateinit var db: AppDatabase
    private lateinit var people: PeopleDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).setDriver(AndroidSQLiteDriver()).build()
        people = db.peopleDao()
    }

    @After
    fun tearDown() = db.close()

    private fun athlete(id: String) = IndividualEntity(
        id = id, firstName = "First$id", lastName = "Last$id", dateOfBirth = 1_200_000_000_000L, sex = BiologicalSex.FEMALE
    )

    private fun group(id: String) = GroupEntity(id = id, name = "Group $id", location = null, cycle = null, category = null)

    @Test
    fun importRoster_savesGroupsAthletesAndMembershipsTogether() = runBlocking {
        people.insertIndividual(athlete("existing"))
        people.insertGroup(group("old"))
        people.addMemberToGroup(GroupMemberCrossRef("old", "existing"))

        people.importRoster(
            groups = listOf(group("new")),
            individuals = listOf(athlete("a"), athlete("b")),
            memberships = listOf(
                GroupMemberCrossRef("new", "a"),
                GroupMemberCrossRef("new", "existing"),
                GroupMemberCrossRef("old", "b"),
                GroupMemberCrossRef("old", "existing"), // already a member: ignored, not an error
            ),
        )

        assertEquals(setOf("a", "existing"), people.getIndividualsInGroup("new").first().map { it.id }.toSet())
        assertEquals(setOf("b", "existing"), people.getIndividualsInGroup("old").first().map { it.id }.toSet())
        assertEquals(mapOf("new" to 2, "old" to 2), people.getGroupAthleteCounts().first())
    }

    @Test
    fun importRoster_rollsBackEverythingWhenOneRowFails() = runBlocking {
        people.insertIndividual(athlete("taken"))

        try {
            people.importRoster(
                groups = listOf(group("new")),
                individuals = listOf(athlete("a"), athlete("taken")), // id clash aborts the transaction
                memberships = listOf(GroupMemberCrossRef("new", "a")),
            )
            fail("A clashing athlete id must abort the whole import")
        } catch (expected: Exception) {
        }

        assertTrue(people.getAllGroups().first().isEmpty())
        assertEquals(listOf("taken"), people.getAllIndividuals().first().map { it.id })
    }
}
