package com.vamshi.field.domain.usecase.reports

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TestCategory
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import com.vamshi.field.domain.usecase.testing.GetAthleteRadarDataUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Home's Insights must use the same reading rules as the full leaderboard and the athlete
 * dashboard: best trial, the weaker side on a bilateral test, group members only, and the
 * test's own better direction. Otherwise the podium on Home disagrees with the screen it opens.
 */
class ObserveHomeInsightsUseCaseTest {

    private val day = 86_400_000L
    private val t0 = 1_795_000_000_000L

    private val sprint = FitnessTest(
        id = "sprint", categoryId = "cat_speed", name = "40m Sprint", unit = "seconds",
        isHigherBetter = false
    )
    private val sls = FitnessTest(
        id = "sls", categoryId = "cat_balance", name = "Single-Leg Stand", unit = "seconds",
        isHigherBetter = true, validMin = 1.0, validMax = 120.0, isBilateral = true
    )

    private val people = FakePeopleRepository()
    private val testing = FakeTestingRepository()
    private val standards = FakeStandardsRepository().apply {
        givenCategories(
            TestCategory(id = "cat_speed", name = "Speed", sortOrder = 1),
            TestCategory(id = "cat_balance", name = "Balance", sortOrder = 2)
        )
        givenTests(sprint, sls)
    }
    private val insights = ObserveHomeInsightsUseCase(
        people, testing, standards, GetAthleteRadarDataUseCase(testing, standards)
    )

    private fun athlete(id: String, first: String) = Individual(
        id = id, firstName = first, lastName = "Test",
        dateOfBirth = t0 - 15L * 31_557_600_000L, sex = BiologicalSex.FEMALE
    )

    private val asha = athlete("a", "Asha")
    private val ben = athlete("b", "Ben")
    private val cara = athlete("c", "Cara")
    private val dev = athlete("d", "Dev")
    private val outsider = athlete("x", "Xan")

    private var clock = 0L
    private suspend fun save(
        eventId: String, who: Individual, testId: String, score: Double,
        percentile: Int? = null, side: BodySide? = null
    ) = testing.saveResult(
        TestResult(
            id = "r${++clock}", eventId = eventId, individualId = who.id, testId = testId,
            rawScore = score, ageAtTime = 15f, percentile = percentile, createdAt = clock, side = side
        )
    )

    private suspend fun givenSquad() {
        people.givenGroupWithAthletes(
            Group(id = "g", name = "Squad", location = null, cycle = null, category = null),
            listOf(asha, ben, cara, dev)
        )
        people.insertIndividual(outsider)
    }

    @Test
    fun `no results means both cards are empty`() = runTest {
        givenSquad()
        val result = insights().first()
        assertNull(result.leaderboard)
        assertNull(result.athleteRadar)
    }

    @Test
    fun `leaderboard is the latest group session, members only, best trial, lower is better`() = runTest {
        givenSquad()
        testing.givenEvent(TestingEvent(id = "old", groupId = "g", name = "Week 1", date = t0), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "new", groupId = "g", name = "Week 2", date = t0 + 7 * day), listOf(sprint))
        // A solo event later still doesn't count: the podium is for group sessions.
        testing.givenEvent(TestingEvent(id = "solo", groupId = null, name = "Solo", date = t0 + 9 * day), listOf(sprint))

        save("old", asha, "sprint", 4.0)
        save("new", asha, "sprint", 6.2)
        save("new", ben, "sprint", 6.0)
        save("new", cara, "sprint", 5.9)       // tired second trial below
        save("new", cara, "sprint", 6.6)
        save("new", dev, "sprint", 6.4)
        save("new", outsider, "sprint", 5.0)   // fastest, but not in the group
        save("solo", dev, "sprint", 3.0)

        val board = insights().first().leaderboard!!
        assertEquals("new", board.eventId)
        assertEquals("g", board.groupId)
        assertEquals("40m Sprint", board.testName)
        assertEquals(listOf("c", "b", "a"), board.entries.map { it.athleteId })
        assertEquals(listOf(1, 2, 3), board.entries.map { it.rank })
    }

    @Test
    fun `a bilateral test ranks each athlete by their weaker side`() = runTest {
        givenSquad()
        testing.givenEvent(TestingEvent(id = "e", groupId = "g", name = "Balance", date = t0), listOf(sls))
        // Asha's right leg is the best single number, but her left is the weakest.
        save("e", asha, "sls", 90.0, side = BodySide.RIGHT)
        save("e", asha, "sls", 10.0, side = BodySide.LEFT)
        save("e", ben, "sls", 40.0, side = BodySide.RIGHT)
        save("e", ben, "sls", 35.0, side = BodySide.LEFT)
        save("e", cara, "sls", 30.0, side = BodySide.RIGHT)
        save("e", cara, "sls", 32.0, side = BodySide.LEFT)

        val board = insights().first().leaderboard!!
        assertEquals(listOf("b", "c", "a"), board.entries.map { it.athleteId })
    }

    @Test
    fun `radar shows the most recently graded athlete and ignores ungraded results`() = runTest {
        givenSquad()
        testing.givenEvent(TestingEvent(id = "e1", groupId = "g", name = "Week 1", date = t0), listOf(sprint))
        testing.givenEvent(TestingEvent(id = "e2", groupId = "g", name = "Week 2", date = t0 + 7 * day), listOf(sprint))
        save("e1", asha, "sprint", 6.0, percentile = 60)
        save("e2", ben, "sprint", 6.1, percentile = 90)
        save("e2", cara, "sprint", 6.2)        // newer, but no norm matched

        val radar = insights().first().athleteRadar!!
        assertEquals("b", radar.athleteId)
        assertEquals("Ben Test", radar.athleteName)
        assertEquals("Week 2", radar.eventName)
        assertEquals(1, radar.testedCount)
    }
}
