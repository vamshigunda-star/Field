package com.vamshi.field.data.repository

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.standards.FitnessTestEntity
import com.vamshi.field.data.local.entities.standards.TestCategoryEntity
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
import com.vamshi.field.data.storage.SampleDataPreferencesStore
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.usecase.reports.CalculateAthleteSessionAvgUseCase
import com.vamshi.field.domain.usecase.reports.CalculateGroupDistributionUseCase
import com.vamshi.field.domain.usecase.reports.ClassifyPercentileUseCase
import com.vamshi.field.domain.usecase.reports.GetAthleteFlagsUseCase
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The test detail screen's "Latest" line and trial labels: the newest session's headline (its best
 * trial; the weaker side's best on a bilateral test), never just the last trial typed in.
 */
@RunWith(RobolectricTestRunner::class)
class AthleteTestDetailLatestTest {

    private lateinit var db: AppDatabase
    private lateinit var reports: ReportsRepositoryImpl

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("alearning_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = SampleDataPreferencesStore(context)
        val standards = StandardsRepositoryImpl(db.standardsDao())
        val classify = ClassifyPercentileUseCase()
        val avg = CalculateAthleteSessionAvgUseCase()
        reports = ReportsRepositoryImpl(
            PeopleRepositoryImpl(db.peopleDao(), prefs),
            TestingRepositoryImpl(db.testingDao(), prefs),
            standards,
            classify,
            avg,
            CalculateGroupDistributionUseCase(classify),
            GetAthleteFlagsUseCase(standards, avg),
        )

        db.standardsDao().insertCategory(TestCategoryEntity(id = "cat", name = "Cat"))
        // Lower is better, like the Ruler Drop that showed its last trial (13) over its best (12.5).
        db.standardsDao().insertTest(FitnessTestEntity(id = "ruler", categoryId = "cat", name = "Ruler", unit = "cm", isHigherBetter = false, trialsPerAthlete = 3))
        db.standardsDao().insertTest(FitnessTestEntity(id = "hop", categoryId = "cat", name = "Hop", unit = "cm", isHigherBetter = true, trialsPerAthlete = 2, isBilateral = true))
        db.peopleDao().insertIndividual(IndividualEntity(id = "a", firstName = "Adam", lastName = "Warlock", dateOfBirth = 0L, sex = BiologicalSex.MALE))
        db.testingDao().insertEvent(TestingEventEntity(id = "mid", groupId = null, name = "Mid-point Testing", date = 1_000L))
        db.testingDao().insertEvent(TestingEventEntity(id = "final", groupId = null, name = "Final Testing", date = 2_000L))

        fun r(id: String, event: String, test: String, score: Double, at: Long, side: BodySide? = null, pct: Int = 60) =
            TestResultEntity(id = id, eventId = event, individualId = "a", testId = test, rawScore = score, ageAtTime = 30f, percentile = pct, createdAt = at, side = side?.name)
        db.testingDao().insertResults(
            listOf(
                r("m1", "mid", "ruler", 11.0, 1_001, pct = 90),
                r("f1", "final", "ruler", 12.5, 2_001),
                r("f2", "final", "ruler", 12.0, 2_002),
                r("f3", "final", "ruler", 13.0, 2_003), // last typed in, but not the best
                r("hl1", "final", "hop", 180.0, 2_010, BodySide.LEFT),
                r("hl2", "final", "hop", 190.0, 2_011, BodySide.LEFT),
                r("hr1", "final", "hop", 200.0, 2_012, BodySide.RIGHT),
                r("hr2", "final", "hop", 205.0, 2_013, BodySide.RIGHT),
            )
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun latest_isTheNewestSessionsBestTrial_notTheLastOneTyped() = runTest {
        val data = reports.observeAthleteTestDetail("a", "ruler", null).filterNotNull().first()
        assertEquals("f2", data.latestHeadline?.resultId)
        assertEquals(12.0, data.latestHeadline!!.rawScore, 0.0)
    }

    @Test
    fun attempts_carryTheirTrialNumberAndBestMark() = runTest {
        val rows = reports.observeAthleteTestDetail("a", "ruler", null).filterNotNull().first().attempts
            .associateBy { it.resultId }
        assertEquals(listOf(1, 2, 3), listOf("f1", "f2", "f3").map { rows.getValue(it).trialNumber })
        assertTrue(listOf("f1", "f2", "f3").all { rows.getValue(it).trialCount == 3 })
        assertTrue(rows.getValue("f2").isBestTrial)
        assertFalse(rows.getValue("f3").isBestTrial)
        assertEquals(1, rows.getValue("m1").trialCount)
        assertTrue(rows.getValue("m1").isBestTrial)
    }

    @Test
    fun bilateral_latestIsTheWeakerSidesBest_andTrialsCountPerSide() = runTest {
        val data = reports.observeAthleteTestDetail("a", "hop", null).filterNotNull().first()
        assertEquals("hl2", data.latestHeadline?.resultId)
        assertEquals(BodySide.LEFT, data.latestHeadline?.side)
        val rows = data.attempts.associateBy { it.resultId }
        assertEquals(2, rows.getValue("hr2").trialNumber)
        assertEquals(2, rows.getValue("hr2").trialCount)
        assertTrue(rows.getValue("hr2").isBestTrial && rows.getValue("hl2").isBestTrial)
    }
}
