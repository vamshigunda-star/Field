package com.vamshi.field.domain.model.standards

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeEntryTest {

    @Test
    fun `parses minutes and seconds into seconds`() {
        assertEquals(272.0, TimeEntry.parse("4:32")!!, 0.0)
        assertEquals(272.15, TimeEntry.parse("4:32.15")!!, 1e-9)
        assertEquals(272.5, TimeEntry.parse("4:32.5")!!, 1e-9)
        assertEquals(59.0, TimeEntry.parse("0:59")!!, 0.0)
        assertEquals(245.0, TimeEntry.parse("4:05")!!, 0.0)
        assertEquals(1500.0, TimeEntry.parse("25:00")!!, 0.0)
    }

    @Test
    fun `bare minutes mean whole minutes`() {
        assertEquals(240.0, TimeEntry.parse("4")!!, 0.0)
        assertEquals(240.0, TimeEntry.parse("4:")!!, 0.0)
    }

    @Test
    fun `rejects text that is not a time`() {
        listOf("4:60", "4:75", "4:5:1", "4.5:10", "4.5", ":30", "", "-1:00", "a:10", "4:.5", "4:3a")
            .forEach { assertNull("\"$it\" should not parse", TimeEntry.parse(it)) }
    }

    @Test
    fun `formats seconds as minutes and seconds`() {
        assertEquals("4:32", TimeEntry.format(272.0))
        assertEquals("4:32.15", TimeEntry.format(272.15))
        assertEquals("4:32.50", TimeEntry.format(272.5))
        assertEquals("0:59", TimeEntry.format(59.0))
        assertEquals("4:05", TimeEntry.format(245.0))
        assertEquals("25:00", TimeEntry.format(1500.0))
    }

    @Test
    fun `every hundredth round-trips without drift`() {
        // 272.15 is 272.1499… in binary; truncating anywhere would lose a hundredth.
        for (h in 0..250_000) {
            val seconds = h / 100.0
            assertEquals(TimeEntry.format(seconds), seconds, TimeEntry.parse(TimeEntry.format(seconds))!!, 1e-9)
        }
    }

    @Test
    fun `seconds label shows what will be saved`() {
        assertEquals("272 s", TimeEntry.secondsLabel(272.0))
        assertEquals("272.15 s", TimeEntry.secondsLabel(272.15))
        assertEquals("272.50 s", TimeEntry.secondsLabel(272.5))
    }

    @Test
    fun `toggle is offered only for seconds tests that can pass a minute`() {
        assertTrue(TimeEntry.offersMinutes("seconds", 1500.0))
        assertTrue(TimeEntry.offersMinutes("s", null))
        assertFalse(TimeEntry.offersMinutes("seconds", 12.0))
        assertFalse(TimeEntry.offersMinutes("ms", 800.0))
        assertFalse(TimeEntry.offersMinutes("minutes", 30.0))
    }

    @Test
    fun `runs default to minutes, holds and sprints to seconds`() {
        // Ranges from tests.csv.
        assertEquals(TimeEntryMode.MINUTES_SECONDS, TimeEntry.defaultMode("seconds", 130.0, 1500.0)) // 1 km run
        assertEquals(TimeEntryMode.SECONDS, TimeEntry.defaultMode("seconds", 10.0, 600.0))           // plank hold
        assertEquals(TimeEntryMode.SECONDS, TimeEntry.defaultMode("seconds", 4.4, 12.0))             // 40 m sprint
    }

    @Test
    fun `mode-aware parse only reads colons in Min-Sec mode`() {
        val chrono = InputParadigm.CHRONO
        assertEquals(272.0, parseScore("4:32", chrono, TimeEntryMode.MINUTES_SECONDS)!!, 0.0)
        assertNull(parseScore("4:32", chrono, TimeEntryMode.SECONDS))
        assertEquals(272.0, parseScore("272", chrono, TimeEntryMode.SECONDS)!!, 0.0)
        // Stage tests keep their own notation whatever mode is passed.
        assertEquals(StageScore.parse("8.10"), parseScore("8.10", InputParadigm.MULTI_STAGE, TimeEntryMode.MINUTES_SECONDS))
    }
}
