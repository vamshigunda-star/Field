package com.vamshi.field.data.seed

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.standards.TestCategoryEntity
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
import com.vamshi.field.data.repository.StandardsRepositoryImpl
import com.vamshi.field.domain.model.demo.SampleDataset
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.standards.NormReference
import com.vamshi.field.domain.model.standards.TestCatalogCsv
import com.vamshi.field.domain.model.standards.TestSource
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [SampleDataSeeder] over an in-memory database with the shipped catalog: it replaces the first
 * sample set, seeds a fresh install, grades every score, and never touches a coach's own rows.
 */
@RunWith(RobolectricTestRunner::class)
class SampleDataSeederTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var seeder: SampleDataSeeder

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        prefs().edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val standards = StandardsRepositoryImpl(db.standardsDao())

        TestCatalogCsv.categoryIds().forEach { db.standardsDao().insertCategory(TestCategoryEntity(id = it, name = it)) }
        standards.importStandards(emptyList(), TestCatalogCsv.fitnessTests())
        standards.replaceSeedNorms(
            TestCatalogCsv.rawRows("norms.csv").mapIndexed { i, r ->
                NormReference(
                    id = "n$i", testId = r.getValue("testId"), variant = r["variant"],
                    sex = BiologicalSex.valueOf(r.getValue("sex").uppercase()),
                    ageMin = r.getValue("ageMin").toFloat(), ageMax = r.getValue("ageMax").toFloat(),
                    minScore = r.getValue("minScore").toDouble(), maxScore = r.getValue("maxScore").toDouble(),
                    percentile = r.getValue("percentile").toInt(), classification = r["classification"],
                    source = TestSource.SEED,
                )
            }
        )
        seeder = SampleDataSeeder(context, db, standards, CalculatePercentileUseCase(standards))
    }

    @After
    fun tearDown() = db.close()

    private fun prefs() = context.getSharedPreferences("alearning_prefs", Context.MODE_PRIVATE)

    private suspend fun givenCoachData() {
        val people = db.peopleDao()
        val testing = db.testingDao()
        people.insertGroup(GroupEntity(id = "my_group", name = "U14 Athletics", location = null, cycle = null, category = "TEAM"))
        people.insertIndividual(IndividualEntity(id = "real_athlete", firstName = "Asha", lastName = "Rao", dateOfBirth = 0L, sex = BiologicalSex.FEMALE))
        people.addMemberToGroup(GroupMemberCrossRef("my_group", "real_athlete"))
        testing.insertEvent(TestingEventEntity(id = "real_event", groupId = "my_group", name = "Term 1", date = 1L))
        testing.insertEvent(TestingEventEntity(id = "real_solo", groupId = null, name = "Quick Test", date = 2L))
        testing.insertEvent(TestingEventEntity(id = "real_draft", groupId = null, name = "Draft", date = 3L))
        testing.insertResult(TestResultEntity(id = "rr1", eventId = "real_event", individualId = "real_athlete", testId = "test_push_up", rawScore = 20.0, ageAtTime = 40f))
        testing.insertResult(TestResultEntity(id = "rr2", eventId = "real_solo", individualId = "real_athlete", testId = "test_push_up", rawScore = 21.0, ageAtTime = 40f))
    }

    private suspend fun givenLegacySampleData() {
        val people = db.peopleDao()
        val testing = db.testingDao()
        people.insertGroup(GroupEntity(id = "group_varsity_id", name = "Varsity Football", location = null, cycle = null, category = "TEAM"))
        people.insertIndividual(IndividualEntity(id = "athlete_alex", firstName = "Alex", lastName = "Mercer", dateOfBirth = 0L, sex = BiologicalSex.MALE))
        people.addMemberToGroup(GroupMemberCrossRef("group_varsity_id", "athlete_alex"))
        testing.insertEvent(TestingEventEntity(id = "event_benchmark_0", groupId = "group_varsity_id", name = "Benchmark Testing Round 1", date = 1L))
        testing.insertEvent(TestingEventEntity(id = "practice_on_varsity", groupId = "group_varsity_id", name = "Practice", date = 2L))
        testing.insertEvent(TestingEventEntity(id = "solo_on_alex", groupId = null, name = "Quick Test", date = 3L))
        testing.insertEvent(TestingEventEntity(id = "solo_mixed", groupId = null, name = "Quick Test", date = 4L))
        listOf("event_benchmark_0", "practice_on_varsity", "solo_on_alex", "solo_mixed").forEachIndexed { i, e ->
            testing.insertResult(TestResultEntity(id = "lr$i", eventId = e, individualId = "athlete_alex", testId = "test_push_up", rawScore = 30.0, ageAtTime = 18f))
        }
        // A solo event with a real athlete's result too: it is the coach's, and stays.
        testing.insertResult(TestResultEntity(id = "mixed_real", eventId = "solo_mixed", individualId = "real_athlete", testId = "test_push_up", rawScore = 22.0, ageAtTime = 40f))
        prefs().edit().putBoolean("demo_data_seeded", true).commit()
    }

    private suspend fun assertCoachDataIntact() {
        assertNotNull(db.peopleDao().getGroupById("my_group"))
        assertNotNull(db.peopleDao().getIndividualById("real_athlete"))
        assertNotNull(db.testingDao().getEventById("real_event"))
        assertNotNull(db.testingDao().getEventById("real_solo"))
        assertNotNull(db.testingDao().getEventById("real_draft"))
        val real = db.testingDao().getAllResultsForIndividual("real_athlete").first().map { it.id }.toSet()
        assertTrue(real.containsAll(setOf("rr1", "rr2")))
    }

    private suspend fun assertSampleSeeded() {
        val dao = db.sampleDataDao()
        assertEquals(2, dao.countGroups(SampleDataset.groupIds.toList()))
        assertEquals(20, dao.countIndividuals(SampleDataset.athleteIds.toList()))
        assertEquals(9, dao.countEvents(SampleDataset.eventIds.toList()))
        val results = db.testingDao().getAllResults().first().filter { it.individualId in SampleDataset.athleteIds }
        assertTrue("results: ${results.size}", results.size > 2000)
        assertTrue("every sample score graded by the norm lookup", results.all { it.percentile != null && it.classification != null })
        assertEquals(SampleDataset.VERSION, prefs().getInt("sample_data_version", 0))
    }

    @Test
    fun freshInstall_seedsTheSampleSeason() = runTest {
        seeder.ensureCurrent()
        assertSampleSeeded()
    }

    @Test
    fun upgrade_replacesTheFirstSampleSet_andKeepsTheCoachsData() = runTest {
        givenCoachData()
        givenLegacySampleData()

        seeder.ensureCurrent()

        assertSampleSeeded()
        assertCoachDataIntact()
        assertNull(db.peopleDao().getGroupById("group_varsity_id"))
        assertNull(db.peopleDao().getIndividualById("athlete_alex"))
        assertNull(db.testingDao().getEventById("event_benchmark_0"))
        assertNull(db.testingDao().getEventById("practice_on_varsity"))
        assertNull(db.testingDao().getEventById("solo_on_alex"))
        // The mixed solo event is the coach's: it stays, minus the sample athlete's result.
        assertNotNull(db.testingDao().getEventById("solo_mixed"))
        assertEquals(listOf("mixed_real"), db.testingDao().getEventResults("solo_mixed").first().map { it.id })
    }

    @Test
    fun secondLaunch_changesNothing() = runTest {
        seeder.ensureCurrent()
        val first = db.testingDao().getAllResults().first().map { it.id to it.rawScore }
        seeder.ensureCurrent(now = System.currentTimeMillis() + 86_400_000L)
        assertEquals(first, db.testingDao().getAllResults().first().map { it.id to it.rawScore })
    }

    @Test
    fun existingCoachWithoutSamples_isNotGivenThemAgain() = runTest {
        // Settled by an older build, sample rows long gone (e.g. replaced by a restore).
        givenCoachData()
        prefs().edit().putBoolean("demo_data_seeded", true).commit()

        seeder.ensureCurrent()

        assertEquals(0, db.sampleDataDao().countIndividuals(SampleDataset.athleteIds.toList()))
        assertEquals(SampleDataset.VERSION, prefs().getInt("sample_data_version", 0))
        assertCoachDataIntact()
    }

    @Test
    fun olderSampleVersion_isReseeded() = runTest {
        seeder.ensureCurrent()
        givenCoachData()
        prefs().edit().putInt("sample_data_version", SampleDataset.VERSION - 1).commit()

        seeder.ensureCurrent()

        assertSampleSeeded()
        assertCoachDataIntact()
    }
}
