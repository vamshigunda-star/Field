package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TestCategory
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * The time-lapse is one carry-forward snapshot per session, oldest first, and its last frame must
 * equal the live radar.
 */
class GetAthleteRadarTimelineUseCaseTest {

    private val standards = FakeStandardsRepository().apply {
        givenCategories(
            TestCategory(id = "cat_speed", name = "Speed", sortOrder = 1),
            TestCategory(id = "cat_balance", name = "Balance", sortOrder = 2)
        )
        givenTests(
            FitnessTest(id = "sprint", categoryId = "cat_speed", name = "Sprint", unit = "seconds",
                isHigherBetter = false),
            FitnessTest(id = "sls", categoryId = "cat_balance", name = "Single-Leg Stand", unit = "seconds",
                isHigherBetter = true, validMin = 1.0, validMax = 120.0, isBilateral = true),
            FitnessTest(id = "custom", categoryId = "cat_balance", name = "No norm", unit = "reps",
                isHigherBetter = true)
        )
    }
    private val testing = FakeTestingRepository()
    private val timeline = GetAthleteRadarTimelineUseCase(testing, standards).apply {
        zoneId = ZoneOffset.UTC
        locale = Locale.UK
    }
    private val radar = GetAthleteRadarDataUseCase(testing, standards)

    private fun day(y: Int, m: Int, d: Int) =
        LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun event(id: String, date: Long, name: String = "Session $id") =
        testing.givenEvent(TestingEvent(id = id, name = name, date = date), emptyList())

    private var n = 0
    private suspend fun save(
        eventId: String, testId: String, score: Double, percentile: Int?,
        at: Long, side: BodySide? = null
    ) = testing.saveResult(
        TestResult(id = "r${++n}", eventId = eventId, individualId = "a1", testId = testId,
            rawScore = score, ageAtTime = 15f, percentile = percentile, createdAt = at, side = side)
    )

    private fun AthleteRadarData.score(categoryId: String) =
        axisScores.single { it.categoryId == categoryId }.normalizedScore

    @Test
    fun `no results gives an empty timeline`() = runTest {
        assertTrue(timeline("a1").snapshots.isEmpty())
    }

    @Test
    fun `snapshots carry untested categories forward and are ordered by event date`() = runTest {
        // e2 is recorded first but dated later: order follows the event's date.
        event("e2", day(2026, 9, 1), "Autumn")
        event("e1", day(2026, 8, 10), "Pre-season")
        event("e3", day(2026, 10, 5), "Mid-season")
        save("e2", "sprint", 5.0, 90, at = 100)
        save("e1", "sprint", 6.0, 20, at = 200)
        save("e1", "sls", 30.0, 60, at = 201, side = BodySide.LEFT)
        save("e1", "sls", 40.0, 60, at = 202, side = BodySide.RIGHT)
        save("e3", "sls", 10.0, 20, at = 300, side = BodySide.LEFT)
        save("e3", "sls", 50.0, 90, at = 301, side = BodySide.RIGHT)

        val snaps = timeline("a1").snapshots
        assertEquals(listOf("e1", "e2", "e3"), snaps.map { it.id })
        // Same calendar year: no year suffix. (Sept/Sep varies by JDK, so September isn't pinned.)
        assertEquals("10 Aug", snaps[0].dateLabel)
        assertEquals("5 Oct", snaps[2].dateLabel)
        assertEquals("Pre-season", snaps[0].sessionLabel)

        assertEquals(0.20f, snaps[0].radarData.score("cat_speed"), 1e-4f)
        assertEquals(0.60f, snaps[0].radarData.score("cat_balance"), 1e-4f)
        assertEquals(setOf("cat_speed", "cat_balance"), snaps[0].updatedCategoryIds)

        // e2 re-tests sprint only; balance is carried forward from e1.
        assertEquals(0.90f, snaps[1].radarData.score("cat_speed"), 1e-4f)
        assertEquals(0.60f, snaps[1].radarData.score("cat_balance"), 1e-4f)
        assertEquals(setOf("cat_speed"), snaps[1].updatedCategoryIds)

        // e3: bilateral headline is the weaker (left) side; speed carried forward.
        assertEquals(0.90f, snaps[2].radarData.score("cat_speed"), 1e-4f)
        assertEquals(0.20f, snaps[2].radarData.score("cat_balance"), 1e-4f)
        assertEquals(setOf("cat_balance"), snaps[2].updatedCategoryIds)
    }

    @Test
    fun `last snapshot matches the live radar when sessions are in date order`() = runTest {
        event("e1", day(2026, 3, 1))
        event("e2", day(2026, 4, 1))
        save("e1", "sprint", 6.0, 20, at = 10)
        save("e1", "sls", 30.0, 60, at = 11, side = BodySide.LEFT)
        save("e2", "sprint", 5.5, 60, at = 20)
        save("e2", "sprint", 5.0, 90, at = 21)

        assertEquals(radar("a1"), timeline("a1").snapshots.last().radarData)
    }

    @Test
    fun `a test without a norm does not mark its category updated`() = runTest {
        event("e1", day(2026, 3, 1))
        event("e2", day(2026, 4, 1))
        save("e1", "sls", 30.0, 60, at = 10, side = BodySide.LEFT)
        save("e2", "custom", 12.0, null, at = 20)

        val snaps = timeline("a1").snapshots
        assertEquals(emptySet<String>(), snaps[1].updatedCategoryIds)
        assertEquals(0.60f, snaps[1].radarData.score("cat_balance"), 1e-4f)
    }

    @Test
    fun `labels gain the year when the timeline crosses a calendar year`() = runTest {
        event("e1", day(2025, 12, 20), name = " ")
        event("e2", day(2026, 1, 10))
        save("e1", "sprint", 6.0, 20, at = 10)
        save("e2", "sprint", 5.0, 90, at = 20)

        val snaps = timeline("a1").snapshots
        assertEquals("20 Dec '25", snaps[0].dateLabel)
        assertEquals("10 Jan '26", snaps[1].dateLabel)
        assertNull(snaps[0].sessionLabel)
    }

    @Test
    fun `a missing event falls back to the first result time`() = runTest {
        event("e2", day(2026, 4, 1))
        save("orphan", "sprint", 6.0, 20, at = day(2026, 3, 1) + 5)
        save("e2", "sprint", 5.0, 90, at = day(2026, 4, 1) + 5)

        val snaps = timeline("a1").snapshots
        assertEquals(listOf("orphan", "e2"), snaps.map { it.id })
        assertNull(snaps[0].sessionLabel)
    }
}
