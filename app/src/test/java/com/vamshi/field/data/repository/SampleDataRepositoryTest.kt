package com.vamshi.field.data.repository

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.standards.FitnessTestEntity
import com.vamshi.field.data.local.entities.standards.TestCategoryEntity
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
import com.vamshi.field.data.storage.SampleDataPreferencesStore
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Hiding sample data and the read-only lock, through the real repositories over an in-memory
 * database and the real preference store.
 */
@RunWith(RobolectricTestRunner::class)
class SampleDataRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var prefs: SampleDataPreferencesStore
    private lateinit var people: PeopleRepositoryImpl
    private lateinit var testing: TestingRepositoryImpl

    private val varsity = "group_varsity_id"
    private val realGroup = "my_group"
    private val alex = "athlete_alex"
    private val realAthlete = "real_athlete"
    private val benchmark = "event_benchmark_0"
    private val practiceOnVarsity = "practice_on_varsity"
    private val realEvent = "real_event"
    private val soloOnAlex = "solo_on_alex"
    private val soloOnReal = "solo_on_real"
    private val emptyDraft = "empty_solo_draft"

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("alearning_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs = SampleDataPreferencesStore(context)
        people = PeopleRepositoryImpl(db.peopleDao(), prefs)
        testing = TestingRepositoryImpl(db.testingDao(), prefs)

        // Seeded through the DAOs, as SeedDataManager does: the repository guards don't apply.
        val peopleDao = db.peopleDao()
        peopleDao.insertGroup(GroupEntity(id = varsity, name = "Varsity Football", location = null, cycle = null, category = "TEAM"))
        peopleDao.insertGroup(GroupEntity(id = realGroup, name = "My Squad", location = null, cycle = null, category = "TEAM"))
        peopleDao.insertIndividual(IndividualEntity(id = alex, firstName = "Alex", lastName = "Mercer", dateOfBirth = 0L, sex = BiologicalSex.MALE))
        peopleDao.insertIndividual(IndividualEntity(id = realAthlete, firstName = "Real", lastName = "Athlete", dateOfBirth = 0L, sex = BiologicalSex.FEMALE))
        peopleDao.addMemberToGroup(GroupMemberCrossRef(varsity, alex))
        peopleDao.addMemberToGroup(GroupMemberCrossRef(realGroup, realAthlete))

        db.standardsDao().insertCategory(TestCategoryEntity(id = "cat", name = "Cat"))
        db.standardsDao().insertTest(FitnessTestEntity(id = "push", categoryId = "cat", name = "Push-Up", unit = "reps", isHigherBetter = true))

        val testingDao = db.testingDao()
        listOf(
            TestingEventEntity(id = benchmark, groupId = varsity, name = "Benchmark", date = 1L),
            TestingEventEntity(id = practiceOnVarsity, groupId = varsity, name = "Practice", date = 2L),
            TestingEventEntity(id = realEvent, groupId = realGroup, name = "Real", date = 3L),
            TestingEventEntity(id = soloOnAlex, groupId = null, name = "Quick Test", date = 4L),
            TestingEventEntity(id = soloOnReal, groupId = null, name = "Quick Test", date = 5L),
            TestingEventEntity(id = emptyDraft, groupId = null, name = "Draft", date = 6L),
        ).forEach { testingDao.insertEvent(it) }
        listOf(
            benchmark to alex, practiceOnVarsity to alex, realEvent to realAthlete,
            soloOnAlex to alex, soloOnReal to realAthlete,
        ).forEach { (event, athlete) ->
            testingDao.insertResult(
                TestResultEntity(id = "r_$event", eventId = event, individualId = athlete, testId = "push", rawScore = 10.0, ageAtTime = 18f)
            )
        }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun assertLocked(block: suspend () -> Unit) {
        try {
            block()
            fail("expected SampleDataLockedException")
        } catch (_: SampleDataLockedException) {
        }
    }

    // --- Visibility ---

    @Test
    fun sampleData_isShownByDefault() = runTest {
        assertTrue(prefs.showSampleData.first())
        assertEquals(setOf(alex, realAthlete), people.getAllIndividuals().first().map { it.id }.toSet())
        assertEquals(setOf(varsity, realGroup), people.getAllGroups().first().map { it.id }.toSet())
        assertEquals(6, testing.getAllEvents().first().size)
        assertEquals(5, testing.getAllResults().first().size)
    }

    @Test
    fun hidden_listsDropSampleRowsEverywhere() = runTest {
        prefs.setShowSampleData(false)

        assertEquals(listOf(realAthlete), people.getAllIndividuals().first().map { it.id })
        assertEquals(listOf(realAthlete), people.searchIndividuals("e").first().map { it.id })
        assertEquals(listOf(realGroup), people.getAllGroups().first().map { it.id })
        assertEquals(setOf(realGroup), people.getGroupAthleteCounts().first().keys)
        assertTrue(people.getIndividualsInGroup(varsity).first().isEmpty())
        assertTrue(people.getGroupsForIndividual(alex).first().isEmpty())

        // Benchmark, practice on a sample group and solo-on-sample go; the empty draft stays.
        assertEquals(setOf(realEvent, soloOnReal, emptyDraft), testing.getAllEvents().first().map { it.id }.toSet())
        assertEquals(setOf("r_$realEvent", "r_$soloOnReal"), testing.getAllResults().first().map { it.id }.toSet())
        assertTrue(testing.getEventsForGroup(varsity).first().isEmpty())
        assertEquals(listOf(realEvent), testing.getEventsForGroup(realGroup).first().map { it.id })
        assertTrue(testing.getAllResultsForIndividual(alex).first().isEmpty())
        assertEquals(setOf("r_$realEvent", "r_$soloOnReal"), testing.getAllResultsForIndividual(realAthlete).first().map { it.id }.toSet())
    }

    @Test
    fun hidden_lookupsByIdStillWork() = runTest {
        prefs.setShowSampleData(false)

        assertNotNull(people.getIndividualById(alex))
        assertNotNull(people.getGroupById(varsity))
        assertNotNull(testing.getEventById(benchmark))
        assertEquals(1, testing.getEventResults(benchmark).first().size)
    }

    @Test
    fun showingAgain_restoresEverything() = runTest {
        prefs.setShowSampleData(false)
        prefs.setShowSampleData(true)

        assertEquals(2, people.getAllIndividuals().first().size)
        assertEquals(6, testing.getAllEvents().first().size)
        assertEquals(listOf(alex), people.getIndividualsInGroup(varsity).first().map { it.id })
    }

    @Test
    fun tourOverride_showsSamplesWithoutChangingTheSavedChoice() = runTest {
        prefs.setShowSampleData(false)
        prefs.setTourOverrideActive(true)

        assertTrue(prefs.effectiveShowSampleData.first())
        assertFalse("saved choice untouched", prefs.showSampleData.first())
        assertEquals(2, people.getAllIndividuals().first().size)

        prefs.setTourOverrideActive(false)
        assertFalse(prefs.effectiveShowSampleData.first())
        assertEquals(listOf(realAthlete), people.getAllIndividuals().first().map { it.id })
    }

    @Test
    fun bannerDismissal_isRemembered() = runTest {
        assertFalse(prefs.sampleDataBannerDismissed.first())
        prefs.setSampleDataBannerDismissed(true)
        assertTrue(prefs.sampleDataBannerDismissed.first())
    }

    // --- Read-only lock ---

    @Test
    fun sampleAthletesAndGroups_cantBeChanged() = runTest {
        val sampleAthlete = people.getIndividualById(alex)!!
        val sampleGroup = people.getGroupById(varsity)!!

        assertLocked { people.updateIndividual(sampleAthlete.copy(firstName = "Changed")) }
        assertLocked { people.deleteIndividual(sampleAthlete) }
        assertLocked { people.insertIndividual(sampleAthlete) }
        assertLocked { people.deleteGroup(sampleGroup) }
        assertLocked { people.insertGroup(sampleGroup.copy(name = "Changed")) }
        assertLocked { people.addMemberToGroup(varsity, realAthlete) }
        assertLocked { people.addMemberToGroup(realGroup, alex) }
        assertLocked { people.removeMemberFromGroup(varsity, alex) }

        assertEquals("Alex", people.getIndividualById(alex)!!.firstName)
        assertNotNull(people.getGroupById(varsity))
        assertEquals(listOf(alex), people.getIndividualsInGroup(varsity).first().map { it.id })
    }

    @Test
    fun benchmarkEvents_cantBeDeleted() = runTest {
        assertLocked { testing.deleteEventById(benchmark) }
        assertNotNull(testing.getEventById(benchmark))
    }

    @Test
    fun practiceTesting_onSampleData_isAllowed() = runTest {
        // A practice score in a benchmark event: saved, then deleted again.
        val score = TestResult(
            id = "practice_score", eventId = benchmark, individualId = alex, testId = "push",
            rawScore = 25.0, ageAtTime = 18f, createdAt = 1L
        )
        testing.saveResult(score)
        assertEquals(2, testing.getEventResults(benchmark).first().size)
        testing.deleteResultById(score.id)
        assertEquals(1, testing.getEventResults(benchmark).first().size)

        // A new practice event on a sample group, then cleaned up.
        testing.createEvent(TestingEvent(id = "new_practice", groupId = varsity, name = "Practice", date = 7L), listOf("push"))
        assertNotNull(testing.getEventById("new_practice"))
        testing.deleteEventById("new_practice")
        testing.deleteEventById(practiceOnVarsity)
        testing.deleteEventById(soloOnAlex)
        assertEquals(null, testing.getEventById(practiceOnVarsity))
    }

    @Test
    fun realData_isUnaffected() = runTest {
        val real = people.getIndividualById(realAthlete)!!
        people.updateIndividual(real.copy(firstName = "Renamed"))
        assertEquals("Renamed", people.getIndividualById(realAthlete)!!.firstName)
        people.removeMemberFromGroup(realGroup, realAthlete)
        people.addMemberToGroup(realGroup, realAthlete)
        testing.deleteEventById(realEvent)
        assertEquals(null, testing.getEventById(realEvent))
    }
}
