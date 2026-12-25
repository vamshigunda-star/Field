package com.vamshi.field.domain.usecase.reports

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObserveEventHistoryUseCaseTest {

    private val day = 86_400_000L
    private val t0 = 1_795_000_000_000L
    private val sprint = FitnessTest(
        id = "sprint", categoryId = "cat_speed", name = "40m Sprint", unit = "seconds", isHigherBetter = false
    )
    private val people = FakePeopleRepository()
    private val testing = FakeTestingRepository()
    private val history = ObserveEventHistoryUseCase(testing, people)

    private fun athlete(id: String) = Individual(
        id = id, firstName = id.uppercase(), lastName = "Test",
        dateOfBirth = t0 - 15L * 31_557_600_000L, sex = BiologicalSex.MALE
    )

    private var n = 0
    private suspend fun save(eventId: String, athleteId: String) = testing.saveResult(
        TestResult(id = "r${++n}", eventId = eventId, individualId = athleteId, testId = "sprint",
            rawScore = 6.0, ageAtTime = 15f, createdAt = n.toLong())
    )

    @Test
    fun `events are newest first with group progress and the solo athlete`() = runTest {
        people.givenGroupWithAthletes(
            Group(id = "g", name = "Squad", location = null, cycle = null, category = null),
            listOf(athlete("a"), athlete("b"), athlete("c"))
        )
        testing.givenEvent(TestingEvent(id = "done", groupId = "g", name = "Week 1", date = t0), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "open", groupId = "g", name = "Week 2", date = t0 + 7 * day), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "solo", groupId = null, name = "Retest", date = t0 + 3 * day), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "blank", groupId = null, name = "Empty", date = t0 + 1 * day), listOf(sprint))
        listOf("a", "b", "c").forEach { save("done", it) }
        save("open", "a"); save("open", "a")   // two trials, one athlete
        save("solo", "b")

        val items = history().first()
        assertEquals(listOf("open", "solo", "blank", "done"), items.map { it.eventId })

        val open = items[0]
        assertEquals("Squad", open.groupName)
        assertEquals(1, open.athletesLogged)
        assertEquals(3, open.groupSize)
        assertTrue(open.isIncomplete)

        val done = items[3]
        assertFalse(done.isIncomplete)

        val solo = items[1]
        assertFalse(solo.isGroupEvent)
        assertEquals("b", solo.soloAthleteId)
        assertEquals("B Test", solo.soloAthleteName)

        assertNull(items[2].soloAthleteId)
    }
}
