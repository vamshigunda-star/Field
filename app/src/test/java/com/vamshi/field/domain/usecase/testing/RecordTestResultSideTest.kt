package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InterpretationStrategy
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RecordTestResultSideTest {

    private val standards = FakeStandardsRepository().apply {
        givenTests(
            FitnessTest(
                id = "sls", categoryId = "cat_balance", name = "Single-Leg Stand", unit = "seconds",
                isHigherBetter = true, validMin = 1.0, validMax = 120.0,
                interpretationStrategy = InterpretationStrategy.NONE, isBilateral = true
            ),
            FitnessTest(
                id = "pushup", categoryId = "cat_strength", name = "Push-Up", unit = "reps",
                isHigherBetter = true, interpretationStrategy = InterpretationStrategy.NONE
            )
        )
    }
    private val testing = FakeTestingRepository()
    private val record = RecordTestResultUseCase(testing, CalculatePercentileUseCase(standards), standards)

    private suspend fun save(testId: String, side: BodySide?, resultId: String? = null) =
        record("e1", "a1", testId, 30.0, 15f, BiologicalSex.MALE, resultId = resultId, side = side)

    @Test
    fun `a bilateral trial stores its side`() = runTest {
        assertEquals(BodySide.LEFT, save("sls", BodySide.LEFT).side)
        assertEquals(BodySide.LEFT, testing.storedResults().single().side)
    }

    @Test
    fun `a new bilateral trial without a side is rejected`() = runTest {
        assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { save("sls", null) } }
        assertEquals(0, testing.storedResults().size)
    }

    @Test
    fun `correcting a pre-v18 row may keep no side`() = runTest {
        assertNull(save("sls", null, resultId = "legacy-row").side)
    }

    @Test
    fun `a single-score test refuses a side`() = runTest {
        assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { save("pushup", BodySide.RIGHT) } }
        assertNull(save("pushup", null).side)
    }
}
