package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.GroupCategory
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.reports.ReadingRules
import com.vamshi.field.domain.model.reports.latestPerAthleteAndTest
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.TimingMode
import com.vamshi.field.domain.model.testing.CaptureMethod
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A backdated event: tested on 1 Dec, scores typed in on 24 Dec — after the 15 Dec event.
 * Readings used to be ordered by when scores were saved, so the 1 Dec session counted as the
 * newest one and was never "last time" for 15 Dec.
 */
class BackdatedEventOrderingTest {

    private val day = 86_400_000L
    private val dec1 = 1_795_000_000_000L
    private val dec15 = dec1 + 14 * day
    private val dec24 = dec1 + 23 * day

    private val testing = FakeTestingRepository()
    private val people = FakePeopleRepository()
    private val standards = FakeStandardsRepository()
    private val asha = Individual(
        id = "a", firstName = "Asha", lastName = "Test",
        dateOfBirth = dec1 - 15L * 31_557_600_000L, sex = BiologicalSex.FEMALE
    )
    private val sprint = FitnessTest(
        id = "sprint", categoryId = "cat_speed", name = "40m Sprint", unit = "seconds",
        isHigherBetter = false, timingMode = TimingMode.INDIVIDUAL, inputParadigm = InputParadigm.CHRONO
    )

    private fun result(id: String, eventId: String, score: Double, savedAt: Long) = TestResult(
        id = id, eventId = eventId, individualId = asha.id, testId = sprint.id,
        rawScore = score, ageAtTime = 15f, captureMethod = CaptureMethod.MANUAL_ENTRY, createdAt = savedAt
    )

    private val backdated = result("r1", "evt_dec1", 6.4, savedAt = dec24)
    private val later = result("r2", "evt_dec15", 6.0, savedAt = dec15)
    private val eventDates = mapOf("evt_dec1" to dec1, "evt_dec15" to dec15)

    @Test
    fun `readings order by event date, not save time`() {
        val readings = listOf(backdated, later).toReadings(eventDates::get) { ReadingRules(false) }
        assertEquals(listOf("evt_dec1", "evt_dec15"), readings.map { it.eventId })
        assertEquals("evt_dec15", readings.latestPerAthleteAndTest().single().eventId)
    }

    @Test
    fun `without event dates the old save-time order is kept`() {
        val readings = listOf(backdated, later).toReadings { ReadingRules(false) }
        assertEquals(listOf("evt_dec15", "evt_dec1"), readings.map { it.eventId })
    }

    @Test
    fun `leaderboard compares the later event with the backdated one`() = runBlocking {
        standards.givenTests(sprint)
        people.givenGroupWithAthletes(Group(id = "grp", name = "Squad", location = null, cycle = null, category = GroupCategory.TEAM), listOf(asha))
        testing.givenEvent(TestingEvent(id = "evt_dec1", groupId = "grp", name = "Week 1", date = dec1), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "evt_dec15", groupId = "grp", name = "Week 3", date = dec15), listOf(sprint))
        testing.saveResult(backdated)
        testing.saveResult(later)

        val useCase = GetGroupLeaderboardUseCase(testing, people, standards)
        // 6.0 s on 15 Dec beats 6.4 s on 1 Dec.
        assertEquals(true, useCase("evt_dec15", sprint.id, "grp")!!.entries.single().isImproved)
        // 1 Dec is the first session: nothing earlier to compare with.
        assertNull(useCase("evt_dec1", sprint.id, "grp")!!.entries.single().isImproved)
    }
}
