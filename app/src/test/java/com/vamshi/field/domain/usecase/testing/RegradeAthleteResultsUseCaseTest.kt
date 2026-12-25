package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InterpretationStrategy
import com.vamshi.field.domain.model.standards.NormReference
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RegradeAthleteResultsUseCaseTest {

    private val testing = FakeTestingRepository()
    private val standards = FakeStandardsRepository().apply {
        givenTests(
            FitnessTest(id = PACER, categoryId = "c", name = "PACER", unit = "laps", isHigherBetter = true,
                validMax = 50.0),
            FitnessTest(id = NOTES_ONLY, categoryId = "c", name = "Notes", unit = "pts", isHigherBetter = true,
                interpretationStrategy = InterpretationStrategy.NONE),
            FitnessTest(id = HOP, categoryId = "c", name = "Hop", unit = "cm", isHigherBetter = true,
                isBilateral = true)
        )
        // Childhood males are Superior, adolescent males Needs Improvement, females Healthy.
        // UNSPECIFIED matches nothing, like the real norm table.
        normResolver = { testId, sex, age, _ ->
            when (sex) {
                BiologicalSex.MALE -> if (age < 13) norm(testId, 90, "Superior") else norm(testId, 20, "Needs Improvement")
                BiologicalSex.FEMALE -> norm(testId, 60, "Healthy Fitness Zone")
                BiologicalSex.UNSPECIFIED -> null
            }
        }
    }
    private val regrade = RegradeAthleteResultsUseCase(testing, standards, CalculatePercentileUseCase(standards))

    private val event = TestingEvent(id = "e1", name = "June testing", date = utc(2026, 6, 1))
    private val boy12 = Individual("a1", "Sam", "Lee", dateOfBirth = utc(2014, 1, 1), sex = BiologicalSex.MALE)

    init {
        testing.givenEvent(event, emptyList())
    }

    private fun result(id: String, testId: String = PACER, score: Double = 30.0, side: BodySide? = null) =
        TestResult(
            id = id, eventId = event.id, individualId = boy12.id, testId = testId, rawScore = score,
            ageAtTime = 12f, percentile = 90, classification = "Superior", normVariantUsed = "Default",
            createdAt = 1_000L, side = side
        )

    @Test
    fun `corrected birth year moves results into the next age bracket`() = runTest {
        testing.givenResults(result("r1"))

        val count = regrade(boy12.copy(dateOfBirth = utc(2012, 1, 1)))

        val r = testing.storedResults().single()
        assertEquals(1, count)
        assertEquals(14f, r.ageAtTime)
        assertEquals(20, r.percentile)
        assertEquals("Needs Improvement", r.classification)
        assertEquals(30.0, r.rawScore, 0.0)
        assertEquals(1_000L, r.createdAt)
    }

    @Test
    fun `corrected sex uses the other sex's norms`() = runTest {
        testing.givenResults(result("r1"))

        regrade(boy12.copy(sex = BiologicalSex.FEMALE))

        assertEquals(60, testing.storedResults().single().percentile)
    }

    @Test
    fun `age comes from the event date, not today`() = runTest {
        val backdated = TestingEvent(id = "e0", name = "Old", date = utc(2020, 6, 1))
        testing.givenEvent(backdated, emptyList())
        testing.givenResults(result("r1").copy(eventId = backdated.id))

        regrade(boy12)

        assertEquals(6f, testing.storedResults().single().ageAtTime)
    }

    @Test
    fun `a test with no norm lookup keeps its grade and only updates the age`() = runTest {
        testing.givenResults(result("r1", testId = NOTES_ONLY).copy(percentile = 55, classification = "kept"))

        regrade(boy12.copy(dateOfBirth = utc(2012, 1, 1)))

        val r = testing.storedResults().single()
        assertEquals(14f, r.ageAtTime)
        assertEquals(55, r.percentile)
        assertEquals("kept", r.classification)
    }

    @Test
    fun `both sides of a bilateral test are regraded and keep their side`() = runTest {
        testing.givenResults(result("l", testId = HOP, side = BodySide.LEFT), result("r", testId = HOP, side = BodySide.RIGHT))

        regrade(boy12.copy(dateOfBirth = utc(2012, 1, 1)))

        val bySide = testing.storedResults().associateBy { it.side }
        assertEquals(20, bySide[BodySide.LEFT]?.percentile)
        assertEquals(20, bySide[BodySide.RIGHT]?.percentile)
    }

    @Test
    fun `a stored score outside today's valid range is regraded without throwing`() = runTest {
        testing.givenResults(result("r1", score = 80.0)) // validMax is 50

        assertEquals(1, regrade(boy12.copy(dateOfBirth = utc(2012, 1, 1))))
        assertEquals(80.0, testing.storedResults().single().rawScore, 0.0)
    }

    @Test
    fun `unspecified sex clears the grade`() = runTest {
        testing.givenResults(result("r1"))

        regrade(boy12.copy(sex = BiologicalSex.UNSPECIFIED))

        val r = testing.storedResults().single()
        assertNull(r.percentile)
        assertNull(r.classification)
    }

    @Test
    fun `an athlete with no results rewrites nothing`() = runTest {
        assertEquals(0, regrade(boy12))
    }

    private companion object {
        const val PACER = "test_pacer"
        const val NOTES_ONLY = "test_notes"
        const val HOP = "test_hop"

        fun norm(testId: String, percentile: Int, label: String) = NormReference(
            id = "n_$percentile", testId = testId, variant = "Default", sex = BiologicalSex.MALE,
            ageMin = 0f, ageMax = 99f, minScore = 0.0, maxScore = 100.0,
            percentile = percentile, classification = label
        )

        fun utc(year: Int, month: Int, day: Int): Long =
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(year, month - 1, day)
            }.timeInMillis
    }
}
