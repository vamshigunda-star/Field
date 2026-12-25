package com.vamshi.field.data.local.daos.people

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.standards.FitnessTestEntity
import com.vamshi.field.data.local.entities.standards.TestCategoryEntity
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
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
 * Editing an athlete must never delete their row. `test_results` and `group_members` both
 * cascade on delete from `individuals`, and SQLite resolves an INSERT OR REPLACE conflict by
 * deleting the old row first — so saving an edit through a REPLACE insert erased every result
 * and group membership the athlete had.
 */
@RunWith(AndroidJUnit4::class)
class PeopleDaoUpdateTest {

    private lateinit var db: AppDatabase
    private lateinit var people: PeopleDao

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).setDriver(AndroidSQLiteDriver()).build()
        people = db.peopleDao()

        people.insertIndividual(athlete)
        people.insertGroup(GroupEntity(id = "g1", name = "Varsity", location = null, cycle = null, category = null))
        people.addMemberToGroup(GroupMemberCrossRef("g1", athlete.id))
        db.standardsDao().insertCategory(TestCategoryEntity(id = "cat", name = "Cardio", source = "SEED"))
        db.standardsDao().insertTest(
            FitnessTestEntity(id = "t1", categoryId = "cat", name = "PACER", unit = "laps", isHigherBetter = true, source = "SEED")
        )
        db.testingDao().insertEvent(TestingEventEntity(id = "e1", name = "June", date = 1_780_000_000_000L))
        db.testingDao().insertResult(
            TestResultEntity(id = "r1", eventId = "e1", individualId = athlete.id, testId = "t1", rawScore = 30.0, ageAtTime = 12f)
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun updateIndividual_changesTheRowAndKeepsResultsAndGroups() = runBlocking {
        val changed = people.updateIndividual(athlete.copy(dateOfBirth = 1_000L, sex = BiologicalSex.FEMALE))

        assertEquals(1, changed)
        val stored = people.getIndividualById(athlete.id)!!
        assertEquals(1_000L, stored.dateOfBirth)
        assertEquals(BiologicalSex.FEMALE, stored.sex)
        assertEquals(CREATED_AT, stored.createdAt)
        assertEquals(1, db.testingDao().getTrialCountForAthlete("e1", athlete.id, "t1"))
        assertEquals(listOf("g1"), people.getGroupsForIndividual(athlete.id).first().map { it.id })
    }

    @Test
    fun insertIndividual_refusesAnExistingIdAndKeepsResults() = runBlocking {
        try {
            people.insertIndividual(athlete.copy(firstName = "Overwrite"))
            fail("Inserting over an existing athlete must fail, not replace (and cascade) the row")
        } catch (expected: Exception) {
            // ABORT conflict strategy.
        }
        assertEquals("Alex", people.getIndividualById(athlete.id)!!.firstName)
        assertEquals(1, db.testingDao().getTrialCountForAthlete("e1", athlete.id, "t1"))
        assertTrue(people.getGroupsForIndividual(athlete.id).first().isNotEmpty())
    }

    private companion object {
        const val CREATED_AT = 42L
        val athlete = IndividualEntity(
            id = "a1", firstName = "Alex", lastName = "Smith", dateOfBirth = -100_000_000L,
            sex = BiologicalSex.MALE, medicalAlert = "Asthma", isRestricted = true, createdAt = CREATED_AT
        )
    }
}
