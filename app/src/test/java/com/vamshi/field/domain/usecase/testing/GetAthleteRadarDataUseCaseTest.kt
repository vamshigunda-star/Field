package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TestCategory
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The radar averages one percentile per test per category. A bilateral test must count once, at its
 * weaker side, and a multi-trial test at its best trial — not at whichever row was saved last.
 */
class GetAthleteRadarDataUseCaseTest {

    private val standards = FakeStandardsRepository().apply {
        givenCategories(TestCategory(id = "cat_balance", name = "Balance", sortOrder = 1))
        givenTests(
            FitnessTest(id = "sls", categoryId = "cat_balance", name = "Single-Leg Stand", unit = "seconds",
                isHigherBetter = true, validMin = 1.0, validMax = 120.0, isBilateral = true),
            FitnessTest(id = "tandem", categoryId = "cat_balance", name = "Tandem Stand", unit = "seconds",
                isHigherBetter = true, validMin = 1.0, validMax = 120.0)
        )
    }
    private val testing = FakeTestingRepository()
    private val radar = GetAthleteRadarDataUseCase(testing, standards)

    private var clock = 0L
    private suspend fun save(testId: String, score: Double, percentile: Int, side: BodySide? = null) =
        testing.saveResult(
            TestResult(id = "r${++clock}", eventId = "e1", individualId = "a1", testId = testId,
                rawScore = score, ageAtTime = 15f, percentile = percentile, createdAt = clock, side = side)
        )

    @Test
    fun `a bilateral test counts once at its weaker side and trials use the best`() = runTest {
        // Single-Leg Stand: right is Healthy (60), left Needs Improvement (20), left saved last.
        save("sls", 35.0, 60, BodySide.RIGHT)
        save("sls", 12.0, 20, BodySide.LEFT)
        // Tandem: best trial Superior (90), a weaker last trial (60) that used to win.
        save("tandem", 60.0, 90)
        save("tandem", 40.0, 60)

        val spoke = radar("a1").axisScores.single()
        assertEquals(2, spoke.testCount)
        // mean(20 weaker side, 90 best trial) = 55
        assertEquals(0.55f, spoke.normalizedScore, 1e-4f)
    }
}
