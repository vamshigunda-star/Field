package com.vamshi.field.domain.model.reports

import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestReadingTest {

    private var clock = 0L
    private fun row(
        score: Double,
        side: BodySide? = null,
        percentile: Int? = null,
        event: String = "e1",
        athlete: String = "a1",
        test: String = "t1"
    ) = TestResult(
        id = "r${clock}", eventId = event, individualId = athlete, testId = test,
        rawScore = score, ageAtTime = 15f, percentile = percentile, createdAt = ++clock, side = side
    )

    private val higher = ReadingRules(isHigherBetter = true, validMin = 0.0, validMax = 120.0)
    private val lower = ReadingRules(isHigherBetter = false, validMin = 0.0)

    @Test
    fun `single-score test headline is the best trial, not the latest`() {
        // Three sprints; the last one is the slowest because the athlete is tired.
        val reading = lower.readingOf(listOf(row(5.1), row(4.9), row(5.4)))!!
        assertEquals(4.9, reading.headline.rawScore, 0.0)
        assertNull(reading.asymmetry)
        assertEquals(3, reading.unsided!!.trials.size)
    }

    @Test
    fun `bilateral headline is the weaker side's best trial`() {
        val reading = higher.readingOf(
            listOf(
                row(31.0, BodySide.RIGHT, 60), row(12.0, BodySide.LEFT, 20),
                row(35.0, BodySide.RIGHT, 60), row(15.0, BodySide.LEFT, 20)
            )
        )!!
        assertEquals(35.0, reading.right!!.best.rawScore, 0.0)
        assertEquals(15.0, reading.left!!.best.rawScore, 0.0)
        assertEquals(15.0, reading.headline.rawScore, 0.0)
        assertEquals(20, reading.percentile)
        val asym = reading.asymmetry!!
        assertEquals(BodySide.LEFT, asym.weakerSide)
        assertEquals(20.0 / 35.0 * 100.0, asym.percent!!, 1e-9)
        assertEquals(AsymmetryLevel.FLAG, asym.level)
    }

    @Test
    fun `lower-is-better weaker side is the slower one`() {
        val reading = lower.readingOf(listOf(row(10.0, BodySide.LEFT), row(11.0, BodySide.RIGHT)))!!
        assertEquals(BodySide.RIGHT, reading.asymmetry!!.weakerSide)
        assertEquals(11.0, reading.headline.rawScore, 0.0)
        assertEquals(1.0 / 11.0 * 100.0, reading.asymmetry!!.percent!!, 1e-9)
        assertEquals(AsymmetryLevel.BALANCED, reading.asymmetry!!.level)
    }

    @Test
    fun `thresholds sit on the documented side`() {
        assertEquals(AsymmetryLevel.BALANCED, AsymmetryThresholds.level(9.99))
        assertEquals(AsymmetryLevel.WATCH, AsymmetryThresholds.level(10.0))
        assertEquals(AsymmetryLevel.WATCH, AsymmetryThresholds.level(14.99))
        assertEquals(AsymmetryLevel.FLAG, AsymmetryThresholds.level(15.0))
    }

    @Test
    fun `reach tests with negative scores get an absolute difference but no percentage`() {
        val reach = ReadingRules(isHigherBetter = true, validMin = -30.0, validMax = 30.0)
        val asym = reach.readingOf(listOf(row(-4.0, BodySide.LEFT), row(3.0, BodySide.RIGHT)))!!.asymmetry!!
        assertNull(asym.percent)
        assertNull(asym.level)
        assertEquals(7.0, asym.absoluteDifference, 0.0)
        assertEquals(BodySide.LEFT, asym.weakerSide)
    }

    @Test
    fun `both sides at the ceiling is not measurable`() {
        val asym = higher.readingOf(listOf(row(120.0, BodySide.LEFT), row(120.0, BodySide.RIGHT)))!!.asymmetry!!
        assertTrue(asym.atCeiling)
        assertNull(asym.percent)
        assertNull(asym.weakerSide)
    }

    @Test
    fun `one side only gives a headline and no asymmetry`() {
        val reading = higher.readingOf(listOf(row(20.0, BodySide.RIGHT)))!!
        assertEquals(20.0, reading.headline.rawScore, 0.0)
        assertNull(reading.left)
        assertNull(reading.asymmetry)
    }

    @Test
    fun `pre-v18 rows without a side stay unsided and never produce an asymmetry`() {
        val reading = higher.readingOf(listOf(row(20.0), row(25.0)))!!
        assertEquals(25.0, reading.headline.rawScore, 0.0)
        assertNull(reading.asymmetry)
        assertEquals(false, reading.isSided)
    }

    @Test
    fun `toReadings makes one reading per athlete, test and event, oldest first`() {
        val rows = listOf(
            row(10.0, event = "e1"), row(12.0, event = "e1"),
            row(11.0, event = "e2"),
            row(9.0, event = "e1", athlete = "a2"),
            row(30.0, event = "e1", test = "t2")
        )
        val readings = rows.toReadings { higher }
        assertEquals(4, readings.size)
        assertEquals(12.0, readings.first { it.individualId == "a1" && it.testId == "t1" && it.eventId == "e1" }.headline.rawScore, 0.0)
        assertEquals(readings.sortedBy { it.recordedAt }, readings)

        val latest = readings.latestPerAthleteAndTest()
        assertEquals(3, latest.size)
        assertEquals("e2", latest.first { it.individualId == "a1" && it.testId == "t1" }.eventId)
    }
}
