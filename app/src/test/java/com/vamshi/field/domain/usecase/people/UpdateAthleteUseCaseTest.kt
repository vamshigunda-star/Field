package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import com.vamshi.field.domain.usecase.testing.RegradeAthleteResultsUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class UpdateAthleteUseCaseTest {

    private val people = FakePeopleRepository()
    private val testing = FakeTestingRepository()
    private val standards = FakeStandardsRepository().apply {
        givenTests(FitnessTest(id = "t1", categoryId = "c", name = "PACER", unit = "laps", isHigherBetter = true))
    }
    private val update = UpdateAthleteUseCase(
        people,
        RegradeAthleteResultsUseCase(testing, standards, CalculatePercentileUseCase(standards))
    )

    private val stored = Individual(
        id = "a1", firstName = "Alex", lastName = "Smith", dateOfBirth = utc(2010, 5, 1),
        sex = BiologicalSex.MALE, medicalAlert = "Asthma", isRestricted = true,
        email = "alex@example.test", isActive = true, notes = "Left-handed"
    )

    private suspend fun givenStoredAthleteWithOneResult() {
        people.insertIndividual(stored)
        testing.givenEvent(TestingEvent(id = "e1", name = "June", date = utc(2026, 6, 1)), emptyList())
        testing.givenResults(
            TestResult(id = "r1", eventId = "e1", individualId = "a1", testId = "t1", rawScore = 30.0,
                ageAtTime = 16f, createdAt = 1L)
        )
    }

    private suspend fun edit(
        firstName: String = stored.firstName,
        lastName: String = stored.lastName,
        dateOfBirth: Long = stored.dateOfBirth,
        sex: BiologicalSex = stored.sex,
        email: String? = stored.email,
        medicalAlert: String? = stored.medicalAlert,
        id: String = stored.id,
        forceRegrade: Boolean = false
    ) = update(id, firstName, lastName, dateOfBirth, sex, email, medicalAlert, forceRegrade)

    @Test
    fun `name edit keeps restriction flag, medical alert and notes and regrades nothing`() = runTest {
        givenStoredAthleteWithOneResult()

        val outcome = edit(firstName = "  Alexander ").getOrThrow()

        val saved = people.getIndividualById("a1")!!
        assertEquals("Alexander", saved.firstName)
        assertTrue(saved.isRestricted)
        assertEquals("Asthma", saved.medicalAlert)
        assertEquals("Left-handed", saved.notes)
        assertEquals(0, outcome.regradedResults)
        assertEquals(16f, testing.storedResults().single().ageAtTime)
    }

    @Test
    fun `birth date correction regrades the athlete's results`() = runTest {
        givenStoredAthleteWithOneResult()

        val outcome = edit(dateOfBirth = utc(2012, 5, 1)).getOrThrow()

        assertEquals(1, outcome.regradedResults)
        assertEquals(14f, testing.storedResults().single().ageAtTime)
    }

    @Test
    fun `sex correction regrades the athlete's results`() = runTest {
        givenStoredAthleteWithOneResult()

        assertEquals(1, edit(sex = BiologicalSex.FEMALE).getOrThrow().regradedResults)
    }

    @Test
    fun `clearing the medical alert saves null`() = runTest {
        givenStoredAthleteWithOneResult()

        edit(medicalAlert = "   ").getOrThrow()

        assertNull(people.getIndividualById("a1")!!.medicalAlert)
    }

    @Test
    fun `birth date before 1970 is accepted`() = runTest {
        givenStoredAthleteWithOneResult()

        assertTrue(edit(dateOfBirth = utc(1955, 3, 10)).isSuccess)
    }

    @Test
    fun `future birth date is rejected and nothing is saved`() = runTest {
        givenStoredAthleteWithOneResult()

        assertTrue(edit(dateOfBirth = System.currentTimeMillis() + 86_400_000L).isFailure)
        assertEquals(stored, people.getIndividualById("a1"))
    }

    @Test
    fun `blank names are rejected`() = runTest {
        givenStoredAthleteWithOneResult()

        assertTrue(edit(firstName = " ").isFailure)
        assertTrue(edit(lastName = "").isFailure)
        assertEquals(stored, people.getIndividualById("a1"))
    }

    @Test
    fun `unknown athlete fails`() = runTest {
        val result = edit(id = "nobody")

        assertEquals("Athlete not found", result.exceptionOrNull()?.message)
    }

    @Test
    fun `a failed regrade reports it and a forced retry completes it`() = runTest {
        givenStoredAthleteWithOneResult()
        testing.saveResultsFailure = IllegalStateException("disk full")

        val failed = edit(dateOfBirth = utc(2012, 5, 1))

        assertTrue(failed.exceptionOrNull() is RegradeFailedException)
        assertEquals(utc(2012, 5, 1), people.getIndividualById("a1")!!.dateOfBirth)

        testing.saveResultsFailure = null
        val retried = edit(dateOfBirth = utc(2012, 5, 1), forceRegrade = true).getOrThrow()
        assertEquals(1, retried.regradedResults)
        assertEquals(14f, testing.storedResults().single().ageAtTime)
    }

    private companion object {
        fun utc(year: Int, month: Int, day: Int): Long =
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(year, month - 1, day)
            }.timeInMillis
    }
}
